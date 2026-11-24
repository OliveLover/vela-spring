package com.olivelover.vela.domain.plan.controller;

import com.olivelover.vela.domain.plan.dto.PaginatedPlansResponse;
import com.olivelover.vela.domain.plan.dto.PlanResponse;
import com.olivelover.vela.domain.plan.dto.PlanShopResponse;
import com.olivelover.vela.domain.plan.dto.UpsertPlanRequest;
import com.olivelover.vela.domain.plan.service.AdminPlanService;
import com.olivelover.vela.global.common.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/plans")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminPlanController {

    private final AdminPlanService adminPlanService;

    @GetMapping
    public ResponseEntity<ApiResponse<PaginatedPlansResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String name,
            @RequestParam(name = "is_active", required = false) Boolean isActive
    ) {
        return ResponseEntity.ok(ApiResponse.success(adminPlanService.list(page, size, name, isActive)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<PlanResponse>> create(@Valid @RequestBody UpsertPlanRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(adminPlanService.create(request)));
    }

    @PatchMapping("/{planId}")
    public ResponseEntity<ApiResponse<PlanResponse>> update(
            @PathVariable UUID planId,
            @Valid @RequestBody UpsertPlanRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(adminPlanService.update(planId, request)));
    }

    @DeleteMapping("/{planId}")
    public ResponseEntity<Void> delete(@PathVariable UUID planId) {
        adminPlanService.delete(planId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{planId}/shops")
    public ResponseEntity<ApiResponse<List<PlanShopResponse>>> listSubscribingShops(@PathVariable UUID planId) {
        return ResponseEntity.ok(ApiResponse.success(adminPlanService.listSubscribingShops(planId)));
    }
}
