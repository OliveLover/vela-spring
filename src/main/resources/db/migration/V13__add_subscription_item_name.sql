-- ================================================================
-- 금액형(AMOUNT) 구독 항목은 회원권 금액형처럼 특정 서비스에 묶이지 않음(포인트처럼 아무
-- 시술에나 쓸 수 있음) — service_id를 선택적으로 바꾸고, 서비스가 없을 때 쓸 자체 이름(name)
-- 컬럼 추가. 횟수형은 기존처럼 서비스 필수, name은 안 씀(서비스 이름을 그대로 표시) — 2026-10-04
-- ================================================================
ALTER TABLE subscription_plan_items ALTER COLUMN service_id DROP NOT NULL;
ALTER TABLE subscription_plan_items ADD COLUMN name VARCHAR(100);
