package com.olivelover.vela.domain.auth.dto;

import com.olivelover.vela.domain.user.entity.Role;

import java.util.UUID;

public record SignupResponse(
        UUID shopUserId,
        UUID userId,
        String email,
        String name,
        Role role,
        UUID shopId,
        String accessToken,
        String refreshToken
) {
}
