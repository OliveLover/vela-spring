package com.olivelover.vela.domain.shop.entity;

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
}
