package com.olivelover.vela.domain.subscription.controller;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionItemResponse;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionOverviewResponse;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionResponse;
import com.olivelover.vela.domain.subscription.dto.SubscriptionRefundLineItemResponse;
import com.olivelover.vela.domain.subscription.dto.UpdateCustomerSubscriptionItemRequest;
import com.olivelover.vela.domain.subscription.dto.UpdateCustomerSubscriptionRequest;
import com.olivelover.vela.domain.subscription.entity.CycleUnit;
import com.olivelover.vela.domain.subscription.entity.SubscriptionItemType;
import com.olivelover.vela.domain.subscription.service.CustomerSubscriptionService;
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

// 핵심 로직 테스트 11호 — GET /subscriptions(listAll, 전 role),
// PATCH /subscriptions/{id}(updateExpiry)·PATCH /subscriptions/items/{id}(adjustItemRemaining,
// 둘 다 OWNER/MANAGER만), POST .../refund(OWNER/MANAGER만), GET .../refunds(전 role) 고정.
@WebMvcTest(CustomerSubscriptionController.class)
@Import(SecurityConfig.class)
class CustomerSubscriptionControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private CustomerSubscriptionService customerSubscriptionService;
    @MockitoBean
    private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private CustomerSubscriptionOverviewResponse sampleOverviewResponse() {
        return new CustomerSubscriptionOverviewResponse(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "고객", "010-0000-0000",
                "포인트구독", null, null, SubscriptionItemType.AMOUNT, null, 10000, CycleUnit.MONTH,
                false, null, null, 8000, OffsetDateTime.now().plusMonths(1),
                30000, "CARD", OffsetDateTime.now(), OffsetDateTime.now().plusMonths(1), false,
                "사장", null, false, null
        );
    }

    private CustomerSubscriptionResponse sampleSubscriptionResponse() {
        return new CustomerSubscriptionResponse(
                UUID.randomUUID(), "포인트구독", 30000, "CARD",
                OffsetDateTime.now(), OffsetDateTime.now().plusMonths(3), false,
                List.of(), null, false, null
        );
    }

    private CustomerSubscriptionItemResponse sampleItemResponse() {
        return new CustomerSubscriptionItemResponse(
                UUID.randomUUID(), null, "포인트", SubscriptionItemType.AMOUNT,
                null, 10000, CycleUnit.MONTH, false, null, null, 8000, OffsetDateTime.now().plusMonths(1)
        );
    }

    // SUB-05-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 매장_전체_조회는_모든_role이_허용된다(Role role) throws Exception {
        when(customerSubscriptionService.listAllForShop(shopId)).thenReturn(List.of(sampleOverviewResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/subscriptions").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // SUB-06-C01
    @Test
    void 유효기간_조정은_STAFF를_거부한다() throws Exception {
        UpdateCustomerSubscriptionRequest request = new UpdateCustomerSubscriptionRequest(OffsetDateTime.now().plusMonths(1));

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/subscriptions/" + UUID.randomUUID())
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // SUB-06-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 유효기간_조정은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        when(customerSubscriptionService.updateExpiry(eq(shopId), any(), any(), eq(shopUserId))).thenReturn(sampleSubscriptionResponse());
        UpdateCustomerSubscriptionRequest request = new UpdateCustomerSubscriptionRequest(OffsetDateTime.now().plusMonths(1));

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/subscriptions/" + UUID.randomUUID())
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    // SUB-06-C03
    @Test
    void 유효기간이_비어있으면_400() throws Exception {
        String body = "{}";

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/subscriptions/" + UUID.randomUUID())
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // SUB-07-C01
    @Test
    void 항목_조정은_STAFF를_거부한다() throws Exception {
        UpdateCustomerSubscriptionItemRequest request = new UpdateCustomerSubscriptionItemRequest(5000);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/subscriptions/items/" + UUID.randomUUID())
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // SUB-07-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 항목_조정은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        when(customerSubscriptionService.adjustItemRemaining(eq(shopId), any(), any(), eq(shopUserId))).thenReturn(sampleItemResponse());
        UpdateCustomerSubscriptionItemRequest request = new UpdateCustomerSubscriptionItemRequest(5000);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/subscriptions/items/" + UUID.randomUUID())
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    // SUB-08-C01
    @Test
    void 환불은_STAFF를_거부한다() throws Exception {
        ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 10000)), null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/subscriptions/" + UUID.randomUUID() + "/refund")
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // SUB-08-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 환불은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        when(customerSubscriptionService.refund(eq(shopId), any(), any(), eq(shopUserId))).thenReturn(List.of(sampleOverviewResponse()));
        ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 10000)), null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/subscriptions/" + UUID.randomUUID() + "/refund")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // SUB-09-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 환불내역_조회는_모든_role이_허용된다(Role role) throws Exception {
        SubscriptionRefundLineItemResponse refundLine = new SubscriptionRefundLineItemResponse(
                UUID.randomUUID(), "CARD", 10000, "사장", null, OffsetDateTime.now());
        when(customerSubscriptionService.listRefunds(eq(shopId), any())).thenReturn(List.of(refundLine));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/subscriptions/" + UUID.randomUUID() + "/refunds").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }
}
