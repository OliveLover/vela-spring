package com.olivelover.vela.domain.admin.dto;

import com.olivelover.vela.domain.admin.entity.ChangelogEntry;

import java.time.LocalDate;
import java.util.UUID;

public record ChangelogEntryResponse(
        UUID id,
        String version,
        String title,
        String description,
        LocalDate releasedAt
) {
    public static ChangelogEntryResponse from(ChangelogEntry entry) {
        return new ChangelogEntryResponse(entry.getId(), entry.getVersion(), entry.getTitle(), entry.getDescription(), entry.getReleasedAt());
    }
}
