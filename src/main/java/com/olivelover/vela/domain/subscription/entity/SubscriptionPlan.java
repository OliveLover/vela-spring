package com.olivelover.vela.domain.subscription.entity;

import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// 매장이 파는 정기구독 상품(템플릿) — 서비스/회원권 관리와 같은 패턴(is_active 토글 + is_deleted
// 소프트삭제). 실제 서비스별 주기/횟수 구성은 SubscriptionPlanItem에 따로 있음(한 상품에 여러 개)
@Getter
@Entity
@Table(name = "subscription_plans")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubscriptionPlan extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "price", nullable = false)
    private int price;

    // 구매일로부터 유효 개월수
    @Column(name = "duration_months", nullable = false)
    private int durationMonths;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    @Column(name = "is_deleted", nullable = false)
    private boolean isDeleted;

    @Builder
    private SubscriptionPlan(Shop shop, String name, int price, int durationMonths) {
        this.shop = shop;
        this.name = name;
        this.price = price;
        this.durationMonths = durationMonths;
        this.isActive = true;
        this.isDeleted = false;
    }

    public void update(String name, int price, int durationMonths, boolean isActive) {
        this.name = name;
        this.price = price;
        this.durationMonths = durationMonths;
        this.isActive = isActive;
    }

    // 이미 판매된 구독(customer_subscriptions)엔 스냅샷이 남아있어 이력은 보존됨
    public void delete() {
        this.isDeleted = true;
        this.isActive = false;
    }
}
