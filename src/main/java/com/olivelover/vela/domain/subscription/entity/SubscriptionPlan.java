package com.olivelover.vela.domain.subscription.entity;

import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_shop_user_id")
    private ShopUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_shop_user_id")
    private ShopUser updatedBy;

    @Builder
    private SubscriptionPlan(Shop shop, String name, int price, int durationMonths, ShopUser createdBy) {
        this.shop = shop;
        this.name = name;
        this.price = price;
        this.durationMonths = durationMonths;
        this.isActive = true;
        this.isDeleted = false;
        this.createdBy = createdBy;
        this.updatedBy = createdBy;
    }

    public void update(String name, int price, int durationMonths, boolean isActive, ShopUser updatedBy) {
        this.name = name;
        this.price = price;
        this.durationMonths = durationMonths;
        this.isActive = isActive;
        this.updatedBy = updatedBy;
    }

    // 이미 판매된 구독(customer_subscriptions)엔 스냅샷이 남아있어 이력은 보존됨
    public void delete() {
        this.isDeleted = true;
        this.isActive = false;
    }

    // 구성 항목 중 하나라도 묶인 서비스가 비활성화/삭제될 때 연쇄적으로 비활성화(ServiceService에서
    // 호출) — 항목 하나만 깨져도 상품 전체를 더 못 팔게 막음(회원권과 같은 원칙, 디자인 논의
    // 결과 "부분 비활성"보다 단순한 전체 비활성을 택함). 이미 산 고객의 구독은 영향 없음(그
    // 고객의 CustomerSubscription/Item은 구매 시점 스냅샷이라 계속 유효)
    public void deactivateDueToServiceChange(ShopUser updatedBy) {
        this.isActive = false;
        this.updatedBy = updatedBy;
    }
}
