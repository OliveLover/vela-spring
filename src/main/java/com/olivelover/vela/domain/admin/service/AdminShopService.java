package com.olivelover.vela.domain.admin.service;

import com.olivelover.vela.domain.admin.dto.AdminShopResponse;
import com.olivelover.vela.domain.admin.dto.AdminShopStaffResponse;
import com.olivelover.vela.domain.admin.dto.PaginatedShopsResponse;
import com.olivelover.vela.domain.admin.dto.UpdateShopRequest;
import com.olivelover.vela.domain.plan.service.ShopPlanAssignmentService;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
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

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminShopService {

    // 직원 목록 정렬 우선순위 — Owner > Manager > Staff, 그 안에서는 이름순
    private static final Map<Role, Integer> ROLE_SORT_PRIORITY = Map.of(
            Role.OWNER, 0,
            Role.MANAGER, 1,
            Role.STAFF, 2,
            Role.SUPER_ADMIN, 3
    );

    private final ShopRepository shopRepository;
    private final ShopUserRepository shopUserRepository;
    private final ShopPlanAssignmentService shopPlanAssignmentService;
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

    public AdminShopResponse update(UUID shopId, UpdateShopRequest request, UUID actorShopUserId) {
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

        // 플랜 배정 + (다운그레이드로 정원 초과 시) 직원 전원 비활성화/알림까지 "구독 관리"
        // 화면(AdminSubscriptionService)과 공유하는 로직 — 두 화면이 서로 다르게 동작하지
        // 않도록 한 곳에만 둠(2026-11-23)
        shopPlanAssignmentService.assign(shop, request.planId(), actorShopUserId);

        return toResponse(shop);
    }

    @Transactional(readOnly = true)
    public List<AdminShopStaffResponse> listStaff(UUID shopId) {
        if (!shopRepository.existsById(shopId)) {
            throw new BusinessException(ErrorCode.SHOP_NOT_FOUND);
        }
        return shopUserRepository.findByShopIdAndIsDeletedFalse(shopId).stream()
                .sorted(Comparator.<ShopUser, Integer>comparing(su -> ROLE_SORT_PRIORITY.get(su.getRole()))
                        .thenComparing(ShopUser::getName))
                .map(AdminShopStaffResponse::from)
                .toList();
    }

    private AdminShopResponse toResponse(Shop shop) {
        String certUrl = shop.getBusinessDocumentKey() != null
                ? s3PhotoUrlService.presignGetUrl(shop.getBusinessDocumentKey())
                : null;
        return AdminShopResponse.from(shop, certUrl);
    }
}
