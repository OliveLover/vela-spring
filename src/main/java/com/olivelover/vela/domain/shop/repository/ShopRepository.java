package com.olivelover.vela.domain.shop.repository;

import com.olivelover.vela.domain.shop.entity.Shop;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ShopRepository extends JpaRepository<Shop, UUID> {

    boolean existsBySlug(String slug);

    Optional<Shop> findByOwnerId(UUID ownerId);

    Optional<Shop> findBySlug(String slug);
}
