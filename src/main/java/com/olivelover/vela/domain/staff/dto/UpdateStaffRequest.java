package com.olivelover.vela.domain.staff.dto;

import com.olivelover.vela.domain.user.entity.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpdateStaffRequest(
        @NotBlank(message = "이름을 입력해주세요.")
        String name,

        String phone,

        @NotNull(message = "역할을 선택해주세요.")
        Role role,

        boolean isActive
) {
}
