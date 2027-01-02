package com.momo.server.domain.showtime.repository;

import com.momo.server.domain.showtime.entity.ConcertSyncStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConcertSyncStatusRepository extends JpaRepository<ConcertSyncStatus, String> {
}
