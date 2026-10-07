-- 회원권/정기구독 현황에서 만료일·잔여량 등을 수동 조정했을 때 누가 고쳤는지 보여주기 위해
-- 수정자만 추가(등록자는 구매 플로우를 따로 손대야 해서 범위 밖). 기존 행은 NULL로 남음
ALTER TABLE customer_memberships
    ADD COLUMN updated_by_shop_user_id UUID REFERENCES shop_users (id);

ALTER TABLE customer_subscriptions
    ADD COLUMN updated_by_shop_user_id UUID REFERENCES shop_users (id);

ALTER TABLE customer_subscription_items
    ADD COLUMN updated_by_shop_user_id UUID REFERENCES shop_users (id);
