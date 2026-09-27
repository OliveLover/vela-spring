CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- ================================================================
-- Users
-- ================================================================
CREATE TABLE users (
                       id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                       email       VARCHAR(255) UNIQUE NOT NULL,
                       password    VARCHAR(255) NOT NULL,                  -- BCrypt 해시
                       name        VARCHAR(100) NOT NULL,
                       phone       VARCHAR(20),
                       role        VARCHAR(20)  NOT NULL
                           CHECK (role IN ('OWNER', 'MANAGER', 'STAFF')),
                       is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
                       created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                       updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_users_email ON users (email);

-- ================================================================
-- Refresh Tokens (로테이션 + 재사용 감지)
-- ================================================================
CREATE TABLE refresh_tokens (
                                id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                user_id     UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                                token       VARCHAR(500) UNIQUE NOT NULL,
                                expires_at  TIMESTAMPTZ  NOT NULL,
                                revoked_at  TIMESTAMPTZ,                            -- NULL = 유효
                                created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_token   ON refresh_tokens (token);
CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);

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
                       slot_interval  INTEGER      NOT NULL DEFAULT 30,    -- 예약 슬롯 단위(분)
                       is_active      BOOLEAN      NOT NULL DEFAULT TRUE,
                       created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                       updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_shops_owner_id ON shops (owner_id);
CREATE INDEX idx_shops_slug     ON shops (slug);

-- ================================================================
-- Shop Hours (요일별 영업시간)
-- ================================================================
CREATE TABLE shop_hours (
                            id           UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                            shop_id      UUID    NOT NULL REFERENCES shops (id) ON DELETE CASCADE,
                            day_of_week  INTEGER NOT NULL CHECK (day_of_week BETWEEN 0 AND 6),  -- 0=일 ... 6=토
                            is_open      BOOLEAN NOT NULL DEFAULT TRUE,
                            open_time    TIME,
                            close_time   TIME,
                            UNIQUE (shop_id, day_of_week),
                            CONSTRAINT chk_shop_hours_range
                                CHECK (is_open = FALSE OR (open_time IS NOT NULL
                                    AND close_time IS NOT NULL
                                    AND open_time < close_time))
);

CREATE INDEX idx_shop_hours_shop_id ON shop_hours (shop_id);

-- ================================================================
-- Shop Holidays (지정 휴무일)
-- ================================================================
CREATE TABLE shop_holidays (
                               id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                               shop_id     UUID        NOT NULL REFERENCES shops (id) ON DELETE CASCADE,
                               date        DATE        NOT NULL,
                               reason      VARCHAR(100),
                               created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                               UNIQUE (shop_id, date)
);

CREATE INDEX idx_shop_holidays_shop_id ON shop_holidays (shop_id);

-- ================================================================
-- Shop Users (매장 소속 - OWNER / MANAGER / STAFF)
-- ================================================================
CREATE TABLE shop_users (
                            id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                            shop_id     UUID        NOT NULL REFERENCES shops (id),
                            user_id     UUID        NOT NULL REFERENCES users (id),
                            role        VARCHAR(20) NOT NULL CHECK (role IN ('OWNER', 'MANAGER', 'STAFF')),
                            is_active   BOOLEAN     NOT NULL DEFAULT TRUE,
                            joined_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                            left_at     TIMESTAMPTZ,
                            -- is_active(퇴사/재입사 토글)와 별개로 실제 삭제 여부. true면 is_active와 무관하게 목록에서 항상 숨김
                            is_deleted  BOOLEAN     NOT NULL DEFAULT FALSE,
                            created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                            updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                            UNIQUE (shop_id, user_id)
);

CREATE INDEX idx_shop_users_shop_id ON shop_users (shop_id);
CREATE INDEX idx_shop_users_user_id ON shop_users (user_id);
CREATE INDEX idx_shop_users_shop_id_is_deleted ON shop_users (shop_id, is_deleted);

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
                          updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_services_shop_id ON services (shop_id);
CREATE INDEX idx_services_shop_id_is_deleted ON services (shop_id, is_deleted);

-- ================================================================
-- Customers (고객)
-- ================================================================
CREATE TABLE customers (
                           id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                           shop_id           UUID         NOT NULL REFERENCES shops (id),
                           name              VARCHAR(100) NOT NULL,
                           phone             VARCHAR(20)  NOT NULL,
                           memo              TEXT,
                           birth_date        DATE,
                           gender            VARCHAR(10)  CHECK (gender IN ('MALE', 'FEMALE')),
    -- 집계 필드 (서버가 예약/결제 이벤트로 갱신)
                           visit_count       INTEGER      NOT NULL DEFAULT 0,
                           no_show_count     INTEGER      NOT NULL DEFAULT 0,
                           cancel_count      INTEGER      NOT NULL DEFAULT 0,
                           unpaid_amount     INTEGER      NOT NULL DEFAULT 0,
                           unpaid_count      INTEGER      NOT NULL DEFAULT 0,
                           last_visited_at   TIMESTAMPTZ,
    -- 블랙리스트
                           is_blacklisted    BOOLEAN      NOT NULL DEFAULT FALSE,
                           blacklist_reason  VARCHAR(255),
                           blacklisted_at    TIMESTAMPTZ,
    -- 소프트 삭제 (bookings/revenues가 customer_id를 참조하므로 하드 삭제 대신 is_active로 숨김 처리)
                           is_active         BOOLEAN      NOT NULL DEFAULT TRUE,
                           created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                           updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                           UNIQUE (shop_id, phone)
);

CREATE INDEX idx_customers_shop_id ON customers (shop_id);
CREATE INDEX idx_customers_name    ON customers (shop_id, name);
CREATE INDEX idx_customers_shop_id_is_active ON customers (shop_id, is_active);

-- ================================================================
-- Bookings (예약)
-- ================================================================
CREATE TABLE bookings (
                          id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                          shop_id         UUID        NOT NULL REFERENCES shops (id),
                          customer_id     UUID        NOT NULL REFERENCES customers (id),
                          shop_user_id    UUID        REFERENCES shop_users (id),   -- 담당자 (미지정 허용)
                          starts_at       TIMESTAMPTZ NOT NULL,
                          ends_at         TIMESTAMPTZ NOT NULL,
                          status          VARCHAR(20) NOT NULL DEFAULT 'pending'
                              CHECK (status IN ('pending', 'confirmed', 'completed',
                                                'no_show', 'cancelled')),
                          total_amount    INTEGER     NOT NULL DEFAULT 0 CHECK (total_amount >= 0),
                          paid_amount     INTEGER     NOT NULL DEFAULT 0 CHECK (paid_amount  >= 0),
                          unpaid_amount   INTEGER     NOT NULL DEFAULT 0,
                          payment_status  VARCHAR(20) NOT NULL DEFAULT 'unpaid'
                              CHECK (payment_status IN ('unpaid', 'partial', 'paid', 'refunded')),
                          note            TEXT,
                          created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                          updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                          CONSTRAINT chk_bookings_time CHECK (starts_at < ends_at)
);

CREATE INDEX idx_bookings_shop_starts ON bookings (shop_id, starts_at);
CREATE INDEX idx_bookings_customer_id ON bookings (customer_id);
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
-- Booking Histories (예약 상태 변경 이력)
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
-- Revenues (결제 / 환불 기록)
-- ================================================================
CREATE TABLE revenues (
                          id              UUID        PRIMARY KEY DEFAULT uuid_generate_v4(),
                          shop_id         UUID        NOT NULL REFERENCES shops (id),
                          booking_id      UUID        REFERENCES bookings (id),
                          customer_id     UUID        REFERENCES customers (id),
                          shop_user_id    UUID        REFERENCES shop_users (id),
                          amount          INTEGER     NOT NULL CHECK (amount > 0),
                          type            VARCHAR(10) NOT NULL CHECK (type IN ('payment', 'refund')),
                          payment_method  VARCHAR(20) CHECK (payment_method IN ('cash', 'card', 'transfer')),
                          reason          TEXT,                                     -- 환불 사유
                          recorded_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
                          created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_revenues_shop_recorded ON revenues (shop_id, recorded_at);
CREATE INDEX idx_revenues_booking_id    ON revenues (booking_id);
CREATE INDEX idx_revenues_shop_user_id  ON revenues (shop_user_id);
