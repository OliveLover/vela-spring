package com.olivelover.vela.domain.subscription.repository;

import com.olivelover.vela.domain.subscription.entity.CustomerSubscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CustomerSubscriptionRepository extends JpaRepository<CustomerSubscription, UUID> {

    List<CustomerSubscription> findByCustomerIdOrderByPurchasedAtDesc(UUID customerId);
}
