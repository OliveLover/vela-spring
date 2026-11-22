package com.olivelover.vela.domain.admin.service;

import com.olivelover.vela.domain.admin.dto.AdminUserResponse;
import com.olivelover.vela.domain.admin.dto.PaginatedUsersResponse;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminUserService {

    private final UserRepository userRepository;
    private final ShopRepository shopRepository;

    @Transactional(readOnly = true)
    public PaginatedUsersResponse list(int page, int size, String search, Role role, Boolean isActive) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<User> result = userRepository.search(search, role, isActive, pageable);
        return new PaginatedUsersResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getTotalElements(),
                page,
                size
        );
    }

    public AdminUserResponse updateRole(UUID userId, Role role, UUID actorUserId) {
        // User/ShopUser 분리 이후 User.role은 OWNER 또는 SUPER_ADMIN만 의미가 있음(MANAGER/STAFF는
        // ShopUser 전용 역할이라 User 행엔 존재할 수 없음) — 프론트의 예전 역할 선택지가 실수로
        // 보냈을 경우를 대비한 방어
        if (role != Role.OWNER && role != Role.SUPER_ADMIN) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "사용자 역할은 Owner 또는 운영자만 가능해요.");
        }
        if (userId.equals(actorUserId)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "본인 계정의 역할은 바꿀 수 없어요.");
        }
        User user = findUser(userId);
        user.changeRole(role);
        return toResponse(user);
    }

    public AdminUserResponse updateStatus(UUID userId, boolean isActive, UUID actorUserId) {
        if (userId.equals(actorUserId)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "본인 계정은 비활성화할 수 없어요.");
        }
        User user = findUser(userId);
        if (isActive) {
            user.activate();
        } else {
            user.deactivate();
        }
        return toResponse(user);
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }

    private AdminUserResponse toResponse(User user) {
        String ownedShopName = shopRepository.findByOwnerId(user.getId())
                .map(shop -> shop.getName())
                .orElse(null);
        return AdminUserResponse.from(user, ownedShopName);
    }
}
