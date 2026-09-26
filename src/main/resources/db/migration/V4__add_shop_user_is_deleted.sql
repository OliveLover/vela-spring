-- is_active(퇴사/재입사 토글)와 별개로 실제 삭제 여부를 나타내는 컬럼 추가
-- is_deleted=true면 is_active 값과 무관하게 목록에서 항상 숨김
ALTER TABLE shop_users
    ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_shop_users_shop_id_is_deleted ON shop_users (shop_id, is_deleted);
