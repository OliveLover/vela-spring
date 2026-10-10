-- 한 고객이 한 번 방문해서 서로 다른 시간/서비스/담당자로 여러 건을 예약했을 때, 그 건들을
-- "같은 방문"으로 묶어서 결제를 한 번에 처리하기 위한 테이블. 금액 필드는 없음(식별자 역할만) —
-- 결제는 각 bookings 행에 기존 로직 그대로 적용되고, 결제수단만 그룹 합계 기준으로 나눠 들어감
CREATE TABLE booking_groups (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id                 UUID        NOT NULL REFERENCES shops (id),
    customer_id             UUID        NOT NULL REFERENCES customers (id),
    created_by_shop_user_id UUID        REFERENCES shop_users (id),
    -- 그룹 결제 초과분이 고객 크레딧에 끼친 순영향(재수정 시 되돌리기 위해 저장) — 개별 예약의
    -- credit_delta(그 예약이 쓴 선결제 몫)와는 별개
    credit_delta            INTEGER     NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 단건 예약은 계속 NULL로 남음(소급 적용 안 함) — 그룹에 속한 예약만 채워짐
ALTER TABLE bookings
    ADD COLUMN booking_group_id UUID REFERENCES booking_groups (id);
