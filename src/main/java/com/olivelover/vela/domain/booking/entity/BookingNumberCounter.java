package com.olivelover.vela.domain.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.UUID;

// 매장·날짜별로 예약번호 순번만 들고 있는 카운터 — ReceiptNumberCounter와 완전히 같은 패턴이지만
// 섞이면 안 되는 별개 순번이라(예약 생성 시 vs 결제 확인 시) 테이블도 분리함. BookingService가
// BookingNumberCounterRepository.incrementAndGet(...)으로만 다룸
@Getter
@Entity
@Table(name = "booking_number_counters")
@IdClass(BookingNumberCounter.Key.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingNumberCounter {

    @Id
    @Column(name = "shop_id", nullable = false)
    private UUID shopId;

    @Id
    @Column(name = "booking_date", nullable = false)
    private LocalDate bookingDate;

    @Column(name = "last_seq", nullable = false)
    private int lastSeq;

    public record Key(UUID shopId, LocalDate bookingDate) implements Serializable {
    }
}
