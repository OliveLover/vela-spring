-- ================================================================
-- 초기 스키마 (2026-11-15 재squash — 직전 V1 + V2~V6(직원 프로필 사진, 이메일 인증/
-- 비밀번호 찾기, 직원 비밀번호 재설정, 알림(SSE) 활동 로그)를 합침. 운영 배포 직전 마지막
-- 스쿼시 — 이 시점부터는 V2, V3...으로 계속 이어감(더 이상 안 합침).
-- 데이터 없는 새 DB에만 적용하는 걸 전제로 함 — 기존 DB에 이미 마이그레이션이 적용돼 있다면
-- 이 파일을 적용하면 안 됨(Flyway가 체크섬 불일치로 거부함). 신규/초기화된 DB 전용.
-- ================================================================

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- ================================================================
-- Users
-- ================================================================
CREATE TABLE users (
    id                 UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    email              VARCHAR(255) UNIQUE NOT NULL,
    password           VARCHAR(255) NOT NULL,                  -- BCrypt 해시
    name               VARCHAR(100) NOT NULL,
    phone              VARCHAR(20),
    role               VARCHAR(20)  NOT NULL
        CHECK (role IN ('OWNER', 'MANAGER', 'STAFF')),
    is_active          BOOLEAN      NOT NULL DEFAULT TRUE,
    -- 프로필 사진(마이페이지) — S3 키만 저장, 조회 때마다 presigned URL 재발급
    profile_image_key  TEXT,
    -- 이메일 인증 + 비밀번호 찾기 — 사장님(User) 전용, 직원은 이메일 인증 개념 없음
    email_verified                 BOOLEAN      NOT NULL DEFAULT FALSE,
    email_verification_token       VARCHAR(255),
    email_verification_expires_at  TIMESTAMPTZ,
    password_reset_token           VARCHAR(255),
    password_reset_expires_at      TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_users_email ON users (email);

-- ================================================================
-- Shops
-- ================================================================
CREATE TABLE shops (
    id             UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    owner_id       UUID         NOT NULL REFERENCES users (id),
    name           VARCHAR(100) NOT NULL,
    slug           VARCHAR(100) UNIQUE NOT NULL,
    phone          VARCHAR(20),
    address        VARCHAR(255),
    is_active      BOOLEAN      NOT NULL DEFAULT TRUE,
    -- 매장 설정 화면 "사업자 정보" 섹션 — 전부 선택 입력, 사업자등록증은 S3 키만 저장
    business_registration_number VARCHAR(20),
    business_owner_name          VARCHAR(100),
    business_address              VARCHAR(255),
    business_document_key         TEXT,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_shops_owner_id ON shops (owner_id);
CREATE INDEX idx_shops_slug     ON shops (slug);

-- ================================================================
-- Shop Users (매장 소속 - OWNER / MANAGER / STAFF)
-- refresh_tokens가 이 테이블을 참조하므로(V2) refresh_tokens보다 먼저 만듦
-- ================================================================
CREATE TABLE shop_users (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id     UUID        NOT NULL REFERENCES shops (id),
    -- OWNER 본인 행만 채워짐(가입 시 자기 User를 그대로 가리킴) — 직원(STAFF/MANAGER) 행은
    -- 더 이상 User를 참조하지 않고 아래 email/password/name/phone을 자기 자신의 로그인
    -- 정보로 직접 가짐(V2, "User는 IAM 루트 계정 / ShopUser는 IAM 하위 사용자" 분리)
    user_id     UUID        REFERENCES users (id),
    -- 직원 행에선 로그인에 실제로 쓰이는 값, OWNER 행에선 User를 그대로 미러링한 표시 전용
    -- 사본(로그인은 여전히 User로 함) (V2)
    email       VARCHAR(255),
    password    VARCHAR(255),
    name        VARCHAR(100),
    phone       VARCHAR(20),
    role        VARCHAR(20) NOT NULL CHECK (role IN ('OWNER', 'MANAGER', 'STAFF')),
    is_active   BOOLEAN     NOT NULL DEFAULT TRUE,
    joined_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    left_at     TIMESTAMPTZ,
    -- is_active(퇴사/재입사 토글)와 별개로 실제 삭제 여부. true면 is_active와 무관하게 목록에서 항상 숨김
    is_deleted  BOOLEAN     NOT NULL DEFAULT FALSE,
    -- 프로필 사진(본인만 변경 가능) — User와 같은 패턴
    profile_image_key TEXT,
    -- 직원은 셀프서비스 이메일 인증이 없어, 사장님/매니저가 대신 재설정 메일을 트리거함 —
    -- User의 비밀번호 재설정과 같은 토큰 메커니즘 재사용
    password_reset_token      VARCHAR(255),
    password_reset_expires_at TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    -- 등록자/수정자(자기 자신 테이블 참조, V15)
    created_by_shop_user_id UUID REFERENCES shop_users (id),
    updated_by_shop_user_id UUID REFERENCES shop_users (id),
    UNIQUE (shop_id, email)  -- V2: UNIQUE(shop_id, user_id)에서 변경
);

CREATE INDEX idx_shop_users_shop_id ON shop_users (shop_id);
CREATE INDEX idx_shop_users_user_id ON shop_users (user_id);
CREATE INDEX idx_shop_users_shop_id_is_deleted ON shop_users (shop_id, is_deleted);

-- ================================================================
-- Refresh Tokens (로테이션 + 재사용 감지)
-- ================================================================
CREATE TABLE refresh_tokens (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    -- 이 로그인 세션의 주체 — OWNER도 가입 시 자기 매장의 ShopUser를 항상 같이 가지므로
    -- 모든 세션에 예외 없이 존재함. 매장은 shop_user_id로 파생되므로 별도 shop_id는 필요
    -- 없음(V2, 기존 user_id+shop_id 2개 FK를 이 하나로 통합)
    shop_user_id  UUID         NOT NULL REFERENCES shop_users (id) ON DELETE CASCADE,
    token         VARCHAR(500) UNIQUE NOT NULL,
    expires_at    TIMESTAMPTZ  NOT NULL,
    revoked_at    TIMESTAMPTZ,                            -- NULL = 유효
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_token         ON refresh_tokens (token);
CREATE INDEX idx_refresh_tokens_shop_user_id  ON refresh_tokens (shop_user_id);

-- ================================================================
-- Services (시술 메뉴)
-- ================================================================
CREATE TABLE services (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id           UUID         NOT NULL REFERENCES shops (id),
    name              VARCHAR(100) NOT NULL,
    price             INTEGER      NOT NULL CHECK (price >= 0),
    duration_minutes  INTEGER      NOT NULL CHECK (duration_minutes > 0),
    is_active         BOOLEAN      NOT NULL DEFAULT TRUE,
    -- is_active(토글, 계속 노출)와 별개로 실제 삭제 여부. true면 is_active와 무관하게 목록에서 항상 숨김
    is_deleted        BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_by_shop_user_id UUID REFERENCES shop_users (id),  -- V15
    updated_by_shop_user_id UUID REFERENCES shop_users (id)   -- V15
);

CREATE INDEX idx_services_shop_id ON services (shop_id);
CREATE INDEX idx_services_shop_id_is_deleted ON services (shop_id, is_deleted);

-- ================================================================
-- Customers (고객)
-- ================================================================
CREATE TABLE customers (
    id                UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id           UUID         NOT NULL REFERENCES shops (id),
    name              VARCHAR(100) NOT NULL,
    phone             VARCHAR(20)  NOT NULL,
    memo              TEXT,
    birth_date        DATE,
    gender            VARCHAR(10)  CHECK (gender IN ('MALE', 'FEMALE')),
    -- 집계 필드 (서버가 예약/결제/환불 이벤트로 갱신)
    visit_count       INTEGER      NOT NULL DEFAULT 0,
    no_show_count     INTEGER      NOT NULL DEFAULT 0,
    cancel_count      INTEGER      NOT NULL DEFAULT 0,
    refund_count      INTEGER      NOT NULL DEFAULT 0,  -- V29
    unpaid_amount     INTEGER      NOT NULL DEFAULT 0,
    unpaid_count      INTEGER      NOT NULL DEFAULT 0,
    -- 초과결제/선결제로 쌓이는 범용 크레딧 잔액(회원권과는 별개, V6)
    credit_amount     INTEGER      NOT NULL DEFAULT 0,
    last_visited_at   TIMESTAMPTZ,
    -- 블랙리스트
    is_blacklisted    BOOLEAN      NOT NULL DEFAULT FALSE,
    blacklist_reason  VARCHAR(255),
    blacklisted_at    TIMESTAMPTZ,
    -- 소프트 삭제 (bookings 등이 customer_id를 참조하므로 하드 삭제 대신 is_active로 숨김 처리)
    is_active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_by_shop_user_id UUID REFERENCES shop_users (id),  -- V15
    updated_by_shop_user_id UUID REFERENCES shop_users (id),  -- V15
    UNIQUE (shop_id, phone)
);

CREATE INDEX idx_customers_shop_id ON customers (shop_id);
CREATE INDEX idx_customers_name    ON customers (shop_id, name);
CREATE INDEX idx_customers_shop_id_is_active ON customers (shop_id, is_active);

-- ================================================================
-- Membership (회원권) — 매장이 파는 상품(템플릿) + 고객이 실제로 산 것(스냅샷) + 적립/사용 장부.
-- 금액형(AMOUNT, 아무 시술에나 쓰는 선결제)과 횟수형(COUNT, 특정 서비스에 묶인 횟수제) 두 가지
-- ================================================================
CREATE TABLE membership_plans (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id         UUID NOT NULL REFERENCES shops (id) ON DELETE CASCADE,
    name            VARCHAR(100) NOT NULL,
    type            VARCHAR(10) NOT NULL CHECK (type IN ('AMOUNT', 'COUNT')),
    service_id      UUID REFERENCES services (id),       -- COUNT 타입만 필수
    price           INTEGER NOT NULL CHECK (price >= 0),
    granted_amount  INTEGER,                              -- AMOUNT 타입만
    granted_count   INTEGER,                              -- COUNT 타입만
    valid_days      INTEGER,                              -- NULL이면 무기한
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    is_deleted      BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_shop_user_id UUID REFERENCES shop_users (id),  -- V15
    updated_by_shop_user_id UUID REFERENCES shop_users (id)   -- V15
);

CREATE INDEX idx_membership_plans_shop_id ON membership_plans (shop_id);

CREATE TABLE customer_memberships (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_id       UUID NOT NULL REFERENCES customers (id) ON DELETE CASCADE,
    plan_id           UUID REFERENCES membership_plans (id) ON DELETE SET NULL,
    name              VARCHAR(100) NOT NULL,
    type              VARCHAR(10) NOT NULL CHECK (type IN ('AMOUNT', 'COUNT')),
    service_id        UUID REFERENCES services (id),
    total_amount      INTEGER,
    remaining_amount  INTEGER,
    total_count       INTEGER,
    remaining_count   INTEGER,
    price_paid        INTEGER NOT NULL CHECK (price_paid >= 0),
    payment_method    VARCHAR(20) CHECK (payment_method IN ('CARD', 'CASH', 'TRANSFER')),  -- V9
    purchased_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at        TIMESTAMPTZ,
    -- "환불됨" 터미널 상태(만료/소진처럼 날짜·잔여량만으로는 판단 불가해서 별도 추가, 한 번 찍히면 재환불 불가)
    refunded_at       TIMESTAMPTZ,
    -- 수납 처리(CheckoutPage) 한 번에 묶인 이종 구매를 수납 이력에서 한 행으로 보여주기 위한 태그
    checkout_id       UUID,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_by_shop_user_id UUID REFERENCES shop_users (id)   -- V16
);

CREATE INDEX idx_customer_memberships_customer_id ON customer_memberships (customer_id);
CREATE INDEX idx_customer_memberships_checkout_id ON customer_memberships (checkout_id);

-- 회원권 환불 내역(booking_refunds와 같은 모양) — refunded_at으로 재환불 방지
CREATE TABLE membership_refunds (
    id                       UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_membership_id   UUID NOT NULL REFERENCES customer_memberships (id) ON DELETE CASCADE,
    method                   VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount                   INTEGER NOT NULL CHECK (amount > 0),
    refunded_by_shop_user_id UUID REFERENCES shop_users (id),
    note                     TEXT,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_membership_refunds_customer_membership_id ON membership_refunds (customer_membership_id);

-- ================================================================
-- Subscription (정기구독) — 한 상품 안에 여러 서비스가 각각 주기(주/월)별 횟수 또는 금액으로 구성됨.
-- 이월 없음이 기본(상품 단위로 이월 허용 옵션 가능, V12)
-- ================================================================
CREATE TABLE subscription_plans (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id         UUID NOT NULL REFERENCES shops (id) ON DELETE CASCADE,
    name            VARCHAR(100) NOT NULL,
    price           INTEGER NOT NULL CHECK (price >= 0),
    duration_months INTEGER NOT NULL CHECK (duration_months >= 1),
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    is_deleted      BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by_shop_user_id UUID REFERENCES shop_users (id),  -- V15
    updated_by_shop_user_id UUID REFERENCES shop_users (id)   -- V15
);

CREATE INDEX idx_subscription_plans_shop_id ON subscription_plans (shop_id);

-- 상품 하나에 여러 줄(서비스별 주기/횟수 또는 금액). 상품 수정 시 통째로 지우고 다시 생성(개별 수정 없음)
CREATE TABLE subscription_plan_items (
    id                    UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    subscription_plan_id  UUID NOT NULL REFERENCES subscription_plans (id) ON DELETE CASCADE,
    service_id            UUID REFERENCES services (id),         -- V13: AMOUNT 타입은 NULL 허용
    name                  VARCHAR(100),                          -- V13: service_id가 NULL일 때 쓸 자체 이름
    type                  VARCHAR(10) NOT NULL DEFAULT 'COUNT' CHECK (type IN ('AMOUNT', 'COUNT')),  -- V12
    count_per_cycle       INTEGER CHECK (count_per_cycle >= 1),   -- V12: AMOUNT 타입이면 NULL
    cycle_unit            VARCHAR(10) NOT NULL CHECK (cycle_unit IN ('WEEK', 'MONTH')),
    amount_per_cycle      INTEGER CHECK (amount_per_cycle >= 1),  -- V12: COUNT 타입이면 NULL
    allow_rollover        BOOLEAN NOT NULL DEFAULT FALSE,         -- V12
    rollover_cap_amount   INTEGER CHECK (rollover_cap_amount >= 0),  -- V12
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_subscription_plan_items_plan_id ON subscription_plan_items (subscription_plan_id);

CREATE TABLE customer_subscriptions (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_id     UUID NOT NULL REFERENCES customers (id) ON DELETE CASCADE,
    plan_id         UUID REFERENCES subscription_plans (id) ON DELETE SET NULL,
    name            VARCHAR(100) NOT NULL,
    price_paid      INTEGER NOT NULL CHECK (price_paid >= 0),
    payment_method  VARCHAR(20),                                 -- 섞여서 냈으면 NULL
    purchased_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at      TIMESTAMPTZ NOT NULL,
    -- "환불됨" 터미널 상태 — membership과 동일한 이유
    refunded_at     TIMESTAMPTZ,
    checkout_id     UUID,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_by_shop_user_id UUID REFERENCES shop_users (id)      -- V16
);

CREATE INDEX idx_customer_subscriptions_customer_id ON customer_subscriptions (customer_id);
CREATE INDEX idx_customer_subscriptions_checkout_id ON customer_subscriptions (checkout_id);

-- 이월 없음 — 리필 시점이 되면 remaining_*을 그냥 덮어씀(누적 안 함, allow_rollover면 예외).
-- 별도 배치 없이 조회/사용 시점 지연 계산(CustomerSubscriptionItem.refillIfDue)
CREATE TABLE customer_subscription_items (
    id                         UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_subscription_id  UUID NOT NULL REFERENCES customer_subscriptions (id) ON DELETE CASCADE,
    service_id                 UUID REFERENCES services (id),
    service_name               VARCHAR(100) NOT NULL,
    type                       VARCHAR(10) NOT NULL DEFAULT 'COUNT' CHECK (type IN ('AMOUNT', 'COUNT')),  -- V12
    count_per_cycle            INTEGER,                          -- V12: AMOUNT면 NULL
    cycle_unit                 VARCHAR(10) NOT NULL CHECK (cycle_unit IN ('WEEK', 'MONTH')),
    remaining_count            INTEGER,                          -- V12: AMOUNT면 NULL
    remaining_amount           INTEGER,                          -- V12: COUNT면 NULL
    amount_per_cycle           INTEGER CHECK (amount_per_cycle >= 1),     -- V12
    allow_rollover             BOOLEAN NOT NULL DEFAULT FALSE,            -- V12
    rollover_cap_amount        INTEGER CHECK (rollover_cap_amount >= 0),  -- V12
    next_refill_at             TIMESTAMPTZ NOT NULL,
    created_at                 TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                 TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_by_shop_user_id    UUID REFERENCES shop_users (id)  -- V16
);

CREATE INDEX idx_customer_subscription_items_subscription_id ON customer_subscription_items (customer_subscription_id);

-- 구독 환불 내역(booking_refunds와 같은 모양)
CREATE TABLE subscription_refunds (
    id                        UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_subscription_id  UUID NOT NULL REFERENCES customer_subscriptions (id) ON DELETE CASCADE,
    method                    VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount                    INTEGER NOT NULL CHECK (amount > 0),
    refunded_by_shop_user_id  UUID REFERENCES shop_users (id),
    note                      TEXT,
    created_at                TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_subscription_refunds_customer_subscription_id ON subscription_refunds (customer_subscription_id);

-- ================================================================
-- Booking Group (그룹 예약, V18~) — 한 방문(1개 이상의 예약 묶음). 금액 필드는 없음(식별자 역할만) —
-- 결제는 각 bookings 행에 기존 단건 로직 그대로 적용되고, 결제수단만 그룹 합계 기준으로 여기 저장됨.
-- 2026-10-13부터 단건 예약도 항상 1개짜리 그룹을 가짐(api-spec.md 6-1장 참고)
-- ================================================================
CREATE TABLE booking_groups (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id                 UUID        NOT NULL REFERENCES shops (id),
    customer_id             UUID        NOT NULL REFERENCES customers (id),
    created_by_shop_user_id UUID        REFERENCES shop_users (id),
    -- 그룹 결제 초과분이 고객 크레딧에 끼친 순영향(재수정 시 되돌리기 위해 저장)
    credit_delta            INTEGER     NOT NULL DEFAULT 0,
    note                    TEXT,                                -- V19: 방문 전체 메모
    receipt_number          VARCHAR(20),                         -- V22
    booking_number          VARCHAR(20),                         -- V23
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 그룹 결제 시 카드/현금/계좌이체 등 — 예약별로 쪼개지 않고 그룹 단위로 저장(V20)
CREATE TABLE booking_group_payments (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_group_id  UUID NOT NULL REFERENCES booking_groups (id) ON DELETE CASCADE,
    method            VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount            INTEGER NOT NULL CHECK (amount > 0),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_group_payments_booking_group_id ON booking_group_payments (booking_group_id);

-- 그룹 전체 환불 내역(V25) — 그룹 결제가 예약별로 안 쪼개진 것과 같은 이유로 그룹 단위로 저장
CREATE TABLE booking_group_refunds (
    id                       UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_group_id        UUID NOT NULL REFERENCES booking_groups (id) ON DELETE CASCADE,
    method                   VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount                   INTEGER NOT NULL CHECK (amount > 0),
    refunded_by_shop_user_id UUID REFERENCES shop_users (id),
    note                     TEXT,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_group_refunds_booking_group_id ON booking_group_refunds (booking_group_id);

-- ================================================================
-- Consultation (상담, V26) — 서비스/소요시간이 없어 시작/종료 시각을 직접 입력하는, 예약과
-- 별개인 시간 블록. 상태는 bookings.status와 같은 BookingStatus enum을 재사용(별도 enum 없음).
-- 결제 개념 없음
-- ================================================================
CREATE TABLE consultations (
    id                      UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id                 UUID        NOT NULL REFERENCES shops (id),
    customer_id             UUID        NOT NULL REFERENCES customers (id),
    shop_user_id            UUID        REFERENCES shop_users (id),
    starts_at               TIMESTAMPTZ NOT NULL,
    ends_at                 TIMESTAMPTZ NOT NULL,
    status                  VARCHAR(20) NOT NULL DEFAULT 'CONFIRMED',
    note                    TEXT,
    created_by_shop_user_id UUID REFERENCES shop_users (id),
    updated_by_shop_user_id UUID REFERENCES shop_users (id),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_consultations_time CHECK (starts_at < ends_at)
);

CREATE INDEX idx_consultations_shop_starts ON consultations (shop_id, starts_at);
CREATE INDEX idx_consultations_customer_id ON consultations (customer_id);

-- ================================================================
-- Bookings (예약)
-- ================================================================
CREATE TABLE bookings (
    id                       UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id                  UUID        NOT NULL REFERENCES shops (id),
    customer_id              UUID        NOT NULL REFERENCES customers (id),
    shop_user_id             UUID        REFERENCES shop_users (id),   -- 담당자 (미지정 허용)
    starts_at                TIMESTAMPTZ NOT NULL,
    ends_at                  TIMESTAMPTZ NOT NULL,
    status                   VARCHAR(20) NOT NULL DEFAULT 'pending'
        CHECK (status IN ('pending', 'confirmed', 'completed', 'no_show', 'cancelled', 'in_progress')),  -- V4
    total_amount             INTEGER     NOT NULL DEFAULT 0 CHECK (total_amount >= 0),
    discount_amount          INTEGER     NOT NULL DEFAULT 0,           -- V3
    paid_amount              INTEGER     NOT NULL DEFAULT 0 CHECK (paid_amount >= 0),
    unpaid_amount             INTEGER     NOT NULL DEFAULT 0,
    payment_status            VARCHAR(20) NOT NULL DEFAULT 'unpaid'
        CHECK (payment_status IN ('unpaid', 'partial', 'paid', 'refunded')),
    payment_confirmed_at      TIMESTAMPTZ,                             -- V5
    -- 이 예약이 고객 크레딧 잔액에 끼친 순영향(양수=잔액에서 끌어다 씀, 음수=적립)
    credit_delta              INTEGER     NOT NULL DEFAULT 0,          -- V6
    membership_id             UUID REFERENCES customer_memberships (id) ON DELETE SET NULL,       -- V10
    membership_delta          INTEGER     NOT NULL DEFAULT 0,          -- V10
    subscription_item_id      UUID REFERENCES customer_subscription_items (id) ON DELETE SET NULL, -- V13
    subscription_delta        INTEGER     NOT NULL DEFAULT 0,          -- V13
    note                      TEXT,
    created_by_shop_user_id   UUID REFERENCES shop_users (id),         -- V14
    updated_by_shop_user_id   UUID REFERENCES shop_users (id),         -- V14
    paid_by_shop_user_id      UUID REFERENCES shop_users (id),         -- V17
    booking_group_id          UUID REFERENCES booking_groups (id),     -- V18
    receipt_number             VARCHAR(20),                             -- V22
    booking_number             VARCHAR(20),                             -- V23
    consultation_id            UUID REFERENCES consultations (id),      -- V26
    -- 수납 처리(CheckoutPage) 한 번에 묶인 이종 구매를 수납 이력에서 한 행으로 보여주기 위한 태그
    checkout_id                UUID,
    created_at                TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_bookings_time CHECK (starts_at < ends_at)
);

CREATE INDEX idx_bookings_shop_starts ON bookings (shop_id, starts_at);
CREATE INDEX idx_bookings_customer_id ON bookings (customer_id);
CREATE INDEX idx_bookings_consultation_id ON bookings (consultation_id);
CREATE INDEX idx_bookings_checkout_id ON bookings (checkout_id);
-- 담당자 시간대 겹침 조회용 (취소/노쇼 제외 부분 인덱스)
CREATE INDEX idx_bookings_staff_overlap
    ON bookings (shop_user_id, starts_at, ends_at)
    WHERE status NOT IN ('cancelled', 'no_show');

-- ================================================================
-- Booking Services (예약 시술 항목 - 스냅샷)
-- ================================================================
CREATE TABLE booking_services (
    id                UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_id        UUID         NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    service_id        UUID         REFERENCES services (id),   -- 원본 삭제돼도 이력 보존
    name              VARCHAR(100) NOT NULL,                   -- 예약 시점 이름
    price_at_booking  INTEGER      NOT NULL CHECK (price_at_booking >= 0),
    duration_minutes  INTEGER      NOT NULL CHECK (duration_minutes > 0),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (booking_id, service_id)
);

CREATE INDEX idx_booking_services_booking_id ON booking_services (booking_id);

-- ================================================================
-- Booking Histories (예약 상태 변경 이력) — 테이블만 있고 아직 어떤 코드도 안 씀(원 설계 잔재)
-- ================================================================
CREATE TABLE booking_histories (
    id               UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_id       UUID        NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    changed_by       UUID        REFERENCES users (id),
    previous_status  VARCHAR(20),
    new_status       VARCHAR(20) NOT NULL,
    reason           TEXT,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_histories_booking_id ON booking_histories (booking_id);

-- ================================================================
-- Booking Payments (카드/현금/계좌이체 등으로 나눠 결제한 내역, V2)
-- ================================================================
CREATE TABLE booking_payments (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_id  UUID NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    method      VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount      INTEGER NOT NULL CHECK (amount > 0),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_payments_booking_id ON booking_payments (booking_id);

-- ================================================================
-- Booking Refunds (단건 환불 내역, V24)
-- ================================================================
CREATE TABLE booking_refunds (
    id                       UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_id               UUID NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    method                   VARCHAR(20) NOT NULL CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),
    amount                   INTEGER NOT NULL CHECK (amount > 0),
    refunded_by_shop_user_id UUID REFERENCES shop_users (id),
    note                     TEXT,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_refunds_booking_id ON booking_refunds (booking_id);

-- ================================================================
-- Booking Photos (시술 전/후 사진, V28, V2 재squash에서 방문 단위로 변경) — S3엔 키만 저장,
-- 조회 때마다 presigned URL 재발급. 예약(booking) 단위가 아니라 방문(booking_group) 단위로
-- 묶여서, 그룹 안 서비스 하나만 지워도 방문 전체 사진은 남아있음
-- ================================================================
CREATE TABLE booking_photos (
    id                        UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
    booking_group_id          UUID        NOT NULL REFERENCES booking_groups (id) ON DELETE CASCADE,
    type                      VARCHAR(10) NOT NULL CHECK (type IN ('BEFORE', 'AFTER')),
    s3_key                    TEXT        NOT NULL,
    uploaded_by_shop_user_id  UUID        REFERENCES shop_users (id),
    created_at                TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_booking_photos_booking_group_id ON booking_photos (booking_group_id);

-- ================================================================
-- Credit / Membership / Subscription 적립-사용 장부 (같은 패턴 3종)
-- ================================================================
CREATE TABLE credit_transactions (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_id   UUID NOT NULL REFERENCES customers (id) ON DELETE CASCADE,
    booking_id    UUID REFERENCES bookings (id) ON DELETE SET NULL,  -- 예약 삭제돼도 장부는 남음
    amount        INTEGER NOT NULL,         -- 양수=적립, 음수=사용
    balance_after INTEGER NOT NULL,
    method        VARCHAR(20) CHECK (method IN ('CARD', 'CASH', 'TRANSFER')),  -- V9, 수동 충전만
    note          VARCHAR(255),
    -- 수납 처리(CheckoutPage) 한 번에 묶인 이종 구매를 수납 이력에서 한 행으로 보여주기 위한 태그
    checkout_id   UUID,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_credit_transactions_customer_id ON credit_transactions (customer_id);
CREATE INDEX idx_credit_transactions_checkout_id ON credit_transactions (checkout_id);

CREATE TABLE membership_transactions (
    id                      UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_membership_id  UUID NOT NULL REFERENCES customer_memberships (id) ON DELETE CASCADE,
    booking_id              UUID REFERENCES bookings (id) ON DELETE SET NULL,
    amount                  INTEGER NOT NULL,
    balance_after           INTEGER NOT NULL,
    note                    VARCHAR(255),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_membership_transactions_customer_membership_id ON membership_transactions (customer_membership_id);

CREATE TABLE subscription_transactions (
    id                              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    customer_subscription_item_id   UUID NOT NULL REFERENCES customer_subscription_items (id) ON DELETE CASCADE,
    booking_id                      UUID REFERENCES bookings (id) ON DELETE SET NULL,
    amount                          INTEGER NOT NULL,       -- 항상 횟수 단위
    balance_after                   INTEGER NOT NULL,
    note                            VARCHAR(255),
    created_at                      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_subscription_transactions_item_id ON subscription_transactions (customer_subscription_item_id);

-- ================================================================
-- 수납번호 / 예약번호 발급 카운터 (V22, V23) — (shop_id, date) 단위, 원자적 증가
-- ================================================================
CREATE TABLE receipt_number_counters (
    shop_id      UUID NOT NULL REFERENCES shops (id),
    receipt_date DATE NOT NULL,
    last_seq     INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (shop_id, receipt_date)
);

CREATE TABLE booking_number_counters (
    shop_id      UUID NOT NULL REFERENCES shops (id),
    booking_date DATE NOT NULL,
    last_seq     INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (shop_id, booking_date)
);

-- ================================================================
-- Shop Activities (헤더 종모양 알림 피드) — 같은 매장 내 오너/직원이 한 행동을 "누가 뭘
-- 언제"로 기록하는 감사 로그 겸용 테이블. 삭제 로직 없이 영구 보존(조회만 최근 30개로 제한).
-- target_type/target_id/target_date는 알림 클릭 시 해당 화면으로 이동시키기 위한 정보(nullable)
-- ================================================================
CREATE TABLE shop_activities (
    id                   UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    shop_id              UUID        NOT NULL REFERENCES shops (id) ON DELETE CASCADE,
    actor_shop_user_id   UUID        REFERENCES shop_users (id),
    actor_name           VARCHAR(50) NOT NULL,
    message              VARCHAR(255) NOT NULL,
    target_type          VARCHAR(30),
    target_id            UUID,
    target_date          DATE,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_shop_activities_shop_created ON shop_activities (shop_id, created_at DESC);
