package com.olivelover.vela.domain.staff.controller;

import com.olivelover.vela.domain.staff.dto.CreateStaffRequest;
import com.olivelover.vela.domain.staff.dto.StaffResponse;
import com.olivelover.vela.domain.staff.dto.UpdateStaffRequest;
import com.olivelover.vela.domain.staff.service.StaffService;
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

// 핵심 로직 테스트 15호 — Staff 5개. 생성/수정/삭제는 OWNER/MANAGER만(ServiceController와 동일
// 패턴), 목록(`GET /staff`)도 OWNER/MANAGER만이라 STAFF 거부, `GET /staff/bookable`만 예약
// 담당자 선택용이라 STAFF까지 전부 허용 — 이 차이를 고정하는 게 핵심.
@WebMvcTest(StaffController.class)
@Import(SecurityConfig.class)
class StaffControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private StaffService staffService;
    @MockitoBean
    private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(userId, shopId, role);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private StaffResponse sampleResponse() {
        return new StaffResponse(
                UUID.randomUUID(), UUID.randomUUID(), "직원", "staff@vela.test", "010-0000-0000",
                Role.STAFF, true, OffsetDateTime.now(), "사장", null
        );
    }

    // STAFF-01-C01
    @Test
    void 생성은_STAFF를_거부한다() throws Exception {
        CreateStaffRequest request = new CreateStaffRequest("new@vela.test", "password1234", "새직원", "010-1111-2222", Role.STAFF);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/staff")
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // STAFF-01-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 생성은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        when(staffService.createStaff(eq(shopId), any(), eq(userId))).thenReturn(sampleResponse());
        CreateStaffRequest request = new CreateStaffRequest("new@vela.test", "password1234", "새직원", "010-1111-2222", Role.STAFF);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/staff")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));
    }

    // STAFF-01-C03
    @Test
    void 생성시_이메일_형식이_틀리면_400() throws Exception {
        CreateStaffRequest request = new CreateStaffRequest("not-an-email", "password1234", "새직원", "010-1111-2222", Role.STAFF);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/staff")
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // STAFF-02-C01
    @Test
    void 목록조회는_STAFF를_거부한다() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/staff").with(as(Role.STAFF)))
                .andExpect(status().isForbidden());
    }

    // STAFF-02-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 목록조회는_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        when(staffService.listStaff(shopId)).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/staff").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // STAFF-03-C01
    @ParameterizedTest
    @EnumSource(Role.class)
    void 예약담당자_목록조회는_모든_role이_허용된다(Role role) throws Exception {
        when(staffService.listBookableStaff(shopId)).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/staff/bookable").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // STAFF-04-C01
    @Test
    void 수정은_STAFF를_거부한다() throws Exception {
        UUID shopUserId = UUID.randomUUID();
        UpdateStaffRequest request = new UpdateStaffRequest("변경이름", "010-0000-0000", Role.STAFF, true);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/staff/" + shopUserId)
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // STAFF-04-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 수정은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        UUID shopUserId = UUID.randomUUID();
        when(staffService.updateStaff(eq(shopId), eq(shopUserId), any(), eq(userId))).thenReturn(sampleResponse());
        UpdateStaffRequest request = new UpdateStaffRequest("변경이름", "010-0000-0000", Role.STAFF, true);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/staff/" + shopUserId)
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    // STAFF-04-C03
    @Test
    void 수정시_이름이_없으면_400() throws Exception {
        UUID shopUserId = UUID.randomUUID();
        UpdateStaffRequest request = new UpdateStaffRequest("", "010-0000-0000", Role.STAFF, true);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/staff/" + shopUserId)
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // STAFF-05-C01
    @Test
    void 삭제는_STAFF를_거부한다() throws Exception {
        UUID shopUserId = UUID.randomUUID();

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/staff/" + shopUserId).with(as(Role.STAFF)))
                .andExpect(status().isForbidden());
    }

    // STAFF-05-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 삭제는_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        UUID shopUserId = UUID.randomUUID();

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/staff/" + shopUserId).with(as(role)))
                .andExpect(status().isNoContent());
    }
}
