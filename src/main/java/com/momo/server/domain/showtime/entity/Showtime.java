package com.momo.server.domain.showtime.entity;

import com.momo.server.domain.concert.entity.Concert;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(
        name = "showtimes",
        check = @CheckConstraint(constraint = "ends_at IS NULL OR ends_at > starts_at"),
        uniqueConstraints = @UniqueConstraint(
                name = "showtimes_concert_id_starts_at_idx",
                columnNames = {"concert_id", "starts_at"}
        ),
        indexes = @Index(name = "showtimes_starts_at_idx", columnList = "starts_at")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Showtime {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.RESTRICT)
    @JoinColumn(name = "concert_id", nullable = false)
    private Concert concert;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "canceled_at")
    private Instant canceledAt;

    public Showtime(Concert concert, Instant startsAt, Instant endsAt) {
        this.concert = concert;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }
}
