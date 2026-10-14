package com.olivelover.vela.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.providers.DefaultAwsRegionProviderChain;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

// 자격증명/리전은 전부 환경변수(AWS_ACCESS_KEY_ID/AWS_SECRET_ACCESS_KEY/AWS_REGION)에서 SDK
// 기본 체인이 자동으로 읽음 — 코드/설정 파일 어디에도 키를 안 둠(2026-10-13)
@Configuration
public class S3Config {

    @Bean
    public S3Client s3Client() {
        return S3Client.builder()
                .credentialsProvider(DefaultCredentialsProvider.create())
                .region(new DefaultAwsRegionProviderChain().getRegion())
                .build();
    }

    // 시술 사진처럼 비공개로 저장한 S3 객체를 조회용 임시 URL로 서명해서 내려줄 때 씀
    // (S3PhotoUrlService 참고) — software.amazon.awssdk:s3 안에 이미 포함돼 있어서 별도
    // Gradle 의존성 추가 없이 바로 씀
    @Bean
    public S3Presigner s3Presigner() {
        return S3Presigner.builder()
                .credentialsProvider(DefaultCredentialsProvider.create())
                .region(new DefaultAwsRegionProviderChain().getRegion())
                .build();
    }
}
