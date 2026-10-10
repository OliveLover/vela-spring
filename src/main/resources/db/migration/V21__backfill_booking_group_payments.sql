-- V20 이전에 결제 확인된 그룹들은 결제수단(카드/현금/계좌이체)이 예약별로 쪼개져
-- booking_payments에 들어가 있어서, 그룹 단위로만 조회하는 새 PaymentModal/수납 이력에
-- "결제 방법"이 아예 비어 보이는 문제가 생김 — 같은 그룹·같은 결제수단끼리 합쳐서
-- booking_group_payments로 백필(기존 booking_payments 행은 그대로 둠, 더 이상 안 쓰일 뿐)
INSERT INTO booking_group_payments (booking_group_id, method, amount, created_at, updated_at)
SELECT b.booking_group_id, bp.method, SUM(bp.amount), MIN(bp.created_at), MIN(bp.created_at)
FROM booking_payments bp
JOIN bookings b ON b.id = bp.booking_id
WHERE b.booking_group_id IS NOT NULL
GROUP BY b.booking_group_id, bp.method;
