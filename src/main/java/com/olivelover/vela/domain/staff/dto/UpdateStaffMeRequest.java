package com.olivelover.vela.domain.staff.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateStaffMeRequest(
        @NotBlank(message = "이름을 입력해주세요.")
        String name,

        String phone
) {
}
