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
        List<DayCountPointResponse> dailyVisitedCustomerTrend,
        List<MonthRevenuePointResponse> monthlyRevenueTrend,
        Integer yearRevenue,
        Integer yearBookingCount,
        Integer yearNewCustomerCount,
        List<PaymentMethodTotalResponse> yearPaymentMethodTotals,
        Integer yearConsultationCount,
        Integer yearCancelledCount,
        Integer yearNoshowCount,
        Integer yearVisitedCustomerCount,
        List<MonthCountPointResponse> monthlyVisitedCustomerTrend,
        // 월별 탭 요약카드용(2026-11-20, 연별 탭과 같은 패턴을 그 달 범위로) — 기존
        // monthRevenue/newCustomerCountThisMonth 등은 "지금 이 순간 실제 이번 달" 고정이라
        // 건드리지 않고, refDate가 가리키는 달 전용 필드를 새로 추가함
        Integer monthStatBookingCount,
        Integer monthStatNewCustomerCount,
        List<PaymentMethodTotalResponse> monthStatPaymentMethodTotals,
        Integer monthStatConsultationCount,
        Integer monthStatCancelledCount,
        Integer monthStatNoshowCount,
        Integer monthStatVisitedCustomerCount,
        Integer monthStatRevenue
) {
}
