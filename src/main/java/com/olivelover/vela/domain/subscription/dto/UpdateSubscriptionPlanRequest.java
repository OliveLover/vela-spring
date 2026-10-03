package com.olivelover.vela.domain.subscription.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

// items는 통째로 교체(개별 추가/삭제 없음) — 이미 팔린 구독(customer_subscription_items)은
// 스냅샷이라 영향 없음
public record UpdateSubscriptionPlanRequest(

        @NotBlank(message = "구독 이름을 입력해주세요.")
        String name,

        @NotNull(message = "판매가를 입력해주세요.")
        @Min(value = 0, message = "판매가는 0 이상이어야 합니다.")
        Integer price,

        @NotNull(message = "유효 개월수를 입력해주세요.")
        @Min(value = 1, message = "유효 개월수는 1 이상이어야 합니다.")
        Integer durationMonths,

        @NotEmpty(message = "서비스를 하나 이상 추가해주세요.")
        @Valid
        List<SubscriptionPlanItemRequest> items,

        boolean isActive
) {
}
