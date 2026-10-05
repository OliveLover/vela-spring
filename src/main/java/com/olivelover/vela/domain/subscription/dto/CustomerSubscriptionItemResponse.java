package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.subscription.entity.CustomerSubscriptionItem;
import com.olivelover.vela.domain.subscription.entity.CycleUnit;
import com.olivelover.vela.domain.subscription.entity.SubscriptionItemType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CustomerSubscriptionItemResponse(
        UUID itemId,
        UUID serviceId,
        String serviceName,
        SubscriptionItemType type,
        Integer countPerCycle,
        Integer amountPerCycle,
        CycleUnit cycleUnit,
        boolean allowRollover,
        Integer rolloverCapAmount,
        Integer remainingCount,
        Integer remainingAmount,
        OffsetDateTime nextRefillAt
) {
    public static CustomerSubscriptionItemResponse from(CustomerSubscriptionItem item) {
        return new CustomerSubscriptionItemResponse(
                item.getId(),
                item.getService() != null ? item.getService().getId() : null,
                item.getServiceName(),
                item.getType(),
                item.getCountPerCycle(),
                item.getAmountPerCycle(),
                item.getCycleUnit(),
                item.isAllowRollover(),
                item.getRolloverCapAmount(),
                item.getRemainingCount(),
                item.getRemainingAmount(),
                item.getNextRefillAt()
        );
    }
}
