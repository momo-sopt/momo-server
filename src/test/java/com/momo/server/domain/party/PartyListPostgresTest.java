package com.momo.server.domain.party;

import com.momo.server.domain.concert.entity.Concert;
import com.momo.server.domain.member.entity.Member;
import com.momo.server.domain.party.entity.GenderPolicy;
import com.momo.server.domain.party.entity.Party;
import com.momo.server.domain.party.entity.PartyDirection;
import com.momo.server.domain.party.entity.PartyStatus;
import com.momo.server.domain.party.repository.PartyRepository;
import com.momo.server.domain.party.repository.PartyRepository.PartyCount;
import com.momo.server.domain.partymembership.entity.PartyMembership;
import com.momo.server.domain.showtime.entity.Showtime;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MOMO_TEST_DB_PORT", matches = "[0-9]{1,5}")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:${MOMO_TEST_DB_PORT}/momo_test",
        "spring.datasource.username=${MOMO_TEST_DB_USERNAME}",
        "spring.datasource.password=${MOMO_TEST_DB_PASSWORD}"
})
@AutoConfigureMockMvc
@Transactional
class PartyListPostgresTest {

    @Autowired
    private EntityManager em;
    @Autowired
    private MockMvc mvc;
    @Autowired
    private PartyRepository parties;

    @Test
    void sortsAvailableFirstCountsOnlyActiveMembersAndPaginatesInDatabase() {
        Instant now = Instant.now();
        Concert concert = new Concert("테스트 공연", "공연장", null, "test:party-list");
        em.persist(concert);
        Showtime showtime = new Showtime(concert, now.minusSeconds(3600), null);
        em.persist(showtime);

        Party full = party(showtime, now.plusSeconds(3600), (short) 2, 10001, "가");
        em.persist(new PartyMembership(full, member(10002, "나"), false));
        Party open = party(showtime, now.plusSeconds(7200), (short) 4, 10003, "다");
        PartyMembership former = new PartyMembership(open, member(10004, "라"), false);
        em.persist(former);
        Party later = party(showtime, now.plusSeconds(10800), (short) 4, 10005, "마");
        em.flush();
        em.createNativeQuery("update party_memberships set ended_at = joined_at, exit_type = 'LEFT' where id = :id")
                .setParameter("id", former.getId()).executeUpdate();
        em.clear();

        List<PartyStatus> statuses = List.of(PartyStatus.RECRUITING, PartyStatus.CONFIRMED);
        Page<PartyCount> first = parties.findListRows(showtime.getId(), PartyDirection.FROM_VENUE, statuses,
                null, now, now.plusSeconds(600), PageRequest.of(0, 1));
        assertThat(first.getContent()).singleElement().satisfies(row -> {
            assertThat(row.getParty().getId()).isEqualTo(open.getId());
            assertThat(row.getCurrentCount()).isEqualTo(1);
        });
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.hasNext()).isTrue();

        Page<PartyCount> rest = parties.findListRows(showtime.getId(), PartyDirection.FROM_VENUE, statuses,
                null, now, now.plusSeconds(600), PageRequest.of(1, 2));
        // 페이지 2, 크기 2는 세 번째 팟(만석)만 조회한다.
        assertThat(rest.getContent()).extracting(row -> row.getParty().getId()).containsExactly(full.getId());
        Page<PartyCount> second = parties.findListRows(showtime.getId(), PartyDirection.FROM_VENUE, statuses,
                open.getId(), now, now.plusSeconds(600), PageRequest.of(0, 20));
        assertThat(second.getContent()).extracting(row -> row.getParty().getId())
                .containsExactly(later.getId(), full.getId());
        assertThat(second.getTotalElements()).isEqualTo(2);
        assertThat(parties.existsNonFullParty(showtime.getId(), PartyDirection.FROM_VENUE, statuses, open.getId())).isTrue();
        assertThat(parties.findCountById(full.getId())).get().extracting(PartyCount::getCurrentCount).isEqualTo(2L);
    }

    @Test
    void readsGuestAndVerifiedHostThroughHttpAndRealDatabase() throws Exception {
        Instant now = Instant.now();
        Concert concert = new Concert("HTTP 테스트", "공연장", null, "test:party-http");
        em.persist(concert);
        Showtime showtime = new Showtime(concert, now.minusSeconds(3600), null);
        em.persist(showtime);

        Party own = party(showtime, now.plusSeconds(7200), (short) 4, 20001, "호스트");
        Party available = party(showtime, now.plusSeconds(3600), (short) 4, 20002, "동행");
        Party full = party(showtime, now.plusSeconds(2400), (short) 2, 20003, "만석");
        em.persist(new PartyMembership(full, member(20004, "친구"), false));
        Long hostId = own.getCreator().getId();
        em.flush();
        em.createNativeQuery("update members set gender = 'MALE', is_adult = true, verified_at = clock_timestamp() where id = :id")
                .setParameter("id", hostId).executeUpdate();
        em.clear();

        mvc.perform(get("/v1/parties").param("showtimeId", showtime.getId().toString())
                        .param("direction", "FROM_VENUE").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createAction").value("LOGIN"))
                .andExpect(jsonPath("$.data.mySoloParty").value(nullValue()))
                .andExpect(jsonPath("$.data.items[0].partyId").value(available.getId()))
                .andExpect(jsonPath("$.data.items[0].currentCount").value(1))
                .andExpect(jsonPath("$.data.items[0].joinAction").value("LOGIN"))
                .andExpect(jsonPath("$.data.hasNext").value(true))
                .andExpect(jsonPath("$.data.allFull").value(false));

        mvc.perform(get("/v1/parties").param("showtimeId", showtime.getId().toString())
                        .param("direction", "FROM_VENUE").param("size", "1")
                        .principal(() -> hostId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.createAction").value("BLOCKED"))
                .andExpect(jsonPath("$.data.mySoloParty.partyId").value(own.getId()))
                .andExpect(jsonPath("$.data.mySoloParty.currentCount").value(1))
                .andExpect(jsonPath("$.data.items[0].partyId").value(available.getId()))
                .andExpect(jsonPath("$.data.items[0].joinAction").value("SWITCH"))
                .andExpect(jsonPath("$.data.hasNext").value(true));

        mvc.perform(get("/v1/parties").param("showtimeId", showtime.getId().toString())
                        .param("direction", "FROM_VENUE").param("size", "1").param("page", "2")
                        .principal(() -> hostId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].partyId").value(full.getId()))
                .andExpect(jsonPath("$.data.items[0].joinAction").value("FULL"))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.allFull").value(false));
    }

    @Test
    void sortsConfirmedVacancyAheadOfExactlyClosedOrExpiredRecruitment() {
        Instant base = Instant.now();
        Concert concert = new Concert("마감 경계 테스트", "공연장", null, "test:party-cutoff");
        em.persist(concert);
        Showtime showtime = new Showtime(concert, base.minusSeconds(3600), null);
        em.persist(showtime);

        // 조회 기준을 미래로 고정해서 출발 10분 전 정각과 일반 모집 마감 이후 상태를 검증한다.
        Instant now = base.plusSeconds(3000);
        Party exactCutoff = party(showtime, base.plusSeconds(3600), (short) 4, 30001, "정각");
        Party expired = party(showtime, base.plusSeconds(5400), (short) 4, 30002, "마감");
        Party confirmed = party(showtime, base.plusSeconds(7200), (short) 4, 30003, "확정");
        em.persist(new PartyMembership(confirmed, member(30004, "일행"), false));
        em.flush();
        em.createNativeQuery("update parties set recruitment_closes_at = :closes where id in (:expired, :confirmed)")
                .setParameter("closes", base.plusSeconds(1200))
                .setParameter("expired", expired.getId()).setParameter("confirmed", confirmed.getId()).executeUpdate();
        em.createNativeQuery("update parties set status = 'CONFIRMED' where id in (:exactCutoff, :confirmed)")
                .setParameter("exactCutoff", exactCutoff.getId()).setParameter("confirmed", confirmed.getId()).executeUpdate();
        em.clear();

        List<PartyStatus> statuses = List.of(PartyStatus.RECRUITING, PartyStatus.CONFIRMED);
        Page<PartyCount> result = parties.findListRows(showtime.getId(), PartyDirection.FROM_VENUE, statuses,
                null, now, now.plusSeconds(600), PageRequest.of(0, 20));
        assertThat(result.getContent()).extracting(row -> row.getParty().getId())
                .containsExactly(confirmed.getId(), exactCutoff.getId(), expired.getId());
    }

    private Party party(Showtime showtime, Instant departure, short capacity, long kakaoId, String nickname) {
        Member host = member(kakaoId, nickname);
        Party party = Party.builder().showtime(showtime).creator(host).direction(PartyDirection.FROM_VENUE)
                .origin("공연장").destination("역").departureAt(departure)
                .capacity(capacity).genderPolicy(GenderPolicy.ANY)
                .recruitmentClosesAt(departure.minusSeconds(600)).build();
        em.persist(party);
        em.persist(new PartyMembership(party, host, true));
        return party;
    }

    private Member member(long kakaoId, String nickname) {
        Member member = new Member(kakaoId, nickname, 1);
        em.persist(member);
        return member;
    }
}