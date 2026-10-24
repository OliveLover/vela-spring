package com.olivelover.vela.domain.auth.repository;

import com.olivelover.vela.domain.auth.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByToken(String token);

    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revokedAt = :now " +
            "WHERE rt.shopUser.id = :shopUserId AND rt.revokedAt IS NULL")
    void revokeAllByShopUserId(@Param("shopUserId") UUID shopUserId, @Param("now") OffsetDateTime now);
}
