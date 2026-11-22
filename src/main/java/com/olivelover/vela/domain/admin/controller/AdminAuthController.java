package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.AdminLoginRequest;
import com.olivelover.vela.domain.admin.service.AdminAuthService;
import com.olivelover.vela.domain.auth.dto.LoginResponse;
import com.olivelover.vela.global.common.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody AdminLoginRequest request) {
        LoginResponse response = adminAuthService.login(request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
