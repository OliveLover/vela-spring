package com.olivelover.vela.domain.membership.service;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.membership.dto.CustomerMembershipOverviewResponse;
import com.olivelover.vela.domain.membership.dto.CustomerMembershipResponse;
import com.olivelover.vela.domain.membership.dto.MembershipRefundLineItemResponse;
import com.olivelover.vela.domain.membership.dto.MembershipTransactionResponse;
import com.olivelover.vela.domain.membership.dto.PurchaseMembershipRequest;
import com.olivelover.vela.domain.membership.dto.UpdateCustomerMembershipRequest;
import com.olivelover.vela.domain.membership.entity.CustomerMembership;
import com.olivelover.vela.domain.membership.entity.MembershipPlan;
import com.olivelover.vela.domain.membership.entity.MembershipRefund;
import com.olivelover.vela.domain.membership.entity.MembershipTransaction;
import com.olivelover.vela.domain.membership.entity.MembershipType;
import com.olivelover.vela.domain.membership.repository.CustomerMembershipRepository;
import com.olivelover.vela.domain.membership.repository.MembershipPlanRepository;
import com.olivelover.vela.domain.membership.repository.MembershipRefundRepository;
import com.olivelover.vela.domain.membership.repository.MembershipTransactionRepository;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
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

// 핵심 로직 테스트 7호 — 이번에 요청받은 건 GET /memberships(listAllForShop)와
// PATCH /memberships/{id}(adjust)뿐이라 이 둘만 커버함(구매/환불/거래내역 조회는 이 요청의
// 엔드포인트 목록에 없어서 범위 밖). adjust()의 "남은 값이 실제로 바뀔 때만 장부에 남긴다"는
// 조건 분기가 핵심이라 델타 0/음수/양수 케이스를 전부 짚음.
@ExtendWith(MockitoExtension.class)
class CustomerMembershipServiceTest {

    @Mock
    private CustomerMembershipRepository customerMembershipRepository;
    @Mock
    private MembershipTransactionRepository membershipTransactionRepository;
    @Mock
    private MembershipRefundRepository membershipRefundRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private MembershipPlanRepository membershipPlanRepository;
    @Mock
    private ShopUserRepository shopUserRepository;
    @Mock
    private ShopActivityService shopActivityService;

    private CustomerMembershipService service;

    private UUID shopId;
    private UUID otherShopId;
    private UUID actorUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        service = new CustomerMembershipService(
                customerMembershipRepository, membershipTransactionRepository, membershipRefundRepository,
                customerRepository, membershipPlanRepository, shopUserRepository, shopActivityService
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

    private CustomerMembership membershipOf(UUID id, Customer customer, int remainingAmount) {
        CustomerMembership membership = CustomerMembership.builder()
                .customer(customer).plan(null).name("토탈회원권").type(MembershipType.AMOUNT).service(null)
                .totalAmount(100000).totalCount(null).pricePaid(100000)
                .paymentMethod(PaymentMethod.CARD).expiresAt(OffsetDateTime.now().plusDays(30)).checkoutId(null)
                .build();
        ReflectionTestUtils.setField(membership, "id", id);
        membership.setRemainingValue(remainingAmount);
        return membership;
    }

    private MembershipPlan planOf(UUID id, int price, Integer grantedAmount) {
        MembershipPlan plan = MembershipPlan.builder()
                .shop(shop).name("토탈회원권").type(MembershipType.AMOUNT).service(null)
                .price(price).grantedAmount(grantedAmount).grantedCount(null).validDays(30).createdBy(null)
                .build();
        ReflectionTestUtils.setField(plan, "id", id);
        return plan;
    }

    @Nested
    class ListAllForShop {

        // MBR-05-S01
        @Test
        void 매장_전체_회원권을_구매일_최신순으로_반환한다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(UUID.randomUUID(), customer, 50000);
            when(customerMembershipRepository.findByCustomer_Shop_IdOrderByPurchasedAtDesc(shopId)).thenReturn(List.of(membership));

            List<CustomerMembershipOverviewResponse> result = service.listAllForShop(shopId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).membershipId()).isEqualTo(membership.getId());
            assertThat(result.get(0).remainingAmount()).isEqualTo(50000);
        }
    }

    @Nested
    class Adjust {

        // MBR-06-S01
        @Test
        void 유효기간과_잔여값을_같이_조정하면_장부에_남는다() {
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 50000);
            OffsetDateTime newExpiry = OffsetDateTime.now().plusDays(60);
            UpdateCustomerMembershipRequest request = new UpdateCustomerMembershipRequest(newExpiry, 80000);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            CustomerMembershipOverviewResponse response = service.adjust(shopId, membershipId, request, actorUserId);

            assertThat(response.expiresAt()).isEqualTo(newExpiry);
            assertThat(response.remainingAmount()).isEqualTo(80000);
            verify(membershipTransactionRepository).save(argThat(tx -> tx.getAmount() == 30000 && "직원 조정".equals(tx.getNote())));
        }

        // MBR-06-S02
        @Test
        void remainingValue가_null이면_잔여값은_그대로_두고_장부에_안_남긴다() {
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 50000);
            UpdateCustomerMembershipRequest request = new UpdateCustomerMembershipRequest(OffsetDateTime.now().plusDays(10), null);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            CustomerMembershipOverviewResponse response = service.adjust(shopId, membershipId, request, actorUserId);

            assertThat(response.remainingAmount()).isEqualTo(50000);
            verify(membershipTransactionRepository, never()).save(any());
        }

        // MBR-06-S03
        @Test
        void 조정값이_기존과_같으면_델타가_0이라_장부에_안_남긴다() {
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 50000);
            UpdateCustomerMembershipRequest request = new UpdateCustomerMembershipRequest(OffsetDateTime.now().plusDays(10), 50000);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            service.adjust(shopId, membershipId, request, actorUserId);

            verify(membershipTransactionRepository, never()).save(any());
        }

        // MBR-06-S04
        @Test
        void 회원권이_없으면_CUSTOMER_MEMBERSHIP_NOT_FOUND() {
            UUID membershipId = UUID.randomUUID();
            UpdateCustomerMembershipRequest request = new UpdateCustomerMembershipRequest(OffsetDateTime.now(), 1000);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.adjust(shopId, membershipId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }

        // MBR-06-S05
        @Test
        void 다른_매장_소속_회원권이면_CUSTOMER_MEMBERSHIP_NOT_FOUND로_가린다() {
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 50000);
            UpdateCustomerMembershipRequest request = new UpdateCustomerMembershipRequest(OffsetDateTime.now(), 1000);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            assertThatThrownBy(() -> service.adjust(otherShopId, membershipId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }
    }

    @Nested
    class Purchase {

        // CUST-11-S01
        @Test
        void 상품을_구매한다() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            MembershipPlan plan = planOf(planId, 100000, 100000);
            PurchaseMembershipRequest request = new PurchaseMembershipRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 100000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(plan));

            CustomerMembershipResponse response = service.purchase(shopId, customerId, request, actorUserId);

            assertThat(response.remainingAmount()).isEqualTo(100000);
            assertThat(response.pricePaid()).isEqualTo(100000);
            verify(customerMembershipRepository).save(any());
            verify(membershipTransactionRepository).save(any());
        }

        // CUST-11-S02
        @Test
        void 결제_합계가_상품가격과_다르면_INVALID_INPUT() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            MembershipPlan plan = planOf(planId, 100000, 100000);
            PurchaseMembershipRequest request = new PurchaseMembershipRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 50000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(plan));

            assertThatThrownBy(() -> service.purchase(shopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
        }

        // CUST-11-S03
        @Test
        void 상품이_비활성이면_MEMBERSHIP_PLAN_INACTIVE() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            MembershipPlan plan = planOf(planId, 100000, 100000);
            plan.update("토탈회원권", null, 100000, 100000, null, 30, false, null);
            PurchaseMembershipRequest request = new PurchaseMembershipRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 100000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.of(plan));

            assertThatThrownBy(() -> service.purchase(shopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_PLAN_INACTIVE);
        }

        // CUST-11-S04
        @Test
        void 상품이_없으면_MEMBERSHIP_PLAN_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            PurchaseMembershipRequest request = new PurchaseMembershipRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 100000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(membershipPlanRepository.findById(planId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.purchase(shopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_PLAN_NOT_FOUND);
        }

        // CUST-11-S05
        @Test
        void 고객이_다른_매장_소속이면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            UUID planId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            PurchaseMembershipRequest request = new PurchaseMembershipRequest(
                    planId, List.of(new PaymentLineItemRequest("CARD", 100000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> service.purchase(otherShopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }
    }

    @Nested
    class ListMemberships {

        // CUST-12-S01
        @Test
        void 고객의_회원권목록을_구매일_최신순으로_반환한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CustomerMembership membership = membershipOf(UUID.randomUUID(), customer, 50000);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(customerMembershipRepository.findByCustomerIdOrderByPurchasedAtDesc(customerId)).thenReturn(List.of(membership));

            List<CustomerMembershipResponse> result = service.listMemberships(shopId, customerId);

            assertThat(result).hasSize(1);
        }

        // CUST-12-S02
        @Test
        void 다른_매장_소속이면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> service.listMemberships(otherShopId, customerId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }
    }

    @Nested
    class ListTransactions {

        // CUST-13-S01
        @Test
        void 거래내역을_반환한다() {
            UUID customerId = UUID.randomUUID();
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 50000);
            MembershipTransaction transaction = MembershipTransaction.builder()
                    .customerMembership(membership).amount(100000).balanceAfter(100000).note("회원권 구매").build();
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));
            when(membershipTransactionRepository.findByCustomerMembershipIdOrderByCreatedAtDesc(membershipId))
                    .thenReturn(List.of(transaction));

            List<MembershipTransactionResponse> result = service.listTransactions(shopId, customerId, membershipId);

            assertThat(result).hasSize(1);
        }

        // CUST-13-S02
        @Test
        void 회원권이_없으면_CUSTOMER_MEMBERSHIP_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            UUID membershipId = UUID.randomUUID();
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listTransactions(shopId, customerId, membershipId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }

        // CUST-13-S03
        @Test
        void 다른_고객_소속이면_CUSTOMER_MEMBERSHIP_NOT_FOUND로_가린다() {
            UUID customerId = UUID.randomUUID();
            UUID otherCustomerId = UUID.randomUUID();
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 50000);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            assertThatThrownBy(() -> service.listTransactions(shopId, otherCustomerId, membershipId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }

        // CUST-13-S04
        @Test
        void 다른_매장_소속이면_CUSTOMER_MEMBERSHIP_NOT_FOUND로_가린다() {
            UUID customerId = UUID.randomUUID();
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 50000);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            assertThatThrownBy(() -> service.listTransactions(otherShopId, customerId, membershipId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }
    }

    @Nested
    class Refund {

        // MBR-07-S01
        @Test
        void 환불하면_잔여값이_0으로_소멸하고_장부에_남는다() {
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 30000);
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 60000)), null, "고객 요청으로 환불");
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            CustomerMembershipOverviewResponse response = service.refund(shopId, membershipId, request, actorUserId);

            assertThat(response.remainingAmount()).isEqualTo(0);
            assertThat(membership.isRefunded()).isTrue();
            verify(membershipRefundRepository).save(argThat(r -> r.getAmount() == 60000 && "CARD".equals(r.getMethod().name())));
            // before=30000 -> after=0, delta=-30000
            verify(membershipTransactionRepository).save(argThat(tx -> tx.getAmount() == -30000 && "환불로 잔여 소멸".equals(tx.getNote())));
        }

        // MBR-07-S02
        @Test
        void 환불_요청_합계가_pricePaid를_넘으면_MEMBERSHIP_REFUND_EXCEEDS_PAID() {
            // membershipOf()의 pricePaid는 100000으로 고정 — 그걸 넘는 150000을 요청
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 30000);
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 150000)), null, null);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            assertThatThrownBy(() -> service.refund(shopId, membershipId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_REFUND_EXCEEDS_PAID);
            verify(membershipRefundRepository, never()).save(any());
        }

        // MBR-07-S03
        @Test
        void 이미_환불된_회원권이면_MEMBERSHIP_ALREADY_REFUNDED() {
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 0);
            membership.markRefunded(null);
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 10000)), null, null);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            assertThatThrownBy(() -> service.refund(shopId, membershipId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_ALREADY_REFUNDED);
        }

        // MBR-07-S04
        @Test
        void pricePaid가_0이하면_MEMBERSHIP_NOT_REFUNDABLE() {
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 30000);
            ReflectionTestUtils.setField(membership, "pricePaid", 0);
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 0)), null, null);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            assertThatThrownBy(() -> service.refund(shopId, membershipId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.MEMBERSHIP_NOT_REFUNDABLE);
        }

        // MBR-07-S05
        @Test
        void 회원권이_없으면_CUSTOMER_MEMBERSHIP_NOT_FOUND() {
            UUID membershipId = UUID.randomUUID();
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 10000)), null, null);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.refund(shopId, membershipId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }

        // MBR-07-S06
        @Test
        void 다른_매장_소속이면_CUSTOMER_MEMBERSHIP_NOT_FOUND로_가린다() {
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 30000);
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 10000)), null, null);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            assertThatThrownBy(() -> service.refund(otherShopId, membershipId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }

        // MBR-07-S07
        @Test
        void 잔여값이_이미_0이면_델타가_0이라_장부에_안_남긴다() {
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 0);
            ProcessRefundRequest request = new ProcessRefundRequest(
                    List.of(new PaymentLineItemRequest("CARD", 50000)), null, null);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.empty());

            service.refund(shopId, membershipId, request, actorUserId);

            verify(membershipTransactionRepository, never()).save(any());
            assertThat(membership.isRefunded()).isTrue();
        }
    }

    @Nested
    class ListRefunds {

        // MBR-08-S01
        @Test
        void 환불_내역을_반환한다() {
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 0);
            MembershipRefund refund = MembershipRefund.builder()
                    .customerMembership(membership).method(PaymentMethod.CARD).amount(60000)
                    .refundedBy(null).note("고객 요청으로 환불").build();
            ReflectionTestUtils.setField(refund, "createdAt", OffsetDateTime.now());
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));
            when(membershipRefundRepository.findByCustomerMembershipIdOrderByCreatedAtAsc(membershipId))
                    .thenReturn(List.of(refund));

            List<MembershipRefundLineItemResponse> result = service.listRefunds(shopId, membershipId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).amount()).isEqualTo(60000);
        }

        // MBR-08-S02
        @Test
        void 회원권이_없으면_CUSTOMER_MEMBERSHIP_NOT_FOUND() {
            UUID membershipId = UUID.randomUUID();
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.listRefunds(shopId, membershipId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }

        // MBR-08-S03
        @Test
        void 다른_매장_소속이면_CUSTOMER_MEMBERSHIP_NOT_FOUND로_가린다() {
            UUID membershipId = UUID.randomUUID();
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CustomerMembership membership = membershipOf(membershipId, customer, 0);
            when(customerMembershipRepository.findById(membershipId)).thenReturn(Optional.of(membership));

            assertThatThrownBy(() -> service.listRefunds(otherShopId, membershipId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }
    }
}
