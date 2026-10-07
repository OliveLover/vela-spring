-- "예약 이력" 화면에서 접수자/변경자 컬럼을 보여주기 위해 추가. 기존 예약은 누가 만들고
-- 고쳤는지 기록이 없어서 NULL로 남음(소급 적용 안 함) — 프론트는 NULL이면 "-"로 표시
ALTER TABLE bookings
    ADD COLUMN created_by_shop_user_id UUID REFERENCES shop_users (id),
    ADD COLUMN updated_by_shop_user_id UUID REFERENCES shop_users (id);
