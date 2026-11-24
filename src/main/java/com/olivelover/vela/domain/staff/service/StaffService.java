package com.olivelover.vela.domain.staff.service;

import com.olivelover.vela.domain.auth.repository.RefreshTokenRepository;
import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.plan.entity.Plan;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.staff.dto.ChangeStaffPasswordRequest;
import com.olivelover.vela.domain.staff.dto.CreateStaffRequest;
import com.olivelover.vela.domain.staff.dto.StaffEmailCheckResponse;
import com.olivelover.vela.domain.staff.dto.StaffMeResponse;
import com.olivelover.vela.domain.staff.dto.StaffResponse;
import com.olivelover.vela.domain.staff.dto.UpdateStaffMeRequest;
import com.olivelover.vela.domain.staff.dto.UpdateStaffRequest;
import com.olivelover.vela.domain.user.dto.AvatarPresetResponse;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.global.config.AppProperties;
import com.olivelover.vela.global.config.S3Properties;
import com.olivelover.vela.global.email.EmailService;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class StaffService {

    private static final String AVATAR_PRESET_PREFIX = "profile-image/default/";
    private static final Set<String> ALLOWED_AVATAR_CONTENT_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    // AuthService의 비밀번호 재설정 토큰과 동일한 유효기간/쿨다운
    private static final int RESET_TOKEN_VALIDITY_MINUTES = 60;
    private static final int RESEND_COOLDOWN_SECONDS = 60;

    private final ShopRepository shopRepository;
    private final ShopUserRepository shopUserRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final S3Client s3Client;
    private final S3Properties s3Properties;
    private final S3PhotoUrlService s3PhotoUrlService;
    private final EmailService emailService;
    private final AppProperties appProperties;
    private final ShopActivityService shopActivityService;

    // 직원(ShopUser)은 더 이상 User를 거치지 않고 자기 email을 직접 가지므로, "이 매장에 이미
    // 있는 이메일인가"만 보면 됨(2026-10-24, User/ShopUser 완전 분리 — 예전엔 User 테이블까지
    // 거슬러 올라가 "다른 매장 소속이면 재사용 허용" 분기가 있었는데, 이제 매장마다 완전히
    // 독립된 계정이라 그 분기 자체가 사라짐)
    @Transactional(readOnly = true)
    public StaffEmailCheckResponse checkEmail(UUID shopId, String email) {
        return new StaffEmailCheckResponse(shopUserRepository.existsByShopIdAndEmail(shopId, email));
    }

    public StaffResponse createStaff(UUID shopId, CreateStaffRequest request, UUID actorShopUserId) {
        if (request.role() == Role.OWNER) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        if (shopUserRepository.existsByShopIdAndEmail(shopId, request.email())) {
            throw new BusinessException(ErrorCode.EMAIL_DUPLICATED);
        }
        // 새로 만드는 직원은 항상 active=true로 시작하므로(ShopUser.builder()), 생성 시점에도
        // 활성화와 동일한 정원 체크가 필요함(2026-11-23)
        assertStaffLimitNotExceeded(shop);
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        ShopUser shopUser = ShopUser.builder()
                .shop(shop)
                .email(request.email())
                .password(passwordEncoder.encode(request.password()))
                .name(request.name())
                .phone(request.phone())
                .role(request.role())
                .createdBy(actor)
                .build();
        shopUserRepository.save(shopUser);
        shopActivityService.record(shopId, actorShopUserId, "직원 \"" + shopUser.getName() + "\"님을 추가했어요",
                ShopActivityTargetType.STAFF, shopUser.getId());

        return toResponse(shopUser);
    }

    // 직원 관리 목록 — 사장님(OWNER) 본인은 직원 CRUD 대상이 아니라서 제외
    @Transactional(readOnly = true)
    public List<StaffResponse> listStaff(UUID shopId) {
        return shopUserRepository.findByShopIdAndIsDeletedFalse(shopId).stream()
                .filter(shopUser -> shopUser.getRole() != Role.OWNER)
                .map(this::toResponse)
                .toList();
    }

    // 예약 담당자 선택용 목록 — 사장님도 직접 시술을 맡을 수 있어 OWNER 포함
    @Transactional(readOnly = true)
    public List<StaffResponse> listBookableStaff(UUID shopId) {
        return shopUserRepository.findByShopIdAndIsDeletedFalse(shopId).stream()
                .map(this::toResponse)
                .toList();
    }

    public StaffResponse updateStaff(UUID shopId, UUID shopUserId, UpdateStaffRequest request, UUID actorShopUserId) {
        if (request.role() == Role.OWNER) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        ShopUser shopUser = findOwnedShopUser(shopId, shopUserId);
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        // 이제 이 ShopUser 자신의 필드만 바꾸면 됨 — 예전엔 shopUser.getUser()를 거쳐 공유
        // User를 고쳐서, 같은 사람이 소속된 다른 매장까지 이름/전화번호가 같이 바뀌는 숨은
        // 버그가 있었는데, 애초에 공유되는 User가 없어져서 구조적으로 사라짐(2026-10-24)
        shopUser.changeRole(request.role());
        shopUser.changeName(request.name());
        shopUser.updatePhone(request.phone());
        shopUser.markUpdatedBy(actor);

        if (request.isActive() && !shopUser.isActive()) {
            // 플랜 다운그레이드로 전원 비활성화된 뒤 사장님/매니저가 한 명씩 다시 켤 때,
            // 이 체크가 자연스럽게 "새 플랜의 정원까지만" 켜지게 막아줌(2026-11-23)
            assertStaffLimitNotExceeded(shopUser.getShop());
            shopUser.activate();
        } else if (!request.isActive() && shopUser.isActive()) {
            shopUser.deactivate();
        }

        shopActivityService.record(shopId, actorShopUserId, "직원 \"" + shopUser.getName() + "\"님 정보를 수정했어요",
                ShopActivityTargetType.STAFF, shopUser.getId());

        return toResponse(shopUser);
    }

    // 미리 준비해둔 기본 제공 이미지 목록 — UserService.listAvatarPresets()와 동일 로직(S3 경로가
    // 공유 자산이라 같은 프리픽스를 그대로 봄), 도메인이 달라 서비스 계층은 복제
    @Transactional(readOnly = true)
    public List<AvatarPresetResponse> listAvatarPresets() {
        List<S3Object> objects = s3Client.listObjectsV2(builder -> builder
                        .bucket(s3Properties.bucket())
                        .prefix(AVATAR_PRESET_PREFIX))
                .contents();

        return objects.stream()
                .filter(obj -> !obj.key().equals(AVATAR_PRESET_PREFIX))
                .sorted(Comparator.comparing(S3Object::key))
                .map(obj -> new AvatarPresetResponse(obj.key(), s3PhotoUrlService.presignGetUrl(obj.key())))
                .toList();
    }

    // 프로필 사진은 본인(/staff/me)만 바꿀 수 있음 — 직원 관리 화면(OWNER/MANAGER)에선 조회만
    // 가능하고 수정은 못 함(토큰 주체 자체가 수정 대상 행이라 shopId 교차 확인 불필요)
    public StaffMeResponse selectAvatarPreset(UUID shopUserId, String key) {
        if (!key.startsWith(AVATAR_PRESET_PREFIX)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "올바른 기본 이미지가 아니에요.");
        }
        ShopUser shopUser = findShopUser(shopUserId);
        deleteOldCustomAvatar(shopUser);
        shopUser.changeProfileImage(key);
        return toMeResponse(shopUser);
    }

    public StaffMeResponse uploadAvatar(UUID shopUserId, MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_AVATAR_CONTENT_TYPES.contains(contentType)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "jpg, png, webp 형식의 이미지만 업로드할 수 있어요.");
        }

        ShopUser shopUser = findShopUser(shopUserId);
        deleteOldCustomAvatar(shopUser);

        String s3Key = "profile-image/%s/%s.%s".formatted(shopUserId, UUID.randomUUID(), extensionFor(contentType));
        try {
            s3Client.putObject(
                    PutObjectRequest.builder().bucket(s3Properties.bucket()).key(s3Key).contentType(contentType).build(),
                    RequestBody.fromInputStream(file.getInputStream(), file.getSize())
            );
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "프로필 사진 업로드에 실패했어요.");
        }

        shopUser.changeProfileImage(s3Key);
        return toMeResponse(shopUser);
    }

    // 직접 업로드한 이전 사진(profile-image/{shopUserId}/...)만 정리 — 기본 제공 이미지는 다른
    // 사용자도 같이 참조하는 공유 자산이라 지우면 안 됨
    private void deleteOldCustomAvatar(ShopUser shopUser) {
        String oldKey = shopUser.getProfileImageKey();
        if (oldKey != null && oldKey.startsWith("profile-image/" + shopUser.getId() + "/")) {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(s3Properties.bucket()).key(oldKey).build());
        }
    }

    private String extensionFor(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            default -> "webp";
        };
    }

    private StaffResponse toResponse(ShopUser shopUser) {
        return StaffResponse.from(shopUser, pictureUrlOf(shopUser));
    }

    private StaffMeResponse toMeResponse(ShopUser shopUser) {
        return StaffMeResponse.from(shopUser, pictureUrlOf(shopUser));
    }

    private String pictureUrlOf(ShopUser shopUser) {
        return shopUser.getProfileImageKey() != null
                ? s3PhotoUrlService.presignGetUrl(shopUser.getProfileImageKey())
                : null;
    }

    // 직원 본인은 비밀번호 재설정을 셀프서비스로 못 함 — 사장님/매니저가 직원관리 화면에서
    // 대신 트리거해서 그 직원 이메일로 재설정 링크를 보내줌(2026-11-09). 링크를 누르면
    // /auth/reset-password(공개 엔드포인트, User/ShopUser 둘 다 토큰으로 찾아봄)로 처리됨
    public StaffResponse resetStaffPassword(UUID shopId, UUID shopUserId) {
        ShopUser shopUser = findOwnedShopUser(shopId, shopUserId);
        // 사장님/매니저가 실수로 연타해도 메일이 여러 통 안 나가게 쿨다운(AuthService와 동일한
        // 이유) — 여긴 로그인한 사장님이 자기 직원한테 보내는 거라 숨길 이유가 없으니, 조용히
        // 무시하는 대신 명확한 에러로 알려줌(자기서비스인 forgotPassword/resendVerification과의 차이)
        if (shopUser.getPasswordResetExpiresAt() != null) {
            OffsetDateTime issuedAt = shopUser.getPasswordResetExpiresAt().minusMinutes(RESET_TOKEN_VALIDITY_MINUTES);
            if (issuedAt.plusSeconds(RESEND_COOLDOWN_SECONDS).isAfter(OffsetDateTime.now())) {
                throw new BusinessException(ErrorCode.PASSWORD_RESET_COOLDOWN);
            }
        }
        String token = generateToken();
        shopUser.issuePasswordResetToken(token, OffsetDateTime.now().plusMinutes(RESET_TOKEN_VALIDITY_MINUTES));
        emailService.sendPasswordResetEmail(shopUser.getEmail(), buildResetUrl(token));
        // 갱신된 passwordResetExpiresAt을 그대로 응답에 실어줌 — 프론트가 모달을 닫았다 열어도
        // 쿨다운 남은 시간을 정확히 다시 계산할 수 있게(2026-11-10)
        return toResponse(shopUser);
    }

    private String buildResetUrl(String token) {
        return appProperties.frontendBaseUrl() + "/reset-password?token=" + token;
    }

    // AuthService.generateToken()과 동일한 패턴(UUID 두 개를 이어붙여 추측 불가능한 수준으로)
    private String generateToken() {
        return UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
    }

    public void deleteStaff(UUID shopId, UUID shopUserId) {
        ShopUser shopUser = findOwnedShopUser(shopId, shopUserId);

        if (shopUser.isActive()) {
            throw new BusinessException(ErrorCode.STAFF_STILL_ACTIVE);
        }

        shopUser.delete();
    }

    // 직원 자기 정보 수정(/staff/me) — 토큰 주체 자체가 수정 대상 행이라 shopId 교차 확인 불필요
    @Transactional(readOnly = true)
    public StaffMeResponse getMe(UUID shopUserId) {
        return toMeResponse(findShopUser(shopUserId));
    }

    public StaffMeResponse updateMe(UUID shopUserId, UpdateStaffMeRequest request) {
        ShopUser shopUser = findShopUser(shopUserId);
        shopUser.changeName(request.name());
        shopUser.updatePhone(request.phone());
        return toMeResponse(shopUser);
    }

    public void changeMyPassword(UUID shopUserId, ChangeStaffPasswordRequest request) {
        ShopUser shopUser = findShopUser(shopUserId);
        if (!passwordEncoder.matches(request.currentPassword(), shopUser.getPassword())) {
            throw new BusinessException(ErrorCode.INVALID_CURRENT_PASSWORD);
        }
        shopUser.changePassword(passwordEncoder.encode(request.newPassword()));
        // 비밀번호를 바꾸는 이유 중 하나가 "내 계정에 누가 접근했을까봐"이므로, 지금 막 비밀번호를
        // 입력해 인증한 이 세션을 포함해 모든 refresh token을 무효화 — 탈취된 세션이 있었다면
        // 여기서 같이 끊김(본인은 재로그인 필요, 로그아웃 때와 동일한 패턴)
        refreshTokenRepository.revokeAllByShopUserId(shopUserId, OffsetDateTime.now());
    }

    private ShopUser findShopUser(UUID shopUserId) {
        return shopUserRepository.findById(shopUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STAFF_NOT_FOUND));
    }

    // 플랜이 없는 매장(아직 전부)은 제한 없음 — OWNER는 "직원" 집계에서 제외
    private void assertStaffLimitNotExceeded(Shop shop) {
        Plan plan = shop.getPlan();
        if (plan == null || plan.getMaxStaff() == null) return;

        long activeCount = shopUserRepository.countByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shop.getId(), Role.OWNER);
        if (activeCount >= plan.getMaxStaff()) {
            throw new BusinessException(ErrorCode.PLAN_STAFF_LIMIT_EXCEEDED,
                    "플랜 최대 직원 수(%d명)를 초과했어요.".formatted(plan.getMaxStaff()));
        }
    }

    private ShopUser findOwnedShopUser(UUID shopId, UUID shopUserId) {
        ShopUser shopUser = shopUserRepository.findById(shopUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STAFF_NOT_FOUND));

        if (shopUser.isDeleted() || !shopUser.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.STAFF_NOT_FOUND);
        }

        return shopUser;
    }
}
