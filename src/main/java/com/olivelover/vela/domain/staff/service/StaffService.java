package com.olivelover.vela.domain.staff.service;

import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.staff.dto.CreateStaffRequest;
import com.olivelover.vela.domain.staff.dto.StaffResponse;
import com.olivelover.vela.domain.staff.dto.UpdateStaffRequest;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class StaffService {

    private final UserRepository userRepository;
    private final ShopRepository shopRepository;
    private final ShopUserRepository shopUserRepository;
    private final PasswordEncoder passwordEncoder;

    public StaffResponse createStaff(UUID shopId, CreateStaffRequest request, UUID actorUserId) {
        if (request.role() == Role.OWNER) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new BusinessException(ErrorCode.EMAIL_DUPLICATED);
        }

        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        ShopUser actor = shopUserRepository.findByUserId(actorUserId).orElse(null);

        User user = User.builder()
                .email(request.email())
                .password(passwordEncoder.encode(request.password()))
                .name(request.name())
                .phone(request.phone())
                .role(request.role())
                .build();
        userRepository.save(user);

        ShopUser shopUser = ShopUser.builder()
                .shop(shop)
                .user(user)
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

    public StaffResponse updateStaff(UUID shopId, UUID shopUserId, UpdateStaffRequest request, UUID actorUserId) {
        if (request.role() == Role.OWNER) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        ShopUser shopUser = findOwnedShopUser(shopId, shopUserId);
        ShopUser actor = shopUserRepository.findByUserId(actorUserId).orElse(null);

        shopUser.changeRole(request.role());
        shopUser.getUser().changeRole(request.role());
        shopUser.getUser().changeName(request.name());
        shopUser.getUser().updatePhone(request.phone());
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

    private ShopUser findOwnedShopUser(UUID shopId, UUID shopUserId) {
        ShopUser shopUser = shopUserRepository.findById(shopUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STAFF_NOT_FOUND));

        if (shopUser.isDeleted() || !shopUser.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.STAFF_NOT_FOUND);
        }

        return shopUser;
    }
}
