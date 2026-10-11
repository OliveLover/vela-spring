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

// 매장·날짜별로 수납번호 순번만 들고 있는 카운터(금액/도메인 의미 없음) — BookingService가
// ReceiptNumberCounterRepository.incrementAndGet(...)으로만 다루고, 이 엔티티 자체를 직접
// 저장/수정하지 않음(그 메서드가 INSERT ... ON CONFLICT ... RETURNING으로 원자적으로 처리)
@Getter
@Entity
@Table(name = "receipt_number_counters")
@IdClass(ReceiptNumberCounter.Key.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReceiptNumberCounter {

    @Id
    @Column(name = "shop_id", nullable = false)
    private UUID shopId;

    @Id
    @Column(name = "receipt_date", nullable = false)
    private LocalDate receiptDate;

    @Column(name = "last_seq", nullable = false)
    private int lastSeq;

    public record Key(UUID shopId, LocalDate receiptDate) implements Serializable {
    }
}
