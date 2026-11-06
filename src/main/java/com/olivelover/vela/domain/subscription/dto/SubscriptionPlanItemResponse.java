package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.service.entity.Service;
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
        Integer rolloverCapAmount,
        // 연결된 서비스가 비활성화됐거나 삭제됐는지(이 항목만). 금액형(서비스 없음)은 항상 false
        boolean serviceInactive
) {
    public static SubscriptionPlanItemResponse from(SubscriptionPlanItem item) {
        Service service = item.getService();
        return new SubscriptionPlanItemResponse(
                item.getId(),
                service != null ? service.getId() : null,
                item.getDisplayName(),
                item.getType(),
                item.getCountPerCycle(),
                item.getAmountPerCycle(),
                item.getCycleUnit(),
                item.isAllowRollover(),
                item.getRolloverCapAmount(),
                service != null && (!service.isActive() || service.isDeleted())
        );
    }
}
