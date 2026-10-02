-- 고객 선결제 잔액(초과결제로 쌓이는 범용 크레딧). 회원권(서비스별 횟수제)은 별도 개념으로 나중에 추가 예정.
ALTER TABLE customers ADD COLUMN credit_amount INTEGER NOT NULL DEFAULT 0;

-- 이 예약이 고객 크레딧 잔액에 끼친 순영향(양수=잔액에서 끌어다 이 예약에 씀, 음수=이 예약의
-- 초과결제가 잔액으로 적립됨). 결제를 다시 수정/삭제할 때 이전 영향을 정확히 되돌리기 위해 저장.
ALTER TABLE bookings ADD COLUMN credit_delta INTEGER NOT NULL DEFAULT 0;
