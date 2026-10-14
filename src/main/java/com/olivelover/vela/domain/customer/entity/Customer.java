package com.olivelover.vela.domain.customer.entity;

import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Entity
@Table(name = "customers")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Customer extends BaseTimeEntity {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "phone", nullable = false, length = 20)
    private String phone;

    @Column(name = "memo", columnDefinition = "TEXT")
    private String memo;

    @Column(name = "visit_count", nullable = false)
    private int visitCount;

    @Column(name = "no_show_count", nullable = false)
    private int noShowCount;

    @Column(name = "cancel_count", nullable = false)
    private int cancelCount;

    @Column(name = "refund_count", nullable = false)
    private int refundCount;

    @Column(name = "unpaid_amount", nullable = false)
    private int unpaidAmount;

    @Column(name = "unpaid_count", nullable = false)
    private int unpaidCount;

    // 초과결제/선결제로 쌓인 범용 크레딧 잔액(회원권과는 별개 — 특정 서비스에 묶인 횟수제가 아니라
    // 어떤 예약에든 쓸 수 있는 돈 단위)
    @Column(name = "credit_amount", nullable = false)
    private int creditAmount;

    @Column(name = "last_visited_at")
    private OffsetDateTime lastVisitedAt;

    @Column(name = "is_blacklisted", nullable = false)
    private boolean isBlacklisted;

    @Column(name = "blacklist_reason", length = 255)
    private String blacklistReason;

    @Column(name = "blacklisted_at")
    private OffsetDateTime blacklistedAt;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", length = 10)
    private Gender gender;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_shop_user_id")
    private ShopUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_shop_user_id")
    private ShopUser updatedBy;

    @Builder
    private Customer(Shop shop, String name, String phone, String memo, LocalDate birthDate, Gender gender, ShopUser createdBy) {
        this.shop = shop;
        this.name = name;
        this.phone = phone;
        this.memo = memo;
        this.birthDate = birthDate;
        this.gender = gender;
        this.createdBy = createdBy;
        this.updatedBy = createdBy;
        this.visitCount = 0;
        this.noShowCount = 0;
        this.cancelCount = 0;
        this.refundCount = 0;
        this.unpaidAmount = 0;
        this.unpaidCount = 0;
        this.creditAmount = 0;
        this.isBlacklisted = false;
        this.isActive = true;
    }

    public void updateProfile(String name, String phone, String memo, LocalDate birthDate, Gender gender, ShopUser updatedBy) {
        this.name = name;
        this.phone = phone;
        this.memo = memo;
        this.birthDate = birthDate;
        this.gender = gender;
        this.updatedBy = updatedBy;
    }

    public void blacklist(String reason, ShopUser updatedBy) {
        this.isBlacklisted = true;
        this.blacklistReason = reason;
        this.blacklistedAt = OffsetDateTime.now();
        this.updatedBy = updatedBy;
    }

    public void unblacklist(ShopUser updatedBy) {
        this.isBlacklisted = false;
        this.blacklistReason = null;
        this.blacklistedAt = null;
        this.updatedBy = updatedBy;
    }

    public void deactivate() {
        this.isActive = false;
    }

    public void recordVisit() {
        this.visitCount++;
        this.lastVisitedAt = OffsetDateTime.now();
    }

    public void revertVisit() {
        if (this.visitCount > 0) this.visitCount--;
    }

    public void recordCancel() {
        this.cancelCount++;
    }

    public void revertCancel() {
        if (this.cancelCount > 0) this.cancelCount--;
    }

    public void recordNoShow() {
        this.noShowCount++;
    }

    public void revertNoShow() {
        if (this.noShowCount > 0) this.noShowCount--;
    }

    // 환불은 이 앱에서 되돌리는 흐름이 없는 일방향 동작이라 revert는 따로 없음
    public void recordRefund() {
        this.refundCount++;
    }

    // 증감이 아니라 그 시점의 실제 미수금 합계/건수로 매번 다시 맞춤(할인/결제수정 등 변경 경로가
    // 많아서 증감 방식은 어긋나기 쉬움)
    public void updateUnpaidStats(int unpaidAmount, int unpaidCount) {
        this.unpaidAmount = unpaidAmount;
        this.unpaidCount = unpaidCount;
    }

    // delta가 양수면 적립(초과결제), 음수면 차감(크레딧 사용). 0 밑으로는 안 내려가게 방어
    public void adjustCredit(int delta) {
        this.creditAmount = Math.max(this.creditAmount + delta, 0);
    }
}
