package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.subscription.entity.SubscriptionPlan;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record SubscriptionPlanResponse(
        UUID planId,
        String name,
        int price,
        int durationMonths,
        List<SubscriptionPlanItemResponse> items,
        boolean isActive,
        OffsetDateTime createdAt,
        String createdByName,
        String updatedByName
) {
    public static SubscriptionPlanResponse from(SubscriptionPlan plan, List<SubscriptionPlanItem> items) {
        return new SubscriptionPlanResponse(
                plan.getId(),
                plan.getName(),
                plan.getPrice(),
                plan.getDurationMonths(),
                items.stream().map(SubscriptionPlanItemResponse::from).toList(),
                plan.isActive(),
                plan.getCreatedAt(),
                plan.getCreatedBy() != null ? plan.getCreatedBy().getUser().getName() : null,
                plan.getUpdatedBy() != null ? plan.getUpdatedBy().getUser().getName() : null
        );
    }
}
