package com.olivelover.vela.domain.admin.dto;

import com.olivelover.vela.domain.shop.entity.Shop;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminShopResponse(
        UUID shopId,
        String name,
        String slug,
        // 구독/플랜 도메인과 아직 안 엮여있어 항상 null — 플랜 관리를 나중에 붙이면 채움
        String planName,
        String ownerName,
        String businessNumber,
        String businessName,
        String representativeName,
        String businessType,
        String businessItem,
        String businessAddress,
        String businessCertUrl,
        boolean isActive,
        OffsetDateTime createdAt
) {
    public static AdminShopResponse from(Shop shop, String businessCertUrl) {
        return new AdminShopResponse(
                shop.getId(),
                shop.getName(),
                shop.getSlug(),
                null,
                shop.getOwner().getName(),
                shop.getBusinessRegistrationNumber(),
                shop.getBusinessName(),
                shop.getBusinessOwnerName(),
                shop.getBusinessType(),
                shop.getBusinessItem(),
                shop.getBusinessAddress(),
                businessCertUrl,
                shop.isActive(),
                shop.getCreatedAt()
        );
    }
}
