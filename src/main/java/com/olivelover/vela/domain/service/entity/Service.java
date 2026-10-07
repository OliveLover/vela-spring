package com.olivelover.vela.domain.service.entity;

import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Getter
@Entity
@Table(name = "services")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Service extends BaseTimeEntity {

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

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    // is_active(토글, 계속 노출)와 별개로 실제 삭제 여부. true면 is_active와 무관하게 목록에서 항상 숨김
    @Column(name = "is_deleted", nullable = false)
    private boolean isDeleted;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_shop_user_id")
    private ShopUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_shop_user_id")
    private ShopUser updatedBy;

    @Builder
    private Service(Shop shop, String name, int price, int durationMinutes, ShopUser createdBy) {
        this.shop = shop;
        this.name = name;
        this.price = price;
        this.durationMinutes = durationMinutes;
        this.isActive = true;
        this.isDeleted = false;
        this.createdBy = createdBy;
        this.updatedBy = createdBy;
    }

    public void update(String name, int price, int durationMinutes, boolean isActive, ShopUser updatedBy) {
        this.name = name;
        this.price = price;
        this.durationMinutes = durationMinutes;
        this.isActive = isActive;
        this.updatedBy = updatedBy;
    }

    // 예약 이력이 있을 수 있어 하드 삭제 대신 is_deleted 플래그 처리 (booking_services에 이름/가격 스냅샷이 남아 이력은 보존됨)
    public void delete() {
        this.isDeleted = true;
        this.isActive = false;
    }
}
