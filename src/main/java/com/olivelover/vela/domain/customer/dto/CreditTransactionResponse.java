package com.olivelover.vela.domain.customer.dto;

import com.olivelover.vela.domain.customer.entity.CreditTransaction;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record CreditTransactionResponse(
        UUID transactionId,
        UUID bookingId,
        int amount,
        int balanceAfter,
        String note,
        String method,
        OffsetDateTime createdAt
) {
    public static CreditTransactionResponse from(CreditTransaction transaction) {
        return new CreditTransactionResponse(
                transaction.getId(),
                transaction.getBooking() != null ? transaction.getBooking().getId() : null,
                transaction.getAmount(),
                transaction.getBalanceAfter(),
                transaction.getNote(),
                transaction.getMethod() != null ? transaction.getMethod().name() : null,
                transaction.getCreatedAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime()
        );
    }
}
