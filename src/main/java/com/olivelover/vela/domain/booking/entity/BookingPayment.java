package com.olivelover.vela.domain.booking.entity;

import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Getter
@Entity
@Table(name = "booking_payments")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingPayment extends BaseTimeEntity {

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

    @Builder
    private BookingPayment(Booking booking, PaymentMethod method, int amount) {
        this.booking = booking;
        this.method = method;
        this.amount = amount;
    }

    public void update(PaymentMethod method, int amount) {
        this.method = method;
        this.amount = amount;
    }
}
