package com.olivelover.vela.domain.dashboard.dto;

import java.time.LocalTime;
import java.util.UUID;

public record StaffTodayBookingResponse(
        UUID bookingId,
        String customerName,
        String serviceName,
        LocalTime startTime,
        LocalTime endTime,
        String status
) {
}
