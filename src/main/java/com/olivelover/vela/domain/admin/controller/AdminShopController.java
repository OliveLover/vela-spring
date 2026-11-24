package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.AdminShopResponse;
import com.olivelover.vela.domain.admin.dto.AdminShopStaffResponse;
import com.olivelover.vela.domain.admin.dto.PaginatedShopsResponse;
import com.olivelover.vela.domain.admin.dto.UpdateShopRequest;
import com.olivelover.vela.domain.admin.service.AdminShopService;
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
@RequestMapping("/api/v1/admin/shops")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminShopController {

    private final AdminShopService adminShopService;

    @GetMapping
    public ResponseEntity<ApiResponse<PaginatedShopsResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String name,
            @RequestParam(name = "is_active", required = false) Boolean isActive
    ) {
        return ResponseEntity.ok(ApiResponse.success(adminShopService.list(page, size, name, isActive)));
    }

    @PatchMapping("/{shopId}")
    public ResponseEntity<ApiResponse<AdminShopResponse>> update(
            @PathVariable UUID shopId,
            @Valid @RequestBody UpdateShopRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.success(adminShopService.update(shopId, request, principal.getShopUserId())));
    }

    @GetMapping("/{shopId}/staff")
    public ResponseEntity<ApiResponse<List<AdminShopStaffResponse>>> listStaff(@PathVariable UUID shopId) {
        return ResponseEntity.ok(ApiResponse.success(adminShopService.listStaff(shopId)));
    }
}
