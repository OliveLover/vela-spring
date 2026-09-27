package com.olivelover.vela.domain.customer.entity;

import com.olivelover.vela.domain.shop.entity.Shop;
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

    @Column(name = "unpaid_amount", nullable = false)
    private int unpaidAmount;

    @Column(name = "unpaid_count", nullable = false)
    private int unpaidCount;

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

    @Builder
    private Customer(Shop shop, String name, String phone, String memo, LocalDate birthDate, Gender gender) {
        this.shop = shop;
        this.name = name;
        this.phone = phone;
        this.memo = memo;
        this.birthDate = birthDate;
        this.gender = gender;
        this.visitCount = 0;
        this.noShowCount = 0;
        this.cancelCount = 0;
        this.unpaidAmount = 0;
        this.unpaidCount = 0;
        this.isBlacklisted = false;
        this.isActive = true;
    }

    public void updateProfile(String name, String phone, String memo, LocalDate birthDate, Gender gender) {
        this.name = name;
        this.phone = phone;
        this.memo = memo;
        this.birthDate = birthDate;
        this.gender = gender;
    }

    public void blacklist(String reason) {
        this.isBlacklisted = true;
        this.blacklistReason = reason;
        this.blacklistedAt = OffsetDateTime.now();
    }

    public void unblacklist() {
        this.isBlacklisted = false;
        this.blacklistReason = null;
        this.blacklistedAt = null;
    }

    public void deactivate() {
        this.isActive = false;
    }
}
