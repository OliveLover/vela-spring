-- ================================================================
-- 정기구독 상품(매장이 파는 템플릿) — 회원권과 달리 "하나의 상품 안에 여러 서비스가 각각
-- 주기(주/월)별 횟수로" 구성됨. 예: 6개월 구독에 큐티클제거 3회/월 + 속눈썹제거 5회/월 +
-- 큐빅아트 1회/주. 이월 없음(리필 시점마다 remaining_count를 count_per_cycle로 그대로 덮어씀,
-- 별도 스케줄러 없이 조회/사용 시점에 지연 계산) — 2026-10-03 설계
-- ================================================================
CREATE TABLE subscription_plans (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id         UUID NOT NULL REFERENCES shops (id) ON DELETE CASCADE,
    name            VARCHAR(100) NOT NULL,
    price           INTEGER NOT NULL CHECK (price >= 0),
    -- 구매일로부터 유효 개월수
    duration_months INTEGER NOT NULL CHECK (duration_months >= 1),
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    is_deleted      BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_subscription_plans_shop_id ON subscription_plans (shop_id);

-- 상품 하나에 여러 줄(서비스별 주기/횟수). 상품 수정 시 통째로 지우고 다시 생성함(개별 수정 없음) —
-- 이미 팔린 구독(customer_subscription_items)은 스냅샷이라 영향 없음
CREATE TABLE subscription_plan_items (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    subscription_plan_id    UUID NOT NULL REFERENCES subscription_plans (id) ON DELETE CASCADE,
    service_id              UUID NOT NULL REFERENCES services (id),
    count_per_cycle         INTEGER NOT NULL CHECK (count_per_cycle >= 1),
    cycle_unit              VARCHAR(10) NOT NULL CHECK (cycle_unit IN ('WEEK', 'MONTH')),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_subscription_plan_items_plan_id ON subscription_plan_items (subscription_plan_id);

-- 고객이 실제로 구매한 구독(상품의 스냅샷 — 나중에 상품이 바뀌어도 이미 산 구독은 그대로 유지)
CREATE TABLE customer_subscriptions (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_id     UUID NOT NULL REFERENCES customers (id) ON DELETE CASCADE,
    -- 어느 상품에서 샀는지(있으면). 상품이 나중에 삭제돼도 이미 산 구독 기록은 남아야 해서 SET NULL
    plan_id         UUID REFERENCES subscription_plans (id) ON DELETE SET NULL,
    name            VARCHAR(100) NOT NULL,
    price_paid      INTEGER NOT NULL CHECK (price_paid >= 0),
    -- 실제로 어떻게 결제받았는지(카드/현금/계좌이체, 섞였으면 NULL) — 수납 화면 매출 집계용
    payment_method  VARCHAR(20),
    purchased_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at      TIMESTAMPTZ NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_customer_subscriptions_customer_id ON customer_subscriptions (customer_id);

-- 구독 안의 서비스별 현재 상태(스냅샷 + 남은 횟수 + 다음 리필 시점). 이월 없음 — 리필 시점이
-- 되면 remaining_count를 count_per_cycle로 그냥 덮어씀(누적 안 함). 리필은 별도 배치 없이
-- 조회/사용 시점에 "다음 리필 시점이 지났으면" 지연 계산으로 처리(CustomerSubscriptionItem.refillIfDue)
CREATE TABLE customer_subscription_items (
    id                          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_subscription_id   UUID NOT NULL REFERENCES customer_subscriptions (id) ON DELETE CASCADE,
    service_id                 UUID REFERENCES services (id),
    service_name                VARCHAR(100) NOT NULL,
    count_per_cycle             INTEGER NOT NULL,
    cycle_unit                  VARCHAR(10) NOT NULL CHECK (cycle_unit IN ('WEEK', 'MONTH')),
    remaining_count             INTEGER NOT NULL,
    next_refill_at              TIMESTAMPTZ NOT NULL,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_customer_subscription_items_subscription_id ON customer_subscription_items (customer_subscription_id);

-- 구독 아이템 적립(리필)/사용 장부 — credit_transactions, membership_transactions와 같은 패턴
CREATE TABLE subscription_transactions (
    id                              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_subscription_item_id   UUID NOT NULL REFERENCES customer_subscription_items (id) ON DELETE CASCADE,
    booking_id                      UUID REFERENCES bookings (id) ON DELETE SET NULL,
    -- 양수=적립(구매/리필), 음수=사용. 항상 횟수 단위
    amount                          INTEGER NOT NULL,
    balance_after                   INTEGER NOT NULL,
    note                            VARCHAR(255),
    created_at                      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_subscription_transactions_item_id ON subscription_transactions (customer_subscription_item_id);

-- 예약이 사용한 구독 아이템(있으면) — bookings.membership_id/membership_delta와 같은 패턴
ALTER TABLE bookings ADD COLUMN subscription_item_id UUID REFERENCES customer_subscription_items (id) ON DELETE SET NULL;
ALTER TABLE bookings ADD COLUMN subscription_delta INTEGER NOT NULL DEFAULT 0;
