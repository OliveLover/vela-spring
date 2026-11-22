package com.olivelover.vela.domain.admin.dto;

import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminUserResponse(
        UUID id,
        String name,
        String email,
        String phone,
        Role role,
        // 소셜 로그인 미구현이라 항상 "EMAIL"
        String provider,
        // OWNER가 소유한 매장 1개 — User/ShopUser 분리 이후론 User가 여러 매장에 걸쳐있을 수
        // 없어서 항상 0개 또는 1개(이 화면에 뜨는 모든 행이 결국 소유자라 ★ 표시는 의미가 없어
        // 뺌 — 2026-11-22)
        String shopsInfo,
        boolean isActive,
        OffsetDateTime createdAt
) {
    public static AdminUserResponse from(User user, String ownedShopName) {
        return new AdminUserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole(),
                "EMAIL",
                ownedShopName,
                user.isActive(),
                user.getCreatedAt()
        );
    }
}
