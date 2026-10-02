-- 회원권을 살 때 실제로 어떻게 돈을 받았는지(카드/현금/계좌이체) 기록
ALTER TABLE customer_memberships ADD COLUMN payment_method VARCHAR(20)
    CHECK (payment_method IN ('CARD', 'CASH', 'TRANSFER'));

-- 크레딧 장부 중 수납 화면에서 직접 "지금 N원 충전"으로 만든 거래만 결제수단을 남김
-- (예약 초과결제로 자동 적립/소비되는 거래는 실제 돈이 오간 게 아니라서 NULL로 둠)
ALTER TABLE credit_transactions ADD COLUMN method VARCHAR(20)
    CHECK (method IN ('CARD', 'CASH', 'TRANSFER'));
