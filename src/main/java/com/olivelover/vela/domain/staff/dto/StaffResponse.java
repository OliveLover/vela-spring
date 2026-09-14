package com.olivelover.vela.domain.staff.dto;

import com.olivelover.vela.domain.user.entity.Role;

import java.util.UUID;

public record StaffResponse(
        UUID shopUserId,
        UUID userId,
        String name,
        String email,
        Role role,
        boolean isActive
) {
}
