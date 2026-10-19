package com.olivelover.vela.domain.dashboard.dto;

import java.time.LocalTime;
import java.util.UUID;

public record StaffTodayConsultationResponse(
        UUID consultationId,
        String customerName,
        LocalTime startTime,
        LocalTime endTime,
        String status
) {
}
