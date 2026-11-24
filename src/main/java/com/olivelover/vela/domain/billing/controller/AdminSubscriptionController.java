package com.olivelover.vela.domain.billing.controller;

import com.olivelover.vela.domain.billing.dto.PaginatedSubscriptionsResponse;
import com.olivelover.vela.domain.billing.dto.SubscriptionHistoryResponse;
import com.olivelover.vela.domain.billing.dto.SubscriptionResponse;
import com.olivelover.vela.domain.billing.dto.UpdateSubscriptionRequest;
import com.olivelover.vela.domain.billing.service.AdminSubscriptionService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/subscriptions")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminSubscriptionController {

    private final AdminSubscriptionService adminSubscriptionService;

    @GetMapping
    public ResponseEntity<ApiResponse<PaginatedSubscriptionsResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "16") int size,
            @RequestParam(name = "shop_name", required = false) String shopName,
            @RequestParam(required = false) String status
    ) {
        return ResponseEntity.ok(ApiResponse.success(adminSubscriptionService.list(page, size, shopName, status)));
    }

    @GetMapping("/{subscriptionId}/histories")
    public ResponseEntity<ApiResponse<List<SubscriptionHistoryResponse>>> listHistories(@PathVariable UUID subscriptionId) {
        return ResponseEntity.ok(ApiResponse.success(adminSubscriptionService.listHistories(subscriptionId)));
    }

    @PatchMapping("/{subscriptionId}")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> update(
            @PathVariable UUID subscriptionId,
            @Valid @RequestBody UpdateSubscriptionRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                adminSubscriptionService.update(subscriptionId, request, principal.getShopUserId())));
    }
}
