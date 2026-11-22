package com.olivelover.vela.domain.admin.dto;

public record MaintenanceStatusResponse(
        boolean enabled,
        String message
) {
}
