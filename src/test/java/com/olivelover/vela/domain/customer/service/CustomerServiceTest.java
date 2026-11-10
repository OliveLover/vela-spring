package com.olivelover.vela.domain.customer.service;

import com.olivelover.vela.domain.customer.dto.AddCreditRequest;
import com.olivelover.vela.domain.customer.dto.BlacklistCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CreateCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CustomerResponse;
import com.olivelover.vela.domain.customer.dto.UpdateCustomerRequest;
import com.olivelover.vela.domain.customer.entity.CreditTransaction;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CreditTransactionRepository;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 13호 — CustomerService 8개 엔드포인트(목록/생성/수정/삭제/블랙리스트/
// 선결제 충전·조회/매장전체 충전내역). CreditTransactionResponse/CreditTransactionOverviewResponse
// 는 둘 다 BaseTimeEntity의 createdAt에 atZoneSameInstant를 호출하므로, 응답으로 변환되는
// CreditTransaction 픽스처는 createdAt을 reflection으로 세팅해야 NPE가 안 난다.
class CustomerServiceTest {

    @Mock private CustomerRepository customerRepository;
    @Mock private CreditTransactionRepository creditTransactionRepository;
    @Mock private ShopRepository shopRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private ShopActivityService shopActivityService;

    private CustomerService customerService;

    private UUID shopId;
    private UUID otherShopId;
    private UUID actorUserId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        customerService = new CustomerService(
                customerRepository, creditTransactionRepository, shopRepository, shopUserRepository, shopActivityService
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

    private CreditTransaction creditTransactionOf(Customer customer) {
        CreditTransaction transaction = CreditTransaction.builder()
                .customer(customer).booking(null).amount(10000).balanceAfter(10000)
                .note("선결제 충전").method(PaymentMethod.CARD).checkoutId(null)
                .build();
        ReflectionTestUtils.setField(transaction, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(transaction, "createdAt", OffsetDateTime.now());
        return transaction;
    }

    @Nested
    class ListCustomers {
        // CUST-01-S01
        @Test
        void 활성_고객만_반환한다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            when(customerRepository.findByShopIdAndIsActiveTrue(shopId)).thenReturn(List.of(customer));

            List<CustomerResponse> result = customerService.listCustomers(shopId);

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class CreateCustomer {
        // CUST-02-S01
        @Test
        void 고객을_생성한다() {
            CreateCustomerRequest request = new CreateCustomerRequest("새고객", "010-1111-2222", "메모", null, null);
            User actorUser = User.builder().email("staff@vela.test").password("x").name("직원").phone("010").role(Role.OWNER).build();
            ShopUser actor = ShopUser.builder().shop(shop).user(actorUser).role(Role.OWNER).build();
            when(customerRepository.existsByShopIdAndPhone(shopId, request.phone())).thenReturn(false);
            when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
            when(shopUserRepository.findById(actorUserId)).thenReturn(Optional.of(actor));

            CustomerResponse result = customerService.createCustomer(shopId, request, actorUserId);

            assertThat(result.name()).isEqualTo("새고객");
            verify(customerRepository).save(any());
        }

        // CUST-02-S02
        @Test
        void 전화번호가_중복되면_예외() {
            CreateCustomerRequest request = new CreateCustomerRequest("새고객", "010-1111-2222", null, null, null);
            when(customerRepository.existsByShopIdAndPhone(shopId, request.phone())).thenReturn(true);

            assertThatThrownBy(() -> customerService.createCustomer(shopId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_PHONE_DUPLICATED);
        }
    }

    @Nested
    class UpdateCustomer {
        // CUST-03-S01
        @Test
        void 고객_정보를_수정한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            UpdateCustomerRequest request = new UpdateCustomerRequest("변경된이름", "010-0000-0000", "메모", null, null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            CustomerResponse result = customerService.updateCustomer(shopId, customerId, request, actorUserId);

            assertThat(result.name()).isEqualTo("변경된이름");
        }

        // CUST-03-S02
        @Test
        void 전화번호_변경시_중복이면_예외() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            UpdateCustomerRequest request = new UpdateCustomerRequest("이름", "010-9999-9999", null, null, null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(customerRepository.existsByShopIdAndPhone(shopId, request.phone())).thenReturn(true);

            assertThatThrownBy(() -> customerService.updateCustomer(shopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_PHONE_DUPLICATED);
        }

        // CUST-03-S03
        @Test
        void 다른_매장_소속이면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            UpdateCustomerRequest request = new UpdateCustomerRequest("이름", "010-0000-0000", null, null, null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> customerService.updateCustomer(otherShopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }
    }

    @Nested
    class UpdateBlacklist {
        // CUST-05-S01
        @Test
        void 블랙리스트로_등록한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            BlacklistCustomerRequest request = new BlacklistCustomerRequest(true, "노쇼 반복");
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            CustomerResponse result = customerService.updateBlacklist(shopId, customerId, request, actorUserId);

            assertThat(result.isBlacklisted()).isTrue();
            assertThat(result.blacklistReason()).isEqualTo("노쇼 반복");
        }

        // CUST-05-S02
        @Test
        void 블랙리스트를_해제한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            customer.blacklist("사유", null);
            BlacklistCustomerRequest request = new BlacklistCustomerRequest(false, null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            CustomerResponse result = customerService.updateBlacklist(shopId, customerId, request, actorUserId);

            assertThat(result.isBlacklisted()).isFalse();
        }

        // CUST-05-S03
        @Test
        void 고객이_없으면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            BlacklistCustomerRequest request = new BlacklistCustomerRequest(true, "사유");
            when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> customerService.updateBlacklist(shopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }
    }

    @Nested
    class ListCreditTransactions {
        // CUST-06-S01
        @Test
        void 고객의_크레딧_거래내역을_반환한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            CreditTransaction transaction = creditTransactionOf(customer);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(creditTransactionRepository.findByCustomerIdOrderByCreatedAtDesc(customerId)).thenReturn(List.of(transaction));

            var result = customerService.listCreditTransactions(shopId, customerId);

            assertThat(result).hasSize(1);
        }

        // CUST-06-S02
        @Test
        void 다른_매장_소속이면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> customerService.listCreditTransactions(otherShopId, customerId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }
    }

    @Nested
    class AddCredit {
        // CUST-07-S01
        @Test
        void 선결제를_충전한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            AddCreditRequest request = new AddCreditRequest(
                    List.of(new PaymentLineItemRequest("CARD", 10000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            CustomerResponse result = customerService.addCredit(shopId, customerId, request, actorUserId);

            assertThat(result.creditAmount()).isEqualTo(10000);
            verify(creditTransactionRepository).save(any());
        }

        // CUST-07-S02
        @Test
        void 다른_매장_소속이면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            AddCreditRequest request = new AddCreditRequest(
                    List.of(new PaymentLineItemRequest("CARD", 10000)), null);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> customerService.addCredit(otherShopId, customerId, request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }
    }

    @Nested
    class ListCreditTopUpsForShop {
        // CUST-08-S01
        @Test
        void 매장의_선결제_충전내역을_반환한다() {
            Customer customer = customerOf(UUID.randomUUID(), shop);
            CreditTransaction transaction = creditTransactionOf(customer);
            when(creditTransactionRepository.findByCustomer_Shop_IdAndNoteOrderByCreatedAtDesc(shopId, "선결제 충전"))
                    .thenReturn(List.of(transaction));

            var result = customerService.listCreditTopUpsForShop(shopId);

            assertThat(result).hasSize(1);
        }
    }

    @Nested
    class DeleteCustomer {
        // CUST-04-S01
        @Test
        void 고객을_비활성화한다() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            customerService.deleteCustomer(shopId, customerId);

            assertThat(customer.isActive()).isFalse();
        }

        // CUST-04-S02
        @Test
        void 다른_매장_소속이면_CUSTOMER_NOT_FOUND() {
            UUID customerId = UUID.randomUUID();
            Customer customer = customerOf(customerId, shop);
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));

            assertThatThrownBy(() -> customerService.deleteCustomer(otherShopId, customerId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND);
        }
    }
}
