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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 14호 — Staff 5개(생성/목록/예약담당자목록/수정/삭제). createStaff()의
// "이메일이 이미 존재하면 이 매장 소속 여부만 확인하고, 없으면 신규 User를 만든다"는
// 멀티샵 재사용 분기(이번 세션 초반에 고친 버그)와, deleteStaff()의 "활성 상태면 삭제 못 한다"는
// 가드가 핵심이라 둘 다 짚음.
@ExtendWith(MockitoExtension.class)
class StaffServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private ShopRepository shopRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private PasswordEncoder passwordEncoder;

    private StaffService staffService;

    private UUID shopId;
    private UUID otherShopId;
    private UUID actorUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        staffService = new StaffService(userRepository, shopRepository, shopUserRepository, passwordEncoder);

        shopId = UUID.randomUUID();
        otherShopId = UUID.randomUUID();
        actorUserId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    private User userOf(UUID id, String email) {
        User user = User.builder().email(email).password("encoded").name("직원").phone("010-0000-0000").role(Role.STAFF).build();
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private ShopUser shopUserOf(UUID id, Shop owningShop, User user, Role role) {
        ShopUser shopUser = ShopUser.builder().shop(owningShop).user(user).role(role).createdBy(null).build();
        ReflectionTestUtils.setField(shopUser, "id", id);
        return shopUser;
    }

    @Nested
    class CreateStaff {

        // STAFF-01-S01
        @Test
        void 신규_이메일이면_유저를_새로_만들어_직원으로_등록한다() {
            CreateStaffRequest request = new CreateStaffRequest("new@vela.test", "password1234", "새직원", "010-1111-2222", Role.STAFF);
            when(userRepository.findByEmail(request.email())).thenReturn(Optional.empty());
            when(passwordEncoder.encode(request.password())).thenReturn("encoded");
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));

            StaffResponse response = staffService.createStaff(shopId, request, actorUserId);

            assertThat(response.name()).isEqualTo("새직원");
            verify(userRepository).save(any());
            verify(shopUserRepository).save(any());
        }

        // STAFF-01-S02
        @Test
        void 기존_유저이고_이_매장에_없으면_계정을_재사용한다() {
            UUID existingUserId = UUID.randomUUID();
            User existingUser = userOf(existingUserId, "exists@vela.test");
            CreateStaffRequest request = new CreateStaffRequest("exists@vela.test", "password1234", "직원", "010-0000-0000", Role.STAFF);
            when(userRepository.findByEmail(request.email())).thenReturn(Optional.of(existingUser));
            when(shopUserRepository.existsByShopIdAndUserId(shopId, existingUserId)).thenReturn(false);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));

            StaffResponse response = staffService.createStaff(shopId, request, actorUserId);

            assertThat(response.userId()).isEqualTo(existingUserId);
            verify(userRepository, never()).save(any());
            verify(shopUserRepository).save(any());
        }

        // STAFF-01-S03
        @Test
        void 기존_유저가_이미_이_매장_소속이면_EMAIL_DUPLICATED() {
            UUID existingUserId = UUID.randomUUID();
            User existingUser = userOf(existingUserId, "exists@vela.test");
            CreateStaffRequest request = new CreateStaffRequest("exists@vela.test", "password1234", "직원", "010-0000-0000", Role.STAFF);
            when(userRepository.findByEmail(request.email())).thenReturn(Optional.of(existingUser));
            when(shopUserRepository.existsByShopIdAndUserId(shopId, existingUserId)).thenReturn(true);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));

            assertThatThrownBy(() -> staffService.createStaff(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.EMAIL_DUPLICATED);
        }

        // STAFF-01-S04
        @Test
        void OWNER_role로_생성하면_INVALID_INPUT() {
            CreateStaffRequest request = new CreateStaffRequest("new@vela.test", "password1234", "새직원", "010-1111-2222", Role.OWNER);

            assertThatThrownBy(() -> staffService.createStaff(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // STAFF-01-S05
        @Test
        void 매장이_없으면_SHOP_NOT_FOUND() {
            CreateStaffRequest request = new CreateStaffRequest("new@vela.test", "password1234", "새직원", "010-1111-2222", Role.STAFF);
            when(shopRepository.findById(shopId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> staffService.createStaff(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_NOT_FOUND);
        }
    }

    @Nested
    class ListStaff {

        // STAFF-02-S01
        @Test
        void OWNER를_제외한_직원_목록을_반환한다() {
            User ownerUser = userOf(UUID.randomUUID(), "owner@vela.test");
            User staffUser = userOf(UUID.randomUUID(), "staff@vela.test");
            ShopUser ownerShopUser = shopUserOf(UUID.randomUUID(), shop, ownerUser, Role.OWNER);
            ShopUser staffShopUser = shopUserOf(UUID.randomUUID(), shop, staffUser, Role.STAFF);
            when(shopUserRepository.findByShopIdAndIsDeletedFalse(shopId)).thenReturn(List.of(ownerShopUser, staffShopUser));

            List<StaffResponse> result = staffService.listStaff(shopId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).role()).isEqualTo(Role.STAFF);
        }
    }

    @Nested
    class ListBookableStaff {

        // STAFF-03-S01
        @Test
        void OWNER를_포함한_전체_목록을_반환한다() {
            User ownerUser = userOf(UUID.randomUUID(), "owner@vela.test");
            User staffUser = userOf(UUID.randomUUID(), "staff@vela.test");
            ShopUser ownerShopUser = shopUserOf(UUID.randomUUID(), shop, ownerUser, Role.OWNER);
            ShopUser staffShopUser = shopUserOf(UUID.randomUUID(), shop, staffUser, Role.STAFF);
            when(shopUserRepository.findByShopIdAndIsDeletedFalse(shopId)).thenReturn(List.of(ownerShopUser, staffShopUser));

            List<StaffResponse> result = staffService.listBookableStaff(shopId);

            assertThat(result).hasSize(2);
        }
    }

    @Nested
    class UpdateStaff {

        // STAFF-04-S01
        @Test
        void 직원_정보를_수정한다() {
            UUID shopUserId = UUID.randomUUID();
            User user = userOf(UUID.randomUUID(), "staff@vela.test");
            ShopUser shopUser = shopUserOf(shopUserId, shop, user, Role.STAFF);
            UpdateStaffRequest request = new UpdateStaffRequest("변경이름", "010-9999-9999", Role.MANAGER, true);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            StaffResponse response = staffService.updateStaff(shopId, shopUserId, request, actorUserId);

            assertThat(response.name()).isEqualTo("변경이름");
            assertThat(response.role()).isEqualTo(Role.MANAGER);
        }

        // STAFF-04-S02
        @Test
        void 비활성에서_활성으로_전환한다() {
            UUID shopUserId = UUID.randomUUID();
            User user = userOf(UUID.randomUUID(), "staff@vela.test");
            ShopUser shopUser = shopUserOf(shopUserId, shop, user, Role.STAFF);
            shopUser.deactivate();
            UpdateStaffRequest request = new UpdateStaffRequest("직원", "010-0000-0000", Role.STAFF, true);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            StaffResponse response = staffService.updateStaff(shopId, shopUserId, request, actorUserId);

            assertThat(response.isActive()).isTrue();
        }

        // STAFF-04-S03
        @Test
        void 활성에서_비활성으로_전환한다() {
            UUID shopUserId = UUID.randomUUID();
            User user = userOf(UUID.randomUUID(), "staff@vela.test");
            ShopUser shopUser = shopUserOf(shopUserId, shop, user, Role.STAFF);
            UpdateStaffRequest request = new UpdateStaffRequest("직원", "010-0000-0000", Role.STAFF, false);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            StaffResponse response = staffService.updateStaff(shopId, shopUserId, request, actorUserId);

            assertThat(response.isActive()).isFalse();
        }

        // STAFF-04-S04
        @Test
        void OWNER_role로_변경하면_INVALID_INPUT() {
            UUID shopUserId = UUID.randomUUID();
            UpdateStaffRequest request = new UpdateStaffRequest("직원", "010-0000-0000", Role.OWNER, true);

            assertThatThrownBy(() -> staffService.updateStaff(shopId, shopUserId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // STAFF-04-S05
        @Test
        void 직원이_없으면_STAFF_NOT_FOUND() {
            UUID shopUserId = UUID.randomUUID();
            UpdateStaffRequest request = new UpdateStaffRequest("직원", "010-0000-0000", Role.STAFF, true);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> staffService.updateStaff(shopId, shopUserId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_NOT_FOUND);
        }

        // STAFF-04-S06
        @Test
        void 다른_매장_소속이면_STAFF_NOT_FOUND로_가린다() {
            UUID shopUserId = UUID.randomUUID();
            User user = userOf(UUID.randomUUID(), "staff@vela.test");
            ShopUser shopUser = shopUserOf(shopUserId, shop, user, Role.STAFF);
            UpdateStaffRequest request = new UpdateStaffRequest("직원", "010-0000-0000", Role.STAFF, true);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            assertThatThrownBy(() -> staffService.updateStaff(otherShopId, shopUserId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_NOT_FOUND);
        }
    }

    @Nested
    class DeleteStaff {

        // STAFF-05-S01
        @Test
        void 비활성_직원을_삭제한다() {
            UUID shopUserId = UUID.randomUUID();
            User user = userOf(UUID.randomUUID(), "staff@vela.test");
            ShopUser shopUser = shopUserOf(shopUserId, shop, user, Role.STAFF);
            shopUser.deactivate();
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            staffService.deleteStaff(shopId, shopUserId);

            assertThat(shopUser.isDeleted()).isTrue();
        }

        // STAFF-05-S02
        @Test
        void 활성_직원이면_STAFF_STILL_ACTIVE() {
            UUID shopUserId = UUID.randomUUID();
            User user = userOf(UUID.randomUUID(), "staff@vela.test");
            ShopUser shopUser = shopUserOf(shopUserId, shop, user, Role.STAFF);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            assertThatThrownBy(() -> staffService.deleteStaff(shopId, shopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_STILL_ACTIVE);
        }

        // STAFF-05-S03
        @Test
        void 직원이_없으면_STAFF_NOT_FOUND() {
            UUID shopUserId = UUID.randomUUID();
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> staffService.deleteStaff(shopId, shopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_NOT_FOUND);
        }

        // STAFF-05-S04
        @Test
        void 다른_매장_소속이면_STAFF_NOT_FOUND로_가린다() {
            UUID shopUserId = UUID.randomUUID();
            User user = userOf(UUID.randomUUID(), "staff@vela.test");
            ShopUser shopUser = shopUserOf(shopUserId, shop, user, Role.STAFF);
            shopUser.deactivate();
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            assertThatThrownBy(() -> staffService.deleteStaff(otherShopId, shopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_NOT_FOUND);
        }
    }
}
