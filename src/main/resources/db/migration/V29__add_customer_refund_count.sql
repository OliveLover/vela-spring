ALTER TABLE customers ADD COLUMN refund_count INTEGER NOT NULL DEFAULT 0;

-- 이 컬럼이 생기기 전에 이미 환불된 예약들(단건/그룹 환불 둘 다 각 예약을 refunded로 표시하므로
-- bookings 테이블만 세면 됨)을 고객별로 집계해서 백필
UPDATE customers c
SET refund_count = sub.cnt
FROM (
    SELECT customer_id, COUNT(*) AS cnt
    FROM bookings
    WHERE payment_status = 'refunded'
    GROUP BY customer_id
) sub
WHERE c.id = sub.customer_id;
