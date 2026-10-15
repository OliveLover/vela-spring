package com.olivelover.vela.domain.subscription.entity;

import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// 구독 환불 내역 한 줄(카드/현금/계좌이체) — BookingRefund와 같은 모양이지만 생성만 되는
// 장부(수정 없이 다시 재수정되지 않음)
@Getter
@Entity
@Table(name = "subscription_refunds")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubscriptionRefund extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_subscription_id", nullable = false)
    private CustomerSubscription customerSubscription;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 20)
    private PaymentMethod method;

    @Column(name = "amount", nullable = false)
    private int amount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refunded_by_shop_user_id")
    private ShopUser refundedBy;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @Builder
    private SubscriptionRefund(CustomerSubscription customerSubscription, PaymentMethod method, int amount,
                                ShopUser refundedBy, String note) {
        this.customerSubscription = customerSubscription;
        this.method = method;
        this.amount = amount;
        this.refundedBy = refundedBy;
        this.note = note;
    }
}
