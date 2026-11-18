package com.olivelover.vela.domain.dashboard.controller;

import com.olivelover.vela.domain.dashboard.dto.DashboardResponse;
import com.olivelover.vela.domain.dashboard.dto.StaffDashboardResponse;
import com.olivelover.vela.domain.dashboard.service.DashboardService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    // 매장 전체 매출/미수금 등 민감한 집계를 담고 있어 OWNER/MANAGER만 호출 가능 — STAFF는
    // 아래 /dashboard/staff(본인 몫만 담은 축소 버전)를 대신 씀
    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<DashboardResponse>> getDashboard(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(defaultValue = "day") String granularity,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.getDashboard(principal.getShopId(), granularity, date)));
    }

    @GetMapping("/staff")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<ApiResponse<StaffDashboardResponse>> getStaffDashboard(@AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.getStaffDashboard(principal.getShopId(), principal.getShopUserId())));
    }
}
