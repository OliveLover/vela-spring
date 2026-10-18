package com.olivelover.vela.domain.customer.repository;

import com.olivelover.vela.domain.customer.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    boolean existsByShopIdAndPhone(UUID shopId, String phone);

    List<Customer> findByShopIdAndIsActiveTrue(UUID shopId);

    // 대시보드 "신규 고객" 카드용
    long countByShopIdAndCreatedAtBetween(UUID shopId, OffsetDateTime from, OffsetDateTime to);

    // 대시보드 "미수금" 카드용 — 미수금 큰 순
    List<Customer> findByShopIdAndUnpaidAmountGreaterThanOrderByUnpaidAmountDesc(UUID shopId, int unpaidAmount);
}
