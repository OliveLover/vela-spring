package com.olivelover.vela.domain.auth.dto;

import com.olivelover.vela.domain.user.entity.Role;

import java.util.UUID;

// 이메일 인증 전엔 로그인을 막기로 해서(2026-11-09), 가입 직후에도 토큰을 발급하지 않음 —
// 프론트는 이 응답을 받으면 "인증 메일을 보냈어요" 안내만 보여주고 로그인 화면으로 보냄
public record SignupResponse(
        UUID shopUserId,
        UUID userId,
        String email,
        String name,
        Role role,
        UUID shopId
) {
}
