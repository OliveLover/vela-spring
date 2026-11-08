package com.olivelover.vela.domain.membership.repository;

import com.olivelover.vela.domain.membership.entity.MembershipPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface MembershipPlanRepository extends JpaRepository<MembershipPlan, UUID> {

    // "회원권 관리" 페이지(매장 전체 목록)용. MembershipPlanResponse.from이 service/createdBy/
    // updatedBy를 전부 읽어서, 평범한 파생 쿼리로 지연 로딩에 맡기면 행마다 최대 3번씩 추가
    // 쿼리가 나감(N+1, 2026-11-08) — 전부 to-one 연관이라 행이 불어나는 부작용 없이 JOIN FETCH 가능
    @Query("""
            SELECT m FROM MembershipPlan m
            LEFT JOIN FETCH m.service
            LEFT JOIN FETCH m.createdBy
            LEFT JOIN FETCH m.updatedBy
            WHERE m.shop.id = :shopId AND m.isDeleted = false
            """)
    List<MembershipPlan> findByShopIdAndIsDeletedFalse(@Param("shopId") UUID shopId);

    // 서비스가 비활성화될 때 연쇄적으로 비활성화할 횟수형(COUNT) 회원권 상품 조회용
    List<MembershipPlan> findByServiceIdAndIsActiveTrue(UUID serviceId);
}
