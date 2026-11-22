package com.olivelover.vela.domain.admin.service;

import tools.jackson.databind.ObjectMapper;
import com.olivelover.vela.domain.admin.dto.TutorialResponse;
import com.olivelover.vela.domain.admin.dto.TutorialStepRequest;
import com.olivelover.vela.domain.admin.dto.TutorialStepResponse;
import com.olivelover.vela.domain.admin.dto.UpsertTutorialRequest;
import com.olivelover.vela.domain.admin.entity.Tutorial;
import com.olivelover.vela.domain.admin.repository.TutorialRepository;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class TutorialService {

    private final TutorialRepository tutorialRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public Optional<TutorialResponse> findByRoutePath(String routePath) {
        return tutorialRepository.findByRoutePath(routePath)
                .map(tutorial -> TutorialResponse.from(tutorial, parseSteps(tutorial.getSteps())));
    }

    @Transactional(readOnly = true)
    public List<TutorialResponse> list() {
        return tutorialRepository.findAll().stream()
                .map(tutorial -> TutorialResponse.from(tutorial, parseSteps(tutorial.getSteps())))
                .toList();
    }

    public TutorialResponse upsert(UpsertTutorialRequest request, UUID actorUserId) {
        User updatedBy = userRepository.findById(actorUserId).orElse(null);
        String stepsJson = serializeSteps(request.steps());
        Tutorial tutorial = tutorialRepository.findByRoutePath(request.routePath())
                .orElseGet(() -> Tutorial.builder()
                        .routePath(request.routePath())
                        .title(request.title())
                        .steps(stepsJson)
                        .updatedBy(updatedBy)
                        .build());
        tutorial.update(request.title(), stepsJson, updatedBy);
        tutorialRepository.save(tutorial);
        return TutorialResponse.from(tutorial, parseSteps(stepsJson));
    }

    private List<TutorialStepResponse> parseSteps(String json) {
        try {
            return objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, TutorialStepResponse.class));
        } catch (Exception e) {
            return List.of();
        }
    }

    private String serializeSteps(List<TutorialStepRequest> steps) {
        try {
            return objectMapper.writeValueAsString(steps);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "스텝 저장에 실패했어요.");
        }
    }

    public void delete(UUID tutorialId) {
        tutorialRepository.delete(tutorialRepository.findById(tutorialId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TUTORIAL_NOT_FOUND)));
    }
}
