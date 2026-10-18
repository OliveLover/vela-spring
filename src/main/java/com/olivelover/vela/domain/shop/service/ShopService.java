package com.olivelover.vela.domain.shop.service;

import com.olivelover.vela.domain.shop.dto.ShopSettingsResponse;
import com.olivelover.vela.domain.shop.dto.UpdateShopBusinessInfoRequest;
import com.olivelover.vela.domain.shop.dto.UpdateShopInfoRequest;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.global.config.S3Properties;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 매장 설정 화면(2026-10-18 신규 구현, 그동안 프론트만 있고 백엔드가 없던 상태였음) — 기본 정보
// (매장명/전화번호/주소)와 사업자 정보(사업자등록번호/대표자명/사업장주소/사업자등록증 파일)를
// 각각 독립된 섹션으로 다룸. User(내 정보)와 별개로 Shop 자체의 정보
@Service
@RequiredArgsConstructor
@Transactional
public class ShopService {

    private static final Set<String> ALLOWED_DOCUMENT_TYPES = Set.of("image/jpeg", "image/png", "application/pdf");
    private static final Map<String, String> EXTENSION_BY_CONTENT_TYPE = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "application/pdf", "pdf"
    );

    private final ShopRepository shopRepository;
    private final S3Client s3Client;
    private final S3Properties s3Properties;
    private final S3PhotoUrlService s3PhotoUrlService;

    @Transactional(readOnly = true)
    public ShopSettingsResponse getSettings(UUID shopId) {
        return toResponse(findShop(shopId));
    }

    public ShopSettingsResponse updateInfo(UUID shopId, UpdateShopInfoRequest request) {
        Shop shop = findShop(shopId);
        shop.updateInfo(request.name(), request.phone(), request.address());
        return toResponse(shop);
    }

    public ShopSettingsResponse updateBusinessInfo(UUID shopId, UpdateShopBusinessInfoRequest request) {
        Shop shop = findShop(shopId);
        shop.updateBusinessInfo(request.businessRegistrationNumber(), request.businessOwnerName(), request.businessAddress());
        return toResponse(shop);
    }

    public ShopSettingsResponse uploadBusinessDocument(UUID shopId, MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_DOCUMENT_TYPES.contains(contentType)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "jpg, png, pdf 형식의 파일만 업로드할 수 있어요.");
        }

        Shop shop = findShop(shopId);
        deleteExistingDocument(shop);

        String s3Key = "business-documents/%s/%s.%s".formatted(shopId, UUID.randomUUID(), EXTENSION_BY_CONTENT_TYPE.get(contentType));
        try {
            s3Client.putObject(
                    PutObjectRequest.builder().bucket(s3Properties.bucket()).key(s3Key).contentType(contentType).build(),
                    RequestBody.fromInputStream(file.getInputStream(), file.getSize())
            );
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "사업자등록증 업로드에 실패했어요.");
        }

        shop.updateBusinessDocument(s3Key);
        return toResponse(shop);
    }

    public ShopSettingsResponse deleteBusinessDocument(UUID shopId) {
        Shop shop = findShop(shopId);
        deleteExistingDocument(shop);
        shop.updateBusinessDocument(null);
        return toResponse(shop);
    }

    private void deleteExistingDocument(Shop shop) {
        if (shop.getBusinessDocumentKey() != null) {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(s3Properties.bucket()).key(shop.getBusinessDocumentKey()).build());
        }
    }

    private ShopSettingsResponse toResponse(Shop shop) {
        String key = shop.getBusinessDocumentKey();
        String documentUrl = key != null ? s3PhotoUrlService.presignGetUrl(key) : null;
        String documentType = key != null ? (key.endsWith(".pdf") ? "pdf" : "image") : null;
        return ShopSettingsResponse.from(shop, documentUrl, documentType);
    }

    private Shop findShop(UUID shopId) {
        return shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
    }
}
