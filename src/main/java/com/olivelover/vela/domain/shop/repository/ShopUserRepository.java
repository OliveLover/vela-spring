package com.olivelover.vela.domain.shop.repository;

import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.user.entity.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopUserRepository extends JpaRepository<ShopUser, UUID> {

    // 예약/상담 생성·수정의 겹침 체크+저장 사이 레이스 컨디션을 막기 위한 비관적 락(2026-12-13).
    // "겹침 없음을 확인한 두 트랜잭션이 동시에 통과해서 같은 담당자가 이중 배정되는" 문제를
    // 막으려고, 이 담당자 행 자체를 트랜잭션 동안 잠가서 겹침 체크+저장을 직렬화함
    // (BookingService/ConsultationService 양쪽에서 같은 행을 잠그므로 두 도메인 사이의
    // 교차 겹침 체크도 같이 직렬화됨)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ShopUser s where s.id = :id")
    Optional<ShopUser> findByIdForUpdate(@Param("id") UUID id);

    // OWNER 로그인 전용 — User가 자기 매장에서의 ShopUser(role=OWNER)를 찾을 때만 씀
    // (직원은 더 이상 User를 안 거치므로 이 조회를 쓸 일이 없음, 2026-10-24)
    Optional<ShopUser> findByUserIdAndShopId(UUID userId, UUID shopId);

    // OWNER 본인 마이페이지(/users/me)에서 이름/전화번호를 바꿨을 때, 표시용 사본도 같이
    // 동기화하기 위한 조회 — User 1명당 OWNER 행은 항상 1개뿐이라 unique
    Optional<ShopUser> findByUserId(UUID userId);

    // 직원 로그인(매장코드+이메일+비밀번호) 전용
    Optional<ShopUser> findByShopIdAndEmail(UUID shopId, String email);

    boolean existsByShopIdAndEmail(UUID shopId, String email);

    List<ShopUser> findByShopIdAndIsDeletedFalse(UUID shopId);

    Optional<ShopUser> findByPasswordResetToken(String token);

    // 플랜 최대 직원 수(max_staff) 체크용 — OWNER는 "직원" 집계에서 제외(2026-11-23)
    long countByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(UUID shopId, Role role);

    // 플랜 다운그레이드로 정원을 넘었을 때 일괄 비활성화 대상 조회용
    List<ShopUser> findByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(UUID shopId, Role role);
}
