package com.olivelover.vela.domain.shop.entity;

import com.olivelover.vela.domain.plan.entity.Plan;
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
@Table(name = "shops")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Shop extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "slug", nullable = false, unique = true, length = 100)
    private String slug;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "address", length = 255)
    private String address;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    // 매장 설정 화면의 "사업자 정보" 섹션(2026-10-18) — 사업자등록번호/대표자명/사업장주소 +
    // 사업자등록증 파일(이미지 또는 PDF, S3 키만 저장). 전부 선택 입력
    @Column(name = "business_registration_number", length = 20)
    private String businessRegistrationNumber;

    @Column(name = "business_owner_name", length = 100)
    private String businessOwnerName;

    @Column(name = "business_address", length = 255)
    private String businessAddress;

    @Column(name = "business_document_key")
    private String businessDocumentKey;

    // SUPER_ADMIN "매장 관리" 화면 전용 추가 필드(2026-11-22) — 상호명/업태/종목
    @Column(name = "business_name", length = 100)
    private String businessName;

    @Column(name = "business_type", length = 100)
    private String businessType;

    @Column(name = "business_item", length = 100)
    private String businessItem;

    // SaaS 요금제(Vela가 매장에 과금) — nullable, 아직 플랜을 안 받은 매장도 있을 수 있음(2026-11-23)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plan_id")
    private Plan plan;

    @Builder
    private Shop(User owner, String name, String slug) {
        this.owner = owner;
        this.name = name;
        this.slug = slug;
        this.isActive = true;
    }

    public void updateInfo(String name, String phone, String address) {
        this.name = name;
        this.phone = phone;
        this.address = address;
    }

    public void updateBusinessInfo(String registrationNumber, String ownerName, String address) {
        this.businessRegistrationNumber = registrationNumber;
        this.businessOwnerName = ownerName;
        this.businessAddress = address;
    }

    public void updateBusinessDocument(String key) {
        this.businessDocumentKey = key;
    }

    // SUPER_ADMIN 전용 전체 수정 — 기존 updateInfo/updateBusinessInfo(오너 본인 설정 화면용)는
    // 그대로 두고, 관리자 화면이 다루는 필드 전체(상호명/업태/종목 포함)를 한 번에 반영
    public void rename(String name) {
        this.name = name;
    }

    public void activate() {
        this.isActive = true;
    }

    public void deactivate() {
        this.isActive = false;
    }

    public void assignPlan(Plan plan) {
        this.plan = plan;
    }

    public void updateAdminBusinessDetails(
            String registrationNumber, String businessName, String representativeName,
            String businessType, String businessItem, String address
    ) {
        this.businessRegistrationNumber = registrationNumber;
        this.businessName = businessName;
        this.businessOwnerName = representativeName;
        this.businessType = businessType;
        this.businessItem = businessItem;
        this.businessAddress = address;
    }
}
