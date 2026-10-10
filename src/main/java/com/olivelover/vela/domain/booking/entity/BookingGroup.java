package com.olivelover.vela.domain.booking.entity;

import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

// 한 고객이 한 번 방문해서 서로 다른 시간/서비스/담당자로 여러 건을 예약했을 때, 그 건들을
// "같은 방문"으로 묶어 한 번에 결제하기 위한 식별자 역할만 함(금액 필드 없음 — 결제는 각
// Booking에 기존 로직 그대로 적용되고, 결제수단만 그룹 합계 기준으로 나눠 들어감)
@Getter
@Entity
@Table(name = "booking_groups")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingGroup extends BaseTimeEntity {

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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_shop_user_id")
    private ShopUser createdBy;

    // 그룹 결제의 초과분(또는 재수정 시 그 초과분을 되돌리는 분)이 고객 크레딧에 끼친 순영향.
    // 개별 Booking.creditDelta(그 예약이 쓴 선결제 몫)와는 별개 — 그룹 전체 합계 결제가 각 예약의
    // 남은 청구액 합보다 많이 들어왔을 때 생기는 초과분은 특정 예약 하나의 몫이 아니라서 여기 보관
    @Column(name = "credit_delta", nullable = false)
    private int creditDelta;

    // 이 방문(그룹) 전체에 대한 메모 — 서비스별 Booking.note와 별개로, 그룹으로 결제할 때는
    // 서비스마다 따로 적기보다 방문 전체에 하나만 적는 게 맞다고 판단해 추가됨(2026-10-08)
    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    @Builder
    private BookingGroup(Shop shop, Customer customer, ShopUser createdBy) {
        this.shop = shop;
        this.customer = customer;
        this.createdBy = createdBy;
        this.creditDelta = 0;
    }

    public void updateCreditDelta(int creditDelta) {
        this.creditDelta = creditDelta;
    }

    public void updateNote(String note) {
        this.note = note;
    }
}
