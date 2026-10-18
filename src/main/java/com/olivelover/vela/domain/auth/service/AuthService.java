package com.olivelover.vela.domain.auth.service;

import com.olivelover.vela.domain.auth.dto.CheckEmailResponse;
import com.olivelover.vela.domain.auth.dto.LoginRequest;
import com.olivelover.vela.domain.auth.dto.LoginResponse;
import com.olivelover.vela.domain.auth.dto.ReissueRequest;
import com.olivelover.vela.domain.auth.dto.ReissueResponse;
import com.olivelover.vela.domain.auth.dto.SignupRequest;
import com.olivelover.vela.domain.auth.dto.SignupResponse;
import com.olivelover.vela.domain.auth.entity.RefreshToken;
import com.olivelover.vela.domain.auth.repository.RefreshTokenRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import com.olivelover.vela.global.security.JwtProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthService {

    private final UserRepository userRepository;
    private final ShopRepository shopRepository;
    private final ShopUserRepository shopUserRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final S3PhotoUrlService s3PhotoUrlService;

    // OWNER는 shops.owner_id로, MANAGER/STAFF는 shop_users 소속으로 매장을 찾는다
    private Shop resolveShop(User user) {
        if (user.getRole() == Role.OWNER) {
            return shopRepository.findByOwnerId(user.getId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        }

        ShopUser shopUser = shopUserRepository.findByUserId(user.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));

        if (!shopUser.isActive()) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }

        return shopUser.getShop();
    }

    // 매장명이 한글인 경우가 대부분이라 URL-safe slug는 사용자에게 안 받고 서버가 채번
    private String generateUniqueSlug() {
        String slug;
        do {
            slug = "shop-" + UUID.randomUUID().toString().substring(0, 8);
        } while (shopRepository.existsBySlug(slug));
        return slug;
    }

    @Transactional(readOnly = true)
    public CheckEmailResponse checkEmail(String email) {
        return new CheckEmailResponse(userRepository.existsByEmail(email));
    }

    public SignupResponse signup(SignupRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new BusinessException(ErrorCode.EMAIL_DUPLICATED);
        }

        User user = User.builder()
                .email(request.email())
                .password(passwordEncoder.encode(request.password()))
                .name(request.name())
                .phone(request.phone())
                .role(Role.OWNER)
                .build();
        userRepository.save(user);

        Shop shop = Shop.builder()
                .owner(user)
                .name(request.shopName())
                .slug(generateUniqueSlug())
                .build();
        shopRepository.save(shop);

        // 사장님도 예약 담당자로 배정 가능하도록 shop_user 행을 만들어둠 (직원 관리 목록에는 role=OWNER로 필터링되어 노출 안 됨)
        ShopUser ownerShopUser = ShopUser.builder()
                .shop(shop)
                .user(user)
                .role(Role.OWNER)
                .build();
        shopUserRepository.save(ownerShopUser);

        String accessToken = jwtProvider.createAccessToken(user.getId(), shop.getId(), user.getRole());
        String refreshToken = jwtProvider.createRefreshToken(user.getId());

        refreshTokenRepository.save(RefreshToken.builder()
                .user(user)
                .token(refreshToken)
                .expiresAt(jwtProvider.getRefreshTokenExpiry())
                .build());

        return new SignupResponse(
                user.getId(),
                user.getEmail(),
                user.getName(),
                user.getRole(),
                shop.getId(),
                accessToken,
                refreshToken
        );
    }

    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }

        Shop shop = resolveShop(user);

        String accessToken = jwtProvider.createAccessToken(user.getId(), shop.getId(), user.getRole());
        String refreshToken = jwtProvider.createRefreshToken(user.getId());

        refreshTokenRepository.save(RefreshToken.builder()
                .user(user)
                .token(refreshToken)
                .expiresAt(jwtProvider.getRefreshTokenExpiry())
                .build());

        return new LoginResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                shop.getId(),
                shop.getName(),
                accessToken,
                refreshToken,
                resolvePictureUrl(user)
        );
    }

    private String resolvePictureUrl(User user) {
        return user.getProfileImageKey() != null ? s3PhotoUrlService.presignGetUrl(user.getProfileImageKey()) : null;
    }

    // 재사용 탐지 시 revokeAllByUserId를 실행한 뒤 BusinessException을 던지는데,
    // 기본 rollback 정책이면 그 예외 때문에 방금 실행한 revoke UPDATE까지 롤백되어 버림
    // (탈취 의심 세션이 살아남는 심각한 문제) -> BusinessException은 롤백하지 않도록 예외 처리
    @Transactional(noRollbackFor = BusinessException.class)
    public ReissueResponse reissue(ReissueRequest request) {
        String tokenValue = request.refreshToken();

        if (!jwtProvider.validate(tokenValue)) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }

        RefreshToken stored = refreshTokenRepository.findByToken(tokenValue)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TOKEN));

        if (stored.isRevoked()) {
            // 이미 로테이션되어 폐기된 토큰의 재사용 시도 → 탈취 의심, 해당 유저 세션 전체 무효화
            refreshTokenRepository.revokeAllByUserId(stored.getUser().getId(), OffsetDateTime.now());
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_REUSED);
        }

        if (stored.isExpired()) {
            throw new BusinessException(ErrorCode.EXPIRED_TOKEN);
        }

        User user = stored.getUser();
        Shop shop = resolveShop(user);

        stored.revoke();

        String newAccessToken = jwtProvider.createAccessToken(user.getId(), shop.getId(), user.getRole());
        String newRefreshToken = jwtProvider.createRefreshToken(user.getId());

        refreshTokenRepository.save(RefreshToken.builder()
                .user(user)
                .token(newRefreshToken)
                .expiresAt(jwtProvider.getRefreshTokenExpiry())
                .build());

        return new ReissueResponse(newAccessToken, newRefreshToken);
    }

    // 재사용 탐지 때 쓰는 것과 같은 메서드 재사용 — 로그아웃도 결국 "이 유저의 모든 세션을
    // 더 이상 못 쓰게 만든다"는 점에서 동일한 동작이라 별도 메서드를 새로 안 만듦
    public void logout(UUID userId) {
        refreshTokenRepository.revokeAllByUserId(userId, OffsetDateTime.now());
    }
}
