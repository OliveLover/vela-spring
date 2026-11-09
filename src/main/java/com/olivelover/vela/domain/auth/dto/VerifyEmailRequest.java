package com.olivelover.vela.domain.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record VerifyEmailRequest(
        @NotBlank(message = "인증 토큰이 필요합니다.")
        String token
) {
}
