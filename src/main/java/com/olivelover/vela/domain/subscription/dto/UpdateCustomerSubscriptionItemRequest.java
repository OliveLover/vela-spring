package com.olivelover.vela.domain.subscription.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

// "회원권·구독 조정" 화면에서 구독 항목의 남은 금액/횟수를 직접 조정 — 타입(AMOUNT/COUNT)에
// 맞는 필드는 서비스 레이어가 항목 자신의 type을 보고 알아서 반영함
public record UpdateCustomerSubscriptionItemRequest(
        @NotNull(message = "남은 금액/횟수를 입력해주세요.")
        @Min(value = 0, message = "0 이상이어야 합니다.")
        Integer remainingValue
) {
}
