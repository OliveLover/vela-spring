package com.olivelover.vela.domain.dashboard.dto;

public record DailyStatusCountsResponse(
        int confirmedCount,
        int cancelledCount,
        int inProgressCount,
        int paidCount,
        int unpaidCount
) {
}
