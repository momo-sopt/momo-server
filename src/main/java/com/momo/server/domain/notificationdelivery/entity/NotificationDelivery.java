package com.momo.server.domain.notificationdelivery.entity;

import com.momo.server.domain.partymembership.entity.PartyMembership;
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
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(
        name = "notification_deliveries",
        uniqueConstraints = @UniqueConstraint(
                name = "notification_deliveries_membership_id_kind_idx",
                columnNames = {"membership_id", "kind"}
        ),
        indexes = @Index(name = "notification_deliveries_status_scheduled_at_idx", columnList = "status, scheduled_at")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @JoinColumn(name = "membership_id", nullable = false)
    private PartyMembership membership;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private NotificationType kind;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    @Enumerated(EnumType.STRING)
    @ColumnDefault("'PENDING'")
    @Column(nullable = false, length = 12)
    private NotificationStatus status = NotificationStatus.PENDING;

    @Column(name = "sent_at")
    private Instant sentAt;

    public NotificationDelivery(
            PartyMembership membership,
            NotificationType kind,
            Instant scheduledAt
    ) {
        this.membership = membership;
        this.kind = kind;
        this.scheduledAt = scheduledAt;
    }
}
