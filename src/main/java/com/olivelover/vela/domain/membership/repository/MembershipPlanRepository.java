package com.olivelover.vela.domain.membership.repository;

import com.olivelover.vela.domain.membership.entity.MembershipPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MembershipPlanRepository extends JpaRepository<MembershipPlan, UUID> {

    List<MembershipPlan> findByShopIdAndIsDeletedFalse(UUID shopId);

    // 서비스가 비활성화될 때 연쇄적으로 비활성화할 횟수형(COUNT) 회원권 상품 조회용
    List<MembershipPlan> findByServiceIdAndIsActiveTrue(UUID serviceId);
}
