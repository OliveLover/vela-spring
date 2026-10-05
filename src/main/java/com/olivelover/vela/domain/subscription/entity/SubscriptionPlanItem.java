package com.olivelover.vela.domain.subscription.entity;

import com.olivelover.vela.domain.service.entity.Service;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

// 구독 상품 한 줄 — "이 서비스는 주기(주/월)당 몇 회(횟수형)" 또는 "얼마(금액형, 서비스 무관)"
// 구성. 한 상품(SubscriptionPlan)에 여러 줄이 달림(예: 큐티클제거 3회/월 + 포인트 30,000원/월).
// 횟수형은 회원권 횟수형처럼 특정 서비스 필수, 금액형은 회원권 금액형처럼 아무 시술에나 쓸 수
// 있어서 서비스가 없고 대신 name으로 직접 이름을 지음. 상품 수정 시 통째로 지우고 다시 만들어서
// (SubscriptionPlanService.updatePlan) 개별 수정/이력 관리가 필요 없어 BaseTimeEntity 안 씀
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

    // COUNT 타입만 사용(필수) — AMOUNT 타입은 서비스에 안 묶이므로 null
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id")
    private Service service;

    // AMOUNT 타입만 사용(필수) — 서비스가 없어서 직접 이름을 입력받음(예: "포인트")
    @Column(name = "name", length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10)
    private SubscriptionItemType type;

    // COUNT 타입만 사용
    @Column(name = "count_per_cycle")
    private Integer countPerCycle;

    // AMOUNT 타입만 사용
    @Column(name = "amount_per_cycle")
    private Integer amountPerCycle;

    @Enumerated(EnumType.STRING)
    @Column(name = "cycle_unit", nullable = false, length = 10)
    private CycleUnit cycleUnit;

    // AMOUNT 타입만 의미 있음 — 꺼져있으면(기본값) 횟수형과 같은 "이월 없음"
    @Column(name = "allow_rollover", nullable = false)
    private boolean allowRollover;

    // allowRollover가 true일 때만 사용 — 다음 주기로 넘어갈 수 있는 최대 금액(무한 누적 방지)
    @Column(name = "rollover_cap_amount")
    private Integer rolloverCapAmount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Builder
    private SubscriptionPlanItem(SubscriptionPlan subscriptionPlan, Service service, String name, SubscriptionItemType type,
                                  Integer countPerCycle, Integer amountPerCycle, CycleUnit cycleUnit,
                                  boolean allowRollover, Integer rolloverCapAmount) {
        this.subscriptionPlan = subscriptionPlan;
        this.service = service;
        this.name = name;
        this.type = type;
        this.countPerCycle = countPerCycle;
        this.amountPerCycle = amountPerCycle;
        this.cycleUnit = cycleUnit;
        this.allowRollover = allowRollover;
        this.rolloverCapAmount = rolloverCapAmount;
        this.createdAt = OffsetDateTime.now();
    }

    // 서비스가 있으면 그 이름, 없으면(금액형) 직접 지은 이름
    public String getDisplayName() {
        return service != null ? service.getName() : name;
    }
}
