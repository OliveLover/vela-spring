package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.AdminUserResponse;
import com.olivelover.vela.domain.admin.dto.PaginatedUsersResponse;
import com.olivelover.vela.domain.admin.dto.UpdateUserRoleRequest;
import com.olivelover.vela.domain.admin.dto.UpdateUserStatusRequest;
import com.olivelover.vela.domain.admin.service.AdminUserService;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminUserController {

    private final AdminUserService adminUserService;

    @GetMapping
    public ResponseEntity<ApiResponse<PaginatedUsersResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Role role,
            @RequestParam(name = "is_active", required = false) Boolean isActive
    ) {
        return ResponseEntity.ok(ApiResponse.success(adminUserService.list(page, size, search, role, isActive)));
    }

    @PatchMapping("/{userId}/role")
    public ResponseEntity<ApiResponse<AdminUserResponse>> updateRole(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserRoleRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserService.updateRole(userId, request.role(), principal.getUserId())));
    }

    @PatchMapping("/{userId}/status")
    public ResponseEntity<ApiResponse<AdminUserResponse>> updateStatus(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserStatusRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                adminUserService.updateStatus(userId, request.isActive(), principal.getUserId())));
    }
}
