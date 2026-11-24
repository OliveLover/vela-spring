package com.olivelover.vela.domain.billing.service;

import com.olivelover.vela.domain.billing.dto.PaginatedSubscriptionsResponse;
import com.olivelover.vela.domain.billing.dto.SubscriptionHistoryResponse;
import com.olivelover.vela.domain.billing.dto.SubscriptionResponse;
import com.olivelover.vela.domain.billing.dto.UpdateSubscriptionRequest;
import com.olivelover.vela.domain.billing.entity.ShopSubscription;
import com.olivelover.vela.domain.billing.entity.ShopSubscriptionHistory;
import com.olivelover.vela.domain.billing.entity.SubscriptionStatus;
import com.olivelover.vela.domain.billing.repository.ShopSubscriptionHistoryRepository;
import com.olivelover.vela.domain.billing.repository.ShopSubscriptionRepository;
import com.olivelover.vela.domain.plan.service.ShopPlanAssignmentService;
import com.olivelover.vela.domain.shop.entity.Shop;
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
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminSubscriptionService {

    private final ShopSubscriptionRepository shopSubscriptionRepository;
    private final ShopSubscriptionHistoryRepository shopSubscriptionHistoryRepository;
    private final ShopPlanAssignmentService shopPlanAssignmentService;

    @Transactional(readOnly = true)
    public PaginatedSubscriptionsResponse list(int page, int size, String shopName, String status) {
        SubscriptionStatus statusEnum = status != null ? toStatus(status) : null;
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<ShopSubscription> result = shopSubscriptionRepository.search(shopName, statusEnum, pageable);
        return new PaginatedSubscriptionsResponse(
                result.getContent().stream().map(SubscriptionResponse::from).toList(),
                result.getTotalElements(),
                page,
                size
        );
    }

    @Transactional(readOnly = true)
    public List<SubscriptionHistoryResponse> listHistories(UUID subscriptionId) {
        if (!shopSubscriptionRepository.existsById(subscriptionId)) {
            throw new BusinessException(ErrorCode.SHOP_SUBSCRIPTION_NOT_FOUND);
        }
        return shopSubscriptionHistoryRepository.findByShopSubscriptionIdOrderByCreatedAtDesc(subscriptionId).stream()
                .map(SubscriptionHistoryResponse::from)
                .toList();
    }

    // 플랜 배정은 "매장 관리" 화면과 공유하는 ShopPlanAssignmentService에 위임(다운그레이드
    // 캐스케이드까지 같이 처리됨) — 이 메서드는 그 위에 상태/기간을 갱신하고 변경 이력을 남기는
    // 역할만 함(2026-11-23)
    public SubscriptionResponse update(UUID subscriptionId, UpdateSubscriptionRequest request, UUID actorShopUserId) {
        ShopSubscription subscription = shopSubscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_SUBSCRIPTION_NOT_FOUND));
        Shop shop = subscription.getShop();

        // status를 먼저 파싱해서 잘못된 값이면 플랜 배정(+다운그레이드 캐스케이드)을 건드리기
        // 전에 바로 거부함 — 순서를 반대로 하면 잘못된 status 때문에 요청 전체가 실패해도
        // 플랜은 이미 바뀌어버리는 반쪽짜리 실패가 생길 수 있음(2026-11-24)
        SubscriptionStatus newStatus = toStatus(request.status());

        String previousPlanName = shop.getPlan() != null ? shop.getPlan().getName() : null;
        String previousStatus = subscription.getStatus().name().toLowerCase();

        shopPlanAssignmentService.assign(shop, request.planId(), actorShopUserId);
        subscription.update(newStatus, request.currentPeriodStart(), request.currentPeriodEnd(), request.cancelledAt());

        recordHistoryIfChanged(subscription, previousPlanName, previousStatus, request.reason());

        return SubscriptionResponse.from(subscription);
    }

    private SubscriptionStatus toStatus(String status) {
        try {
            return SubscriptionStatus.valueOf(status.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "구독 상태는 trialing, active, paused, cancelled 중 하나여야 해요.");
        }
    }

    // 플랜 또는 상태가 실제로 바뀌었을 때만 이력을 남김 — 프론트가 이전/이후를 비교해서 바뀐
    // 항목만 보여주므로, 바뀐 게 없는데 "저장"만 누른 경우까지 이력에 쌓이지 않게 함
    private void recordHistoryIfChanged(ShopSubscription subscription, String previousPlanName, String previousStatus, String reason) {
        Shop shop = subscription.getShop();
        String newPlanName = shop.getPlan() != null ? shop.getPlan().getName() : null;
        String newStatus = subscription.getStatus().name().toLowerCase();

        boolean planChanged = !Objects.equals(previousPlanName, newPlanName);
        boolean statusChanged = !previousStatus.equals(newStatus);
        if (!planChanged && !statusChanged) return;

        shopSubscriptionHistoryRepository.save(ShopSubscriptionHistory.builder()
                .shopSubscription(subscription)
                .previousPlanName(previousPlanName)
                .newPlanName(newPlanName)
                .previousStatus(previousStatus)
                .newStatus(newStatus)
                .reason(reason)
                .build());
    }
}
