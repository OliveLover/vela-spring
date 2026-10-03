package com.olivelover.vela.domain.subscription.repository;

import com.olivelover.vela.domain.subscription.entity.CustomerSubscriptionItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CustomerSubscriptionItemRepository extends JpaRepository<CustomerSubscriptionItem, UUID> {

    List<CustomerSubscriptionItem> findByCustomerSubscriptionId(UUID customerSubscriptionId);

    List<CustomerSubscriptionItem> findByCustomerSubscriptionIdIn(List<UUID> customerSubscriptionIds);
}
