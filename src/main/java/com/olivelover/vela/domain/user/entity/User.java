package com.olivelover.vela.domain.user.entity;

import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "email", nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password", nullable = false, length = 255)
    private String password;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "phone", length = 20)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private Role role;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    // 프로필 사진(2026-10-18) — S3 객체 키만 저장, 조회할 때마다 presigned URL로 새로 발급함
    // (다른 사진 기능들과 동일한 패턴). 기본 제공 이미지(profile-image/default/...)를 고르거나
    // 직접 올린 이미지(profile-image/{userId}/...)일 수 있음
    @Column(name = "profile_image_key")
    private String profileImageKey;

    // 이메일 인증(2026-11-09) — 인증 전엔 로그인 자체를 막음(loginAsOwner 참고). 기존 가입자는
    // 마이그레이션에서 일괄 true로 소급 처리했고, 새 가입자만 인증을 거침
    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "email_verification_token")
    private String emailVerificationToken;

    @Column(name = "email_verification_expires_at")
    private OffsetDateTime emailVerificationExpiresAt;

    // 비밀번호 재설정(2026-11-09) — 토큰 발급 시점마다 덮어씀(이전 토큰은 자동 무효화)
    @Column(name = "password_reset_token")
    private String passwordResetToken;

    @Column(name = "password_reset_expires_at")
    private OffsetDateTime passwordResetExpiresAt;

    // SUPER_ADMIN 전용 TOTP(구글 OTP 앱) 비밀키 — 개발자가 1회성으로 직접 발급해 채워 넣음
    // (셀프서비스 설정 화면 없음, 관리자 계정이 1명뿐이라서). OWNER/MANAGER/STAFF는 항상 null
    @Column(name = "totp_secret", length = 64)
    private String totpSecret;

    // 헤더의 버전 변경 로그 뱃지 계산용 — 이 시각 이후 올라온 항목 수만큼 안 읽은 것으로 표시
    @Column(name = "last_seen_changelog_at")
    private OffsetDateTime lastSeenChangelogAt;

    @Builder
    private User(String email, String password, String name, String phone, Role role) {
        this.email = email;
        this.password = password;
        this.name = name;
        this.phone = phone;
        this.role = role;
        this.isActive = true;
        this.emailVerified = false;
    }

    public void updatePhone(String phone) {
        this.phone = phone;
    }

    public void changeName(String name) {
        this.name = name;
    }

    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
    }

    public void changeRole(Role role) {
        this.role = role;
    }

    public void activate() {
        this.isActive = true;
    }

    public void deactivate() {
        this.isActive = false;
    }

    public void changeProfileImage(String profileImageKey) {
        this.profileImageKey = profileImageKey;
    }

    public void issueEmailVerificationToken(String token, OffsetDateTime expiresAt) {
        this.emailVerificationToken = token;
        this.emailVerificationExpiresAt = expiresAt;
    }

    public void markEmailVerified() {
        this.emailVerified = true;
        this.emailVerificationToken = null;
        this.emailVerificationExpiresAt = null;
    }

    public void issuePasswordResetToken(String token, OffsetDateTime expiresAt) {
        this.passwordResetToken = token;
        this.passwordResetExpiresAt = expiresAt;
    }

    public void clearPasswordResetToken() {
        this.passwordResetToken = null;
        this.passwordResetExpiresAt = null;
    }

    public void markChangelogSeen(OffsetDateTime seenAt) {
        this.lastSeenChangelogAt = seenAt;
    }
}
