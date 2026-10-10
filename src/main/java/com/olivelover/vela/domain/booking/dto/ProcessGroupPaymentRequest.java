package com.olivelover.vela.domain.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;
import java.util.UUID;

public record ProcessGroupPaymentRequest(

        // 그룹 안의 예약(서비스)별 할인/회원권/구독 선택 — 그룹에 속한 예약 중 지금 결제할 것만
        // 보내면 됨(일부만 취소돼서 결제 대상에서 빠지는 경우 등)
        @NotEmpty(message = "결제할 예약을 선택해주세요.")
        @Valid
        List<GroupPaymentVisitRequest> perBooking,

        // 그룹 전체 합계에 대한 카드/현금/계좌이체 — 예약별로 쪼개지 않고 그룹(BookingGroup)
        // 자신의 결제 내역(booking_group_payments)으로 그대로 저장됨
        @Valid
        List<PaymentLineItemRequest> payments,

        // 이미 저장된 그룹 결제 내역 중 이번에 고친 줄 / 지운 줄(단건 ProcessPaymentRequest의
        // updatedPayments/deletedPaymentIds와 같은 역할 — 그룹 단위로만 존재)
        @Valid
        List<PaymentLineItemUpdateRequest> updatedPayments,

        List<UUID> deletedPaymentIds,

        // 그룹 전체 합계에 대한 선결제 잔액 사용(명시적 선택 시에만)
        Integer applyCreditAmount,

        String note,

        // 그룹 결제 전체를 취소(결제 확인 이전 상태로 되돌림)할 때만 true
        Boolean resetConfirmation
) {
}
