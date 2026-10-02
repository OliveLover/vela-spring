package com.olivelover.vela.domain.membership.entity;

import com.olivelover.vela.domain.booking.entity.Booking;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// 회원권(CustomerMembership) 적립/사용 이력 — credit_transactions와 같은 패턴
@Getter
@Entity
@Table(name = "membership_transactions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MembershipTransaction extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_membership_id", nullable = false)
    private CustomerMembership customerMembership;

    // 예약이 나중에 삭제돼도 장부 기록은 남아야 해서 optional
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id")
    private Booking booking;

    // 양수=적립(구매), 음수=사용. 금액형이면 원, 횟수형이면 횟수
    @Column(name = "amount", nullable = false)
    private int amount;

    @Column(name = "balance_after", nullable = false)
    private int balanceAfter;

    @Column(name = "note", length = 255)
    private String note;

    @Builder
    private MembershipTransaction(CustomerMembership customerMembership, Booking booking, int amount,
                                   int balanceAfter, String note) {
        this.customerMembership = customerMembership;
        this.booking = booking;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.note = note;
    }
}
