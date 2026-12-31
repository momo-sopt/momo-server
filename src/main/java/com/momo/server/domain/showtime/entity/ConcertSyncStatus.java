package com.momo.server.domain.showtime.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "concert_sync_status")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConcertSyncStatus {
    @Id
    @Column(name = "year_month", length = 7)
    private String yearMonth;
    @Column(nullable = false, length = 16)
    private String status;
    @Column(name = "last_success_at")
    private Instant lastSuccessAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
