package com.olivelover.vela.domain.dashboard.dto;

import java.util.List;

// 매장 전체 매출/미수금 등 민감한 집계가 없는, STAFF 전용 축소 대시보드 — 본인이 담당한
// 오늘 예약/상담만 보여줌(2026-10-19)
public record StaffDashboardResponse(
        List<StaffTodayBookingResponse> todayBookings,
        List<StaffTodayConsultationResponse> todayConsultations
) {
}
