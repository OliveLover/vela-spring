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
        String updatedByName
) {
    public static StaffResponse from(ShopUser shopUser) {
        return new StaffResponse(
                shopUser.getId(),
                shopUser.getUser().getId(),
                shopUser.getUser().getName(),
                shopUser.getUser().getEmail(),
                shopUser.getUser().getPhone(),
                shopUser.getRole(),
                shopUser.isActive(),
                shopUser.getCreatedAt(),
                shopUser.getCreatedBy() != null ? shopUser.getCreatedBy().getUser().getName() : null,
                shopUser.getUpdatedBy() != null ? shopUser.getUpdatedBy().getUser().getName() : null
        );
    }
}
