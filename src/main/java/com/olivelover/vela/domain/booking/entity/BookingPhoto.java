package com.olivelover.vela.domain.booking.entity;

import com.olivelover.vela.domain.shop.entity.ShopUser;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

// 시술 전/후 사진(2026-10-13) — booking_services(BookingItem)와 같은 패턴으로 Booking에 직접
// 컬렉션을 두지 않고 별도 자식 테이블로 분리. 업로드=생성, 삭제=행 삭제뿐이라 뮤테이터 없음
@Getter
@Entity
@Table(name = "booking_photos")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingPhoto {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10)
    private PhotoType type;

    // 공개 URL이 아니라 S3 객체 키만 저장 — 조회 때마다 presigned URL을 새로 발급함(S3PhotoUrlService)
    @Column(name = "s3_key", nullable = false, columnDefinition = "TEXT")
    private String s3Key;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by_shop_user_id")
    private ShopUser uploadedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void prePersist() {
        this.createdAt = OffsetDateTime.now();
    }

    @Builder
    private BookingPhoto(Booking booking, PhotoType type, String s3Key, ShopUser uploadedBy) {
        this.booking = booking;
        this.type = type;
        this.s3Key = s3Key;
        this.uploadedBy = uploadedBy;
    }
}
