-- 회원권/구독 환불 + checkout_id 묶음 태그(2026-10-14)

-- 1) 회원권/구독에도 예약 환불(booking_refunds)과 같은 모양의 환불 장부 테이블을 추가.
--    두 엔티티 다 상태 컬럼이 없었으므로(만료/소진은 날짜·잔여량으로만 판단) refunded_at을 새로
--    추가해 "환불됨"을 터미널 상태로 표시(한 번 찍히면 재환불 불가, 결제 모달의 차감 피커에서도 제외)
CREATE TABLE membership_refunds (
    id                       UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_membership_id   UUID NOT NULL REFERENCES customer_memberships (id) ON DELETE CASCADE,
    method                   VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount                   INTEGER NOT NULL CHECK (amount > 0),
    refunded_by_shop_user_id UUID REFERENCES shop_users (id),
    note                     TEXT,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_membership_refunds_customer_membership_id ON membership_refunds (customer_membership_id);

CREATE TABLE subscription_refunds (
    id                        UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_subscription_id  UUID NOT NULL REFERENCES customer_subscriptions (id) ON DELETE CASCADE,
    method                    VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount                    INTEGER NOT NULL CHECK (amount > 0),
    refunded_by_shop_user_id  UUID REFERENCES shop_users (id),
    note                      TEXT,
    created_at                TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_subscription_refunds_customer_subscription_id ON subscription_refunds (customer_subscription_id);

ALTER TABLE customer_memberships ADD COLUMN refunded_at TIMESTAMPTZ;
ALTER TABLE customer_subscriptions ADD COLUMN refunded_at TIMESTAMPTZ;

-- 2) checkout_id: 수납 처리(CheckoutPage) "수납확인" 한 번에 묶인 이종(異種) 구매들을 "수납 이력"에서
--    한 행으로 보여주기 위한 태그. booking_group_id(방문 단위 묶음, 예약 생성 시점 발급)와는 완전히
--    별개로, 결제 확인 시점에 프론트가 생성(crypto.randomUUID())해서 보냄. CheckoutPage를 거치지
--    않은 일반 결제/구매는 계속 NULL로 남음
ALTER TABLE bookings ADD COLUMN checkout_id UUID;
ALTER TABLE customer_memberships ADD COLUMN checkout_id UUID;
ALTER TABLE customer_subscriptions ADD COLUMN checkout_id UUID;
ALTER TABLE credit_transactions ADD COLUMN checkout_id UUID;

CREATE INDEX idx_bookings_checkout_id ON bookings (checkout_id);
CREATE INDEX idx_customer_memberships_checkout_id ON customer_memberships (checkout_id);
CREATE INDEX idx_customer_subscriptions_checkout_id ON customer_subscriptions (checkout_id);
CREATE INDEX idx_credit_transactions_checkout_id ON credit_transactions (checkout_id);
