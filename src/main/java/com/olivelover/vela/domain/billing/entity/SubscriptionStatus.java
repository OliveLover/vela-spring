package com.olivelover.vela.domain.billing.entity;

// 아직 결제 연동 전이라 전부 관리자가 수동으로 바꿈 — 과금/결제와 자동 연동되는 상태 전이는 없음
public enum SubscriptionStatus {
    TRIALING,
    ACTIVE,
    PAUSED,
    CANCELLED
}
