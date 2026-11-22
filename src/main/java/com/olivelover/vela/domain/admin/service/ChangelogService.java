package com.olivelover.vela.domain.admin.service;

import com.olivelover.vela.domain.admin.dto.ChangelogEntryResponse;
import com.olivelover.vela.domain.admin.dto.CreateChangelogEntryRequest;
import com.olivelover.vela.domain.admin.dto.UpdateChangelogEntryRequest;
import com.olivelover.vela.domain.admin.entity.ChangelogEntry;
import com.olivelover.vela.domain.admin.repository.ChangelogEntryRepository;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class ChangelogService {

    private final ChangelogEntryRepository changelogEntryRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<ChangelogEntryResponse> list() {
        return changelogEntryRepository.findAllByOrderByReleasedAtDesc().stream()
                .map(ChangelogEntryResponse::from)
                .toList();
    }

    public ChangelogEntryResponse create(CreateChangelogEntryRequest request, UUID actorUserId) {
        User createdBy = userRepository.findById(actorUserId).orElse(null);
        ChangelogEntry entry = ChangelogEntry.builder()
                .version(request.version())
                .title(request.title())
                .description(request.description())
                .releasedAt(request.releasedAt())
                .createdBy(createdBy)
                .build();
        changelogEntryRepository.save(entry);
        return ChangelogEntryResponse.from(entry);
    }

    public ChangelogEntryResponse update(UUID entryId, UpdateChangelogEntryRequest request) {
        ChangelogEntry entry = findEntry(entryId);
        entry.update(request.version(), request.title(), request.description(), request.releasedAt());
        return ChangelogEntryResponse.from(entry);
    }

    public void delete(UUID entryId) {
        changelogEntryRepository.delete(findEntry(entryId));
    }

    // STAFF 세션은 userId가 없어 호출 자체가 의미 없음(프론트가 뱃지를 안 보여줘서 호출도 안 함) —
    // 그런 호출이 와도 조용히 무시(예외 없음)
    public void markSeen(UUID actorUserId) {
        if (actorUserId == null) return;
        userRepository.findById(actorUserId).ifPresent(user -> user.markChangelogSeen(OffsetDateTime.now()));
    }

    private ChangelogEntry findEntry(UUID entryId) {
        return changelogEntryRepository.findById(entryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHANGELOG_ENTRY_NOT_FOUND));
    }
}
