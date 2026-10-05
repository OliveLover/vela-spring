package com.olivelover.vela.domain.subscription.entity;

// 회원권의 MembershipType과 같은 개념(금액형/횟수형)이지만 도메인을 안 섞으려고 구독 쪽에 따로 둠
public enum SubscriptionItemType {
    AMOUNT, COUNT
}
