ALTER TABLE users
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN email_verification_token VARCHAR(255),
    ADD COLUMN email_verification_expires_at TIMESTAMPTZ,
    ADD COLUMN password_reset_token VARCHAR(255),
    ADD COLUMN password_reset_expires_at TIMESTAMPTZ;

-- 기존 가입자는 이미 서비스를 쓰고 있었으니 소급 인증 처리 — 새 가입자부터만 인증을 요구함
UPDATE users SET email_verified = TRUE;
