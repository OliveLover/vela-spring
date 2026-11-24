package com.olivelover.vela.domain.consultation.controller;

import com.olivelover.vela.domain.consultation.dto.ConsultationResponse;
import com.olivelover.vela.domain.consultation.dto.CreateConsultationRequest;
import com.olivelover.vela.domain.consultation.dto.UpdateConsultationRequest;
import com.olivelover.vela.domain.consultation.service.ConsultationService;
import com.olivelover.vela.domain.customer.entity.Gender;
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

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 핵심 로직 테스트 17호 — 상담 4개, 전부 OWNER/MANAGER/STAFF 전 role 허용(거부할 role이 없어
// 403 케이스 없음) + 유효성 검증만 고정.
@WebMvcTest(ConsultationController.class)
@Import(SecurityConfig.class)
class ConsultationControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private ConsultationService consultationService;
    @MockitoBean
    private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private ConsultationResponse sampleResponse() {
        return new ConsultationResponse(
                UUID.randomUUID(), UUID.randomUUID(), "고객", "010-0000-0000", null, Gender.FEMALE,
                null, null, null, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30),
                "confirmed", "메모", "사장", null, null
        );
    }

    // CONSULT-01-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 생성은_모든_role이_허용된다(Role role) throws Exception {
        when(consultationService.createConsultation(eq(shopId), any(), eq(shopUserId))).thenReturn(sampleResponse());
        CreateConsultationRequest request = new CreateConsultationRequest(
                UUID.randomUUID(), null, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30), "메모");

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/consultations")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));
    }

    // CONSULT-01-C02
    @Test
    void 생성시_고객을_안_고르면_400() throws Exception {
        CreateConsultationRequest request = new CreateConsultationRequest(
                null, null, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30), null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/consultations")
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // CONSULT-02-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 목록조회는_모든_role이_허용된다(Role role) throws Exception {
        when(consultationService.listConsultations(eq(shopId), any(), any())).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/consultations")
                        .param("from", "2026-01-01")
                        .param("to", "2026-01-31")
                        .with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // CONSULT-03-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 수정은_모든_role이_허용된다(Role role) throws Exception {
        UUID consultationId = UUID.randomUUID();
        when(consultationService.updateConsultation(eq(shopId), eq(consultationId), any(), eq(shopUserId))).thenReturn(sampleResponse());
        UpdateConsultationRequest request = new UpdateConsultationRequest(
                null, LocalDate.now(), LocalTime.of(11, 0), LocalTime.of(11, 30), "confirmed", "수정메모");

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/consultations/" + consultationId)
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    // CONSULT-03-C02
    @Test
    void 수정시_상태가_없으면_400() throws Exception {
        UUID consultationId = UUID.randomUUID();
        String body = """
                {"date":"2026-01-01","start_time":"11:00","end_time":"11:30"}
                """;

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/consultations/" + consultationId)
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // CONSULT-04-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 삭제는_모든_role이_허용된다(Role role) throws Exception {
        UUID consultationId = UUID.randomUUID();

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/consultations/" + consultationId).with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
