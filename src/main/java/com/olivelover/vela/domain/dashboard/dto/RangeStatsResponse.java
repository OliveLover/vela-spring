package com.olivelover.vela.domain.dashboard.dto;

import java.util.List;

// 대시보드 "기간 조회"(달력에서 범위 지정, 2026-11-20) — day/month/year 탭과 별개로, 임의의
// 시작~종료일 범위에 대한 집계만 돌려주는 전용 응답
public record RangeStatsResponse(
        String from,
        String to,
        int bookingCount,
        int newCustomerCount,
        int consultationCount,
        int cancelledCount,
        int noshowCount,
        int visitedCustomerCount,
        int revenue,
        int unpaidAmount,
        List<PaymentMethodTotalResponse> paymentMethodTotals,
        List<ServicePopularityResponse> servicePopularity
) {
}
