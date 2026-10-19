-- 직원이 여러 매장에 동시에 소속될 수 있게 되면서, refresh_token만으로 "어느 매장으로
-- 로그인했었는지"를 알아야 할 필요가 생김(재발급 시점엔 더 이상 유저당 매장을 하나로
-- 가정할 수 없음) — 로그인 시점에 고른 매장을 토큰에 같이 저장해서 재발급 때 그대로 재사용
ALTER TABLE refresh_tokens ADD COLUMN shop_id UUID REFERENCES shops (id);

CREATE INDEX idx_refresh_tokens_shop_id ON refresh_tokens (shop_id);
