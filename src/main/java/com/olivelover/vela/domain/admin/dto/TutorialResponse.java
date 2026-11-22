package com.olivelover.vela.domain.admin.dto;

import com.olivelover.vela.domain.admin.entity.Tutorial;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record TutorialResponse(
        UUID id,
        String routePath,
        String title,
        List<TutorialStepResponse> steps,
        OffsetDateTime updatedAt
) {
    // steps는 Tutorial.steps(JSON 문자열)를 파싱한 결과를 서비스 레이어(ObjectMapper 보유)가 넘겨줌
    public static TutorialResponse from(Tutorial tutorial, List<TutorialStepResponse> steps) {
        return new TutorialResponse(tutorial.getId(), tutorial.getRoutePath(), tutorial.getTitle(), steps, tutorial.getUpdatedAt());
    }
}
