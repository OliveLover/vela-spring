package com.olivelover.vela.domain.shop.dto;

public record UpdateShopBusinessInfoRequest(
        String businessRegistrationNumber,
        String businessOwnerName,
        String businessAddress
) {
}
