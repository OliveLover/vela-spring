package com.olivelover.vela.domain.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record ProcessPaymentRequest(

        @NotNull(message = "총 금액을 입력해주세요.")
        Integer totalAmount,

        // 이번에 새로 추가할 결제 내역 (카드/현금 등으로 나눠 결제한 각 줄). 새 결제 없이 금액/메모만 고칠 때는 빈 배열.
        @Valid
        List<PaymentLineItemRequest> payments,

        String note
) {
}
