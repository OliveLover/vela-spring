package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.TutorialResponse;
import com.olivelover.vela.domain.admin.dto.UpsertTutorialRequest;
import com.olivelover.vela.domain.admin.service.TutorialService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class TutorialController {

    private final TutorialService tutorialService;

    @GetMapping("/api/v1/tutorials")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF') or hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<TutorialResponse>> findByRoutePath(@RequestParam String routePath) {
        return tutorialService.findByRoutePath(routePath)
                .map(response -> ResponseEntity.ok(ApiResponse.success(response)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/api/v1/admin/tutorials")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<List<TutorialResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.success(tutorialService.list()));
    }

    @PutMapping("/api/v1/admin/tutorials")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<TutorialResponse>> upsert(
            @Valid @RequestBody UpsertTutorialRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.success(tutorialService.upsert(request, principal.getUserId())));
    }

    @DeleteMapping("/api/v1/admin/tutorials/{tutorialId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable UUID tutorialId) {
        tutorialService.delete(tutorialId);
        return ResponseEntity.noContent().build();
    }
}
