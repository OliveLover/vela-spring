package com.olivelover.vela.domain.membership.service;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.repository.CustomerRepository;
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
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
import com.olivelover.vela.domain.membership.repository.CustomerMembershipRepository;
import com.olivelover.vela.domain.membership.repository.MembershipPlanRepository;
import com.olivelover.vela.domain.membership.repository.MembershipRefundRepository;
import com.olivelover.vela.domain.membership.repository.MembershipTransactionRepository;
import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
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
    private final MembershipRefundRepository membershipRefundRepository;
    private final CustomerRepository customerRepository;
    private final MembershipPlanRepository membershipPlanRepository;
    private final ShopUserRepository shopUserRepository;
    private final ShopActivityService shopActivityService;

    public CustomerMembershipResponse purchase(UUID shopId, UUID customerId, PurchaseMembershipRequest request, UUID actorShopUserId) {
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
                .checkoutId(request.checkoutId())
                .build();
        customerMembershipRepository.save(membership);

        membershipTransactionRepository.save(MembershipTransaction.builder()
                .customerMembership(membership)
                .amount(membership.getRemainingValue())
                .balanceAfter(membership.getRemainingValue())
                .note("회원권 구매")
                .build());

        shopActivityService.record(shopId, actorShopUserId,
                customer.getName() + "님에게 회원권 \"" + plan.getName() + "\"을 판매했어요",
                ShopActivityTargetType.CUSTOMER, customer.getId());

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

    // "회원권·구독 조정" 화면에서 유효기간 + 남은 금액/횟수를 직접 조정 — 이름/가격/충전량 등
    // 나머지 스냅샷 필드는 안 건드림. 남은 값이 바뀌면 다른 조정과 똑같이 membership_transactions에
    // 기록을 남겨서 장부에서 추적 가능하게 함
    public CustomerMembershipOverviewResponse adjust(UUID shopId, UUID membershipId, UpdateCustomerMembershipRequest request, UUID actorShopUserId) {
        CustomerMembership membership = customerMembershipRepository.findById(membershipId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND));
        if (!membership.getCustomer().getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }

        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);
        membership.updateExpiresAt(request.expiresAt());
        membership.markUpdatedBy(actor);

        if (request.remainingValue() != null) {
            int before = membership.getRemainingValue();
            membership.setRemainingValue(request.remainingValue());
            int delta = membership.getRemainingValue() - before;
            if (delta != 0) {
                membershipTransactionRepository.save(MembershipTransaction.builder()
                        .customerMembership(membership)
                        .amount(delta)
                        .balanceAfter(membership.getRemainingValue())
                        .note("직원 조정")
                        .build());
            }
        }

        return CustomerMembershipOverviewResponse.from(membership);
    }

    // 회원권 환불(2026-10-14) — 예약 환불(BookingService.refundBooking)과 같은 설계: 직원이 환불
    // 방법·금액을 직접 고르고(합계는 pricePaid를 못 넘음), 남은 금액/횟수는 환불로 전부 소멸(0)시켜
    // 다시 못 쓰게 막음. ProcessRefundRequest의 creditRefundAmount는 회원권엔 크레딧 개념이 없어
    // 무시(예약 환불 DTO를 그대로 재사용하기 위한 트레이드오프). 한 번 환불되면 재환불 불가(터미널)
    public CustomerMembershipOverviewResponse refund(UUID shopId, UUID membershipId, ProcessRefundRequest request, UUID actorShopUserId) {
        CustomerMembership membership = findOwnedMembership(shopId, membershipId);
        if (membership.isRefunded()) {
            throw new BusinessException(ErrorCode.MEMBERSHIP_ALREADY_REFUNDED);
        }
        if (membership.getPricePaid() <= 0) {
            throw new BusinessException(ErrorCode.MEMBERSHIP_NOT_REFUNDABLE);
        }

        List<PaymentLineItemRequest> requestedRefunds = request.refunds() != null ? request.refunds() : List.of();
        int totalRequestedRefund = requestedRefunds.stream().mapToInt(PaymentLineItemRequest::amount).sum();
        if (totalRequestedRefund > membership.getPricePaid()) {
            throw new BusinessException(ErrorCode.MEMBERSHIP_REFUND_EXCEEDS_PAID);
        }

        ShopUser actor = shopUserRepository.findById(actorShopUserId).orElse(null);
        for (PaymentLineItemRequest line : requestedRefunds) {
            membershipRefundRepository.save(MembershipRefund.builder()
                    .customerMembership(membership)
                    .method(toPaymentMethod(line.method()))
                    .amount(line.amount())
                    .refundedBy(actor)
                    .note(request.note())
                    .build());
        }

        int before = membership.getRemainingValue();
        membership.setRemainingValue(0);
        int delta = membership.getRemainingValue() - before;
        if (delta != 0) {
            membershipTransactionRepository.save(MembershipTransaction.builder()
                    .customerMembership(membership)
                    .amount(delta)
                    .balanceAfter(membership.getRemainingValue())
                    .note("환불로 잔여 소멸")
                    .build());
        }
        membership.markRefunded(actor);

        return CustomerMembershipOverviewResponse.from(membership);
    }

    @Transactional(readOnly = true)
    public List<MembershipRefundLineItemResponse> listRefunds(UUID shopId, UUID membershipId) {
        CustomerMembership membership = findOwnedMembership(shopId, membershipId);
        return membershipRefundRepository.findByCustomerMembershipIdOrderByCreatedAtAsc(membership.getId()).stream()
                .map(MembershipRefundLineItemResponse::from)
                .toList();
    }

    private CustomerMembership findOwnedMembership(UUID shopId, UUID membershipId) {
        CustomerMembership membership = customerMembershipRepository.findById(membershipId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND));
        if (!membership.getCustomer().getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.CUSTOMER_MEMBERSHIP_NOT_FOUND);
        }
        return membership;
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
