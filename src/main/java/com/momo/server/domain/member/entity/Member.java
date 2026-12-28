package com.momo.server.domain.member.entity;

import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(
        name = "members",
        check = {
                @CheckConstraint(name = "ck_members_nickname", constraint = "btrim(nickname) <> ''"),
                @CheckConstraint(name = "ck_members_profile_image", constraint = "profile_image_id > 0"),
                @CheckConstraint(constraint = "(verified_at IS NULL) = (gender IS NULL) AND (verified_at IS NULL) = (is_adult IS NULL)")
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "kakao_id", nullable = false, unique = true)
    private Long kakaoId;

    @Column(nullable = false, unique = true, length = 6, updatable = false)
    private String nickname;

    @Column(name = "profile_image_id", nullable = false, updatable = false)
    private short profileImageId;

    @Enumerated(EnumType.STRING)
    @Column(length = 8)
    private Gender gender;

    @Column(name = "is_adult")
    private Boolean adult;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @CreationTimestamp
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Member(Long kakaoId, String nickname, int profileImageCount) {
        if (nickname == null || nickname.isBlank() || nickname.codePointCount(0, nickname.length()) > 6) {
            throw new IllegalArgumentException("닉네임은 공백 포함 1~6자여야 합니다.");
        }
        if (profileImageCount < 1 || profileImageCount > Short.MAX_VALUE) {
            throw new IllegalArgumentException("프로필 이미지 개수가 유효하지 않습니다.");
        }
        this.kakaoId = kakaoId;
        this.nickname = nickname;
        this.profileImageId = (short) ThreadLocalRandom.current().nextInt(1, profileImageCount + 1);
    }
}
