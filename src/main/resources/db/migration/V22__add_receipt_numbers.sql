-- 결제 확인을 처음 누른 시점에 "YYYYMMDD-순번" 형태로 한 번만 발급되는 수납번호(영수증 번호).
-- 재수정해도 그대로 유지되고, 전체 삭제(결제 되돌리기) 후 다시 결제하면 새로 발급됨 — 실제 영수증을
-- 취소하고 다시 끊는 것과 같은 개념. 단건은 bookings에, 그룹은 booking_groups에 하나씩만 저장
-- (그룹 안 개별 예약에는 따로 안 둠 — 수납 내역은 늘 그룹 단위 하나로 보여주므로)
CREATE TABLE receipt_number_counters (
    shop_id      UUID NOT NULL REFERENCES shops (id),
    receipt_date DATE NOT NULL,
    last_seq     INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (shop_id, receipt_date)
);

ALTER TABLE bookings ADD COLUMN receipt_number VARCHAR(20);
ALTER TABLE booking_groups ADD COLUMN receipt_number VARCHAR(20);
