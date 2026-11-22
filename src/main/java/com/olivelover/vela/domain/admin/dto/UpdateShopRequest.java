package com.olivelover.vela.domain.admin.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateShopRequest(
        @NotBlank(message = "매장명을 입력해주세요.") String name,
        boolean isActive,
        String businessNumber,
        String businessName,
        String representativeName,
        String businessType,
        String businessItem,
        String businessAddress
) {
}
