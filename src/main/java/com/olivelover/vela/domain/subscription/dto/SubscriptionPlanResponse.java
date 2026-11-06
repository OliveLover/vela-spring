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
        // 구성 항목 중 하나라도 연결된 서비스가 비활성화/삭제됐는지(items[].serviceInactive 중
        // 하나라도 true면 true). 프론트가 "서비스가 종료되어 못 씁니다" 안내를 보여줄 때 씀
        boolean serviceInactive,
        OffsetDateTime createdAt,
        String createdByName,
        String updatedByName
) {
    public static SubscriptionPlanResponse from(SubscriptionPlan plan, List<SubscriptionPlanItem> items) {
        List<SubscriptionPlanItemResponse> itemResponses = items.stream().map(SubscriptionPlanItemResponse::from).toList();
        return new SubscriptionPlanResponse(
                plan.getId(),
                plan.getName(),
                plan.getPrice(),
                plan.getDurationMonths(),
                itemResponses,
                plan.isActive(),
                itemResponses.stream().anyMatch(SubscriptionPlanItemResponse::serviceInactive),
                plan.getCreatedAt(),
                plan.getCreatedBy() != null ? plan.getCreatedBy().getName() : null,
                plan.getUpdatedBy() != null ? plan.getUpdatedBy().getName() : null
        );
    }
}
