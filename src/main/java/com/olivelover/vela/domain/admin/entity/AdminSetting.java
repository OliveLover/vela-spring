package com.olivelover.vela.domain.admin.entity;

import com.olivelover.vela.domain.user.entity.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Getter
@Entity
@Table(name = "admin_settings")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminSetting {

    @Id
    @Column(name = "key", nullable = false, updatable = false, length = 50)
    private String key;

    @Column(name = "value", nullable = false, columnDefinition = "TEXT")
    private String value;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Builder
    private AdminSetting(String key, String value) {
        this.key = key;
        this.value = value;
        this.updatedAt = OffsetDateTime.now();
    }

    public void update(String value, User updatedBy) {
        this.value = value;
        this.updatedBy = updatedBy;
        this.updatedAt = OffsetDateTime.now();
    }
}
