-- is_active(토글, 계속 노출)와 별개로 실제 삭제 여부를 나타내는 컬럼 추가
-- is_deleted=true면 is_active 값과 무관하게 목록에서 항상 숨김
ALTER TABLE services
    ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_services_shop_id_is_deleted ON services (shop_id, is_deleted);
