package com.olivelover.vela.domain.booking.entity;

import com.olivelover.vela.domain.service.entity.Service;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

// booking_services 테이블 — 예약 시점의 시술 이름/가격 스냅샷 (원본 Service가 나중에 바뀌거나 삭제돼도 이력 보존)
@Getter
@Entity
@Table(name = "booking_services")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingItem {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id")
    private Service service;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "price_at_booking", nullable = false)
    private int priceAtBooking;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void prePersist() {
        this.createdAt = OffsetDateTime.now();
    }

    @Builder
    private BookingItem(Booking booking, Service service, String name, int priceAtBooking, int durationMinutes) {
        this.booking = booking;
        this.service = service;
        this.name = name;
        this.priceAtBooking = priceAtBooking;
        this.durationMinutes = durationMinutes;
    }

    public void update(Service service, String name, int priceAtBooking, int durationMinutes) {
        this.service = service;
        this.name = name;
        this.priceAtBooking = priceAtBooking;
        this.durationMinutes = durationMinutes;
    }
}
