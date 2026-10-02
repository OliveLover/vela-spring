package com.olivelover.vela.domain.membership.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

// 타입(금액형/횟수형)은 수정 불가 — 이미 팔린 회원권과 섞이면 의미가 깨지므로, 바꾸고 싶으면
// 비활성화하고 새 상품을 만들게 함(서비스 관리와 같은 원칙)
public record UpdateMembershipPlanRequest(

        @NotBlank(message = "회원권 이름을 입력해주세요.")
        String name,

        UUID serviceId,

        @NotNull(message = "판매가를 입력해주세요.")
        @Min(value = 0, message = "판매가는 0 이상이어야 합니다.")
        Integer price,

        @Min(value = 1, message = "충전 금액은 1 이상이어야 합니다.")
        Integer grantedAmount,

        @Min(value = 1, message = "충전 횟수는 1 이상이어야 합니다.")
        Integer grantedCount,

        @Min(value = 1, message = "유효 일수는 1 이상이어야 합니다.")
        Integer validDays,

        boolean isActive
) {
}
