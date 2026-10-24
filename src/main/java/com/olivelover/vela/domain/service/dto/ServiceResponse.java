package com.olivelover.vela.domain.service.dto;

import com.olivelover.vela.domain.service.entity.Service;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ServiceResponse(
        UUID serviceId,
        String name,
        int price,
        int durationMinutes,
        boolean isActive,
        OffsetDateTime createdAt,
        String createdByName,
        String updatedByName
) {
    public static ServiceResponse from(Service service) {
        return new ServiceResponse(
                service.getId(),
                service.getName(),
                service.getPrice(),
                service.getDurationMinutes(),
                service.isActive(),
                service.getCreatedAt(),
                service.getCreatedBy() != null ? service.getCreatedBy().getName() : null,
                service.getUpdatedBy() != null ? service.getUpdatedBy().getName() : null
        );
    }
}
