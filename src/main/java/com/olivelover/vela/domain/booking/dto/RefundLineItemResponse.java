package com.olivelover.vela.domain.booking.dto;

import com.olivelover.vela.domain.booking.entity.BookingGroupRefund;
import com.olivelover.vela.domain.booking.entity.BookingRefund;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record RefundLineItemResponse(
        UUID refundId,
        String method,
        int amount,
        String refundedByName,
        String note,
        OffsetDateTime refundedAt
) {
    public static RefundLineItemResponse from(BookingRefund refund) {
        return new RefundLineItemResponse(
                refund.getId(),
                refund.getMethod().name(),
                refund.getAmount(),
                refund.getRefundedBy() != null ? refund.getRefundedBy().getUser().getName() : null,
                refund.getNote(),
                refund.getCreatedAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime()
        );
    }

    public static RefundLineItemResponse from(BookingGroupRefund refund) {
        return new RefundLineItemResponse(
                refund.getId(),
                refund.getMethod().name(),
                refund.getAmount(),
                refund.getRefundedBy() != null ? refund.getRefundedBy().getUser().getName() : null,
                refund.getNote(),
                refund.getCreatedAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime()
        );
    }
}
