package com.olivelover.vela.domain.membership.repository;

import com.olivelover.vela.domain.membership.entity.CustomerMembership;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CustomerMembershipRepository extends JpaRepository<CustomerMembership, UUID> {

    List<CustomerMembership> findByCustomerIdOrderByPurchasedAtDesc(UUID customerId);
}
