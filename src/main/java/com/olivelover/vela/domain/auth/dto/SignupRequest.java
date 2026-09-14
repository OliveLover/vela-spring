package com.olivelover.vela.domain.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignupRequest(

        @NotBlank(message = "이메일을 입력해주세요.")
        @Email(message = "이메일 형식이 올바르지 않습니다.")
        String email,

        @NotBlank(message = "비밀번호를 입력해주세요.")
        @Size(min = 8, message = "비밀번호는 8자 이상이어야 합니다.")
        String password,

        @NotBlank(message = "이름을 입력해주세요.")
        String name,

        String phone,

        @NotBlank(message = "매장 이름을 입력해주세요.")
        String shopName
        // shop_slug는 사용자 입력을 받지 않고 서버가 자동 생성 (AuthService 참고)
        // — 한국어 매장명을 영문 slug로 강제 변환시키는 UX 마찰을 피하기 위함.
        // 공개 매장 페이지가 생기면 그때 설정에서 원하는 사람만 커스텀하게 열어줄 것.
) {
}
