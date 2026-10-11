package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.BookingNumberCounter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.UUID;

public interface BookingNumberCounterRepository extends JpaRepository<BookingNumberCounter, BookingNumberCounter.Key> {

    // 매장·날짜 기준 순번을 원자적으로 1 올리고 그 값을 바로 돌려받음(없으면 1부터 시작) —
    // ReceiptNumberCounterRepository.incrementAndGet과 동일한 패턴, 테이블만 다름
    @Query(value = """
            INSERT INTO booking_number_counters (shop_id, booking_date, last_seq)
            VALUES (:shopId, :bookingDate, 1)
            ON CONFLICT (shop_id, booking_date) DO UPDATE SET last_seq = booking_number_counters.last_seq + 1
            RETURNING last_seq
            """, nativeQuery = true)
    int incrementAndGet(@Param("shopId") UUID shopId, @Param("bookingDate") LocalDate bookingDate);
}
