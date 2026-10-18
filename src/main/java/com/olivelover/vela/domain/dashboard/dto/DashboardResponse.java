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
        List<UnpaidCustomerResponse> unpaidCustomers
) {
}
