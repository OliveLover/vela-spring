package com.olivelover.vela.global.security;

import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.global.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtProvider {

    private static final String CLAIM_SHOP_ID = "shopId";
    private static final String CLAIM_ROLE = "role";

    private final JwtProperties properties;

    private SecretKey key;

    @PostConstruct
    void init() {
        this.key = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
    }

    public String createAccessToken(UUID userId, UUID shopId, Role role) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + properties.accessTokenValidity());

        return Jwts.builder()
                .subject(userId.toString())
                .claim(CLAIM_SHOP_ID, shopId != null ? shopId.toString() : null)
                .claim(CLAIM_ROLE, role.name())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    public String createRefreshToken(UUID userId) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + properties.refreshTokenValidity());

        return Jwts.builder()
                .subject(userId.toString())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    public OffsetDateTime getRefreshTokenExpiry() {
        return OffsetDateTime.now().plusNanos(properties.refreshTokenValidity() * 1_000_000);
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean validate(String token) {
        try {
            parse(token);
            return true;
        } catch (ExpiredJwtException e) {
            log.debug("만료된 토큰");
            return false;
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("유효하지 않은 토큰: {}", e.getMessage());
            return false;
        }
    }

    public UUID getUserId(String token) {
        return UUID.fromString(parse(token).getSubject());
    }

    public UUID getShopId(String token) {
        String shopId = parse(token).get(CLAIM_SHOP_ID, String.class);
        return shopId != null ? UUID.fromString(shopId) : null;
    }

    public Role getRole(String token) {
        return Role.valueOf(parse(token).get(CLAIM_ROLE, String.class));
    }
}
