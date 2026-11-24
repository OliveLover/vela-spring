package com.olivelover.vela.domain.plan.repository;

import com.olivelover.vela.domain.plan.entity.Plan;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PlanRepository extends JpaRepository<Plan, UUID> {

    // 신규 가입 매장에 자동 배정할 기본 플랜 조회용(AuthService.signup())
    Optional<Plan> findByIsDefaultTrue();

    // :name을 CAST(... AS string)으로 감싸는 이유: name이 null일 때 PostgreSQL JDBC가 타입을
    // 못 정해서 bytea로 잘못 추론해 "function lower(bytea) does not exist" 에러가 남
    // (ShopRepository.search와 동일한 이유)
    @Query("""
            SELECT p FROM Plan p
            WHERE (:name IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', CAST(:name AS string), '%')))
            AND (:isActive IS NULL OR p.isActive = :isActive)
            """)
    Page<Plan> search(@Param("name") String name, @Param("isActive") Boolean isActive, Pageable pageable);
}
