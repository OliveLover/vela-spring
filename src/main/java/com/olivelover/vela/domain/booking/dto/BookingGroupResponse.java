package com.olivelover.vela.domain.booking.dto;

import java.util.List;
import java.util.UUID;

public record BookingGroupResponse(
        UUID groupId,
        List<BookingResponse> bookings,
        // 그룹 자체의 카드/현금/계좌이체 결제 내역(예약별로 안 쪼개짐) — 결제 전이거나 아직
        // 결제 내역이 없는 그룹 생성 응답에서는 빈 리스트로 내려감
        List<PaymentLineItemResponse> payments
) {
}
