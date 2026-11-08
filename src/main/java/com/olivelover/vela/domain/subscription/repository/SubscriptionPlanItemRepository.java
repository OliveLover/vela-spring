package com.olivelover.vela.domain.subscription.repository;

import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SubscriptionPlanItemRepository extends JpaRepository<SubscriptionPlanItem, UUID> {

    List<SubscriptionPlanItem> findBySubscriptionPlanId(UUID subscriptionPlanId);

    // "정기구독 관리" 목록 배치 조회용 — SubscriptionPlanItemResponse.from이 item.getService()를
    // 읽어서, 이걸 빼면 여러 상품을 배치 조회해도 서비스는 다시 항목마다 지연 로딩됨(N+1, 2026-11-08)
    @Query("SELECT i FROM SubscriptionPlanItem i LEFT JOIN FETCH i.service WHERE i.subscriptionPlan.id IN :subscriptionPlanIds")
    List<SubscriptionPlanItem> findBySubscriptionPlanIdIn(@Param("subscriptionPlanIds") List<UUID> subscriptionPlanIds);

    void deleteBySubscriptionPlanId(UUID subscriptionPlanId);

    // 서비스가 비활성화될 때, 그 서비스를 구성 항목으로 쓰는 활성 구독 상품을 찾기 위한 조회
    List<SubscriptionPlanItem> findByServiceIdAndSubscriptionPlan_IsActiveTrue(UUID serviceId);
}
