package com.olivelover.vela.domain.admin.service;

import tools.jackson.databind.ObjectMapper;
import com.olivelover.vela.domain.admin.dto.TutorialResponse;
import com.olivelover.vela.domain.admin.dto.TutorialStepRequest;
import com.olivelover.vela.domain.admin.dto.UpsertTutorialRequest;
import com.olivelover.vela.domain.admin.entity.Tutorial;
import com.olivelover.vela.domain.admin.repository.TutorialRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 26호 — 화면별 튜토리얼이 자유 텍스트(content)에서 가이드 투어 스텝 배열
// (steps, {selector,title,content}의 JSON 문자열)로 바뀐 재설계(2026-11-22) 핵심은 JSON
// (역)직렬화 왕복이 안전한지라서, 목(mock) 대신 진짜 ObjectMapper로 실제 라운드트립을 검증한다.
@ExtendWith(MockitoExtension.class)
class TutorialServiceTest {

    @Mock private TutorialRepository tutorialRepository;
    @Mock private UserRepository userRepository;

    private TutorialService tutorialService;

    private UUID actorUserId;

    @BeforeEach
    void setUp() {
        // SNAKE_CASE 네이밍 전략은 스프링 빈 설정이라 여기선 안 붙음 — 다만 TutorialStepRequest/
        // Response의 필드(selector/title/content)는 전부 한 단어라 camelCase든 snake_case든
        // JSON 키가 똑같아서 테스트 결과에 영향이 없음
        ObjectMapper objectMapper = new ObjectMapper();
        tutorialService = new TutorialService(tutorialRepository, userRepository, objectMapper);
        actorUserId = UUID.randomUUID();
    }

    private Tutorial tutorialOf(String routePath, String title, String stepsJson) {
        Tutorial tutorial = Tutorial.builder().routePath(routePath).title(title).steps(stepsJson).updatedBy(null).build();
        ReflectionTestUtils.setField(tutorial, "id", UUID.randomUUID());
        return tutorial;
    }

    @Nested
    class FindByRoutePath {

        // TUT-01-S01
        @Test
        void 저장된_스텝_JSON을_파싱해서_돌려준다() {
            Tutorial tutorial = tutorialOf("/owner/bookings", "예약 가이드",
                    "[{\"selector\":\".addBtn\",\"title\":\"추가\",\"content\":\"설명\"}]");
            when(tutorialRepository.findByRoutePath("/owner/bookings")).thenReturn(Optional.of(tutorial));

            Optional<TutorialResponse> response = tutorialService.findByRoutePath("/owner/bookings");

            assertThat(response).isPresent();
            assertThat(response.get().steps()).hasSize(1);
            assertThat(response.get().steps().get(0).selector()).isEqualTo(".addBtn");
            assertThat(response.get().steps().get(0).title()).isEqualTo("추가");
        }

        // TUT-01-S02
        @Test
        void 등록된_경로가_없으면_빈_Optional() {
            when(tutorialRepository.findByRoutePath("/no-such-route")).thenReturn(Optional.empty());

            Optional<TutorialResponse> response = tutorialService.findByRoutePath("/no-such-route");

            assertThat(response).isEmpty();
        }

        // TUT-01-S03
        @Test
        void 깨진_JSON이_저장돼_있어도_예외없이_빈_스텝으로_처리한다() {
            // steps 컬럼 포맷이 바뀌기 전(예전 자유 텍스트) 레코드가 혹시 남아있어도 500을
            // 띄우지 않고 빈 배열로 안전하게 축소됨
            Tutorial tutorial = tutorialOf("/owner/legacy", "예전 글", "이건 JSON이 아니라 그냥 글이에요");
            when(tutorialRepository.findByRoutePath("/owner/legacy")).thenReturn(Optional.of(tutorial));

            Optional<TutorialResponse> response = tutorialService.findByRoutePath("/owner/legacy");

            assertThat(response).isPresent();
            assertThat(response.get().steps()).isEmpty();
        }
    }

    @Nested
    class Upsert {

        // TUT-02-S01
        @Test
        void 새_경로면_생성하고_스텝을_JSON으로_직렬화해서_저장한다() {
            User admin = User.builder().email("admin@vela.test").password("x").name("관리자").phone("010").role(Role.SUPER_ADMIN).build();
            ReflectionTestUtils.setField(admin, "id", actorUserId);
            when(userRepository.findById(actorUserId)).thenReturn(Optional.of(admin));
            when(tutorialRepository.findByRoutePath("/owner/bookings")).thenReturn(Optional.empty());
            UpsertTutorialRequest request = new UpsertTutorialRequest(
                    "/owner/bookings", "예약 가이드",
                    List.of(new TutorialStepRequest(".addBtn", "추가", "새 예약을 만듭니다."))
            );

            TutorialResponse response = tutorialService.upsert(request, actorUserId);

            assertThat(response.routePath()).isEqualTo("/owner/bookings");
            assertThat(response.steps()).hasSize(1);
            assertThat(response.steps().get(0).content()).isEqualTo("새 예약을 만듭니다.");
            verify(tutorialRepository).save(any());
        }

        // TUT-02-S02
        @Test
        void 이미_있는_경로면_기존_튜토리얼을_그대로_수정한다() {
            Tutorial existing = tutorialOf("/owner/bookings", "옛 제목",
                    "[{\"selector\":\".old\",\"title\":\"옛날\",\"content\":\"옛 설명\"}]");
            when(userRepository.findById(actorUserId)).thenReturn(Optional.empty());
            when(tutorialRepository.findByRoutePath("/owner/bookings")).thenReturn(Optional.of(existing));
            UpsertTutorialRequest request = new UpsertTutorialRequest(
                    "/owner/bookings", "새 제목",
                    List.of(new TutorialStepRequest(".new", "새로움", "새 설명"))
            );

            TutorialResponse response = tutorialService.upsert(request, actorUserId);

            assertThat(response.id()).isEqualTo(existing.getId());
            assertThat(response.title()).isEqualTo("새 제목");
            assertThat(response.steps().get(0).selector()).isEqualTo(".new");
        }
    }

    @Nested
    class Delete {

        // TUT-03-S01
        @Test
        void 존재하는_튜토리얼을_삭제한다() {
            Tutorial tutorial = tutorialOf("/owner/bookings", "제목", "[]");
            when(tutorialRepository.findById(tutorial.getId())).thenReturn(Optional.of(tutorial));

            tutorialService.delete(tutorial.getId());

            verify(tutorialRepository).delete(tutorial);
        }

        // TUT-03-S02
        @Test
        void 존재하지_않으면_TUTORIAL_NOT_FOUND() {
            UUID unknownId = UUID.randomUUID();
            when(tutorialRepository.findById(unknownId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> tutorialService.delete(unknownId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.TUTORIAL_NOT_FOUND);
            verify(tutorialRepository, never()).delete(any());
        }
    }
}
