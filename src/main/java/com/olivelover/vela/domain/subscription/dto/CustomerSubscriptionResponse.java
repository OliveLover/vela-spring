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
        List<CustomerSubscriptionItemResponse> items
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
                items.stream().map(CustomerSubscriptionItemResponse::from).toList()
        );
    }
}
