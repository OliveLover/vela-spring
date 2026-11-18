package com.olivelover.vela.domain.dashboard.dto;

import java.util.List;

public record DashboardResponse(
        int todayBookingCount,
        int todayBookingCountYesterday,
        int monthRevenue,
        int lastMonthRevenue,
        int totalUnpaidAmount,
        int unpaidCustomerCount,
        int newCustomerCountThisMonth,
        int newCustomerCountLastMonth,
        List<MonthlySalesPointResponse> monthlySales,
        List<ServicePopularityResponse> servicePopularity,
        List<StaffTodayStatResponse> staffToday,
        List<StaffTodayStatResponse> consultationToday,
        List<UnpaidCustomerResponse> unpaidCustomers,
        // 2026-11-18 일별/월별/연별 탭 추가 — 아래 필드들은 granularity에 해당하는 것만 채워지고
        // 나머지는 null로 내려감(프론트는 활성 탭에 맞는 필드만 읽음)
        String granularity,
        String referenceDate,
        DailyStatusCountsResponse dailyStatusCounts,
        Integer dailyProgressPercent,
        Integer dayRevenue,
        List<DayRevenuePointResponse> dailyRevenueTrend,
        List<MonthRevenuePointResponse> monthlyRevenueTrend,
        Integer yearRevenue
) {
}
