package com.olivelover.vela.domain.membership.dto;

import com.olivelover.vela.domain.membership.entity.MembershipType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateMembershipPlanRequest(

        @NotBlank(message = "회원권 이름을 입력해주세요.")
        String name,

        @NotNull(message = "회원권 타입을 선택해주세요.")
        MembershipType type,

        // COUNT 타입만 필수(서비스 레이어에서 검증)
        UUID serviceId,

        @NotNull(message = "판매가를 입력해주세요.")
        @Min(value = 0, message = "판매가는 0 이상이어야 합니다.")
        Integer price,

        // AMOUNT 타입만 필수
        @Min(value = 1, message = "충전 금액은 1 이상이어야 합니다.")
        Integer grantedAmount,

        // COUNT 타입만 필수
        @Min(value = 1, message = "충전 횟수는 1 이상이어야 합니다.")
        Integer grantedCount,

        // null이면 무기한
        @Min(value = 1, message = "유효 일수는 1 이상이어야 합니다.")
        Integer validDays
) {
}
