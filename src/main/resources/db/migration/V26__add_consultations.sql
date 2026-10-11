-- 상담(Consultation): 서비스/소요시간이 없어 직원이 시작/종료 시각을 직접 입력하는, 예약과
-- 별개인 시간 블록. 상태는 bookings.status와 같은 BookingStatus enum을 그대로 재사용함(별도
-- enum 안 만듦). 결제 개념이 전혀 없어 payment_status/total_amount 등 Booking의 결제 관련
-- 컬럼은 전부 없음
CREATE TABLE consultations (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id                 UUID        NOT NULL REFERENCES shops (id),
    customer_id             UUID        NOT NULL REFERENCES customers (id),
    -- 상담자(담당자) — Booking.shop_user_id와 동일한 "미지정 허용" 패턴
    shop_user_id            UUID        REFERENCES shop_users (id),
    starts_at               TIMESTAMPTZ NOT NULL,
    ends_at                 TIMESTAMPTZ NOT NULL,
    status                  VARCHAR(20) NOT NULL DEFAULT 'CONFIRMED',
    note                    TEXT,
    created_by_shop_user_id UUID REFERENCES shop_users (id),
    updated_by_shop_user_id UUID REFERENCES shop_users (id),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_consultations_time CHECK (starts_at < ends_at)
);

CREATE INDEX idx_consultations_shop_starts ON consultations (shop_id, starts_at);
CREATE INDEX idx_consultations_customer_id ON consultations (customer_id);

-- 상담에서 "예약 잡기"를 하면 그 예약이 어느 상담에서 나왔는지 추적(한 상담 -> 여러 예약 가능)
ALTER TABLE bookings ADD COLUMN consultation_id UUID REFERENCES consultations (id);
CREATE INDEX idx_bookings_consultation_id ON bookings (consultation_id);
