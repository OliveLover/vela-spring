package com.olivelover.vela.domain.membership.dto;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

// 상품(MembershipPlan)을 그대로 구매하는 요청 — 가격/충전량은 상품 값을 스냅샷으로 복사해서 씀.
// 수납 화면에서 여러 결제수단으로 나눠 낼 수 있어서(카드 일부 + 현금 일부 등) payments 배열로
// 받음 — 합계가 상품 가격과 정확히 같아야 함(검증은 서비스 레이어에서)
public record PurchaseMembershipRequest(
        @NotNull(message = "회원권 상품을 선택해주세요.")
        UUID planId,

        @NotEmpty(message = "결제 내역을 입력해주세요.")
        @Valid
        List<PaymentLineItemRequest> payments,

        // 수납 처리(CheckoutPage)에서 예약/구독/크레딧과 한 번에 묶어 결제했을 때만 프론트가 보냄 —
        // 일반 구매는 null
        UUID checkoutId
) {
}
