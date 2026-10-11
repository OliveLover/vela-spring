package com.olivelover.vela.domain.booking.entity;

import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// 예약 결제 환불 내역 한 줄(카드/현금/계좌이체) — BookingPayment와 같은 모양이지만 수정 없이
// 생성만 되는 장부(결제 내역처럼 재수정되지 않음). 선결제(크레딧) 환불은 여기 안 담기고
// credit_transactions에 남음(BookingService.refundBooking() 참고)
@Getter
@Entity
@Table(name = "booking_refunds")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingRefund extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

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
    private BookingRefund(Booking booking, PaymentMethod method, int amount, ShopUser refundedBy, String note) {
        this.booking = booking;
        this.method = method;
        this.amount = amount;
        this.refundedBy = refundedBy;
        this.note = note;
    }
}
