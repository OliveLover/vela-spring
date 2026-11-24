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
        String businessDocumentType,
        // planName이 null이면 플랜 자체가 없어서 maxStaff/maxPhotoPerSession 둘 다 무제한으로
        // 봐야 함(기존 동작 그대로). planName이 있는데 maxStaff/maxPhotoPerSession이 null이면
        // 그 항목은 0(불가)을 의미함 — BookingPhotoService/StaffService의 서버 측 제한과 같은
        // 의미를 프론트에도 그대로 노출해서 화면에서 미리 안내할 수 있게 함(2026-11-24)
        String planName,
        Integer maxStaff,
        Integer maxPhotoPerSession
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
                businessDocumentType,
                shop.getPlan() != null ? shop.getPlan().getName() : null,
                shop.getPlan() != null ? shop.getPlan().getMaxStaff() : null,
                shop.getPlan() != null ? shop.getPlan().getMaxPhotoPerSession() : null
        );
    }
}
