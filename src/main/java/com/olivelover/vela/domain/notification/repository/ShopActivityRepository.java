package com.olivelover.vela.domain.notification.repository;

import com.olivelover.vela.domain.notification.entity.ShopActivity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ShopActivityRepository extends JpaRepository<ShopActivity, UUID> {

    List<ShopActivity> findByShopIdOrderByCreatedAtDesc(UUID shopId, Pageable pageable);
}
