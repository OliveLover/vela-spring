-- ================================================================
-- Booking Group Payments (그룹 결제 시 카드/현금/계좌이체 등 결제 수단 내역 —
-- 예약별로 쪼개지 않고 그룹 단위로 그대로 저장)
-- ================================================================
CREATE TABLE booking_group_payments (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_group_id  UUID NOT NULL REFERENCES booking_groups (id) ON DELETE CASCADE,
    method            VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount            INTEGER NOT NULL CHECK (amount > 0),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_group_payments_booking_group_id ON booking_group_payments (booking_group_id);
