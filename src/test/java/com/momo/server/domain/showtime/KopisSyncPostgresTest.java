package com.momo.server.domain.showtime;

import com.momo.server.domain.showtime.repository.ConcertSyncRepository;
import com.momo.server.domain.showtime.service.KopisSyncService;
import com.momo.server.infrastructure.kopis.KopisClient;
import com.momo.server.infrastructure.kopis.KopisConcert;
import com.momo.server.infrastructure.kopis.KopisMonth;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "MOMO_TEST_DB_PORT", matches = "[0-9]{1,5}")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:${MOMO_TEST_DB_PORT}/momo_test",
        "spring.datasource.username=${MOMO_TEST_DB_USERNAME}",
        "spring.datasource.password=${MOMO_TEST_DB_PASSWORD}"
})
@Import(ConcertSyncRepository.class)
@Transactional
class KopisSyncPostgresTest {

    @Autowired
    private ConcertSyncRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repeatedSyncPreservesIdsAndCancellationsAndUpdatesKnownFields() {
        Instant start = Instant.parse("2027-01-15T10:00:00Z");
        YearMonth month = YearMonth.of(2027, 1);
        KopisClient client = mock(KopisClient.class);
        var first = new KopisConcert("PF001", "공연", "공연장", null, List.of(start), null);
        var revised = new KopisConcert("PF001", "공연명 수정", "홀", "poster", List.of(start), Duration.ofMinutes(90));
        when(client.fetchMonth(month)).thenReturn(new KopisMonth(List.of(first), Map.of()))
                .thenReturn(new KopisMonth(List.of(revised), Map.of()))
                .thenThrow(new IllegalStateException("KOPIS 인증키 오류"));
        var sync = new KopisSyncService(client, repository);

        sync.syncMonth(month);
        String query = """
                SELECT c.id AS concert_id, s.id AS showtime_id, c.title, c.venue, c.poster_url, s.ends_at, s.canceled_at
                FROM concerts c JOIN showtimes s ON s.concert_id = c.id WHERE c.source_key = 'KOPIS:PF001'
                """;
        var original = jdbc.queryForMap(query);
        assertThat(original.get("ends_at")).isNull();
        jdbc.update("UPDATE showtimes SET canceled_at = now() WHERE id = ?", original.get("showtime_id"));

        sync.syncMonth(month);
        var updated = jdbc.queryForMap(query);
        assertThat(updated).containsEntry("concert_id", original.get("concert_id"))
                .containsEntry("showtime_id", original.get("showtime_id"))
                .containsEntry("title", "공연명 수정").containsEntry("venue", "홀")
                .containsEntry("poster_url", "poster");
        assertThat(updated.get("canceled_at")).isNotNull();
        assertThat(((java.sql.Timestamp) updated.get("ends_at")).toInstant()).isEqualTo(start.plusSeconds(5400));

        assertThatThrownBy(() -> sync.syncMonth(month)).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForMap(query)).isEqualTo(updated);
    }

    @ParameterizedTest
    @CsvSource({
            "2027-01-15T10:00:00Z, 2027-01-15T19:00+09:00",
            "2026-12-31T15:00:00Z, 2027-01-01T00:00+09:00"
    })
    @ExtendWith(OutputCaptureExtension.class)
    void warnsOnlyForMissingActiveTimesOfCollectedConcertsInSeoulMonth(
            String oldStart, String localStart, CapturedOutput output) {
        var month = YearMonth.of(2027, 1);
        Instant before = Instant.parse(oldStart);
        Instant after = before.plusSeconds(3600);
        Instant unchanged = before.plusSeconds(7200);
        Instant canceled = before.plusSeconds(10800);
        var original = new KopisConcert("PF1", "공연", "홀", null, List.of(before, unchanged, canceled), null);
        var skipped = new KopisConcert("PF2", "다른 공연", "홀", null, List.of(before), null);
        var revised = new KopisConcert("PF1", "공연", "홀", null, List.of(after, unchanged), null);
        var client = mock(KopisClient.class);
        when(client.fetchMonth(month)).thenReturn(new KopisMonth(List.of(original, skipped), Map.of()))
                .thenReturn(new KopisMonth(List.of(revised), Map.of("공휴일(HOL) 일정", 1)));
        var sync = new KopisSyncService(client, repository);
        sync.syncMonth(month);
        Long concertId = jdbc.queryForObject("SELECT id FROM concerts WHERE source_key = 'KOPIS:PF1'", Long.class);
        Long oldId = jdbc.queryForObject("SELECT id FROM showtimes WHERE concert_id = ? AND starts_at = ?",
                Long.class, concertId, Timestamp.from(before));
        jdbc.update("UPDATE showtimes SET canceled_at = now() WHERE concert_id = ? AND starts_at = ?",
                concertId, Timestamp.from(canceled));
        jdbc.update("""
                INSERT INTO showtimes (concert_id, starts_at)
                VALUES (?, '2026-12-31 23:59:59+09'), (?, '2027-02-01 00:00:00+09')
                """, concertId, concertId);

        sync.syncMonth(month);

        assertThat(output.getAll().lines().filter(line -> line.contains("기존 회차 누락")).toList())
                .singleElement().asString().contains("WARN", "2027-01", "concertId=" + concertId,
                        "showtimeId=" + oldId, "startsAt=" + localStart);
        assertThat(jdbc.queryForList("""
                SELECT starts_at FROM showtimes WHERE concert_id = ? AND canceled_at IS NULL
                  AND (id = ? OR starts_at = ?) ORDER BY starts_at
                """, Timestamp.class, concertId, oldId, Timestamp.from(after)))
                .containsExactly(Timestamp.from(before), Timestamp.from(after));
    }
}
