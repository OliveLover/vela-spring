package com.olivelover.vela.domain.membership.controller;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.membership.dto.CustomerMembershipOverviewResponse;
import com.olivelover.vela.domain.membership.dto.MembershipRefundLineItemResponse;
import com.olivelover.vela.domain.membership.dto.UpdateCustomerMembershipRequest;
import com.olivelover.vela.domain.membership.entity.MembershipType;
import com.olivelover.vela.domain.membership.service.CustomerMembershipService;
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

// 핵심 로직 테스트 8호 — GET /memberships(listAll, 전 role), PATCH /memberships/{id}
// (adjust, OWNER/MANAGER만), POST .../refund(OWNER/MANAGER만), GET .../refunds(전 role) 고정.
@WebMvcTest(CustomerMembershipController.class)
@Import(SecurityConfig.class)
class CustomerMembershipControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private CustomerMembershipService customerMembershipService;
    @MockitoBean
    private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private CustomerMembershipOverviewResponse sampleResponse() {
        return new CustomerMembershipOverviewResponse(
                UUID.randomUUID(), UUID.randomUUID(), "고객", "010-0000-0000",
                "토탈회원권", MembershipType.AMOUNT, null, null,
                100000, 80000, null, null, 100000, "CARD",
                OffsetDateTime.now(), OffsetDateTime.now().plusDays(30), false,
                "사장", null, false, null
        );
    }

    // MBR-05-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 매장_전체_조회는_모든_role이_허용된다(Role role) throws Exception {
        when(customerMembershipService.listAllForShop(shopId)).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/memberships").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // MBR-06-C01
    @Test
    void 조정은_STAFF를_거부한다() throws Exception {
        UpdateCustomerMembershipRequest request = new UpdateCustomerMembershipRequest(OffsetDateTime.now(), 50000);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/memberships/" + UUID.randomUUID())
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // MBR-06-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 조정은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        when(customerMembershipService.adjust(eq(shopId), any(), any(), eq(shopUserId))).thenReturn(sampleResponse());
        UpdateCustomerMembershipRequest request = new UpdateCustomerMembershipRequest(OffsetDateTime.now(), 50000);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/memberships/" + UUID.randomUUID())
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    // MBR-07-C01
    @Test
    void 환불은_STAFF를_거부한다() throws Exception {
        ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 10000)), null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/memberships/" + UUID.randomUUID() + "/refund")
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // MBR-07-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 환불은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        when(customerMembershipService.refund(eq(shopId), any(), any(), eq(shopUserId))).thenReturn(sampleResponse());
        ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 10000)), null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/memberships/" + UUID.randomUUID() + "/refund")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    // MBR-08-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 환불내역_조회는_모든_role이_허용된다(Role role) throws Exception {
        MembershipRefundLineItemResponse refundLine = new MembershipRefundLineItemResponse(
                UUID.randomUUID(), "CARD", 10000, "사장", null, OffsetDateTime.now());
        when(customerMembershipService.listRefunds(eq(shopId), any())).thenReturn(List.of(refundLine));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/memberships/" + UUID.randomUUID() + "/refunds").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }
}
