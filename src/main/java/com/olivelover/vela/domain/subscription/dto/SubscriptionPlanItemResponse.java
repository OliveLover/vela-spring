package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.subscription.entity.CycleUnit;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;

import java.util.UUID;

public record SubscriptionPlanItemResponse(
        UUID itemId,
        UUID serviceId,
        String serviceName,
        int countPerCycle,
        CycleUnit cycleUnit
) {
    public static SubscriptionPlanItemResponse from(SubscriptionPlanItem item) {
        return new SubscriptionPlanItemResponse(
                item.getId(),
                item.getService().getId(),
                item.getService().getName(),
                item.getCountPerCycle(),
                item.getCycleUnit()
        );
    }
}
