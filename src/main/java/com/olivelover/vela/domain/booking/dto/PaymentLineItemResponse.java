package com.olivelover.vela.domain.booking.dto;

import com.olivelover.vela.domain.booking.entity.BookingPayment;

import java.time.OffsetDateTime;
import java.time.ZoneId;

public record PaymentLineItemResponse(
        String method,
        int amount,
        OffsetDateTime paidAt
) {
    public static PaymentLineItemResponse from(BookingPayment payment) {
        return new PaymentLineItemResponse(
                payment.getMethod().name(),
                payment.getAmount(),
                payment.getCreatedAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime()
        );
    }
}
