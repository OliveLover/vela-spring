package com.olivelover.vela.domain.dashboard.dto;

// 연별 대시보드의 매출 결제수단별 집계 — method는 PaymentMethod enum 이름 그대로(CARD/CASH/TRANSFER)
public record PaymentMethodTotalResponse(String method, int amount) {
}
