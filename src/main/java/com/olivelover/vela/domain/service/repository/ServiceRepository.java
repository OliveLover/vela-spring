package com.olivelover.vela.domain.service.repository;

import com.olivelover.vela.domain.service.entity.Service;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ServiceRepository extends JpaRepository<Service, UUID> {

    List<Service> findByShopIdAndIsDeletedFalse(UUID shopId);
}
