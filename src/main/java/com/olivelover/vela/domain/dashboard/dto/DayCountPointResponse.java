package com.olivelover.vela.domain.dashboard.dto;

// 월별 대시보드의 일별 방문 고객수 추이 그래프용(2026-11-20) — DayRevenuePointResponse와 같은
// 패턴, thisCount/lastCount는 그 달에 실제로 존재하는 날짜까지만 채워지고 짧은 달 쪽은 null
public record DayCountPointResponse(int day, Integer thisCount, Integer lastCount) {
}
