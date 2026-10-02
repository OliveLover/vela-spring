package com.olivelover.vela.domain.membership.dto;

import com.olivelover.vela.domain.membership.entity.MembershipTransaction;

import java.time.OffsetDateTime;
import java.util.UUID;

public record MembershipTransactionResponse(
        UUID transactionId,
        UUID bookingId,
        int amount,
        int balanceAfter,
        String note,
        OffsetDateTime createdAt
) {
    public static MembershipTransactionResponse from(MembershipTransaction transaction) {
        return new MembershipTransactionResponse(
                transaction.getId(),
                transaction.getBooking() != null ? transaction.getBooking().getId() : null,
                transaction.getAmount(),
                transaction.getBalanceAfter(),
                transaction.getNote(),
                transaction.getCreatedAt()
        );
    }
}
