package com.olivelover.vela.domain.booking.dto;

import com.olivelover.vela.domain.booking.entity.BookingGroupPayment;
import com.olivelover.vela.domain.booking.entity.BookingPayment;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record PaymentLineItemResponse(
        UUID paymentId,
        String method,
        int amount,
        OffsetDateTime paidAt
) {
    public static PaymentLineItemResponse from(BookingPayment payment) {
        return new PaymentLineItemResponse(
                payment.getId(),
                payment.getMethod().name(),
                payment.getAmount(),
                payment.getCreatedAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime()
        );
    }

    public static PaymentLineItemResponse from(BookingGroupPayment payment) {
        return new PaymentLineItemResponse(
                payment.getId(),
                payment.getMethod().name(),
                payment.getAmount(),
                payment.getCreatedAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime()
        );
    }
}
