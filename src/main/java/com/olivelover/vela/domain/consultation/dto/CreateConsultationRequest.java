package com.olivelover.vela.domain.consultation.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record CreateConsultationRequest(

        @NotNull(message = "고객을 선택해주세요.")
        UUID customerId,

        UUID shopUserId,

        @NotNull(message = "날짜를 선택해주세요.")
        LocalDate date,

        @NotNull(message = "시작 시간을 선택해주세요.")
        LocalTime startTime,

        @NotNull(message = "종료 시간을 선택해주세요.")
        LocalTime endTime,

        String note
) {
}
