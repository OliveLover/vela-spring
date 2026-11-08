package com.olivelover.vela.domain.subscription.repository;

import com.olivelover.vela.domain.subscription.entity.SubscriptionPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, UUID> {

    // "정기구독 관리" 페이지(매장 전체 목록)용. SubscriptionPlanResponse.from이 createdBy/updatedBy를
    // 읽어서, 평범한 파생 쿼리로 지연 로딩에 맡기면 행마다 최대 2번씩 추가 쿼리가 나감(N+1, 2026-11-08)
    // — 둘 다 to-one 연관이라 행이 불어나는 부작용 없이 JOIN FETCH 가능
    @Query("""
            SELECT p FROM SubscriptionPlan p
            LEFT JOIN FETCH p.createdBy
            LEFT JOIN FETCH p.updatedBy
            WHERE p.shop.id = :shopId AND p.isDeleted = false
            """)
    List<SubscriptionPlan> findByShopIdAndIsDeletedFalse(@Param("shopId") UUID shopId);
}
