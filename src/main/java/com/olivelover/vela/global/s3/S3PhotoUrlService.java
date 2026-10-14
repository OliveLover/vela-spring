package com.olivelover.vela.global.s3;

import com.olivelover.vela.global.config.S3Properties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.time.Duration;

// S3에 비공개로 저장한 객체(시술 사진 등)를 조회용으로 임시 서명한 URL로 변환 — 공개 버킷이
// 아니라서 DB엔 객체 키만 저장하고, 조회할 때마다 이 서비스로 매번 새로 발급함(2026-10-13).
// 순수 로컬 HMAC 서명이라 AWS에 실제 네트워크 요청은 안 감 — 매 응답마다 여러 번 호출해도 저렴함
@Component
@RequiredArgsConstructor
public class S3PhotoUrlService {

    private static final Duration PRESIGN_EXPIRY = Duration.ofHours(1);

    private final S3Presigner s3Presigner;
    private final S3Properties s3Properties;

    public String presignGetUrl(String s3Key) {
        GetObjectRequest getRequest = GetObjectRequest.builder()
                .bucket(s3Properties.bucket())
                .key(s3Key)
                .build();
        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(PRESIGN_EXPIRY)
                .getObjectRequest(getRequest)
                .build();
        return s3Presigner.presignGetObject(presignRequest).url().toString();
    }
}
