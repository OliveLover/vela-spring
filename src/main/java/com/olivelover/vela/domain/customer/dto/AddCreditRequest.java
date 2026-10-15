package com.olivelover.vela.domain.customer.dto;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;
import java.util.UUID;

// 수납 화면에서 "지금 N원 선결제로 충전" — 예약과 무관하게 고객 크레딧 잔액에 직접 더함.
// 여러 결제수단으로 나눠 낼 수 있어서 payments 배열로 받음 — 충전 금액 = 합계
public record AddCreditRequest(
        @NotEmpty(message = "결제 내역을 입력해주세요.")
        @Valid
        List<PaymentLineItemRequest> payments,

        // 수납 처리(CheckoutPage)에서 예약/회원권/구독과 한 번에 묶어 결제했을 때만 프론트가 보냄 —
        // 일반 충전은 null
        UUID checkoutId
) {
}
