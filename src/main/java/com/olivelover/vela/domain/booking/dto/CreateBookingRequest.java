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

        // 생략하면 서비스의 기본 소요시간으로 자동 계산(기존 동작 그대로). 값을 보내면 그 시간
        // 그대로 종료시간으로 씀 — 서비스 기본 소요시간보다 더/덜 걸릴 때 직원이 직접 조정(2026-11-14)
        LocalTime endTime,

        String note,

        // 상담 상세에서 "예약 잡기"로 생성할 때만 보냄 — 그 외엔 null(2026-10-11)
        UUID consultationId
) {
}
