package com.momo.server.domain.party.entity;

import com.momo.server.domain.member.entity.Member;
import com.momo.server.domain.showtime.entity.Showtime;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(
        name = "parties",
        check = {
                @CheckConstraint(constraint = "capacity BETWEEN 2 AND 4"),
                @CheckConstraint(constraint = "btrim(origin) <> '' AND btrim(destination) <> ''"),
                @CheckConstraint(constraint = "estimated_total_fare BETWEEN 4800 AND 1000000"),
                @CheckConstraint(constraint = "created_at < recruitment_closes_at AND recruitment_closes_at <= departure_at - interval '10 minutes'"),
                @CheckConstraint(name = "ck_parties_ended_at", constraint = "ended_at IS NULL OR ended_at >= created_at"),
                @CheckConstraint(name = "ck_parties_first_full_at", constraint = "first_full_at IS NULL OR first_full_at >= created_at"),
                @CheckConstraint(constraint = "(status IN ('RECRUITING', 'CONFIRMED')) = (ended_at IS NULL)"),
                @CheckConstraint(constraint = """
                        (status = 'FAILED' AND end_reason IS NOT NULL
                            AND end_reason IN ('NO_COMPANION', 'LEFT_ALONE', 'SOLO_DEPARTURE'))
                        OR (status = 'DELETED' AND end_reason IS NOT NULL AND end_reason = 'HOST_DELETED')
                        OR (status NOT IN ('FAILED', 'DELETED') AND end_reason IS NULL)
                        """)
        },
        uniqueConstraints = @UniqueConstraint(
                name = "parties_id_showtime_id_direction_idx",
                columnNames = {"id", "showtime_id", "direction"}
        ),
        indexes = {
                @Index(name = "parties_creator_id_idx", columnList = "creator_id"),
                @Index(name = "parties_showtime_id_direction_departure_at_idx", columnList = "showtime_id, direction, departure_at"),
                @Index(name = "parties_status_recruitment_closes_at_idx", columnList = "status, recruitment_closes_at"),
                @Index(name = "parties_status_departure_at_idx", columnList = "status, departure_at")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Party {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.RESTRICT)
    @JoinColumn(name = "showtime_id", nullable = false)
    private Showtime showtime;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.RESTRICT)
    @JoinColumn(name = "creator_id", nullable = false, updatable = false)
    private Member creator;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PartyDirection direction;

    @Column(nullable = false, length = 20)
    private String origin;

    @Column(nullable = false, length = 20)
    private String destination;

    @Column(name = "meeting_note", length = 50)
    private String meetingNote;

    @Column(name = "departure_at", nullable = false)
    private Instant departureAt;

    @ColumnDefault("4")
    @Column(nullable = false)
    private short capacity;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender_policy", nullable = false, length = 8)
    private GenderPolicy genderPolicy;

    @Column(length = 200)
    private String description;

    @Column(name = "estimated_total_fare")
    private Integer estimatedTotalFare;

    @Enumerated(EnumType.STRING)
    @ColumnDefault("'RECRUITING'")
    @Column(nullable = false, length = 16)
    private PartyStatus status = PartyStatus.RECRUITING;

    @Column(name = "recruitment_closes_at", nullable = false)
    private Instant recruitmentClosesAt;

    @Column(name = "first_full_at")
    private Instant firstFullAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "end_reason", length = 24)
    private PartyEndReason endReason;

    @Version
    @ColumnDefault("0")
    @Column(nullable = false)
    private long version;

    @CreationTimestamp
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Builder
    private Party(
            Showtime showtime,
            Member creator,
            PartyDirection direction,
            String origin,
            String destination,
            String meetingNote,
            Instant departureAt,
            Short capacity,
            GenderPolicy genderPolicy,
            String description,
            Integer estimatedTotalFare,
            Instant recruitmentClosesAt
    ) {
        this.showtime = showtime;
        this.creator = creator;
        this.direction = direction;
        this.origin = origin;
        this.destination = destination;
        this.meetingNote = meetingNote;
        this.departureAt = departureAt;
        this.capacity = capacity == null ? 4 : capacity;
        this.genderPolicy = genderPolicy;
        this.description = description;
        this.estimatedTotalFare = estimatedTotalFare;
        this.recruitmentClosesAt = recruitmentClosesAt;
    }

    public void recordFirstFull(Instant filledAt) {
        if (firstFullAt == null) {
            firstFullAt = filledAt;
        }
    }
}
