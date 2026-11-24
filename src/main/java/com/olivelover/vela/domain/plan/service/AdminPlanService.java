package com.olivelover.vela.domain.plan.service;

import com.olivelover.vela.domain.plan.dto.PaginatedPlansResponse;
import com.olivelover.vela.domain.plan.dto.PlanResponse;
import com.olivelover.vela.domain.plan.dto.PlanShopResponse;
import com.olivelover.vela.domain.plan.dto.UpsertPlanRequest;
import com.olivelover.vela.domain.plan.entity.Plan;
import com.olivelover.vela.domain.plan.repository.PlanRepository;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminPlanService {

    private final PlanRepository planRepository;
    private final ShopRepository shopRepository;

    @Transactional(readOnly = true)
    public PaginatedPlansResponse list(int page, int size, String name, Boolean isActive) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "sortOrder"));
        Page<Plan> result = planRepository.search(name, isActive, pageable);
        return new PaginatedPlansResponse(
                result.getContent().stream().map(PlanResponse::from).toList(),
                result.getTotalElements(),
                page,
                size
        );
    }

    public PlanResponse create(UpsertPlanRequest request) {
        if (request.isDefault()) {
            clearExistingDefault(null);
        }
        Plan plan = Plan.builder()
                .name(request.name())
                .description(request.description())
                .sortOrder(request.sortOrder())
                .price(request.price())
                .annualPrice(request.annualPrice())
                .maxStaff(request.maxStaff())
                .maxPhotoPerSession(request.maxPhotoPerSession())
                .isActive(request.isActive())
                .isDefault(request.isDefault())
                .build();
        planRepository.save(plan);
        return PlanResponse.from(plan);
    }

    public PlanResponse update(UUID planId, UpsertPlanRequest request) {
        Plan plan = findPlan(planId);
        plan.update(
                request.name(),
                request.description(),
                request.sortOrder(),
                request.price(),
                request.annualPrice(),
                request.maxStaff(),
                request.maxPhotoPerSession(),
                request.isActive()
        );
        if (request.isDefault()) {
            clearExistingDefault(planId);
        }
        plan.changeDefault(request.isDefault());
        return PlanResponse.from(plan);
    }

    // 기본 플랜은 항상 많아야 1개 — 새로 기본으로 지정하기 전에 기존 기본 플랜(자기 자신이
    // 아니라면)을 먼저 해제함(2026-11-24)
    private void clearExistingDefault(UUID excludePlanId) {
        planRepository.findByIsDefaultTrue()
                .filter(p -> excludePlanId == null || !p.getId().equals(excludePlanId))
                .ifPresent(p -> p.changeDefault(false));
    }

    // shops.plan_id는 ON DELETE SET NULL이라 삭제해도 소속 매장이 같이 지워지지 않고
    // 그냥 플랜 없음 상태로 떨어짐
    public void delete(UUID planId) {
        Plan plan = findPlan(planId);
        planRepository.delete(plan);
    }

    @Transactional(readOnly = true)
    public List<PlanShopResponse> listSubscribingShops(UUID planId) {
        if (!planRepository.existsById(planId)) {
            throw new BusinessException(ErrorCode.PLAN_NOT_FOUND);
        }
        return shopRepository.findByPlanIdAndSlugNot(planId, ShopRepository.ADMIN_SHOP_SLUG).stream()
                .map(PlanShopResponse::from).toList();
    }

    private Plan findPlan(UUID planId) {
        return planRepository.findById(planId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PLAN_NOT_FOUND));
    }
}
