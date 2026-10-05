package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.subscription.entity.CycleUnit;
import com.olivelover.vela.domain.subscription.entity.SubscriptionItemType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

// 구독 상품 한 줄 — 횟수형은 "이 서비스는 주기(주/월)당 몇 회", 금액형은 "얼마(서비스 무관,
// 이름 직접 입력)". serviceId/name, countPerCycle/amountPerCycle 모두 type에 맞는 쪽만 필수
// (서비스 레이어에서 검증, 회원권 상품과 같은 패턴)
public record SubscriptionPlanItemRequest(
        // COUNT 타입만 필수(금액형은 서비스에 안 묶임)
        UUID serviceId,

        // AMOUNT 타입만 필수 — 서비스가 없을 때 쓸 이름(예: "포인트")
        String name,

        @NotNull(message = "타입을 선택해주세요.")
        SubscriptionItemType type,

        // COUNT 타입만 필수
        @Min(value = 1, message = "주기당 횟수는 1 이상이어야 합니다.")
        Integer countPerCycle,

        // AMOUNT 타입만 필수
        @Min(value = 1, message = "주기당 금액은 1 이상이어야 합니다.")
        Integer amountPerCycle,

        @NotNull(message = "주기를 선택해주세요.")
        CycleUnit cycleUnit,

        // AMOUNT 타입만 의미 있음 — 꺼져있거나(기본값) 아예 안 보내면 횟수형과 같은 이월 없음.
        // Boolean(래퍼)으로 둬서 필드 자체가 빠진 요청도 Jackson이 파싱 에러 없이 null로 받게 함
        Boolean allowRollover,

        // allowRollover가 true일 때만 필수
        @Min(value = 0, message = "이월 한도는 0 이상이어야 합니다.")
        Integer rolloverCapAmount
) {
}
