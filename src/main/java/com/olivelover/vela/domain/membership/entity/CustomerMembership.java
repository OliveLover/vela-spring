package com.olivelover.vela.domain.membership.entity;

import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.customer.entity.Customer;
import com.olivelover.vela.domain.service.entity.Service;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

// 고객이 실제로 구매한 회원권 — 상품(MembershipPlan)의 스냅샷. 나중에 상품이 바뀌거나 삭제돼도
// 이미 산 회원권의 이름/가격/충전량은 그대로 유지됨(예약의 BookingItem과 같은 패턴)
@Getter
@Entity
@Table(name = "customer_memberships")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerMembership extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    // 어느 상품에서 샀는지(있으면) — 상품이 삭제돼도 이 회원권 자체는 영향 없음
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plan_id")
    private MembershipPlan plan;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10)
    private MembershipType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id")
    private Service service;

    @Column(name = "total_amount")
    private Integer totalAmount;

    @Column(name = "remaining_amount")
    private Integer remainingAmount;

    @Column(name = "total_count")
    private Integer totalCount;

    @Column(name = "remaining_count")
    private Integer remainingCount;

    @Column(name = "price_paid", nullable = false)
    private int pricePaid;

    // 실제로 어떻게 결제받았는지(카드/현금/계좌이체) — 수납 화면에서 매출 집계용
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 20)
    private PaymentMethod paymentMethod;

    @Column(name = "purchased_at", nullable = false)
    private OffsetDateTime purchasedAt;

    @Column(name = "expires_at")
    private OffsetDateTime expiresAt;

    // 회원권 현황에서 만료일/잔여량을 수동 조정했을 때 누가 고쳤는지(등록자는 범위 밖 — 구매 플로우는
    // 따로 액터를 안 받음). 예약 사용으로 인한 자동 차감(adjustRemaining)은 추적 안 함
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_shop_user_id")
    private ShopUser updatedBy;

    // 환불됐는지(2026-10-14) — 상태 컬럼이 따로 없어서 이 값의 유무로 "환불됨"을 터미널 상태로
    // 나타냄. 한 번 찍히면 재환불/재사용(결제 모달 차감) 둘 다 막힘
    @Column(name = "refunded_at")
    private OffsetDateTime refundedAt;

    // 수납 처리(CheckoutPage)에서 예약/구독/크레딧과 한 번에 묶어 결제했을 때만 값이 있는 꼬리표 —
    // booking_group_id(방문 단위 묶음)와는 별개 축. 구매 시점에 한 번만 세팅됨
    @Column(name = "checkout_id")
    private UUID checkoutId;

    @Builder
    private CustomerMembership(Customer customer, MembershipPlan plan, String name, MembershipType type,
                                Service service, Integer totalAmount, Integer totalCount, int pricePaid,
                                PaymentMethod paymentMethod, OffsetDateTime expiresAt, UUID checkoutId) {
        this.customer = customer;
        this.plan = plan;
        this.name = name;
        this.type = type;
        this.service = service;
        this.totalAmount = totalAmount;
        this.remainingAmount = totalAmount;
        this.totalCount = totalCount;
        this.remainingCount = totalCount;
        this.pricePaid = pricePaid;
        this.paymentMethod = paymentMethod;
        this.purchasedAt = OffsetDateTime.now();
        this.expiresAt = expiresAt;
        this.checkoutId = checkoutId;
    }

    // 만료일 당일(예: 10/2~10/2)까지는 전부 쓸 수 있어야 함 — 정확한 시각이 아니라 달력 날짜로
    // 비교해서, 만료일 다음날이 돼야 비로소 만료로 침(구매 시각이 늦어서 생기는 "같은 날인데
    // 시간상 이미 지나서 만료" 오탐 방지)
    public boolean isExpired() {
        if (expiresAt == null) return false;
        LocalDate expiryDate = expiresAt.atZoneSameInstant(ZoneId.systemDefault()).toLocalDate();
        LocalDate today = OffsetDateTime.now().atZoneSameInstant(ZoneId.systemDefault()).toLocalDate();
        return expiryDate.isBefore(today);
    }

    // 회원권 현황 페이지에서 직원이 직접 유효기간을 조정할 때 씀(연장/단축/무기한 전환 등) — null이면 무기한
    public void updateExpiresAt(OffsetDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    // delta가 음수면 사용(차감), 양수면 되돌림(복구) — 타입에 맞는 필드만 움직이고 0 밑으로는 안 내려감
    public void adjustRemaining(int delta) {
        if (this.type == MembershipType.AMOUNT) {
            this.remainingAmount = Math.max((this.remainingAmount == null ? 0 : this.remainingAmount) + delta, 0);
        } else {
            this.remainingCount = Math.max((this.remainingCount == null ? 0 : this.remainingCount) + delta, 0);
        }
    }

    // "회원권·구독 조정" 화면에서 직원이 남은 금액/횟수를 직접 원하는 값으로 바꿀 때 씀(상한 없음
    // — 예약 차감용 adjustRemaining()과 달리 의도적인 관리자 보정이라 원래 충전량을 넘겨도 됨)
    public void setRemainingValue(int newValue) {
        int clamped = Math.max(newValue, 0);
        if (this.type == MembershipType.AMOUNT) {
            this.remainingAmount = clamped;
        } else {
            this.remainingCount = clamped;
        }
    }

    public void markUpdatedBy(ShopUser updatedBy) {
        this.updatedBy = updatedBy;
    }

    // 환불 처리(2026-10-14) — 남은 금액/횟수는 호출 전에 서비스가 이미 setRemainingValue(0)으로
    // 소멸시켜놓음(장부엔 "환불로 잔여 소멸" 기록이 남아 당시 값을 추적 가능). 한 번 찍히면 터미널
    // 상태(재환불 불가)
    public void markRefunded(ShopUser updatedBy) {
        this.refundedAt = OffsetDateTime.now();
        this.updatedBy = updatedBy;
    }

    public boolean isRefunded() {
        return this.refundedAt != null;
    }

    public int getRemainingValue() {
        return this.type == MembershipType.AMOUNT
                ? (remainingAmount == null ? 0 : remainingAmount)
                : (remainingCount == null ? 0 : remainingCount);
    }
}
