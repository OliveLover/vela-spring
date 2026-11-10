package com.olivelover.vela.domain.service.service;

import com.olivelover.vela.domain.membership.repository.MembershipPlanRepository;
import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.service.dto.CreateServiceRequest;
import com.olivelover.vela.domain.service.dto.ServiceResponse;
import com.olivelover.vela.domain.service.dto.UpdateServiceRequest;
import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.service.repository.ServiceRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlan;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanItemRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Transactional
public class ServiceService {

    private final ServiceRepository serviceRepository;
    private final ShopRepository shopRepository;
    private final ShopUserRepository shopUserRepository;
    private final MembershipPlanRepository membershipPlanRepository;
    private final SubscriptionPlanItemRepository subscriptionPlanItemRepository;
    private final ShopActivityService shopActivityService;

    public ServiceResponse createService(UUID shopId, CreateServiceRequest request, UUID actorShopUserId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        Service service = Service.builder()
                .shop(shop)
                .name(request.name())
                .price(request.price())
                .durationMinutes(request.durationMinutes())
                .createdBy(actor)
                .build();
        serviceRepository.save(service);
        shopActivityService.record(shopId, actorShopUserId, "서비스 \"" + service.getName() + "\"를 추가했어요",
                ShopActivityTargetType.SERVICE, service.getId());

        return ServiceResponse.from(service);
    }

    @Transactional(readOnly = true)
    public List<ServiceResponse> listServices(UUID shopId) {
        return serviceRepository.findByShopIdAndIsDeletedFalse(shopId).stream()
                .map(ServiceResponse::from)
                .toList();
    }

    public ServiceResponse updateService(UUID shopId, UUID serviceId, UpdateServiceRequest request, UUID actorShopUserId) {
        Service service = findOwnedService(shopId, serviceId);
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        boolean wasActive = service.isActive();
        service.update(request.name(), request.price(), request.durationMinutes(), request.isActive(), actor);

        // 활성 -> 비활성으로 바뀔 때만: 이 서비스를 쓰는 횟수형 회원권 상품과, 이 서비스를 구성
        // 항목으로 포함한 구독 상품을 연쇄적으로 비활성화해서 더는 안 팔리게 함(이미 산 고객의
        // 잔여 횟수/구독은 영향 없음 — 각자 구매 시점 스냅샷을 따로 들고 있음)
        if (wasActive && !service.isActive()) {
            membershipPlanRepository.findByServiceIdAndIsActiveTrue(service.getId())
                    .forEach(plan -> plan.deactivateDueToServiceChange(actor));

            // 구독 상품은 항목이 여러 개라 같은 상품에 묶인 항목이 여러 번 걸릴 수 있어서 중복 제거
            Map<UUID, SubscriptionPlan> affectedPlans = new LinkedHashMap<>();
            subscriptionPlanItemRepository.findByServiceIdAndSubscriptionPlan_IsActiveTrue(service.getId())
                    .forEach(item -> affectedPlans.put(item.getSubscriptionPlan().getId(), item.getSubscriptionPlan()));
            affectedPlans.values().forEach(plan -> plan.deactivateDueToServiceChange(actor));
        }

        shopActivityService.record(shopId, actorShopUserId, "서비스 \"" + service.getName() + "\"를 수정했어요",
                ShopActivityTargetType.SERVICE, service.getId());

        return ServiceResponse.from(service);
    }

    public void deleteService(UUID shopId, UUID serviceId) {
        Service service = findOwnedService(shopId, serviceId);

        if (service.isActive()) {
            throw new BusinessException(ErrorCode.SERVICE_STILL_ACTIVE);
        }

        service.delete();
    }

    private Service findOwnedService(UUID shopId, UUID serviceId) {
        Service service = serviceRepository.findById(serviceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SERVICE_NOT_FOUND));

        if (service.isDeleted() || !service.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.SERVICE_NOT_FOUND);
        }

        return service;
    }
}
