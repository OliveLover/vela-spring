package com.olivelover.vela.domain.service.service;

import com.olivelover.vela.domain.service.dto.CreateServiceRequest;
import com.olivelover.vela.domain.service.dto.ServiceResponse;
import com.olivelover.vela.domain.service.dto.UpdateServiceRequest;
import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.service.repository.ServiceRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Transactional
public class ServiceService {

    private final ServiceRepository serviceRepository;
    private final ShopRepository shopRepository;
    private final ShopUserRepository shopUserRepository;

    public ServiceResponse createService(UUID shopId, CreateServiceRequest request, UUID actorUserId) {
        Shop shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SHOP_NOT_FOUND));
        ShopUser actor = shopUserRepository.findByUserIdAndShopId(actorUserId, shopId).orElse(null);

        Service service = Service.builder()
                .shop(shop)
                .name(request.name())
                .price(request.price())
                .durationMinutes(request.durationMinutes())
                .createdBy(actor)
                .build();
        serviceRepository.save(service);

        return ServiceResponse.from(service);
    }

    @Transactional(readOnly = true)
    public List<ServiceResponse> listServices(UUID shopId) {
        return serviceRepository.findByShopIdAndIsDeletedFalse(shopId).stream()
                .map(ServiceResponse::from)
                .toList();
    }

    public ServiceResponse updateService(UUID shopId, UUID serviceId, UpdateServiceRequest request, UUID actorUserId) {
        Service service = findOwnedService(shopId, serviceId);
        ShopUser actor = shopUserRepository.findByUserIdAndShopId(actorUserId, shopId).orElse(null);

        service.update(request.name(), request.price(), request.durationMinutes(), request.isActive(), actor);

        return ServiceResponse.from(service);
    }

    public void deleteService(UUID shopId, UUID serviceId) {
        Service service = findOwnedService(shopId, serviceId);

        if (service.isActive()) {
            throw new BusinessException(ErrorCode.SERVICE_STILL_ACTIVE);
        }

        service.delete();
    }

    private Service findOwnedService(UUID shopId, UUID serviceId) {
        Service service = serviceRepository.findById(serviceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SERVICE_NOT_FOUND));

        if (service.isDeleted() || !service.getShop().getId().equals(shopId)) {
            throw new BusinessException(ErrorCode.SERVICE_NOT_FOUND);
        }

        return service;
    }
}
