package com.olivelover.vela.domain.booking.entity;

import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// 그룹 결제(묶음 크기 2+)의 카드/현금/계좌이체 등 결제 수단 내역 — BookingPayment와 완전히
// 같은 모양이지만 예약(Booking) 하나가 아니라 BookingGroup 전체에 귀속됨(예약별로 쪼개지 않음)
@Getter
@Entity
@Table(name = "booking_group_payments")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingGroupPayment extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_group_id", nullable = false)
    private BookingGroup bookingGroup;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 20)
    private PaymentMethod method;

    @Column(name = "amount", nullable = false)
    private int amount;

    @Builder
    private BookingGroupPayment(BookingGroup bookingGroup, PaymentMethod method, int amount) {
        this.bookingGroup = bookingGroup;
        this.method = method;
        this.amount = amount;
    }

    public void update(PaymentMethod method, int amount) {
        this.method = method;
        this.amount = amount;
    }
}
