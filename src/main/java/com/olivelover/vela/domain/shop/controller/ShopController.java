package com.olivelover.vela.domain.shop.controller;

import com.olivelover.vela.domain.shop.dto.ShopSettingsResponse;
import com.olivelover.vela.domain.shop.dto.UpdateShopBusinessInfoRequest;
import com.olivelover.vela.domain.shop.dto.UpdateShopInfoRequest;
import com.olivelover.vela.domain.shop.service.ShopService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

// 매장 설정 화면 — 조회는 전체 역할, 수정/문서 업로드는 OWNER만
@RestController
@RequestMapping("/api/v1/shop/settings")
@RequiredArgsConstructor
public class ShopController {

    private final ShopService shopService;

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<ShopSettingsResponse>> getSettings(@AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.success(shopService.getSettings(principal.getShopId())));
    }

    @PatchMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<ApiResponse<ShopSettingsResponse>> updateInfo(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody UpdateShopInfoRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(shopService.updateInfo(principal.getShopId(), request)));
    }

    @PatchMapping("/business")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<ApiResponse<ShopSettingsResponse>> updateBusinessInfo(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody UpdateShopBusinessInfoRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(shopService.updateBusinessInfo(principal.getShopId(), request)));
    }

    @PostMapping(value = "/business-document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<ApiResponse<ShopSettingsResponse>> uploadBusinessDocument(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestPart MultipartFile file
    ) {
        return ResponseEntity.ok(ApiResponse.success(shopService.uploadBusinessDocument(principal.getShopId(), file)));
    }

    @DeleteMapping("/business-document")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<ApiResponse<ShopSettingsResponse>> deleteBusinessDocument(@AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.success(shopService.deleteBusinessDocument(principal.getShopId())));
    }
}
