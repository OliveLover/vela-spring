package com.olivelover.vela.domain.admin.dto;

import jakarta.validation.constraints.NotBlank;

public record TutorialStepRequest(
        @NotBlank(message = "셀렉터를 입력해주세요.") String selector,
        @NotBlank(message = "스텝 제목을 입력해주세요.") String title,
        @NotBlank(message = "스텝 설명을 입력해주세요.") String content
) {
}
