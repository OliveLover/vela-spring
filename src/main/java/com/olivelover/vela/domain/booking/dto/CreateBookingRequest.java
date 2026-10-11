package com.olivelover.vela.domain.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record CreateBookingRequest(

        @NotNull(message = "고객을 선택해주세요.")
        UUID customerId,

        UUID shopUserId,

        @NotNull(message = "시술을 선택해주세요.")
        UUID serviceId,

        @NotNull(message = "날짜를 선택해주세요.")
        LocalDate date,

        @NotNull(message = "시작 시간을 선택해주세요.")
        LocalTime startTime,

        String note,

        // 상담 상세에서 "예약 잡기"로 생성할 때만 보냄 — 그 외엔 null(2026-10-11)
        UUID consultationId
) {
}
