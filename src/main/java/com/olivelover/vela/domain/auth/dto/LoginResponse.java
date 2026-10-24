package com.olivelover.vela.domain.auth.dto;

import com.olivelover.vela.domain.user.entity.Role;

import java.util.UUID;

public record LoginResponse(
        UUID shopUserId,
        UUID userId,
        String name,
        String email,
        Role role,
        UUID shopId,
        String shopName,
        String accessToken,
        String refreshToken,
        String pictureUrl
) {
}
