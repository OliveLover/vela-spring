package com.olivelover.vela.domain.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

// 그룹 결제 화면에서 서비스(예약) 한 줄에 해당하는 할인/회원권/구독 선택 — 카드/현금/계좌이체처럼
// "어느 서비스 돈인지 안 가리는" 결제수단은 여기 안 담고 ProcessGroupPaymentRequest.payments()에
// 그룹 전체 합계로 따로 담김(저장된 결제 내역 수정/삭제도 이제 그룹 단위라 ProcessGroupPaymentRequest
// 최상위에 있음 — 예약별로는 더 이상 없음). note는 이 예약 전용 메모.
public record GroupPaymentVisitRequest(

        @NotNull(message = "예약을 선택해주세요.")
        UUID bookingId,

        Integer discountAmount,

        UUID useMembershipId,

        UUID useSubscriptionItemId,

        String note
) {
}
