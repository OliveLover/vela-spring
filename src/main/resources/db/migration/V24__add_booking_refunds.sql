-- 예약 결제 환불 내역(카드/현금/계좌이체로 돌려준 금액) — booking_payments와 완전히 같은 모양에
-- 처리자/사유만 추가. 선결제(크레딧) 환불은 여기 안 담기고 기존 credit_transactions에 한 줄
-- 남는 방식으로 처리됨(크레딧은 PaymentMethod가 아니라 별도 체계라 기존 패턴 그대로 재사용).
-- 예약 자체(bookings.total_amount/paid_amount 등)는 환불해도 안 바뀜 — 그 시점 결제 내역은
-- 그대로 두고, "그 뒤에 얼마를 돌려줬는지"를 이 테이블에 별도로 쌓음(이력 보존 우선)
CREATE TABLE booking_refunds (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_id              UUID NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    method                  VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount                  INTEGER NOT NULL CHECK (amount > 0),
    refunded_by_shop_user_id UUID REFERENCES shop_users (id),
    note                    TEXT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_refunds_booking_id ON booking_refunds (booking_id);
