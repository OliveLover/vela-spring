package com.olivelover.vela.global.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// SES에서 발신자로 쓸 주소 — SES 콘솔에서 미리 도메인 또는 이 주소 자체를 인증해둬야 실제
// 발송이 됨(샌드박스 상태면 수신자 주소도 따로 인증해야 함). 자격증명은 S3와 동일하게 AWS SDK
// 기본 체인(환경변수)이 읽음
@Validated
@ConfigurationProperties(prefix = "aws.ses")
public record SesProperties(

        @NotBlank
        String fromAddress
) {
}
