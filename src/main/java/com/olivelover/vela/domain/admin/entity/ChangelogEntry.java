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

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10)
    private ChangelogType type;

    // UPDATE 타입만 필수(서비스 레이어에서 검증) — NOTICE/URGENT는 항상 null로 저장함
    @Column(name = "version", length = 30)
    private String version;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "released_at", nullable = false)
    private LocalDate releasedAt;

    // 비활성화하면 헤더 공지 알림 목록에서만 숨김 — 관리자 목록/그리드에는 계속 보여서
    // 다시 활성화할 수 있음(소프트 삭제가 아니라 노출 on/off)
    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @Builder
    private ChangelogEntry(ChangelogType type, String version, String title, String description, LocalDate releasedAt, boolean isActive, User createdBy) {
        this.type = type;
        this.version = version;
        this.title = title;
        this.description = description;
        this.releasedAt = releasedAt;
        this.isActive = isActive;
        this.createdBy = createdBy;
    }

    public void update(ChangelogType type, String version, String title, String description, LocalDate releasedAt, boolean isActive) {
        this.type = type;
        this.version = version;
        this.title = title;
        this.description = description;
        this.releasedAt = releasedAt;
        this.isActive = isActive;
    }
}
