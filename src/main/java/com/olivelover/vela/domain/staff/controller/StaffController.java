package com.olivelover.vela.domain.staff.controller;

import com.olivelover.vela.domain.staff.dto.ChangeStaffPasswordRequest;
import com.olivelover.vela.domain.staff.dto.CreateStaffRequest;
import com.olivelover.vela.domain.staff.dto.StaffEmailCheckResponse;
import com.olivelover.vela.domain.staff.dto.StaffMeResponse;
import com.olivelover.vela.domain.staff.dto.StaffResponse;
import com.olivelover.vela.domain.staff.dto.UpdateStaffMeRequest;
import com.olivelover.vela.domain.staff.dto.UpdateStaffRequest;
import com.olivelover.vela.domain.staff.service.StaffService;
import com.olivelover.vela.domain.user.dto.AvatarPresetResponse;
import com.olivelover.vela.domain.user.dto.SelectAvatarPresetRequest;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/staff")
@RequiredArgsConstructor
public class StaffController {

    private final StaffService staffService;

    // 직원 자기 정보(/staff/me) — MANAGER/STAFF 세션엔 User가 없어서 /users/me를 못 씀
    // (2026-10-24, User/ShopUser 완전 분리 — /users/me는 OWNER 전용으로 좁힘)
    @GetMapping("/me")
    @PreAuthorize("hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<StaffMeResponse>> getMe(@AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.success(staffService.getMe(principal.getShopUserId())));
    }

    @PatchMapping("/me")
    @PreAuthorize("hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<StaffMeResponse>> updateMe(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody UpdateStaffMeRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(staffService.updateMe(principal.getShopUserId(), request)));
    }

    @PatchMapping("/me/password")
    @PreAuthorize("hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<Void>> changeMyPassword(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody ChangeStaffPasswordRequest request
    ) {
        staffService.changeMyPassword(principal.getShopUserId(), request);
        return ResponseEntity.ok(ApiResponse.success());
    }

    // 프로필 사진은 본인만 바꿀 수 있음 — User의 /users/me/avatar-presets와 같은 공유 자산
    // (S3 profile-image/default/...)을 보여줌
    @GetMapping("/me/avatar-presets")
    @PreAuthorize("hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<AvatarPresetResponse>>> listAvatarPresets() {
        return ResponseEntity.ok(ApiResponse.success(staffService.listAvatarPresets()));
    }

    @PatchMapping("/me/avatar")
    @PreAuthorize("hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<StaffMeResponse>> selectAvatarPreset(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody SelectAvatarPresetRequest request
    ) {
        StaffMeResponse response = staffService.selectAvatarPreset(principal.getShopUserId(), request.key());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<StaffMeResponse>> uploadAvatar(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestPart MultipartFile file
    ) {
        StaffMeResponse response = staffService.uploadAvatar(principal.getShopUserId(), file);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/check-email")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<StaffEmailCheckResponse>> checkEmail(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam String email
    ) {
        StaffEmailCheckResponse response = staffService.checkEmail(principal.getShopId(), email);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PostMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<StaffResponse>> create(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody CreateStaffRequest request
    ) {
        StaffResponse response = staffService.createStaff(principal.getShopId(), request, principal.getShopUserId());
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
        StaffResponse response = staffService.updateStaff(principal.getShopId(), shopUserId, request, principal.getShopUserId());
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

    // 직원은 비밀번호를 스스로 재설정할 방법이 없어서, 사장님/매니저가 대신 그 직원 이메일로
    // 재설정 링크를 보내줌
    @PostMapping("/{shopUserId}/reset-password")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<StaffResponse>> resetStaffPassword(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID shopUserId
    ) {
        StaffResponse response = staffService.resetStaffPassword(principal.getShopId(), shopUserId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
