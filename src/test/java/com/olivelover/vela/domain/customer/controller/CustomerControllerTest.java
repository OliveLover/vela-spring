package com.olivelover.vela.domain.customer.controller;

import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.service.BookingService;
import com.olivelover.vela.domain.customer.dto.AddCreditRequest;
import com.olivelover.vela.domain.customer.dto.BlacklistCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CreateCustomerRequest;
import com.olivelover.vela.domain.customer.dto.CreditTransactionOverviewResponse;
import com.olivelover.vela.domain.customer.dto.CreditTransactionResponse;
import com.olivelover.vela.domain.customer.dto.CustomerResponse;
import com.olivelover.vela.domain.customer.dto.UpdateCustomerRequest;
import com.olivelover.vela.domain.customer.service.CustomerService;
import com.olivelover.vela.domain.membership.dto.CustomerMembershipResponse;
import com.olivelover.vela.domain.membership.dto.MembershipTransactionResponse;
import com.olivelover.vela.domain.membership.dto.PurchaseMembershipRequest;
import com.olivelover.vela.domain.membership.entity.MembershipType;
import com.olivelover.vela.domain.membership.service.CustomerMembershipService;
import com.olivelover.vela.domain.subscription.dto.CustomerSubscriptionResponse;
import com.olivelover.vela.domain.subscription.dto.PurchaseSubscriptionRequest;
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

// 핵심 로직 테스트 4호 — /customers/{id}/subscriptions 3개(구매/목록/항목별 거래내역)는 셋 다
// OWNER/MANAGER/STAFF 전부 허용이라(ServiceController와 달리 거부할 role이 없음), 여기서는
// role 전부가 실제로 통과하는지 + 유효성 검증(@Valid)이 걸리는지만 고정. 소유권/금액 로직은
// CustomerSubscriptionServiceTest가 이미 커버함.
@WebMvcTest(CustomerController.class)
@Import(SecurityConfig.class)
class CustomerControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private CustomerService customerService;
    @MockitoBean
    private CustomerMembershipService customerMembershipService;
    @MockitoBean
    private CustomerSubscriptionService customerSubscriptionService;
    @MockitoBean
    private BookingService bookingService;
    @MockitoBean
    private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private CustomerSubscriptionResponse sampleResponse() {
        return new CustomerSubscriptionResponse(
                UUID.randomUUID(), "구독권", 10000, "CARD",
                OffsetDateTime.now(), OffsetDateTime.now().plusMonths(1), false,
                List.of(), null, false, null
        );
    }

    private CustomerResponse sampleCustomerResponse() {
        return new CustomerResponse(
                UUID.randomUUID(), "고객", "010-0000-0000", null, null, null,
                0, 0, 0, 0, 0, 0, 0, null, false, null,
                OffsetDateTime.now(), "사장", null
        );
    }

    private CreditTransactionResponse sampleCreditTransactionResponse() {
        return new CreditTransactionResponse(
                UUID.randomUUID(), null, 10000, 10000, "선결제 충전", "CARD", OffsetDateTime.now()
        );
    }

    private CreditTransactionOverviewResponse sampleCreditTransactionOverviewResponse() {
        return new CreditTransactionOverviewResponse(
                UUID.randomUUID(), UUID.randomUUID(), "고객", "010-0000-0000",
                10000, 10000, "CARD", "선결제 충전", null, OffsetDateTime.now()
        );
    }

    private CustomerMembershipResponse sampleMembershipResponse() {
        return new CustomerMembershipResponse(
                UUID.randomUUID(), "토탈회원권", MembershipType.AMOUNT, null, null,
                100000, 80000, null, null, 100000, "CARD",
                OffsetDateTime.now(), OffsetDateTime.now().plusDays(30), false,
                null, false, null
        );
    }

    private MembershipTransactionResponse sampleMembershipTransactionResponse() {
        return new MembershipTransactionResponse(
                UUID.randomUUID(), null, 100000, 100000, "회원권 구매", OffsetDateTime.now()
        );
    }

    // CUST-14-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 구독_구매는_모든_role이_허용된다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        when(customerSubscriptionService.purchase(eq(shopId), eq(customerId), any(), any())).thenReturn(sampleResponse());
        PurchaseSubscriptionRequest request = new PurchaseSubscriptionRequest(
                UUID.randomUUID(), List.of(new PaymentLineItemRequest("CARD", 10000)), null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/customers/" + customerId + "/subscriptions")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.price_paid").value(10000));
    }

    // CUST-14-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 결제내역이_비어있으면_role과_무관하게_400(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        PurchaseSubscriptionRequest request = new PurchaseSubscriptionRequest(UUID.randomUUID(), List.of(), null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/customers/" + customerId + "/subscriptions")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // CUST-15-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 구독_목록조회는_모든_role이_허용된다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        when(customerSubscriptionService.listSubscriptions(shopId, customerId)).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/customers/" + customerId + "/subscriptions").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // CUST-16-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 항목별_거래내역_조회는_모든_role이_허용된다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID subscriptionId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        when(customerSubscriptionService.listItemTransactions(shopId, customerId, subscriptionId, itemId)).thenReturn(List.of());

        mockMvc.perform(MockMvcRequestBuilders.get(
                        "/api/v1/customers/" + customerId + "/subscriptions/" + subscriptionId + "/items/" + itemId + "/transactions")
                        .with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    // CUST-01-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 고객_목록조회는_모든_role이_허용된다(Role role) throws Exception {
        when(customerService.listCustomers(shopId)).thenReturn(List.of(sampleCustomerResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/customers").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // CUST-02-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 고객_생성은_모든_role이_허용된다(Role role) throws Exception {
        when(customerService.createCustomer(eq(shopId), any(), eq(shopUserId))).thenReturn(sampleCustomerResponse());
        CreateCustomerRequest request = new CreateCustomerRequest("새고객", "010-1111-2222", null, null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/customers")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));
    }

    // CUST-02-C02
    @Test
    void 고객_생성시_이름이_없으면_400() throws Exception {
        CreateCustomerRequest request = new CreateCustomerRequest("", "010-1111-2222", null, null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/customers")
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // CUST-03-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 고객_수정은_모든_role이_허용된다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        when(customerService.updateCustomer(eq(shopId), eq(customerId), any(), eq(shopUserId))).thenReturn(sampleCustomerResponse());
        UpdateCustomerRequest request = new UpdateCustomerRequest("변경이름", "010-0000-0000", null, null, null);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/customers/" + customerId)
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    // CUST-04-C01
    @Test
    void 고객_삭제는_STAFF를_거부한다() throws Exception {
        UUID customerId = UUID.randomUUID();

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/customers/" + customerId).with(as(Role.STAFF)))
                .andExpect(status().isForbidden());
    }

    // CUST-04-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 고객_삭제는_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/customers/" + customerId).with(as(role)))
                .andExpect(status().isNoContent());
    }

    // CUST-05-C01
    @Test
    void 블랙리스트_등록은_STAFF를_거부한다() throws Exception {
        UUID customerId = UUID.randomUUID();
        BlacklistCustomerRequest request = new BlacklistCustomerRequest(true, "노쇼 반복");

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/customers/" + customerId + "/blacklist")
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // CUST-05-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 블랙리스트_등록은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        when(customerService.updateBlacklist(eq(shopId), eq(customerId), any(), eq(shopUserId))).thenReturn(sampleCustomerResponse());
        BlacklistCustomerRequest request = new BlacklistCustomerRequest(true, "노쇼 반복");

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/customers/" + customerId + "/blacklist")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    // CUST-06-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 크레딧_거래내역_조회는_모든_role이_허용된다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        when(customerService.listCreditTransactions(shopId, customerId)).thenReturn(List.of(sampleCreditTransactionResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/customers/" + customerId + "/credit-transactions").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // CUST-07-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 선결제_충전은_모든_role이_허용된다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        when(customerService.addCredit(eq(shopId), eq(customerId), any(), any())).thenReturn(sampleCustomerResponse());
        AddCreditRequest request = new AddCreditRequest(List.of(new PaymentLineItemRequest("CARD", 10000)), null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/customers/" + customerId + "/credit")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    // CUST-07-C02
    @Test
    void 선결제_충전시_결제내역이_비어있으면_400() throws Exception {
        UUID customerId = UUID.randomUUID();
        AddCreditRequest request = new AddCreditRequest(List.of(), null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/customers/" + customerId + "/credit")
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // CUST-08-C01
    @Test
    void 매장_선결제_충전내역_조회는_STAFF를_거부한다() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/customers/credit-topups").with(as(Role.STAFF)))
                .andExpect(status().isForbidden());
    }

    // CUST-08-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 매장_선결제_충전내역_조회는_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        when(customerService.listCreditTopUpsForShop(shopId)).thenReturn(List.of(sampleCreditTransactionOverviewResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/customers/credit-topups").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // CUST-09-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 예약_목록조회는_모든_role이_허용된다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        when(bookingService.listBookingsByCustomer(shopId, customerId)).thenReturn(List.of());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/customers/" + customerId + "/bookings").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    // CUST-10-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 결제이력_조회는_모든_role이_허용된다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        when(bookingService.listPaymentHistoryForCustomer(shopId, customerId)).thenReturn(List.of());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/customers/" + customerId + "/payment-history").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    // CUST-11-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 회원권_구매는_모든_role이_허용된다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        when(customerMembershipService.purchase(eq(shopId), eq(customerId), any(), any())).thenReturn(sampleMembershipResponse());
        PurchaseMembershipRequest request = new PurchaseMembershipRequest(
                UUID.randomUUID(), List.of(new PaymentLineItemRequest("CARD", 100000)), null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/customers/" + customerId + "/memberships")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.price_paid").value(100000));
    }

    // CUST-11-C02
    @Test
    void 회원권_구매시_상품을_안_고르면_400() throws Exception {
        UUID customerId = UUID.randomUUID();
        PurchaseMembershipRequest request = new PurchaseMembershipRequest(
                null, List.of(new PaymentLineItemRequest("CARD", 100000)), null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/customers/" + customerId + "/memberships")
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // CUST-12-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 회원권_목록조회는_모든_role이_허용된다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        when(customerMembershipService.listMemberships(shopId, customerId)).thenReturn(List.of(sampleMembershipResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/customers/" + customerId + "/memberships").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // CUST-13-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 회원권_거래내역_조회는_모든_role이_허용된다(Role role) throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        when(customerMembershipService.listTransactions(shopId, customerId, membershipId))
                .thenReturn(List.of(sampleMembershipTransactionResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get(
                        "/api/v1/customers/" + customerId + "/memberships/" + membershipId + "/transactions")
                        .with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }
}
