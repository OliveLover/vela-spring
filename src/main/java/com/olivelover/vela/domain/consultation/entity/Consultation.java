package com.olivelover.vela.domain.consultation.entity;

import com.olivelover.vela.domain.booking.entity.BookingStatus;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

// 상담(2026-10-11) — 예약과 구조가 비슷하지만 서비스가 없어 소요시간을 자동으로 못 구하므로
// 시작/종료 시각을 직접 입력받고, 결제 개념이 전혀 없음(Booking의 BookingStatus enum만 그대로
// 재사용 — 결제 상태(PaymentStatus)는 없음). shopUser는 "상담자"로, 이 상담에서 나온 예약의
// shopUser("시술담당자")와는 완전히 독립적인 배정
@Getter
@Entity
@Table(name = "consultations")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Consultation extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    // 상담자 — 미지정 허용(Booking.shopUser와 동일한 패턴)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_user_id")
    private ShopUser shopUser;

    @Column(name = "starts_at", nullable = false)
    private OffsetDateTime startsAt;

    @Column(name = "ends_at", nullable = false)
    private OffsetDateTime endsAt;

    @Column(name = "status", nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_shop_user_id")
    private ShopUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_shop_user_id")
    private ShopUser updatedBy;

    @Builder
    private Consultation(Shop shop, Customer customer, ShopUser shopUser, OffsetDateTime startsAt,
                          OffsetDateTime endsAt, String note, ShopUser createdBy) {
        this.shop = shop;
        this.customer = customer;
        this.shopUser = shopUser;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.note = note;
        // 관리자가 직접 등록 — 대기 승인 절차 없음(Booking과 동일한 전제)
        this.status = BookingStatus.CONFIRMED;
        this.createdBy = createdBy;
        this.updatedBy = createdBy;
    }

    public void update(ShopUser shopUser, OffsetDateTime startsAt, OffsetDateTime endsAt,
                        BookingStatus status, String note, ShopUser updatedBy) {
        this.shopUser = shopUser;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.status = status;
        this.note = note;
        this.updatedBy = updatedBy;
    }
}
