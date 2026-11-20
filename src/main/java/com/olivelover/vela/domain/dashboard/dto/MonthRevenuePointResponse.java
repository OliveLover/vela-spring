package com.olivelover.vela.domain.dashboard.dto;

// 연별 대시보드의 월별 매출 그래프용 — 1~12월 항상 12개 고정, referenceDate가 속한 연도 하나치.
// 여러 연도를 겹쳐 보고 싶으면 프론트가 연도별로 이 엔드포인트를 각각 호출해서 합침(2026-11-18)
public record MonthRevenuePointResponse(int month, int amount) {
}
