package com.olivelover.vela.domain.customer.dto;

import com.olivelover.vela.domain.customer.entity.CreditTransaction;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

// "수납 이력" 화면의 "선결제 충전" 행용(2026-10-14) — 고객 하나가 아니라 매장 전체 충전 내역을
// 보여줘야 해서 고객 정보를 같이 평탄화해서 내려줌(CustomerMembershipOverviewResponse와 동일 패턴)
public record CreditTransactionOverviewResponse(
        UUID transactionId,
        UUID customerId,
        String customerName,
        String customerPhone,
        int amount,
        int balanceAfter,
        String method,
        String note,
        UUID checkoutId,
        OffsetDateTime createdAt
) {
    public static CreditTransactionOverviewResponse from(CreditTransaction transaction) {
        return new CreditTransactionOverviewResponse(
                transaction.getId(),
                transaction.getCustomer().getId(),
                transaction.getCustomer().getName(),
                transaction.getCustomer().getPhone(),
                transaction.getAmount(),
                transaction.getBalanceAfter(),
                transaction.getMethod() != null ? transaction.getMethod().name() : null,
                transaction.getNote(),
                transaction.getCheckoutId(),
                transaction.getCreatedAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime()
        );
    }
}
