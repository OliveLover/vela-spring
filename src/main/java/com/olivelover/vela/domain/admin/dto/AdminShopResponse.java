package com.olivelover.vela.domain.admin.dto;

import com.olivelover.vela.domain.shop.entity.Shop;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminShopResponse(
        UUID shopId,
        String name,
        String slug,
        UUID planId,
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
                shop.getPlan() != null ? shop.getPlan().getId() : null,
                shop.getPlan() != null ? shop.getPlan().getName() : null,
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
