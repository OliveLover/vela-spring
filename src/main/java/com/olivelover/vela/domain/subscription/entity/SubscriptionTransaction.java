package com.olivelover.vela.domain.subscription.entity;

import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// 구독 아이템(CustomerSubscriptionItem) 적립(구매/리필)/사용 이력 — credit_transactions,
// membership_transactions와 같은 패턴
@Getter
@Entity
@Table(name = "subscription_transactions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubscriptionTransaction extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_subscription_item_id", nullable = false)
    private CustomerSubscriptionItem customerSubscriptionItem;

    // 예약이 나중에 삭제돼도 장부 기록은 남아야 해서 optional
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id")
    private Booking booking;

    // 양수=적립(구매/리필), 음수=사용. 항상 횟수 단위
    @Column(name = "amount", nullable = false)
    private int amount;

    @Column(name = "balance_after", nullable = false)
    private int balanceAfter;

    @Column(name = "note", length = 255)
    private String note;

    @Builder
    private SubscriptionTransaction(CustomerSubscriptionItem customerSubscriptionItem, Booking booking, int amount,
                                     int balanceAfter, String note) {
        this.customerSubscriptionItem = customerSubscriptionItem;
        this.booking = booking;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.note = note;
    }
}
