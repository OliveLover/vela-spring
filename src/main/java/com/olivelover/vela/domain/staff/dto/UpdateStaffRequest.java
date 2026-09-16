package com.olivelover.vela.domain.staff.dto;

import com.olivelover.vela.domain.user.entity.Role;
import jakarta.validation.constraints.NotNull;

public record UpdateStaffRequest(
        String phone,

        @NotNull(message = "역할을 선택해주세요.")
        Role role,

        boolean isActive
) {
}
