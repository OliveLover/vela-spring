package com.olivelover.vela.domain.admin.entity;

import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Getter
@Entity
@Table(name = "tutorials")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Tutorial extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "route_path", nullable = false, unique = true, length = 200)
    private String routePath;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Builder
    private Tutorial(String routePath, String title, String content, User updatedBy) {
        this.routePath = routePath;
        this.title = title;
        this.content = content;
        this.updatedBy = updatedBy;
    }

    public void update(String title, String content, User updatedBy) {
        this.title = title;
        this.content = content;
        this.updatedBy = updatedBy;
    }
}
