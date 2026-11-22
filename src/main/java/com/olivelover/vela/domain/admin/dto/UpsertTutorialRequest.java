package com.olivelover.vela.domain.admin.dto;

import jakarta.validation.constraints.NotBlank;

public record UpsertTutorialRequest(
        @NotBlank(message = "경로를 입력해주세요.") String routePath,
        @NotBlank(message = "제목을 입력해주세요.") String title,
        @NotBlank(message = "내용을 입력해주세요.") String content
) {
}
