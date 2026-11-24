package com.olivelover.vela.domain.admin.service;

import com.olivelover.vela.domain.admin.dto.AdminShopResponse;
import com.olivelover.vela.domain.admin.dto.AdminShopStaffResponse;
import com.olivelover.vela.domain.admin.dto.PaginatedShopsResponse;
import com.olivelover.vela.domain.admin.dto.UpdateShopRequest;
import com.olivelover.vela.domain.plan.service.ShopPlanAssignmentService;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 22호 — SUPER_ADMIN "매장 관리" 화면 전용(2026-11-22 신규). 목록/검색은
// 리포지토리에 그대로 위임하므로 Page 매핑만 확인하고, 수정/직원목록은 각각의 가드
// (SHOP_NOT_FOUND)와 정렬 로직을 중점적으로 본다. 플랜 배정(+다운그레이드 캐스케이드)의 실제
// 로직은 공유 컴포넌트 ShopPlanAssignmentService로 옮겨져서(2026-11-23), 여기서는 위임이
// 제대로 되는지만 확인 — 자세한 시나리오는 ShopPlanAssignmentServiceTest 참고.
@ExtendWith(MockitoExtension.class)
class AdminShopServiceTest {

    @Mock private ShopRepository shopRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private ShopPlanAssignmentService shopPlanAssignmentService;
    @Mock private S3PhotoUrlService s3PhotoUrlService;

    private AdminShopService adminShopService;

    private UUID shopId;
    private UUID actorShopUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        adminShopService = new AdminShopService(shopRepository, shopUserRepository, shopPlanAssignmentService, s3PhotoUrlService);

        shopId = UUID.randomUUID();
        actorShopUserId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    private ShopUser staffOf(Shop owningShop, String name, Role role) {
        ShopUser shopUser = ShopUser.builder()
                .shop(owningShop).email(name + "@vela.test").password("x").name(name).phone("010").role(role).build();
        ReflectionTestUtils.setField(shopUser, "id", UUID.randomUUID());
        return shopUser;
    }

    @Nested
    class ListShops {

        // ADM-SHOP-01-S01
        @Test
        void 검색결과를_페이지_응답으로_변환하고_필터를_그대로_넘긴다() {
            Page<Shop> page = new PageImpl<>(List.of(shop));
            when(shopRepository.search(eq("테스트"), eq(true), any())).thenReturn(page);

            PaginatedShopsResponse response = adminShopService.list(0, 15, "테스트", true);

            assertThat(response.items()).hasSize(1);
            assertThat(response.items().get(0).shopId()).isEqualTo(shopId);
            assertThat(response.total()).isEqualTo(1);
            assertThat(response.page()).isZero();
            assertThat(response.size()).isEqualTo(15);
        }

        // ADM-SHOP-01-S02
        @Test
        void 사업자등록증_키가_없으면_presign을_호출하지_않는다() {
            Page<Shop> page = new PageImpl<>(List.of(shop));
            when(shopRepository.search(isNull(), isNull(), any())).thenReturn(page);

            PaginatedShopsResponse response = adminShopService.list(0, 15, null, null);

            assertThat(response.items().get(0).businessCertUrl()).isNull();
        }
    }

    @Nested
    class UpdateShop {

        // ADM-SHOP-02-S01
        @Test
        void 매장명_활성상태_사업자정보를_한번에_수정한다() {
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            UpdateShopRequest request = new UpdateShopRequest(
                    "새이름", false, "123-45-67890", "상호명", "대표자", "서비스업", "미용업", "서울시", null
            );

            AdminShopResponse response = adminShopService.update(shopId, request, actorShopUserId);

            assertThat(response.name()).isEqualTo("새이름");
            assertThat(response.isActive()).isFalse();
            assertThat(response.businessName()).isEqualTo("상호명");
            assertThat(response.representativeName()).isEqualTo("대표자");
            assertThat(shop.isActive()).isFalse();
        }

        // ADM-SHOP-02-S02
        @Test
        void 존재하지_않는_매장이면_SHOP_NOT_FOUND() {
            UUID unknownId = UUID.randomUUID();
            when(shopRepository.findById(unknownId)).thenReturn(Optional.empty());
            UpdateShopRequest request = new UpdateShopRequest("이름", true, null, null, null, null, null, null, null);

            assertThatThrownBy(() -> adminShopService.update(unknownId, request, actorShopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_NOT_FOUND);
        }

        // ADM-SHOP-02-S03
        @Test
        void 플랜_배정을_ShopPlanAssignmentService에_위임한다() {
            UUID planId = UUID.randomUUID();
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            UpdateShopRequest request = new UpdateShopRequest("이름", true, null, null, null, null, null, null, planId);

            adminShopService.update(shopId, request, actorShopUserId);

            verify(shopPlanAssignmentService).assign(shop, planId, actorShopUserId);
        }

        // ADM-SHOP-02-S04
        @Test
        void ShopPlanAssignmentService가_던진_예외를_그대로_전파한다() {
            UUID unknownPlanId = UUID.randomUUID();
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            org.mockito.Mockito.doThrow(new BusinessException(ErrorCode.PLAN_NOT_FOUND))
                    .when(shopPlanAssignmentService).assign(shop, unknownPlanId, actorShopUserId);
            UpdateShopRequest request = new UpdateShopRequest("이름", true, null, null, null, null, null, null, unknownPlanId);

            assertThatThrownBy(() -> adminShopService.update(shopId, request, actorShopUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PLAN_NOT_FOUND);
        }
    }

    @Nested
    class ListStaff {

        // ADM-SHOP-03-S01
        @Test
        void 존재하지_않는_매장이면_SHOP_NOT_FOUND() {
            UUID unknownId = UUID.randomUUID();
            when(shopRepository.existsById(unknownId)).thenReturn(false);

            assertThatThrownBy(() -> adminShopService.listStaff(unknownId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_NOT_FOUND);
        }

        // ADM-SHOP-03-S02
        @Test
        void 역할순으로_정렬하고_같은_역할은_이름순이다() {
            ShopUser staffB = staffOf(shop, "나나", Role.STAFF);
            ShopUser staffA = staffOf(shop, "가가", Role.STAFF);
            ShopUser manager = staffOf(shop, "매니저", Role.MANAGER);
            ShopUser owner = staffOf(shop, "사장", Role.OWNER);
            when(shopRepository.existsById(shopId)).thenReturn(true);
            // 일부러 섞인 순서로 리포지토리가 반환해도 서비스가 직접 재정렬해야 함
            when(shopUserRepository.findByShopIdAndIsDeletedFalse(shopId))
                    .thenReturn(List.of(staffB, owner, staffA, manager));

            List<AdminShopStaffResponse> result = adminShopService.listStaff(shopId);

            assertThat(result).extracting(AdminShopStaffResponse::name)
                    .containsExactly("사장", "매니저", "가가", "나나");
        }
    }
}
