package com.olivelover.vela.domain.admin.dto;

import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.user.entity.Role;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminShopStaffResponse(
        UUID shopUserId,
        String name,
        String email,
        String phone,
        Role role,
        boolean isActive,
        OffsetDateTime joinedAt
) {
    public static AdminShopStaffResponse from(ShopUser shopUser) {
        return new AdminShopStaffResponse(
                shopUser.getId(),
                shopUser.getName(),
                shopUser.getEmail(),
                shopUser.getPhone(),
                shopUser.getRole(),
                shopUser.isActive(),
                shopUser.getJoinedAt()
        );
    }
}
