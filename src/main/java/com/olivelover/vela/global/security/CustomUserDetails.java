package com.olivelover.vela.global.security;

import com.olivelover.vela.domain.user.entity.Role;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Getter
public class CustomUserDetails implements UserDetails {

    private final UUID shopUserId;
    private final UUID shopId;
    private final Role role;
    // OWNER 세션에서만 채워짐(/users/me 같은 User 전용 기능에서만 씀) — 직원 세션은 User가
    // 없어서 항상 null(2026-10-24 User/ShopUser 분리)
    private final @Nullable UUID userId;

    public CustomUserDetails(UUID shopUserId, UUID shopId, Role role, @Nullable UUID userId) {
        this.shopUserId = shopUserId;
        this.shopId = shopId;
        this.role = role;
        this.userId = userId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public @Nullable String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return shopUserId.toString();
    }
}
