package com.olivelover.vela.domain.billing.repository;

import com.olivelover.vela.domain.billing.entity.ShopSubscription;
import com.olivelover.vela.domain.billing.entity.SubscriptionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ShopSubscriptionRepository extends JpaRepository<ShopSubscription, UUID> {

    Optional<ShopSubscription> findByShopId(UUID shopId);

    // SUPER_ADMIN 로그인용 내부 앵커 매장(slug='__admin__', ShopRepository.ADMIN_SHOP_SLUG와 동일
    // 값)은 실제 매장이 아니라서 항상 제외(2026-11-24). :shopName을 CAST(... AS string)으로
    // 감싸는 이유: null일 때 PostgreSQL JDBC가 타입을 못 정해서 bytea로 잘못 추론하는 걸 방지
    // (ShopRepository.search/PlanRepository.search와 동일)
    @Query("""
            SELECT sub FROM ShopSubscription sub JOIN FETCH sub.shop s LEFT JOIN FETCH s.plan
            WHERE s.slug <> '__admin__'
            AND (:shopName IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', CAST(:shopName AS string), '%')))
            AND (:status IS NULL OR sub.status = :status)
            """)
    Page<ShopSubscription> search(@Param("shopName") String shopName, @Param("status") SubscriptionStatus status, Pageable pageable);
}
