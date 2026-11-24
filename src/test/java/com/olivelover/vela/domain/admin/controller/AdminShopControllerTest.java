package com.olivelover.vela.domain.admin.controller;

import com.olivelover.vela.domain.admin.dto.AdminShopResponse;
import com.olivelover.vela.domain.admin.dto.AdminShopStaffResponse;
import com.olivelover.vela.domain.admin.dto.PaginatedShopsResponse;
import com.olivelover.vela.domain.admin.dto.UpdateShopRequest;
import com.olivelover.vela.domain.admin.service.AdminShopService;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.global.config.SecurityConfig;
import com.olivelover.vela.global.security.CustomUserDetails;
import com.olivelover.vela.global.security.JwtProvider;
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

// 핵심 로직 테스트 24호 — 이 컨트롤러는 클래스 레벨 @PreAuthorize("hasRole('SUPER_ADMIN')")라
// OWNER/MANAGER/STAFF는 전부 거부돼야 함(일반 매장 사용자가 다른 매장 데이터를 보는 사고를
// 막는 가장 바깥쪽 방어선).
@WebMvcTest(AdminShopController.class)
@Import(SecurityConfig.class)
class AdminShopControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @MockitoBean private AdminShopService adminShopService;
    @MockitoBean private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private AdminShopResponse sampleResponse() {
        return new AdminShopResponse(shopId, "테스트샵", "test-shop", null, null, "사장",
                null, null, null, null, null, null, null, true, OffsetDateTime.now());
    }

    // ADM-SHOP-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 목록조회는_SUPER_ADMIN이_아니면_거부한다(Role role) throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/shops").with(as(role)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
    }

    // ADM-SHOP-C02
    @org.junit.jupiter.api.Test
    void 목록조회는_SUPER_ADMIN이면_허용한다() throws Exception {
        PaginatedShopsResponse response = new PaginatedShopsResponse(List.of(sampleResponse()), 1, 0, 15);
        when(adminShopService.list(0, 15, null, null)).thenReturn(response);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/shops").with(as(Role.SUPER_ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    // ADM-SHOP-C03
    @org.junit.jupiter.api.Test
    void 수정은_SUPER_ADMIN이면_허용한다() throws Exception {
        when(adminShopService.update(eq(shopId), any(), any())).thenReturn(sampleResponse());
        UpdateShopRequest request = new UpdateShopRequest("테스트샵", true, null, null, null, null, null, null, null);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/admin/shops/" + shopId)
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("테스트샵"));
    }

    // ADM-SHOP-C04
    @org.junit.jupiter.api.Test
    void 수정시_매장명이_비어있으면_400() throws Exception {
        UpdateShopRequest request = new UpdateShopRequest(" ", true, null, null, null, null, null, null, null);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/admin/shops/" + shopId)
                        .with(as(Role.SUPER_ADMIN))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // ADM-SHOP-C05
    @org.junit.jupiter.api.Test
    void 직원목록조회는_MANAGER를_거부한다() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/shops/" + shopId + "/staff").with(as(Role.MANAGER)))
                .andExpect(status().isForbidden());
    }

    // ADM-SHOP-C06
    @org.junit.jupiter.api.Test
    void 직원목록조회는_SUPER_ADMIN이면_허용한다() throws Exception {
        AdminShopStaffResponse staff = new AdminShopStaffResponse(
                UUID.randomUUID(), "사장", "owner@vela.test", "010", Role.OWNER, true, OffsetDateTime.now());
        when(adminShopService.listStaff(shopId)).thenReturn(List.of(staff));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/shops/" + shopId + "/staff").with(as(Role.SUPER_ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("사장"));
    }
}
