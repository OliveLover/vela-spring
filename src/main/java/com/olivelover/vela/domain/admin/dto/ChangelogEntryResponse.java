package com.olivelover.vela.domain.admin.dto;

import com.olivelover.vela.domain.admin.entity.ChangelogEntry;
import com.olivelover.vela.domain.admin.entity.ChangelogType;

import java.time.LocalDate;
import java.util.UUID;

public record ChangelogEntryResponse(
        UUID id,
        ChangelogType type,
        String version,
        String title,
        String description,
        LocalDate releasedAt,
        boolean isActive
) {
    public static ChangelogEntryResponse from(ChangelogEntry entry) {
        return new ChangelogEntryResponse(entry.getId(), entry.getType(), entry.getVersion(), entry.getTitle(), entry.getDescription(), entry.getReleasedAt(), entry.isActive());
    }
}
