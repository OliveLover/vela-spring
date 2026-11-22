package com.olivelover.vela.domain.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record UpdateChangelogEntryRequest(
        @NotBlank(message = "버전을 입력해주세요.") String version,
        @NotBlank(message = "제목을 입력해주세요.") String title,
        @NotBlank(message = "설명을 입력해주세요.") String description,
        @NotNull(message = "릴리즈일을 입력해주세요.") LocalDate releasedAt
) {
}
