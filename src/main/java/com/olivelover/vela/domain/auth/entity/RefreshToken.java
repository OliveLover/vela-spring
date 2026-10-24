package com.olivelover.vela.domain.auth.entity;

import com.olivelover.vela.domain.shop.entity.ShopUser;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Entity
@Table(name = "refresh_tokens")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    // 이 로그인 세션의 주체 — OWNER도 가입 시 자기 매장의 ShopUser를 항상 같이 가지므로
    // 모든 세션에 예외 없이 존재함. 매장은 shopUser.getShop()으로 파생되므로 별도 FK 불필요
    // (2026-10-24, User/ShopUser 완전 분리와 함께 user+shop 2개 FK를 이 하나로 통합)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_user_id", nullable = false)
    private ShopUser shopUser;

    @Column(name = "token", nullable = false, unique = true, length = 500)
    private String token;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    @Column(name = "revoked_at")
    private OffsetDateTime revokedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void prePersist() {
        this.createdAt = OffsetDateTime.now();
    }

    @Builder
    private RefreshToken(ShopUser shopUser, String token, OffsetDateTime expiresAt) {
        this.shopUser = shopUser;
        this.token = token;
        this.expiresAt = expiresAt;
    }

    public void revoke() {
        this.revokedAt = OffsetDateTime.now();
    }

    public boolean isRevoked() {
        return this.revokedAt != null;
    }

    public boolean isExpired() {
        return this.expiresAt.isBefore(OffsetDateTime.now());
    }

    public boolean isUsable() {
        return !isRevoked() && !isExpired();
    }
}
