package com.olivelover.vela.domain.booking.entity;

import com.olivelover.vela.domain.shop.entity.ShopUser;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

// 시술 전/후 사진(2026-10-13, 2026-10-14 그룹 단위로 변경) — 서비스 하나하나가 아니라 방문
// (BookingGroup) 전체 기준으로 보통 한 장씩 찍으므로, 그룹 안 서비스 하나를 지워도 사진은
// 남아있어야 함. 단건도 항상 1개짜리 그룹을 가지므로 예외 없이 전부 그룹에 귀속. 업로드=생성,
// 삭제=행 삭제뿐이라 뮤테이터 없음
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
    @JoinColumn(name = "booking_group_id", nullable = false)
    private BookingGroup bookingGroup;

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
    private BookingPhoto(BookingGroup bookingGroup, PhotoType type, String s3Key, ShopUser uploadedBy) {
        this.bookingGroup = bookingGroup;
        this.type = type;
        this.s3Key = s3Key;
        this.uploadedBy = uploadedBy;
    }
}
