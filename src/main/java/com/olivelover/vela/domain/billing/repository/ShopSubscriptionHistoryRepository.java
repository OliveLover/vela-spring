package com.olivelover.vela.domain.billing.repository;

import com.olivelover.vela.domain.billing.entity.ShopSubscriptionHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ShopSubscriptionHistoryRepository extends JpaRepository<ShopSubscriptionHistory, UUID> {

    List<ShopSubscriptionHistory> findByShopSubscriptionIdOrderByCreatedAtDesc(UUID shopSubscriptionId);
}
