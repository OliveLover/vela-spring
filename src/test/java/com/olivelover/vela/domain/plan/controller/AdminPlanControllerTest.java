package com.olivelover.vela.domain.plan.controller;

import com.olivelover.vela.domain.plan.dto.PaginatedPlansResponse;
import com.olivelover.vela.domain.plan.dto.PlanResponse;
import com.olivelover.vela.domain.plan.dto.PlanShopResponse;
import com.olivelover.vela.domain.plan.dto.UpsertPlanRequest;
import com.olivelover.vela.domain.plan.service.AdminPlanService;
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
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 핵심 로직 테스트 35호 — 이 컨트롤러는 클래스 레벨 @PreAuthorize("hasRole('SUPER_ADMIN')")라
// OWNER/MANAGER/STAFF는 전부 거부돼야 함(AdminShopControllerTest와 동일한 이유).
@WebMvcTest(AdminPlanController.class)
@Import(SecurityConfig.class)
class AdminPlanControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private AdminPlanService adminPlanService;
    @MockitoBean private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();
    private final UUID planId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private PlanResponse sampleResponse() {
        return new PlanResponse(planId, "테스트 플랜", "설명", 1, 0, 0, null, null, true, false, OffsetDateTime.now(), OffsetDateTime.now());
    }

    private UpsertPlanRequest sampleRequest() {
        return new UpsertPlanRequest("테스트 플랜", "설명", 1, 0, 0, null, null, true, false);
    }

    // PLAN-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 목록조회는_SUPER_ADMIN이_아니면_거부한다(Role role) throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/plans").with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
    }

    // PLAN-C02
    @Test
    void 목록조회는_SUPER_ADMIN이면_허용한다() throws Exception {
        PaginatedPlansResponse response = new PaginatedPlansResponse(List.of(sampleResponse()), 1, 0, 20);
        when(adminPlanService.list(0, 20, null, null)).thenReturn(response);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/plans").with(as(Role.SUPER_ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    // PLAN-C03
    @Test
    void 생성은_SUPER_ADMIN이면_201() throws Exception {
        when(adminPlanService.create(any())).thenReturn(sampleResponse());

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/admin/plans")
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(sampleRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("테스트 플랜"));
    }

    // PLAN-C04
    @Test
    void 생성시_이름이_비어있으면_400() throws Exception {
        UpsertPlanRequest request = new UpsertPlanRequest(" ", null, 1, 0, 0, null, null, true, false);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/admin/plans")
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // PLAN-C05
    @Test
    void 수정은_SUPER_ADMIN이면_허용한다() throws Exception {
        when(adminPlanService.update(eq(planId), any())).thenReturn(sampleResponse());

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/admin/plans/" + planId)
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(sampleRequest())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("테스트 플랜"));
    }

    // PLAN-C06
    @Test
    void 삭제는_STAFF를_거부한다() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/admin/plans/" + planId).with(as(Role.STAFF)))
                .andExpect(status().isForbidden());
    }

    // PLAN-C07
    @Test
    void 삭제는_SUPER_ADMIN이면_204() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/admin/plans/" + planId).with(as(Role.SUPER_ADMIN)))
                .andExpect(status().isNoContent());
    }

    // PLAN-C08
    @Test
    void 구독매장조회는_SUPER_ADMIN이면_허용한다() throws Exception {
        PlanShopResponse shopResponse = new PlanShopResponse(shopId, "테스트샵", "test-shop", "사장", true, OffsetDateTime.now());
        when(adminPlanService.listSubscribingShops(planId)).thenReturn(List.of(shopResponse));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/plans/" + planId + "/shops").with(as(Role.SUPER_ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("테스트샵"));
    }

    // PLAN-C09
    @Test
    void 구독매장조회는_MANAGER를_거부한다() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/plans/" + planId + "/shops").with(as(Role.MANAGER)))
                .andExpect(status().isForbidden());
    }
}
