package com.olivelover.vela.domain.shop.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateShopInfoRequest(
        @NotBlank(message = "매장명을 입력해주세요.")
        String name,

        String phone,

        String address
) {
}
