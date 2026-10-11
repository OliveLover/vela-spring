-- 예약을 처음 등록한 시점에 "YYYYMMDD-순번" 형태로 한 번만 발급되는 예약번호(2026-10-10) —
-- 결제 여부/재수정과 무관하게 그 예약이 존재하는 동안 계속 유지됨(수납번호와는 완전히 별개 순번).
-- 단건은 bookings에, 그룹은 booking_groups에 하나씩만 저장(그룹 안 개별 예약엔 따로 안 둠)
CREATE TABLE booking_number_counters (
    shop_id      UUID NOT NULL REFERENCES shops (id),
    booking_date DATE NOT NULL,
    last_seq     INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (shop_id, booking_date)
);

ALTER TABLE bookings ADD COLUMN booking_number VARCHAR(20);
ALTER TABLE booking_groups ADD COLUMN booking_number VARCHAR(20);
