package com.olivelover.vela.domain.billing.entity;

import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// 플랜/상태 변경 이력 — 나중에 플랜이 지워지거나 이름이 바뀌어도 기록은 그대로 남도록 이름을
// 문자열 스냅샷으로 저장함(FK 아님), ChangelogEntry 등 이 코드베이스의 감사기록 패턴과 동일
@Getter
@Entity
@Table(name = "shop_subscription_histories")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShopSubscriptionHistory extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_subscription_id", nullable = false)
    private ShopSubscription shopSubscription;

    @Column(name = "previous_plan_name", length = 100)
    private String previousPlanName;

    @Column(name = "new_plan_name", length = 100)
    private String newPlanName;

    @Column(name = "previous_status", length = 20)
    private String previousStatus;

    @Column(name = "new_status", length = 20)
    private String newStatus;

    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    @Builder
    private ShopSubscriptionHistory(ShopSubscription shopSubscription, String previousPlanName, String newPlanName,
                                     String previousStatus, String newStatus, String reason) {
        this.shopSubscription = shopSubscription;
        this.previousPlanName = previousPlanName;
        this.newPlanName = newPlanName;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.reason = reason;
    }
}
