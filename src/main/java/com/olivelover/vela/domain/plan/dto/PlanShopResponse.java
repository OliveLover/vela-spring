package com.olivelover.vela.domain.plan.dto;

import com.olivelover.vela.domain.shop.entity.Shop;

import java.time.OffsetDateTime;
import java.util.UUID;

// 이 플랜을 구독 중인 매장 목록 — User가 아니라 Shop 기준으로 조회함(플랜은 매장 단위 과금)
public record PlanShopResponse(
        UUID shopId,
        String name,
        String slug,
        String ownerName,
        boolean isActive,
        OffsetDateTime createdAt
) {
    public static PlanShopResponse from(Shop shop) {
        return new PlanShopResponse(
                shop.getId(),
                shop.getName(),
                shop.getSlug(),
                shop.getOwner().getName(),
                shop.isActive(),
                shop.getCreatedAt()
        );
    }
}
