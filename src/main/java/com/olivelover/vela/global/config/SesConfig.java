package com.olivelover.vela.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.providers.DefaultAwsRegionProviderChain;
import software.amazon.awssdk.services.ses.SesClient;

// S3Config와 동일한 패턴 — 자격증명/리전은 환경변수 기본 체인이 읽음
@Configuration
public class SesConfig {

    @Bean
    public SesClient sesClient() {
        return SesClient.builder()
                .credentialsProvider(DefaultCredentialsProvider.create())
                .region(new DefaultAwsRegionProviderChain().getRegion())
                .build();
    }
}
