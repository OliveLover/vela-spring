package com.olivelover.vela.domain.customer.repository;

import com.olivelover.vela.domain.customer.entity.CreditTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CreditTransactionRepository extends JpaRepository<CreditTransaction, UUID> {

    List<CreditTransaction> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);
}
