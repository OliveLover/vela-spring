package com.olivelover.vela.domain.shop.repository;

import com.olivelover.vela.domain.shop.entity.Shop;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopRepository extends JpaRepository<Shop, UUID> {

    // SUPER_ADMIN 로그인용 내부 앵커 매장의 slug(V2 마이그레이션 시드) — 실제 매장이 아니라
    // 관리자 화면 목록에서는 항상 제외해야 함(2026-11-24)
    String ADMIN_SHOP_SLUG = "__admin__";

    boolean existsBySlug(String slug);

    Optional<Shop> findByOwnerId(UUID ownerId);

    Optional<Shop> findBySlug(String slug);

    // SUPER_ADMIN "플랜 관리" 화면에서 이 플랜을 구독 중인 매장 목록 조회용(플랜은 매장 단위 과금).
    // ADMIN_SHOP_SLUG는 실제 매장이 아니라 SUPER_ADMIN 로그인용 내부 앵커라 항상 제외
    List<Shop> findByPlanIdAndSlugNot(UUID planId, String slug);

    // SUPER_ADMIN "매장 관리" 화면 전용 — 매장명/slug/대표자명으로 검색 + 활성상태 필터.
    // SUPER_ADMIN 로그인용 내부 앵커 매장(slug=ADMIN_SHOP_SLUG, V2 마이그레이션 시드)은 실제
    // 매장이 아니라서 항상 제외(2026-11-24) — :name을 CAST(... AS string)으로 감싸는 이유:
    // name이 null일 때 PostgreSQL JDBC가 타입을 못 정해서 bytea로 잘못 추론해
    // "function lower(bytea) does not exist" 에러가 남
    @Query("""
            SELECT s FROM Shop s JOIN FETCH s.owner o
            WHERE s.slug <> '__admin__'
            AND (:name IS NULL
                OR LOWER(s.name) LIKE LOWER(CONCAT('%', CAST(:name AS string), '%'))
                OR LOWER(s.slug) LIKE LOWER(CONCAT('%', CAST(:name AS string), '%'))
                OR LOWER(o.name) LIKE LOWER(CONCAT('%', CAST(:name AS string), '%')))
            AND (:isActive IS NULL OR s.isActive = :isActive)
            """)
    Page<Shop> search(@Param("name") String name, @Param("isActive") Boolean isActive, Pageable pageable);
}
