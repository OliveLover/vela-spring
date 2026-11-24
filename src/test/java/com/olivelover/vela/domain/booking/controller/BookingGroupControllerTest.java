package com.olivelover.vela.domain.booking.controller;

import com.olivelover.vela.domain.booking.dto.BookingGroupNoteResponse;
import com.olivelover.vela.domain.booking.dto.BookingGroupResponse;
import com.olivelover.vela.domain.booking.dto.BookingPhotoResponse;
import com.olivelover.vela.domain.booking.dto.CreateBookingGroupRequest;
import com.olivelover.vela.domain.booking.dto.CreateBookingGroupVisitRequest;
import com.olivelover.vela.domain.booking.dto.GroupPaymentVisitRequest;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemRequest;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemResponse;
import com.olivelover.vela.domain.booking.dto.ProcessGroupPaymentRequest;
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.booking.dto.RefundLineItemResponse;
import com.olivelover.vela.domain.booking.dto.UpdateBookingGroupNoteRequest;
import com.olivelover.vela.domain.booking.service.BookingPhotoService;
import com.olivelover.vela.domain.booking.service.BookingService;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 핵심 로직 테스트 20호 — Booking-groups 8개. 단건 예약과 권한을 동일하게 맞췄다는 주석대로
// 환불만 OWNER/MANAGER, 나머지는 전부 OWNER/MANAGER/STAFF 허용(사진 업로드/삭제 포함).
@WebMvcTest(BookingGroupController.class)
@Import(SecurityConfig.class)
class BookingGroupControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private BookingService bookingService;
    @MockitoBean
    private BookingPhotoService bookingPhotoService;
    @MockitoBean
    private JwtProvider jwtProvider;

    private final UUID shopId = UUID.randomUUID();
    private final UUID shopUserId = UUID.randomUUID();

    private RequestPostProcessor as(Role role) {
        CustomUserDetails principal = new CustomUserDetails(shopUserId, shopId, role, null);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private BookingGroupResponse sampleGroupResponse() {
        return new BookingGroupResponse(UUID.randomUUID(), List.of(), List.of());
    }

    private PaymentLineItemResponse samplePaymentResponse() {
        return new PaymentLineItemResponse(UUID.randomUUID(), "CARD", 50000, OffsetDateTime.now());
    }

    private RefundLineItemResponse sampleRefundResponse() {
        return new RefundLineItemResponse(UUID.randomUUID(), "CARD", 50000, "사장", "변심", OffsetDateTime.now());
    }

    // BKGRP-01-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 생성은_모든_role이_허용된다(Role role) throws Exception {
        when(bookingService.createBookingGroup(eq(shopId), any(), eq(shopUserId))).thenReturn(sampleGroupResponse());
        CreateBookingGroupRequest request = new CreateBookingGroupRequest(UUID.randomUUID(), List.of(
                new CreateBookingGroupVisitRequest(null, UUID.randomUUID(), LocalDate.now(), LocalTime.of(10, 0), null, null)
        ));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/booking-groups")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));
    }

    // BKGRP-01-C02
    @Test
    void 생성시_서비스가_비어있으면_400() throws Exception {
        CreateBookingGroupRequest request = new CreateBookingGroupRequest(UUID.randomUUID(), List.of());

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/booking-groups")
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // BKGRP-02-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 그룹결제는_모든_role이_허용된다(Role role) throws Exception {
        UUID groupId = UUID.randomUUID();
        when(bookingService.processGroupPayment(eq(shopId), eq(groupId), any(), eq(shopUserId))).thenReturn(sampleGroupResponse());
        ProcessGroupPaymentRequest request = new ProcessGroupPaymentRequest(
                List.of(new GroupPaymentVisitRequest(UUID.randomUUID(), 0, null, null, null)),
                List.of(new PaymentLineItemRequest("CARD", 50000)),
                null, null, null, null, false
        );

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/booking-groups/" + groupId + "/payments")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    // BKGRP-02-C02
    @Test
    void 그룹결제시_예약을_안_고르면_400() throws Exception {
        UUID groupId = UUID.randomUUID();
        ProcessGroupPaymentRequest request = new ProcessGroupPaymentRequest(
                List.of(), List.of(), null, null, null, null, null
        );

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/booking-groups/" + groupId + "/payments")
                        .with(as(Role.OWNER))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    // BKGRP-03-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 그룹결제내역조회는_모든_role이_허용된다(Role role) throws Exception {
        UUID groupId = UUID.randomUUID();
        when(bookingService.listGroupPayments(shopId, groupId)).thenReturn(List.of(samplePaymentResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/booking-groups/" + groupId + "/payments").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // BKGRP-04-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 메모수정은_모든_role이_허용된다(Role role) throws Exception {
        UUID groupId = UUID.randomUUID();
        when(bookingService.updateGroupNote(shopId, groupId, "새 메모")).thenReturn(new BookingGroupNoteResponse(groupId, "새 메모"));
        UpdateBookingGroupNoteRequest request = new UpdateBookingGroupNoteRequest("새 메모");

        mockMvc.perform(MockMvcRequestBuilders.patch("/api/v1/booking-groups/" + groupId)
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.note").value("새 메모"));
    }

    // BKGRP-05-C01
    @Test
    void 그룹환불은_STAFF를_거부한다() throws Exception {
        UUID groupId = UUID.randomUUID();
        ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 50000)), null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/booking-groups/" + groupId + "/refund")
                        .with(as(Role.STAFF))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    // BKGRP-05-C02
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER"})
    void 그룹환불은_OWNER_MANAGER를_허용한다(Role role) throws Exception {
        UUID groupId = UUID.randomUUID();
        when(bookingService.refundBookingGroup(eq(shopId), eq(groupId), any(), eq(shopUserId))).thenReturn(sampleGroupResponse());
        ProcessRefundRequest request = new ProcessRefundRequest(List.of(new PaymentLineItemRequest("CARD", 50000)), null, null);

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/booking-groups/" + groupId + "/refund")
                        .with(as(role))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    // BKGRP-06-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 그룹환불내역조회는_모든_role이_허용된다(Role role) throws Exception {
        UUID groupId = UUID.randomUUID();
        when(bookingService.listGroupRefunds(shopId, groupId)).thenReturn(List.of(sampleRefundResponse()));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/booking-groups/" + groupId + "/refunds").with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // BKGRP-07-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 사진업로드는_모든_role이_허용된다(Role role) throws Exception {
        UUID groupId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "before.jpg", "image/jpeg", "fake-bytes".getBytes());
        when(bookingPhotoService.uploadPhoto(eq(shopId), eq(groupId), eq("before"), any(), eq(shopUserId)))
                .thenReturn(new BookingPhotoResponse(UUID.randomUUID(), "BEFORE", "https://example.com/presigned"));

        mockMvc.perform(MockMvcRequestBuilders.multipart("/api/v1/booking-groups/" + groupId + "/photos")
                        .file(file)
                        .param("type", "before")
                        .with(as(role)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.type").value("BEFORE"));
    }

    // BKGRP-08-C01
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})
    void 사진삭제는_모든_role이_허용된다(Role role) throws Exception {
        UUID groupId = UUID.randomUUID();
        UUID photoId = UUID.randomUUID();

        mockMvc.perform(MockMvcRequestBuilders.delete("/api/v1/booking-groups/" + groupId + "/photos/" + photoId).with(as(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
