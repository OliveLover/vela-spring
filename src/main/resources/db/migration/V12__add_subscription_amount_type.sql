-- ================================================================
-- 정기구독 항목에 금액형(AMOUNT) 지원 추가 — 지금까지는 횟수형(COUNT)만 있었음. 금액형은
-- 기본적으로 횟수형과 같은 "이월 없음"(매 주기 금액을 그대로 덮어씀)이지만, 상품 단위로
-- "이월 허용" 옵션을 켤 수 있음 — 이월 허용 시 리필마다 remaining_amount = amount_per_cycle +
-- min(이전 remaining_amount, rollover_cap_amount)로 계산(상한 있어서 무한히 안 쌓임) — 2026-10-04
-- ================================================================

ALTER TABLE subscription_plan_items
    ADD COLUMN type VARCHAR(10) NOT NULL DEFAULT 'COUNT' CHECK (type IN ('AMOUNT', 'COUNT'));
ALTER TABLE subscription_plan_items ALTER COLUMN count_per_cycle DROP NOT NULL;
ALTER TABLE subscription_plan_items ADD COLUMN amount_per_cycle INTEGER CHECK (amount_per_cycle >= 1);
ALTER TABLE subscription_plan_items ADD COLUMN allow_rollover BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE subscription_plan_items ADD COLUMN rollover_cap_amount INTEGER CHECK (rollover_cap_amount >= 0);

ALTER TABLE customer_subscription_items
    ADD COLUMN type VARCHAR(10) NOT NULL DEFAULT 'COUNT' CHECK (type IN ('AMOUNT', 'COUNT'));
ALTER TABLE customer_subscription_items ALTER COLUMN count_per_cycle DROP NOT NULL;
ALTER TABLE customer_subscription_items ALTER COLUMN remaining_count DROP NOT NULL;
ALTER TABLE customer_subscription_items ADD COLUMN amount_per_cycle INTEGER CHECK (amount_per_cycle >= 1);
ALTER TABLE customer_subscription_items ADD COLUMN allow_rollover BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE customer_subscription_items ADD COLUMN rollover_cap_amount INTEGER CHECK (rollover_cap_amount >= 0);
ALTER TABLE customer_subscription_items ADD COLUMN remaining_amount INTEGER;
