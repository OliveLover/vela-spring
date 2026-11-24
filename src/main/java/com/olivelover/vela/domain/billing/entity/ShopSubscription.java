package com.olivelover.vela.domain.billing.entity;

import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

// SaaS 구독 상세(상태/결제주기/기간) — 매장당 정확히 1개(2026-11-23). 플랜 배정 자체는 이
// 엔티티가 들고 있지 않고 여전히 Shop.plan이 유일한 출처 — 두 군데서 플랜을 따로 추적하면
// 어긋날 수 있어서 상태/기간 메타데이터만 이 테이블에 얹음
@Getter
@Entity
@Table(name = "shop_subscriptions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShopSubscription extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false, unique = true)
    private Shop shop;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SubscriptionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_cycle", nullable = false, length = 10)
    private BillingCycle billingCycle;

    @Column(name = "trial_ends_at")
    private LocalDate trialEndsAt;

    @Column(name = "current_period_start")
    private LocalDate currentPeriodStart;

    @Column(name = "current_period_end")
    private LocalDate currentPeriodEnd;

    @Column(name = "cancelled_at")
    private LocalDate cancelledAt;

    @Builder
    private ShopSubscription(Shop shop, SubscriptionStatus status, BillingCycle billingCycle) {
        this.shop = shop;
        this.status = status;
        this.billingCycle = billingCycle;
    }

    public void update(SubscriptionStatus status, LocalDate currentPeriodStart, LocalDate currentPeriodEnd, LocalDate cancelledAt) {
        this.status = status;
        this.currentPeriodStart = currentPeriodStart;
        this.currentPeriodEnd = currentPeriodEnd;
        this.cancelledAt = cancelledAt;
    }
}
