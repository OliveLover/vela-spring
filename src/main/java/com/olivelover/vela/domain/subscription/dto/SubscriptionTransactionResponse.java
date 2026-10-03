package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.subscription.entity.SubscriptionTransaction;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SubscriptionTransactionResponse(
        UUID transactionId,
        UUID bookingId,
        int amount,
        int balanceAfter,
        String note,
        OffsetDateTime createdAt
) {
    public static SubscriptionTransactionResponse from(SubscriptionTransaction transaction) {
        return new SubscriptionTransactionResponse(
                transaction.getId(),
                transaction.getBooking() != null ? transaction.getBooking().getId() : null,
                transaction.getAmount(),
                transaction.getBalanceAfter(),
                transaction.getNote(),
                transaction.getCreatedAt()
        );
    }
}
