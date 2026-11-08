package com.olivelover.vela.domain.staff.dto;

import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.user.entity.Role;

import java.util.UUID;

public record StaffMeResponse(
        UUID shopUserId,
        String email,
        String name,
        String phone,
        Role role,
        String pictureUrl
) {
    public static StaffMeResponse from(ShopUser shopUser, String pictureUrl) {
        return new StaffMeResponse(
                shopUser.getId(),
                shopUser.getEmail(),
                shopUser.getName(),
                shopUser.getPhone(),
                shopUser.getRole(),
                pictureUrl
        );
    }
}
