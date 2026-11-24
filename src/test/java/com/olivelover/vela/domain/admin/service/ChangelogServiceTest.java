package com.olivelover.vela.domain.admin.service;

import com.olivelover.vela.domain.admin.dto.ChangelogEntryResponse;
import com.olivelover.vela.domain.admin.dto.CreateChangelogEntryRequest;
import com.olivelover.vela.domain.admin.dto.UpdateChangelogEntryRequest;
import com.olivelover.vela.domain.admin.dto.UploadChangelogImageResponse;
import com.olivelover.vela.domain.admin.entity.ChangelogEntry;
import com.olivelover.vela.domain.admin.entity.ChangelogType;
import com.olivelover.vela.domain.admin.repository.ChangelogEntryRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.config.S3Properties;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 29호 — 공지사항. 정렬 우선순위(긴급>공지>업데이트)와 UPDATE 타입만 버전
// 필수인 검증, 그리고 본문 수정/삭제 시 더 이상 안 쓰이는 이미지만 S3에서 정확히 골라 지우는
// 고아 이미지 정리 로직이 핵심.
@ExtendWith(MockitoExtension.class)
class ChangelogServiceTest {

    @Mock private ChangelogEntryRepository changelogEntryRepository;
    @Mock private UserRepository userRepository;
    @Mock private S3Client s3Client;
    @Mock private S3PhotoUrlService s3PhotoUrlService;

    private final S3Properties s3Properties = new S3Properties("test-bucket");

    private ChangelogService changelogService;
    private UUID actorUserId;

    @BeforeEach
    void setUp() {
        changelogService = new ChangelogService(changelogEntryRepository, userRepository, s3Client, s3Properties, s3PhotoUrlService);
        actorUserId = UUID.randomUUID();
    }

    private ChangelogEntry entryOf(ChangelogType type, String version, LocalDate releasedAt, String description) {
        ChangelogEntry entry = ChangelogEntry.builder()
                .type(type).version(version).title("제목").description(description)
                .releasedAt(releasedAt).isActive(true).createdBy(null).build();
        ReflectionTestUtils.setField(entry, "id", UUID.randomUUID());
        return entry;
    }

    @Nested
    class ListEntries {

        // CHLG-01-S01
        @Test
        void 긴급_공지_업데이트_순서로_정렬하고_같은_유형은_게시일_최신순이다() {
            ChangelogEntry oldNotice = entryOf(ChangelogType.NOTICE, null, LocalDate.of(2026, 1, 1), "옛날 공지");
            ChangelogEntry newNotice = entryOf(ChangelogType.NOTICE, null, LocalDate.of(2026, 6, 1), "최신 공지");
            ChangelogEntry update = entryOf(ChangelogType.UPDATE, "1.0.0", LocalDate.of(2026, 12, 1), "업데이트");
            ChangelogEntry urgent = entryOf(ChangelogType.URGENT, null, LocalDate.of(2026, 1, 1), "긴급");
            when(changelogEntryRepository.findAll()).thenReturn(List.of(update, oldNotice, urgent, newNotice));

            List<ChangelogEntryResponse> result = changelogService.list();

            assertThat(result).extracting(ChangelogEntryResponse::description)
                    .containsExactly("긴급", "최신 공지", "옛날 공지", "업데이트");
        }
    }

    @Nested
    class Create {

        // CHLG-02-S01
        @Test
        void UPDATE_타입은_버전이_없으면_INVALID_INPUT() {
            CreateChangelogEntryRequest request = new CreateChangelogEntryRequest(
                    ChangelogType.UPDATE, null, "제목", "설명", LocalDate.now(), true);

            assertThatThrownBy(() -> changelogService.create(request, actorUserId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
            verify(changelogEntryRepository, never()).save(any());
        }

        // CHLG-02-S02
        @Test
        void NOTICE_타입은_버전을_보내도_항상_null로_저장한다() {
            CreateChangelogEntryRequest request = new CreateChangelogEntryRequest(
                    ChangelogType.NOTICE, "실수로_보낸_버전", "제목", "설명", LocalDate.now(), true);

            ChangelogEntryResponse response = changelogService.create(request, actorUserId);

            assertThat(response.version()).isNull();
        }
    }

    @Nested
    class Update {

        // CHLG-03-S01
        @Test
        void 본문에서_빠진_이미지만_S3에서_지운다() {
            ChangelogEntry entry = entryOf(ChangelogType.NOTICE, null, LocalDate.now(),
                    "<img src=\"/changelog/images/11111111-1111-1111-1111-111111111111.png\">"
                            + "<img src=\"/changelog/images/22222222-2222-2222-2222-222222222222.png\">");
            when(changelogEntryRepository.findById(entry.getId())).thenReturn(Optional.of(entry));
            // 수정 후 본문엔 두 번째 이미지만 남고 세 번째 이미지가 새로 추가됨
            UpdateChangelogEntryRequest request = new UpdateChangelogEntryRequest(
                    ChangelogType.NOTICE, null, "제목",
                    "<img src=\"/changelog/images/22222222-2222-2222-2222-222222222222.png\">"
                            + "<img src=\"/changelog/images/33333333-3333-3333-3333-333333333333.png\">",
                    LocalDate.now(), true);

            changelogService.update(entry.getId(), request);

            ArgumentCaptor<DeleteObjectRequest> captor = ArgumentCaptor.forClass(DeleteObjectRequest.class);
            verify(s3Client, times(1)).deleteObject(captor.capture());
            assertThat(captor.getValue().key()).isEqualTo("changelog-images/11111111-1111-1111-1111-111111111111.png");
        }

        // CHLG-03-S02
        @Test
        void 존재하지_않으면_CHANGELOG_ENTRY_NOT_FOUND() {
            UUID unknownId = UUID.randomUUID();
            when(changelogEntryRepository.findById(unknownId)).thenReturn(Optional.empty());
            UpdateChangelogEntryRequest request = new UpdateChangelogEntryRequest(
                    ChangelogType.NOTICE, null, "제목", "설명", LocalDate.now(), true);

            assertThatThrownBy(() -> changelogService.update(unknownId, request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.CHANGELOG_ENTRY_NOT_FOUND);
        }
    }

    @Nested
    class Delete {

        // CHLG-04-S01
        @Test
        void 본문에_있던_이미지를_전부_S3에서_지우고_삭제한다() {
            ChangelogEntry entry = entryOf(ChangelogType.NOTICE, null, LocalDate.now(),
                    "<img src=\"/changelog/images/11111111-1111-1111-1111-111111111111.png\">");
            when(changelogEntryRepository.findById(entry.getId())).thenReturn(Optional.of(entry));

            changelogService.delete(entry.getId());

            verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
            verify(changelogEntryRepository).delete(entry);
        }
    }

    @Nested
    class MarkSeen {

        // CHLG-05-S01
        @Test
        void actorUserId가_null이면_조용히_끝난다() {
            changelogService.markSeen(null);

            verify(userRepository, never()).findById(any());
        }

        // CHLG-05-S02
        @Test
        void 있으면_본인의_마지막_확인_시각을_갱신한다() {
            User user = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
            ReflectionTestUtils.setField(user, "id", actorUserId);
            when(userRepository.findById(actorUserId)).thenReturn(Optional.of(user));

            changelogService.markSeen(actorUserId);

            assertThat(user.getLastSeenChangelogAt()).isNotNull();
        }
    }

    @Nested
    class UploadImage {

        // CHLG-06-S01
        @Test
        void 허용된_타입이_아니면_INVALID_INPUT() {
            MockMultipartFile file = new MockMultipartFile("file", "x.txt", "text/plain", "hi".getBytes());

            assertThatThrownBy(() -> changelogService.uploadImage(file))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
            verify(s3Client, never()).putObject(any(PutObjectRequest.class), any(software.amazon.awssdk.core.sync.RequestBody.class));
        }

        // CHLG-06-S02
        @Test
        void png면_업로드하고_확장자를_그대로_붙인_파일명을_돌려준다() {
            MockMultipartFile file = new MockMultipartFile("file", "x.png", "image/png", "bytes".getBytes());

            UploadChangelogImageResponse response = changelogService.uploadImage(file);

            assertThat(response.filename()).endsWith(".png");
        }
    }

    @Nested
    class PresignImageUrl {

        // CHLG-07-S01
        @Test
        void 파일명_형식이_아니면_PHOTO_NOT_FOUND() {
            assertThatThrownBy(() -> changelogService.presignImageUrl("../../etc/passwd"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.PHOTO_NOT_FOUND);
        }

        // CHLG-07-S02
        @Test
        void 올바른_형식이면_changelog_images_prefix로_presign한다() {
            String filename = UUID.randomUUID() + ".png";
            when(s3PhotoUrlService.presignGetUrl("changelog-images/" + filename)).thenReturn("https://signed-url");

            String url = changelogService.presignImageUrl(filename);

            assertThat(url).isEqualTo("https://signed-url");
        }
    }
}
