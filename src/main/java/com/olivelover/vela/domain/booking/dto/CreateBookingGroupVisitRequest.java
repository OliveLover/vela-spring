package com.olivelover.vela.domain.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record CreateBookingGroupVisitRequest(

        UUID shopUserId,

        @NotNull(message = "시술을 선택해주세요.")
        UUID serviceId,

        @NotNull(message = "날짜를 선택해주세요.")
        LocalDate date,

        @NotNull(message = "시작 시간을 선택해주세요.")
        LocalTime startTime,

        // 생략하면 서비스의 기본 소요시간으로 자동 계산(기존 동작 그대로) — CreateBookingRequest와 동일(2026-11-14)
        LocalTime endTime,

        String note
) {
}
