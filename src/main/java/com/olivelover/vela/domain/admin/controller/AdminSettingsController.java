package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.MaintenanceStatusResponse;
import com.olivelover.vela.domain.admin.dto.UpdateMaintenanceRequest;
import com.olivelover.vela.domain.admin.service.AdminSettingsService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AdminSettingsController {

    private final AdminSettingsService adminSettingsService;

    // 로그인 화면에서도 점검 중인지 봐야 해서 공개 — 민감정보 없음(on/off + 안내문구만)
    @GetMapping("/api/v1/settings/maintenance")
    public ResponseEntity<ApiResponse<MaintenanceStatusResponse>> getMaintenanceStatus() {
        return ResponseEntity.ok(ApiResponse.success(adminSettingsService.getMaintenanceStatus()));
    }

    @PutMapping("/api/v1/admin/settings/maintenance")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<MaintenanceStatusResponse>> updateMaintenanceStatus(
            @Valid @RequestBody UpdateMaintenanceRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        MaintenanceStatusResponse response = adminSettingsService.updateMaintenanceStatus(request, principal.getUserId());
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
