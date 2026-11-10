-- 헤더 종모양 알림 피드용 — 같은 매장 내 오너/직원이 한 행동을 "누가 뭘 언제"로 기록
CREATE TABLE shop_activities (
    id                   UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id              UUID        NOT NULL REFERENCES shops (id) ON DELETE CASCADE,
    actor_shop_user_id   UUID        REFERENCES shop_users (id),
    actor_name           VARCHAR(50) NOT NULL,
    message              VARCHAR(255) NOT NULL,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_shop_activities_shop_created ON shop_activities (shop_id, created_at DESC);
