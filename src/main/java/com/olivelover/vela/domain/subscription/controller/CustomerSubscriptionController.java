package com.olivelover.vela.domain.subscription.controller;

import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionItemResponse;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionOverviewResponse;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionResponse;
import com.olivelover.vela.domain.subscription.dto.SubscriptionRefundLineItemResponse;
import com.olivelover.vela.domain.subscription.dto.UpdateCustomerSubscriptionItemRequest;
import com.olivelover.vela.domain.subscription.dto.UpdateCustomerSubscriptionRequest;
import com.olivelover.vela.domain.subscription.service.CustomerSubscriptionService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

// 고객 상세가 아니라 매장 전체 정기구독 현황을 한 번에 보는 용도 — 구매/조회 자체는
// CustomerController의 /customers/{id}/subscriptions에 그대로 있음
@RestController
@RequestMapping("/api/v1/subscriptions")
@RequiredArgsConstructor
public class CustomerSubscriptionController {

    private final CustomerSubscriptionService customerSubscriptionService;

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<CustomerSubscriptionOverviewResponse>>> listAll(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<CustomerSubscriptionOverviewResponse> response =
                customerSubscriptionService.listAllForShop(principal.getShopId());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PatchMapping("/{subscriptionId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<CustomerSubscriptionResponse>> updateExpiry(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID subscriptionId,
            @Valid @RequestBody UpdateCustomerSubscriptionRequest request
    ) {
        CustomerSubscriptionResponse response =
                customerSubscriptionService.updateExpiry(principal.getShopId(), subscriptionId, request, principal.getShopUserId());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PatchMapping("/items/{itemId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<CustomerSubscriptionItemResponse>> adjustItemRemaining(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID itemId,
            @Valid @RequestBody UpdateCustomerSubscriptionItemRequest request
    ) {
        CustomerSubscriptionItemResponse response =
                customerSubscriptionService.adjustItemRemaining(principal.getShopId(), itemId, request, principal.getShopUserId());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    // 구독 환불(2026-10-14) — 예약 환불과 같은 이유로 "돈 나가는 건 민감"해서 STAFF는 제외
    @PostMapping("/{subscriptionId}/refund")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<List<CustomerSubscriptionOverviewResponse>>> refund(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID subscriptionId,
            @Valid @RequestBody ProcessRefundRequest request
    ) {
        List<CustomerSubscriptionOverviewResponse> response =
                customerSubscriptionService.refund(principal.getShopId(), subscriptionId, request, principal.getShopUserId());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/{subscriptionId}/refunds")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<SubscriptionRefundLineItemResponse>>> listRefunds(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID subscriptionId
    ) {
        List<SubscriptionRefundLineItemResponse> response =
                customerSubscriptionService.listRefunds(principal.getShopId(), subscriptionId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
