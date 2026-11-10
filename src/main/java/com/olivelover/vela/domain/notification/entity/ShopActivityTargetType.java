package com.olivelover.vela.domain.notification.entity;

// 알림 클릭 시 프론트가 어느 화면으로 이동시킬지 판단하는 용도 — targetId와 짝을 이룸
public enum ShopActivityTargetType {
    // 그룹 예약(여러 서비스 한 방문)도 그냥 BOOKING — 프론트의 예약 상세 모달이 어차피
    // booking_group_id로 같은 그룹 멤버를 전부 찾아서 보여주는 로직을 이미 갖고 있어서,
    // 그룹에 속한 예약 중 아무거나 하나(대표 1건)의 id만 있으면 충분함(2026-11-10)
    BOOKING,
    STAFF,
    SERVICE,
    MEMBERSHIP_PLAN,
    SUBSCRIPTION_PLAN,
    CUSTOMER
}
