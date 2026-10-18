package com.olivelover.vela.domain.dashboard.dto;

import java.util.UUID;

public record StaffTodayStatResponse(UUID shopUserId, String staffName, int completedCount, int totalCount) {
}
