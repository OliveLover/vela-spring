package com.olivelover.vela.domain.dashboard.dto;

// 연별 대시보드의 월별 방문 고객수 그래프용 — 1~12월 항상 12개 고정, referenceDate가 속한
// 연도 하나치(여러 연도를 겹쳐 보려면 프론트가 연도별로 이 엔드포인트를 각각 호출해서 합침)
public record MonthCountPointResponse(int month, int count) {
}
