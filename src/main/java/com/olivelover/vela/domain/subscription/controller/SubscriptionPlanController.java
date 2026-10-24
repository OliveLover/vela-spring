package com.olivelover.vela.domain.subscription.controller;

import com.olivelover.vela.domain.subscription.dto.CreateSubscriptionPlanRequest;
import com.olivelover.vela.domain.subscription.dto.SubscriptionPlanResponse;
import com.olivelover.vela.domain.subscription.dto.UpdateSubscriptionPlanRequest;
import com.olivelover.vela.domain.subscription.service.SubscriptionPlanService;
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
@RequestMapping("/api/v1/subscription-plans")
@RequiredArgsConstructor
public class SubscriptionPlanController {

    private final SubscriptionPlanService subscriptionPlanService;

    @PostMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<SubscriptionPlanResponse>> create(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody CreateSubscriptionPlanRequest request
    ) {
        SubscriptionPlanResponse response = subscriptionPlanService.createPlan(principal.getShopId(), request, principal.getShopUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<SubscriptionPlanResponse>>> list(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<SubscriptionPlanResponse> response = subscriptionPlanService.listPlans(principal.getShopId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PatchMapping("/{planId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<SubscriptionPlanResponse>> update(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID planId,
            @Valid @RequestBody UpdateSubscriptionPlanRequest request
    ) {
        SubscriptionPlanResponse response = subscriptionPlanService.updatePlan(principal.getShopId(), planId, request, principal.getShopUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{planId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID planId
    ) {
        subscriptionPlanService.deletePlan(principal.getShopId(), planId);
        return ResponseEntity.noContent().build();
    }
}
