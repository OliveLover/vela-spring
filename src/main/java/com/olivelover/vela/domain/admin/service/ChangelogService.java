package com.olivelover.vela.domain.admin.service;

import com.olivelover.vela.domain.admin.dto.ChangelogEntryResponse;
import com.olivelover.vela.domain.admin.dto.CreateChangelogEntryRequest;
import com.olivelover.vela.domain.admin.dto.UpdateChangelogEntryRequest;
import com.olivelover.vela.domain.admin.dto.UploadChangelogImageResponse;
import com.olivelover.vela.domain.admin.entity.ChangelogEntry;
import com.olivelover.vela.domain.admin.entity.ChangelogType;
import com.olivelover.vela.domain.admin.repository.ChangelogEntryRepository;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.config.S3Properties;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Transactional
public class ChangelogService {

    // 공지 본문(리치 텍스트) 안에 끼워 넣는 이미지 전용 — 시술 사진/프로필 사진과는 별개 prefix로
    // 분리해둬서, 공개 리다이렉트 엔드포인트가 이 prefix 바깥 키는 절대 접근 못 하게 제한함
    private static final String CHANGELOG_IMAGE_PREFIX = "changelog-images/";
    private static final Set<String> ALLOWED_IMAGE_CONTENT_TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");
    // uuid.ext 형태만 허용 — <img src>는 인증 헤더를 못 보내 이 리다이렉트 엔드포인트 자체가
    // 공개일 수밖에 없는데, 그만큼 파일명 형식을 엄격히 검증해 경로 조작/임의 키 접근을 막음
    private static final Pattern IMAGE_FILENAME_PATTERN =
            Pattern.compile("^[0-9a-fA-F-]{36}\\.(jpg|jpeg|png|webp|gif)$");
    // 본문 HTML에서 이 글이 실제로 참조 중인 이미지 파일명을 뽑아내는 용도(고아 이미지 정리) —
    // 도메인이 뭐든 상관없이 경로의 /changelog/images/{파일명} 부분만 매칭
    private static final Pattern IMAGE_SRC_PATTERN =
            Pattern.compile("/changelog/images/([0-9a-fA-F-]{36}\\.(?:jpg|jpeg|png|webp|gif))");
    // 목록 정렬 우선순위 — 긴급 > 공지 > 업데이트, 그 안에서는 게시일 최신순(2026-11-22)
    private static final Map<ChangelogType, Integer> TYPE_SORT_PRIORITY = Map.of(
            ChangelogType.URGENT, 0,
            ChangelogType.NOTICE, 1,
            ChangelogType.UPDATE, 2
    );

    private final ChangelogEntryRepository changelogEntryRepository;
    private final UserRepository userRepository;
    private final S3Client s3Client;
    private final S3Properties s3Properties;
    private final S3PhotoUrlService s3PhotoUrlService;

    @Transactional(readOnly = true)
    public List<ChangelogEntryResponse> list() {
        return changelogEntryRepository.findAll().stream()
                .sorted(Comparator.<ChangelogEntry, Integer>comparing(e -> TYPE_SORT_PRIORITY.get(e.getType()))
                        .thenComparing(ChangelogEntry::getReleasedAt, Comparator.reverseOrder()))
                .map(ChangelogEntryResponse::from)
                .toList();
    }

    public ChangelogEntryResponse create(CreateChangelogEntryRequest request, UUID actorUserId) {
        User createdBy = userRepository.findById(actorUserId).orElse(null);
        ChangelogEntry entry = ChangelogEntry.builder()
                .type(request.type())
                .version(normalizeVersion(request.type(), request.version()))
                .title(request.title())
                .description(request.description())
                .releasedAt(request.releasedAt())
                .isActive(request.isActive())
                .createdBy(createdBy)
                .build();
        changelogEntryRepository.save(entry);
        return ChangelogEntryResponse.from(entry);
    }

    public ChangelogEntryResponse update(UUID entryId, UpdateChangelogEntryRequest request) {
        ChangelogEntry entry = findEntry(entryId);
        Set<String> oldImages = extractImageFilenames(entry.getDescription());
        entry.update(request.type(), normalizeVersion(request.type(), request.version()), request.title(), request.description(), request.releasedAt(), request.isActive());
        deleteOrphanedImages(oldImages, extractImageFilenames(entry.getDescription()));
        return ChangelogEntryResponse.from(entry);
    }

    // UPDATE 타입만 버전이 의미 있음 — 그 외 타입은 뭘 보냈든 항상 null로 저장해서
    // 데이터가 깨끗하게 유지되게 함(프론트가 폼에서 숨겨도 혹시 값을 실어 보내는 경우 방지)
    private String normalizeVersion(ChangelogType type, String version) {
        if (type != ChangelogType.UPDATE) return null;
        if (version == null || version.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "버전을 입력해주세요.");
        }
        return version;
    }

    public void delete(UUID entryId) {
        ChangelogEntry entry = findEntry(entryId);
        deleteOrphanedImages(extractImageFilenames(entry.getDescription()), Set.of());
        changelogEntryRepository.delete(entry);
    }

    // 본문 수정/삭제로 더 이상 어디서도 안 쓰이게 된 이미지를 S3에서 같이 지움 — oldFilenames에는
    // 있는데 newFilenames에는 없는 것만 삭제 대상(삭제 시엔 newFilenames를 빈 집합으로 넘기면
    // 본문에 있던 이미지가 전부 삭제 대상이 됨)
    private void deleteOrphanedImages(Set<String> oldFilenames, Set<String> newFilenames) {
        Set<String> toDelete = new HashSet<>(oldFilenames);
        toDelete.removeAll(newFilenames);
        for (String filename : toDelete) {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(s3Properties.bucket())
                    .key(CHANGELOG_IMAGE_PREFIX + filename)
                    .build());
        }
    }

    private Set<String> extractImageFilenames(String html) {
        if (html == null) return Set.of();
        Set<String> filenames = new HashSet<>();
        Matcher matcher = IMAGE_SRC_PATTERN.matcher(html);
        while (matcher.find()) {
            filenames.add(matcher.group(1));
        }
        return filenames;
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

    public UploadChangelogImageResponse uploadImage(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_IMAGE_CONTENT_TYPES.contains(contentType)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "jpg, png, webp, gif 형식의 이미지만 업로드할 수 있어요.");
        }

        String filename = "%s.%s".formatted(UUID.randomUUID(), extensionFor(contentType));
        try {
            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(s3Properties.bucket())
                            .key(CHANGELOG_IMAGE_PREFIX + filename)
                            .contentType(contentType)
                            .build(),
                    RequestBody.fromInputStream(file.getInputStream(), file.getSize())
            );
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "이미지 업로드에 실패했어요.");
        }

        return new UploadChangelogImageResponse(filename);
    }

    // <img> 태그는 Authorization 헤더를 못 보내서 이 엔드포인트는 인증 없이 공개로 열어둠 —
    // 대신 파일명 형식을 엄격히 검증하고 고정 prefix 밖은 절대 못 건드리게 해서, presigned
    // URL을 매번 새로 발급해주는 얇은 리다이렉트 역할만 하게 함(실제 객체는 여전히 비공개 버킷)
    public String presignImageUrl(String filename) {
        if (!IMAGE_FILENAME_PATTERN.matcher(filename).matches()) {
            throw new BusinessException(ErrorCode.PHOTO_NOT_FOUND);
        }
        return s3PhotoUrlService.presignGetUrl(CHANGELOG_IMAGE_PREFIX + filename);
    }

    private String extensionFor(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/gif" -> "gif";
            default -> "webp";
        };
    }
}
