package com.momo.server.domain.report.entity;

import com.momo.server.domain.member.entity.Member;
import com.momo.server.domain.party.entity.Party;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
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
        name = "reports",
        check = {
                @CheckConstraint(constraint = "reporter_id <> target_member_id"),
                @CheckConstraint(constraint = "reason <> 'OTHER' OR (detail IS NOT NULL AND btrim(detail) <> '')")
        },
        uniqueConstraints = @UniqueConstraint(
                name = "reports_party_id_reporter_id_target_member_id_reason_idx",
                columnNames = {"party_id", "reporter_id", "target_member_id", "reason"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.RESTRICT)
    @JoinColumn(name = "party_id", nullable = false)
    private Party party;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.RESTRICT)
    @JoinColumn(name = "reporter_id", nullable = false)
    private Member reporter;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.RESTRICT)
    @JoinColumn(name = "target_member_id", nullable = false)
    private Member targetMember;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ReportReason reason;

    @Column(length = 500)
    private String detail;

    @CreationTimestamp
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "mail_sent_at")
    private Instant mailSentAt;

    public Report(
            Party party,
            Member reporter,
            Member targetMember,
            ReportReason reason,
            String detail
    ) {
        this.party = party;
        this.reporter = reporter;
        this.targetMember = targetMember;
        this.reason = reason;
        this.detail = detail;
    }
}
