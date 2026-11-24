package com.olivelover.vela.domain.user.service;

import com.olivelover.vela.domain.auth.repository.RefreshTokenRepository;
import com.olivelover.vela.domain.user.dto.AvatarPresetResponse;
import com.olivelover.vela.domain.user.dto.ChangePasswordRequest;
import com.olivelover.vela.domain.user.dto.UpdateUserMeRequest;
import com.olivelover.vela.domain.user.dto.UserMeResponse;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.global.config.S3Properties;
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
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.Comparator;

// 헤더의 "내 계정" 영역에서 쓰는 내 정보 조회/수정 — 매장 설정(shop/settings)과는 별개로,
// 로그인한 사용자 개인(User) 정보(이름/연락처/비밀번호/프로필 사진)만 다룸
@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private static final String AVATAR_PRESET_PREFIX = "profile-image/default/";
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final UserRepository userRepository;
    private final ShopUserRepository shopUserRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final S3Client s3Client;
    private final S3Properties s3Properties;
    private final S3PhotoUrlService s3PhotoUrlService;

    @Transactional(readOnly = true)
    public UserMeResponse getMe(UUID userId) {
        return toResponse(findUser(userId));
    }

    public UserMeResponse updateMe(UUID userId, UpdateUserMeRequest request) {
        User user = findUser(userId);
        user.changeName(request.name());
        user.updatePhone(request.phone());
        // OWNER 본인의 ShopUser 행은 User를 그대로 미러링한 표시 전용 사본이라, 여기서도
        // 같이 동기화해야 직원목록(listBookableStaff)·감사이력 표시가 옛날 이름으로 안 남음
        shopUserRepository.findByUserId(userId).ifPresent(shopUser -> {
            shopUser.changeName(request.name());
            shopUser.updatePhone(request.phone());
        });
        return toResponse(user);
    }

    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = findUser(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new BusinessException(ErrorCode.INVALID_CURRENT_PASSWORD);
        }
        user.changePassword(passwordEncoder.encode(request.newPassword()));
        // 비밀번호를 바꾸는 이유 중 하나가 "내 계정에 누가 접근했을까봐"이므로, 지금 막 비밀번호를
        // 입력해 인증한 이 세션을 포함해 모든 refresh token을 무효화 — 탈취된 세션이 있었다면
        // 여기서 같이 끊김(본인은 재로그인 필요, 로그아웃 때와 동일한 패턴)
        shopUserRepository.findByUserId(userId)
                .ifPresent(shopUser -> refreshTokenRepository.revokeAllByShopUserId(shopUser.getId(), OffsetDateTime.now()));
    }

    // 미리 준비해둔 기본 제공 이미지 목록(profile-image/default/ 아래 전부) — 코드 수정 없이
    // S3에 이미지만 추가/삭제하면 바로 반영됨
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

    public UserMeResponse selectAvatarPreset(UUID userId, String key) {
        if (!key.startsWith(AVATAR_PRESET_PREFIX)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "올바른 기본 이미지가 아니에요.");
        }
        User user = findUser(userId);
        deleteOldCustomAvatar(user);
        user.changeProfileImage(key);
        syncProfileImageToShopUser(userId, key);
        return toResponse(user);
    }

    public UserMeResponse uploadAvatar(UUID userId, MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "jpg, png, webp 형식의 이미지만 업로드할 수 있어요.");
        }

        User user = findUser(userId);
        deleteOldCustomAvatar(user);

        String s3Key = "profile-image/%s/%s.%s".formatted(userId, UUID.randomUUID(), extensionFor(contentType));
        try {
            s3Client.putObject(
                    PutObjectRequest.builder().bucket(s3Properties.bucket()).key(s3Key).contentType(contentType).build(),
                    RequestBody.fromInputStream(file.getInputStream(), file.getSize())
            );
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "프로필 사진 업로드에 실패했어요.");
        }

        user.changeProfileImage(s3Key);
        syncProfileImageToShopUser(userId, s3Key);
        return toResponse(user);
    }

    // OWNER 본인의 ShopUser 행은 User를 그대로 미러링한 표시 전용 사본이라(updateMe()의
    // 이름/연락처 동기화와 동일한 이유), 여기서도 같이 바꿔야 직원 관리 모달·대시보드 등
    // ShopUser 기준으로 사진을 보여주는 화면에 반영됨(2026-11-24 발견된 누락분)
    private void syncProfileImageToShopUser(UUID userId, String profileImageKey) {
        shopUserRepository.findByUserId(userId)
                .ifPresent(shopUser -> shopUser.changeProfileImage(profileImageKey));
    }

    // 직접 업로드한 이전 사진(profile-image/{userId}/...)만 정리 — 기본 제공 이미지는 다른
    // 사용자도 같이 참조하는 공유 자산이라 지우면 안 됨
    private void deleteOldCustomAvatar(User user) {
        String oldKey = user.getProfileImageKey();
        if (oldKey != null && oldKey.startsWith("profile-image/" + user.getId() + "/")) {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(s3Properties.bucket()).key(oldKey).build());
        }
    }

    private UserMeResponse toResponse(User user) {
        String pictureUrl = user.getProfileImageKey() != null
                ? s3PhotoUrlService.presignGetUrl(user.getProfileImageKey())
                : null;
        return UserMeResponse.from(user, pictureUrl);
    }

    private String extensionFor(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            default -> "webp";
        };
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }
}
