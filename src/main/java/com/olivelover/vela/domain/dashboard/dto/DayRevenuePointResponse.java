package com.olivelover.vela.domain.dashboard.dto;

// 월별 대시보드의 일별 매출 추이 그래프용 — thisAmount/lastAmount는 그 달에 실제로 존재하는
// 날짜까지만 채워지고, 월마다 일수가 달라(28~31일) 짧은 쪽은 없는 날짜부터 null로 남음
public record DayRevenuePointResponse(int day, Integer thisAmount, Integer lastAmount) {
}
