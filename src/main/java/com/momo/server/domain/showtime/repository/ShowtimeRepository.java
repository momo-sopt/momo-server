package com.momo.server.domain.showtime.repository;

import com.momo.server.domain.showtime.entity.Showtime;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {

    @Query("""
            select s from Showtime s
            join fetch s.concert
            where s.startsAt >= :start and s.startsAt < :end
            order by s.startsAt, s.id
            """)
    List<Showtime> findWithConcertInPeriod(@Param("start") Instant start, @Param("end") Instant end);

    @Query("select s from Showtime s join fetch s.concert where s.id = :showtimeId")
    Optional<Showtime> findWithConcertById(@Param("showtimeId") long showtimeId);
}