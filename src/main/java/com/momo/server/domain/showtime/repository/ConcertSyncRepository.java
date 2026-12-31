package com.momo.server.domain.showtime.repository;

import com.momo.server.infrastructure.kopis.KopisConcert;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class ConcertSyncRepository {

    private final JdbcTemplate jdbc;

    public record MissingShowtime(long concertId, long showtimeId, Instant startsAt) {
    }

    public void markInProgress(String month) {
        jdbc.update("""
                INSERT INTO concert_sync_status (year_month, status) VALUES (?, 'IN_PROGRESS')
                ON CONFLICT (year_month) DO UPDATE SET status = 'IN_PROGRESS', updated_at = now()
                """, month);
    }

    public void markFailed(String month) {
        jdbc.update("""
                INSERT INTO concert_sync_status (year_month, status) VALUES (?, 'FAILED')
                ON CONFLICT (year_month) DO UPDATE SET status = 'FAILED', updated_at = now()
                """, month);
    }

    @Transactional
    public List<MissingShowtime> upsertAndFindMissing(List<KopisConcert> concerts, Instant from, Instant until) {
        String month = YearMonth.from(from.atZone(ZoneId.of("Asia/Seoul"))).toString();
        Map<Long, Set<Instant>> startsByConcert = new HashMap<>();
        for (KopisConcert concert : concerts) {
            Long concertId = jdbc.queryForObject("""
                    INSERT INTO concerts (source_key, title, venue, poster_url) VALUES (?, ?, ?, ?)
                    ON CONFLICT (source_key) DO UPDATE SET
                        title = excluded.title, venue = excluded.venue,
                        poster_url = coalesce(excluded.poster_url, concerts.poster_url)
                    RETURNING id
                    """, Long.class, "KOPIS:" + concert.id(), concert.title(), concert.venue(), concert.posterUrl());
            startsByConcert.put(concertId, Set.copyOf(concert.starts()));

            for (Instant start : concert.starts()) {
                Timestamp end = concert.runtime() == null ? null : Timestamp.from(start.plus(concert.runtime()));
                jdbc.update("""
                        INSERT INTO showtimes (concert_id, starts_at, ends_at) VALUES (?, ?, ?)
                        ON CONFLICT (concert_id, starts_at) DO UPDATE SET ends_at = excluded.ends_at
                        WHERE excluded.ends_at IS NOT NULL AND showtimes.ends_at IS DISTINCT FROM excluded.ends_at
                        """, concertId, Timestamp.from(start), end);
            }
        }
        List<MissingShowtime> missing = new ArrayList<>();
        if (!startsByConcert.isEmpty()) {
            jdbc.query("""
                    SELECT concert_id, id, starts_at FROM showtimes
                    WHERE concert_id = ANY (?) AND canceled_at IS NULL
                      AND starts_at >= ? AND starts_at < ?
                    """, row -> {
                long concertId = row.getLong("concert_id");
                Instant start = row.getTimestamp("starts_at").toInstant();
                if (!startsByConcert.get(concertId).contains(start)) {
                    missing.add(new MissingShowtime(concertId, row.getLong("id"), start));
                }
            }, new SqlArrayValue("bigint", startsByConcert.keySet().toArray()), Timestamp.from(from), Timestamp.from(until));
        }
        jdbc.update("""
                INSERT INTO concert_sync_status (year_month, status, last_success_at)
                VALUES (?, 'SUCCESS', now())
                ON CONFLICT (year_month) DO UPDATE SET status = 'SUCCESS', last_success_at = now(), updated_at = now()
                """, month);
        return missing;
    }
}
