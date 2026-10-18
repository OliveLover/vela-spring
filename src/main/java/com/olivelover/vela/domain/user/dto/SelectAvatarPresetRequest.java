package com.olivelover.vela.domain.user.dto;

import jakarta.validation.constraints.NotBlank;

public record SelectAvatarPresetRequest(
        @NotBlank(message = "프로필 사진을 선택해주세요.")
        String key
) {
}
