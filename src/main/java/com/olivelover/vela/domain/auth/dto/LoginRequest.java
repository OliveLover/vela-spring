package com.olivelover.vela.domain.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record LoginRequest(

        @NotBlank(message = "이메일을 입력해주세요.")
        String email,

        @NotBlank(message = "비밀번호를 입력해주세요.")
        String password,

        // 사장님 탭/직원 탭 중 어느 쪽에서 보낸 요청인지 프론트가 명시적으로 알려줌 — 2026-10-25
        // 수정: 예전엔 shopSlug가 비어있는지만 보고 분기했는데, 그러면 "직원 탭인데 매장코드를
        // 안 적은 요청"도 그냥 사장님 로그인으로 처리돼버림(프론트 검증만 믿고 백엔드는 구분할
        // 방법이 없었음). asStaff를 필수로 받아서 백엔드가 직접 판단하게 바꿈
        @NotNull(message = "로그인 방식을 선택해주세요.")
        Boolean asStaff,

        // 직원(asStaff=true) 로그인에만 필요 — 매장 코드(Shop.slug). asStaff=false면 무시됨
        String shopSlug
) {
}
