package com.olivelover.vela.domain.dashboard.dto;

// 연별 대시보드의 월별 매출 비교 그래프용 — 1~12월 항상 12개 고정
public record MonthRevenuePointResponse(int month, int thisAmount, int lastAmount) {
}
