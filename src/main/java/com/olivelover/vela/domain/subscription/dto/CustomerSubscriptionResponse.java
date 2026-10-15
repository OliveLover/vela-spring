package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.subscription.entity.CustomerSubscription;
import com.olivelover.vela.domain.subscription.entity.CustomerSubscriptionItem;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record CustomerSubscriptionResponse(
        UUID subscriptionId,
        String name,
        int pricePaid,
        String paymentMethod,
        OffsetDateTime purchasedAt,
        OffsetDateTime expiresAt,
        boolean isExpired,
        List<CustomerSubscriptionItemResponse> items,
        // 환불 관련(2026-10-14) — 결제 모달의 구독 차감 피커에서 환불된 구독을 제외하는 용도
        OffsetDateTime refundedAt,
        boolean isRefunded,
        UUID checkoutId
) {
    public static CustomerSubscriptionResponse from(CustomerSubscription subscription, List<CustomerSubscriptionItem> items) {
        return new CustomerSubscriptionResponse(
                subscription.getId(),
                subscription.getName(),
                subscription.getPricePaid(),
                subscription.getPaymentMethod() != null ? subscription.getPaymentMethod().name() : null,
                subscription.getPurchasedAt(),
                subscription.getExpiresAt(),
                subscription.isExpired(),
                items.stream().map(CustomerSubscriptionItemResponse::from).toList(),
                subscription.getRefundedAt(),
                subscription.isRefunded(),
                subscription.getCheckoutId()
        );
    }
}
