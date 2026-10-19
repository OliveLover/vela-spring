package com.olivelover.vela.domain.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(

        @NotBlank(message = "이메일을 입력해주세요.")
        String email,

        @NotBlank(message = "비밀번호를 입력해주세요.")
        String password,

        // 직원(OWNER가 아닌 계정) 로그인에만 필요 — 매장 코드(Shop.slug) 일치 확인용 추가 인증 요소.
        // OWNER는 안 보내도 됨(무시됨)
        String shopSlug
) {
}
