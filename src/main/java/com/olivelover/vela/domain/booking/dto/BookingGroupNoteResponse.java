package com.olivelover.vela.domain.booking.dto;

import java.util.UUID;

public record BookingGroupNoteResponse(
        UUID groupId,
        String note
) {
}
