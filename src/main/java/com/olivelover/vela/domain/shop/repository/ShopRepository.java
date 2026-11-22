package com.olivelover.vela.domain.shop.repository;

import com.olivelover.vela.domain.shop.entity.Shop;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ShopRepository extends JpaRepository<Shop, UUID> {

    boolean existsBySlug(String slug);

    Optional<Shop> findByOwnerId(UUID ownerId);

    Optional<Shop> findBySlug(String slug);

    // SUPER_ADMIN "매장 관리" 화면 전용 — 매장명/slug/대표자명으로 검색 + 활성상태 필터
    // :name을 CAST(... AS string)으로 감싸는 이유: name이 null일 때 PostgreSQL JDBC가 타입을
    // 못 정해서 bytea로 잘못 추론해 "function lower(bytea) does not exist" 에러가 남
    @Query("""
            SELECT s FROM Shop s JOIN FETCH s.owner o
            WHERE (:name IS NULL
                OR LOWER(s.name) LIKE LOWER(CONCAT('%', CAST(:name AS string), '%'))
                OR LOWER(s.slug) LIKE LOWER(CONCAT('%', CAST(:name AS string), '%'))
                OR LOWER(o.name) LIKE LOWER(CONCAT('%', CAST(:name AS string), '%')))
            AND (:isActive IS NULL OR s.isActive = :isActive)
            """)
    Page<Shop> search(@Param("name") String name, @Param("isActive") Boolean isActive, Pageable pageable);
}
