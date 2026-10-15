package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.subscription.entity.SubscriptionRefund;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record SubscriptionRefundLineItemResponse(
        UUID refundId,
        String method,
        int amount,
        String refundedByName,
        String note,
        OffsetDateTime refundedAt
) {
    public static SubscriptionRefundLineItemResponse from(SubscriptionRefund refund) {
        return new SubscriptionRefundLineItemResponse(
                refund.getId(),
                refund.getMethod().name(),
                refund.getAmount(),
                refund.getRefundedBy() != null ? refund.getRefundedBy().getUser().getName() : null,
                refund.getNote(),
                refund.getCreatedAt().atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime()
        );
    }
}
