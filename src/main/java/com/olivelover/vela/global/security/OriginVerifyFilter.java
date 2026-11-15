package com.olivelover.vela.global.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

// CloudFront가 오리진(Lightsail)으로 보낼 때만 심어주는 비밀 헤더를 검사 — 이 값이 없으면
// CloudFront를 거치지 않고 인스턴스에 직접 접근한 요청이라는 뜻이라 차단함.
// app.origin-verify-secret이 비어있으면(로컬/개발) 검사 자체를 건너뜀.
@Slf4j
@Component
public class OriginVerifyFilter extends OncePerRequestFilter {

    private static final String HEADER_NAME = "X-Origin-Verify";

    @Value("${app.origin-verify-secret:}")
    private String expectedSecret;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        if (!StringUtils.hasText(expectedSecret)) {
            filterChain.doFilter(request, response);
            return;
        }

        String actual = request.getHeader(HEADER_NAME);
        if (!expectedSecret.equals(actual)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(
                    "{\"success\":false,\"error\":{\"code\":\"FORBIDDEN\",\"message\":\"접근이 거부되었습니다.\"}}"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }
}
