package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.subscription.entity.CustomerSubscriptionItem;
import com.olivelover.vela.domain.subscription.entity.CycleUnit;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CustomerSubscriptionItemResponse(
        UUID itemId,
        UUID serviceId,
        String serviceName,
        int countPerCycle,
        CycleUnit cycleUnit,
        int remainingCount,
        OffsetDateTime nextRefillAt
) {
    public static CustomerSubscriptionItemResponse from(CustomerSubscriptionItem item) {
        return new CustomerSubscriptionItemResponse(
                item.getId(),
                item.getService() != null ? item.getService().getId() : null,
                item.getServiceName(),
                item.getCountPerCycle(),
                item.getCycleUnit(),
                item.getRemainingCount(),
                item.getNextRefillAt()
        );
    }
}
