package com.olivelover.vela.domain.membership.repository;

import com.olivelover.vela.domain.membership.entity.CustomerMembership;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CustomerMembershipRepository extends JpaRepository<CustomerMembership, UUID> {

    List<CustomerMembership> findByCustomerIdOrderByPurchasedAtDesc(UUID customerId);

    // 회원권 현황 페이지(매장 전체 조회)용 — 고객 상세가 아니라 매장 단위로 전부 봐야 할 때.
    // CustomerMembershipOverviewResponse.from이 customer/service/updatedBy를 전부 읽어서,
    // 평범한 파생 쿼리로 지연 로딩에 맡기면 행마다 최대 3번씩 추가 쿼리가 나감(N+1, 2026-11-08) —
    // 전부 to-one 연관이라 행이 불어나는 부작용 없이 한 번에 JOIN FETCH 가능
    @Query("""
            SELECT m FROM CustomerMembership m
            LEFT JOIN FETCH m.customer c
            LEFT JOIN FETCH m.service
            LEFT JOIN FETCH m.updatedBy
            WHERE c.shop.id = :shopId
            ORDER BY m.purchasedAt DESC
            """)
    List<CustomerMembership> findByCustomer_Shop_IdOrderByPurchasedAtDesc(@Param("shopId") UUID shopId);
}
