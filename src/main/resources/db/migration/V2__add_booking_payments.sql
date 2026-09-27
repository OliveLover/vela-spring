-- ================================================================
-- Booking Payments (카드/현금/계좌이체 등으로 나눠 결제한 내역)
-- ================================================================
CREATE TABLE booking_payments (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_id  UUID NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    method      VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount      INTEGER NOT NULL CHECK (amount > 0),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_payments_booking_id ON booking_payments (booking_id);
