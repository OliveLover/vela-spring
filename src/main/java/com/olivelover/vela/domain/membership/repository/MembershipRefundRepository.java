package com.olivelover.vela.domain.membership.repository;

import com.olivelover.vela.domain.membership.entity.MembershipRefund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MembershipRefundRepository extends JpaRepository<MembershipRefund, UUID> {

    List<MembershipRefund> findByCustomerMembershipIdOrderByCreatedAtAsc(UUID customerMembershipId);
}
