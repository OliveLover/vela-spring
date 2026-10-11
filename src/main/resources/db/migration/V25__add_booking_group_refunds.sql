-- 그룹(묶음 크기 2+) 전체 환불 내역(카드/현금/계좌이체로 돌려준 금액) — booking_refunds와 완전히
-- 같은 모양이지만 예약(Booking) 하나가 아니라 BookingGroup 전체에 귀속됨(그룹 결제가 예약별로
-- 안 쪼개져 있는 것과 같은 이유). 선결제(크레딧) 환불은 여기 안 담기고 기존 credit_transactions에
-- 한 줄 남는 방식으로 처리됨(단건 환불과 동일 패턴)
CREATE TABLE booking_group_refunds (
    id                       UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_group_id        UUID NOT NULL REFERENCES booking_groups (id) ON DELETE CASCADE,
    method                   VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount                   INTEGER NOT NULL CHECK (amount > 0),
    refunded_by_shop_user_id UUID REFERENCES shop_users (id),
    note                     TEXT,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_group_refunds_booking_group_id ON booking_group_refunds (booking_group_id);
