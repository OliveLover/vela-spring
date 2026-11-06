package com.olivelover.vela.domain.subscription.repository;

import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SubscriptionPlanItemRepository extends JpaRepository<SubscriptionPlanItem, UUID> {

    List<SubscriptionPlanItem> findBySubscriptionPlanId(UUID subscriptionPlanId);

    List<SubscriptionPlanItem> findBySubscriptionPlanIdIn(List<UUID> subscriptionPlanIds);

    void deleteBySubscriptionPlanId(UUID subscriptionPlanId);

    // 서비스가 비활성화될 때, 그 서비스를 구성 항목으로 쓰는 활성 구독 상품을 찾기 위한 조회
    List<SubscriptionPlanItem> findByServiceIdAndSubscriptionPlan_IsActiveTrue(UUID serviceId);
}
