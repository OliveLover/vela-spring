-- 알림 클릭 시 해당 화면으로 바로 이동시키기 위한 대상 정보(2026-11-10)
ALTER TABLE shop_activities
    ADD COLUMN target_type VARCHAR(30),
    ADD COLUMN target_id   UUID,
    ADD COLUMN target_date DATE;
