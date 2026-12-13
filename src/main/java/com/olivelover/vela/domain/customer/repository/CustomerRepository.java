package com.olivelover.vela.domain.customer.repository;

import com.olivelover.vela.domain.customer.entity.Customer;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    // ShopUserRepository.findByIdForUpdate()와 동일한 이유(2026-12-13) — 같은 고객의 예약/상담
    // 겹침 체크+저장 사이 레이스 컨디션 방지
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Customer c where c.id = :id")
    Optional<Customer> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByShopIdAndPhone(UUID shopId, String phone);

    List<Customer> findByShopIdAndIsActiveTrue(UUID shopId);

    // 대시보드 "신규 고객" 카드용
    long countByShopIdAndCreatedAtBetween(UUID shopId, OffsetDateTime from, OffsetDateTime to);

    // 대시보드 "미수금" 카드용 — 미수금 큰 순
    List<Customer> findByShopIdAndUnpaidAmountGreaterThanOrderByUnpaidAmountDesc(UUID shopId, int unpaidAmount);
}
