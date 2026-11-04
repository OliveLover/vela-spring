package com.olivelover.vela.domain.membership.entity;

import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// 매장이 파는 회원권 상품(템플릿) — 서비스 관리와 같은 패턴(is_active 토글 + is_deleted 소프트삭제)
@Getter
@Entity
@Table(name = "membership_plans")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MembershipPlan extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10)
    private MembershipType type;

    // COUNT 타입만 필수
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id")
    private Service service;

    @Column(name = "price", nullable = false)
    private int price;

    @Column(name = "granted_amount")
    private Integer grantedAmount;

    @Column(name = "granted_count")
    private Integer grantedCount;

    // 구매일로부터 유효 일수. null이면 무기한
    @Column(name = "valid_days")
    private Integer validDays;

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
    private MembershipPlan(Shop shop, String name, MembershipType type, Service service, int price,
                            Integer grantedAmount, Integer grantedCount, Integer validDays, ShopUser createdBy) {
        this.shop = shop;
        this.name = name;
        this.type = type;
        this.service = service;
        this.price = price;
        this.grantedAmount = grantedAmount;
        this.grantedCount = grantedCount;
        this.validDays = validDays;
        this.isActive = true;
        this.isDeleted = false;
        this.createdBy = createdBy;
        this.updatedBy = createdBy;
    }

    public void update(String name, Service service, int price, Integer grantedAmount, Integer grantedCount,
                        Integer validDays, boolean isActive, ShopUser updatedBy) {
        this.name = name;
        this.service = service;
        this.price = price;
        this.grantedAmount = grantedAmount;
        this.grantedCount = grantedCount;
        this.validDays = validDays;
        this.isActive = isActive;
        this.updatedBy = updatedBy;
    }

    // 이미 판매된 회원권(customer_memberships)엔 스냅샷이 남아있어 이력은 보존됨
    public void delete() {
        this.isDeleted = true;
        this.isActive = false;
    }

    // 연결된 서비스가 비활성화/삭제될 때 연쇄적으로 비활성화(ServiceService에서 호출) — 서비스가
    // 사라지면 이 횟수형 회원권은 더 못 팔아야 하므로. 이미 산 고객의 잔여 횟수는 영향 없음(그
    // 고객의 CustomerMembership은 별도 service FK 스냅샷을 가지고 있어 계속 유효)
    public void deactivateDueToServiceChange(ShopUser updatedBy) {
        this.isActive = false;
        this.updatedBy = updatedBy;
    }
}
