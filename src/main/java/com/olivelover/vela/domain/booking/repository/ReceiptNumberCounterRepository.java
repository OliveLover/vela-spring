package com.olivelover.vela.domain.booking.repository;

import com.olivelover.vela.domain.booking.entity.ReceiptNumberCounter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.UUID;

public interface ReceiptNumberCounterRepository extends JpaRepository<ReceiptNumberCounter, ReceiptNumberCounter.Key> {

    // 매장·날짜 기준 순번을 원자적으로 1 올리고 그 값을 바로 돌려받음(없으면 1부터 시작) —
    // 동시에 여러 결제가 확인돼도 같은 순번이 두 번 나가지 않도록 DB 레벨 UPSERT로 처리
    @Query(value = """
            INSERT INTO receipt_number_counters (shop_id, receipt_date, last_seq)
            VALUES (:shopId, :receiptDate, 1)
            ON CONFLICT (shop_id, receipt_date) DO UPDATE SET last_seq = receipt_number_counters.last_seq + 1
            RETURNING last_seq
            """, nativeQuery = true)
    int incrementAndGet(@Param("shopId") UUID shopId, @Param("receiptDate") LocalDate receiptDate);
}
