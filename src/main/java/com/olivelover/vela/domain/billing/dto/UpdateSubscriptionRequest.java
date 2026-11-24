package com.olivelover.vela.domain.billing.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.LocalDate;
import java.util.UUID;

public record UpdateSubscriptionRequest(
        UUID planId,
        @NotBlank(message = "구독 상태를 선택해주세요.") String status,
        LocalDate currentPeriodStart,
        LocalDate currentPeriodEnd,
        LocalDate cancelledAt,
        String reason
) {
}
