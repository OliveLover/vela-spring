-- SaaS 요금제(Vela가 매장에 과금하는 플랜) — 매장이 자기 고객에게 파는
-- membership_plans/subscription_plans와는 완전히 별개. 다단계 요금제는 이 시장에 안 맞는다고
-- 결론 내려서(2026-11 SaaS 모네타이제이션 로드맵 논의) 당장은 테스트용 플랜 1개만 시드함
CREATE TABLE plans (
    id                    UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    name                  VARCHAR(100) NOT NULL,
    description           TEXT,
    sort_order            INTEGER      NOT NULL DEFAULT 0,
    price                 INTEGER      NOT NULL DEFAULT 0,
    annual_price          INTEGER      NOT NULL DEFAULT 0,
    max_staff             INTEGER,
    max_photo_per_session INTEGER,
    is_active             BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- 매장(Shop) 단위로 구독 — User가 아니라 Shop에 거는 이유: 플랜이 가리는 건 "이 매장이 쓸 수
-- 있는 기능/한도"(직원 수, 시술 사진 등)라서 매장에 붙어야 함. 플랜이 삭제돼도 매장 자체가
-- 사라지면 안 되므로 ON DELETE SET NULL(플랜 삭제 시 소속 매장은 플랜 없음 상태로 떨어짐)
ALTER TABLE shops ADD COLUMN plan_id UUID REFERENCES plans (id) ON DELETE SET NULL;

INSERT INTO plans (name, description, sort_order, price, annual_price, max_staff, max_photo_per_session, is_active)
VALUES ('테스트 플랜', '요금제 확정 전까지 임시로 쓰는 테스트용 플랜', 1, 0, 0, NULL, NULL, TRUE);
