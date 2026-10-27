package com.olivelover.vela.domain.service.controller;

import com.olivelover.vela.domain.service.dto.CreateServiceRequest;
import com.olivelover.vela.domain.service.dto.ServiceResponse;
import com.olivelover.vela.domain.service.dto.UpdateServiceRequest;
import com.olivelover.vela.domain.service.service.ServiceService;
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
@RequestMapping("/api/v1/services")
@RequiredArgsConstructor
public class ServiceController {

    private final ServiceService serviceService;

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<ServiceResponse>>> list(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<ServiceResponse> response = serviceService.listServices(principal.getShopId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PostMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<ServiceResponse>> create(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody CreateServiceRequest request
    ) {
        ServiceResponse response = serviceService.createService(principal.getShopId(), request, principal.getShopUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @PatchMapping("/{serviceId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<ServiceResponse>> update(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID serviceId,
            @Valid @RequestBody UpdateServiceRequest request
    ) {
        ServiceResponse response = serviceService.updateService(principal.getShopId(), serviceId, request, principal.getShopUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{serviceId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID serviceId
    ) {
        serviceService.deleteService(principal.getShopId(), serviceId);
        return ResponseEntity.noContent().build();
    }
}
