package com.olivelover.vela.domain.subscription.service;

import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.service.repository.ServiceRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.subscription.dto.CreateSubscriptionPlanRequest;
import com.olivelover.vela.domain.subscription.dto.SubscriptionPlanItemRequest;
import com.olivelover.vela.domain.subscription.dto.SubscriptionPlanResponse;
import com.olivelover.vela.domain.subscription.dto.UpdateSubscriptionPlanRequest;
import com.olivelover.vela.domain.subscription.entity.SubscriptionItemType;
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
    private final ShopUserRepository shopUserRepository;
    private final ShopActivityService shopActivityService;

    public SubscriptionPlanResponse createPlan(UUID shopId, CreateSubscriptionPlanRequest request, UUID actorShopUserId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        SubscriptionPlan plan = SubscriptionPlan.builder()
                .shop(shop)
                .name(request.name())
                .price(request.price())
                .durationMonths(request.durationMonths())
                .createdBy(actor)
                .build();
        subscriptionPlanRepository.save(plan);

        List<SubscriptionPlanItem> items = createItems(shopId, plan, request.items());
        shopActivityService.record(shopId, actorShopUserId, "정기구독 상품 \"" + plan.getName() + "\"을 추가했어요",
                ShopActivityTargetType.SUBSCRIPTION_PLAN, plan.getId());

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

    public SubscriptionPlanResponse updatePlan(UUID shopId, UUID planId, UpdateSubscriptionPlanRequest request, UUID actorShopUserId) {
        SubscriptionPlan plan = findOwnedPlan(shopId, planId);
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        subscriptionPlanItemRepository.deleteBySubscriptionPlanId(planId);
        List<SubscriptionPlanItem> items = createItems(shopId, plan, request.items());

        // 구성 항목 중 하나라도 연결된 서비스가 비활성/삭제된 상태에서 다시 활성화하려는 시도는
        // 막음 — 서비스가 없는 항목이 낀 채로 다시 팔리면 또 "조용히 못 쓰는" 상품이 생겨버림
        if (request.isActive() && items.stream().anyMatch(SubscriptionPlanService::hasInactiveService)) {
            throw new BusinessException(ErrorCode.SUBSCRIPTION_PLAN_SERVICE_INACTIVE);
        }

        plan.update(request.name(), request.price(), request.durationMonths(), request.isActive(), actor);
        shopActivityService.record(shopId, actorShopUserId, "정기구독 상품 \"" + plan.getName() + "\"을 수정했어요",
                ShopActivityTargetType.SUBSCRIPTION_PLAN, plan.getId());

        return SubscriptionPlanResponse.from(plan, items);
    }

    private static boolean hasInactiveService(SubscriptionPlanItem item) {
        Service service = item.getService();
        return service != null && (!service.isActive() || service.isDeleted());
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
                    validateItemValues(itemRequest);
                    Service service = resolveService(shopId, itemRequest.type(), itemRequest.serviceId());

                    SubscriptionPlanItem item = SubscriptionPlanItem.builder()
                            .subscriptionPlan(plan)
                            .service(service)
                            .name(itemRequest.type() == SubscriptionItemType.AMOUNT ? itemRequest.name() : null)
                            .type(itemRequest.type())
                            .countPerCycle(itemRequest.countPerCycle())
                            .amountPerCycle(itemRequest.amountPerCycle())
                            .cycleUnit(itemRequest.cycleUnit())
                            .allowRollover(Boolean.TRUE.equals(itemRequest.allowRollover()))
                            .rolloverCapAmount(itemRequest.rolloverCapAmount())
                            .build();
                    return subscriptionPlanItemRepository.save(item);
                })
                .toList();
    }

    // 회원권 상품과 같은 패턴 — 횟수형은 서비스 필수(아무 시술에나 못 씀), 금액형은 서비스에
    // 안 묶여서(포인트처럼 아무 시술에나 씀) 서비스를 지정하면 안 되고 대신 이름을 직접 지음
    private Service resolveService(UUID shopId, SubscriptionItemType type, UUID serviceId) {
        if (type == SubscriptionItemType.COUNT) {
            Service service = serviceRepository.findById(serviceId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.SERVICE_NOT_FOUND));
            if (!service.getShop().getId().equals(shopId)) {
                throw new BusinessException(ErrorCode.SERVICE_NOT_FOUND);
            }
            return service;
        }
        return null;
    }

    // 타입에 맞는 값만 입력받고 반대쪽은 비워야 함. 이월 설정은 금액형에서만 의미 있음(횟수형은
    // 항상 이월 없음). allowRollover가 null이면 안 보낸 걸로 보고 false 취급
    private void validateItemValues(SubscriptionPlanItemRequest request) {
        boolean allowRollover = Boolean.TRUE.equals(request.allowRollover());
        if (request.type() == SubscriptionItemType.AMOUNT) {
            if (request.serviceId() != null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "금액형은 서비스를 지정할 수 없습니다.");
            }
            if (request.name() == null || request.name().isBlank()) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "금액형은 이름을 입력해주세요.");
            }
            if (request.amountPerCycle() == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "금액형은 주기당 금액을 입력해주세요.");
            }
            if (request.countPerCycle() != null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "금액형은 주기당 횟수를 입력할 수 없습니다.");
            }
            if (allowRollover && request.rolloverCapAmount() == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "이월을 허용하면 이월 한도를 입력해주세요.");
            }
            if (!allowRollover && request.rolloverCapAmount() != null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "이월을 허용하지 않으면 이월 한도를 입력할 수 없습니다.");
            }
        } else {
            if (request.serviceId() == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "횟수형은 서비스를 선택해주세요.");
            }
            if (request.name() != null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "횟수형은 이름을 입력할 수 없습니다.");
            }
            if (request.countPerCycle() == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "횟수형은 주기당 횟수를 입력해주세요.");
            }
            if (request.amountPerCycle() != null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "횟수형은 주기당 금액을 입력할 수 없습니다.");
            }
            if (allowRollover || request.rolloverCapAmount() != null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "횟수형은 이월을 설정할 수 없습니다.");
            }
        }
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
