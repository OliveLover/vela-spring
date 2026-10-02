-- ================================================================
-- 회원권 상품(매장이 파는 템플릿) — 서비스 관리와 같은 패턴(is_active 토글 + is_deleted 소프트삭제)
-- 금액형(AMOUNT, 아무 시술에나 쓰는 선결제 — "토탈회원권")과 횟수형(COUNT, 특정 서비스에 묶인
-- 횟수제 — "발관리 6회권") 두 가지. 어느 쪽이든 유효기간(구매일로부터 며칠) 설정 가능.
-- ================================================================
CREATE TABLE membership_plans (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id         UUID NOT NULL REFERENCES shops (id) ON DELETE CASCADE,
    name            VARCHAR(100) NOT NULL,
    type            VARCHAR(10) NOT NULL CHECK (type IN ('AMOUNT', 'COUNT')),
    -- COUNT 타입만 필수(어떤 서비스에 쓸 수 있는 회원권인지). 서비스 자체는 소프트삭제만 하므로 참조 유지됨
    service_id      UUID REFERENCES services (id),
    price           INTEGER NOT NULL CHECK (price >= 0),
    -- AMOUNT 타입: 충전되는 금액. COUNT 타입: NULL
    granted_amount  INTEGER,
    -- COUNT 타입: 충전되는 횟수. AMOUNT 타입: NULL
    granted_count   INTEGER,
    -- 구매일로부터 유효 일수. NULL이면 무기한
    valid_days      INTEGER,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    is_deleted      BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_membership_plans_shop_id ON membership_plans (shop_id);

-- ================================================================
-- 고객이 실제로 구매한 회원권(상품의 스냅샷 — 나중에 상품이 바뀌어도 이미 산 회원권은 그대로 유지)
-- ================================================================
CREATE TABLE customer_memberships (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_id       UUID NOT NULL REFERENCES customers (id) ON DELETE CASCADE,
    -- 어느 상품에서 샀는지(있으면). 상품이 나중에 삭제돼도 이미 산 회원권 기록은 남아야 해서 SET NULL
    plan_id           UUID REFERENCES membership_plans (id) ON DELETE SET NULL,
    name              VARCHAR(100) NOT NULL,
    type              VARCHAR(10) NOT NULL CHECK (type IN ('AMOUNT', 'COUNT')),
    service_id        UUID REFERENCES services (id),
    total_amount      INTEGER,
    remaining_amount  INTEGER,
    total_count       INTEGER,
    remaining_count   INTEGER,
    price_paid        INTEGER NOT NULL CHECK (price_paid >= 0),
    purchased_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at        TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_customer_memberships_customer_id ON customer_memberships (customer_id);

-- ================================================================
-- 회원권 적립/사용 장부 — credit_transactions와 같은 패턴
-- ================================================================
CREATE TABLE membership_transactions (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_membership_id  UUID NOT NULL REFERENCES customer_memberships (id) ON DELETE CASCADE,
    booking_id              UUID REFERENCES bookings (id) ON DELETE SET NULL,
    -- 양수=적립(구매), 음수=사용. 금액형 회원권이면 원 단위, 횟수형이면 횟수 단위
    amount                  INTEGER NOT NULL,
    balance_after           INTEGER NOT NULL,
    note                    VARCHAR(255),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_membership_transactions_customer_membership_id ON membership_transactions (customer_membership_id);
