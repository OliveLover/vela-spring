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

    // 가이드 투어 스텝 목록(JSON 배열 문자열, [{selector,title,content}, ...]) — (de)직렬화는 서비스 레이어에서 처리
    @Column(name = "steps", nullable = false, columnDefinition = "TEXT")
    private String steps;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Builder
    private Tutorial(String routePath, String title, String steps, User updatedBy) {
        this.routePath = routePath;
        this.title = title;
        this.steps = steps;
        this.updatedBy = updatedBy;
    }

    public void update(String title, String steps, User updatedBy) {
        this.title = title;
        this.steps = steps;
        this.updatedBy = updatedBy;
    }
}
