package com.olivelover.vela.domain.subscription.dto;

import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;

// "회원권·구독 조정" 화면에서 구독의 유효기간을 직접 조정 — 회원권과 달리 구독은 무기한이 없어서
// null 불가(@NotNull)
public record UpdateCustomerSubscriptionRequest(
        @NotNull(message = "유효기간을 입력해주세요.")
        OffsetDateTime expiresAt
) {
}
