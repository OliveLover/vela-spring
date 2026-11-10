package com.olivelover.vela.domain.notification.entity;

import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

// 헤더 종모양 알림 피드에 쓰이는 "같은 매장에서 누가 뭘 했는지" 한 줄 기록. actorName은
// 조회 때마다 shopUser를 join하지 않도록, 그리고 나중에 그 직원이 삭제돼도 기록이 남도록
// 생성 시점에 그대로 복사해둔 값(2026-11-10)
@Getter
@Entity
@Table(name = "shop_activities")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShopActivity extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_shop_user_id")
    private ShopUser actor;

    @Column(name = "actor_name", nullable = false, length = 50)
    private String actorName;

    @Column(name = "message", nullable = false, length = 255)
    private String message;

    // 알림 클릭 시 해당 화면으로 바로 이동시키기 위한 대상 정보 — targetDate는 예약/그룹
    // 타입에서만 의미 있음(캘린더를 그 날짜로 바로 넘기기 위함), 그 외 타입은 null(2026-11-10)
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = 30)
    private ShopActivityTargetType targetType;

    @Column(name = "target_id")
    private UUID targetId;

    @Column(name = "target_date")
    private LocalDate targetDate;

    @Builder
    private ShopActivity(Shop shop, ShopUser actor, String actorName, String message,
                          ShopActivityTargetType targetType, UUID targetId, LocalDate targetDate) {
        this.shop = shop;
        this.actor = actor;
        this.actorName = actorName;
        this.message = message;
        this.targetType = targetType;
        this.targetId = targetId;
        this.targetDate = targetDate;
    }
}
