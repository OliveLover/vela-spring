package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.MaintenanceStatusResponse;
import com.olivelover.vela.domain.admin.dto.UpdateMaintenanceRequest;
import com.olivelover.vela.domain.admin.service.AdminSettingsService;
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

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 핵심 로직 테스트 31호 — 점검모드. GET은 로그인 화면에서도 봐야 해서 공개, PUT만 SUPER_ADMIN
// 전용이라는 비대칭 권한이 핵심 확인 지점.
@WebMvcTest(AdminSettingsController.class)
@Import(SecurityConfig.class)
class AdminSettingsControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private AdminSettingsService adminSettingsService;
    @MockitoBean private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    // ADM-SET-C01
    @Test
    void 점검상태_조회는_인증_없이도_허용한다() throws Exception {
        when(adminSettingsService.getMaintenanceStatus()).thenReturn(new MaintenanceStatusResponse(false, ""));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/settings/maintenance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));
    }

    // ADM-SET-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 점검상태_변경은_SUPER_ADMIN이_아니면_거부한다(Role role) throws Exception {
        UpdateMaintenanceRequest request = new UpdateMaintenanceRequest(true, "점검 중");

        mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/admin/settings/maintenance")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // ADM-SET-C03
    @Test
    void 점검상태_변경은_SUPER_ADMIN이면_허용한다() throws Exception {
        when(adminSettingsService.updateMaintenanceStatus(any(), any())).thenReturn(new MaintenanceStatusResponse(true, "점검 중"));
        UpdateMaintenanceRequest request = new UpdateMaintenanceRequest(true, "점검 중");

        mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/admin/settings/maintenance")
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true));
    }
}
