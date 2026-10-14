package com.olivelover.vela.domain.booking.controller;

import com.olivelover.vela.domain.booking.dto.BookingPhotoResponse;
import com.olivelover.vela.domain.booking.dto.BookingResponse;
import com.olivelover.vela.domain.booking.dto.CreateBookingRequest;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemResponse;
import com.olivelover.vela.domain.booking.dto.ProcessPaymentRequest;
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.booking.dto.RefundLineItemResponse;
import com.olivelover.vela.domain.booking.dto.UpdateBookingRequest;
import com.olivelover.vela.domain.booking.service.BookingPhotoService;
import com.olivelover.vela.domain.booking.service.BookingService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;
    private final BookingPhotoService bookingPhotoService;

    @PostMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<BookingResponse>> create(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody CreateBookingRequest request
    ) {
        BookingResponse response = bookingService.createBooking(principal.getShopId(), request, principal.getUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @GetMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<BookingResponse>>> list(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        List<BookingResponse> response = bookingService.listBookings(principal.getShopId(), from, to);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    // "서비스 이력" 페이지용 — 매장 전체 예약을 날짜 범위 없이 전부 반환(최근순)
    @GetMapping("/history")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<List<BookingResponse>>> listHistory(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<BookingResponse> response = bookingService.listAllForShop(principal.getShopId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    // "수납 이력" 페이지용 — 결제 확인을 한 번이라도 누른 예약만 전부 반환(결제 처리 시점 최근순)
    @GetMapping("/payment-history")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<List<BookingResponse>>> listPaymentHistory(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<BookingResponse> response = bookingService.listPaymentHistoryForShop(principal.getShopId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PatchMapping("/{bookingId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<BookingResponse>> update(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID bookingId,
            @Valid @RequestBody UpdateBookingRequest request
    ) {
        BookingResponse response = bookingService.updateBooking(principal.getShopId(), bookingId, request, principal.getUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @PostMapping("/{bookingId}/payments")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<BookingResponse>> processPayment(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID bookingId,
            @Valid @RequestBody ProcessPaymentRequest request
    ) {
        BookingResponse response = bookingService.processPayment(principal.getShopId(), bookingId, request, principal.getUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @GetMapping("/{bookingId}/payments")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<PaymentLineItemResponse>>> listPayments(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID bookingId
    ) {
        List<PaymentLineItemResponse> response = bookingService.listPayments(principal.getShopId(), bookingId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    // 결제된 예약을 환불 처리 — 돈이 나가는 민감한 액션이라 STAFF는 제외(OWNER/MANAGER만)
    @PostMapping("/{bookingId}/refund")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<BookingResponse>> refund(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID bookingId,
            @Valid @RequestBody ProcessRefundRequest request
    ) {
        BookingResponse response = bookingService.refundBooking(principal.getShopId(), bookingId, request, principal.getUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @GetMapping("/{bookingId}/refunds")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<RefundLineItemResponse>>> listRefunds(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID bookingId
    ) {
        List<RefundLineItemResponse> response = bookingService.listRefunds(principal.getShopId(), bookingId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{bookingId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID bookingId
    ) {
        bookingService.deleteBooking(principal.getShopId(), bookingId);
        return ResponseEntity
                .ok(ApiResponse.success(null));
    }

    // 시술 전/후 사진 업로드(2026-10-13) — 고객 관리 "시술 히스토리" 탭에서 씀
    @PostMapping(value = "/{bookingId}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<BookingPhotoResponse>> uploadPhoto(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID bookingId,
            @RequestParam String type,
            @RequestPart MultipartFile file
    ) {
        BookingPhotoResponse response = bookingPhotoService.uploadPhoto(principal.getShopId(), bookingId, type, file, principal.getUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @DeleteMapping("/{bookingId}/photos/{photoId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<Void>> deletePhoto(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID bookingId,
            @PathVariable UUID photoId
    ) {
        bookingPhotoService.deletePhoto(principal.getShopId(), bookingId, photoId);
        return ResponseEntity
                .ok(ApiResponse.success(null));
    }
}
