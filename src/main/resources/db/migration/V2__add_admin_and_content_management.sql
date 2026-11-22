-- ================================================================
-- SUPER_ADMIN 역할 + 점검모드/버전 변경로그/화면별 튜토리얼 (2026-11-22)
-- ================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

ALTER TABLE users DROP CONSTRAINT users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check
    CHECK (role IN ('OWNER', 'MANAGER', 'STAFF', 'SUPER_ADMIN'));

ALTER TABLE shop_users DROP CONSTRAINT shop_users_role_check;
ALTER TABLE shop_users ADD CONSTRAINT shop_users_role_check
    CHECK (role IN ('OWNER', 'MANAGER', 'STAFF', 'SUPER_ADMIN'));

-- SUPER_ADMIN 전용 TOTP 비밀키(개발자가 1회성으로 직접 채움) + 변경로그 뱃지 계산용 컬럼
ALTER TABLE users
    ADD COLUMN totp_secret VARCHAR(64),
    ADD COLUMN last_seen_changelog_at TIMESTAMPTZ;

-- 관리자 계정 앵커 — 기존 로그인/JWT 파이프라인(shopUserId/shopId가 non-nullable)을 1바이트도
-- 안 바꾸고 그대로 통과시키기 위해, OWNER 가입과 동일한 모양으로 매장(Shop)+직원행(ShopUser)도
-- 같이 만들어 둠. 이 매장엔 실제 예약/고객 데이터가 전혀 안 쌓이는 기술적 앵커일 뿐임.
-- 비밀번호는 임시값(로그인 전 반드시 재설정), totp_secret은 비워둠 — 개발자가 배포 후
-- 직접 UPDATE로 채우고 그 비밀키로 만든 otpauth:// URI를 구글 OTP 앱에 등록할 것
DO $$
DECLARE
    admin_user_id UUID := uuid_generate_v4();
    admin_shop_id UUID := uuid_generate_v4();
BEGIN
    INSERT INTO users (id, email, password, name, role, is_active, email_verified)
    VALUES (admin_user_id, 'admin@velabook.co.kr', crypt('ChangeMe!TEMP', gen_salt('bf', 10)), 'Vela Admin', 'SUPER_ADMIN', true, true);

    INSERT INTO shops (id, owner_id, name, slug)
    VALUES (admin_shop_id, admin_user_id, 'Vela Admin', '__admin__');

    INSERT INTO shop_users (shop_id, user_id, email, name, role)
    VALUES (admin_shop_id, admin_user_id, 'admin@velabook.co.kr', 'Vela Admin', 'SUPER_ADMIN');
END $$;

-- 점검모드처럼 "값 하나"만 있으면 되는 설정용 범용 키-값 테이블
CREATE TABLE admin_settings (
    key         VARCHAR(50) PRIMARY KEY,
    value       TEXT NOT NULL,
    updated_by  UUID REFERENCES users (id),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO admin_settings (key, value) VALUES ('maintenance_mode', '{"enabled":false,"message":""}');

CREATE TABLE changelog_entries (
    id           UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    version      VARCHAR(30) NOT NULL,
    title        VARCHAR(200) NOT NULL,
    description  TEXT NOT NULL,
    released_at  DATE NOT NULL,
    created_by   UUID REFERENCES users (id),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_changelog_released_at ON changelog_entries (released_at DESC);

CREATE TABLE tutorials (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    route_path  VARCHAR(200) NOT NULL UNIQUE,
    title       VARCHAR(200) NOT NULL,
    content     TEXT NOT NULL,
    updated_by  UUID REFERENCES users (id),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
