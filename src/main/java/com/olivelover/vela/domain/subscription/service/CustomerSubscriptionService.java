package com.olivelover.vela.domain.subscription.service;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionResponse;
import com.olivelover.vela.domain.subscription.dto.PurchaseSubscriptionRequest;
import com.olivelover.vela.domain.subscription.dto.SubscriptionTransactionResponse;
import com.olivelover.vela.domain.subscription.entity.CustomerSubscription;
import com.olivelover.vela.domain.subscription.entity.CustomerSubscriptionItem;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlan;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;
import com.olivelover.vela.domain.subscription.entity.SubscriptionTransaction;
import com.olivelover.vela.domain.subscription.repository.CustomerSubscriptionItemRepository;
import com.olivelover.vela.domain.subscription.repository.CustomerSubscriptionRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanItemRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionTransactionRepository;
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
    private final CustomerRepository customerRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final SubscriptionPlanItemRepository subscriptionPlanItemRepository;

    public CustomerSubscriptionResponse purchase(UUID shopId, UUID customerId, PurchaseSubscriptionRequest request) {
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
                .build();
        customerSubscriptionRepository.save(subscription);

        List<SubscriptionPlanItem> planItems = subscriptionPlanItemRepository.findBySubscriptionPlanId(plan.getId());
        List<CustomerSubscriptionItem> items = planItems.stream()
                .map(planItem -> createItem(subscription, planItem))
                .toList();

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

        return subscriptions.stream()
                .map(subscription -> CustomerSubscriptionResponse.from(subscription,
                        itemsBySubscriptionId.getOrDefault(subscription.getId(), List.of())))
                .toList();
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
                .serviceName(planItem.getService().getName())
                .countPerCycle(planItem.getCountPerCycle())
                .cycleUnit(planItem.getCycleUnit())
                .purchasedAt(subscription.getPurchasedAt())
                .build();
        CustomerSubscriptionItem saved = customerSubscriptionItemRepository.save(item);

        subscriptionTransactionRepository.save(SubscriptionTransaction.builder()
                .customerSubscriptionItem(saved)
                .amount(saved.getRemainingCount())
                .balanceAfter(saved.getRemainingCount())
                .note("구독 구매")
                .build());

        return saved;
    }

    // 조회 시점에 지난 주기가 있으면 리필(이월 없이 초기화) 후 변화가 있으면 이력 남김
    private void refillAndLog(CustomerSubscriptionItem item, OffsetDateTime subscriptionExpiresAt, OffsetDateTime now) {
        int before = item.getRemainingCount();
        boolean refilled = item.refillIfDue(now, subscriptionExpiresAt);
        if (!refilled) {
            return;
        }

        int delta = item.getRemainingCount() - before;
        if (delta == 0) {
            return;
        }

        subscriptionTransactionRepository.save(SubscriptionTransaction.builder()
                .customerSubscriptionItem(item)
                .amount(delta)
                .balanceAfter(item.getRemainingCount())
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
