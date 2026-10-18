package com.olivelover.vela.domain.user.controller;

import com.olivelover.vela.domain.user.dto.AvatarPresetResponse;
import com.olivelover.vela.domain.user.dto.ChangePasswordRequest;
import com.olivelover.vela.domain.user.dto.SelectAvatarPresetRequest;
import com.olivelover.vela.domain.user.dto.UpdateUserMeRequest;
import com.olivelover.vela.domain.user.dto.UserMeResponse;
import com.olivelover.vela.domain.user.service.UserService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

// 헤더 "내 계정" 드롭다운의 마이페이지에서 씀 — 매장 설정(/shop/settings)과 별개로
// 로그인한 본인 정보(이름/연락처/비밀번호/프로필 사진)만 다룸
@RestController
@RequestMapping("/api/v1/users/me")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<UserMeResponse>> getMe(@AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.success(userService.getMe(principal.getUserId())));
    }

    @PatchMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<UserMeResponse>> updateMe(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody UpdateUserMeRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(userService.updateMe(principal.getUserId(), request)));
    }

    @PatchMapping("/password")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        userService.changePassword(principal.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.success());
    }

    @GetMapping("/avatar-presets")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<AvatarPresetResponse>>> listAvatarPresets() {
        return ResponseEntity.ok(ApiResponse.success(userService.listAvatarPresets()));
    }

    @PatchMapping("/avatar")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<UserMeResponse>> selectAvatarPreset(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody SelectAvatarPresetRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(userService.selectAvatarPreset(principal.getUserId(), request.key())));
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<UserMeResponse>> uploadAvatar(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestPart MultipartFile file
    ) {
        return ResponseEntity.ok(ApiResponse.success(userService.uploadAvatar(principal.getUserId(), file)));
    }
}
