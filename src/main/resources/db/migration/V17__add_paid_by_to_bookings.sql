-- "수납 이력" 화면에서 결제를 처리한 사람을 보여주기 위해 추가. updated_by는 메모 수정 등
-- 결제와 무관한 변경에도 덮어써져서 결제 처리자로 못 쓰므로 별도 컬럼으로 분리.
-- 기존 결제 건은 소급 적용 안 해서 NULL로 남음 — 프론트는 NULL이면 "-"로 표시
ALTER TABLE bookings
    ADD COLUMN paid_by_shop_user_id UUID REFERENCES shop_users (id);
