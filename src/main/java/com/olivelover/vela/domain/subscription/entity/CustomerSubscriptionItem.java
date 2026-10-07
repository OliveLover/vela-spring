package com.olivelover.vela.domain.subscription.entity;

import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

// 고객이 산 구독 안에서 서비스 하나의 현재 상태(스냅샷 + 남은 금액/횟수 + 다음 리필 시점).
// 횟수형은 항상 이월 없음 — 리필 시점이 되면 remaining_count를 count_per_cycle로 그대로
// 덮어씀(누적 안 함). 금액형은 상품에서 정한 allowRollover에 따라 이월 없음(횟수형과 동일) 또는
// 이월 있음(remaining_amount = amount_per_cycle + min(이전 잔액, rollover_cap_amount), 상한 있어서
// 무한히 안 쌓임)으로 갈림. 별도 배치/스케줄러 없이, 조회/사용 시점마다 refillIfDue()로 지연 계산함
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

    @Column(name = "allow_rollover", nullable = false)
    private boolean allowRollover;

    @Column(name = "rollover_cap_amount")
    private Integer rolloverCapAmount;

    @Column(name = "remaining_count")
    private Integer remainingCount;

    @Column(name = "remaining_amount")
    private Integer remainingAmount;

    @Column(name = "next_refill_at", nullable = false)
    private OffsetDateTime nextRefillAt;

    // 남은 금액/횟수를 수동 조정했을 때 누가 고쳤는지 — 자동 리필(refillIfDue)/예약 사용(adjustRemaining)은
    // 추적 안 함
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_shop_user_id")
    private ShopUser updatedBy;

    @Builder
    private CustomerSubscriptionItem(CustomerSubscription customerSubscription, Service service, String serviceName,
                                      SubscriptionItemType type, Integer countPerCycle, Integer amountPerCycle,
                                      CycleUnit cycleUnit, boolean allowRollover, Integer rolloverCapAmount,
                                      OffsetDateTime purchasedAt) {
        this.customerSubscription = customerSubscription;
        this.service = service;
        this.serviceName = serviceName;
        this.type = type;
        this.countPerCycle = countPerCycle;
        this.amountPerCycle = amountPerCycle;
        this.cycleUnit = cycleUnit;
        this.allowRollover = allowRollover;
        this.rolloverCapAmount = rolloverCapAmount;
        // 구매 즉시 첫 주기분을 바로 받고, 다음 리필은 한 주기 뒤부터 — 구매 시점엔 이전 주기가
        // 없어서 이월은 적용되지 않음
        if (type == SubscriptionItemType.COUNT) {
            this.remainingCount = countPerCycle;
        } else {
            this.remainingAmount = amountPerCycle;
        }
        this.nextRefillAt = advance(purchasedAt);
    }

    // 지금 시점 기준 리필 시점이 지났으면 remaining을 다시 채우고 다음 리필 시점으로 넘김 — 한참
    // 안 썼으면 여러 주기를 한 번에 건너뛸 수 있는데, 매 주기 경계마다 공식을 한 번씩 적용하니까
    // 이월 있는 금액형도 상한(rolloverCapAmount) 안에서만 움직이고 무한히 안 쌓임. 구독 만료 시점을
    // 넘어서는 리필은 하지 않음. 실제로 한 번이라도 리필됐으면 true(호출한 쪽이 장부에 남기도록)
    public boolean refillIfDue(OffsetDateTime now, OffsetDateTime subscriptionExpiresAt) {
        boolean refilled = false;
        while (!nextRefillAt.isAfter(now) && !nextRefillAt.isAfter(subscriptionExpiresAt)) {
            if (type == SubscriptionItemType.COUNT) {
                this.remainingCount = this.countPerCycle;
            } else if (allowRollover) {
                int before = this.remainingAmount == null ? 0 : this.remainingAmount;
                int cap = this.rolloverCapAmount == null ? 0 : this.rolloverCapAmount;
                this.remainingAmount = this.amountPerCycle + Math.min(before, cap);
            } else {
                this.remainingAmount = this.amountPerCycle;
            }
            this.nextRefillAt = advance(this.nextRefillAt);
            refilled = true;
        }
        return refilled;
    }

    // delta가 음수면 사용(차감), 양수면 되돌림(복구) — 타입에 맞는 필드만 움직이고, 0 밑으로도
    // 이번 주기에 받을 수 있었던 최댓값 위로도 안 넘어가게 clamp
    public void adjustRemaining(int delta) {
        if (type == SubscriptionItemType.COUNT) {
            int ceiling = countPerCycle == null ? 0 : countPerCycle;
            this.remainingCount = clamp((this.remainingCount == null ? 0 : this.remainingCount) + delta, 0, ceiling);
        } else {
            int base = amountPerCycle == null ? 0 : amountPerCycle;
            int cap = allowRollover && rolloverCapAmount != null ? rolloverCapAmount : 0;
            this.remainingAmount = clamp((this.remainingAmount == null ? 0 : this.remainingAmount) + delta, 0, base + cap);
        }
    }

    public int getRemainingValue() {
        return type == SubscriptionItemType.COUNT
                ? (remainingCount == null ? 0 : remainingCount)
                : (remainingAmount == null ? 0 : remainingAmount);
    }

    // "회원권·구독 조정" 화면에서 직원이 남은 금액/횟수를 직접 원하는 값으로 바꿀 때 씀(상한 없음
    // — 예약 차감용 adjustRemaining()과 달리 의도적인 관리자 보정이라 이번 주기 한도를 넘겨도 됨)
    public void setRemainingValue(int newValue) {
        int clamped = Math.max(newValue, 0);
        if (type == SubscriptionItemType.COUNT) {
            this.remainingCount = clamped;
        } else {
            this.remainingAmount = clamped;
        }
    }

    public void markUpdatedBy(ShopUser updatedBy) {
        this.updatedBy = updatedBy;
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }

    private OffsetDateTime advance(OffsetDateTime from) {
        return cycleUnit == CycleUnit.WEEK ? from.plusWeeks(1) : from.plusMonths(1);
    }
}
