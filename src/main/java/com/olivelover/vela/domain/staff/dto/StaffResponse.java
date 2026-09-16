package com.olivelover.vela.domain.staff.dto;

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
        OffsetDateTime createdAt
) {
}
