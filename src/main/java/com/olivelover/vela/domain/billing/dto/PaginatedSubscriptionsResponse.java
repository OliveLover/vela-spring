package com.olivelover.vela.domain.billing.dto;

import java.util.List;

public record PaginatedSubscriptionsResponse(
        List<SubscriptionResponse> items,
        long total,
        int page,
        int size
) {
}
