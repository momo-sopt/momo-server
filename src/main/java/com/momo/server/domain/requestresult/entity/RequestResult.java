package com.momo.server.domain.requestresult.entity;

import com.momo.server.domain.member.entity.Member;
import com.momo.server.domain.party.entity.Party;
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
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;

@Entity
@Table(
        name = "request_results",
        uniqueConstraints = @UniqueConstraint(
                name = "request_results_member_id_request_key_idx",
                columnNames = {"member_id", "request_key"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RequestResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @JoinColumn(name = "party_id", nullable = false)
    private Party party;

    @Column(name = "request_key", nullable = false, length = 128)
    private String requestKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RequestAction action;

    @Column(name = "request_fingerprint", nullable = false, length = 128)
    private String requestFingerprint;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private RequestResultStatus result = RequestResultStatus.PENDING;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_data", columnDefinition = "jsonb")
    private Map<String, Object> responseData;

    @CreationTimestamp
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public RequestResult(
            Member member,
            Party party,
            String requestKey,
            RequestAction action,
            String requestFingerprint
    ) {
        this.member = member;
        this.party = party;
        this.requestKey = requestKey;
        this.action = action;
        this.requestFingerprint = requestFingerprint;
    }
}
