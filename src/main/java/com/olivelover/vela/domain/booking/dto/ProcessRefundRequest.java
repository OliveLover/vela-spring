package com.olivelover.vela.domain.booking.dto;

import jakarta.validation.Valid;

import java.util.List;

public record ProcessRefundRequest(

        // 카드/현금/계좌이체로 돌려줄 결제수단별 금액 — 직원이 직접 고름(원래 낸 수단과 다르게
        // 줄 수도 있고, 금액도 원래 결제분 전액이 아니라 일부만 돌려줄 수도 있음). 합계는 그
        // 예약이 실제로 받은 카드/현금/계좌이체 합계(booking_payments)를 넘을 수 없음
        @Valid
        List<PaymentLineItemRequest> refunds,

        // 선결제(크레딧)로 낸 분 중 고객 잔액으로 다시 적립할 금액 — 생략하면 그 예약이 썼던
        // 크레딧 전액을 돌려줌(기본값). 매장 정책에 따라 줄이거나 0으로 보낼 수 있음
        Integer creditRefundAmount,

        String note
) {
}
