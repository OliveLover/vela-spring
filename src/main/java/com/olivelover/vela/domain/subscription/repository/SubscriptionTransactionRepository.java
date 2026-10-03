package com.olivelover.vela.domain.subscription.repository;

import com.olivelover.vela.domain.subscription.entity.SubscriptionTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SubscriptionTransactionRepository extends JpaRepository<SubscriptionTransaction, UUID> {

    List<SubscriptionTransaction> findByCustomerSubscriptionItemIdOrderByCreatedAtDesc(UUID customerSubscriptionItemId);
}
