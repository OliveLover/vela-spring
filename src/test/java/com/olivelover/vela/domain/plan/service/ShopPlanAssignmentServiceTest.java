package com.olivelover.vela.domain.plan.service;

import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.plan.entity.Plan;
import com.olivelover.vela.domain.plan.repository.PlanRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 36호 — "매장 관리"(AdminShopService)와 "구독 관리"(AdminSubscriptionService)
// 양쪽이 공유하는 플랜 배정 로직(2026-11-23). 배정 자체과, 다운그레이드로 정원을 넘었을 때
// 직원 전원을 비활성화하고 알림을 남기는 캐스케이드가 핵심 확인 지점.
@ExtendWith(MockitoExtension.class)
class ShopPlanAssignmentServiceTest {

    @Mock private PlanRepository planRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private ShopActivityService shopActivityService;

    private ShopPlanAssignmentService service;

    private UUID shopId;
    private UUID actorShopUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        service = new ShopPlanAssignmentService(planRepository, shopUserRepository, shopActivityService);

        shopId = UUID.randomUUID();
        actorShopUserId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    private Plan planWithMaxStaff(Integer maxStaff) {
        Plan plan = Plan.builder().name("테스트 플랜").sortOrder(1).price(0).annualPrice(0).maxStaff(maxStaff).isActive(true).build();
        ReflectionTestUtils.setField(plan, "id", UUID.randomUUID());
        return plan;
    }

    private ShopUser staffOf(Shop owningShop, String name, Role role) {
        ShopUser shopUser = ShopUser.builder()
                .shop(owningShop).email(name + "@vela.test").password("x").name(name).phone("010").role(role).build();
        ReflectionTestUtils.setField(shopUser, "id", UUID.randomUUID());
        return shopUser;
    }

    // PLAN-ASSIGN-S01
    @Test
    void planId가_있으면_플랜을_배정한다() {
        Plan plan = planWithMaxStaff(null);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));

        service.assign(shop, plan.getId(), actorShopUserId);

        assertThat(shop.getPlan()).isEqualTo(plan);
    }

    // PLAN-ASSIGN-S02
    @Test
    void planId가_null이면_플랜을_해제한다() {
        Plan plan = planWithMaxStaff(null);
        ReflectionTestUtils.setField(shop, "plan", plan);

        service.assign(shop, null, actorShopUserId);

        assertThat(shop.getPlan()).isNull();
        verify(planRepository, never()).findById(any());
    }

    // PLAN-ASSIGN-S03
    @Test
    void 존재하지_않는_플랜이면_PLAN_NOT_FOUND() {
        UUID unknownPlanId = UUID.randomUUID();
        when(planRepository.findById(unknownPlanId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.assign(shop, unknownPlanId, actorShopUserId))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.PLAN_NOT_FOUND);
    }

    // PLAN-ASSIGN-S04
    @Test
    void 같은_플랜이면_아무것도_안_한다() {
        Plan plan = planWithMaxStaff(1);
        ReflectionTestUtils.setField(shop, "plan", plan);

        service.assign(shop, plan.getId(), actorShopUserId);

        verify(planRepository, never()).findById(any());
        verify(shopActivityService, never()).record(any(), any(), any(), any(), any());
    }

    // PLAN-ASSIGN-S05
    @Test
    void 다운그레이드로_정원을_넘으면_직원_전원을_비활성화하고_알림을_남긴다() {
        Plan newPlan = planWithMaxStaff(3);
        ShopUser staffA = staffOf(shop, "가가", Role.STAFF);
        ShopUser staffB = staffOf(shop, "나나", Role.MANAGER);
        when(planRepository.findById(newPlan.getId())).thenReturn(Optional.of(newPlan));
        when(shopUserRepository.countByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shopId, Role.OWNER)).thenReturn(5L);
        when(shopUserRepository.findByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shopId, Role.OWNER))
                .thenReturn(List.of(staffA, staffB));

        service.assign(shop, newPlan.getId(), actorShopUserId);

        assertThat(staffA.isActive()).isFalse();
        assertThat(staffB.isActive()).isFalse();
        verify(shopActivityService).record(eq(shopId), eq(actorShopUserId), any(), eq(ShopActivityTargetType.PLAN), isNull());
    }

    // PLAN-ASSIGN-S06
    @Test
    void 새_정원_이내면_직원을_건드리지_않는다() {
        Plan newPlan = planWithMaxStaff(5);
        when(planRepository.findById(newPlan.getId())).thenReturn(Optional.of(newPlan));
        when(shopUserRepository.countByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shopId, Role.OWNER)).thenReturn(3L);

        service.assign(shop, newPlan.getId(), actorShopUserId);

        verify(shopUserRepository, never()).findByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(any(), any());
        verify(shopActivityService, never()).record(any(), any(), any(), any(), any());
    }

    // PLAN-ASSIGN-S07
    @Test
    void 새_플랜의_정원이_무제한이면_직원을_건드리지_않는다() {
        Plan newPlan = planWithMaxStaff(null);
        when(planRepository.findById(newPlan.getId())).thenReturn(Optional.of(newPlan));

        service.assign(shop, newPlan.getId(), actorShopUserId);

        verify(shopUserRepository, never()).countByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(any(), any());
        verify(shopActivityService, never()).record(any(), any(), any(), any(), any());
    }
}
