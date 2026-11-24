package com.olivelover.vela.domain.billing.dto;

import com.olivelover.vela.domain.billing.entity.ShopSubscription;
import com.olivelover.vela.domain.shop.entity.Shop;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record SubscriptionResponse(
        UUID subscriptionId,
        UUID shopId,
        UUID planId,
        String shopName,
        String planName,
        String status,
        String billingCycle,
        LocalDate trialEndsAt,
        LocalDate currentPeriodStart,
        LocalDate currentPeriodEnd,
        LocalDate cancelledAt,
        OffsetDateTime createdAt
) {
    // status/billingCycle은 프론트가 소문자 리터럴('trialing', 'monthly' 등)을 그대로 쓰므로
    // enum 이름을 소문자로 내려줌 — 반대 방향(요청 파싱)은 서비스에서 toUpperCase()로 처리
    public static SubscriptionResponse from(ShopSubscription sub) {
        Shop shop = sub.getShop();
        return new SubscriptionResponse(
                sub.getId(),
                shop.getId(),
                shop.getPlan() != null ? shop.getPlan().getId() : null,
                shop.getName(),
                shop.getPlan() != null ? shop.getPlan().getName() : null,
                sub.getStatus().name().toLowerCase(),
                sub.getBillingCycle().name().toLowerCase(),
                sub.getTrialEndsAt(),
                sub.getCurrentPeriodStart(),
                sub.getCurrentPeriodEnd(),
                sub.getCancelledAt(),
                sub.getCreatedAt()
        );
    }
}
