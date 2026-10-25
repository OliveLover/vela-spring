package com.olivelover.vela.global.security;

import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

// 토큰이 없거나 유효하지 않은 요청이 인증 필요한 엔드포인트에 닿으면 여기로 옴. Spring
// Security 기본 엔트리포인트(Http403ForbiddenEntryPoint)는 401이 아니라 403+빈 바디를
// 주는데, 프론트의 "401이면 refresh 후 1회 재시도" 로직이 401만 체크해서 이 안전망이
// 걸리지 않는 문제가 있었음 — 명시적으로 401+에러 바디를 내려주도록 고침(2026-10-25)
@Component
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) throws IOException {
        ErrorCode code = ErrorCode.INVALID_TOKEN;
        response.setStatus(code.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(
                objectMapper.writeValueAsString(ApiResponse.error(code.name(), code.getMessage())));
    }
}
