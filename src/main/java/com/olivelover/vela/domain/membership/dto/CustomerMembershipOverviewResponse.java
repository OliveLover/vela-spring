package com.olivelover.vela.domain.membership.dto;

import com.olivelover.vela.domain.membership.entity.CustomerMembership;
import com.olivelover.vela.domain.membership.entity.MembershipType;

import java.time.OffsetDateTime;
import java.util.UUID;

// 회원권 현황 페이지(매장 전체 조회)용 — 고객 상세의 CustomerMembershipResponse와 거의 같지만
// 어느 고객 건지 알아야 하는 매장 단위 목록이라 고객 정보를 같이 평탄화해서 내려줌
public record CustomerMembershipOverviewResponse(
        UUID membershipId,
        UUID customerId,
        String customerName,
        String customerPhone,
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
        String updatedByName,
        // 환불 관련(2026-10-14) — refundedAt은 상태 컬럼이 따로 없어서 터미널 상태를 나타내는 용도,
        // isRefunded는 프론트가 매번 null 체크 안 하고 바로 쓸 수 있게 미리 계산해서 내려줌
        OffsetDateTime refundedAt,
        boolean isRefunded,
        UUID checkoutId
) {
    public static CustomerMembershipOverviewResponse from(CustomerMembership membership) {
        return new CustomerMembershipOverviewResponse(
                membership.getId(),
                membership.getCustomer().getId(),
                membership.getCustomer().getName(),
                membership.getCustomer().getPhone(),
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
                membership.getUpdatedBy() != null ? membership.getUpdatedBy().getUser().getName() : null,
                membership.getRefundedAt(),
                membership.isRefunded(),
                membership.getCheckoutId()
        );
    }
}
