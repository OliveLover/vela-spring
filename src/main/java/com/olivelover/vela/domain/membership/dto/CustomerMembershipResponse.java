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
        boolean isExpired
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
                membership.isExpired()
        );
    }
}
