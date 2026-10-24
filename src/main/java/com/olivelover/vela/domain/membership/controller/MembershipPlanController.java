package com.olivelover.vela.domain.membership.controller;

import com.olivelover.vela.domain.membership.dto.CreateMembershipPlanRequest;
import com.olivelover.vela.domain.membership.dto.MembershipPlanResponse;
import com.olivelover.vela.domain.membership.dto.UpdateMembershipPlanRequest;
import com.olivelover.vela.domain.membership.service.MembershipPlanService;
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
@RequestMapping("/api/v1/membership-plans")
@RequiredArgsConstructor
public class MembershipPlanController {

    private final MembershipPlanService membershipPlanService;

    @PostMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<MembershipPlanResponse>> create(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody CreateMembershipPlanRequest request
    ) {
        MembershipPlanResponse response = membershipPlanService.createPlan(principal.getShopId(), request, principal.getShopUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<MembershipPlanResponse>>> list(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<MembershipPlanResponse> response = membershipPlanService.listPlans(principal.getShopId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PatchMapping("/{planId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<MembershipPlanResponse>> update(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID planId,
            @Valid @RequestBody UpdateMembershipPlanRequest request
    ) {
        MembershipPlanResponse response = membershipPlanService.updatePlan(principal.getShopId(), planId, request, principal.getShopUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{planId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID planId
    ) {
        membershipPlanService.deletePlan(principal.getShopId(), planId);
        return ResponseEntity.noContent().build();
    }
}
