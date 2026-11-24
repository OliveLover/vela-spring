package com.olivelover.vela.domain.billing.dto;

import com.olivelover.vela.domain.billing.entity.ShopSubscriptionHistory;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SubscriptionHistoryResponse(
        UUID id,
        String previousPlanName,
        String newPlanName,
        String previousStatus,
        String newStatus,
        String reason,
        OffsetDateTime createdAt
) {
    public static SubscriptionHistoryResponse from(ShopSubscriptionHistory history) {
        return new SubscriptionHistoryResponse(
                history.getId(),
                history.getPreviousPlanName(),
                history.getNewPlanName(),
                history.getPreviousStatus(),
                history.getNewStatus(),
                history.getReason(),
                history.getCreatedAt()
        );
    }
}
