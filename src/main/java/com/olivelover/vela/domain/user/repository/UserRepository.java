package com.olivelover.vela.domain.user.repository;

import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<User> findByEmailVerificationToken(String token);

    Optional<User> findByPasswordResetToken(String token);

    // SUPER_ADMIN "사용자 관리" 화면 전용 — 이름/이메일/연락처 검색 + 역할/활성상태 필터
    // :search를 CAST(... AS string)으로 감싸는 이유: search가 null일 때 PostgreSQL JDBC가
    // 타입을 못 정해서 bytea로 잘못 추론해 "function lower(bytea) does not exist" 에러가 남
    @Query("""
            SELECT u FROM User u
            WHERE (:search IS NULL
                OR LOWER(u.name) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                OR LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                OR u.phone LIKE CONCAT('%', CAST(:search AS string), '%'))
            AND (:role IS NULL OR u.role = :role)
            AND (:isActive IS NULL OR u.isActive = :isActive)
            """)
    Page<User> search(@Param("search") String search, @Param("role") Role role, @Param("isActive") Boolean isActive, Pageable pageable);
}
