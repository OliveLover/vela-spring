package com.olivelover.vela.domain.customer.repository;

import com.olivelover.vela.domain.customer.entity.CreditTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CreditTransactionRepository extends JpaRepository<CreditTransaction, UUID> {

    List<CreditTransaction> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);

    // "수납 이력" 화면의 "선결제 충전" 행 노출용 — 수동 충전만(note 문자열로 구분) 매장 전체로 봄.
    // 예약 결제로 자동 생성되는 크레딧 조정(초과분 적립 등)은 note가 달라서 제외됨
    List<CreditTransaction> findByCustomer_Shop_IdAndNoteOrderByCreatedAtDesc(UUID shopId, String note);
}
