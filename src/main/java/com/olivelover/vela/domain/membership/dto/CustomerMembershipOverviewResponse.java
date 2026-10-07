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
        String updatedByName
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
                membership.getUpdatedBy() != null ? membership.getUpdatedBy().getUser().getName() : null
        );
    }
}
