package com.olivelover.vela.domain.admin.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record UpsertTutorialRequest(
        @NotBlank(message = "경로를 입력해주세요.") String routePath,
        @NotBlank(message = "제목을 입력해주세요.") String title,
        @NotEmpty(message = "스텝을 1개 이상 추가해주세요.") @Valid List<TutorialStepRequest> steps
) {
}
