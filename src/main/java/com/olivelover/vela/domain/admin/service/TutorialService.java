package com.olivelover.vela.domain.admin.service;

import com.olivelover.vela.domain.admin.dto.TutorialResponse;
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

    @Transactional(readOnly = true)
    public Optional<TutorialResponse> findByRoutePath(String routePath) {
        return tutorialRepository.findByRoutePath(routePath).map(TutorialResponse::from);
    }

    @Transactional(readOnly = true)
    public List<TutorialResponse> list() {
        return tutorialRepository.findAll().stream().map(TutorialResponse::from).toList();
    }

    public TutorialResponse upsert(UpsertTutorialRequest request, UUID actorUserId) {
        User updatedBy = userRepository.findById(actorUserId).orElse(null);
        Tutorial tutorial = tutorialRepository.findByRoutePath(request.routePath())
                .orElseGet(() -> Tutorial.builder()
                        .routePath(request.routePath())
                        .title(request.title())
                        .content(request.content())
                        .updatedBy(updatedBy)
                        .build());
        tutorial.update(request.title(), request.content(), updatedBy);
        tutorialRepository.save(tutorial);
        return TutorialResponse.from(tutorial);
    }

    public void delete(UUID tutorialId) {
        tutorialRepository.delete(tutorialRepository.findById(tutorialId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TUTORIAL_NOT_FOUND)));
    }
}
