package com.olivelover.vela.domain.subscription.service;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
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
import com.olivelover.vela.domain.subscription.entity.CycleUnit;
import com.olivelover.vela.domain.subscription.entity.SubscriptionItemType;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlan;
import com.olivelover.vela.domain.subscription.entity.SubscriptionPlanItem;
import com.olivelover.vela.domain.subscription.entity.SubscriptionRefund;
import com.olivelover.vela.domain.subscription.repository.CustomerSubscriptionItemRepository;
import com.olivelover.vela.domain.subscription.repository.CustomerSubscriptionRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanItemRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionPlanRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionRefundRepository;
import com.olivelover.vela.domain.subscription.repository.SubscriptionTransactionRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 3호 — 구매(결제 합계 검증), 지연 리필(조회 시점에 지난 주기를 채워 넣는
// 비자명한 로직), 소유권 가드(고객/구독/항목이 전부 요청 매장·구독 범위 안에 있는지)를 커버.
@ExtendWith(MockitoExtension.class)
class CustomerSubscriptionServiceTest {

    @Mock
    private CustomerSubscriptionRepository customerSubscriptionRepository;
    @Mock
    private CustomerSubscriptionItemRepository customerSubscriptionItemRepository;
    @Mock
    private SubscriptionTransactionRepository subscriptionTransactionRepository;
    @Mock
    private SubscriptionRefundRepository subscriptionRefundRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private SubscriptionPlanRepository subscriptionPlanRepository;
    @Mock
    private SubscriptionPlanItemRepository subscriptionPlanItemRepository;
    @Mock
    private ShopUserRepository shopUserRepository;
    @Mock
    private ShopActivityService shopActivityService;

    private CustomerSubscriptionService service;

    private UUID shopId;
    private UUID otherShopId;
    private UUID actorUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        service = new CustomerSubscriptionService(
                customerSubscriptionRepository, customerSubscriptionItemRepository,
                subscriptionTransactionRepository, subscriptionRefundRepository,
                customerRepository, subscriptionPlanRepository, subscriptionPlanItemRepository,
                shopUserRepository, shopActivityService
        );

        shopId = UUID.randomUUID();
        otherShopId = UUID.randomUUID();
        actorUserId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    private Customer customerOf(UUID id, Shop owningShop) {
        Customer customer = Customer.builder().shop(owningShop).name("고객").phone("010-0000-0000").build();
        ReflectionTestUtils.setField(customer, "id", id);
        return customer;
    }

    private SubscriptionPlan planOf(UUID id, Shop owningShop, int price, int durationMonths, boolean isActive, boolean isDeleted) {
        SubscriptionPlan plan = SubscriptionPlan.builder().shop(owningShop).name("구독권").price(price).durationMonths(durationMonths).build();
        ReflectionTestUtils.setField(plan, "id", id);
        ReflectionTestUtils.setField(plan, "isActive", isActive);
        ReflectionTestUtils.setField(plan, "isDeleted", isDeleted);
        return plan;
    }

    private SubscriptionPlanItem planItemOf(SubscriptionPlan plan, String name, int amountPerCycle) {
        return SubscriptionPlanItem.builder()
                .subscriptionPlan(plan).name(name).type(SubscriptionItemType.AMOUNT)
                .amountPerCycle(amountPerCycle).cycleUnit(CycleUnit.MONTH).allowRollover(false)
                .build();
    }

    private CustomerSubscription subscriptionOf(UUID id, Customer customer, OffsetDateTime expiresAt) {
        CustomerSubscription subscription = CustomerSubscription.builder()
                .customer(customer).plan(null).name("구독권").pricePaid(10000)
                .paymentMethod(PaymentMethod.CARD).expiresAt(expiresAt).checkoutId(null)
                .build();
        ReflectionTestUtils.setField(subscription, "id", id);
        return subscription;
    }

    private CustomerSubscriptionItem itemOf(UUID id, CustomerSubscription subscription, OffsetDateTime nextRefillAt) {
        CustomerSubscriptionItem item = CustomerSubscriptionItem.builder()
                .customerSubscription(subscription).serviceName("포인트").type(SubscriptionItemType.AMOUNT)
                .amountPerCycle(10000).cycleUnit(CycleUnit.MONTH).allowRollover(false)
                .purchasedAt(OffsetDateTime.now().minusMonths(2))
                .build();
        ReflectionTestUtils.setField(item, "id", id);
        ReflectionTestUtils.setField(item, "nextRefillAt", nextRefillAt);
        return item;
    }

    @Nested
    class Purchase {

        // CUST-14-S01
        @Test
        void 정상_구매하면_구독과_상품의_항목들을_그대로_생성한다() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            SubscriptionPlan plan = planOf(planId, shop, 10000, 1, true, false);
            SubscriptionPlanItem planItem1 = planItemOf(plan, "포인트", 10000);
            SubscriptionPlanItem planItem2 = planItemOf(plan, "적립금", 5000);
            PurchaseSubscriptionRequest request = new PurchaseSubscriptionRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 10000)), null);

            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
            when(subscriptionPlanItemRepository.findBySubscriptionPlanId(planId)).thenReturn(List.of(planItem1, planItem2));
            when(customerSubscriptionItemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            CustomerSubscriptionResponse response = service.purchase(shopId, customerId, request, actorUserId);

            assertThat(response.pricePaid()).isEqualTo(10000);
            assertThat(response.paymentMethod()).isEqualTo("CARD");
            assertThat(response.items()).hasSize(2);
            assertThat(response.isRefunded()).isFalse();
            verify(customerSubscriptionRepository).save(any(CustomerSubscription.class));
        }

        // CUST-14-S02
        @Test
        void 결제수단이_섞이면_null로_저장된다() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            SubscriptionPlan plan = planOf(planId, shop, 10000, 1, true, false);
            PurchaseSubscriptionRequest request = new PurchaseSubscriptionRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 5000), new PaymentLineItemRequest("CASH", 5000)), null);

            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(plan));
            when(subscriptionPlanItemRepository.findBySubscriptionPlanId(planId)).thenReturn(List.of());

            CustomerSubscriptionResponse response = service.purchase(shopId, customerId, request, actorUserId);

            assertThat(response.paymentMethod()).isNull();
        }

        // CUST-14-S03
        @Test
        void 고객이_없으면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            PurchaseSubscriptionRequest request = new PurchaseSubscriptionRequest(
                    UUID.randomUUID(), List.of(new PaymentLineItemRequest("CARD", 10000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.purchase(shopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        // CUST-14-S04
        @Test
        void 다른_매장_고객이면_CUSTOMER_NOT_FOUND로_가린다() {
            UUID customerId = UUID.randomUUID();
            Customer foreignCustomer = customerOf(customerId, shop);
            PurchaseSubscriptionRequest request = new PurchaseSubscriptionRequest(
                    UUID.randomUUID(), List.of(new PaymentLineItemRequest("CARD", 10000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(foreignCustomer));

            // shop.id가 아닌 otherShopId로 요청 — 고객은 shop 소속인데 다른 매장에서 접근 시도
            assertThatThrownBy(() -> service.purchase(otherShopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        // CUST-14-S05
        @Test
        void 상품이_없으면_SUBSCRIPTION_PLAN_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            PurchaseSubscriptionRequest request = new PurchaseSubscriptionRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 10000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.purchase(shopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_PLAN_NOT_FOUND);
        }

        // CUST-14-S06
        @Test
        void 삭제된_상품이면_SUBSCRIPTION_PLAN_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            SubscriptionPlan deletedPlan = planOf(planId, shop, 10000, 1, true, true);
            PurchaseSubscriptionRequest request = new PurchaseSubscriptionRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 10000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(deletedPlan));

            assertThatThrownBy(() -> service.purchase(shopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_PLAN_NOT_FOUND);
        }

        // CUST-14-S07
        @Test
        void 다른_매장_상품이면_SUBSCRIPTION_PLAN_NOT_FOUND로_가린다() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            Shop otherShop = Shop.builder().owner(shop.getOwner()).name("다른샵").slug("other-shop").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);
            SubscriptionPlan foreignPlan = planOf(planId, otherShop, 10000, 1, true, false);
            PurchaseSubscriptionRequest request = new PurchaseSubscriptionRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 10000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(foreignPlan));

            assertThatThrownBy(() -> service.purchase(shopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_PLAN_NOT_FOUND);
        }

        // CUST-14-S08
        @Test
        void 판매중단된_상품이면_SUBSCRIPTION_PLAN_INACTIVE() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            SubscriptionPlan inactivePlan = planOf(planId, shop, 10000, 1, false, false);
            PurchaseSubscriptionRequest request = new PurchaseSubscriptionRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 10000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(inactivePlan));

            assertThatThrownBy(() -> service.purchase(shopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_PLAN_INACTIVE);
        }

        // CUST-14-S09
        @Test
        void 결제_합계가_상품가격과_다르면_INVALID_INPUT() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            SubscriptionPlan plan = planOf(planId, shop, 10000, 1, true, false);
            PurchaseSubscriptionRequest request = new PurchaseSubscriptionRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 9000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(subscriptionPlanRepository.findById(planId)).thenReturn(Optional.of(plan));

            assertThatThrownBy(() -> service.purchase(shopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);

            verify(customerSubscriptionRepository, never()).save(any());
        }
    }

    @Nested
    class ListSubscriptions {

        // CUST-15-S01
        @Test
        void 고객의_구독_목록을_최근_구매순으로_반환한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(customerSubscriptionRepository.findByCustomerIdOrderByPurchasedAtDesc(customerId)).thenReturn(List.of(subscription));
            when(customerSubscriptionItemRepository.findByCustomerSubscriptionIdIn(List.of(subscription.getId()))).thenReturn(List.of());

            List<CustomerSubscriptionResponse> result = service.listSubscriptions(shopId, customerId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).subscriptionId()).isEqualTo(subscription.getId());
        }

        // CUST-15-S02
        @Test
        void 리필_시점이_지난_항목은_채워지고_정기_리필_거래가_남는다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            OffsetDateTime expiresAt = OffsetDateTime.now().plusMonths(6);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, expiresAt);
            // 리필 시점이 이미 지난 항목 — 지금 남은 금액을 0으로 소진시켜놓고, 조회하면 amountPerCycle(10000)로 다시 채워져야 함
            CustomerSubscriptionItem dueItem = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().minusDays(1));
            dueItem.setRemainingValue(0);

            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(customerSubscriptionRepository.findByCustomerIdOrderByPurchasedAtDesc(customerId)).thenReturn(List.of(subscription));
            when(customerSubscriptionItemRepository.findByCustomerSubscriptionIdIn(List.of(subscription.getId())))
                    .thenReturn(List.of(dueItem));

            service.listSubscriptions(shopId, customerId);

            assertThat(dueItem.getRemainingValue()).isEqualTo(10000);
            verify(subscriptionTransactionRepository).save(argThat(tx -> "정기 리필".equals(tx.getNote())));
        }

        // CUST-15-S03
        @Test
        void 리필_시점이_안_지났으면_그대로_두고_거래를_안_남긴다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(6));
            CustomerSubscriptionItem notDueItem = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().plusDays(10));
            notDueItem.setRemainingValue(3000);

            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(customerSubscriptionRepository.findByCustomerIdOrderByPurchasedAtDesc(customerId)).thenReturn(List.of(subscription));
            when(customerSubscriptionItemRepository.findByCustomerSubscriptionIdIn(List.of(subscription.getId())))
                    .thenReturn(List.of(notDueItem));

            service.listSubscriptions(shopId, customerId);

            assertThat(notDueItem.getRemainingValue()).isEqualTo(3000);
            verify(subscriptionTransactionRepository, never()).save(any());
        }

        // CUST-15-S04
        @Test
        void 고객이_없으면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listSubscriptions(shopId, customerId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        // CUST-15-S05
        @Test
        void 다른_매장_고객이면_CUSTOMER_NOT_FOUND로_가린다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> service.listSubscriptions(otherShopId, customerId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }
    }

    @Nested
    class ListItemTransactions {

        // CUST-16-S01
        @Test
        void 항목의_거래_내역을_최근순으로_반환한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            CustomerSubscriptionItem item = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().plusMonths(1));
            when(customerSubscriptionRepository.findById(subscription.getId())).thenReturn(Optional.of(subscription));
            when(customerSubscriptionItemRepository.findById(item.getId())).thenReturn(Optional.of(item));
            when(subscriptionTransactionRepository.findByCustomerSubscriptionItemIdOrderByCreatedAtDesc(item.getId()))
                    .thenReturn(List.of());

            List<SubscriptionTransactionResponse> result =
                    service.listItemTransactions(shopId, customerId, subscription.getId(), item.getId());

            assertThat(result).isEmpty();
        }

        // CUST-16-S02
        @Test
        void 구독이_없으면_CUSTOMER_SUBSCRIPTION_NOT_FOUND() {
            UUID subscriptionId = UUID.randomUUID();
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listItemTransactions(shopId, UUID.randomUUID(), subscriptionId, UUID.randomUUID()))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }

        // CUST-16-S03
        @Test
        void 다른_고객_소속_구독이면_CUSTOMER_SUBSCRIPTION_NOT_FOUND로_가린다() {
            UUID actualCustomerId = UUID.randomUUID();
            UUID requestedCustomerId = UUID.randomUUID();
            Customer customer = customerOf(actualCustomerId, shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            when(customerSubscriptionRepository.findById(subscription.getId())).thenReturn(Optional.of(subscription));

            assertThatThrownBy(() -> service.listItemTransactions(shopId, requestedCustomerId, subscription.getId(), UUID.randomUUID()))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }

        // CUST-16-S04
        @Test
        void 다른_매장_소속_구독이면_CUSTOMER_SUBSCRIPTION_NOT_FOUND로_가린다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            when(customerSubscriptionRepository.findById(subscription.getId())).thenReturn(Optional.of(subscription));

            assertThatThrownBy(() -> service.listItemTransactions(otherShopId, customerId, subscription.getId(), UUID.randomUUID()))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }

        // CUST-16-S05
        @Test
        void 항목이_없으면_CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            UUID itemId = UUID.randomUUID();
            when(customerSubscriptionRepository.findById(subscription.getId())).thenReturn(Optional.of(subscription));
            when(customerSubscriptionItemRepository.findById(itemId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listItemTransactions(shopId, customerId, subscription.getId(), itemId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND);
        }

        // CUST-16-S06
        @Test
        void 항목이_다른_구독_소속이면_CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND로_가린다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            CustomerSubscription otherSubscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            CustomerSubscriptionItem foreignItem = itemOf(UUID.randomUUID(), otherSubscription, OffsetDateTime.now().plusMonths(1));
            when(customerSubscriptionRepository.findById(subscription.getId())).thenReturn(Optional.of(subscription));
            when(customerSubscriptionItemRepository.findById(foreignItem.getId())).thenReturn(Optional.of(foreignItem));

            assertThatThrownBy(() -> service.listItemTransactions(shopId, customerId, subscription.getId(), foreignItem.getId()))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND);
        }
    }

    // 아래 3개는 2026-10-20 두 번째 추가분 — GET /subscriptions(listAllForShop),
    // PATCH /subscriptions/{id}(updateExpiry), PATCH /subscriptions/items/{id}(adjustItemRemaining)
    @Nested
    class ListAllForShop {

        // SUB-05-S01
        @Test
        void 매장_전체_구독을_항목_단위로_평탄화해서_반환한다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            // CustomerSubscriptionOverviewResponse.from()이 BaseTimeEntity의 updatedAt을 비교하는데
            // (resolveLatestUpdatedByName), 실제 저장을 안 거치는 단위 테스트에선 이 값이 null로
            // 남아있어서 .isAfter() 호출 시 NPE가 남 — 직접 세팅해서 피함
            ReflectionTestUtils.setField(subscription, "updatedAt", OffsetDateTime.now());
            CustomerSubscriptionItem item1 = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().plusMonths(1));
            ReflectionTestUtils.setField(item1, "updatedAt", OffsetDateTime.now());
            CustomerSubscriptionItem item2 = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().plusMonths(1));
            ReflectionTestUtils.setField(item2, "updatedAt", OffsetDateTime.now());
            when(customerSubscriptionRepository.findByCustomer_Shop_IdOrderByPurchasedAtDesc(shopId)).thenReturn(List.of(subscription));
            when(customerSubscriptionItemRepository.findByCustomerSubscriptionIdIn(List.of(subscription.getId())))
                    .thenReturn(List.of(item1, item2));

            List<CustomerSubscriptionOverviewResponse> result = service.listAllForShop(shopId);

            // 구독 하나에 항목이 2개면 결과도 2줄(항목 단위 평탄화)
            assertThat(result).hasSize(2);
            assertThat(result).allMatch(r -> r.subscriptionId().equals(subscription.getId()));
        }
    }

    @Nested
    class UpdateExpiry {

        // SUB-06-S01
        @Test
        void 유효기간을_정상_조정한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            OffsetDateTime newExpiry = OffsetDateTime.now().plusMonths(3);
            UpdateCustomerSubscriptionRequest request = new UpdateCustomerSubscriptionRequest(newExpiry);
            when(customerSubscriptionRepository.findById(subscription.getId())).thenReturn(Optional.of(subscription));
            when(customerSubscriptionItemRepository.findByCustomerSubscriptionId(subscription.getId())).thenReturn(List.of());
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            CustomerSubscriptionResponse response = service.updateExpiry(shopId, subscription.getId(), request, actorUserId);

            assertThat(response.expiresAt()).isEqualTo(newExpiry);
        }

        // SUB-06-S02
        @Test
        void 구독이_없으면_CUSTOMER_SUBSCRIPTION_NOT_FOUND() {
            UUID subscriptionId = UUID.randomUUID();
            UpdateCustomerSubscriptionRequest request = new UpdateCustomerSubscriptionRequest(OffsetDateTime.now());
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateExpiry(shopId, subscriptionId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }

        // SUB-06-S03
        @Test
        void 다른_매장_소속이면_CUSTOMER_SUBSCRIPTION_NOT_FOUND로_가린다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            UpdateCustomerSubscriptionRequest request = new UpdateCustomerSubscriptionRequest(OffsetDateTime.now());
            when(customerSubscriptionRepository.findById(subscription.getId())).thenReturn(Optional.of(subscription));

            assertThatThrownBy(() -> service.updateExpiry(otherShopId, subscription.getId(), request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }
    }

    @Nested
    class AdjustItemRemaining {

        // SUB-07-S01
        @Test
        void 남은_값을_직접_조정하면_장부에_남는다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            CustomerSubscriptionItem item = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().plusMonths(1));
            item.setRemainingValue(3000);
            UpdateCustomerSubscriptionItemRequest request = new UpdateCustomerSubscriptionItemRequest(8000);
            when(customerSubscriptionItemRepository.findById(item.getId())).thenReturn(Optional.of(item));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            CustomerSubscriptionItemResponse response = service.adjustItemRemaining(shopId, item.getId(), request, actorUserId);

            assertThat(response.remainingAmount()).isEqualTo(8000);
            verify(subscriptionTransactionRepository).save(argThat(tx -> tx.getAmount() == 5000 && "직원 조정".equals(tx.getNote())));
        }

        // SUB-07-S02
        @Test
        void 조정값이_기존과_같으면_델타가_0이라_장부에_안_남긴다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            CustomerSubscriptionItem item = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().plusMonths(1));
            item.setRemainingValue(3000);
            UpdateCustomerSubscriptionItemRequest request = new UpdateCustomerSubscriptionItemRequest(3000);
            when(customerSubscriptionItemRepository.findById(item.getId())).thenReturn(Optional.of(item));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            service.adjustItemRemaining(shopId, item.getId(), request, actorUserId);

            verify(subscriptionTransactionRepository, never()).save(any());
        }

        // SUB-07-S03
        @Test
        void 항목이_없으면_CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND() {
            UUID itemId = UUID.randomUUID();
            UpdateCustomerSubscriptionItemRequest request = new UpdateCustomerSubscriptionItemRequest(1000);
            when(customerSubscriptionItemRepository.findById(itemId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.adjustItemRemaining(shopId, itemId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND);
        }

        // SUB-07-S04
        @Test
        void 다른_매장_소속_항목이면_CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND로_가린다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(UUID.randomUUID(), customer, OffsetDateTime.now().plusMonths(1));
            CustomerSubscriptionItem item = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().plusMonths(1));
            UpdateCustomerSubscriptionItemRequest request = new UpdateCustomerSubscriptionItemRequest(1000);
            when(customerSubscriptionItemRepository.findById(item.getId())).thenReturn(Optional.of(item));

            assertThatThrownBy(() -> service.adjustItemRemaining(otherShopId, item.getId(), request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND);
        }
    }

    @Nested
    class Refund {

        // SUB-08-S01
        @Test
        void 환불하면_모든_항목의_잔여값이_0으로_소멸하고_장부에_남는다() {
            UUID subscriptionId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(subscriptionId, customer, OffsetDateTime.now().plusMonths(1));
            ReflectionTestUtils.setField(subscription, "updatedAt", OffsetDateTime.now());
            CustomerSubscriptionItem item1 = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().plusMonths(1));
            ReflectionTestUtils.setField(item1, "updatedAt", OffsetDateTime.now());
            CustomerSubscriptionItem item2 = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().plusMonths(1));
            ReflectionTestUtils.setField(item2, "updatedAt", OffsetDateTime.now());
            item2.setRemainingValue(4000);
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 10000)), null, "고객 요청으로 환불");
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));
            when(customerSubscriptionItemRepository.findByCustomerSubscriptionId(subscriptionId)).thenReturn(List.of(item1, item2));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            List<CustomerSubscriptionOverviewResponse> response = service.refund(shopId, subscriptionId, request, actorUserId);

            assertThat(response).hasSize(2);
            assertThat(item1.getRemainingValue()).isEqualTo(0);
            assertThat(item2.getRemainingValue()).isEqualTo(0);
            assertThat(subscription.isRefunded()).isTrue();
            verify(subscriptionRefundRepository).save(argThat(r -> r.getAmount() == 10000 && "CARD".equals(r.getMethod().name())));
            // item1: 10000(구매 시 기본값) -> 0, delta=-10000 / item2: 4000 -> 0, delta=-4000
            verify(subscriptionTransactionRepository).save(argThat(tx ->
                    tx.getCustomerSubscriptionItem() == item1 && tx.getAmount() == -10000 && "환불로 잔여 소멸".equals(tx.getNote())));
            verify(subscriptionTransactionRepository).save(argThat(tx ->
                    tx.getCustomerSubscriptionItem() == item2 && tx.getAmount() == -4000 && "환불로 잔여 소멸".equals(tx.getNote())));
        }

        // SUB-08-S02
        @Test
        void 환불_요청_합계가_pricePaid를_넘으면_SUBSCRIPTION_REFUND_EXCEEDS_PAID() {
            // subscriptionOf()의 pricePaid는 10000으로 고정 — 그걸 넘는 15000을 요청
            UUID subscriptionId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(subscriptionId, customer, OffsetDateTime.now().plusMonths(1));
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 15000)), null, null);
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));

            assertThatThrownBy(() -> service.refund(shopId, subscriptionId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_REFUND_EXCEEDS_PAID);
            verify(subscriptionRefundRepository, never()).save(any());
        }

        // SUB-08-S03
        @Test
        void 이미_환불된_구독이면_SUBSCRIPTION_ALREADY_REFUNDED() {
            UUID subscriptionId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(subscriptionId, customer, OffsetDateTime.now().plusMonths(1));
            subscription.markRefunded(null);
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 1000)), null, null);
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));

            assertThatThrownBy(() -> service.refund(shopId, subscriptionId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_ALREADY_REFUNDED);
        }

        // SUB-08-S04
        @Test
        void pricePaid가_0이하면_SUBSCRIPTION_NOT_REFUNDABLE() {
            UUID subscriptionId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(subscriptionId, customer, OffsetDateTime.now().plusMonths(1));
            ReflectionTestUtils.setField(subscription, "pricePaid", 0);
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 0)), null, null);
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));

            assertThatThrownBy(() -> service.refund(shopId, subscriptionId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SUBSCRIPTION_NOT_REFUNDABLE);
        }

        // SUB-08-S05
        @Test
        void 구독이_없으면_CUSTOMER_SUBSCRIPTION_NOT_FOUND() {
            UUID subscriptionId = UUID.randomUUID();
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 1000)), null, null);
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.refund(shopId, subscriptionId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }

        // SUB-08-S06
        @Test
        void 다른_매장_소속이면_CUSTOMER_SUBSCRIPTION_NOT_FOUND로_가린다() {
            UUID subscriptionId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(subscriptionId, customer, OffsetDateTime.now().plusMonths(1));
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 1000)), null, null);
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));

            assertThatThrownBy(() -> service.refund(otherShopId, subscriptionId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }

        // SUB-08-S07
        @Test
        void 항목의_잔여값이_이미_0이면_그_항목은_장부에_안_남긴다() {
            UUID subscriptionId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(subscriptionId, customer, OffsetDateTime.now().plusMonths(1));
            ReflectionTestUtils.setField(subscription, "updatedAt", OffsetDateTime.now());
            CustomerSubscriptionItem alreadyEmpty = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().plusMonths(1));
            ReflectionTestUtils.setField(alreadyEmpty, "updatedAt", OffsetDateTime.now());
            alreadyEmpty.setRemainingValue(0);
            CustomerSubscriptionItem hasValue = itemOf(UUID.randomUUID(), subscription, OffsetDateTime.now().plusMonths(1));
            ReflectionTestUtils.setField(hasValue, "updatedAt", OffsetDateTime.now());
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 5000)), null, null);
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));
            when(customerSubscriptionItemRepository.findByCustomerSubscriptionId(subscriptionId))
                    .thenReturn(List.of(alreadyEmpty, hasValue));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            service.refund(shopId, subscriptionId, request, actorUserId);

            verify(subscriptionTransactionRepository, never()).save(argThat(tx -> tx.getCustomerSubscriptionItem() == alreadyEmpty));
            verify(subscriptionTransactionRepository).save(argThat(tx -> tx.getCustomerSubscriptionItem() == hasValue));
        }
    }

    @Nested
    class ListRefunds {

        // SUB-09-S01
        @Test
        void 환불_내역을_반환한다() {
            UUID subscriptionId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(subscriptionId, customer, OffsetDateTime.now().plusMonths(1));
            SubscriptionRefund refund = SubscriptionRefund.builder()
                    .customerSubscription(subscription).method(PaymentMethod.CARD).amount(10000)
                    .refundedBy(null).note("고객 요청으로 환불").build();
            ReflectionTestUtils.setField(refund, "createdAt", OffsetDateTime.now());
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));
            when(subscriptionRefundRepository.findByCustomerSubscriptionIdOrderByCreatedAtAsc(subscriptionId))
                    .thenReturn(List.of(refund));

            List<SubscriptionRefundLineItemResponse> result = service.listRefunds(shopId, subscriptionId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).amount()).isEqualTo(10000);
        }

        // SUB-09-S02
        @Test
        void 구독이_없으면_CUSTOMER_SUBSCRIPTION_NOT_FOUND() {
            UUID subscriptionId = UUID.randomUUID();
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listRefunds(shopId, subscriptionId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }

        // SUB-09-S03
        @Test
        void 다른_매장_소속이면_CUSTOMER_SUBSCRIPTION_NOT_FOUND로_가린다() {
            UUID subscriptionId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerSubscription subscription = subscriptionOf(subscriptionId, customer, OffsetDateTime.now().plusMonths(1));
            when(customerSubscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));

            assertThatThrownBy(() -> service.listRefunds(otherShopId, subscriptionId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_SUBSCRIPTION_NOT_FOUND);
        }
    }
}
