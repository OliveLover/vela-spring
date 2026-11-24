-- 신규 가입 매장에 자동으로 배정할 "기본 구독" 플랜 지정용(2026-11-24) — 항상 많아야 1개만
-- true(여러 개 동시에 true가 되지 않도록 서비스 레이어에서 보장). 기존에 유일한 플랜을 기본값으로
-- 지정해서, 가입 시점에 배정할 플랜이 항상 있게 함
ALTER TABLE plans ADD COLUMN is_default BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE plans SET is_default = TRUE WHERE id = (SELECT id FROM plans ORDER BY created_at LIMIT 1);
