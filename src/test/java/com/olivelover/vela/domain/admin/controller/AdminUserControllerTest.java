package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.AdminUserResponse;
import com.olivelover.vela.domain.admin.dto.PaginatedUsersResponse;
import com.olivelover.vela.domain.admin.dto.UpdateUserRoleRequest;
import com.olivelover.vela.domain.admin.dto.UpdateUserStatusRequest;
import com.olivelover.vela.domain.admin.service.AdminUserService;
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

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 핵심 로직 테스트 25호 — AdminShopControllerTest와 동일한 이유로 클래스 레벨
// @PreAuthorize("hasRole('SUPER_ADMIN')") 권한을 고정한다. principal.getUserId()를 액터로
// 그대로 넘기는지(자기잠금 방지 가드가 서비스에서 동작하려면 필수)도 같이 확인.
@WebMvcTest(AdminUserController.class)
@Import(SecurityConfig.class)
class AdminUserControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private AdminUserService adminUserService;
    @MockitoBean private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();
    private final UUID actorUserId = UUID.randomUUID();
    private final UUID targetUserId = UUID.randomUUID();

    private RequestPostProcessor asAdmin() {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, Role.SUPER_ADMIN, actorUserId);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private AdminUserResponse sampleResponse(Role role, boolean isActive) {
        return new AdminUserResponse(targetUserId, "사장", "owner@vela.test", "010", role, "EMAIL", null, isActive, OffsetDateTime.now());
    }

    // ADM-USER-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 목록조회는_SUPER_ADMIN이_아니면_거부한다(Role role) throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/users").with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
    }

    // ADM-USER-C02
    @Test
    void 목록조회는_SUPER_ADMIN이면_허용한다() throws Exception {
        PaginatedUsersResponse response = new PaginatedUsersResponse(List.of(sampleResponse(Role.OWNER, true)), 1, 0, 15);
        when(adminUserService.list(0, 15, null, null, null)).thenReturn(response);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/users").with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    // ADM-USER-C03
    @Test
    void 역할변경은_principal의_userId를_액터로_넘긴다() throws Exception {
        when(adminUserService.updateRole(eq(targetUserId), eq(Role.SUPER_ADMIN), eq(actorUserId)))
                .thenReturn(sampleResponse(Role.SUPER_ADMIN, true));
        UpdateUserRoleRequest request = new UpdateUserRoleRequest(Role.SUPER_ADMIN);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/admin/users/" + targetUserId + "/role")
                        .with(asAdmin())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("SUPER_ADMIN"));
    }

    // ADM-USER-C04
    @Test
    void 역할변경은_역할이_비어있으면_400() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/admin/users/" + targetUserId + "/role")
                        .with(asAdmin())
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // ADM-USER-C05
    @Test
    void 상태변경은_principal의_userId를_액터로_넘긴다() throws Exception {
        when(adminUserService.updateStatus(eq(targetUserId), eq(false), eq(actorUserId)))
                .thenReturn(sampleResponse(Role.OWNER, false));
        UpdateUserStatusRequest request = new UpdateUserStatusRequest(false);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/admin/users/" + targetUserId + "/status")
                        .with(asAdmin())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.is_active").value(false));
    }

    // ADM-USER-C06
    @Test
    void 상태변경은_STAFF를_거부한다() throws Exception {
        UpdateUserStatusRequest request = new UpdateUserStatusRequest(false);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/admin/users/" + targetUserId + "/status")
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }
}
