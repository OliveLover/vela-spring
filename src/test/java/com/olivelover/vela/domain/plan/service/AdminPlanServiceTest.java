package com.olivelover.vela.domain.plan.service;

import com.olivelover.vela.domain.plan.dto.PaginatedPlansResponse;
import com.olivelover.vela.domain.plan.dto.PlanResponse;
import com.olivelover.vela.domain.plan.dto.PlanShopResponse;
import com.olivelover.vela.domain.plan.dto.UpsertPlanRequest;
import com.olivelover.vela.domain.plan.entity.Plan;
import com.olivelover.vela.domain.plan.repository.PlanRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 34호 — SUPER_ADMIN "플랜 관리"(2026-11-23 신규). 다단계 요금제는 이 시장에
// 안 맞는다고 판단해 당장은 플랜 1개만 시드하지만, CRUD 자체는 N개를 받을 수 있게 짜여 있음.
// 목록/검색은 리포지토리에 그대로 위임하므로 Page 매핑만 확인하고, 구독 매장 조회는 PLAN_NOT_FOUND
// 가드와 Shop 기준 조회(User 기준이 아님)가 핵심 확인 지점.
@ExtendWith(MockitoExtension.class)
class AdminPlanServiceTest {

    @Mock private PlanRepository planRepository;
    @Mock private ShopRepository shopRepository;

    private AdminPlanService adminPlanService;

    @BeforeEach
    void setUp() {
        adminPlanService = new AdminPlanService(planRepository, shopRepository);
    }

    private Plan planOf(String name, boolean isActive) {
        Plan plan = Plan.builder()
                .name(name).description("설명").sortOrder(1).price(10000).annualPrice(100000)
                .maxStaff(5).maxPhotoPerSession(7).isActive(isActive).build();
        ReflectionTestUtils.setField(plan, "id", UUID.randomUUID());
        return plan;
    }

    private UpsertPlanRequest requestOf(String name, boolean isActive) {
        return new UpsertPlanRequest(name, "설명", 1, 10000, 100000, 5, 7, isActive, false);
    }

    @Nested
    class ListPlans {

        // PLAN-01-S01
        @Test
        void 검색결과를_페이지_응답으로_변환하고_필터를_그대로_넘긴다() {
            Plan plan = planOf("테스트 플랜", true);
            Page<Plan> page = new PageImpl<>(List.of(plan));
            when(planRepository.search(eq("테스트"), eq(true), any())).thenReturn(page);

            PaginatedPlansResponse response = adminPlanService.list(0, 20, "테스트", true);

            assertThat(response.items()).hasSize(1);
            assertThat(response.items().get(0).name()).isEqualTo("테스트 플랜");
            assertThat(response.total()).isEqualTo(1);
            assertThat(response.page()).isZero();
            assertThat(response.size()).isEqualTo(20);
        }
    }

    @Nested
    class CreatePlan {

        // PLAN-02-S01
        @Test
        void 요청받은_필드_그대로_플랜을_생성한다() {
            UpsertPlanRequest request = requestOf("신규 플랜", true);

            PlanResponse response = adminPlanService.create(request);

            assertThat(response.name()).isEqualTo("신규 플랜");
            assertThat(response.maxStaff()).isEqualTo(5);
            assertThat(response.maxPhotoPerSession()).isEqualTo(7);
            assertThat(response.isActive()).isTrue();
        }

        // PLAN-02-S02
        @Test
        void maxStaff와_maxPhotoPerSession은_null이면_무제한_의미로_그대로_저장한다() {
            UpsertPlanRequest request = new UpsertPlanRequest("무제한 플랜", null, 1, 0, 0, null, null, true, false);

            PlanResponse response = adminPlanService.create(request);

            assertThat(response.maxStaff()).isNull();
            assertThat(response.maxPhotoPerSession()).isNull();
        }

        // PLAN-02-S03
        @Test
        void isDefault가_true면_기존_기본_플랜을_해제하고_새로_지정한다() {
            Plan existingDefault = planOf("기존 기본 플랜", true);
            ReflectionTestUtils.setField(existingDefault, "isDefault", true);
            when(planRepository.findByIsDefaultTrue()).thenReturn(Optional.of(existingDefault));
            UpsertPlanRequest request = new UpsertPlanRequest("새 기본 플랜", "설명", 1, 0, 0, null, null, true, true);

            PlanResponse response = adminPlanService.create(request);

            assertThat(response.isDefault()).isTrue();
            assertThat(existingDefault.isDefault()).isFalse();
        }
    }

    @Nested
    class UpdatePlan {

        // PLAN-03-S01
        @Test
        void 존재하는_플랜을_요청받은_필드로_덮어쓴다() {
            Plan plan = planOf("옛 이름", true);
            when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
            UpsertPlanRequest request = requestOf("새 이름", false);

            PlanResponse response = adminPlanService.update(plan.getId(), request);

            assertThat(response.name()).isEqualTo("새 이름");
            assertThat(response.isActive()).isFalse();
        }

        // PLAN-03-S02
        @Test
        void 존재하지_않으면_PLAN_NOT_FOUND() {
            UUID unknownId = UUID.randomUUID();
            when(planRepository.findById(unknownId)).thenReturn(Optional.empty());
            UpsertPlanRequest request = requestOf("이름", true);

            assertThatThrownBy(() -> adminPlanService.update(unknownId, request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PLAN_NOT_FOUND);
        }

        // PLAN-03-S03
        @Test
        void isDefault를_true로_바꾸면_다른_기존_기본_플랜을_해제한다() {
            Plan plan = planOf("수정될 플랜", true);
            Plan otherDefault = planOf("다른 기본 플랜", true);
            ReflectionTestUtils.setField(otherDefault, "isDefault", true);
            when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
            when(planRepository.findByIsDefaultTrue()).thenReturn(Optional.of(otherDefault));
            UpsertPlanRequest request = new UpsertPlanRequest("수정될 플랜", "설명", 1, 10000, 100000, 5, 7, true, true);

            PlanResponse response = adminPlanService.update(plan.getId(), request);

            assertThat(response.isDefault()).isTrue();
            assertThat(otherDefault.isDefault()).isFalse();
        }

        // PLAN-03-S04
        @Test
        void 이미_자기_자신이_기본이면_그대로_유지한다() {
            Plan plan = planOf("이미 기본인 플랜", true);
            ReflectionTestUtils.setField(plan, "isDefault", true);
            when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
            when(planRepository.findByIsDefaultTrue()).thenReturn(Optional.of(plan));
            UpsertPlanRequest request = new UpsertPlanRequest("이미 기본인 플랜", "설명", 1, 10000, 100000, 5, 7, true, true);

            PlanResponse response = adminPlanService.update(plan.getId(), request);

            assertThat(response.isDefault()).isTrue();
        }
    }

    @Nested
    class DeletePlan {

        // PLAN-04-S01
        @Test
        void 존재하는_플랜을_삭제한다() {
            Plan plan = planOf("삭제될 플랜", true);
            when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

            adminPlanService.delete(plan.getId());

            org.mockito.Mockito.verify(planRepository).delete(plan);
        }

        // PLAN-04-S02
        @Test
        void 존재하지_않으면_PLAN_NOT_FOUND() {
            UUID unknownId = UUID.randomUUID();
            when(planRepository.findById(unknownId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> adminPlanService.delete(unknownId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PLAN_NOT_FOUND);
        }
    }

    @Nested
    class ListSubscribingShops {

        // PLAN-05-S01
        @Test
        void 존재하지_않는_플랜이면_PLAN_NOT_FOUND() {
            UUID unknownId = UUID.randomUUID();
            when(planRepository.existsById(unknownId)).thenReturn(false);

            assertThatThrownBy(() -> adminPlanService.listSubscribingShops(unknownId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PLAN_NOT_FOUND);
        }

        // PLAN-05-S02
        @Test
        void 이_플랜을_구독중인_매장목록을_Shop_기준으로_반환한다() {
            UUID planId = UUID.randomUUID();
            User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
            Shop shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
            ReflectionTestUtils.setField(shop, "id", UUID.randomUUID());
            when(planRepository.existsById(planId)).thenReturn(true);
            when(shopRepository.findByPlanIdAndSlugNot(planId, ShopRepository.ADMIN_SHOP_SLUG)).thenReturn(List.of(shop));

            List<PlanShopResponse> result = adminPlanService.listSubscribingShops(planId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).name()).isEqualTo("테스트샵");
            assertThat(result.get(0).ownerName()).isEqualTo("사장");
        }
    }
}
