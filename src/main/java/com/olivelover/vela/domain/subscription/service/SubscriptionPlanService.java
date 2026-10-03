package com.olivelover.vela.domain.subscription.service;

import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.service.repository.ServiceRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.subscription.dto.CreateSubscriptionPlanRequest;
import com.olivelover.vela.domain.subscription.dto.SubscriptionPlanItemRequest;
import com.olivelover.vela.domain.subscription.dto.SubscriptionPlanResponse;
import com.olivelover.vela.domain.subscription.dto.UpdateSubscriptionPlanRequest;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlan;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanItemRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Transactional
public class SubscriptionPlanService {

    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final SubscriptionPlanItemRepository subscriptionPlanItemRepository;
    private final ShopRepository shopRepository;
    private final ServiceRepository serviceRepository;

    public SubscriptionPlanResponse createPlan(UUID shopId, CreateSubscriptionPlanRequest request) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));

        SubscriptionPlan plan = SubscriptionPlan.builder()
                .shop(shop)
                .name(request.name())
                .price(request.price())
                .durationMonths(request.durationMonths())
                .build();
        subscriptionPlanRepository.save(plan);

        List<SubscriptionPlanItem> items = createItems(shopId, plan, request.items());

        return SubscriptionPlanResponse.from(plan, items);
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlanResponse> listPlans(UUID shopId) {
        List<SubscriptionPlan> plans = subscriptionPlanRepository.findByShopIdAndIsDeletedFalse(shopId);
        List<UUID> planIds = plans.stream().map(SubscriptionPlan::getId).toList();

        Map<UUID, List<SubscriptionPlanItem>> itemsByPlanId = subscriptionPlanItemRepository
                .findBySubscriptionPlanIdIn(planIds).stream()
                .collect(Collectors.groupingBy(item -> item.getSubscriptionPlan().getId()));

        return plans.stream()
                .map(plan -> SubscriptionPlanResponse.from(plan, itemsByPlanId.getOrDefault(plan.getId(), List.of())))
                .toList();
    }

    public SubscriptionPlanResponse updatePlan(UUID shopId, UUID planId, UpdateSubscriptionPlanRequest request) {
        SubscriptionPlan plan = findOwnedPlan(shopId, planId);
        plan.update(request.name(), request.price(), request.durationMonths(), request.isActive());

        subscriptionPlanItemRepository.deleteBySubscriptionPlanId(planId);
        List<SubscriptionPlanItem> items = createItems(shopId, plan, request.items());

        return SubscriptionPlanResponse.from(plan, items);
    }

    public void deletePlan(UUID shopId, UUID planId) {
        SubscriptionPlan plan = findOwnedPlan(shopId, planId);

        if (plan.isActive()) {
            throw new BusinessException(ErrorCode.SUBSCRIPTION_PLAN_STILL_ACTIVE);
        }

        plan.delete();
    }

    private List<SubscriptionPlanItem> createItems(UUID shopId, SubscriptionPlan plan, List<SubscriptionPlanItemRequest> requests) {
        return requests.stream()
                .map(itemRequest -> {
                    Service service = serviceRepository.findById(itemRequest.serviceId())
                            .orElseThrow(() -> new BusinessException(ErrorCode.SERVICE_NOT_FOUND));
                    if (!service.getShop().getId().equals(shopId)) {
                        throw new BusinessException(ErrorCode.SERVICE_NOT_FOUND);
                    }

                    SubscriptionPlanItem item = SubscriptionPlanItem.builder()
                            .subscriptionPlan(plan)
                            .service(service)
                            .countPerCycle(itemRequest.countPerCycle())
                            .cycleUnit(itemRequest.cycleUnit())
                            .build();
                    return subscriptionPlanItemRepository.save(item);
                })
                .toList();
    }

    private SubscriptionPlan findOwnedPlan(UUID shopId, UUID planId) {
        SubscriptionPlan plan = subscriptionPlanRepository.findById(planId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SUBSCRIPTION_PLAN_NOT_FOUND));

        if (plan.isDeleted() || !plan.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.SUBSCRIPTION_PLAN_NOT_FOUND);
        }

        return plan;
    }
}
