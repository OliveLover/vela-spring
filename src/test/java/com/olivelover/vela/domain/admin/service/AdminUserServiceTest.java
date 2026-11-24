package com.olivelover.vela.domain.admin.service;

import com.olivelover.vela.domain.admin.dto.AdminUserResponse;
import com.olivelover.vela.domain.admin.dto.PaginatedUsersResponse;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 23호 — SUPER_ADMIN "사용자 관리" 화면 전용(2026-11-22 신규). 역할 변경은
// OWNER/SUPER_ADMIN만 허용하는 가드와 "본인 계정은 못 건드림" 자기잠금 방지 가드가 핵심.
@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private ShopRepository shopRepository;

    private AdminUserService adminUserService;

    private UUID userId;
    private UUID actorUserId;
    private User user;

    @BeforeEach
    void setUp() {
        adminUserService = new AdminUserService(userRepository, shopRepository);

        userId = UUID.randomUUID();
        actorUserId = UUID.randomUUID();
        user = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        ReflectionTestUtils.setField(user, "id", userId);
    }

    @Nested
    class ListUsers {

        // ADM-USER-01-S01
        @Test
        void 소유한_매장이_있으면_shopsInfo에_매장명을_담는다() {
            Shop shop = Shop.builder().owner(user).name("벨라").slug("vela").build();
            Page<User> page = new PageImpl<>(List.of(user));
            when(userRepository.search(any(), any(), any(), any())).thenReturn(page);
            when(shopRepository.findByOwnerId(userId)).thenReturn(Optional.of(shop));

            PaginatedUsersResponse response = adminUserService.list(0, 15, null, null, null);

            assertThat(response.items().get(0).shopsInfo()).isEqualTo("벨라");
        }

        // ADM-USER-01-S02
        @Test
        void 소유한_매장이_없으면_shopsInfo가_null이다() {
            Page<User> page = new PageImpl<>(List.of(user));
            when(userRepository.search(any(), any(), any(), any())).thenReturn(page);
            when(shopRepository.findByOwnerId(userId)).thenReturn(Optional.empty());

            PaginatedUsersResponse response = adminUserService.list(0, 15, null, null, null);

            assertThat(response.items().get(0).shopsInfo()).isNull();
        }
    }

    @Nested
    class UpdateRole {

        // ADM-USER-02-S01
        @Test
        void OWNER와_SUPER_ADMIN_사이는_역할을_바꿀_수_있다() {
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(shopRepository.findByOwnerId(userId)).thenReturn(Optional.empty());

            AdminUserResponse response = adminUserService.updateRole(userId, Role.SUPER_ADMIN, actorUserId);

            assertThat(response.role()).isEqualTo(Role.SUPER_ADMIN);
            assertThat(user.getRole()).isEqualTo(Role.SUPER_ADMIN);
        }

        // ADM-USER-02-S02
        @Test
        void MANAGER나_STAFF로는_바꿀_수_없다() {
            assertThatThrownBy(() -> adminUserService.updateRole(userId, Role.MANAGER, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // ADM-USER-02-S03
        @Test
        void 본인_계정의_역할은_바꿀_수_없다() {
            assertThatThrownBy(() -> adminUserService.updateRole(userId, Role.SUPER_ADMIN, userId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // ADM-USER-02-S04
        @Test
        void 존재하지_않는_사용자면_USER_NOT_FOUND() {
            UUID unknownId = UUID.randomUUID();
            when(userRepository.findById(unknownId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> adminUserService.updateRole(unknownId, Role.OWNER, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.USER_NOT_FOUND);
        }
    }

    @Nested
    class UpdateStatus {

        // ADM-USER-03-S01
        @Test
        void 다른_사용자는_비활성화할_수_있다() {
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(shopRepository.findByOwnerId(userId)).thenReturn(Optional.empty());

            AdminUserResponse response = adminUserService.updateStatus(userId, false, actorUserId);

            assertThat(response.isActive()).isFalse();
            assertThat(user.isActive()).isFalse();
        }

        // ADM-USER-03-S02
        @Test
        void 본인_계정은_비활성화할_수_없다() {
            assertThatThrownBy(() -> adminUserService.updateStatus(userId, false, userId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }
    }
}
