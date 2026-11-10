package com.olivelover.vela.domain.notification.controller;

import com.olivelover.vela.domain.notification.dto.ShopActivityResponse;
import com.olivelover.vela.domain.notification.service.ShopActivityService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class ShopActivityController {

    private final ShopActivityService shopActivityService;

    // 브라우저 EventSource는 커스텀 헤더를 못 보내서 Authorization 헤더 대신 쿼리스트링으로
    // 토큰을 받음(JwtAuthenticationFilter가 그 fallback을 처리) — 이 엔드포인트만의 예외가 아니라
    // 필터 전체에 적용되는 fallback이지만, 실제로 쿼리 토큰을 쓰는 곳은 이 스트림 하나뿐
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public SseEmitter stream(@AuthenticationPrincipal CustomUserDetails principal) {
        return shopActivityService.subscribe(principal.getShopId());
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<ShopActivityResponse>>> list(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.success(shopActivityService.listRecent(principal.getShopId())));
    }
}
