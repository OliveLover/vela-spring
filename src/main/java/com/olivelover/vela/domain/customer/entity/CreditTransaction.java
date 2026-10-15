package com.olivelover.vela.domain.customer.entity;

import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// 고객 크레딧 잔액(Customer.creditAmount)의 적립/사용 이력 — 잔액만 보면 "왜 이 금액이 됐는지"
// 알 수 없어서, 바뀔 때마다 한 줄씩 남김(예약 결제 재수정으로 인한 반영/되돌림 포함, 순변화량만 기록)
@Getter
@Entity
@Table(name = "credit_transactions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CreditTransaction extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    // 예약이 나중에 삭제돼도 장부 기록은 남아야 해서 optional
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id")
    private Booking booking;

    // 양수=적립(잔액 증가), 음수=사용(잔액 감소)
    @Column(name = "amount", nullable = false)
    private int amount;

    @Column(name = "balance_after", nullable = false)
    private int balanceAfter;

    @Column(name = "note", length = 255)
    private String note;

    // 수납 화면에서 직접 충전한 거래만 값이 있음(예약 초과결제로 자동 적립/소비된 건 실제 결제수단이
    // 없는 시스템 거래라 null)
    @Enumerated(EnumType.STRING)
    @Column(name = "method", length = 20)
    private PaymentMethod method;

    // 수납 처리(CheckoutPage)에서 예약/회원권/구독과 한 번에 묶어 결제했을 때만 값이 있는 꼬리표
    // (2026-10-14) — 생성 시점에만 세팅됨
    @Column(name = "checkout_id")
    private UUID checkoutId;

    @Builder
    private CreditTransaction(Customer customer, Booking booking, int amount, int balanceAfter, String note,
                               PaymentMethod method, UUID checkoutId) {
        this.customer = customer;
        this.booking = booking;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.note = note;
        this.method = method;
        this.checkoutId = checkoutId;
    }
}
