package com.momo.server.domain.showtime.repository;

import com.momo.server.infrastructure.kopis.KopisConcert;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class ConcertSyncRepository {

    private final JdbcTemplate jdbc;

    @Transactional
    public void upsertAll(List<KopisConcert> concerts) {
        for (KopisConcert concert : concerts) {
            Long concertId = jdbc.queryForObject("""
                    INSERT INTO concerts (source_key, title, venue, poster_url) VALUES (?, ?, ?, ?)
                    ON CONFLICT (source_key) DO UPDATE SET
                        title = excluded.title, venue = excluded.venue,
                        poster_url = coalesce(excluded.poster_url, concerts.poster_url)
                    RETURNING id
                    """, Long.class, "KOPIS:" + concert.id(), concert.title(), concert.venue(), concert.posterUrl());

            for (Instant start : concert.starts()) {
                Timestamp end = concert.runtime() == null ? null : Timestamp.from(start.plus(concert.runtime()));
                jdbc.update("""
                        INSERT INTO showtimes (concert_id, starts_at, ends_at) VALUES (?, ?, ?)
                        ON CONFLICT (concert_id, starts_at) DO UPDATE SET ends_at = excluded.ends_at
                        WHERE excluded.ends_at IS NOT NULL AND showtimes.ends_at IS DISTINCT FROM excluded.ends_at
                        """, concertId, Timestamp.from(start), end);
            }
        }
    }
}
