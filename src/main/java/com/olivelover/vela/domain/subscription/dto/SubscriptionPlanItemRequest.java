package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.subscription.entity.CycleUnit;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

// 구독 상품 한 줄 — "이 서비스는 주기(주/월)당 몇 회"
public record SubscriptionPlanItemRequest(
        @NotNull(message = "서비스를 선택해주세요.")
        UUID serviceId,

        @NotNull(message = "주기당 횟수를 입력해주세요.")
        @Min(value = 1, message = "주기당 횟수는 1 이상이어야 합니다.")
        Integer countPerCycle,

        @NotNull(message = "주기를 선택해주세요.")
        CycleUnit cycleUnit
) {
}
