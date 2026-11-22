package com.olivelover.vela.domain.admin.service;

import dev.samstevens.totp.code.CodeVerifier;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.DefaultCodeVerifier;
import dev.samstevens.totp.time.SystemTimeProvider;
import org.springframework.stereotype.Component;

// SUPER_ADMIN 로그인 2FA — RFC 6238 TOTP를 서버에서 직접 계산/검증(외부 API 호출 없음, 무료).
// 비밀키는 User.totpSecret에 암호화 없이 저장(bcrypt처럼 단방향 암호화가 불가능한 대칭키라서
// 원문 보관이 불가피함 — 개발자가 직접 DB에 넣는 1회성 운영 절차로 리스크를 상쇄함)
@Component
public class AdminTotpVerifier {

    private final CodeVerifier codeVerifier = new DefaultCodeVerifier(new DefaultCodeGenerator(), new SystemTimeProvider());

    public boolean verify(String secret, String code) {
        return secret != null && code != null && codeVerifier.isValidCode(secret, code);
    }
}
