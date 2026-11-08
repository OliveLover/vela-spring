package com.olivelover.vela.domain.booking.controller;

import com.olivelover.vela.domain.booking.dto.BookingGroupNoteResponse;
import com.olivelover.vela.domain.booking.dto.BookingGroupResponse;
import com.olivelover.vela.domain.booking.dto.BookingPhotoResponse;
import com.olivelover.vela.domain.booking.dto.CreateBookingGroupRequest;
import com.olivelover.vela.domain.booking.dto.PaymentLineItemResponse;
import com.olivelover.vela.domain.booking.dto.PhotoGalleryEntryResponse;
import com.olivelover.vela.domain.booking.dto.ProcessGroupPaymentRequest;
import com.olivelover.vela.domain.booking.dto.ProcessRefundRequest;
import com.olivelover.vela.domain.booking.dto.RefundLineItemResponse;
import com.olivelover.vela.domain.booking.dto.UpdateBookingGroupNoteRequest;
import com.olivelover.vela.domain.booking.service.BookingPhotoService;
import com.olivelover.vela.domain.booking.service.BookingService;
import com.olivelover.vela.global.common.ApiResponse;
import com.olivelover.vela.global.security.CustomUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

// 한 고객이 한 번 방문해서 시간/서비스/담당자가 각각 다른 여러 건을 예약하고, 결제는 한 번에
// 묶어서 처리하기 위한 엔드포인트(2026-10-07). 단건 예약(/bookings)과 권한은 동일하게 맞춤
@RestController
@RequestMapping("/api/v1/booking-groups")
@RequiredArgsConstructor
public class BookingGroupController {

    private final BookingService bookingService;
    private final BookingPhotoService bookingPhotoService;

    @PostMapping
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<BookingGroupResponse>> create(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody CreateBookingGroupRequest request
    ) {
        BookingGroupResponse response = bookingService.createBookingGroup(principal.getShopId(), request, principal.getShopUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @PostMapping("/{groupId}/payments")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<BookingGroupResponse>> processPayment(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID groupId,
            @Valid @RequestBody ProcessGroupPaymentRequest request
    ) {
        BookingGroupResponse response = bookingService.processGroupPayment(principal.getShopId(), groupId, request, principal.getShopUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @GetMapping("/{groupId}/payments")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<PaymentLineItemResponse>>> listPayments(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID groupId
    ) {
        List<PaymentLineItemResponse> response = bookingService.listGroupPayments(principal.getShopId(), groupId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    // 서비스별로 메모를 따로 적기보다 방문(그룹) 전체에 메모 하나만 남기는 게 자연스럽다는
    // 판단으로 추가(2026-10-08) — 결제/금액 로직과 완전히 분리된 메모 전용 엔드포인트
    @PatchMapping("/{groupId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<BookingGroupNoteResponse>> updateNote(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID groupId,
            @RequestBody UpdateBookingGroupNoteRequest request
    ) {
        BookingGroupNoteResponse response = bookingService.updateGroupNote(principal.getShopId(), groupId, request.note());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    // 그룹 전체 환불(2026-10-11) — 서비스 하나만 부분 환불은 지원 안 하고, 그룹에 속한 예약
    // 전부를 한 번에 환불함. 단건 환불(POST /bookings/{id}/refund)과 권한을 동일하게 맞춤
    @PostMapping("/{groupId}/refund")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<BookingGroupResponse>> refund(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID groupId,
            @Valid @RequestBody ProcessRefundRequest request
    ) {
        BookingGroupResponse response = bookingService.refundBookingGroup(principal.getShopId(), groupId, request, principal.getShopUserId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    @GetMapping("/{groupId}/refunds")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<RefundLineItemResponse>>> listRefunds(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID groupId
    ) {
        List<RefundLineItemResponse> response = bookingService.listGroupRefunds(principal.getShopId(), groupId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    // 시술 전/후 사진 업로드(2026-10-13, 2026-10-14 그룹 단위로 변경) — 고객 관리 "시술 히스토리"
    // 탭에서 씀. 서비스 하나하나가 아니라 방문(그룹) 전체 기준으로 보통 한 장씩 찍으므로 그룹에 귀속
    @PostMapping(value = "/{groupId}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<BookingPhotoResponse>> uploadPhoto(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID groupId,
            @RequestParam String type,
            @RequestPart MultipartFile file
    ) {
        BookingPhotoResponse response = bookingPhotoService.uploadPhoto(principal.getShopId(), groupId, type, file, principal.getShopUserId());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @DeleteMapping("/{groupId}/photos/{photoId}")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<Void>> deletePhoto(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID groupId,
            @PathVariable UUID photoId
    ) {
        bookingPhotoService.deletePhoto(principal.getShopId(), groupId, photoId);
        return ResponseEntity
                .ok(ApiResponse.success(null));
    }

    // 예약상세 팝업(BookingActionModal)의 "사진 추가" 버튼에서 그 방문의 사진 목록을 바로
    // 불러오기 위한 용도(2026-11-08)
    @GetMapping("/{groupId}/photos")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<BookingPhotoResponse>>> listPhotos(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable UUID groupId
    ) {
        List<BookingPhotoResponse> response = bookingPhotoService.listPhotos(principal.getShopId(), groupId);
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }

    // 매장 전체 시술 사진 갤러리(2026-11-08) — 고객별이 아니라 매장 전체 사진을 한 번에 모아
    // 보여주는 화면에서 씀. 검색/필터는 프론트에서 처리
    @GetMapping("/photos")
    @PreAuthorize("hasRole('OWNER') or hasRole('MANAGER') or hasRole('STAFF')")
    public ResponseEntity<ApiResponse<List<PhotoGalleryEntryResponse>>> listPhotoGallery(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        List<PhotoGalleryEntryResponse> response = bookingPhotoService.listShopPhotoGallery(principal.getShopId());
        return ResponseEntity
                .ok(ApiResponse.success(response));
    }
}
