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
import com.olivelover.vela.domain.billing.entity.BillingCycle;
import com.olivelover.vela.domain.billing.entity.ShopSubscription;
import com.olivelover.vela.domain.billing.entity.SubscriptionStatus;
import com.olivelover.vela.domain.billing.repository.ShopSubscriptionRepository;
import com.olivelover.vela.domain.plan.entity.Plan;
import com.olivelover.vela.domain.plan.repository.PlanRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.config.AppProperties;
import com.olivelover.vela.global.email.EmailService;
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

    private static final int VERIFICATION_TOKEN_VALIDITY_HOURS = 24;
    private static final int RESET_TOKEN_VALIDITY_MINUTES = 60;
    // 재발송 버튼 연타/반복 요청으로 메일이 스팸처럼 여러 통 나가는 것과 SES 일일 발송 한도
    // 소진을 막기 위한 쿨다운(2026-11-09). 토큰 발급 시각을 따로 저장하지 않고, 만료시각에서
    // 유효기간만큼 거꾸로 빼서 "언제 발급했는지"를 역산함(만료시각 = 발급시각 + 유효기간이라
    // 항상 정확함) — 새 컬럼 없이 기존 필드만으로 충분함
    private static final int RESEND_COOLDOWN_SECONDS = 60;

    private final UserRepository userRepository;
    private final ShopRepository shopRepository;
    private final ShopUserRepository shopUserRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final S3PhotoUrlService s3PhotoUrlService;
    private final EmailService emailService;
    private final AppProperties appProperties;
    private final PlanRepository planRepository;
    private final ShopSubscriptionRepository shopSubscriptionRepository;

    // 매장명이 한글인 경우가 대부분이라 URL-safe slug는 사용자에게 안 받고 서버가 채번
    private String generateUniqueSlug() {
        String slug;
        do {
            slug = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        } while (shopRepository.existsBySlug(slug));
        return slug;
    }

    // 가입 slug(10자리)보다 훨씬 긴 엔트로피가 필요한 인증/재설정 토큰용 — UUID 두 개를 이어붙여
    // 추측 불가능한 수준으로 만듦
    private String generateToken() {
        return UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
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
        String verificationToken = generateToken();
        user.issueEmailVerificationToken(verificationToken, OffsetDateTime.now().plusHours(VERIFICATION_TOKEN_VALIDITY_HOURS));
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

        // 신규 매장에 "기본 구독" 플랜을 자동 배정 — 관리자가 플랜 관리 화면에서 is_default로
        // 지정해둔 플랜이 있으면 그걸 배정하고 구독 상태는 ACTIVE, 없으면 플랜 없이 TRIALING만
        // 만듦(2026-11-24). 이게 있어야 "구독 관리" 화면에 모든 매장이 빠짐없이 나타남
        Plan defaultPlan = planRepository.findByIsDefaultTrue().orElse(null);
        if (defaultPlan != null) {
            shop.assignPlan(defaultPlan);
        }
        ShopSubscription subscription = ShopSubscription.builder()
                .shop(shop)
                .status(defaultPlan != null ? SubscriptionStatus.ACTIVE : SubscriptionStatus.TRIALING)
                .billingCycle(BillingCycle.MONTHLY)
                .build();
        shopSubscriptionRepository.save(subscription);

        emailService.sendVerificationEmail(user.getEmail(), buildVerifyUrl(verificationToken));

        // 이메일 인증 전엔 로그인 자체를 막기로 해서(2026-11-09), 가입 시점엔 토큰을 발급하지
        // 않음 — 프론트는 "인증 메일을 보냈어요" 안내만 보여주고 로그인 화면으로 보냄
        return new SignupResponse(
                ownerShopUser.getId(),
                user.getId(),
                user.getEmail(),
                user.getName(),
                Role.OWNER,
                shop.getId()
        );
    }

    private String buildVerifyUrl(String token) {
        return appProperties.frontendBaseUrl() + "/verify-email?token=" + token;
    }

    private String buildResetUrl(String token) {
        return appProperties.frontendBaseUrl() + "/reset-password?token=" + token;
    }

    public void verifyEmail(String token) {
        User user = userRepository.findByEmailVerificationToken(token)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_VERIFICATION_TOKEN));
        if (user.getEmailVerificationExpiresAt() == null
                || user.getEmailVerificationExpiresAt().isBefore(OffsetDateTime.now())) {
            throw new BusinessException(ErrorCode.INVALID_VERIFICATION_TOKEN);
        }
        user.markEmailVerified();
    }

    // 이미 인증된 이메일이거나 존재하지 않는 이메일이어도 똑같이 조용히 끝남(이메일 존재 여부를
    // 알려주지 않기 위함 — forgotPassword와 동일한 원칙)
    public void resendVerification(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            if (user.isEmailVerified()) return;
            if (withinCooldown(user.getEmailVerificationExpiresAt(), VERIFICATION_TOKEN_VALIDITY_HOURS * 60L * 60)) return;
            String token = generateToken();
            user.issueEmailVerificationToken(token, OffsetDateTime.now().plusHours(VERIFICATION_TOKEN_VALIDITY_HOURS));
            emailService.sendVerificationEmail(user.getEmail(), buildVerifyUrl(token));
        });
    }

    // 존재하지 않는 이메일이어도 항상 성공처럼 응답(컨트롤러 쪽에서) — 가입 여부를 추측할 수
    // 있는 단서를 안 줌(사용자 열거 공격 방지). 쿨다운에 걸려도 똑같이 조용히 끝남(같은 이유)
    public void forgotPassword(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            if (withinCooldown(user.getPasswordResetExpiresAt(), RESET_TOKEN_VALIDITY_MINUTES * 60L)) return;
            String token = generateToken();
            user.issuePasswordResetToken(token, OffsetDateTime.now().plusMinutes(RESET_TOKEN_VALIDITY_MINUTES));
            emailService.sendPasswordResetEmail(user.getEmail(), buildResetUrl(token));
        });
    }

    // expiresAt이 있으면 거기서 validitySeconds만큼 빼서 발급 시각을 구하고, 그로부터
    // RESEND_COOLDOWN_SECONDS가 아직 안 지났으면 true
    private boolean withinCooldown(OffsetDateTime expiresAt, long validitySeconds) {
        if (expiresAt == null) return false;
        OffsetDateTime issuedAt = expiresAt.minusSeconds(validitySeconds);
        return issuedAt.plusSeconds(RESEND_COOLDOWN_SECONDS).isAfter(OffsetDateTime.now());
    }

    // 사장님(User)과 직원(ShopUser)이 토큰을 같은 공개 엔드포인트로 재설정함 — 프론트 화면도
    // 하나만 있으면 됨. 토큰 자체가 전역에서 유일한 식별자라 어느 테이블 소속인지 굳이 따로
    // 넘겨받을 필요가 없고, 그냥 두 테이블을 순서대로 찾아보면 됨(2026-11-09, 직원 비밀번호
    // 재설정 추가 — 단, 직원 본인은 셀프서비스로 요청 못 하고 사장님/매니저가 대신 트리거함,
    // StaffService.resetStaffPassword 참고)
    public void resetPassword(String token, String newPassword) {
        var ownerUser = userRepository.findByPasswordResetToken(token);
        if (ownerUser.isPresent()) {
            User user = ownerUser.get();
            if (user.getPasswordResetExpiresAt() == null || user.getPasswordResetExpiresAt().isBefore(OffsetDateTime.now())) {
                throw new BusinessException(ErrorCode.INVALID_RESET_TOKEN);
            }
            user.changePassword(passwordEncoder.encode(newPassword));
            user.clearPasswordResetToken();
            // 비밀번호가 바뀌었으니 기존 세션 전부 무효화 — changePassword()(마이페이지)와 동일한 보안 패턴
            shopUserRepository.findByUserId(user.getId())
                    .ifPresent(shopUser -> refreshTokenRepository.revokeAllByShopUserId(shopUser.getId(), OffsetDateTime.now()));
            return;
        }

        ShopUser shopUser = shopUserRepository.findByPasswordResetToken(token)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_RESET_TOKEN));
        if (shopUser.getPasswordResetExpiresAt() == null || shopUser.getPasswordResetExpiresAt().isBefore(OffsetDateTime.now())) {
            throw new BusinessException(ErrorCode.INVALID_RESET_TOKEN);
        }
        shopUser.changePassword(passwordEncoder.encode(newPassword));
        shopUser.clearPasswordResetToken();
        refreshTokenRepository.revokeAllByShopUserId(shopUser.getId(), OffsetDateTime.now());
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
        // SUPER_ADMIN은 이 탭으로 로그인할 수 없음 — OTP 없이 비밀번호만으로 들어오는 경로를
        // 완전히 막아서 /admin/auth/login(2FA 필수)만이 유일한 진입점이 되게 함(2026-11-22)
        if (user.getRole() == Role.SUPER_ADMIN) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
        // 이메일 인증 전엔 로그인 자체를 막음(2026-11-09) — 비밀번호까지 확인한 뒤에 걸러야
        // "이 이메일이 가입돼 있는지" 여부가 LOGIN_FAILED와 구분되어 새나가지 않음
        if (!user.isEmailVerified()) {
            throw new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED);
        }
        // SUPER_ADMIN이 매장/사용자 관리 화면에서 비활성화한 계정은 로그인 자체를 막음(2026-11-22)
        if (!user.isActive()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DEACTIVATED);
        }
        Shop shop = shopRepository.findByOwnerId(user.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
        if (!shop.isActive()) {
            throw new BusinessException(ErrorCode.SHOP_DEACTIVATED);
        }
        ShopUser shopUser = shopUserRepository.findByUserIdAndShopId(user.getId(), shop.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));

        return issueLoginResponse(shopUser, Role.OWNER, user.getId(), resolvePictureUrl(user));
    }

    private LoginResponse loginAsStaff(LoginRequest request) {
        Shop shop = shopRepository.findBySlug(request.shopSlug())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
        // SUPER_ADMIN이 매장 관리 화면에서 비활성화한 매장은 소속 직원 전부 로그인을 막음(2026-11-22)
        if (!shop.isActive()) {
            throw new BusinessException(ErrorCode.SHOP_DEACTIVATED);
        }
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

        // 매장/사용자 비활성화가 이미 발급된 리프레시 토큰에도 적용되게(2026-11-22) — SUPER_ADMIN은
        // 자기 소속 더미 매장(Vela Admin)을 실수로 비활성화해도 스스로 잠기지 않도록 예외
        if (shopUser.getRole() != Role.SUPER_ADMIN) {
            if (!shop.isActive()) {
                throw new BusinessException(ErrorCode.SHOP_DEACTIVATED);
            }
            if (userId != null) {
                User user = userRepository.findById(userId).orElse(null);
                if (user != null && !user.isActive()) {
                    throw new BusinessException(ErrorCode.ACCOUNT_DEACTIVATED);
                }
            }
        }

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
