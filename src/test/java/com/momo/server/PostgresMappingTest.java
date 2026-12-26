package com.momo.server;

import com.momo.server.domain.chatmessage.entity.ChatMessage;
import com.momo.server.domain.chatmessage.entity.MessageType;
import com.momo.server.domain.chatmessage.repository.ChatMessageRepository;
import com.momo.server.domain.chatroom.entity.ChatRoom;
import com.momo.server.domain.concert.entity.Concert;
import com.momo.server.domain.identityverification.entity.IdentityVerification;
import com.momo.server.domain.member.entity.Member;
import com.momo.server.domain.notificationdelivery.entity.NotificationDelivery;
import com.momo.server.domain.notificationdelivery.entity.NotificationStatus;
import com.momo.server.domain.notificationdelivery.entity.NotificationType;
import com.momo.server.domain.party.entity.GenderPolicy;
import com.momo.server.domain.party.entity.Party;
import com.momo.server.domain.party.entity.PartyDirection;
import com.momo.server.domain.party.entity.PartyStatus;
import com.momo.server.domain.party.repository.PartyRepository;
import com.momo.server.domain.partymembership.entity.PartyMembership;
import com.momo.server.domain.report.entity.Report;
import com.momo.server.domain.report.entity.ReportReason;
import com.momo.server.domain.requestresult.entity.RequestAction;
import com.momo.server.domain.requestresult.entity.RequestResult;
import com.momo.server.domain.showtime.entity.Showtime;
import com.momo.server.domain.showtime.service.MonthlyConcertService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import java.time.Instant;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MOMO_TEST_DB_PORT", matches = "[0-9]{1,5}")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:${MOMO_TEST_DB_PORT}/momo_test",
        "spring.datasource.username=${MOMO_TEST_DB_USERNAME}",
        "spring.datasource.password=${MOMO_TEST_DB_PASSWORD}"
})
@Transactional
class PostgresMappingTest {

    @Autowired
    private EntityManager em;

    @Autowired
    private PartyRepository parties;

    @Autowired
    private ChatMessageRepository messages;

    @Autowired
    private MonthlyConcertService monthlyConcertService;

    @Test
    void readsShowtimesAcrossYearBoundaryInStartOrderIncludingCanceledOnes() {
        Concert concert = new Concert("연말 공연", "올림픽홀", "https://example.com/poster.jpg", null);
        em.persist(concert);
        Instant start = Instant.parse("2026-11-30T15:00:00Z");
        Instant end = Instant.parse("2026-12-31T15:00:00Z");
        Showtime last = new Showtime(concert, end.minusSeconds(1), null);
        Showtime first = new Showtime(concert, start, null);
        em.persist(last);
        em.persist(first);
        em.persist(new Showtime(concert, start.minusSeconds(1), start.plusSeconds(1)));
        em.persist(new Showtime(concert, end, null));
        em.flush();
        em.createNativeQuery("UPDATE showtimes SET canceled_at = now() WHERE id = ?1")
                .setParameter(1, last.getId()).executeUpdate();
        em.clear();

        var items = monthlyConcertService.readConcerts(YearMonth.of(2026, 12)).items();
        assertThat(items).hasSize(2);
        assertThat(items.getFirst().concertId()).isEqualTo(concert.getId());
        assertThat(items.getFirst().posterUrl()).isEqualTo(concert.getPosterUrl());
        assertThat(items.getFirst().showtimeId()).isEqualTo(first.getId());
        assertThat(items.getFirst().canceled()).isFalse();
        assertThat(items.getLast().showtimeId()).isEqualTo(last.getId());
        assertThat(items.getLast().endsAt()).isNull();
        assertThat(items.getLast().canceled()).isTrue();
    }

    @Test
    void recordsInitialMigrationOnce() {
        Object success = em.createNativeQuery("SELECT success FROM flyway_schema_history WHERE version = '1'")
                .getSingleResult();
        assertThat(success).isEqualTo(true);
    }

    @Test
    void recordsReadCursorMigration() {
        Object success = em.createNativeQuery("SELECT success FROM flyway_schema_history WHERE version = '2'")
                .getSingleResult();
        assertThat(success).isEqualTo(true);
    }

    @Test
    void persistsAndReloadsPartyWithRelatedRecords() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        PartyMembership sender = createPartyWithHost(now, (short) 4);
        Party party = sender.getParty();
        Member host = sender.getMember();
        Member guest = new Member(102L, "일행");
        em.persist(guest);
        em.persist(new IdentityVerification(host, "verify-101", now.plusSeconds(300)));
        em.persist(new PartyMembership(party, guest, guest.getNickname(), false));
        ChatRoom room = new ChatRoom(party);
        em.persist(room);
        ChatMessage message = messages.save(new ChatMessage(room, sender, MessageType.TEXT, "msg-1", "안녕하세요"));
        ChatMessage system = messages.save(new ChatMessage(room, null, MessageType.SYSTEM, null, "합류했습니다"));
        em.persist(new Report(party, host, guest, ReportReason.OTHER, "신고 내용"));
        RequestResult request = new RequestResult(guest, party, "join-1", RequestAction.JOIN, "fingerprint");
        em.persist(request);
        NotificationDelivery delivery = new NotificationDelivery(sender, NotificationType.BEFORE_DEPARTURE,
                party.getDepartureAt().minusSeconds(1800));
        em.persist(delivery);
        em.flush();
        assertThat(sender.getLastReadMessageId()).isNull();
        assertThat(sender.getLastReadAt()).isNull();
        em.createNativeQuery("""
                UPDATE party_memberships
                SET last_read_message_id = ?1,
                    last_read_at = (SELECT sent_at FROM chat_messages WHERE id = ?1)
                WHERE id = ?2
                """)
                .setParameter(1, message.getId())
                .setParameter(2, sender.getId())
                .executeUpdate();
        em.createNativeQuery("UPDATE request_results SET response_data = jsonb_build_object('ok', true) WHERE id = ?1")
                .setParameter(1, request.getId()).executeUpdate();
        em.clear();

        Party saved = parties.findByIdForUpdate(party.getId()).orElseThrow();
        assertThat(em.getLockMode(saved)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
        assertThat(saved.getVersion()).isZero();
        assertThat(saved.getStatus()).isEqualTo(PartyStatus.RECRUITING);
        assertThat(saved.getCapacity()).isEqualTo((short) 4);
        assertThat(saved.getDepartureAt()).isEqualTo(party.getDepartureAt());
        ChatMessage text = messages.findById(message.getId()).orElseThrow();
        assertThat(text.getRoom().getParty().getId()).isEqualTo(saved.getId());
        assertThat(text.getSenderMembership().getDirection()).isEqualTo(saved.getDirection());
        assertThat(text.getSenderMembership().getShowtimeId()).isEqualTo(party.getShowtime().getId());
        PartyMembership readMembership = em.find(PartyMembership.class, sender.getId());
        assertThat(readMembership.getLastReadMessageId()).isEqualTo(text.getId());
        assertThat(readMembership.getLastReadAt()).isEqualTo(text.getSentAt());
        assertThat(messages.findById(system.getId()).orElseThrow().getSenderMembership()).isNull();
        assertThat(em.find(RequestResult.class, request.getId()).getResponseData()).containsEntry("ok", true);
        assertThat(em.find(NotificationDelivery.class, delivery.getId()).getStatus()).isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    void incrementsVersionOnceWhenJoiningAlsoChangesParty() {
        Party party = createPartyWithHost(Instant.now(), (short) 2).getParty();
        Member guest = new Member(102L, "일행");
        em.persist(guest);
        em.persist(new PartyMembership(party, guest, guest.getNickname(), false));
        Instant filledAt = party.getCreatedAt().plusSeconds(1);
        party.recordFirstFull(filledAt);
        em.flush();
        assertThat(party.getVersion()).isOne();

        party.recordFirstFull(filledAt.plusSeconds(1));
        em.flush();
        em.clear();
        Party saved = parties.findById(party.getId()).orElseThrow();
        assertThat(saved.getFirstFullAt()).isEqualTo(filledAt);
        assertThat(saved.getVersion()).isOne();
    }

    @Test
    void incrementsVersionForRosterOnlyAndRejectsStaleRequests() {
        Party original = createPartyWithHost(Instant.now(), (short) 4).getParty();
        em.flush();
        em.clear();

        Party locked = parties.findByIdForUpdate(original.getId()).orElseThrow();
        assertThat(locked.getVersion()).isZero();
        Member guest = new Member(102L, "일행");
        em.persist(guest);
        em.persist(new PartyMembership(locked, guest, guest.getNickname(), false));
        parties.incrementVersionForRosterChange(locked);
        em.flush();
        assertThat(locked.getVersion()).isOne();
        em.clear();

        assertThat(parties.findById(original.getId()).orElseThrow().getVersion()).isOne();
        original.recordFirstFull(Instant.now());
        assertThatThrownBy(() -> em.merge(original)).isInstanceOf(OptimisticLockException.class);
    }

    private PartyMembership createPartyWithHost(Instant now, short capacity) {
        Concert concert = new Concert("공연", "공연장", null, null);
        em.persist(concert);
        Showtime showtime = new Showtime(concert, now.plusSeconds(3600), null);
        em.persist(showtime);
        Member host = new Member(101L, "팟장");
        em.persist(host);

        Party party = parties.save(Party.builder()
                .showtime(showtime)
                .direction(PartyDirection.FROM_VENUE)
                .capacity(capacity)
                .origin("공연장")
                .destination("서울역")
                .departureAt(now.plusSeconds(14400))
                .recruitmentClosesAt(now.plusSeconds(3600))
                .genderPolicy(GenderPolicy.ANY)
                .build());
        PartyMembership membership = new PartyMembership(party, host, host.getNickname(), true);
        em.persist(membership);
        return membership;
    }
}
