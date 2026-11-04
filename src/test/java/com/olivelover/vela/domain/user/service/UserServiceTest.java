package com.olivelover.vela.domain.user.service;

import com.olivelover.vela.domain.auth.repository.RefreshTokenRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.dto.ChangePasswordRequest;
import com.olivelover.vela.domain.user.dto.UpdateUserMeRequest;
import com.olivelover.vela.domain.user.dto.UserMeResponse;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.config.S3Properties;
import com.olivelover.vela.global.exception.BusinessException;
import com.olivelover.vela.global.exception.ErrorCode;
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 헤더 "내 계정"(OWNER 전용, /users/me) — getMe/updateMe/changePassword. listAvatarPresets·
// selectAvatarPreset·uploadAvatar는 S3 연동이라 이번 범위 밖(별도로 다룰 것).
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private S3Client s3Client;
    @Mock private S3Properties s3Properties;
    @Mock private S3PhotoUrlService s3PhotoUrlService;

    private UserService userService;

    private UUID userId;
    private UUID shopUserId;

    @BeforeEach
    void setUp() {
        userService = new UserService(
                userRepository, shopUserRepository, refreshTokenRepository, passwordEncoder,
                s3Client, s3Properties, s3PhotoUrlService
        );
        userId = UUID.randomUUID();
        shopUserId = UUID.randomUUID();
    }

    private User userOf(UUID id, String email, String name, String phone) {
        User user = User.builder().email(email).password("encoded").name(name).phone(phone).role(Role.OWNER).build();
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private ShopUser mirrorShopUserOf(UUID id, User owner) {
        Shop shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ShopUser shopUser = ShopUser.builder()
                .shop(shop).user(owner).email(owner.getEmail()).password(null)
                .name(owner.getName()).phone(owner.getPhone()).role(Role.OWNER).createdBy(null).build();
        ReflectionTestUtils.setField(shopUser, "id", id);
        return shopUser;
    }

    @Nested
    class GetMe {

        // USER-01-S01
        @Test
        void 프로필_사진이_없으면_pictureUrl_null로_반환() {
            User user = userOf(userId, "owner@vela.test", "사장", "010-0000-0000");
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));

            UserMeResponse response = userService.getMe(userId);

            assertThat(response.pictureUrl()).isNull();
            assertThat(response.email()).isEqualTo("owner@vela.test");
            assertThat(response.name()).isEqualTo("사장");
        }

        // USER-01-S02
        @Test
        void 존재하지_않으면_USER_NOT_FOUND() {
            when(userRepository.findById(userId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> userService.getMe(userId))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.USER_NOT_FOUND);
        }
    }

    @Nested
    class UpdateMe {

        // USER-02-S01
        @Test
        void 이름_전화번호를_바꾸고_OWNER_본인_ShopUser_표시사본도_같이_동기화() {
            User user = userOf(userId, "owner@vela.test", "옛이름", "010-1111-1111");
            ShopUser mirror = mirrorShopUserOf(shopUserId, user);
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(shopUserRepository.findByUserId(userId)).thenReturn(Optional.of(mirror));
            UpdateUserMeRequest request = new UpdateUserMeRequest("새이름", "010-2222-2222");

            UserMeResponse response = userService.updateMe(userId, request);

            assertThat(response.name()).isEqualTo("새이름");
            assertThat(user.getPhone()).isEqualTo("010-2222-2222");
            // 직원목록/감사이력(createdByName 등)이 옛날 이름으로 안 남으려면 미러 사본도 같이 바뀌어야 함
            assertThat(mirror.getName()).isEqualTo("새이름");
            assertThat(mirror.getPhone()).isEqualTo("010-2222-2222");
        }

        // USER-02-S02
        @Test
        void 미러_ShopUser가_없어도_User_본인_정보는_정상_변경() {
            User user = userOf(userId, "owner@vela.test", "옛이름", "010-1111-1111");
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(shopUserRepository.findByUserId(userId)).thenReturn(Optional.empty());
            UpdateUserMeRequest request = new UpdateUserMeRequest("새이름", "010-2222-2222");

            UserMeResponse response = userService.updateMe(userId, request);

            assertThat(response.name()).isEqualTo("새이름");
        }
    }

    @Nested
    class ChangePassword {

        // USER-03-S01
        @Test
        void 현재_비밀번호가_맞으면_변경하고_모든_refresh_token을_무효화한다() {
            User user = userOf(userId, "owner@vela.test", "사장", "010-0000-0000");
            ShopUser mirror = mirrorShopUserOf(shopUserId, user);
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("old1234", "encoded")).thenReturn(true);
            when(passwordEncoder.encode("new12345")).thenReturn("encoded-new");
            when(shopUserRepository.findByUserId(userId)).thenReturn(Optional.of(mirror));
            ChangePasswordRequest request = new ChangePasswordRequest("old1234", "new12345");

            userService.changePassword(userId, request);

            assertThat(user.getPassword()).isEqualTo("encoded-new");
            // 비밀번호 변경 시 탈취된 세션이 있었다면 같이 끊기도록 모든 refresh token 무효화
            verify(refreshTokenRepository).revokeAllByShopUserId(eq(shopUserId), any());
        }

        // USER-03-S02
        @Test
        void 현재_비밀번호가_틀리면_INVALID_CURRENT_PASSWORD_이고_토큰은_건드리지_않는다() {
            User user = userOf(userId, "owner@vela.test", "사장", "010-0000-0000");
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("wrong", "encoded")).thenReturn(false);
            ChangePasswordRequest request = new ChangePasswordRequest("wrong", "new12345");

            assertThatThrownBy(() -> userService.changePassword(userId, request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_CURRENT_PASSWORD);
            verify(refreshTokenRepository, never()).revokeAllByShopUserId(any(), any());
        }

        // USER-03-S03
        @Test
        void OWNER_본인_ShopUser_행이_없어도_비밀번호_변경_자체는_성공한다() {
            User user = userOf(userId, "owner@vela.test", "사장", "010-0000-0000");
            when(userRepository.findById(userId)).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("old1234", "encoded")).thenReturn(true);
            when(passwordEncoder.encode("new12345")).thenReturn("encoded-new");
            when(shopUserRepository.findByUserId(userId)).thenReturn(Optional.empty());
            ChangePasswordRequest request = new ChangePasswordRequest("old1234", "new12345");

            userService.changePassword(userId, request);

            assertThat(user.getPassword()).isEqualTo("encoded-new");
            verify(refreshTokenRepository, never()).revokeAllByShopUserId(any(), any());
        }
    }
}
