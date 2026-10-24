package com.olivelover.vela.domain.membership.controller;

import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.membership.dto.CustomerMembershipOverviewResponse;
import com.olivelover.vela.domain.membership.dto.MembershipRefundLineItemResponse;
import com.olivelover.vela.domain.membership.dto.UpdateCustomerMembershipRequest;
import com.olivelover.vela.domain.membership.service.CustomerMembershipService;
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

// 고객 상세가 아니라 매장 전체 회원권 현황을 한 번에 보는 용도 — 구매/조회 자체는
// CustomerController의 /customers/{id}/memberships에 그대로 있음
@RestController
@RequestMapping("/api/v1/memberships")
@RequiredArgsConstructor
public class CustomerMembershipController {

    private final CustomerMembershipService customerMembershipService;

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<CustomerMembershipOverviewResponse>>> listAll(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<CustomerMembershipOverviewResponse> response =
                customerMembershipService.listAllForShop(principal.getShopId());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PatchMapping("/{membershipId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<CustomerMembershipOverviewResponse>> adjust(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID membershipId,
            @Valid @RequestBody UpdateCustomerMembershipRequest request
    ) {
        CustomerMembershipOverviewResponse response =
                customerMembershipService.adjust(principal.getShopId(), membershipId, request, principal.getShopUserId());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    // 회원권 환불(2026-10-14) — 예약 환불과 같은 이유로 "돈 나가는 건 민감"해서 STAFF는 제외
    @PostMapping("/{membershipId}/refund")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<CustomerMembershipOverviewResponse>> refund(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID membershipId,
            @Valid @RequestBody ProcessRefundRequest request
    ) {
        CustomerMembershipOverviewResponse response =
                customerMembershipService.refund(principal.getShopId(), membershipId, request, principal.getShopUserId());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/{membershipId}/refunds")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<MembershipRefundLineItemResponse>>> listRefunds(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID membershipId
    ) {
        List<MembershipRefundLineItemResponse> response =
                customerMembershipService.listRefunds(principal.getShopId(), membershipId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
