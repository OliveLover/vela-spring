package com.olivelover.vela.domain.subscription.service;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionItemResponse;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionOverviewResponse;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionResponse;
import com.olivelover.vela.domain.subscription.dto.PurchaseSubscriptionRequest;
import com.olivelover.vela.domain.subscription.dto.SubscriptionRefundLineItemResponse;
import com.olivelover.vela.domain.subscription.dto.SubscriptionTransactionResponse;
import com.olivelover.vela.domain.subscription.dto.UpdateCustomerSubscriptionItemRequest;
import com.olivelover.vela.domain.subscription.dto.UpdateCustomerSubscriptionRequest;
import com.olivelover.vela.domain.subscription.entity.CustomerSubscription;
import com.olivelover.vela.domain.subscription.entity.CustomerSubscriptionItem;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlan;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;
import com.olivelover.vela.domain.subscription.entity.SubscriptionRefund;
import com.olivelover.vela.domain.subscription.entity.SubscriptionTransaction;
import com.olivelover.vela.domain.subscription.repository.CustomerSubscriptionItemRepository;
import com.olivelover.vela.domain.subscription.repository.CustomerSubscriptionRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanItemRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionRefundRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionTransactionRepository;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

// 구독 "사용"(결제 모달에서 차감)은 BookingService 쪽에 회원권/크레딧과 같은 패턴으로 추가됨.
// 여기는 상품을 고객에게 판매(등록)하고 조회(+ 조회 시점에 지난 주기 리필 반영)하는 것까지만.
@Component
@RequiredArgsConstructor
@Transactional
public class CustomerSubscriptionService {

    private final CustomerSubscriptionRepository customerSubscriptionRepository;
    private final CustomerSubscriptionItemRepository customerSubscriptionItemRepository;
    private final SubscriptionTransactionRepository subscriptionTransactionRepository;
    private final SubscriptionRefundRepository subscriptionRefundRepository;
    private final CustomerRepository customerRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final SubscriptionPlanItemRepository subscriptionPlanItemRepository;
    private final ShopUserRepository shopUserRepository;
    private final ShopActivityService shopActivityService;

    public CustomerSubscriptionResponse purchase(UUID shopId, UUID customerId, PurchaseSubscriptionRequest request, UUID actorShopUserId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        SubscriptionPlan plan = subscriptionPlanRepository.findById(request.planId())
                .orElseThrow(() -> new BusinessException(ErrorCode.SUBSCRIPTION_PLAN_NOT_FOUND));
        if (plan.isDeleted() || !plan.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.SUBSCRIPTION_PLAN_NOT_FOUND);
        }
        if (!plan.isActive()) {
            throw new BusinessException(ErrorCode.SUBSCRIPTION_PLAN_INACTIVE);
        }

        int paidTotal = request.payments().stream().mapToInt(PaymentLineItemRequest::amount).sum();
        if (paidTotal != plan.getPrice()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT,
                    "결제 금액 합계(" + paidTotal + "원)가 상품 가격(" + plan.getPrice() + "원)과 달라요.");
        }

        OffsetDateTime expiresAt = OffsetDateTime.now().plusMonths(plan.getDurationMonths());

        CustomerSubscription subscription = CustomerSubscription.builder()
                .customer(customer)
                .plan(plan)
                .name(plan.getName())
                .pricePaid(plan.getPrice())
                .paymentMethod(resolveUniformMethod(request.payments()))
                .expiresAt(expiresAt)
                .checkoutId(request.checkoutId())
                .build();
        customerSubscriptionRepository.save(subscription);

        List<SubscriptionPlanItem> planItems = subscriptionPlanItemRepository.findBySubscriptionPlanId(plan.getId());
        List<CustomerSubscriptionItem> items = planItems.stream()
                .map(planItem -> createItem(subscription, planItem))
                .toList();

        shopActivityService.record(shopId, actorShopUserId,
                customer.getName() + "님에게 정기구독 \"" + plan.getName() + "\"을 판매했어요",
                ShopActivityTargetType.CUSTOMER, customer.getId());

        return CustomerSubscriptionResponse.from(subscription, items);
    }

    // 조회 시점에 지난 주기 리필을 반영해서 실제로 엔티티를 수정/저장하므로 읽기 전용이 아님
    // (readOnly 트랜잭션은 Hibernate가 dirty checking을 flush하지 않아 리필이 저장되지 않음)
    public List<CustomerSubscriptionResponse> listSubscriptions(UUID shopId, UUID customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        List<CustomerSubscription> subscriptions = customerSubscriptionRepository
                .findByCustomerIdOrderByPurchasedAtDesc(customerId);
        Map<UUID, List<CustomerSubscriptionItem>> itemsBySubscriptionId = refillDueItems(subscriptions);

        return subscriptions.stream()
                .map(subscription -> CustomerSubscriptionResponse.from(subscription,
                        itemsBySubscriptionId.getOrDefault(subscription.getId(), List.of())))
                .toList();
    }

    // 정기구독 현황 페이지용 — 고객 하나가 아니라 매장 전체 구독을 구매일 최신순으로 전부 보여줌.
    // 한 구독에 서비스별 항목이 여러 개일 수 있어서 결제 모달의 구독 차감 피커와 같은 방식으로
    // 항목 하나당 한 줄로 평탄화함
    public List<CustomerSubscriptionOverviewResponse> listAllForShop(UUID shopId) {
        List<CustomerSubscription> subscriptions = customerSubscriptionRepository
                .findByCustomer_Shop_IdOrderByPurchasedAtDesc(shopId);
        Map<UUID, List<CustomerSubscriptionItem>> itemsBySubscriptionId = refillDueItems(subscriptions);

        return subscriptions.stream()
                .flatMap(subscription -> itemsBySubscriptionId.getOrDefault(subscription.getId(), List.of()).stream()
                        .map(item -> CustomerSubscriptionOverviewResponse.from(subscription, item)))
                .toList();
    }

    // 넘겨준 구독들의 항목을 한 번에 불러와서 지난 주기 리필을 반영하고, 구독 id별로 묶어서 돌려줌
    private Map<UUID, List<CustomerSubscriptionItem>> refillDueItems(List<CustomerSubscription> subscriptions) {
        List<UUID> subscriptionIds = subscriptions.stream().map(CustomerSubscription::getId).toList();

        Map<UUID, List<CustomerSubscriptionItem>> itemsBySubscriptionId = customerSubscriptionItemRepository
                .findByCustomerSubscriptionIdIn(subscriptionIds).stream()
                .collect(Collectors.groupingBy(item -> item.getCustomerSubscription().getId()));

        OffsetDateTime now = OffsetDateTime.now();
        for (CustomerSubscription subscription : subscriptions) {
            for (CustomerSubscriptionItem item : itemsBySubscriptionId.getOrDefault(subscription.getId(), List.of())) {
                refillAndLog(item, subscription.getExpiresAt(), now);
            }
        }
        return itemsBySubscriptionId;
    }

    // "회원권·구독 조정" 화면에서 구독의 유효기간을 직접 조정 — 이름/가격 등 나머지 스냅샷
    // 필드는 안 건드림. 회원권과 달리 구독엔 무기한이 없어서 expiresAt은 항상 값이 있어야 함
    public CustomerSubscriptionResponse updateExpiry(UUID shopId, UUID subscriptionId, UpdateCustomerSubscriptionRequest request, UUID actorShopUserId) {
        CustomerSubscription subscription = customerSubscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND));
        if (!subscription.getCustomer().getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }

        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);
        subscription.updateExpiresAt(request.expiresAt());
        subscription.markUpdatedBy(actor);

        List<CustomerSubscriptionItem> items = customerSubscriptionItemRepository
                .findByCustomerSubscriptionId(subscriptionId);
        return CustomerSubscriptionResponse.from(subscription, items);
    }

    // "회원권·구독 조정" 화면에서 구독 항목 하나의 남은 금액/횟수를 직접 조정 — 회원권 조정과
    // 같은 패턴으로 변화가 있으면 subscription_transactions에 기록을 남김
    public CustomerSubscriptionItemResponse adjustItemRemaining(UUID shopId, UUID itemId, UpdateCustomerSubscriptionItemRequest request, UUID actorShopUserId) {
        CustomerSubscriptionItem item = customerSubscriptionItemRepository.findById(itemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND));
        if (!item.getCustomerSubscription().getCustomer().getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND);
        }

        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);
        int before = item.getRemainingValue();
        item.setRemainingValue(request.remainingValue());
        item.markUpdatedBy(actor);
        int delta = item.getRemainingValue() - before;
        if (delta != 0) {
            subscriptionTransactionRepository.save(SubscriptionTransaction.builder()
                    .customerSubscriptionItem(item)
                    .amount(delta)
                    .balanceAfter(item.getRemainingValue())
                    .note("직원 조정")
                    .build());
        }

        return CustomerSubscriptionItemResponse.from(item);
    }

    // 구독 환불(2026-10-14) — 회원권 환불(CustomerMembershipService.refund)과 같은 설계: 직원이
    // 환불 방법·금액을 직접 고르고(합계는 pricePaid를 못 넘음), 남은 금액/횟수는 그 구독에 속한 모든
    // 항목(CustomerSubscriptionItem)을 전부 소멸(0)시켜 다시 못 쓰게 막음. ProcessRefundRequest의
    // creditRefundAmount는 무시. 한 번 환불되면 재환불 불가(터미널)
    public List<CustomerSubscriptionOverviewResponse> refund(UUID shopId, UUID subscriptionId, ProcessRefundRequest request, UUID actorShopUserId) {
        CustomerSubscription subscription = findOwnedSubscription(shopId, subscriptionId);
        if (subscription.isRefunded()) {
            throw new BusinessException(ErrorCode.SUBSCRIPTION_ALREADY_REFUNDED);
        }
        if (subscription.getPricePaid() <= 0) {
            throw new BusinessException(ErrorCode.SUBSCRIPTION_NOT_REFUNDABLE);
        }

        List<PaymentLineItemRequest> requestedRefunds = request.refunds() != null ? request.refunds() : List.of();
        int totalRequestedRefund = requestedRefunds.stream().mapToInt(PaymentLineItemRequest::amount).sum();
        if (totalRequestedRefund > subscription.getPricePaid()) {
            throw new BusinessException(ErrorCode.SUBSCRIPTION_REFUND_EXCEEDS_PAID);
        }

        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);
        for (PaymentLineItemRequest line : requestedRefunds) {
            subscriptionRefundRepository.save(SubscriptionRefund.builder()
                    .customerSubscription(subscription)
                    .method(toPaymentMethod(line.method()))
                    .amount(line.amount())
                    .refundedBy(actor)
                    .note(request.note())
                    .build());
        }

        List<CustomerSubscriptionItem> items = customerSubscriptionItemRepository.findByCustomerSubscriptionId(subscriptionId);
        for (CustomerSubscriptionItem item : items) {
            int before = item.getRemainingValue();
            item.setRemainingValue(0);
            int delta = item.getRemainingValue() - before;
            if (delta != 0) {
                subscriptionTransactionRepository.save(SubscriptionTransaction.builder()
                        .customerSubscriptionItem(item)
                        .amount(delta)
                        .balanceAfter(item.getRemainingValue())
                        .note("환불로 잔여 소멸")
                        .build());
            }
        }
        subscription.markRefunded(actor);

        return items.stream().map(item -> CustomerSubscriptionOverviewResponse.from(subscription, item)).toList();
    }

    @Transactional(readOnly = true)
    public List<SubscriptionRefundLineItemResponse> listRefunds(UUID shopId, UUID subscriptionId) {
        CustomerSubscription subscription = findOwnedSubscription(shopId, subscriptionId);
        return subscriptionRefundRepository.findByCustomerSubscriptionIdOrderByCreatedAtAsc(subscription.getId()).stream()
                .map(SubscriptionRefundLineItemResponse::from)
                .toList();
    }

    private CustomerSubscription findOwnedSubscription(UUID shopId, UUID subscriptionId) {
        CustomerSubscription subscription = customerSubscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND));
        if (!subscription.getCustomer().getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }
        return subscription;
    }

    @Transactional(readOnly = true)
    public List<SubscriptionTransactionResponse> listItemTransactions(UUID shopId, UUID customerId, UUID subscriptionId, UUID itemId) {
        CustomerSubscription subscription = findOwnedSubscription(shopId, customerId, subscriptionId);

        CustomerSubscriptionItem item = customerSubscriptionItemRepository.findById(itemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND));
        if (!item.getCustomerSubscription().getId().equals(subscription.getId())) {
            throw new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND);
        }

        return subscriptionTransactionRepository.findByCustomerSubscriptionItemIdOrderByCreatedAtDesc(itemId).stream()
                .map(SubscriptionTransactionResponse::from)
                .toList();
    }

    private CustomerSubscriptionItem createItem(CustomerSubscription subscription, SubscriptionPlanItem planItem) {
        CustomerSubscriptionItem item = CustomerSubscriptionItem.builder()
                .customerSubscription(subscription)
                .service(planItem.getService())
                .serviceName(planItem.getDisplayName())
                .type(planItem.getType())
                .countPerCycle(planItem.getCountPerCycle())
                .amountPerCycle(planItem.getAmountPerCycle())
                .cycleUnit(planItem.getCycleUnit())
                .allowRollover(planItem.isAllowRollover())
                .rolloverCapAmount(planItem.getRolloverCapAmount())
                .purchasedAt(subscription.getPurchasedAt())
                .build();
        CustomerSubscriptionItem saved = customerSubscriptionItemRepository.save(item);

        subscriptionTransactionRepository.save(SubscriptionTransaction.builder()
                .customerSubscriptionItem(saved)
                .amount(saved.getRemainingValue())
                .balanceAfter(saved.getRemainingValue())
                .note("구독 구매")
                .build());

        return saved;
    }

    // 조회 시점에 지난 주기가 있으면 리필(횟수형은 항상 초기화, 금액형은 이월 설정에 따라) 후
    // 변화가 있으면 이력 남김
    private void refillAndLog(CustomerSubscriptionItem item, OffsetDateTime subscriptionExpiresAt, OffsetDateTime now) {
        int before = item.getRemainingValue();
        boolean refilled = item.refillIfDue(now, subscriptionExpiresAt);
        if (!refilled) {
            return;
        }

        int delta = item.getRemainingValue() - before;
        if (delta == 0) {
            return;
        }

        subscriptionTransactionRepository.save(SubscriptionTransaction.builder()
                .customerSubscriptionItem(item)
                .amount(delta)
                .balanceAfter(item.getRemainingValue())
                .note("정기 리필")
                .build());
    }

    private CustomerSubscription findOwnedSubscription(UUID shopId, UUID customerId, UUID subscriptionId) {
        CustomerSubscription subscription = customerSubscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND));
        if (!subscription.getCustomer().getId().equals(customerId)
                || !subscription.getCustomer().getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }
        return subscription;
    }

    private PaymentMethod toPaymentMethod(String method) {
        try {
            return PaymentMethod.valueOf(method.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "잘못된 결제 방법이에요: " + method);
        }
    }

    // payments 줄들이 전부 같은 결제수단이면 그 값을, 섞여 있으면 null을 반환
    private PaymentMethod resolveUniformMethod(List<PaymentLineItemRequest> payments) {
        List<PaymentMethod> methods = payments.stream().map(p -> toPaymentMethod(p.method())).distinct().toList();
        return methods.size() == 1 ? methods.get(0) : null;
    }
}
