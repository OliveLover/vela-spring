package com.olivelover.vela.domain.shop.entity;

import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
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
@Table(name = "shop_users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShopUser extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    // OWNER 본인 행만 채워짐(가입 시 자기 User를 그대로 가리킴) — 직원(STAFF/MANAGER) 행은
    // 더 이상 User를 참조하지 않고 아래 email/password/name/phone을 자기 자신의 로그인
    // 정보로 직접 가짐(2026-10-24, "User는 IAM 루트 계정 / ShopUser는 IAM 하위 사용자" 분리)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    // 직원 행에선 로그인에 실제로 쓰이는 값, OWNER 행에선 User를 그대로 미러링한 표시 전용
    // 사본(로그인은 여전히 User로 함) — listBookableStaff()/감사이력(createdByName 등) 같은
    // 표시 로직이 OWNER/직원 구분 없이 항상 이 필드만 읽으면 되게 하기 위함
    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "password", length = 255)
    private String password;

    @Column(name = "name", length = 100)
    private String name;

    @Column(name = "phone", length = 20)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private Role role;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private OffsetDateTime joinedAt;

    @Column(name = "left_at")
    private OffsetDateTime leftAt;

    // is_active(퇴사/재입사 토글)와 별개로 실제 삭제 여부. true면 is_active와 무관하게 목록에서 항상 숨김
    @Column(name = "is_deleted", nullable = false)
    private boolean isDeleted;

    // 매장 생성 시 자동으로 만들어지는 사장 본인의 행은 등록한 사람이 없어 null로 남음(소급 적용 안 함)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_shop_user_id")
    private ShopUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_shop_user_id")
    private ShopUser updatedBy;

    // 프로필 사진(V2) — User와 동일한 패턴: S3 객체 키만 저장, 조회할 때마다 presigned URL로 새로
    // 발급함. 기본 제공 이미지(profile-image/default/...)를 고르거나 직접 올린 이미지일 수 있음
    @Column(name = "profile_image_key")
    private String profileImageKey;

    // 비밀번호 재설정(V4) — 직원 본인은 셀프서비스가 없고, 사장님/매니저가 직원관리 화면에서
    // 대신 트리거해줌(StaffService.resetStaffPassword). User의 재설정 토큰과 같은 메커니즘이고,
    // 공개 엔드포인트인 /auth/reset-password가 토큰으로 User/ShopUser 둘 다 찾아봄
    @Column(name = "password_reset_token")
    private String passwordResetToken;

    @Column(name = "password_reset_expires_at")
    private OffsetDateTime passwordResetExpiresAt;

    @PrePersist
    void prePersist() {
        this.joinedAt = OffsetDateTime.now();
    }

    @Builder
    private ShopUser(Shop shop, User user, String email, String password, String name, String phone,
                      Role role, ShopUser createdBy) {
        this.shop = shop;
        this.user = user;
        this.email = email;
        this.password = password;
        this.name = name;
        this.phone = phone;
        this.role = role;
        this.isActive = true;
        this.isDeleted = false;
        this.createdBy = createdBy;
        this.updatedBy = createdBy;
    }

    public void deactivate() {
        this.isActive = false;
        this.leftAt = OffsetDateTime.now();
    }

    public void activate() {
        this.isActive = true;
        this.leftAt = null;
    }

    public void changeRole(Role role) {
        this.role = role;
    }

    public void changeName(String name) {
        this.name = name;
    }

    public void updatePhone(String phone) {
        this.phone = phone;
    }

    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
    }

    public void markUpdatedBy(ShopUser updatedBy) {
        this.updatedBy = updatedBy;
    }

    public void changeProfileImage(String profileImageKey) {
        this.profileImageKey = profileImageKey;
    }

    public void issuePasswordResetToken(String token, OffsetDateTime expiresAt) {
        this.passwordResetToken = token;
        this.passwordResetExpiresAt = expiresAt;
    }

    public void clearPasswordResetToken() {
        this.passwordResetToken = null;
        this.passwordResetExpiresAt = null;
    }

    // 예약/매출 이력이 shop_user_id를 참조하므로 하드 삭제 대신 is_deleted 플래그 처리
    public void delete() {
        this.isDeleted = true;
    }
}
