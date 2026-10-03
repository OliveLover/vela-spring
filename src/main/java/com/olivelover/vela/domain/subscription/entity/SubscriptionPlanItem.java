package com.olivelover.vela.domain.subscription.entity;

import com.olivelover.vela.domain.service.entity.Service;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

// 구독 상품 한 줄 — "이 서비스는 주기(주/월)당 몇 회" 구성. 한 상품(SubscriptionPlan)에 여러 줄이
// 달림(예: 큐티클제거 3회/월 + 속눈썹제거 5회/월 + 큐빅아트 1회/주). 상품 수정 시 통째로 지우고
// 다시 만들어서(SubscriptionPlanService.updatePlan) 개별 수정/이력 관리가 필요 없어 BaseTimeEntity 안 씀
@Getter
@Entity
@Table(name = "subscription_plan_items")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubscriptionPlanItem {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subscription_plan_id", nullable = false)
    private SubscriptionPlan subscriptionPlan;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private Service service;

    @Column(name = "count_per_cycle", nullable = false)
    private int countPerCycle;

    @Enumerated(EnumType.STRING)
    @Column(name = "cycle_unit", nullable = false, length = 10)
    private CycleUnit cycleUnit;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Builder
    private SubscriptionPlanItem(SubscriptionPlan subscriptionPlan, Service service, int countPerCycle, CycleUnit cycleUnit) {
        this.subscriptionPlan = subscriptionPlan;
        this.service = service;
        this.countPerCycle = countPerCycle;
        this.cycleUnit = cycleUnit;
        this.createdAt = OffsetDateTime.now();
    }
}
