package com.olivelover.vela.domain.membership.repository;

import com.olivelover.vela.domain.membership.entity.CustomerMembership;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CustomerMembershipRepository extends JpaRepository<CustomerMembership, UUID> {

    List<CustomerMembership> findByCustomerIdOrderByPurchasedAtDesc(UUID customerId);

    // 회원권 현황 페이지(매장 전체 조회)용 — 고객 상세가 아니라 매장 단위로 전부 봐야 할 때
    List<CustomerMembership> findByCustomer_Shop_IdOrderByPurchasedAtDesc(UUID shopId);
}
