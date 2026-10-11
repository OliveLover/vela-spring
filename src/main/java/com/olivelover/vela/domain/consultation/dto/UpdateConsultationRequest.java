package com.olivelover.vela.domain.consultation.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record UpdateConsultationRequest(

        UUID shopUserId,

        @NotNull(message = "날짜를 선택해주세요.")
        LocalDate date,

        @NotNull(message = "시작 시간을 선택해주세요.")
        LocalTime startTime,

        @NotNull(message = "종료 시간을 선택해주세요.")
        LocalTime endTime,

        // Booking과 동일한 패턴: confirmed|in_progress|cancelled|noshow (그 외엔 confirmed로 처리)
        @NotNull(message = "상태를 선택해주세요.")
        String status,

        String note
) {
}
