package com.olivelover.vela.domain.admin.entity;

import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Entity
@Table(name = "changelog_entries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChangelogEntry extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "version", nullable = false, length = 30)
    private String version;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "released_at", nullable = false)
    private LocalDate releasedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @Builder
    private ChangelogEntry(String version, String title, String description, LocalDate releasedAt, User createdBy) {
        this.version = version;
        this.title = title;
        this.description = description;
        this.releasedAt = releasedAt;
        this.createdBy = createdBy;
    }

    public void update(String version, String title, String description, LocalDate releasedAt) {
        this.version = version;
        this.title = title;
        this.description = description;
        this.releasedAt = releasedAt;
    }
}
