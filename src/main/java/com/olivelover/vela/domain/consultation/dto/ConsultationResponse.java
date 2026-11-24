package com.olivelover.vela.domain.consultation.dto;

import com.olivelover.vela.domain.booking.entity.BookingStatus;
import com.olivelover.vela.domain.consultation.entity.Consultation;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.customer.entity.Gender;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.user.entity.Role;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record ConsultationResponse(
        UUID consultationId,
        UUID customerId,
        String customerName,
        String customerPhone,
        LocalDate customerBirthDate,
        Gender customerGender,
        UUID shopUserId,
        String staffName,
        Role staffRole,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        // 결제 상태가 없어 Booking.toFrontendStatus()처럼 합칠 게 없음 — BookingStatus를 그대로
        // 소문자 문자열로 매핑(confirmed/in_progress/cancelled/noshow)
        String status,
        String note,
        String createdByName,
        String updatedByName,
        // 담당자 프로필 사진(2026-11-24) — Booking과 동일한 패턴, presign은 ConsultationService에서
        // 미리 계산해서 넘겨줌
        String staffPictureUrl
) {
    public static ConsultationResponse from(Consultation consultation, Customer customer, ShopUser shopUser, String staffPictureUrl) {
        OffsetDateTime localStartsAt = toLocalZone(consultation.getStartsAt());
        OffsetDateTime localEndsAt = toLocalZone(consultation.getEndsAt());
        return new ConsultationResponse(
                consultation.getId(),
                customer.getId(),
                customer.getName(),
                customer.getPhone(),
                customer.getBirthDate(),
                customer.getGender(),
                shopUser != null ? shopUser.getId() : null,
                shopUser != null ? shopUser.getName() : null,
                shopUser != null ? shopUser.getRole() : null,
                localStartsAt.toLocalDate(),
                localStartsAt.toLocalTime(),
                localEndsAt.toLocalTime(),
                toFrontendStatus(consultation.getStatus()),
                consultation.getNote(),
                consultation.getCreatedBy() != null ? consultation.getCreatedBy().getName() : null,
                consultation.getUpdatedBy() != null ? consultation.getUpdatedBy().getName() : null,
                staffPictureUrl
        );
    }

    private static OffsetDateTime toLocalZone(OffsetDateTime dateTime) {
        return dateTime.atZoneSameInstant(ZoneId.systemDefault()).toOffsetDateTime();
    }

    // DashboardService의 직원용 요약(본인 오늘 상담 목록)에서도 그대로 재사용하기 위해 public으로 둠
    public static String toFrontendStatus(BookingStatus status) {
        return switch (status) {
            case CANCELLED -> "cancelled";
            case NO_SHOW -> "noshow";
            case IN_PROGRESS -> "in_progress";
            default -> "confirmed";
        };
    }
}
