package com.olivelover.vela.domain.admin.dto;

public record UpdateMaintenanceRequest(
        boolean enabled,
        String message
) {
}
