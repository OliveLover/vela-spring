package com.olivelover.vela.domain.admin.service;

import com.olivelover.vela.domain.admin.dto.AdminLoginRequest;
import com.olivelover.vela.domain.auth.dto.LoginResponse;
import com.olivelover.vela.domain.auth.entity.RefreshToken;
import com.olivelover.vela.domain.auth.repository.RefreshTokenRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.security.JwtProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 사장님/직원 로그인(AuthController/AuthService)과 완전히 독립된 관리자 전용 로그인 경로
// (2026-11-22) — 같은 코드를 공유하면 한쪽이 털렸을 때 관리자 계정까지 같이 위험해지고,
// 비밀번호 하나만 새도 바로 들어가게 된다는 우려 때문에 의도적으로 중복을 감수함.
// 비밀번호+TOTP 둘 다 맞아야 하고, SUPER_ADMIN이 아닌 User는 이메일이 맞아도 거부됨
@Service
@RequiredArgsConstructor
@Transactional
public class AdminAuthService {

    private final UserRepository userRepository;
    private final ShopRepository shopRepository;
    private final ShopUserRepository shopUserRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final AdminTotpVerifier totpVerifier;

    public LoginResponse login(AdminLoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .filter(u -> u.getRole() == Role.SUPER_ADMIN)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
        if (!totpVerifier.verify(user.getTotpSecret(), request.totpCode())) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }

        Shop shop = shopRepository.findByOwnerId(user.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));
        ShopUser shopUser = shopUserRepository.findByUserIdAndShopId(user.getId(), shop.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));

        String accessToken = jwtProvider.createAccessToken(shopUser.getId(), shop.getId(), Role.SUPER_ADMIN, user.getId());
        String refreshToken = jwtProvider.createRefreshToken(shopUser.getId());

        refreshTokenRepository.save(RefreshToken.builder()
                .shopUser(shopUser)
                .token(refreshToken)
                .expiresAt(jwtProvider.getRefreshTokenExpiry())
                .build());

        return new LoginResponse(
                shopUser.getId(),
                user.getId(),
                shopUser.getName(),
                shopUser.getEmail(),
                Role.SUPER_ADMIN,
                shop.getId(),
                shop.getName(),
                accessToken,
                refreshToken,
                null
        );
    }
}
