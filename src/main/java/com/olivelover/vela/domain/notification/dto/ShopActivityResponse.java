package com.olivelover.vela.domain.notification.dto;

import com.olivelover.vela.domain.notification.entity.ShopActivity;
import com.olivelover.vela.domain.notification.entity.ShopActivityTargetType;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ShopActivityResponse(
        UUID activityId,
        String actorName,
        String message,
        OffsetDateTime createdAt,
        ShopActivityTargetType targetType,
        UUID targetId,
        LocalDate targetDate
) {
    public static ShopActivityResponse from(ShopActivity activity) {
        return new ShopActivityResponse(
                activity.getId(),
                activity.getActorName(),
                activity.getMessage(),
                activity.getCreatedAt(),
                activity.getTargetType(),
                activity.getTargetId(),
                activity.getTargetDate()
        );
    }
}
