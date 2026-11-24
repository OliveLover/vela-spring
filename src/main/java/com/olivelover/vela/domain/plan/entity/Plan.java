package com.olivelover.vela.domain.plan.entity;

import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// SaaS 요금제(Vela가 매장에 과금) — 매장이 자기 고객에게 파는 MembershipPlan/SubscriptionPlan과
// 완전히 별개 도메인. 다단계 요금제는 이 시장에 안 맞는다고 판단해서 당장은 플랜이 1개뿐이어도
// 구조는 N개를 받을 수 있게 만듦(2026-11-23)
@Getter
@Entity
@Table(name = "plans")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Plan extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "price", nullable = false)
    private int price;

    @Column(name = "annual_price", nullable = false)
    private int annualPrice;

    // null이면 무제한
    @Column(name = "max_staff")
    private Integer maxStaff;

    // null이면 시술 전/후 사진 업로드 불가
    @Column(name = "max_photo_per_session")
    private Integer maxPhotoPerSession;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    // 신규 가입 매장에 자동 배정되는 플랜 — 많아야 1개만 true(AdminPlanService가 보장, 2026-11-24)
    @Column(name = "is_default", nullable = false)
    private boolean isDefault;

    @Builder
    private Plan(String name, String description, int sortOrder, int price, int annualPrice,
                  Integer maxStaff, Integer maxPhotoPerSession, boolean isActive, boolean isDefault) {
        this.name = name;
        this.description = description;
        this.sortOrder = sortOrder;
        this.price = price;
        this.annualPrice = annualPrice;
        this.maxStaff = maxStaff;
        this.maxPhotoPerSession = maxPhotoPerSession;
        this.isActive = isActive;
        this.isDefault = isDefault;
    }

    public void update(String name, String description, int sortOrder, int price, int annualPrice,
                        Integer maxStaff, Integer maxPhotoPerSession, boolean isActive) {
        this.name = name;
        this.description = description;
        this.sortOrder = sortOrder;
        this.price = price;
        this.annualPrice = annualPrice;
        this.maxStaff = maxStaff;
        this.maxPhotoPerSession = maxPhotoPerSession;
        this.isActive = isActive;
    }

    public void changeDefault(boolean isDefault) {
        this.isDefault = isDefault;
    }
}
