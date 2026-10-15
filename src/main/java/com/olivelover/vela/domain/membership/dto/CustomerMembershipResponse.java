package com.olivelover.vela.domain.membership.dto;

import com.olivelover.vela.domain.membership.entity.CustomerMembership;
import com.olivelover.vela.domain.membership.entity.MembershipType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CustomerMembershipResponse(
        UUID membershipId,
        String name,
        MembershipType type,
        UUID serviceId,
        String serviceName,
        Integer totalAmount,
        Integer remainingAmount,
        Integer totalCount,
        Integer remainingCount,
        int pricePaid,
        String paymentMethod,
        OffsetDateTime purchasedAt,
        OffsetDateTime expiresAt,
        boolean isExpired,
        // 환불 관련(2026-10-14) — 결제 모달의 회원권 차감 피커에서 환불된 회원권을 제외하는 용도
        OffsetDateTime refundedAt,
        boolean isRefunded,
        UUID checkoutId
) {
    public static CustomerMembershipResponse from(CustomerMembership membership) {
        return new CustomerMembershipResponse(
                membership.getId(),
                membership.getName(),
                membership.getType(),
                membership.getService() != null ? membership.getService().getId() : null,
                membership.getService() != null ? membership.getService().getName() : null,
                membership.getTotalAmount(),
                membership.getRemainingAmount(),
                membership.getTotalCount(),
                membership.getRemainingCount(),
                membership.getPricePaid(),
                membership.getPaymentMethod() != null ? membership.getPaymentMethod().name() : null,
                membership.getPurchasedAt(),
                membership.getExpiresAt(),
                membership.isExpired(),
                membership.getRefundedAt(),
                membership.isRefunded(),
                membership.getCheckoutId()
        );
    }
}
