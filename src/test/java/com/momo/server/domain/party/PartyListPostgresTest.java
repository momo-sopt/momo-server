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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MOMO_TEST_DB_PORT", matches = "[0-9]{1,5}")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:${MOMO_TEST_DB_PORT}/momo_test",
        "spring.datasource.username=${MOMO_TEST_DB_USERNAME}",
        "spring.datasource.password=${MOMO_TEST_DB_PASSWORD}"
})
@Transactional
class PartyListPostgresTest {

    @Autowired
    private EntityManager em;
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