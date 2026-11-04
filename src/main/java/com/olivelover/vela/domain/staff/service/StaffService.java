package com.olivelover.vela.domain.staff.service;

import com.olivelover.vela.domain.auth.repository.RefreshTokenRepository;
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
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class StaffService {

    private final ShopRepository shopRepository;
    private final ShopUserRepository shopUserRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;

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

        return StaffResponse.from(shopUser);
    }

    // 직원 관리 목록 — 사장님(OWNER) 본인은 직원 CRUD 대상이 아니라서 제외
    @Transactional(readOnly = true)
    public List<StaffResponse> listStaff(UUID shopId) {
        return shopUserRepository.findByShopIdAndIsDeletedFalse(shopId).stream()
                .filter(shopUser -> shopUser.getRole() != Role.OWNER)
                .map(StaffResponse::from)
                .toList();
    }

    // 예약 담당자 선택용 목록 — 사장님도 직접 시술을 맡을 수 있어 OWNER 포함
    @Transactional(readOnly = true)
    public List<StaffResponse> listBookableStaff(UUID shopId) {
        return shopUserRepository.findByShopIdAndIsDeletedFalse(shopId).stream()
                .map(StaffResponse::from)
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
            shopUser.activate();
        } else if (!request.isActive() && shopUser.isActive()) {
            shopUser.deactivate();
        }

        return StaffResponse.from(shopUser);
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
        return StaffMeResponse.from(findShopUser(shopUserId));
    }

    public StaffMeResponse updateMe(UUID shopUserId, UpdateStaffMeRequest request) {
        ShopUser shopUser = findShopUser(shopUserId);
        shopUser.changeName(request.name());
        shopUser.updatePhone(request.phone());
        return StaffMeResponse.from(shopUser);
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

    private ShopUser findOwnedShopUser(UUID shopId, UUID shopUserId) {
        ShopUser shopUser = shopUserRepository.findById(shopUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STAFF_NOT_FOUND));

        if (shopUser.isDeleted() || !shopUser.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.STAFF_NOT_FOUND);
        }

        return shopUser;
    }
}
