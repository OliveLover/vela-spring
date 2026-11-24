package com.olivelover.vela.domain.plan.service;

import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.plan.entity.Plan;
import com.olivelover.vela.domain.plan.repository.PlanRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

// 매장의 플랜 배정을 바꾸는 "매장 관리" 화면(AdminShopService)과 "구독 관리" 화면
// (AdminSubscriptionService) 양쪽이 공유하는 로직 — 플랜 배정 자체와 "다운그레이드로 정원을
// 넘으면 직원 전원 비활성화 + 알림"을 한 곳에만 둬서 두 화면이 서로 다르게 동작하는 걸 방지함
// (2026-11-23)
@Service
@RequiredArgsConstructor
@Transactional
public class ShopPlanAssignmentService {

    private final PlanRepository planRepository;
    private final ShopUserRepository shopUserRepository;
    private final ShopActivityService shopActivityService;

    // newPlanId가 현재 배정과 같으면 아무것도 안 함(불필요한 조회/알림 방지)
    public void assign(Shop shop, UUID newPlanId, UUID actorShopUserId) {
        UUID oldPlanId = shop.getPlan() != null ? shop.getPlan().getId() : null;
        if (Objects.equals(oldPlanId, newPlanId)) return;

        Plan newPlan = newPlanId != null
                ? planRepository.findById(newPlanId).orElseThrow(() -> new BusinessException(ErrorCode.PLAN_NOT_FOUND))
                : null;
        shop.assignPlan(newPlan);
        deactivateOverLimitStaff(shop, newPlan, actorShopUserId);
    }

    // 다운그레이드로 새 플랜의 정원을 넘으면 직원 전원을 일단 비활성화 — "누구를 남길지"를
    // 시스템이 임의로 정하지 않고, 사장님이 직원관리 화면에서 직접 한 명씩 다시 활성화하게 함
    // (재활성화 시점에 StaffService.assertStaffLimitNotExceeded가 새 정원까지만 허용해줌).
    // 정원이 늘거나 플랜이 해제된 경우(newMaxStaff == null)는 건드리지 않음
    private void deactivateOverLimitStaff(Shop shop, Plan newPlan, UUID actorShopUserId) {
        Integer newMaxStaff = newPlan != null ? newPlan.getMaxStaff() : null;
        if (newMaxStaff == null) return;

        long activeCount = shopUserRepository.countByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shop.getId(), Role.OWNER);
        if (activeCount <= newMaxStaff) return;

        List<ShopUser> toDeactivate = shopUserRepository.findByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shop.getId(), Role.OWNER);
        toDeactivate.forEach(ShopUser::deactivate);

        shopActivityService.record(
                shop.getId(), actorShopUserId,
                "구독 플랜이 변경됐어요. 직원을 다시 활성화해주세요(최대 " + newMaxStaff + "명)",
                ShopActivityTargetType.PLAN, null
        );
    }
}
