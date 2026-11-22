package com.olivelover.vela.domain.admin.dto;

import com.olivelover.vela.domain.admin.entity.Tutorial;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TutorialResponse(
        UUID id,
        String routePath,
        String title,
        String content,
        OffsetDateTime updatedAt
) {
    public static TutorialResponse from(Tutorial tutorial) {
        return new TutorialResponse(tutorial.getId(), tutorial.getRoutePath(), tutorial.getTitle(), tutorial.getContent(), tutorial.getUpdatedAt());
    }
}
