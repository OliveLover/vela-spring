package com.olivelover.vela.domain.auth.dto;

public record ReissueResponse(
        String accessToken,
        String refreshToken
) {
}
