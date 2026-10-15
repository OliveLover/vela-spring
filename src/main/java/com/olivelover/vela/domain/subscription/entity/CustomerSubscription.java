package com.olivelover.vela.domain.subscription.entity;

import com.olivelover.vela.domain.booking.entity.PaymentMethod;
import com.olivelover.vela.domain.customer.entity.Customer;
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

// 고객이 실제로 구매한 정기구독 — 상품(SubscriptionPlan)의 스냅샷(이름/가격). 나중에 상품이
// 바뀌거나 삭제돼도 이미 산 구독은 그대로 유지됨(예약의 BookingItem과 같은 패턴). 서비스별
// 남은 횟수/리필 시점은 CustomerSubscriptionItem에 따로 있음(한 구독에 여러 개)
@Getter
@Entity
@Table(name = "customer_subscriptions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerSubscription extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    // 어느 상품에서 샀는지(있으면) — 상품이 삭제돼도 이 구독 자체는 영향 없음
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plan_id")
    private SubscriptionPlan plan;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "price_paid", nullable = false)
    private int pricePaid;

    // 실제로 어떻게 결제받았는지(카드/현금/계좌이체) — 결제수단이 섞였으면 null
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 20)
    private PaymentMethod paymentMethod;

    @Column(name = "purchased_at", nullable = false)
    private OffsetDateTime purchasedAt;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    // 유효기간을 수동 조정했을 때 누가 고쳤는지(등록자는 범위 밖 — 구매 플로우는 액터를 안 받음)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_shop_user_id")
    private ShopUser updatedBy;

    // 환불됐는지(2026-10-14) — 상태 컬럼이 따로 없어서 이 값의 유무로 "환불됨"을 터미널 상태로
    // 나타냄. 한 번 찍히면 재환불/재사용(결제 모달 차감) 둘 다 막힘
    @Column(name = "refunded_at")
    private OffsetDateTime refundedAt;

    // 수납 처리(CheckoutPage)에서 예약/회원권/크레딧과 한 번에 묶어 결제했을 때만 값이 있는 꼬리표 —
    // booking_group_id(방문 단위 묶음)와는 별개 축. 구매 시점에 한 번만 세팅됨
    @Column(name = "checkout_id")
    private UUID checkoutId;

    @Builder
    private CustomerSubscription(Customer customer, SubscriptionPlan plan, String name, int pricePaid,
                                  PaymentMethod paymentMethod, OffsetDateTime expiresAt, UUID checkoutId) {
        this.customer = customer;
        this.plan = plan;
        this.name = name;
        this.pricePaid = pricePaid;
        this.paymentMethod = paymentMethod;
        this.purchasedAt = OffsetDateTime.now();
        this.expiresAt = expiresAt;
        this.checkoutId = checkoutId;
    }

    // 만료일 당일까지는 전부 쓸 수 있어야 함 — 회원권(CustomerMembership.isExpired())과 같은 이유로
    // 정확한 시각이 아니라 달력 날짜로 비교
    public boolean isExpired() {
        LocalDate expiryDate = expiresAt.atZoneSameInstant(ZoneId.systemDefault()).toLocalDate();
        LocalDate today = OffsetDateTime.now().atZoneSameInstant(ZoneId.systemDefault()).toLocalDate();
        return expiryDate.isBefore(today);
    }

    // "회원권·구독 조정" 화면에서 직원이 직접 유효기간을 조정할 때 씀(연장/단축) — 회원권과 달리
    // 구독은 무기한이 없어서 null 불가
    public void updateExpiresAt(OffsetDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public void markUpdatedBy(ShopUser updatedBy) {
        this.updatedBy = updatedBy;
    }

    // 환불 처리(2026-10-14) — 남은 금액/횟수는 호출 전에 서비스가 이미 각 항목(CustomerSubscriptionItem)을
    // setRemainingValue(0)으로 소멸시켜놓음. 한 번 찍히면 터미널 상태(재환불 불가)
    public void markRefunded(ShopUser updatedBy) {
        this.refundedAt = OffsetDateTime.now();
        this.updatedBy = updatedBy;
    }

    public boolean isRefunded() {
        return this.refundedAt != null;
    }
}
