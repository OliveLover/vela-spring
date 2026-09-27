package com.olivelover.vela.domain.booking.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record UpdateBookingRequest(

        UUID shopUserId,

        @NotNull(message = "시술을 선택해주세요.")
        UUID serviceId,

        @NotNull(message = "날짜를 선택해주세요.")
        LocalDate date,

        @NotNull(message = "시작 시간을 선택해주세요.")
        LocalTime startTime,

        // 프론트가 아직 예약상태/결제상태를 하나로 합친 옛 모델을 씀: confirmed|paid|unpaid|cancelled|noshow
        @NotNull(message = "상태를 선택해주세요.")
        String status,

        String note,

        @NotNull(message = "총 금액을 입력해주세요.")
        Integer totalAmount,

        @NotNull(message = "결제 금액을 입력해주세요.")
        Integer paidAmount
) {
}
