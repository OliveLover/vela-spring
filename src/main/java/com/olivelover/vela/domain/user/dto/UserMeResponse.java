package com.olivelover.vela.domain.user.dto;

import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;

import java.time.OffsetDateTime;
import java.util.UUID;

public record UserMeResponse(
        UUID userId,
        String email,
        String name,
        String phone,
        Role role,
        String pictureUrl,
        OffsetDateTime lastSeenChangelogAt
) {
    public static UserMeResponse from(User user, String pictureUrl) {
        return new UserMeResponse(user.getId(), user.getEmail(), user.getName(), user.getPhone(), user.getRole(), pictureUrl, user.getLastSeenChangelogAt());
    }
}
