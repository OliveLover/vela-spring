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

    // 매장명이 한글인 경우가 대부분이라 URL-safe slug는 사용자에게 안 받고 서버가 채번
    private String generateUniqueSlug() {
        String slug;
        do {
            slug = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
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
                .shop(shop)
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

        // 한 유저가 여러 매장에 소속될 수 있어서(알바처럼 여러 매장에서 일하는 경우), "유저 →
        // 매장"으로 거슬러 올라가면 모호해짐. 그래서 매장코드(slug)를 보냈는지로 분기함 — user.role이
        // 전역 OWNER라고 해서 곧바로 "그 사람 소유 매장"으로 단정하면 안 됨: OWNER가 동시에 다른
        // 매장의 직원(ShopUser.role=STAFF/MANAGER)일 수도 있어서, user.role만 보고 분기하면 그
        // 사람이 매장코드를 정확히 보내도 무시된 채 항상 본인 소유 매장으로 로그인돼버리는 버그가
        // 있었음(2026-10-24 수정). 매장코드를 안 보낸 경우에만 "본인 소유 매장" 경로를 쓰고(기존
        // 사장님 로그인 탭 그대로), 보낸 경우엔 전역 role과 무관하게 항상 그 매장의 ShopUser 기준으로
        // 판단함. 틀린 이유는 구분해서 안 알려줌(기존 LOGIN_FAILED 관례와 동일)
        Shop shop;
        Role effectiveRole;
        if (request.shopSlug() == null || request.shopSlug().isBlank()) {
            if (user.getRole() != Role.OWNER) {
                throw new BusinessException(ErrorCode.LOGIN_FAILED);
            }
            shop = shopRepository.findByOwnerId(user.getId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
            effectiveRole = Role.OWNER;
        } else {
            Shop targetShop = shopRepository.findBySlug(request.shopSlug())
                    .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
            ShopUser shopUser = shopUserRepository.findByUserIdAndShopId(user.getId(), targetShop.getId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
            if (!shopUser.isActive()) {
                throw new BusinessException(ErrorCode.LOGIN_FAILED);
            }
            shop = targetShop;
            // 같은 유저라도 매장마다 역할이 다를 수 있어서(여러 매장에서 일하는 경우), 유저의
            // 전역 role이 아니라 "이 매장에서의" role을 토큰에 실음
            effectiveRole = shopUser.getRole();
        }

        String accessToken = jwtProvider.createAccessToken(user.getId(), shop.getId(), effectiveRole);
        String refreshToken = jwtProvider.createRefreshToken(user.getId());

        refreshTokenRepository.save(RefreshToken.builder()
                .user(user)
                .shop(shop)
                .token(refreshToken)
                .expiresAt(jwtProvider.getRefreshTokenExpiry())
                .build());

        return new LoginResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                effectiveRole,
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
        // 매장을 다시 추측하지 않고, 로그인 시점에 이 토큰에 저장해둔 매장을 그대로 재사용
        // (한 유저가 여러 매장에 소속될 수 있어서 재발급 시점엔 더 이상 추측이 안 됨)
        Shop shop = stored.getShop();
        if (shop == null) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }

        // OWNER는 역할이 바뀔 일이 없어 그대로 사용. 그 외엔 로그인 이후 이 매장에서의 역할이
        // 바뀌었을 수도 있으니(예: STAFF -> MANAGER) 매번 ShopUser에서 다시 조회
        Role effectiveRole = user.getRole() == Role.OWNER
                ? Role.OWNER
                : shopUserRepository.findByUserIdAndShopId(user.getId(), shop.getId())
                        .map(ShopUser::getRole)
                        .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TOKEN));

        stored.revoke();

        String newAccessToken = jwtProvider.createAccessToken(user.getId(), shop.getId(), effectiveRole);
        String newRefreshToken = jwtProvider.createRefreshToken(user.getId());

        refreshTokenRepository.save(RefreshToken.builder()
                .user(user)
                .shop(shop)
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
