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

    @Column(name = "slot_interval", nullable = false)
    private int slotInterval;

    @Column(name = "is_active", nullable = false)
    private boolean isActive;

    @Builder
    private Shop(User owner, String name, String slug) {
        this.owner = owner;
        this.name = name;
        this.slug = slug;
        this.slotInterval = 30;
        this.isActive = true;
    }
}
