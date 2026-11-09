package com.olivelover.vela.domain.staff.dto;

import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.user.entity.Role;

import java.time.OffsetDateTime;
import java.util.UUID;

public record StaffResponse(
        UUID shopUserId,
        UUID userId,
        String name,
        String email,
        String phone,
        Role role,
        boolean isActive,
        OffsetDateTime createdAt,
        String createdByName,
        String updatedByName,
        String pictureUrl,
        // 비밀번호 재설정 메일 재발송 쿨다운을 프론트가 모달을 닫았다 열어도 정확히 다시
        // 계산할 수 있게(서버가 아는 값을 그대로 내려줌 — 2026-11-10)
        OffsetDateTime passwordResetExpiresAt
) {
    public static StaffResponse from(ShopUser shopUser, String pictureUrl) {
        return new StaffResponse(
                shopUser.getId(),
                shopUser.getUser() != null ? shopUser.getUser().getId() : null,
                shopUser.getName(),
                shopUser.getEmail(),
                shopUser.getPhone(),
                shopUser.getRole(),
                shopUser.isActive(),
                shopUser.getCreatedAt(),
                shopUser.getCreatedBy() != null ? shopUser.getCreatedBy().getName() : null,
                shopUser.getUpdatedBy() != null ? shopUser.getUpdatedBy().getName() : null,
                pictureUrl,
                shopUser.getPasswordResetExpiresAt()
        );
    }
}
