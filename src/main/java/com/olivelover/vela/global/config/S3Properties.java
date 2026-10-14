package com.olivelover.vela.global.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// 자격증명(액세스 키)은 여기 안 둠 — AWS SDK 기본 체인(환경변수 AWS_ACCESS_KEY_ID/
// AWS_SECRET_ACCESS_KEY/AWS_REGION)이 자동으로 읽음(S3Config 참고). 버킷 이름만 비밀이 아니라
// 설정으로 둠
@Validated
@ConfigurationProperties(prefix = "aws.s3")
public record S3Properties(

        @NotBlank
        String bucket
) {
}
