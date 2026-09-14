package com.olivelover.vela.domain.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record ReissueRequest(

        @NotBlank(message = "refresh_token이 필요합니다.")
        String refreshToken
) {
}
