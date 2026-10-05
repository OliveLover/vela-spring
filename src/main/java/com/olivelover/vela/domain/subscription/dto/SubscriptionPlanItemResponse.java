package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.subscription.entity.CycleUnit;
import com.olivelover.vela.domain.subscription.entity.SubscriptionItemType;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;

import java.util.UUID;

public record SubscriptionPlanItemResponse(
        UUID itemId,
        UUID serviceId,
        String serviceName,
        SubscriptionItemType type,
        Integer countPerCycle,
        Integer amountPerCycle,
        CycleUnit cycleUnit,
        boolean allowRollover,
        Integer rolloverCapAmount
) {
    public static SubscriptionPlanItemResponse from(SubscriptionPlanItem item) {
        return new SubscriptionPlanItemResponse(
                item.getId(),
                item.getService() != null ? item.getService().getId() : null,
                item.getDisplayName(),
                item.getType(),
                item.getCountPerCycle(),
                item.getAmountPerCycle(),
                item.getCycleUnit(),
                item.isAllowRollover(),
                item.getRolloverCapAmount()
        );
    }
}
