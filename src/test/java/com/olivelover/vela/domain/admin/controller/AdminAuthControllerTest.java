package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.AdminLoginRequest;
import com.olivelover.vela.domain.admin.service.AdminAuthService;
import com.olivelover.vela.domain.auth.dto.LoginResponse;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.global.config.SecurityConfig;
import com.olivelover.vela.global.security.JwtProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 핵심 로직 테스트 30호 — 이 컨트롤러는 인증 없이 호출되는 공개 엔드포인트(로그인 자체니까)라
// 권한 체크는 없고, 입력 검증(@Valid)과 정상 응답만 확인한다.
@WebMvcTest(AdminAuthController.class)
@Import(SecurityConfig.class)
class AdminAuthControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private AdminAuthService adminAuthService;
    @MockitoBean private JwtProvider jwtProvider;

    // ADM-AUTH-C01
    @Test
    void 로그인이_성공하면_200과_토큰을_돌려준다() throws Exception {
        LoginResponse response = new LoginResponse(
                UUID.randomUUID(), UUID.randomUUID(), "운영자", "admin@vela.test", Role.SUPER_ADMIN,
                UUID.randomUUID(), "Vela Admin", "access-token", "refresh-token", null);
        when(adminAuthService.login(any())).thenReturn(response);
        AdminLoginRequest request = new AdminLoginRequest("admin@vela.test", "password1234", "123456");

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/admin/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("SUPER_ADMIN"))
                .andExpect(jsonPath("$.data.access_token").value("access-token"));
    }

    // ADM-AUTH-C02
    @Test
    void TOTP코드가_비어있으면_400() throws Exception {
        AdminLoginRequest request = new AdminLoginRequest("admin@vela.test", "password1234", "");

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/admin/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }
}
