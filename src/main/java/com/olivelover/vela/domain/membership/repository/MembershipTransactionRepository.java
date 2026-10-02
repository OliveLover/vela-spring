package com.olivelover.vela.domain.membership.repository;

import com.olivelover.vela.domain.membership.entity.MembershipTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MembershipTransactionRepository extends JpaRepository<MembershipTransaction, UUID> {

    List<MembershipTransaction> findByCustomerMembershipIdOrderByCreatedAtDesc(UUID customerMembershipId);
}
