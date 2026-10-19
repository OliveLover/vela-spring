package com.olivelover.vela.domain.staff.controller;

import com.olivelover.vela.domain.staff.dto.CreateStaffRequest;
import com.olivelover.vela.domain.staff.dto.StaffResponse;
import com.olivelover.vela.domain.staff.dto.UpdateStaffRequest;
import com.olivelover.vela.domain.staff.service.StaffService;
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
@RequestMapping("/api/v1/staff")
@RequiredArgsConstructor
public class StaffController {

    private final StaffService staffService;

    @PostMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<StaffResponse>> create(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody CreateStaffRequest request
    ) {
        StaffResponse response = staffService.createStaff(principal.getShopId(), request, principal.getUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<List<StaffResponse>>> list(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<StaffResponse> response = staffService.listStaff(principal.getShopId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    // 예약 담당자 선택 드롭다운용 — 사장님(OWNER)도 포함된 전체 목록
    @GetMapping("/bookable")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<StaffResponse>>> listBookable(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<StaffResponse> response = staffService.listBookableStaff(principal.getShopId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PatchMapping("/{shopUserId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<StaffResponse>> update(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID shopUserId,
            @Valid @RequestBody UpdateStaffRequest request
    ) {
        StaffResponse response = staffService.updateStaff(principal.getShopId(), shopUserId, request, principal.getUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{shopUserId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID shopUserId
    ) {
        staffService.deleteStaff(principal.getShopId(), shopUserId);
        return ResponseEntity.noContent().build();
    }
}
