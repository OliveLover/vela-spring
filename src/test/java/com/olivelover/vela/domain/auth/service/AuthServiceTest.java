package com.olivelover.vela.domain.auth.service;

import com.olivelover.vela.domain.auth.dto.LoginRequest;
import com.olivelover.vela.domain.auth.dto.LoginResponse;
import com.olivelover.vela.domain.auth.dto.ReissueRequest;
import com.olivelover.vela.domain.auth.dto.ReissueResponse;
import com.olivelover.vela.domain.auth.dto.SignupRequest;
import com.olivelover.vela.domain.auth.dto.SignupResponse;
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
import com.olivelover.vela.global.s3.S3PhotoUrlService;
import com.olivelover.vela.global.security.JwtProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 21호 — auth/login·auth/reissue 2개. login()의 "OWNER는 소유 매장으로 바로,
// 직원은 매장 코드(slug)로 매장을 먼저 정하고 그 매장에서의 role을 토큰에 싣는다"는 멀티샵 분기와,
// reissue()의 "로그인 시점에 저장해둔 매장을 그대로 재사용하고(추측 안 함), 재사용 탐지 시
// 그 유저의 모든 세션을 무효화한다"는 로테이션 로직이 핵심.
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private ShopRepository shopRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtProvider jwtProvider;
    @Mock private S3PhotoUrlService s3PhotoUrlService;

    private AuthService authService;

    private UUID shopId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, shopRepository, shopUserRepository,
                refreshTokenRepository, passwordEncoder, jwtProvider, s3PhotoUrlService);

        shopId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    private User userOf(UUID id, String email, Role role) {
        User user = User.builder().email(email).password("encoded").name("사용자").phone("010-0000-0000").role(role).build();
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private ShopUser shopUserOf(UUID id, Shop owningShop, User user, Role role) {
        ShopUser shopUser = ShopUser.builder().shop(owningShop).user(user).role(role).createdBy(null).build();
        ReflectionTestUtils.setField(shopUser, "id", id);
        return shopUser;
    }

    @Nested
    class Signup {

        // AUTH-01-S01
        @Test
        void 정상_가입하면_매장과_OWNER_ShopUser를_같이_생성한다() {
            // any()로 "save가 호출만 됐는지"를 확인하는 건 실제로 저장되는 객체의 필드/연관관계가
            // 맞는지는 전혀 보지 않음(예: 이메일 자리에 비밀번호가 잘못 들어가도 통과해버림) —
            // ArgumentCaptor로 save()에 실제로 넘어간 객체를 붙잡아서 내용까지 직접 검증함
            SignupRequest request = new SignupRequest("new-owner@vela.test", "password1234", "사장님", "010-0000-0000", "새매장");
            when(userRepository.existsByEmail("new-owner@vela.test")).thenReturn(false);
            when(passwordEncoder.encode("password1234")).thenReturn("encoded-password");
            when(shopRepository.existsBySlug(any())).thenReturn(false);
            when(jwtProvider.createAccessToken(any(), any(), any())).thenReturn("access-token");
            when(jwtProvider.createRefreshToken(any())).thenReturn("refresh-token");

            SignupResponse response = authService.signup(request);

            assertThat(response.email()).isEqualTo("new-owner@vela.test");
            assertThat(response.role()).isEqualTo(Role.OWNER);
            assertThat(response.accessToken()).isEqualTo("access-token");
            assertThat(response.refreshToken()).isEqualTo("refresh-token");

            ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(userCaptor.capture());
            User savedUser = userCaptor.getValue();
            assertThat(savedUser.getEmail()).isEqualTo("new-owner@vela.test");
            assertThat(savedUser.getPassword()).isEqualTo("encoded-password");
            assertThat(savedUser.getName()).isEqualTo("사장님");
            assertThat(savedUser.getRole()).isEqualTo(Role.OWNER);

            ArgumentCaptor<Shop> shopCaptor = ArgumentCaptor.forClass(Shop.class);
            verify(shopRepository).save(shopCaptor.capture());
            Shop savedShop = shopCaptor.getValue();
            assertThat(savedShop.getName()).isEqualTo("새매장");
            assertThat(savedShop.getSlug()).hasSize(10);
            assertThat(savedShop.getOwner()).isSameAs(savedUser);

            ArgumentCaptor<ShopUser> shopUserCaptor = ArgumentCaptor.forClass(ShopUser.class);
            verify(shopUserRepository).save(shopUserCaptor.capture());
            ShopUser savedShopUser = shopUserCaptor.getValue();
            assertThat(savedShopUser.getRole()).isEqualTo(Role.OWNER);
            assertThat(savedShopUser.getShop()).isSameAs(savedShop);
            assertThat(savedShopUser.getUser()).isSameAs(savedUser);

            ArgumentCaptor<RefreshToken> tokenCaptor = ArgumentCaptor.forClass(RefreshToken.class);
            verify(refreshTokenRepository).save(tokenCaptor.capture());
            RefreshToken savedToken = tokenCaptor.getValue();
            assertThat(savedToken.getToken()).isEqualTo("refresh-token");
            assertThat(savedToken.getUser()).isSameAs(savedUser);
            assertThat(savedToken.getShop()).isSameAs(savedShop);
        }

        // AUTH-01-S02
        @Test
        void 이메일이_이미_존재하면_EMAIL_DUPLICATED() {
            SignupRequest request = new SignupRequest("exists@vela.test", "password1234", "사장님", "010-0000-0000", "새매장");
            when(userRepository.existsByEmail("exists@vela.test")).thenReturn(true);

            assertThatThrownBy(() -> authService.signup(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.EMAIL_DUPLICATED);
            verify(userRepository, never()).save(any());
            verify(shopRepository, never()).save(any());
        }

        // AUTH-01-S03
        @Test
        void 슬러그가_겹치면_다시_뽑아서_유니크한_슬러그로_생성한다() {
            // generateUniqueSlug()의 do-while 재시도 로직 검증 — 첫 번째로 뽑은 랜덤 슬러그가
            // 우연히 이미 존재하는 매장과 겹쳐도(1조 1천억분의 1 확률이지만 0은 아님), 겹치지
            // 않는 슬러그가 나올 때까지 계속 다시 뽑아야 함
            SignupRequest request = new SignupRequest("new-owner@vela.test", "password1234", "사장님", "010-0000-0000", "새매장");
            when(userRepository.existsByEmail("new-owner@vela.test")).thenReturn(false);
            when(passwordEncoder.encode("password1234")).thenReturn("encoded-password");
            // 첫 호출은 충돌(true), 두 번째 호출은 충돌 없음(false)
            when(shopRepository.existsBySlug(any())).thenReturn(true, false);

            authService.signup(request);

            verify(shopRepository, times(2)).existsBySlug(any());
            verify(shopRepository).save(any());
        }
    }

    @Nested
    class Login {

        // AUTH-03-S01
        @Test
        void OWNER는_소유_매장으로_로그인한다() {
            UUID userId = UUID.randomUUID();
            User owner = userOf(userId, "owner@vela.test", Role.OWNER);
            LoginRequest request = new LoginRequest("owner@vela.test", "password1234", null);
            when(userRepository.findByEmail("owner@vela.test")).thenReturn(Optional.of(owner));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
            when(shopRepository.findByOwnerId(userId)).thenReturn(Optional.of(shop));

            LoginResponse response = authService.login(request);

            assertThat(response.role()).isEqualTo(Role.OWNER);
            assertThat(response.shopId()).isEqualTo(shopId);
            verify(refreshTokenRepository).save(any());
        }

        // AUTH-03-S02
        @Test
        void 비밀번호가_틀리면_LOGIN_FAILED() {
            User owner = userOf(UUID.randomUUID(), "owner@vela.test", Role.OWNER);
            LoginRequest request = new LoginRequest("owner@vela.test", "wrongpassword", null);
            when(userRepository.findByEmail("owner@vela.test")).thenReturn(Optional.of(owner));
            when(passwordEncoder.matches("wrongpassword", "encoded")).thenReturn(false);

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.LOGIN_FAILED);
        }

        // AUTH-03-S03
        @Test
        void 이메일이_없으면_LOGIN_FAILED() {
            LoginRequest request = new LoginRequest("none@vela.test", "password1234", null);
            when(userRepository.findByEmail("none@vela.test")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.LOGIN_FAILED);
        }

        // AUTH-03-S04
        @Test
        void OWNER인데_소유_매장이_없으면_LOGIN_FAILED() {
            UUID userId = UUID.randomUUID();
            User owner = userOf(userId, "owner@vela.test", Role.OWNER);
            LoginRequest request = new LoginRequest("owner@vela.test", "password1234", null);
            when(userRepository.findByEmail("owner@vela.test")).thenReturn(Optional.of(owner));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
            when(shopRepository.findByOwnerId(userId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.LOGIN_FAILED);
        }

        // AUTH-03-S05
        @Test
        void 직원은_매장코드로_찾은_매장에서의_role을_토큰에_싣는다() {
            UUID userId = UUID.randomUUID();
            UUID shopUserId = UUID.randomUUID();
            // 유저 전역 role은 STAFF지만, 이 매장에서는 MANAGER로 승급돼 있을 수 있음 — 토큰엔
            // 전역 role이 아니라 이 매장에서의 role(effectiveRole)이 실려야 함
            User staff = userOf(userId, "staff@vela.test", Role.STAFF);
            ShopUser shopUser = shopUserOf(shopUserId, shop, staff, Role.MANAGER);
            LoginRequest request = new LoginRequest("staff@vela.test", "password1234", "test-shop");
            when(userRepository.findByEmail("staff@vela.test")).thenReturn(Optional.of(staff));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
            when(shopRepository.findBySlug("test-shop")).thenReturn(Optional.of(shop));
            when(shopUserRepository.findByUserIdAndShopId(userId, shopId)).thenReturn(Optional.of(shopUser));

            LoginResponse response = authService.login(request);

            assertThat(response.role()).isEqualTo(Role.MANAGER);
            assertThat(response.shopId()).isEqualTo(shopId);
        }

        // AUTH-03-S06
        @Test
        void 같은_유저가_여러_매장에_소속돼도_매장코드로_정확한_매장을_고른다() {
            // findByUserIdAndShopId가 유저만으로는 모호해서 매장까지 같이 좁혀야 하는 핵심 이유 —
            // 알바처럼 한 사람이 여러 매장에서 동시에 일하면 User는 하나인데 ShopUser 행은 매장마다
            // 따로 있고, 매장마다 role도 다를 수 있음. 매장코드(slug)로 고른 매장이 바뀌면 그
            // 매장에 해당하는 ShopUser/role만 쓰이고 다른 매장 것과 섞이지 않아야 함
            UUID userId = UUID.randomUUID();
            User staff = userOf(userId, "multi@vela.test", Role.STAFF);

            UUID otherShopId = UUID.randomUUID();
            User otherOwner = User.builder().email("other-owner@vela.test").password("x").name("사장2").phone("010").role(Role.OWNER).build();
            Shop otherShop = Shop.builder().owner(otherOwner).name("다른샵").slug("shop-b").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);

            ShopUser shopUserInFirstShop = shopUserOf(UUID.randomUUID(), shop, staff, Role.STAFF);
            ShopUser shopUserInOtherShop = shopUserOf(UUID.randomUUID(), otherShop, staff, Role.MANAGER);

            when(userRepository.findByEmail("multi@vela.test")).thenReturn(Optional.of(staff));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
            when(shopRepository.findBySlug("test-shop")).thenReturn(Optional.of(shop));
            when(shopRepository.findBySlug("shop-b")).thenReturn(Optional.of(otherShop));
            when(shopUserRepository.findByUserIdAndShopId(userId, shopId)).thenReturn(Optional.of(shopUserInFirstShop));
            when(shopUserRepository.findByUserIdAndShopId(userId, otherShopId)).thenReturn(Optional.of(shopUserInOtherShop));

            LoginResponse responseA = authService.login(new LoginRequest("multi@vela.test", "password1234", "test-shop"));
            LoginResponse responseB = authService.login(new LoginRequest("multi@vela.test", "password1234", "shop-b"));

            assertThat(responseA.shopId()).isEqualTo(shopId);
            assertThat(responseA.role()).isEqualTo(Role.STAFF);
            assertThat(responseB.shopId()).isEqualTo(otherShopId);
            assertThat(responseB.role()).isEqualTo(Role.MANAGER);
        }

        // AUTH-03-S07
        @Test
        void 다른_매장_OWNER가_내_매장에_직원으로도_소속돼있으면_매장코드로_직원_role을_받는다() {
            // 회귀 테스트(2026-10-24) — StaffService.createStaff()는 이메일이 이미 존재하면
            // 전역 role이 뭐든 상관없이 그대로 재사용해서 ShopUser만 새로 추가함(다른 매장의
            // OWNER를 내 매장 직원으로 영입하는 것도 막지 않음). 그런데 예전 login()은
            // user.role == OWNER만 보고 분기해서, 이런 사람이 shopSlug를 정확히 보내도 무시하고
            // 항상 본인 소유 매장으로 로그인시켜버리는 버그가 있었음 — 분기 기준을
            // "shopSlug 유무"로 바꿔서 고침. 이 테스트는 그 특정 케이스를 고정함
            UUID ownerUserId = UUID.randomUUID();
            User ownerOfShopA = userOf(ownerUserId, "owner-a@vela.test", Role.OWNER);

            UUID shopBId = UUID.randomUUID();
            User ownerOfShopB = User.builder().email("owner-b@vela.test").password("x").name("사장B").phone("010").role(Role.OWNER).build();
            Shop shopB = Shop.builder().owner(ownerOfShopB).name("B샵").slug("shop-b").build();
            ReflectionTestUtils.setField(shopB, "id", shopBId);

            // shop A에서는 본인이 OWNER, shop B에서는 createStaff로 영입된 STAFF
            ShopUser shopUserAtShopB = shopUserOf(UUID.randomUUID(), shopB, ownerOfShopA, Role.STAFF);

            LoginRequest request = new LoginRequest("owner-a@vela.test", "password1234", "shop-b");
            when(userRepository.findByEmail("owner-a@vela.test")).thenReturn(Optional.of(ownerOfShopA));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
            when(shopRepository.findBySlug("shop-b")).thenReturn(Optional.of(shopB));
            when(shopUserRepository.findByUserIdAndShopId(ownerUserId, shopBId)).thenReturn(Optional.of(shopUserAtShopB));

            LoginResponse response = authService.login(request);

            assertThat(response.shopId()).isEqualTo(shopBId);
            assertThat(response.role()).isEqualTo(Role.STAFF);
            verify(shopRepository, never()).findByOwnerId(any());
        }

        // AUTH-03-S08
        @Test
        void 직원이_매장코드_없이_로그인하면_LOGIN_FAILED() {
            User staff = userOf(UUID.randomUUID(), "staff@vela.test", Role.STAFF);
            LoginRequest request = new LoginRequest("staff@vela.test", "password1234", null);
            when(userRepository.findByEmail("staff@vela.test")).thenReturn(Optional.of(staff));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.LOGIN_FAILED);
        }

        // AUTH-03-S09
        @Test
        void 매장코드가_존재하지_않으면_LOGIN_FAILED() {
            User staff = userOf(UUID.randomUUID(), "staff@vela.test", Role.STAFF);
            LoginRequest request = new LoginRequest("staff@vela.test", "password1234", "no-such-shop");
            when(userRepository.findByEmail("staff@vela.test")).thenReturn(Optional.of(staff));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
            when(shopRepository.findBySlug("no-such-shop")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.LOGIN_FAILED);
        }

        // AUTH-03-S10
        @Test
        void 이_매장_소속이_아니면_LOGIN_FAILED() {
            UUID userId = UUID.randomUUID();
            User staff = userOf(userId, "staff@vela.test", Role.STAFF);
            LoginRequest request = new LoginRequest("staff@vela.test", "password1234", "test-shop");
            when(userRepository.findByEmail("staff@vela.test")).thenReturn(Optional.of(staff));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
            when(shopRepository.findBySlug("test-shop")).thenReturn(Optional.of(shop));
            when(shopUserRepository.findByUserIdAndShopId(userId, shopId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.LOGIN_FAILED);
        }

        // AUTH-03-S11
        @Test
        void 비활성화된_직원이면_LOGIN_FAILED() {
            UUID userId = UUID.randomUUID();
            UUID shopUserId = UUID.randomUUID();
            User staff = userOf(userId, "staff@vela.test", Role.STAFF);
            ShopUser shopUser = shopUserOf(shopUserId, shop, staff, Role.STAFF);
            shopUser.deactivate();
            LoginRequest request = new LoginRequest("staff@vela.test", "password1234", "test-shop");
            when(userRepository.findByEmail("staff@vela.test")).thenReturn(Optional.of(staff));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
            when(shopRepository.findBySlug("test-shop")).thenReturn(Optional.of(shop));
            when(shopUserRepository.findByUserIdAndShopId(userId, shopId)).thenReturn(Optional.of(shopUser));

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.LOGIN_FAILED);
        }
    }

    @Nested
    class Reissue {

        // AUTH-04-S01
        @Test
        void 직원_토큰을_재발급하면_그_매장에서의_role을_다시_조회한다() {
            UUID userId = UUID.randomUUID();
            UUID shopUserId = UUID.randomUUID();
            User staff = userOf(userId, "staff@vela.test", Role.STAFF);
            RefreshToken stored = RefreshToken.builder()
                    .user(staff).shop(shop).token("old-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            // 로그인 당시엔 STAFF였지만 그 사이 이 매장에서 MANAGER로 승급됐을 수 있음 — 재발급마다
            // 다시 조회해야 함(토큰에 캐시된 role을 그대로 믿지 않음)
            ShopUser shopUser = shopUserOf(shopUserId, shop, staff, Role.MANAGER);
            ReissueRequest request = new ReissueRequest("old-token");
            when(jwtProvider.validate("old-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("old-token")).thenReturn(Optional.of(stored));
            when(shopUserRepository.findByUserIdAndShopId(userId, shopId)).thenReturn(Optional.of(shopUser));

            ReissueResponse response = authService.reissue(request);

            assertThat(response).isNotNull();
            assertThat(stored.isRevoked()).isTrue();
            verify(refreshTokenRepository).save(any());
        }

        // AUTH-04-S02
        @Test
        void OWNER는_매장조회_없이_OWNER_role을_유지한다() {
            UUID userId = UUID.randomUUID();
            User owner = userOf(userId, "owner@vela.test", Role.OWNER);
            RefreshToken stored = RefreshToken.builder()
                    .user(owner).shop(shop).token("old-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            ReissueRequest request = new ReissueRequest("old-token");
            when(jwtProvider.validate("old-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("old-token")).thenReturn(Optional.of(stored));

            authService.reissue(request);

            verify(shopUserRepository, never()).findByUserIdAndShopId(any(), any());
        }

        // AUTH-04-S03
        @Test
        void 토큰이_유효하지_않으면_INVALID_TOKEN() {
            ReissueRequest request = new ReissueRequest("bad-token");
            when(jwtProvider.validate("bad-token")).thenReturn(false);

            assertThatThrownBy(() -> authService.reissue(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_TOKEN);
        }

        // AUTH-04-S04
        @Test
        void 저장된_토큰이_없으면_INVALID_TOKEN() {
            ReissueRequest request = new ReissueRequest("unknown-token");
            when(jwtProvider.validate("unknown-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("unknown-token")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.reissue(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_TOKEN);
        }

        // AUTH-04-S05
        @Test
        void 이미_폐기된_토큰이면_REFRESH_TOKEN_REUSED로_전체_세션을_무효화한다() {
            UUID userId = UUID.randomUUID();
            User owner = userOf(userId, "owner@vela.test", Role.OWNER);
            RefreshToken stored = RefreshToken.builder()
                    .user(owner).shop(shop).token("reused-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            stored.revoke();
            ReissueRequest request = new ReissueRequest("reused-token");
            when(jwtProvider.validate("reused-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("reused-token")).thenReturn(Optional.of(stored));

            assertThatThrownBy(() -> authService.reissue(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.REFRESH_TOKEN_REUSED);
            verify(refreshTokenRepository).revokeAllByUserId(eq(userId), any());
        }

        // AUTH-04-S06
        @Test
        void 만료된_토큰이면_EXPIRED_TOKEN() {
            User owner = userOf(UUID.randomUUID(), "owner@vela.test", Role.OWNER);
            RefreshToken stored = RefreshToken.builder()
                    .user(owner).shop(shop).token("expired-token").expiresAt(OffsetDateTime.now().minusDays(1)).build();
            ReissueRequest request = new ReissueRequest("expired-token");
            when(jwtProvider.validate("expired-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("expired-token")).thenReturn(Optional.of(stored));

            assertThatThrownBy(() -> authService.reissue(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.EXPIRED_TOKEN);
        }

        // AUTH-04-S07
        @Test
        void 저장된_매장정보가_없으면_INVALID_TOKEN() {
            User owner = userOf(UUID.randomUUID(), "owner@vela.test", Role.OWNER);
            RefreshToken stored = RefreshToken.builder()
                    .user(owner).shop(null).token("no-shop-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            ReissueRequest request = new ReissueRequest("no-shop-token");
            when(jwtProvider.validate("no-shop-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("no-shop-token")).thenReturn(Optional.of(stored));

            assertThatThrownBy(() -> authService.reissue(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_TOKEN);
        }

        // AUTH-04-S08
        @Test
        void 매장에서의_role을_못_찾으면_INVALID_TOKEN() {
            UUID userId = UUID.randomUUID();
            User staff = userOf(userId, "staff@vela.test", Role.STAFF);
            RefreshToken stored = RefreshToken.builder()
                    .user(staff).shop(shop).token("old-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            ReissueRequest request = new ReissueRequest("old-token");
            when(jwtProvider.validate("old-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("old-token")).thenReturn(Optional.of(stored));
            when(shopUserRepository.findByUserIdAndShopId(userId, shopId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.reissue(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_TOKEN);
        }
    }
}
