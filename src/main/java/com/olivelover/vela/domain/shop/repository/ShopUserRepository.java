package com.olivelover.vela.domain.shop.repository;

import com.olivelover.vela.domain.shop.entity.ShopUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopUserRepository extends JpaRepository<ShopUser, UUID> {

    Optional<ShopUser> findByUserId(UUID userId);

    boolean existsByShopIdAndUserId(UUID shopId, UUID userId);

    List<ShopUser> findByShopIdAndIsDeletedFalse(UUID shopId);
}
