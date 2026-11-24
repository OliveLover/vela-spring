package com.olivelover.vela.domain.service.controller;

import com.olivelover.vela.domain.service.dto.CreateServiceRequest;
import com.olivelover.vela.domain.service.dto.ServiceResponse;
import com.olivelover.vela.domain.service.dto.UpdateServiceRequest;
import com.olivelover.vela.domain.service.service.ServiceService;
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

// 핵심 로직 테스트 2호 — @PreAuthorize 권한 설정 자체가 이 세션에서 두 번이나 실수로 어긋났던
// 지점(MANAGER가 직원 등록을 못 하던 버그, STAFF 대시보드 권한 누락)이라, "이 엔드포인트는 어느
// role이 호출 가능한가"를 컨트롤러 단위로 고정해두는 회귀 테스트. 서비스 레이어는 전부 mock —
// 비즈니스 로직은 ServiceServiceTest가 이미 커버함.
// 운영 SecurityConfig를 그대로 가져옴(CSRF 비활성화·stateless·@EnableMethodSecurity 전부 포함) —
// 직접 재현하려다 CSRF 기본값(POST/PATCH/DELETE 전부 403) 때문에 한 번 틀렸던 적이 있어서,
// 슬라이스에서도 운영과 동일한 보안 설정을 그대로 쓰는 쪽으로 정리함
@WebMvcTest(ServiceController.class)
@Import(SecurityConfig.class)
class ServiceControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private ServiceService serviceService;
    // JwtAuthenticationFilter(OncePerRequestFilter)가 @WebMvcTest 슬라이스에 자동으로 끼워져서
    // JwtProvider 빈이 없으면 컨텍스트 로딩 자체가 실패함 — 인증은 아래 as()로 직접 주입하므로
    // 이 필터는 이번 테스트에서 실질적으로 아무 일도 안 함(Authorization 헤더를 안 보내서)
    @MockitoBean
    private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private ServiceResponse sampleResponse() {
        return new ServiceResponse(UUID.randomUUID(), "커트", 20000, 30, true, OffsetDateTime.now(), "사장", "사장");
    }

    // SVC-01-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 목록조회는_모든_role이_허용된다(Role role) throws Exception {
        when(serviceService.listServices(shopId)).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/services").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // SVC-02-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 생성은_OWNER_MANAGER만_허용한다(Role role) throws Exception {
        when(serviceService.createService(eq(shopId), any(), eq(shopUserId))).thenReturn(sampleResponse());
        CreateServiceRequest request = new CreateServiceRequest("커트", 20000, 30);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/services")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.name").value("커트"));
    }

    // SVC-02-C02
    @Test
    void 생성은_STAFF를_거부한다() throws Exception {
        CreateServiceRequest request = new CreateServiceRequest("커트", 20000, 30);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/services")
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
    }

    // SVC-02-C03
    @Test
    void 생성시_이름이_비어있으면_400() throws Exception {
        CreateServiceRequest request = new CreateServiceRequest(" ", 20000, 30);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/services")
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // SVC-03-C01
    @Test
    void 수정은_STAFF를_거부한다() throws Exception {
        UpdateServiceRequest request = new UpdateServiceRequest("염색", 50000, 90, true);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/services/" + UUID.randomUUID())
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // SVC-03-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 수정은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        when(serviceService.updateService(eq(shopId), any(), any(), eq(shopUserId))).thenReturn(sampleResponse());
        UpdateServiceRequest request = new UpdateServiceRequest("염색", 50000, 90, true);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/services/" + UUID.randomUUID())
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    // SVC-04-C01
    @Test
    void 삭제는_STAFF를_거부한다() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/services/" + UUID.randomUUID())
                        .with(as(Role.STAFF)))
                .andExpect(status().isForbidden());
    }

    // SVC-04-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 삭제는_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/services/" + UUID.randomUUID())
                        .with(as(role)))
                .andExpect(status().isNoContent());
    }
}
