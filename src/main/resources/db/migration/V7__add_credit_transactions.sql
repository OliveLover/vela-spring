-- 고객 선결제 크레딧 잔액(customers.credit_amount)의 적립/사용 이력을 남기는 장부.
-- booking_payments(실제 카드/현금/계좌이체)와는 성격이 달라서 별도 테이블로 둠.
CREATE TABLE credit_transactions (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_id   UUID NOT NULL REFERENCES customers (id) ON DELETE CASCADE,
    -- 이 거래가 발생한 예약(있으면). 예약이 삭제돼도 장부 기록 자체는 남겨야 해서 CASCADE 대신 SET NULL
    booking_id    UUID REFERENCES bookings (id) ON DELETE SET NULL,
    -- 양수=적립(잔액 증가), 음수=사용(잔액 감소)
    amount        INTEGER NOT NULL,
    -- 이 거래 직후의 잔액 — 매번 과거 거래를 다 더하지 않고도 특정 시점 잔액을 바로 알 수 있게
    balance_after INTEGER NOT NULL,
    note          VARCHAR(255),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_credit_transactions_customer_id ON credit_transactions (customer_id);
