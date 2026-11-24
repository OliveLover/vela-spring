package com.olivelover.vela.domain.admin.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record UpdateShopRequest(
        @NotBlank(message = "매장명을 입력해주세요.") String name,
        boolean isActive,
        String businessNumber,
        String businessName,
        String representativeName,
        String businessType,
        String businessItem,
        String businessAddress,
        // null이면 플랜 없음으로 해제 — 필드가 요청에 없어도(기존 PATCH 호출부) 똑같이 null로
        // 들어와서 동작은 그대로, 명시적으로 null을 보내면 해제하는 의미도 같이 가짐
        UUID planId
) {
}
