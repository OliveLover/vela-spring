package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.ChangelogEntryResponse;
import com.olivelover.vela.domain.admin.dto.CreateChangelogEntryRequest;
import com.olivelover.vela.domain.admin.dto.UpdateChangelogEntryRequest;
import com.olivelover.vela.domain.admin.dto.UploadChangelogImageResponse;
import com.olivelover.vela.domain.admin.service.ChangelogService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class ChangelogController {

    private final ChangelogService changelogService;

    @GetMapping("/api/v1/changelog")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF') or hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<List<ChangelogEntryResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.success(changelogService.list()));
    }

    @PostMapping("/api/v1/changelog/seen")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF') or hasRole('SUPER_ADMIN')")
    public ResponseEntity<Void> markSeen(@AuthenticationPrincipal CustomUserDetails principal) {
        changelogService.markSeen(principal.getUserId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/admin/changelog")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<ChangelogEntryResponse>> create(
            @Valid @RequestBody CreateChangelogEntryRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        ChangelogEntryResponse response = changelogService.create(request, principal.getUserId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @PutMapping("/api/v1/admin/changelog/{entryId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<ChangelogEntryResponse>> update(
            @PathVariable UUID entryId,
            @Valid @RequestBody UpdateChangelogEntryRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(changelogService.update(entryId, request)));
    }

    @DeleteMapping("/api/v1/admin/changelog/{entryId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable UUID entryId) {
        changelogService.delete(entryId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/api/v1/admin/changelog/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<UploadChangelogImageResponse>> uploadImage(@RequestPart MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(changelogService.uploadImage(file)));
    }

    // 리치 텍스트 본문에 박힌 <img>가 직접 호출하는 공개 엔드포인트 — presigned URL을 그때그때
    // 새로 발급해 302로 리다이렉트만 해줌(2026-11-22)
    @GetMapping("/api/v1/changelog/images/{filename}")
    public ResponseEntity<Void> redirectToImage(@PathVariable String filename) {
        String presignedUrl = changelogService.presignImageUrl(filename);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, URI.create(presignedUrl).toString())
                .build();
    }
}
