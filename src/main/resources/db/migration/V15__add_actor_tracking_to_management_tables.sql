-- 고객/서비스/회원권/정기구독/직원 관리 화면에서 등록자/수정자를 보여주기 위해 추가.
-- 기존 행은 누가 만들고 고쳤는지 기록이 없어서 NULL로 남음(소급 적용 안 함) — 프론트는 NULL이면 "-"로 표시
ALTER TABLE customers
    ADD COLUMN created_by_shop_user_id UUID REFERENCES shop_users (id),
    ADD COLUMN updated_by_shop_user_id UUID REFERENCES shop_users (id);

ALTER TABLE services
    ADD COLUMN created_by_shop_user_id UUID REFERENCES shop_users (id),
    ADD COLUMN updated_by_shop_user_id UUID REFERENCES shop_users (id);

ALTER TABLE membership_plans
    ADD COLUMN created_by_shop_user_id UUID REFERENCES shop_users (id),
    ADD COLUMN updated_by_shop_user_id UUID REFERENCES shop_users (id);

ALTER TABLE subscription_plans
    ADD COLUMN created_by_shop_user_id UUID REFERENCES shop_users (id),
    ADD COLUMN updated_by_shop_user_id UUID REFERENCES shop_users (id);

ALTER TABLE shop_users
    ADD COLUMN created_by_shop_user_id UUID REFERENCES shop_users (id),
    ADD COLUMN updated_by_shop_user_id UUID REFERENCES shop_users (id);
