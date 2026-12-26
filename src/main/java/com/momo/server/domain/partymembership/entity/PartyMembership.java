package com.momo.server.domain.partymembership.entity;

import com.momo.server.domain.member.entity.Member;
import com.momo.server.domain.party.entity.Party;
import com.momo.server.domain.party.entity.PartyDirection;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(
        name = "party_memberships",
        check = {
                @CheckConstraint(constraint = "ended_at IS NULL OR ended_at >= joined_at"),
                @CheckConstraint(constraint = "(ended_at IS NULL) = (exit_type IS NULL)"),
                @CheckConstraint(constraint = "NOT is_rider OR (ended_at IS NOT NULL AND exit_type = 'PARTY_ENDED')")
        },
        indexes = {
                @Index(name = "party_memberships_member_id_joined_at_idx", columnList = "member_id, joined_at"),
                @Index(name = "party_memberships_party_id_joined_at_idx", columnList = "party_id, joined_at"),
                // 첫 컬럼에 괄호를 붙여 Hibernate가 WHERE 절을 지원하는 인덱스로 생성하게 한다.
                @Index(name = "uq_active_member_per_trip", columnList = "(member_id), showtime_id, direction",
                        unique = true, options = "WHERE ended_at IS NULL"),
                @Index(name = "uq_active_host_per_party", columnList = "(party_id)",
                        unique = true, options = "WHERE ended_at IS NULL AND is_host"),
                @Index(name = "uq_completed_ride", columnList = "(member_id), party_id",
                        unique = true, options = "WHERE is_rider")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PartyMembership {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "party_id", nullable = false, foreignKey = @ForeignKey(
            name = "membership_trip",
            foreignKeyDefinition = "FOREIGN KEY (party_id, showtime_id, direction) "
                    + "REFERENCES parties (id, showtime_id, direction) ON DELETE RESTRICT"
    ))
    private Party party;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.RESTRICT)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "showtime_id", nullable = false)
    private Long showtimeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PartyDirection direction;

    @Column(name = "display_name", nullable = false, columnDefinition = "text")
    private String displayName;

    @ColumnDefault("false")
    @Column(name = "is_host", nullable = false)
    private boolean host;

    @ColumnDefault("false")
    @Column(name = "is_rider", nullable = false)
    private boolean rider;

    @CreationTimestamp
    @ColumnDefault("now()")
    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "exit_type", length = 16)
    private MembershipExitType exitType;

    @Column(name = "last_read_at")
    private Instant lastReadAt;

    @Column(name = "last_read_message_id")
    private Long lastReadMessageId;

    public PartyMembership(Party party, Member member, String displayName, boolean host) {
        this.party = party;
        this.member = member;
        this.displayName = displayName;
        this.host = host;
        this.showtimeId = party.getShowtime().getId();
        this.direction = party.getDirection();
    }
}
