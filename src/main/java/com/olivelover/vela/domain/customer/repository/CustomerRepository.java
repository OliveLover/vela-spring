package com.olivelover.vela.domain.customer.repository;

import com.olivelover.vela.domain.customer.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    boolean existsByShopIdAndPhone(UUID shopId, String phone);

    List<Customer> findByShopIdAndIsActiveTrue(UUID shopId);
}
