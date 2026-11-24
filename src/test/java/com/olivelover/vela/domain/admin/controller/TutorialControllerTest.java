package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.TutorialResponse;
import com.olivelover.vela.domain.admin.dto.TutorialStepRequest;
import com.olivelover.vela.domain.admin.dto.UpsertTutorialRequest;
import com.olivelover.vela.domain.admin.service.TutorialService;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.global.config.SecurityConfig;
import com.olivelover.vela.global.security.CustomUserDetails;
import com.olivelover.vela.global.security.JwtProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 핵심 로직 테스트 33호 — 가이드 투어. GET /tutorials(조회 전용, 등록 안 됐으면 204)는 모든
// 매장 role(+SUPER_ADMIN)이 허용되고, /admin/tutorials 전체(목록/수정/삭제)는 SUPER_ADMIN
// 전용이라는 비대칭 권한이 핵심 확인 지점.
@WebMvcTest(TutorialController.class)
@Import(SecurityConfig.class)
class TutorialControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private TutorialService tutorialService;
    @MockitoBean private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private TutorialResponse sampleResponse() {
        return new TutorialResponse(UUID.randomUUID(), "/owner/bookings", "예약 가이드", List.of(), OffsetDateTime.now());
    }

    // TUT-C01
    @ParameterizedTest
    @EnumSource(Role.class)
    void 경로조회는_SUPER_ADMIN을_포함한_모든_role이_허용된다(Role role) throws Exception {
        when(tutorialService.findByRoutePath("/owner/bookings")).thenReturn(Optional.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/tutorials").param("routePath", "/owner/bookings").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.route_path").value("/owner/bookings"));
    }

    // TUT-C02
    @Test
    void 등록된_투어가_없으면_204() throws Exception {
        when(tutorialService.findByRoutePath("/no-such-route")).thenReturn(Optional.empty());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/tutorials").param("routePath", "/no-such-route").with(as(Role.OWNER)))
                .andExpect(status().isNoContent());
    }

    // TUT-C03
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 관리자목록조회는_SUPER_ADMIN이_아니면_거부한다(Role role) throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/tutorials").with(as(role)))
                .andExpect(status().isForbidden());
    }

    // TUT-C07
    @Test
    void 관리자목록조회는_SUPER_ADMIN이면_200() throws Exception {
        when(tutorialService.list()).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/tutorials").with(as(Role.SUPER_ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // TUT-C04
    @Test
    void 저장은_SUPER_ADMIN이면_허용한다() throws Exception {
        when(tutorialService.upsert(any(), any())).thenReturn(sampleResponse());
        UpsertTutorialRequest request = new UpsertTutorialRequest(
                "/owner/bookings", "예약 가이드",
                List.of(new TutorialStepRequest(".addBtn", "추가", "새 예약을 만듭니다.")));

        mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/admin/tutorials")
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    // TUT-C05
    @Test
    void 저장시_스텝이_비어있으면_400() throws Exception {
        UpsertTutorialRequest request = new UpsertTutorialRequest("/owner/bookings", "예약 가이드", List.of());

        mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/admin/tutorials")
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // TUT-C06
    @Test
    void 삭제는_MANAGER를_거부한다() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/admin/tutorials/" + UUID.randomUUID()).with(as(Role.MANAGER)))
                .andExpect(status().isForbidden());
    }
}
