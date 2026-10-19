package com.olivelover.vela.domain.shop.repository;

import com.olivelover.vela.domain.shop.entity.ShopUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopUserRepository extends JpaRepository<ShopUser, UUID> {

    // 한 유저가 여러 매장에 소속될 수 있어서(알바처럼 여러 매장에서 일하는 경우), "지금 요청이
    // 어느 매장 맥락인지"까지 같이 좁혀야 정확함 — findByUserId만 쓰면 결과가 여러 개일 때 예외가 남
    Optional<ShopUser> findByUserIdAndShopId(UUID userId, UUID shopId);

    boolean existsByShopIdAndUserId(UUID shopId, UUID userId);

    List<ShopUser> findByShopIdAndIsDeletedFalse(UUID shopId);
}
