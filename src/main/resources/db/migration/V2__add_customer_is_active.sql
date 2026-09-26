-- 고객 소프트 삭제용 컬럼 추가
-- bookings/revenues가 customer_id를 참조하므로 하드 삭제 대신 is_active로 숨김 처리
ALTER TABLE customers
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;

CREATE INDEX idx_customers_shop_id_is_active ON customers (shop_id, is_active);
