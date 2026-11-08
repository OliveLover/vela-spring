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
        String pictureUrl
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
                pictureUrl
        );
    }
}
