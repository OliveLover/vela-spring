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

    // StaffService.createStaff()가 더 이상 User를 만들지 않으므로 단순 존재 체크로 충분함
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

        // 사장님도 예약 담당자로 배정 가능하도록 shop_user 행을 만들어둠(직원 관리 목록에는
        // role=OWNER로 필터링되어 노출 안 됨). email/name/phone은 User를 그대로 미러링한
        // 표시 전용 사본 — listBookableStaff()/감사이력 표시가 OWNER·직원 구분 없이 항상
        // ShopUser 필드만 읽으면 되게 하기 위함(비밀번호는 복사 안 함, 오너 로그인은 계속 User로)
        ShopUser ownerShopUser = ShopUser.builder()
                .shop(shop)
                .user(user)
                .email(user.getEmail())
                .name(user.getName())
                .phone(user.getPhone())
                .role(Role.OWNER)
                .build();
        shopUserRepository.save(ownerShopUser);

        String accessToken = jwtProvider.createAccessToken(ownerShopUser.getId(), shop.getId(), Role.OWNER, user.getId());
        String refreshToken = jwtProvider.createRefreshToken(ownerShopUser.getId());

        refreshTokenRepository.save(RefreshToken.builder()
                .shopUser(ownerShopUser)
                .token(refreshToken)
                .expiresAt(jwtProvider.getRefreshTokenExpiry())
                .build());

        return new SignupResponse(
                ownerShopUser.getId(),
                user.getId(),
                user.getEmail(),
                user.getName(),
                Role.OWNER,
                shop.getId(),
                accessToken,
                refreshToken
        );
    }

    // request.asStaff()로 완전히 다른 두 경로를 탐 — 사장님은 User(email+password)로 인증하고,
    // 직원은 더 이상 User를 거치지 않고 ShopUser 자신의 email+password로 직접 인증함. 실패
    // 사유는 구분해서 안 알려줌(기존 관례). 2026-10-25 수정: 예전엔 shopSlug가 비었는지만 보고
    // 분기했는데, 그러면 "직원 탭인데 매장코드를 안 적은 요청"도 프론트 검증을 우회하면(또는
    // 직접 API 호출하면) 그냥 사장님 로그인으로 처리돼버리는 모호함이 있었음 — asStaff를
    // 프론트가 명시적으로 보내게 해서 백엔드가 직접 판단하도록 바꿈
    public LoginResponse login(LoginRequest request) {
        if (!request.asStaff()) {
            return loginAsOwner(request);
        }
        if (request.shopSlug() == null || request.shopSlug().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "매장 코드를 입력해주세요.");
        }
        return loginAsStaff(request);
    }

    private LoginResponse loginAsOwner(LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
        Shop shop = shopRepository.findByOwnerId(user.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
        ShopUser shopUser = shopUserRepository.findByUserIdAndShopId(user.getId(), shop.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));

        return issueLoginResponse(shopUser, Role.OWNER, user.getId(), resolvePictureUrl(user));
    }

    private LoginResponse loginAsStaff(LoginRequest request) {
        Shop shop = shopRepository.findBySlug(request.shopSlug())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
        ShopUser shopUser = shopUserRepository.findByShopIdAndEmail(shop.getId(), request.email())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
        if (!passwordEncoder.matches(request.password(), shopUser.getPassword())) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
        if (!shopUser.isActive()) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }

        return issueLoginResponse(shopUser, shopUser.getRole(), null, null);
    }

    private LoginResponse issueLoginResponse(ShopUser shopUser, Role effectiveRole, UUID userId, String pictureUrl) {
        Shop shop = shopUser.getShop();
        String accessToken = jwtProvider.createAccessToken(shopUser.getId(), shop.getId(), effectiveRole, userId);
        String refreshToken = jwtProvider.createRefreshToken(shopUser.getId());

        refreshTokenRepository.save(RefreshToken.builder()
                .shopUser(shopUser)
                .token(refreshToken)
                .expiresAt(jwtProvider.getRefreshTokenExpiry())
                .build());

        return new LoginResponse(
                shopUser.getId(),
                userId,
                shopUser.getName(),
                shopUser.getEmail(),
                effectiveRole,
                shop.getId(),
                shop.getName(),
                accessToken,
                refreshToken,
                pictureUrl
        );
    }

    private String resolvePictureUrl(User user) {
        return user.getProfileImageKey() != null ? s3PhotoUrlService.presignGetUrl(user.getProfileImageKey()) : null;
    }

    // 재사용 탐지 시 revokeAllByShopUserId를 실행한 뒤 BusinessException을 던지는데,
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
            // 이미 로테이션되어 폐기된 토큰의 재사용 시도 → 탈취 의심, 이 로그인 세션 전체 무효화
            refreshTokenRepository.revokeAllByShopUserId(stored.getShopUser().getId(), OffsetDateTime.now());
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_REUSED);
        }

        if (stored.isExpired()) {
            throw new BusinessException(ErrorCode.EXPIRED_TOKEN);
        }

        // 토큰이 가리키는 ShopUser를 그대로 다시 불러옴 — 전역 role과 매장 role이 달라서 생기던
        // 혼동 자체가 없어짐(재조회할 두 번째 신원이 없음, 2026-10-24 User/ShopUser 분리).
        // 비활성화/삭제된 직원의 리프레시 토큰이 만료 전까지 계속 유효하던 갭도 겸사겸사 막음
        ShopUser shopUser = stored.getShopUser();
        if (shopUser.isDeleted() || !shopUser.isActive()) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }

        UUID userId = shopUser.getUser() != null ? shopUser.getUser().getId() : null;
        Shop shop = shopUser.getShop();

        stored.revoke();

        String newAccessToken = jwtProvider.createAccessToken(shopUser.getId(), shop.getId(), shopUser.getRole(), userId);
        String newRefreshToken = jwtProvider.createRefreshToken(shopUser.getId());

        refreshTokenRepository.save(RefreshToken.builder()
                .shopUser(shopUser)
                .token(newRefreshToken)
                .expiresAt(jwtProvider.getRefreshTokenExpiry())
                .build());

        return new ReissueResponse(newAccessToken, newRefreshToken);
    }

    public void logout(UUID shopUserId) {
        refreshTokenRepository.revokeAllByShopUserId(shopUserId, OffsetDateTime.now());
    }
}
