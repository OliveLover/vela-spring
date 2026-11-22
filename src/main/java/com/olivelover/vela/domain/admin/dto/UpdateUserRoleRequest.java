package com.olivelover.vela.domain.admin.dto;

import com.olivelover.vela.domain.user.entity.Role;
import jakarta.validation.constraints.NotNull;

public record UpdateUserRoleRequest(
        @NotNull(message = "역할을 선택해주세요.") Role role
) {
}
