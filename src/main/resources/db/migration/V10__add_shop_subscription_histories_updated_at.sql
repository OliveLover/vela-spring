-- ShopSubscriptionHistory가 다른 엔티티들처럼 BaseTimeEntity(created_at+updated_at)를
-- 상속하는데 V9에서 updated_at을 빠뜨림(이력은 불변이라 실제로 갱신되진 않지만, 스키마
-- 검증이 요구하는 컬럼이라 추가함, 2026-11-24)
ALTER TABLE shop_subscription_histories ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
