package com.momo.server.domain.showtime.repository;

import com.momo.server.domain.showtime.entity.Showtime;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {
}
