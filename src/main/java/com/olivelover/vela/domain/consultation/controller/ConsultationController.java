package com.olivelover.vela.domain.consultation.controller;

import com.olivelover.vela.domain.consultation.dto.ConsultationResponse;
import com.olivelover.vela.domain.consultation.dto.CreateConsultationRequest;
import com.olivelover.vela.domain.consultation.dto.UpdateConsultationRequest;
import com.olivelover.vela.domain.consultation.service.ConsultationService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/consultations")
@RequiredArgsConstructor
public class ConsultationController {

    private final ConsultationService consultationService;

    @PostMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<ConsultationResponse>> create(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody CreateConsultationRequest request
    ) {
        ConsultationResponse response = consultationService.createConsultation(principal.getShopId(), request, principal.getShopUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<ConsultationResponse>>> list(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        List<ConsultationResponse> response = consultationService.listConsultations(principal.getShopId(), from, to);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PatchMapping("/{consultationId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<ConsultationResponse>> update(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID consultationId,
            @Valid @RequestBody UpdateConsultationRequest request
    ) {
        ConsultationResponse response = consultationService.updateConsultation(principal.getShopId(), consultationId, request, principal.getShopUserId());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{consultationId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID consultationId
    ) {
        consultationService.deleteConsultation(principal.getShopId(), consultationId);
        return ResponseEntity.ok(ApiResponse.success(null));
    }
}
