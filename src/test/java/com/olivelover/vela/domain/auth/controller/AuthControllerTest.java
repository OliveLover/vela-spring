package com.olivelover.vela.domain.auth.controller;

import com.olivelover.vela.domain.auth.dto.LoginRequest;
import com.olivelover.vela.domain.auth.dto.LoginResponse;
import com.olivelover.vela.domain.auth.dto.ReissueRequest;
import com.olivelover.vela.domain.auth.dto.ReissueResponse;
import com.olivelover.vela.domain.auth.service.AuthService;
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

// 핵심 로직 테스트 22호 — auth/login·auth/reissue 2개만 다룸(signup/check-email/logout은 범위 밖).
// 둘 다 SecurityConfig에서 permitAll이라 인증 없이 호출되는 것과 @Valid 검증만 고정 — 멀티샵
// role 분기 등 실제 로직은 AuthServiceTest가 이미 커버함.
@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private JwtProvider jwtProvider;

    private LoginResponse sampleLoginResponse() {
        return new LoginResponse(
                UUID.randomUUID(), UUID.randomUUID(), "사장", "owner@vela.test", Role.OWNER,
                UUID.randomUUID(), "테스트샵", "access-token", "refresh-token", null
        );
    }

    // AUTH-03-C01
    @Test
    void 로그인에_성공하면_200과_토큰을_반환한다() throws Exception {
        when(authService.login(any())).thenReturn(sampleLoginResponse());
        LoginRequest request = new LoginRequest("owner@vela.test", "password1234", null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.access_token").value("access-token"))
                .andExpect(jsonPath("$.data.role").value("OWNER"));
    }

    // AUTH-03-C02
    @Test
    void 이메일이_비어있으면_400() throws Exception {
        LoginRequest request = new LoginRequest("", "password1234", null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // AUTH-03-C03
    @Test
    void 비밀번호가_비어있으면_400() throws Exception {
        LoginRequest request = new LoginRequest("owner@vela.test", "", null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // AUTH-04-C01
    @Test
    void 재발급에_성공하면_200과_새_토큰을_반환한다() throws Exception {
        when(authService.reissue(any())).thenReturn(new ReissueResponse("new-access-token", "new-refresh-token"));
        ReissueRequest request = new ReissueRequest("old-refresh-token");

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/reissue")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.access_token").value("new-access-token"));
    }

    // AUTH-04-C02
    @Test
    void refresh_token이_비어있으면_400() throws Exception {
        ReissueRequest request = new ReissueRequest("");

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/reissue")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }
}
