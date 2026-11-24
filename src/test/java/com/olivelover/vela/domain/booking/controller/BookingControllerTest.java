package com.olivelover.vela.domain.booking.controller;

import com.olivelover.vela.domain.booking.dto.BookingResponse;
import com.olivelover.vela.domain.booking.dto.CreateBookingRequest;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.dto.ProcessPaymentRequest;
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.booking.dto.RefundLineItemResponse;
import com.olivelover.vela.domain.booking.dto.UpdateBookingRequest;
import com.olivelover.vela.domain.booking.service.BookingService;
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

// 핵심 로직 테스트 19호 — Booking 10개. 결제/환불은 OWNER/MANAGER/STAFF 전부 허용(돈을 "받는"
// 쪽이라 STAFF도 허용)이지만, 환불(POST /bookings/{id}/refund)과 예약 이력(GET /bookings/history)
// 만 OWNER/MANAGER로 좁힘 — 전자는 "돈이 나가는" 민감한 액션, 후자는 매장 전체 현황이라서.
@WebMvcTest(BookingController.class)
@Import(SecurityConfig.class)
class BookingControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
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

    private BookingResponse sampleResponse() {
        return new BookingResponse(
                UUID.randomUUID(), "20260101001", UUID.randomUUID(), "고객", "010-0000-0000", null, Gender.FEMALE,
                null, null, null, UUID.randomUUID(), "커트", LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(10, 30),
                "confirmed", "메모", 20000, 0, 0, 20000,
                List.of(), List.of(), null, 0, null, 0, 0,
                "사장", null, null, null, null, null, null, null,
                false, List.of(), null, List.of(), List.of(), null
        );
    }

    private RefundLineItemResponse sampleRefundResponse() {
        return new RefundLineItemResponse(UUID.randomUUID(), "CARD", 10000, "사장", "변심", java.time.OffsetDateTime.now());
    }

    // BKG-04-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 생성은_모든_role이_허용된다(Role role) throws Exception {
        when(bookingService.createBooking(eq(shopId), any(), eq(shopUserId))).thenReturn(sampleResponse());
        CreateBookingRequest request = new CreateBookingRequest(
                UUID.randomUUID(), null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(10, 0), null, "메모", null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/bookings")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));
    }

    // BKG-04-C02
    @Test
    void 생성시_고객을_안_고르면_400() throws Exception {
        CreateBookingRequest request = new CreateBookingRequest(
                null, null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(10, 0), null, null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/bookings")
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // BKG-01-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 목록조회는_모든_role이_허용된다(Role role) throws Exception {
        when(bookingService.listBookings(eq(shopId), any(), any())).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/bookings")
                        .param("from", "2026-01-01")
                        .param("to", "2026-01-31")
                        .with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // BKG-02-C01
    @Test
    void 예약이력조회는_STAFF를_거부한다() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/bookings/history").with(as(Role.STAFF)))
                .andExpect(status().isForbidden());
    }

    // BKG-02-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 예약이력조회는_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        when(bookingService.listAllForShop(shopId)).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/bookings/history").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // BKG-03-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 수납이력조회는_모든_role이_허용된다(Role role) throws Exception {
        when(bookingService.listPaymentHistoryForShop(shopId)).thenReturn(List.of(sampleResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/bookings/payment-history").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // BKG-05-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 수정은_모든_role이_허용된다(Role role) throws Exception {
        UUID bookingId = UUID.randomUUID();
        when(bookingService.updateBooking(eq(shopId), eq(bookingId), any(), eq(shopUserId))).thenReturn(sampleResponse());
        UpdateBookingRequest request = new UpdateBookingRequest(
                null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(14, 0), null, "confirmed", "메모", 20000, 10000);

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/bookings/" + bookingId)
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    // BKG-07-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 결제등록은_모든_role이_허용된다(Role role) throws Exception {
        UUID bookingId = UUID.randomUUID();
        when(bookingService.processPayment(eq(shopId), eq(bookingId), any(), eq(shopUserId))).thenReturn(sampleResponse());
        ProcessPaymentRequest request = new ProcessPaymentRequest(
                20000, 0, List.of(new PaymentLineItemRequest("CARD", 20000)), null, null, null, null, null, null, null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/bookings/" + bookingId + "/payments")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    // BKG-08-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 결제내역조회는_모든_role이_허용된다(Role role) throws Exception {
        UUID bookingId = UUID.randomUUID();
        when(bookingService.listPayments(shopId, bookingId)).thenReturn(List.of());

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/bookings/" + bookingId + "/payments").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    // BKG-09-C01
    @Test
    void 환불은_STAFF를_거부한다() throws Exception {
        UUID bookingId = UUID.randomUUID();
        ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 10000)), null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/bookings/" + bookingId + "/refund")
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // BKG-09-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 환불은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        UUID bookingId = UUID.randomUUID();
        when(bookingService.refundBooking(eq(shopId), eq(bookingId), any(), eq(shopUserId))).thenReturn(sampleResponse());
        ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 10000)), null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/bookings/" + bookingId + "/refund")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    // BKG-10-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 환불내역조회는_모든_role이_허용된다(Role role) throws Exception {
        UUID bookingId = UUID.randomUUID();
        when(bookingService.listRefunds(shopId, bookingId)).thenReturn(List.of(sampleRefundResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/bookings/" + bookingId + "/refunds").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // BKG-06-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 삭제는_모든_role이_허용된다(Role role) throws Exception {
        UUID bookingId = UUID.randomUUID();

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/bookings/" + bookingId).with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
