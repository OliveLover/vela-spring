package com.olivelover.vela.domain.billing.controller;

import com.olivelover.vela.domain.billing.dto.PaginatedSubscriptionsResponse;
import com.olivelover.vela.domain.billing.dto.SubscriptionHistoryResponse;
import com.olivelover.vela.domain.billing.dto.SubscriptionResponse;
import com.olivelover.vela.domain.billing.dto.UpdateSubscriptionRequest;
import com.olivelover.vela.domain.billing.service.AdminSubscriptionService;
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

// 핵심 로직 테스트 38호 — 이 컨트롤러는 클래스 레벨 @PreAuthorize("hasRole('SUPER_ADMIN')")라
// OWNER/MANAGER/STAFF는 전부 거부돼야 함(AdminShopControllerTest/AdminPlanControllerTest와 동일한 이유).
@WebMvcTest(AdminSubscriptionController.class)
@Import(SecurityConfig.class)
class AdminSubscriptionControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private AdminSubscriptionService adminSubscriptionService;
    @MockitoBean private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();
    private final UUID subscriptionId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private SubscriptionResponse sampleResponse() {
        return new SubscriptionResponse(subscriptionId, shopId, null, "테스트샵", null, "trialing", "monthly",
                null, null, null, null, OffsetDateTime.now());
    }

    // ADM-SUB-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 목록조회는_SUPER_ADMIN이_아니면_거부한다(Role role) throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/subscriptions").with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
    }

    // ADM-SUB-C02
    @Test
    void 목록조회는_SUPER_ADMIN이면_허용한다() throws Exception {
        PaginatedSubscriptionsResponse response = new PaginatedSubscriptionsResponse(List.of(sampleResponse()), 1, 0, 16);
        when(adminSubscriptionService.list(0, 16, null, null)).thenReturn(response);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/subscriptions").with(as(Role.SUPER_ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].status").value("trialing"));
    }

    // ADM-SUB-C03
    @Test
    void 이력조회는_SUPER_ADMIN이면_허용한다() throws Exception {
        SubscriptionHistoryResponse history = new SubscriptionHistoryResponse(
                UUID.randomUUID(), null, "테스트 플랜", "trialing", "active", "수동 전환", OffsetDateTime.now());
        when(adminSubscriptionService.listHistories(subscriptionId)).thenReturn(List.of(history));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/subscriptions/" + subscriptionId + "/histories").with(as(Role.SUPER_ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].new_plan_name").value("테스트 플랜"));
    }

    // ADM-SUB-C04
    @Test
    void 이력조회는_MANAGER를_거부한다() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/subscriptions/" + subscriptionId + "/histories").with(as(Role.MANAGER)))
                .andExpect(status().isForbidden());
    }

    // ADM-SUB-C05
    @Test
    void 수정은_SUPER_ADMIN이면_허용한다() throws Exception {
        when(adminSubscriptionService.update(eq(subscriptionId), any(), any())).thenReturn(sampleResponse());
        UpdateSubscriptionRequest request = new UpdateSubscriptionRequest(null, "active", null, null, null, null);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/admin/subscriptions/" + subscriptionId)
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("trialing"));
    }

    // ADM-SUB-C06
    @Test
    void 수정시_상태가_비어있으면_400() throws Exception {
        UpdateSubscriptionRequest request = new UpdateSubscriptionRequest(null, " ", null, null, null, null);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/admin/subscriptions/" + subscriptionId)
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // ADM-SUB-C07
    @Test
    void 수정은_STAFF를_거부한다() throws Exception {
        UpdateSubscriptionRequest request = new UpdateSubscriptionRequest(null, "active", null, null, null, null);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/admin/subscriptions/" + subscriptionId)
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }
}
