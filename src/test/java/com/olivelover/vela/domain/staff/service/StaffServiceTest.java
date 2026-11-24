package com.olivelover.vela.domain.staff.service;

import com.olivelover.vela.domain.auth.repository.RefreshTokenRepository;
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
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.config.AppProperties;
import com.olivelover.vela.global.config.S3Properties;
import com.olivelover.vela.global.email.EmailService;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 14호 — Staff 6개(이메일중복확인/생성/목록/예약담당자목록/수정/삭제) + 자기
// 정보 조회·수정·비밀번호 변경. 2026-10-24 User/ShopUser 완전 분리로 createStaff()의 "기존
// User 재사용" 분기 자체가 사라져서 CreateStaff/CheckEmail 전면 재작성(이전 세션의 멀티샵 재사용
// 테스트는 재현 불가능해져 삭제) — 지금은 "이 매장에 이미 그 이메일이 있는가"만 봄.
@ExtendWith(MockitoExtension.class)
class StaffServiceTest {

    @Mock private ShopRepository shopRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private S3Client s3Client;
    @Mock private S3Properties s3Properties;
    @Mock private S3PhotoUrlService s3PhotoUrlService;
    @Mock private EmailService emailService;
    @Mock private ShopActivityService shopActivityService;

    // 단순 설정값 레코드라 목(mock) 없이 그대로 생성해서 씀
    private final AppProperties appProperties = new AppProperties("http://localhost:5173");

    private StaffService staffService;

    private UUID shopId;
    private UUID otherShopId;
    private UUID actorShopUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        staffService = new StaffService(
                shopRepository, shopUserRepository, refreshTokenRepository, passwordEncoder,
                s3Client, s3Properties, s3PhotoUrlService, emailService, appProperties, shopActivityService
        );

        shopId = UUID.randomUUID();
        otherShopId = UUID.randomUUID();
        actorShopUserId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    // 직원(ShopUser)은 더 이상 User를 안 거치고 자기 email/name/phone을 직접 가짐
    private ShopUser shopUserOf(UUID id, Shop owningShop, String email, String name, Role role) {
        ShopUser shopUser = ShopUser.builder()
                .shop(owningShop).email(email).password("encoded").name(name).phone("010-0000-0000")
                .role(role).createdBy(null).build();
        ReflectionTestUtils.setField(shopUser, "id", id);
        return shopUser;
    }

    @Nested
    class CheckEmail {

        // STAFF-06-S01
        @Test
        void 이_매장에_없는_이메일이면_exists_false() {
            when(shopUserRepository.existsByShopIdAndEmail(shopId, "none@vela.test")).thenReturn(false);

            StaffEmailCheckResponse response = staffService.checkEmail(shopId, "none@vela.test");

            assertThat(response.exists()).isFalse();
        }

        // STAFF-06-S02
        @Test
        void 이미_이_매장에_있으면_exists_true() {
            when(shopUserRepository.existsByShopIdAndEmail(shopId, "exists@vela.test")).thenReturn(true);

            StaffEmailCheckResponse response = staffService.checkEmail(shopId, "exists@vela.test");

            assertThat(response.exists()).isTrue();
        }
    }

    @Nested
    class CreateStaff {

        // STAFF-01-S01
        @Test
        void 새_직원을_매장_범위_자체_계정으로_등록한다() {
            // 2026-10-24 — createStaff()가 더 이상 User를 안 만들고(재사용 분기 자체가 삭제됨),
            // ShopUser 자신의 email/password/name/phone으로 바로 생성하는지 ArgumentCaptor로 확인
            CreateStaffRequest request = new CreateStaffRequest("new@vela.test", "password1234", "새직원", "010-1111-2222", Role.STAFF);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(shopUserRepository.existsByShopIdAndEmail(shopId, "new@vela.test")).thenReturn(false);
            when(passwordEncoder.encode("password1234")).thenReturn("encoded-password");

            StaffResponse response = staffService.createStaff(shopId, request, actorShopUserId);

            assertThat(response.name()).isEqualTo("새직원");

            ArgumentCaptor<ShopUser> captor = ArgumentCaptor.forClass(ShopUser.class);
            verify(shopUserRepository).save(captor.capture());
            ShopUser saved = captor.getValue();
            assertThat(saved.getEmail()).isEqualTo("new@vela.test");
            assertThat(saved.getPassword()).isEqualTo("encoded-password");
            assertThat(saved.getPhone()).isEqualTo("010-1111-2222");
            assertThat(saved.getRole()).isEqualTo(Role.STAFF);
            assertThat(saved.getUser()).isNull();
        }

        // STAFF-01-S02
        @Test
        void 이미_이_매장에_같은_이메일이_있으면_EMAIL_DUPLICATED() {
            CreateStaffRequest request = new CreateStaffRequest("exists@vela.test", "password1234", "직원", "010-0000-0000", Role.STAFF);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(shopUserRepository.existsByShopIdAndEmail(shopId, "exists@vela.test")).thenReturn(true);

            assertThatThrownBy(() -> staffService.createStaff(shopId, request, actorShopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.EMAIL_DUPLICATED);
            verify(shopUserRepository, never()).save(any());
        }

        // STAFF-01-S03
        @Test
        void OWNER_role로_생성하면_INVALID_INPUT() {
            CreateStaffRequest request = new CreateStaffRequest("new@vela.test", "password1234", "새직원", "010-1111-2222", Role.OWNER);

            assertThatThrownBy(() -> staffService.createStaff(shopId, request, actorShopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // STAFF-01-S04
        @Test
        void 매장이_없으면_SHOP_NOT_FOUND() {
            CreateStaffRequest request = new CreateStaffRequest("new@vela.test", "password1234", "새직원", "010-1111-2222", Role.STAFF);
            when(shopRepository.findById(shopId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> staffService.createStaff(shopId, request, actorShopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_NOT_FOUND);
        }

        // STAFF-01-S05
        @Test
        void 플랜_최대_직원수를_넘으면_PLAN_STAFF_LIMIT_EXCEEDED() {
            // 새로 만드는 직원은 항상 active=true로 시작하므로 생성 시점에도 정원 체크가 걸려야 함
            Plan plan = Plan.builder().name("테스트 플랜").sortOrder(1).price(0).annualPrice(0).maxStaff(2).isActive(true).build();
            ReflectionTestUtils.setField(shop, "plan", plan);
            CreateStaffRequest request = new CreateStaffRequest("new@vela.test", "password1234", "새직원", "010-1111-2222", Role.STAFF);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(shopUserRepository.countByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shopId, Role.OWNER)).thenReturn(2L);

            assertThatThrownBy(() -> staffService.createStaff(shopId, request, actorShopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PLAN_STAFF_LIMIT_EXCEEDED);
            verify(shopUserRepository, never()).save(any());
        }

        // STAFF-01-S06
        @Test
        void 플랜_정원_이내면_생성된다() {
            Plan plan = Plan.builder().name("테스트 플랜").sortOrder(1).price(0).annualPrice(0).maxStaff(3).isActive(true).build();
            ReflectionTestUtils.setField(shop, "plan", plan);
            CreateStaffRequest request = new CreateStaffRequest("new@vela.test", "password1234", "새직원", "010-1111-2222", Role.STAFF);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(shopUserRepository.existsByShopIdAndEmail(shopId, "new@vela.test")).thenReturn(false);
            when(shopUserRepository.countByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shopId, Role.OWNER)).thenReturn(2L);
            when(passwordEncoder.encode("password1234")).thenReturn("encoded-password");

            StaffResponse response = staffService.createStaff(shopId, request, actorShopUserId);

            assertThat(response.name()).isEqualTo("새직원");
        }
    }

    @Nested
    class ListStaff {

        // STAFF-02-S01
        @Test
        void OWNER를_제외한_직원_목록을_반환한다() {
            ShopUser ownerShopUser = shopUserOf(UUID.randomUUID(), shop, "owner@vela.test", "사장", Role.OWNER);
            ShopUser staffShopUser = shopUserOf(UUID.randomUUID(), shop, "staff@vela.test", "직원", Role.STAFF);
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
            ShopUser ownerShopUser = shopUserOf(UUID.randomUUID(), shop, "owner@vela.test", "사장", Role.OWNER);
            ShopUser staffShopUser = shopUserOf(UUID.randomUUID(), shop, "staff@vela.test", "직원", Role.STAFF);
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
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            UpdateStaffRequest request = new UpdateStaffRequest("변경이름", "010-9999-9999", Role.MANAGER, true);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            StaffResponse response = staffService.updateStaff(shopId, shopUserId, request, actorShopUserId);

            assertThat(response.name()).isEqualTo("변경이름");
            assertThat(response.role()).isEqualTo(Role.MANAGER);
        }

        // STAFF-04-S02
        @Test
        void 비활성에서_활성으로_전환한다() {
            UUID shopUserId = UUID.randomUUID();
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            shopUser.deactivate();
            UpdateStaffRequest request = new UpdateStaffRequest("직원", "010-0000-0000", Role.STAFF, true);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            StaffResponse response = staffService.updateStaff(shopId, shopUserId, request, actorShopUserId);

            assertThat(response.isActive()).isTrue();
        }

        // STAFF-04-S03
        @Test
        void 활성에서_비활성으로_전환한다() {
            UUID shopUserId = UUID.randomUUID();
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            UpdateStaffRequest request = new UpdateStaffRequest("직원", "010-0000-0000", Role.STAFF, false);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            StaffResponse response = staffService.updateStaff(shopId, shopUserId, request, actorShopUserId);

            assertThat(response.isActive()).isFalse();
        }

        // STAFF-04-S04
        @Test
        void OWNER_role로_변경하면_INVALID_INPUT() {
            UUID shopUserId = UUID.randomUUID();
            UpdateStaffRequest request = new UpdateStaffRequest("직원", "010-0000-0000", Role.OWNER, true);

            assertThatThrownBy(() -> staffService.updateStaff(shopId, shopUserId, request, actorShopUserId))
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

            assertThatThrownBy(() -> staffService.updateStaff(shopId, shopUserId, request, actorShopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_NOT_FOUND);
        }

        // STAFF-04-S06
        @Test
        void 다른_매장_소속이면_STAFF_NOT_FOUND로_가린다() {
            UUID shopUserId = UUID.randomUUID();
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            UpdateStaffRequest request = new UpdateStaffRequest("직원", "010-0000-0000", Role.STAFF, true);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            assertThatThrownBy(() -> staffService.updateStaff(otherShopId, shopUserId, request, actorShopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_NOT_FOUND);
        }

        // STAFF-04-S07
        @Test
        void 플랜_다운그레이드로_정원을_넘었으면_재활성화시_PLAN_STAFF_LIMIT_EXCEEDED() {
            Plan plan = Plan.builder().name("테스트 플랜").sortOrder(1).price(0).annualPrice(0).maxStaff(2).isActive(true).build();
            ReflectionTestUtils.setField(shop, "plan", plan);
            UUID shopUserId = UUID.randomUUID();
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            shopUser.deactivate();
            UpdateStaffRequest request = new UpdateStaffRequest("직원", "010-0000-0000", Role.STAFF, true);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));
            when(shopUserRepository.countByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shopId, Role.OWNER)).thenReturn(2L);

            assertThatThrownBy(() -> staffService.updateStaff(shopId, shopUserId, request, actorShopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PLAN_STAFF_LIMIT_EXCEEDED);
            assertThat(shopUser.isActive()).isFalse();
        }

        // STAFF-04-S08
        @Test
        void 플랜_정원_이내면_재활성화된다() {
            Plan plan = Plan.builder().name("테스트 플랜").sortOrder(1).price(0).annualPrice(0).maxStaff(3).isActive(true).build();
            ReflectionTestUtils.setField(shop, "plan", plan);
            UUID shopUserId = UUID.randomUUID();
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            shopUser.deactivate();
            UpdateStaffRequest request = new UpdateStaffRequest("직원", "010-0000-0000", Role.STAFF, true);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));
            when(shopUserRepository.countByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shopId, Role.OWNER)).thenReturn(2L);

            StaffResponse response = staffService.updateStaff(shopId, shopUserId, request, actorShopUserId);

            assertThat(response.isActive()).isTrue();
        }
    }

    @Nested
    class DeleteStaff {

        // STAFF-05-S01
        @Test
        void 비활성_직원을_삭제한다() {
            UUID shopUserId = UUID.randomUUID();
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            shopUser.deactivate();
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            staffService.deleteStaff(shopId, shopUserId);

            assertThat(shopUser.isDeleted()).isTrue();
        }

        // STAFF-05-S02
        @Test
        void 활성_직원이면_STAFF_STILL_ACTIVE() {
            UUID shopUserId = UUID.randomUUID();
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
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
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            shopUser.deactivate();
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            assertThatThrownBy(() -> staffService.deleteStaff(otherShopId, shopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_NOT_FOUND);
        }
    }

    @Nested
    class ResetStaffPassword {

        // STAFF-06-S01
        @Test
        void 재설정_토큰을_발급하고_직원_이메일로_메일을_보낸다() {
            UUID shopUserId = UUID.randomUUID();
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            staffService.resetStaffPassword(shopId, shopUserId);

            assertThat(shopUser.getPasswordResetToken()).isNotBlank();
            assertThat(shopUser.getPasswordResetExpiresAt()).isAfter(java.time.OffsetDateTime.now());
            verify(emailService).sendPasswordResetEmail(eq("staff@vela.test"), any());
        }

        // STAFF-06-S02
        @Test
        void 직원이_없으면_STAFF_NOT_FOUND() {
            UUID shopUserId = UUID.randomUUID();
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> staffService.resetStaffPassword(shopId, shopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_NOT_FOUND);
            verify(emailService, never()).sendPasswordResetEmail(any(), any());
        }

        // STAFF-06-S03
        @Test
        void 다른_매장_소속이면_STAFF_NOT_FOUND로_가린다() {
            UUID shopUserId = UUID.randomUUID();
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            assertThatThrownBy(() -> staffService.resetStaffPassword(otherShopId, shopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.STAFF_NOT_FOUND);
        }

        // STAFF-06-S04
        @Test
        void 방금_보냈으면_쿨다운으로_PASSWORD_RESET_COOLDOWN() {
            UUID shopUserId = UUID.randomUUID();
            ShopUser shopUser = shopUserOf(shopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            ReflectionTestUtils.setField(shopUser, "passwordResetExpiresAt",
                    java.time.OffsetDateTime.now().plusMinutes(60).minusSeconds(10));
            when(shopUserRepository.findById(shopUserId)).thenReturn(Optional.of(shopUser));

            assertThatThrownBy(() -> staffService.resetStaffPassword(shopId, shopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PASSWORD_RESET_COOLDOWN);
            verify(emailService, never()).sendPasswordResetEmail(any(), any());
        }
    }

    @Nested
    class Me {

        // STAFF-07-S01
        @Test
        void 내_정보를_조회한다() {
            ShopUser shopUser = shopUserOf(actorShopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            when(shopUserRepository.findById(actorShopUserId)).thenReturn(Optional.of(shopUser));

            StaffMeResponse response = staffService.getMe(actorShopUserId);

            assertThat(response.email()).isEqualTo("staff@vela.test");
            assertThat(response.name()).isEqualTo("직원");
        }

        // STAFF-08-S01
        @Test
        void 내_이름과_전화번호를_수정한다() {
            ShopUser shopUser = shopUserOf(actorShopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            when(shopUserRepository.findById(actorShopUserId)).thenReturn(Optional.of(shopUser));
            UpdateStaffMeRequest request = new UpdateStaffMeRequest("새이름", "010-1234-5678");

            StaffMeResponse response = staffService.updateMe(actorShopUserId, request);

            assertThat(response.name()).isEqualTo("새이름");
            assertThat(response.phone()).isEqualTo("010-1234-5678");
        }

        // STAFF-09-S01
        @Test
        void 현재_비밀번호가_맞으면_변경한다() {
            ShopUser shopUser = shopUserOf(actorShopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            when(shopUserRepository.findById(actorShopUserId)).thenReturn(Optional.of(shopUser));
            when(passwordEncoder.matches("old1234", "encoded")).thenReturn(true);
            when(passwordEncoder.encode("new12345")).thenReturn("encoded-new");
            ChangeStaffPasswordRequest request = new ChangeStaffPasswordRequest("old1234", "new12345");

            staffService.changeMyPassword(actorShopUserId, request);

            assertThat(shopUser.getPassword()).isEqualTo("encoded-new");
            // 비밀번호 변경 시 탈취된 세션이 있었다면 같이 끊기도록 모든 refresh token 무효화
            verify(refreshTokenRepository).revokeAllByShopUserId(eq(actorShopUserId), any());
        }

        // STAFF-09-S02
        @Test
        void 현재_비밀번호가_틀리면_INVALID_CURRENT_PASSWORD() {
            ShopUser shopUser = shopUserOf(actorShopUserId, shop, "staff@vela.test", "직원", Role.STAFF);
            when(shopUserRepository.findById(actorShopUserId)).thenReturn(Optional.of(shopUser));
            when(passwordEncoder.matches("wrong", "encoded")).thenReturn(false);
            ChangeStaffPasswordRequest request = new ChangeStaffPasswordRequest("wrong", "new12345");

            assertThatThrownBy(() -> staffService.changeMyPassword(actorShopUserId, request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_CURRENT_PASSWORD);
            verify(refreshTokenRepository, never()).revokeAllByShopUserId(any(), any());
        }
    }
}
