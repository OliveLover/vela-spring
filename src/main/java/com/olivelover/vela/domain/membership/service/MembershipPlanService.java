package com.olivelover.vela.domain.membership.service;

import com.olivelover.vela.domain.membership.dto.CreateMembershipPlanRequest;
import com.olivelover.vela.domain.membership.dto.MembershipPlanResponse;
import com.olivelover.vela.domain.membership.dto.UpdateMembershipPlanRequest;
import com.olivelover.vela.domain.membership.entity.MembershipPlan;
import com.olivelover.vela.domain.membership.entity.MembershipType;
import com.olivelover.vela.domain.membership.repository.MembershipPlanRepository;
import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.service.repository.ServiceRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Transactional
public class MembershipPlanService {

    private final MembershipPlanRepository membershipPlanRepository;
    private final ShopRepository shopRepository;
    private final ServiceRepository serviceRepository;
    private final ShopUserRepository shopUserRepository;
    private final ShopActivityService shopActivityService;

    public MembershipPlanResponse createPlan(UUID shopId, CreateMembershipPlanRequest request, UUID actorShopUserId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        Service service = resolveService(shopId, request.type(), request.serviceId());
        validateGrantedValues(request.type(), request.grantedAmount(), request.grantedCount());

        MembershipPlan plan = MembershipPlan.builder()
                .shop(shop)
                .name(request.name())
                .type(request.type())
                .service(service)
                .price(request.price())
                .grantedAmount(request.grantedAmount())
                .grantedCount(request.grantedCount())
                .validDays(request.validDays())
                .createdBy(actor)
                .build();
        membershipPlanRepository.save(plan);
        shopActivityService.record(shopId, actorShopUserId, "회원권 상품 \"" + plan.getName() + "\"을 추가했어요",
                ShopActivityTargetType.MEMBERSHIP_PLAN, plan.getId());

        return MembershipPlanResponse.from(plan);
    }

    @Transactional(readOnly = true)
    public List<MembershipPlanResponse> listPlans(UUID shopId) {
        return membershipPlanRepository.findByShopIdAndIsDeletedFalse(shopId).stream()
                .map(MembershipPlanResponse::from)
                .toList();
    }

    public MembershipPlanResponse updatePlan(UUID shopId, UUID planId, UpdateMembershipPlanRequest request, UUID actorShopUserId) {
        MembershipPlan plan = findOwnedPlan(shopId, planId);
        Service service = resolveService(shopId, plan.getType(), request.serviceId());
        validateGrantedValues(plan.getType(), request.grantedAmount(), request.grantedCount());
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        // 연결된 서비스가 비활성화/삭제된 상태에서 다시 활성화하려는 시도는 막음 — 서비스가 없는데
        // 팔리면 아무도 못 쓰는 회원권이 또 생겨버림(서비스를 먼저 살려야 함)
        if (request.isActive() && service != null && (!service.isActive() || service.isDeleted())) {
            throw new BusinessException(ErrorCode.MEMBERSHIP_PLAN_SERVICE_INACTIVE);
        }

        plan.update(request.name(), service, request.price(), request.grantedAmount(), request.grantedCount(),
                request.validDays(), request.isActive(), actor);

        shopActivityService.record(shopId, actorShopUserId, "회원권 상품 \"" + plan.getName() + "\"을 수정했어요",
                ShopActivityTargetType.MEMBERSHIP_PLAN, plan.getId());

        return MembershipPlanResponse.from(plan);
    }

    public void deletePlan(UUID shopId, UUID planId) {
        MembershipPlan plan = findOwnedPlan(shopId, planId);

        if (plan.isActive()) {
            throw new BusinessException(ErrorCode.MEMBERSHIP_PLAN_STILL_ACTIVE);
        }

        plan.delete();
    }

    // COUNT 타입은 서비스 필수, AMOUNT 타입은 서비스를 지정하면 안 됨(아무 시술에나 쓰는 거라서)
    private Service resolveService(UUID shopId, MembershipType type, UUID serviceId) {
        if (type == MembershipType.COUNT) {
            if (serviceId == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "횟수형 회원권은 서비스를 선택해주세요.");
            }
            Service service = serviceRepository.findById(serviceId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.SERVICE_NOT_FOUND));
            if (!service.getShop().getId().equals(shopId)) {
                throw new BusinessException(ErrorCode.SERVICE_NOT_FOUND);
            }
            return service;
        }
        if (serviceId != null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "금액형 회원권은 서비스를 지정할 수 없습니다.");
        }
        return null;
    }

    private void validateGrantedValues(MembershipType type, Integer grantedAmount, Integer grantedCount) {
        if (type == MembershipType.AMOUNT) {
            if (grantedAmount == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "금액형 회원권은 충전 금액을 입력해주세요.");
            }
            if (grantedCount != null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "금액형 회원권은 충전 횟수를 입력할 수 없습니다.");
            }
        } else {
            if (grantedCount == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "횟수형 회원권은 충전 횟수를 입력해주세요.");
            }
            if (grantedAmount != null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "횟수형 회원권은 충전 금액을 입력할 수 없습니다.");
            }
        }
    }

    private MembershipPlan findOwnedPlan(UUID shopId, UUID planId) {
        MembershipPlan plan = membershipPlanRepository.findById(planId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBERSHIP_PLAN_NOT_FOUND));

        if (plan.isDeleted() || !plan.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.MEMBERSHIP_PLAN_NOT_FOUND);
        }

        return plan;
    }
}
