package com.olivelover.vela.domain.admin.service;

import com.olivelover.vela.domain.admin.dto.AdminShopResponse;
import com.olivelover.vela.domain.admin.dto.PaginatedShopsResponse;
import com.olivelover.vela.domain.admin.dto.UpdateShopRequest;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminShopService {

    private final ShopRepository shopRepository;
    private final S3PhotoUrlService s3PhotoUrlService;

    @Transactional(readOnly = true)
    public PaginatedShopsResponse list(int page, int size, String name, Boolean isActive) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Shop> result = shopRepository.search(name, isActive, pageable);
        return new PaginatedShopsResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getTotalElements(),
                page,
                size
        );
    }

    public AdminShopResponse update(UUID shopId, UpdateShopRequest request) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        shop.rename(request.name());
        if (request.isActive()) {
            shop.activate();
        } else {
            shop.deactivate();
        }
        shop.updateAdminBusinessDetails(
                request.businessNumber(),
                request.businessName(),
                request.representativeName(),
                request.businessType(),
                request.businessItem(),
                request.businessAddress()
        );
        return toResponse(shop);
    }

    private AdminShopResponse toResponse(Shop shop) {
        String certUrl = shop.getBusinessDocumentKey() != null
                ? s3PhotoUrlService.presignGetUrl(shop.getBusinessDocumentKey())
                : null;
        return AdminShopResponse.from(shop, certUrl);
    }
}
