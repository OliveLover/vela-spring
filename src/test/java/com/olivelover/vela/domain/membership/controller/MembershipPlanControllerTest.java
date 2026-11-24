package com.olivelover.vela.domain.membership.controller;

import com.olivelover.vela.domain.membership.dto.CreateMembershipPlanRequest;
import com.olivelover.vela.domain.membership.dto.MembershipPlanResponse;
import com.olivelover.vela.domain.membership.dto.UpdateMembershipPlanRequest;
import com.olivelover.vela.domain.membership.entity.MembershipType;
import com.olivelover.vela.domain.membership.service.MembershipPlanService;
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

// 핵심 로직 테스트 6호 — 회원권 상품 CRUD도 ServiceController와 동일한 권한 모양
// (쓰기는 OWNER/MANAGER만, 조회는 전체) 이라 같은 패턴으로 고정.
@WebMvcTest(MembershipPlanController.class)
@Import(SecurityConfig.class)
class MembershipPlanControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private MembershipPlanService membershipPlanService;
    @MockitoBean
    private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private MembershipPlanResponse sampleResponse() {
        return new MembershipPlanResponse(
                UUID.randomUUID(), "토탈회원권", MembershipType.AMOUNT, null, null,
                100000, 100000, null, null, true, false, OffsetDateTime.now(), "사장", "사장"
        );
    }

    // MBR-01-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 생성은_OWNER_MANAGER만_허용한다(Role role) throws Exception {
        when(membershipPlanService.createPlan(eq(shopId), any(), eq(shopUserId))).thenReturn(sampleResponse());
        CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("토탈회원권", MembershipType.AMOUNT, null, 100000, 100000, null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/membership-plans")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("토탈회원권"));
    }

    // MBR-01-C02
    @Test
    void 생성은_STAFF를_거부한다() throws Exception {
        CreateMembershipPlanRequest request = new CreateMembershipPlanRequest("토탈회원권", MembershipType.AMOUNT, null, 100000, 100000, null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/membership-plans")
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // MBR-01-C03
    @Test
    void 생성시_이름이_비어있으면_400() throws Exception {
        CreateMembershipPlanRequest request = new CreateMembershipPlanRequest(" ", MembershipType.AMOUNT, null, 100000, 100000, null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/membership-plans")
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // MBR-02-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 목록조회는_모든_role이_허용된다(Role role) throws Exception {
        when(membershipPlanService.listPlans(shopId)).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/membership-plans").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // MBR-03-C01
    @Test
    void 수정은_STAFF를_거부한다() throws Exception {
        UpdateMembershipPlanRequest request = new UpdateMembershipPlanRequest("새이름", null, 150000, 150000, null, null, true);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/membership-plans/" + UUID.randomUUID())
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // MBR-03-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 수정은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        when(membershipPlanService.updatePlan(eq(shopId), any(), any(), eq(shopUserId))).thenReturn(sampleResponse());
        UpdateMembershipPlanRequest request = new UpdateMembershipPlanRequest("새이름", null, 150000, 150000, null, null, true);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/membership-plans/" + UUID.randomUUID())
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    // MBR-04-C01
    @Test
    void 삭제는_STAFF를_거부한다() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/membership-plans/" + UUID.randomUUID())
                        .with(as(Role.STAFF)))
                .andExpect(status().isForbidden());
    }

    // MBR-04-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 삭제는_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/membership-plans/" + UUID.randomUUID())
                        .with(as(role)))
                .andExpect(status().isNoContent());
    }
}
