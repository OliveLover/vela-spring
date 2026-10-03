package com.olivelover.vela.domain.membership.service;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.membership.dto.CustomerMembershipOverviewResponse;
import com.olivelover.vela.domain.membership.dto.CustomerMembershipResponse;
import com.olivelover.vela.domain.membership.dto.MembershipTransactionResponse;
import com.olivelover.vela.domain.membership.dto.PurchaseMembershipRequest;
import com.olivelover.vela.domain.membership.dto.UpdateCustomerMembershipRequest;
import com.olivelover.vela.domain.membership.entity.CustomerMembership;
import com.olivelover.vela.domain.membership.entity.MembershipPlan;
import com.olivelover.vela.domain.membership.entity.MembershipTransaction;
import com.olivelover.vela.domain.membership.repository.CustomerMembershipRepository;
import com.olivelover.vela.domain.membership.repository.MembershipPlanRepository;
import com.olivelover.vela.domain.membership.repository.MembershipTransactionRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

// 회원권 "사용"(결제 모달에서 차감)은 아직 여기 없음 — 예약 결제 흐름(BookingService)에 크레딧처럼
// 붙일 다음 단계에서 추가 예정. 지금은 상품을 고객에게 판매(등록)하고 조회하는 것까지만.
@Component
@RequiredArgsConstructor
@Transactional
public class CustomerMembershipService {

    private final CustomerMembershipRepository customerMembershipRepository;
    private final MembershipTransactionRepository membershipTransactionRepository;
    private final CustomerRepository customerRepository;
    private final MembershipPlanRepository membershipPlanRepository;

    public CustomerMembershipResponse purchase(UUID shopId, UUID customerId, PurchaseMembershipRequest request) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        MembershipPlan plan = membershipPlanRepository.findById(request.planId())
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBERSHIP_PLAN_NOT_FOUND));
        if (plan.isDeleted() || !plan.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.MEMBERSHIP_PLAN_NOT_FOUND);
        }
        if (!plan.isActive()) {
            throw new BusinessException(ErrorCode.MEMBERSHIP_PLAN_INACTIVE);
        }

        int paidTotal = request.payments().stream().mapToInt(PaymentLineItemRequest::amount).sum();
        if (paidTotal != plan.getPrice()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT,
                    "결제 금액 합계(" + paidTotal + "원)가 상품 가격(" + plan.getPrice() + "원)과 달라요.");
        }

        OffsetDateTime expiresAt = plan.getValidDays() != null
                ? OffsetDateTime.now().plusDays(plan.getValidDays())
                : null;

        CustomerMembership membership = CustomerMembership.builder()
                .customer(customer)
                .plan(plan)
                .name(plan.getName())
                .type(plan.getType())
                .service(plan.getService())
                .totalAmount(plan.getGrantedAmount())
                .totalCount(plan.getGrantedCount())
                .pricePaid(plan.getPrice())
                .paymentMethod(resolveUniformMethod(request.payments()))
                .expiresAt(expiresAt)
                .build();
        customerMembershipRepository.save(membership);

        membershipTransactionRepository.save(MembershipTransaction.builder()
                .customerMembership(membership)
                .amount(membership.getRemainingValue())
                .balanceAfter(membership.getRemainingValue())
                .note("회원권 구매")
                .build());

        return CustomerMembershipResponse.from(membership);
    }

    @Transactional(readOnly = true)
    public List<CustomerMembershipResponse> listMemberships(UUID shopId, UUID customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND));
        if (!customer.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_NOT_FOUND);
        }

        return customerMembershipRepository.findByCustomerIdOrderByPurchasedAtDesc(customerId).stream()
                .map(CustomerMembershipResponse::from)
                .toList();
    }

    // 회원권 현황 페이지용 — 고객 하나가 아니라 매장 전체 회원권을 구매일 최신순으로 전부 보여줌
    @Transactional(readOnly = true)
    public List<CustomerMembershipOverviewResponse> listAllForShop(UUID shopId) {
        return customerMembershipRepository.findByCustomer_Shop_IdOrderByPurchasedAtDesc(shopId).stream()
                .map(CustomerMembershipOverviewResponse::from)
                .toList();
    }

    // 회원권 현황 페이지에서 유효기간만 조정 — 금액/횟수/구매정보 등은 스냅샷이라 안 건드림
    public CustomerMembershipOverviewResponse updateExpiry(UUID shopId, UUID membershipId, UpdateCustomerMembershipRequest request) {
        CustomerMembership membership = customerMembershipRepository.findById(membershipId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND));
        if (!membership.getCustomer().getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }

        membership.updateExpiresAt(request.expiresAt());
        return CustomerMembershipOverviewResponse.from(membership);
    }

    @Transactional(readOnly = true)
    public List<MembershipTransactionResponse> listTransactions(UUID shopId, UUID customerId, UUID membershipId) {
        CustomerMembership membership = customerMembershipRepository.findById(membershipId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND));
        if (!membership.getCustomer().getId().equals(customerId)
                || !membership.getCustomer().getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }

        return membershipTransactionRepository.findByCustomerMembershipIdOrderByCreatedAtDesc(membershipId).stream()
                .map(MembershipTransactionResponse::from)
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
}
