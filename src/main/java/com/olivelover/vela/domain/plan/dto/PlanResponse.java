package com.olivelover.vela.domain.plan.dto;

import com.olivelover.vela.domain.plan.entity.Plan;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PlanResponse(
        UUID id,
        String name,
        String description,
        int sortOrder,
        int price,
        int annualPrice,
        Integer maxStaff,
        Integer maxPhotoPerSession,
        boolean isActive,
        boolean isDefault,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static PlanResponse from(Plan plan) {
        return new PlanResponse(
                plan.getId(),
                plan.getName(),
                plan.getDescription(),
                plan.getSortOrder(),
                plan.getPrice(),
                plan.getAnnualPrice(),
                plan.getMaxStaff(),
                plan.getMaxPhotoPerSession(),
                plan.isActive(),
                plan.isDefault(),
                plan.getCreatedAt(),
                plan.getUpdatedAt()
        );
    }
}
