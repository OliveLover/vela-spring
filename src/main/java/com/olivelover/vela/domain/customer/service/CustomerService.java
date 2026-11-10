package com.olivelover.vela.domain.customer.service;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.customer.dto.AddCreditRequest;
import com.olivelover.vela.domain.customer.dto.BlacklistCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CreateCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CreditTransactionOverviewResponse;
import com.olivelover.vela.domain.customer.dto.CreditTransactionResponse;
import com.olivelover.vela.domain.customer.dto.CustomerResponse;
import com.olivelover.vela.domain.customer.dto.UpdateCustomerRequest;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.entity.CreditTransaction;
import com.olivelover.vela.domain.customer.repository.CreditTransactionRepository;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final CreditTransactionRepository creditTransactionRepository;
    private final ShopRepository shopRepository;
    private final ShopUserRepository shopUserRepository;
    private final ShopActivityService shopActivityService;

    public CustomerResponse createCustomer(UUID shopId, CreateCustomerRequest request, UUID actorShopUserId) {
        if (customerRepository.existsByShopIdAndPhone(shopId, request.phone())) {
            throw new BusinessException(ErrorCode.CUSTOMER_PHONE_DUPLICATED);
        }

        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);

        Customer customer = Customer.builder()
                .shop(shop)
                .name(request.name())
                .phone(request.phone())
                .memo(request.memo())
                .birthDate(request.birthDate())
                .gender(request.gender())
                .createdBy(actor)
                .build();
        customerRepository.save(customer);

        return CustomerResponse.from(customer);
    }

    @Transactional(readOnly = true)
    public List<CustomerResponse> listCustomers(UUID shopId) {
        return customerRepository.findByShopIdAndIsActiveTrue(shopId).stream()
                .map(CustomerResponse::from)
                .toList();
    }

    public CustomerResponse updateCustomer(UUID shopId, UUID customerId, UpdateCustomerRequest request, UUID actorShopUserId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));

        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        boolean phoneChanged = !customer.getPhone().equals(request.phone());
        if (phoneChanged && customerRepository.existsByShopIdAndPhone(shopId, request.phone())) {
            throw new BusinessException(ErrorCode.CUSTOMER_PHONE_DUPLICATED);
        }

        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);
        customer.updateProfile(request.name(), request.phone(), request.memo(), request.birthDate(), request.gender(), actor);

        return CustomerResponse.from(customer);
    }

    public CustomerResponse updateBlacklist(UUID shopId, UUID customerId, BlacklistCustomerRequest request, UUID actorShopUserId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));

        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);
        if (request.isBlacklisted()) {
            customer.blacklist(request.reason(), actor);
        } else {
            customer.unblacklist(actor);
        }

        return CustomerResponse.from(customer);
    }

    @Transactional(readOnly = true)
    public List<CreditTransactionResponse> listCreditTransactions(UUID shopId, UUID customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));

        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        return creditTransactionRepository.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .map(CreditTransactionResponse::from)
                .toList();
    }

    // 수납 화면에서 예약과 무관하게 "지금 N원 선결제 충전" 처리 — 잔액에 더하고 장부에 남김.
    // 여러 결제수단으로 나눠 냈으면(카드+현금 등) 충전 금액은 그 합계, 장부의 method는 전부 같은
    // 수단일 때만 채우고 섞여 있으면 null(장부 한 줄로는 분할 결제수단을 다 못 담으므로)
    public CustomerResponse addCredit(UUID shopId, UUID customerId, AddCreditRequest request, UUID actorShopUserId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));

        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        int totalAmount = request.payments().stream().mapToInt(PaymentLineItemRequest::amount).sum();
        PaymentMethod method = resolveUniformMethod(request.payments());

        customer.adjustCredit(totalAmount);

        creditTransactionRepository.save(CreditTransaction.builder()
                .customer(customer)
                .amount(totalAmount)
                .balanceAfter(customer.getCreditAmount())
                .note("선결제 충전")
                .method(method)
                .checkoutId(request.checkoutId())
                .build());

        shopActivityService.record(shopId, actorShopUserId,
                customer.getName() + "님에게 선결제 " + totalAmount + "원을 충전했어요",
                ShopActivityTargetType.CUSTOMER, customer.getId());

        return CustomerResponse.from(customer);
    }

    // "수납 이력" 화면의 "선결제 충전" 행 노출용(2026-10-14) — 수동 충전만(note 문자열로 구분)
    // 매장 전체로 봄. 예약 결제로 자동 생성되는 크레딧 조정(초과분 적립/회수 등)은 note가 달라서 제외됨
    @Transactional(readOnly = true)
    public List<CreditTransactionOverviewResponse> listCreditTopUpsForShop(UUID shopId) {
        return creditTransactionRepository.findByCustomer_Shop_IdAndNoteOrderByCreatedAtDesc(shopId, "선결제 충전").stream()
                .map(CreditTransactionOverviewResponse::from)
                .toList();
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

    public void deleteCustomer(UUID shopId, UUID customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));

        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        customer.deactivate();
    }
}
