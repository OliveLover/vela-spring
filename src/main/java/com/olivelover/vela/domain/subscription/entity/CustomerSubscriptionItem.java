package com.olivelover.vela.domain.subscription.entity;

import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

// 고객이 산 구독 안에서 서비스 하나의 현재 상태(스냅샷 + 남은 횟수 + 다음 리필 시점). 이월
// 없음 — 리필 시점이 되면 remaining_count를 count_per_cycle로 그대로 덮어씀(누적 안 함).
// 별도 배치/스케줄러 없이, 조회/사용 시점마다 refillIfDue()로 지연 계산함
@Getter
@Entity
@Table(name = "customer_subscription_items")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerSubscriptionItem extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_subscription_id", nullable = false)
    private CustomerSubscription customerSubscription;

    // 서비스가 나중에 삭제돼도 이 아이템 자체는 영향 없게 이름을 별도로 스냅샷(serviceName)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id")
    private Service service;

    @Column(name = "service_name", nullable = false, length = 100)
    private String serviceName;

    @Column(name = "count_per_cycle", nullable = false)
    private int countPerCycle;

    @Enumerated(EnumType.STRING)
    @Column(name = "cycle_unit", nullable = false, length = 10)
    private CycleUnit cycleUnit;

    @Column(name = "remaining_count", nullable = false)
    private int remainingCount;

    @Column(name = "next_refill_at", nullable = false)
    private OffsetDateTime nextRefillAt;

    @Builder
    private CustomerSubscriptionItem(CustomerSubscription customerSubscription, Service service, String serviceName,
                                      int countPerCycle, CycleUnit cycleUnit, OffsetDateTime purchasedAt) {
        this.customerSubscription = customerSubscription;
        this.service = service;
        this.serviceName = serviceName;
        this.countPerCycle = countPerCycle;
        this.cycleUnit = cycleUnit;
        // 구매 즉시 첫 주기분을 바로 받고, 다음 리필은 한 주기 뒤부터
        this.remainingCount = countPerCycle;
        this.nextRefillAt = advance(purchasedAt);
    }

    // 지금 시점 기준 리필 시점이 지났으면(이월 없이) remaining_count를 count_per_cycle로
    // 되돌리고 다음 리필 시점으로 넘김 — 한참 안 썼으면 여러 주기를 한 번에 건너뛸 수 있는데,
    // 이월이 없어서 매번 그냥 count_per_cycle로 덮어쓰면 됨(쌓이지 않음). 구독 만료 시점을
    // 넘어서는 리필은 하지 않음. 실제로 한 번이라도 리필됐으면 true(호출한 쪽이 장부에 남기도록)
    public boolean refillIfDue(OffsetDateTime now, OffsetDateTime subscriptionExpiresAt) {
        boolean refilled = false;
        while (!nextRefillAt.isAfter(now) && !nextRefillAt.isAfter(subscriptionExpiresAt)) {
            this.remainingCount = this.countPerCycle;
            this.nextRefillAt = advance(this.nextRefillAt);
            refilled = true;
        }
        return refilled;
    }

    public void use() {
        this.remainingCount = Math.max(this.remainingCount - 1, 0);
    }

    // 예약 재수정/삭제로 사용분을 되돌림 — 이월이 없어서 count_per_cycle을 넘지 않게 clamp
    public void restore() {
        this.remainingCount = Math.min(this.remainingCount + 1, this.countPerCycle);
    }

    private OffsetDateTime advance(OffsetDateTime from) {
        return cycleUnit == CycleUnit.WEEK ? from.plusWeeks(1) : from.plusMonths(1);
    }
}
