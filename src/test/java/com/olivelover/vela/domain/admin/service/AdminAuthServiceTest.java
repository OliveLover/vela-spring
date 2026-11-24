package com.olivelover.vela.domain.admin.service;

import com.olivelover.vela.domain.admin.dto.AdminLoginRequest;
import com.olivelover.vela.domain.auth.dto.LoginResponse;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 27호 — SUPER_ADMIN 전용 로그인(/admin/auth/login). 사장님/직원 로그인
// (AuthService)과 완전히 독립된 경로라는 게 설계 의도라서, 비밀번호만 맞고 TOTP가 틀리면
// 거부되는지, SUPER_ADMIN이 아닌 User는 비밀번호/TOTP가 맞아도 들어올 수 없는지를 중점적으로 본다.
@ExtendWith(MockitoExtension.class)
class AdminAuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private ShopRepository shopRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtProvider jwtProvider;
    @Mock private AdminTotpVerifier totpVerifier;

    private AdminAuthService adminAuthService;

    private UUID userId;
    private User admin;

    @BeforeEach
    void setUp() {
        adminAuthService = new AdminAuthService(userRepository, shopRepository, shopUserRepository,
                refreshTokenRepository, passwordEncoder, jwtProvider, totpVerifier);

        userId = UUID.randomUUID();
        admin = User.builder().email("admin@vela.test").password("encoded").name("운영자").phone("010").role(Role.SUPER_ADMIN).build();
        ReflectionTestUtils.setField(admin, "id", userId);
        ReflectionTestUtils.setField(admin, "totpSecret", "SECRET");
    }

    // ADM-AUTH-01-S01
    @Test
    void 비밀번호와_TOTP가_모두_맞으면_SUPER_ADMIN_토큰을_발급한다() {
        UUID shopId = UUID.randomUUID();
        Shop shop = Shop.builder().owner(admin).name("Vela Admin").slug("__admin__").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
        ShopUser adminShopUser = ShopUser.builder()
                .shop(shop).user(admin).email(admin.getEmail()).name(admin.getName()).phone(admin.getPhone())
                .role(Role.SUPER_ADMIN).createdBy(null).build();
        ReflectionTestUtils.setField(adminShopUser, "id", UUID.randomUUID());

        AdminLoginRequest request = new AdminLoginRequest("admin@vela.test", "password1234", "123456");
        when(userRepository.findByEmail("admin@vela.test")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
        when(totpVerifier.verify("SECRET", "123456")).thenReturn(true);
        when(shopRepository.findByOwnerId(userId)).thenReturn(Optional.of(shop));
        when(shopUserRepository.findByUserIdAndShopId(userId, shopId)).thenReturn(Optional.of(adminShopUser));

        LoginResponse response = adminAuthService.login(request);

        assertThat(response.role()).isEqualTo(Role.SUPER_ADMIN);
        assertThat(response.userId()).isEqualTo(userId);
        verify(refreshTokenRepository).save(any());
    }

    // ADM-AUTH-01-S02
    @Test
    void SUPER_ADMIN이_아니면_비밀번호가_맞아도_LOGIN_FAILED() {
        User owner = User.builder().email("owner@vela.test").password("encoded").name("사장").phone("010").role(Role.OWNER).build();
        when(userRepository.findByEmail("owner@vela.test")).thenReturn(Optional.of(owner));
        AdminLoginRequest request = new AdminLoginRequest("owner@vela.test", "password1234", "123456");

        assertThatThrownBy(() -> adminAuthService.login(request))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.LOGIN_FAILED);
        verify(passwordEncoder, never()).matches(any(), any());
    }

    // ADM-AUTH-01-S03
    @Test
    void 비밀번호가_틀리면_LOGIN_FAILED() {
        when(userRepository.findByEmail("admin@vela.test")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("wrong", "encoded")).thenReturn(false);
        AdminLoginRequest request = new AdminLoginRequest("admin@vela.test", "wrong", "123456");

        assertThatThrownBy(() -> adminAuthService.login(request))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.LOGIN_FAILED);
        verify(totpVerifier, never()).verify(any(), any());
    }

    // ADM-AUTH-01-S04
    @Test
    void 비밀번호는_맞는데_TOTP가_틀리면_LOGIN_FAILED() {
        when(userRepository.findByEmail("admin@vela.test")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
        when(totpVerifier.verify("SECRET", "000000")).thenReturn(false);
        AdminLoginRequest request = new AdminLoginRequest("admin@vela.test", "password1234", "000000");

        assertThatThrownBy(() -> adminAuthService.login(request))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.LOGIN_FAILED);
        verify(shopRepository, never()).findByOwnerId(any());
    }

    // ADM-AUTH-01-S05
    @Test
    void 존재하지_않는_이메일이면_LOGIN_FAILED() {
        when(userRepository.findByEmail("none@vela.test")).thenReturn(Optional.empty());
        AdminLoginRequest request = new AdminLoginRequest("none@vela.test", "password1234", "123456");

        assertThatThrownBy(() -> adminAuthService.login(request))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.LOGIN_FAILED);
    }
}
