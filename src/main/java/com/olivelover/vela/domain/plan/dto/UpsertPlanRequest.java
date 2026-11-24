package com.olivelover.vela.domain.plan.dto;

import jakarta.validation.constraints.NotBlank;

public record UpsertPlanRequest(
        @NotBlank(message = "플랜 이름을 입력해주세요.") String name,
        String description,
        int sortOrder,
        int price,
        int annualPrice,
        Integer maxStaff,
        Integer maxPhotoPerSession,
        boolean isActive,
        boolean isDefault
) {
}
