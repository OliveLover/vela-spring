package com.olivelover.vela.global.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// 이메일 인증/비밀번호 재설정 링크를 만들 때 쓰는 프론트엔드 주소 — 환경별로 다름(로컬은
// localhost:5173, 운영은 실제 도메인)이라 application-dev.yaml/환경변수로 갈림
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(

        @NotBlank
        String frontendBaseUrl
) {
}
