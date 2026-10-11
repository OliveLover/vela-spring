package com.olivelover.vela.domain.booking.entity;

import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// 그룹(묶음 크기 2+) 전체 환불 내역 한 줄(카드/현금/계좌이체) — BookingRefund와 같은 모양이지만
// 예약(Booking) 하나가 아니라 BookingGroup 전체에 귀속됨(그룹 결제가 booking_group_payments에
// 쪼개지지 않고 저장되는 것과 같은 이유). 선결제(크레딧) 환불은 여기 안 담기고 credit_transactions에
// 남음(BookingService.refundBookingGroup() 참고)
@Getter
@Entity
@Table(name = "booking_group_refunds")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingGroupRefund extends BaseTimeEntity {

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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refunded_by_shop_user_id")
    private ShopUser refundedBy;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @Builder
    private BookingGroupRefund(BookingGroup bookingGroup, PaymentMethod method, int amount, ShopUser refundedBy, String note) {
        this.bookingGroup = bookingGroup;
        this.method = method;
        this.amount = amount;
        this.refundedBy = refundedBy;
        this.note = note;
    }
}
