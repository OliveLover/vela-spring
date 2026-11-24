-- SaaS 구독 상세(요금제 CRUD 자체는 V8에서 이미 만듦) — 매장당 정확히 1개, 상태/결제주기/기간을
-- 추적함. 아직 실제 결제 연동 전이라 전부 관리자가 수동으로 관리함(2026-11-23). 플랜 배정은
-- 여전히 shops.plan_id가 유일한 출처 — 이 테이블은 그 위에 상태/주기/기간 메타데이터만 얹음
CREATE TABLE shop_subscriptions (
    id                    UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id               UUID NOT NULL UNIQUE REFERENCES shops (id) ON DELETE CASCADE,
    status                VARCHAR(20) NOT NULL DEFAULT 'TRIALING',
    billing_cycle         VARCHAR(10) NOT NULL DEFAULT 'MONTHLY',
    trial_ends_at         DATE,
    current_period_start  DATE,
    current_period_end    DATE,
    cancelled_at          DATE,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 변경 이력 — 플랜/상태 스냅샷을 이름 문자열로 그대로 저장(나중에 플랜이 지워져도 기록은 남게)
CREATE TABLE shop_subscription_histories (
    id                    UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_subscription_id  UUID NOT NULL REFERENCES shop_subscriptions (id) ON DELETE CASCADE,
    previous_plan_name    VARCHAR(100),
    new_plan_name         VARCHAR(100),
    previous_status       VARCHAR(20),
    new_status            VARCHAR(20),
    reason                TEXT,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_shop_subscription_histories_subscription_id ON shop_subscription_histories (shop_subscription_id);

-- 기존 매장 전부에 구독 행을 백필 — 이미 플랜이 배정돼 있으면 ACTIVE, 아니면 TRIALING
INSERT INTO shop_subscriptions (shop_id, status, billing_cycle)
SELECT id, CASE WHEN plan_id IS NOT NULL THEN 'ACTIVE' ELSE 'TRIALING' END, 'MONTHLY'
FROM shops;
