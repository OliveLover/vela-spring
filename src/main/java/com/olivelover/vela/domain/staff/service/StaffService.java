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

    public StaffResponse createStaff(UUID shopId, CreateStaffRequest request) {
        if (request.role() == Role.OWNER) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new BusinessException(ErrorCode.EMAIL_DUPLICATED);
        }

        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));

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
                .build();
        shopUserRepository.save(shopUser);

        return new StaffResponse(
                shopUser.getId(),
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole(),
                shopUser.isActive(),
                shopUser.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<StaffResponse> listStaff(UUID shopId) {
        return shopUserRepository.findByShopId(shopId).stream()
                .map(su -> new StaffResponse(
                        su.getId(),
                        su.getUser().getId(),
                        su.getUser().getName(),
                        su.getUser().getEmail(),
                        su.getUser().getPhone(),
                        su.getRole(),
                        su.isActive(),
                        su.getCreatedAt()
                ))
                .toList();
    }

    public StaffResponse updateStaff(UUID shopId, UUID shopUserId, UpdateStaffRequest request) {
        if (request.role() == Role.OWNER) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        ShopUser shopUser = shopUserRepository.findById(shopUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STAFF_NOT_FOUND));

        if (!shopUser.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.STAFF_NOT_FOUND);
        }

        shopUser.changeRole(request.role());
        shopUser.getUser().updatePhone(request.phone());

        if (request.isActive() && !shopUser.isActive()) {
            shopUser.activate();
        } else if (!request.isActive() && shopUser.isActive()) {
            shopUser.deactivate();
        }

        return new StaffResponse(
                shopUser.getId(),
                shopUser.getUser().getId(),
                shopUser.getUser().getName(),
                shopUser.getUser().getEmail(),
                shopUser.getUser().getPhone(),
                shopUser.getRole(),
                shopUser.isActive(),
                shopUser.getCreatedAt()
        );
    }
}
