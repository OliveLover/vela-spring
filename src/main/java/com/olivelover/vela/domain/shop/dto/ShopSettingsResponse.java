package com.olivelover.vela.domain.shop.dto;

import com.olivelover.vela.domain.shop.entity.Shop;

import java.util.UUID;

public record ShopSettingsResponse(
        UUID shopId,
        String name,
        String slug,
        String phone,
        String address,
        String businessRegistrationNumber,
        String businessOwnerName,
        String businessAddress,
        String businessDocumentUrl,
        String businessDocumentType
) {
    public static ShopSettingsResponse from(Shop shop, String businessDocumentUrl, String businessDocumentType) {
        return new ShopSettingsResponse(
                shop.getId(),
                shop.getName(),
                shop.getSlug(),
                shop.getPhone(),
                shop.getAddress(),
                shop.getBusinessRegistrationNumber(),
                shop.getBusinessOwnerName(),
                shop.getBusinessAddress(),
                businessDocumentUrl,
                businessDocumentType
        );
    }
}
