-- 직원(ShopUser)은 이메일 인증 개념이 없지만, 비밀번호 재설정은 사장님/매니저가 대신
-- 트리거해주는 방식으로 User와 동일한 토큰 메커니즘을 재사용함(StaffService 참고)
ALTER TABLE shop_users
    ADD COLUMN password_reset_token VARCHAR(255),
    ADD COLUMN password_reset_expires_at TIMESTAMPTZ;
