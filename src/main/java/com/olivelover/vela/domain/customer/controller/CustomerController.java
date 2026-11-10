package com.olivelover.vela.domain.customer.controller;

import com.olivelover.vela.domain.booking.dto.BookingResponse;
import com.olivelover.vela.domain.booking.service.BookingService;
import com.olivelover.vela.domain.customer.dto.AddCreditRequest;
import com.olivelover.vela.domain.customer.dto.BlacklistCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CreateCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CreditTransactionOverviewResponse;
import com.olivelover.vela.domain.customer.dto.CreditTransactionResponse;
import com.olivelover.vela.domain.customer.dto.CustomerResponse;
import com.olivelover.vela.domain.customer.dto.UpdateCustomerRequest;
import com.olivelover.vela.domain.customer.service.CustomerService;
import com.olivelover.vela.domain.membership.dto.CustomerMembershipResponse;
import com.olivelover.vela.domain.membership.dto.MembershipTransactionResponse;
import com.olivelover.vela.domain.membership.dto.PurchaseMembershipRequest;
import com.olivelover.vela.domain.membership.service.CustomerMembershipService;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionResponse;
import com.olivelover.vela.domain.subscription.dto.PurchaseSubscriptionRequest;
import com.olivelover.vela.domain.subscription.dto.SubscriptionTransactionResponse;
import com.olivelover.vela.domain.subscription.service.CustomerSubscriptionService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;
    private final CustomerMembershipService customerMembershipService;
    private final CustomerSubscriptionService customerSubscriptionService;
    private final BookingService bookingService;

    @PostMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<CustomerResponse>> create(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody CreateCustomerRequest request
    ) {
        CustomerResponse response = customerService.createCustomer(principal.getShopId(), request, principal.getShopUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<CustomerResponse>>> list(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<CustomerResponse> response = customerService.listCustomers(principal.getShopId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PatchMapping("/{customerId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<CustomerResponse>> update(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId,
            @Valid @RequestBody UpdateCustomerRequest request
    ) {
        CustomerResponse response = customerService.updateCustomer(principal.getShopId(), customerId, request, principal.getShopUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PatchMapping("/{customerId}/blacklist")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<CustomerResponse>> updateBlacklist(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId,
            @RequestBody BlacklistCustomerRequest request
    ) {
        CustomerResponse response = customerService.updateBlacklist(principal.getShopId(), customerId, request, principal.getShopUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @GetMapping("/{customerId}/credit-transactions")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<CreditTransactionResponse>>> listCreditTransactions(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId
    ) {
        List<CreditTransactionResponse> response = customerService.listCreditTransactions(principal.getShopId(), customerId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PostMapping("/{customerId}/credit")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<CustomerResponse>> addCredit(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId,
            @Valid @RequestBody AddCreditRequest request
    ) {
        CustomerResponse response = customerService.addCredit(principal.getShopId(), customerId, request, principal.getShopUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    // "수납 이력" 화면의 "선결제 충전" 행 노출용 — 고객 하나가 아니라 매장 전체 수동 충전 내역을
    // 한 번에 봄(2026-10-14)
    @GetMapping("/credit-topups")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<List<CreditTransactionOverviewResponse>>> listCreditTopUps(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<CreditTransactionOverviewResponse> response = customerService.listCreditTopUpsForShop(principal.getShopId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PostMapping("/{customerId}/memberships")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<CustomerMembershipResponse>> purchaseMembership(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId,
            @Valid @RequestBody PurchaseMembershipRequest request
    ) {
        CustomerMembershipResponse response =
                customerMembershipService.purchase(principal.getShopId(), customerId, request, principal.getShopUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @GetMapping("/{customerId}/memberships")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<CustomerMembershipResponse>>> listMemberships(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId
    ) {
        List<CustomerMembershipResponse> response =
                customerMembershipService.listMemberships(principal.getShopId(), customerId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @GetMapping("/{customerId}/memberships/{membershipId}/transactions")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<MembershipTransactionResponse>>> listMembershipTransactions(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId,
            @PathVariable UUID membershipId
    ) {
        List<MembershipTransactionResponse> response =
                customerMembershipService.listTransactions(principal.getShopId(), customerId, membershipId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PostMapping("/{customerId}/subscriptions")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<CustomerSubscriptionResponse>> purchaseSubscription(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId,
            @Valid @RequestBody PurchaseSubscriptionRequest request
    ) {
        CustomerSubscriptionResponse response =
                customerSubscriptionService.purchase(principal.getShopId(), customerId, request, principal.getShopUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @GetMapping("/{customerId}/subscriptions")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<CustomerSubscriptionResponse>>> listSubscriptions(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId
    ) {
        List<CustomerSubscriptionResponse> response =
                customerSubscriptionService.listSubscriptions(principal.getShopId(), customerId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @GetMapping("/{customerId}/subscriptions/{subscriptionId}/items/{itemId}/transactions")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<SubscriptionTransactionResponse>>> listSubscriptionItemTransactions(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId,
            @PathVariable UUID subscriptionId,
            @PathVariable UUID itemId
    ) {
        List<SubscriptionTransactionResponse> response =
                customerSubscriptionService.listItemTransactions(principal.getShopId(), customerId, subscriptionId, itemId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @GetMapping("/{customerId}/bookings")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<BookingResponse>>> listBookings(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId
    ) {
        List<BookingResponse> response = bookingService.listBookingsByCustomer(principal.getShopId(), customerId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @GetMapping("/{customerId}/payment-history")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<BookingResponse>>> listPaymentHistory(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId
    ) {
        List<BookingResponse> response = bookingService.listPaymentHistoryForCustomer(principal.getShopId(), customerId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{customerId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID customerId
    ) {
        customerService.deleteCustomer(principal.getShopId(), customerId);
        return ResponseEntity.noContent().build();
    }
}
