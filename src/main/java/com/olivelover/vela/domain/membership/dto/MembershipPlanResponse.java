package com.olivelover.vela.domain.membership.dto;

import com.olivelover.vela.domain.membership.entity.MembershipPlan;
import com.olivelover.vela.domain.membership.entity.MembershipType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record MembershipPlanResponse(
        UUID planId,
        String name,
        MembershipType type,
        UUID serviceId,
        String serviceName,
        int price,
        Integer grantedAmount,
        Integer grantedCount,
        Integer validDays,
        boolean isActive,
        OffsetDateTime createdAt,
        String createdByName,
        String updatedByName
) {
    public static MembershipPlanResponse from(MembershipPlan plan) {
        return new MembershipPlanResponse(
                plan.getId(),
                plan.getName(),
                plan.getType(),
                plan.getService() != null ? plan.getService().getId() : null,
                plan.getService() != null ? plan.getService().getName() : null,
                plan.getPrice(),
                plan.getGrantedAmount(),
                plan.getGrantedCount(),
                plan.getValidDays(),
                plan.isActive(),
                plan.getCreatedAt(),
                plan.getCreatedBy() != null ? plan.getCreatedBy().getUser().getName() : null,
                plan.getUpdatedBy() != null ? plan.getUpdatedBy().getUser().getName() : null
        );
    }
}
