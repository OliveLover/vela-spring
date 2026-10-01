package com.olivelover.vela.domain.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record ProcessPaymentRequest(

        // 항상 할인 전 원가. 실제 청구액은 totalAmount - discountAmount
        @NotNull(message = "총 금액을 입력해주세요.")
        Integer totalAmount,

        Integer discountAmount,

        // 이번에 새로 추가할 결제 내역 (카드/현금 등으로 나눠 결제한 각 줄). 새 결제 없이 금액/메모만 고칠 때는 빈 배열.
        @Valid
        List<PaymentLineItemRequest> payments,

        // 이미 저장된 결제 내역 중 이번에 고친 줄 / 지운 줄 — 새 결제와 한 번에 같이 반영(전부 한 트랜잭션)
        @Valid
        List<PaymentLineItemUpdateRequest> updatedPayments,

        List<UUID> deletedPaymentIds,

        String note
) {
}
