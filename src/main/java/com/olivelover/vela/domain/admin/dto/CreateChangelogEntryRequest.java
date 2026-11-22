package com.olivelover.vela.domain.admin.dto;

import com.olivelover.vela.domain.admin.entity.ChangelogType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record CreateChangelogEntryRequest(
        @NotNull(message = "유형을 선택해주세요.") ChangelogType type,
        // UPDATE 타입일 때만 필수 — 서비스 레이어에서 검증(여기선 형식 검증만, @NotBlank 없음)
        String version,
        @NotBlank(message = "제목을 입력해주세요.") String title,
        @NotBlank(message = "설명을 입력해주세요.") String description,
        @NotNull(message = "게시일을 입력해주세요.") LocalDate releasedAt,
        boolean isActive
) {
}
