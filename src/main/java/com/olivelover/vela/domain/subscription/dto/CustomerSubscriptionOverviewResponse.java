package com.olivelover.vela.domain.subscription.dto;

import com.olivelover.vela.domain.subscription.entity.CustomerSubscription;
import com.olivelover.vela.domain.subscription.entity.CustomerSubscriptionItem;
import com.olivelover.vela.domain.subscription.entity.CycleUnit;
import com.olivelover.vela.domain.subscription.entity.SubscriptionItemType;

import java.time.OffsetDateTime;
import java.util.UUID;

// 정기구독 현황 페이지(매장 전체 조회)용 — 한 구독(CustomerSubscription) 안에 서비스별
// CustomerSubscriptionItem이 여러 개 있을 수 있어서, 결제 모달의 구독 차감 피커와 같은 방식으로
// 항목 하나당 한 줄로 평탄화해서 내려줌(어느 구독/고객 소속인지 같이 포함)
public record CustomerSubscriptionOverviewResponse(
        UUID subscriptionId,
        UUID itemId,
        UUID customerId,
        String customerName,
        String customerPhone,
        String name,
        UUID serviceId,
        String serviceName,
        SubscriptionItemType type,
        Integer countPerCycle,
        Integer amountPerCycle,
        CycleUnit cycleUnit,
        boolean allowRollover,
        Integer rolloverCapAmount,
        Integer remainingCount,
        Integer remainingAmount,
        OffsetDateTime nextRefillAt,
        int pricePaid,
        String paymentMethod,
        OffsetDateTime purchasedAt,
        OffsetDateTime expiresAt,
        boolean isExpired,
        String updatedByName,
        // 환불 관련(2026-10-14) — refundedAt/isRefunded는 구독(부모) 단위라 같은 구독의 모든 항목
        // 행에 동일한 값이 반복됨(pricePaid/paymentMethod와 같은 패턴)
        OffsetDateTime refundedAt,
        boolean isRefunded,
        UUID checkoutId
) {
    // 만료일(구독 단위)과 남은 금액/횟수(항목 단위) 조정이 서로 다른 엔티티에서 일어나서, 한 줄로
    // 평탄화된 이 응답에선 둘 중 더 최근에 바뀐 쪽의 수정자를 보여줌
    private static String resolveLatestUpdatedByName(CustomerSubscription subscription, CustomerSubscriptionItem item) {
        boolean subscriptionIsLatest = !item.getUpdatedAt().isAfter(subscription.getUpdatedAt());
        var latest = subscriptionIsLatest ? subscription.getUpdatedBy() : item.getUpdatedBy();
        return latest != null ? latest.getUser().getName() : null;
    }

    public static CustomerSubscriptionOverviewResponse from(CustomerSubscription subscription, CustomerSubscriptionItem item) {
        return new CustomerSubscriptionOverviewResponse(
                subscription.getId(),
                item.getId(),
                subscription.getCustomer().getId(),
                subscription.getCustomer().getName(),
                subscription.getCustomer().getPhone(),
                subscription.getName(),
                item.getService() != null ? item.getService().getId() : null,
                item.getServiceName(),
                item.getType(),
                item.getCountPerCycle(),
                item.getAmountPerCycle(),
                item.getCycleUnit(),
                item.isAllowRollover(),
                item.getRolloverCapAmount(),
                item.getRemainingCount(),
                item.getRemainingAmount(),
                item.getNextRefillAt(),
                subscription.getPricePaid(),
                subscription.getPaymentMethod() != null ? subscription.getPaymentMethod().name() : null,
                subscription.getPurchasedAt(),
                subscription.getExpiresAt(),
                subscription.isExpired(),
                resolveLatestUpdatedByName(subscription, item),
                subscription.getRefundedAt(),
                subscription.isRefunded(),
                subscription.getCheckoutId()
        );
    }
}
