-- 예약 결제에서 회원권을 차감해 쓸 수 있게 — credit_delta(선결제 크레딧)와 같은 패턴.
-- membership_id: 이 예약이 사용한 회원권(있으면). 예약을 다시 수정/삭제할 때 이전 사용분을
-- 되돌리기 위해 필요. 회원권이 삭제돼도 예약 기록은 남아야 하므로 SET NULL
-- membership_delta: 이 회원권 사용이 예약의 미수금 계산에 커버한 금액(원 단위) — 금액형은
-- 실제 차감된 금액과 같고, 횟수형은 1회 사용으로 남은 청구액 전부를 커버한 값
ALTER TABLE bookings ADD COLUMN membership_id UUID REFERENCES customer_memberships (id) ON DELETE SET NULL;
ALTER TABLE bookings ADD COLUMN membership_delta INTEGER NOT NULL DEFAULT 0;
