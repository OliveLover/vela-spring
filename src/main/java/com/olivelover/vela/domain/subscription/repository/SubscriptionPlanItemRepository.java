package com.olivelover.vela.domain.subscription.repository;

import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SubscriptionPlanItemRepository extends JpaRepository<SubscriptionPlanItem, UUID> {

    List<SubscriptionPlanItem> findBySubscriptionPlanId(UUID subscriptionPlanId);

    List<SubscriptionPlanItem> findBySubscriptionPlanIdIn(List<UUID> subscriptionPlanIds);

    void deleteBySubscriptionPlanId(UUID subscriptionPlanId);
}
