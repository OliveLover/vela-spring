package com.olivelover.vela.domain.auth.service;

import com.olivelover.vela.domain.auth.dto.CheckEmailResponse;
import com.olivelover.vela.domain.auth.dto.LoginRequest;
import com.olivelover.vela.domain.auth.dto.LoginResponse;
import com.olivelover.vela.domain.auth.dto.ReissueRequest;
import com.olivelover.vela.domain.auth.dto.ReissueResponse;
import com.olivelover.vela.domain.auth.dto.SignupRequest;
import com.olivelover.vela.domain.auth.dto.SignupResponse;
import com.olivelover.vela.domain.auth.entity.RefreshToken;
import com.olivelover.vela.domain.auth.repository.RefreshTokenRepository;
import com.olivelover.vela.domain.billing.entity.ShopSubscription;
import com.olivelover.vela.domain.billing.entity.SubscriptionStatus;
import com.olivelover.vela.domain.billing.repository.ShopSubscriptionRepository;
import com.olivelover.vela.domain.plan.entity.Plan;
import com.olivelover.vela.domain.plan.repository.PlanRepository;
import com.olivelover.vela.domain.shop.entity.Shop;
import com.olivelover.vela.domain.shop.entity.ShopUser;
import com.olivelover.vela.domain.shop.repository.ShopRepository;
import com.olivelover.vela.domain.shop.repository.ShopUserRepository;
import com.olivelover.vela.domain.user.entity.Role;
import com.olivelover.vela.domain.user.entity.User;
import com.olivelover.vela.domain.user.repository.UserRepository;
import com.olivelover.vela.global.config.AppProperties;
import com.olivelover.vela.global.email.EmailService;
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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// 핵심 로직 테스트 21호 — auth 전체(가입/이메일중복확인/로그인/재발급). 2026-10-24
// User/ShopUser 완전 분리(IAM 루트 계정/하위 사용자 모델)로 전면 재작성 — 예전엔 직원도
// User를 공유해서 "전역 role과 매장 role이 다를 수 있다"는 혼동이 반복됐는데, 이제 직원은
// ShopUser 자신의 email/password/name/phone으로 완전히 독립된 계정이라 그 혼동 자체가
// 구조적으로 불가능해짐(옛 멀티샵 재사용/권한혼동 회귀 테스트들은 재현 불가능해져 삭제).
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private ShopRepository shopRepository;
    @Mock private ShopUserRepository shopUserRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtProvider jwtProvider;
    @Mock private S3PhotoUrlService s3PhotoUrlService;
    @Mock private EmailService emailService;
    @Mock private PlanRepository planRepository;
    @Mock private ShopSubscriptionRepository shopSubscriptionRepository;

    // 단순 설정값 레코드라 목(mock) 없이 그대로 생성해서 씀
    private final AppProperties appProperties = new AppProperties("http://localhost:5173");

    private AuthService authService;

    private UUID shopId;
    private Shop shop;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, shopRepository, shopUserRepository,
                refreshTokenRepository, passwordEncoder, jwtProvider, s3PhotoUrlService, emailService, appProperties,
                planRepository, shopSubscriptionRepository);
        // Signup 전용 스텁 — Login/Reissue 등 다른 중첩 클래스에선 안 쓰여서 lenient 처리
        // (회원가입 때 기본 플랜을 자동 배정하는 로직, 2026-11-24). 기본값은 "기본 플랜 없음" —
        // 있는 경우를 검증하는 테스트는 따로 덮어씀
        lenient().when(planRepository.findByIsDefaultTrue()).thenReturn(Optional.empty());

        shopId = UUID.randomUUID();
        User owner = User.builder().email("owner@vela.test").password("x").name("사장").phone("010").role(Role.OWNER).build();
        shop = Shop.builder().owner(owner).name("테스트샵").slug("test-shop").build();
        ReflectionTestUtils.setField(shop, "id", shopId);
    }

    // 로그인 테스트는 보통 "이미 정상적으로 가입 완료된 계정"을 가정하므로 기본값을 인증완료로 둠
    // — 미인증 상태 자체를 검증하는 테스트는 별도로 emailVerified를 false로 덮어씀
    private User userOf(UUID id, String email, Role role) {
        User user = User.builder().email(email).password("encoded").name("사용자").phone("010-0000-0000").role(role).build();
        ReflectionTestUtils.setField(user, "id", id);
        ReflectionTestUtils.setField(user, "emailVerified", true);
        return user;
    }

    // OWNER 본인의 ShopUser — User를 그대로 미러링한 표시용 사본을 가짐(로그인은 User로)
    private ShopUser ownerShopUserOf(UUID id, Shop owningShop, User user) {
        ShopUser shopUser = ShopUser.builder()
                .shop(owningShop).user(user)
                .email(user.getEmail()).name(user.getName()).phone(user.getPhone())
                .role(Role.OWNER).createdBy(null).build();
        ReflectionTestUtils.setField(shopUser, "id", id);
        return shopUser;
    }

    // 직원의 ShopUser — User 없이 자기 자신의 email/password/name/phone으로 완전히 독립된 계정
    private ShopUser staffShopUserOf(UUID id, Shop owningShop, String email, Role role) {
        ShopUser shopUser = ShopUser.builder()
                .shop(owningShop)
                .email(email).password("encoded").name("직원").phone("010-0000-0000")
                .role(role).createdBy(null).build();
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

            SignupResponse response = authService.signup(request);

            assertThat(response.email()).isEqualTo("new-owner@vela.test");
            assertThat(response.role()).isEqualTo(Role.OWNER);

            ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(userCaptor.capture());
            User savedUser = userCaptor.getValue();
            assertThat(savedUser.getEmail()).isEqualTo("new-owner@vela.test");
            assertThat(savedUser.getPassword()).isEqualTo("encoded-password");
            assertThat(savedUser.getName()).isEqualTo("사장님");
            assertThat(savedUser.getRole()).isEqualTo(Role.OWNER);
            // 이메일 인증 전엔 로그인 자체를 막기로 해서(2026-11-09), 가입 직후엔 항상 미인증
            // 상태 + 발송용 토큰이 같이 세팅돼 있어야 함
            assertThat(savedUser.isEmailVerified()).isFalse();
            assertThat(savedUser.getEmailVerificationToken()).isNotBlank();
            assertThat(savedUser.getEmailVerificationExpiresAt()).isAfter(OffsetDateTime.now());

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
            // OWNER 행도 표시용으로 이름/이메일을 미러링해둠(감사이력 표시가 User를 안 거치고
            // 항상 ShopUser만 읽게 하기 위함)
            assertThat(savedShopUser.getEmail()).isEqualTo("new-owner@vela.test");
            assertThat(savedShopUser.getName()).isEqualTo("사장님");

            // 가입 시점엔 로그인 세션을 안 만드므로(이메일 인증 전엔 로그인 자체가 막혀 있음)
            // refresh token은 전혀 발급되지 않고, 대신 인증 메일만 나감
            verify(refreshTokenRepository, never()).save(any());
            verify(emailService).sendVerificationEmail(eq("new-owner@vela.test"), any());
        }

        // AUTH-01-S02
        @Test
        void 이미_존재하는_이메일이면_EMAIL_DUPLICATED() {
            // "이메일이 User로 존재하는가"가 중복 기준이 됨
            when(userRepository.existsByEmail("exists@vela.test")).thenReturn(true);
            SignupRequest request = new SignupRequest("exists@vela.test", "password1234", "사장님", "010-0000-0000", "새매장");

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

        // AUTH-01-S04
        @Test
        void 이미_다른_매장_직원_이메일이어도_가입_가능하다() {
            // users/shop_users가 완전히 분리된 네임스페이스라, 어느 매장의 직원(ShopUser)으로
            // 이미 실존하는 이메일이어도 가입(새 User 생성)엔 전혀 영향이 없어야 함. 진짜
            // 충돌하는 ShopUser를 만들어서 lenient로 깔아두고(=혹시라도 코드가 실수로 이 쪽을
            // 조회했다면 이 데이터가 섞여 들어왔을 것), signup()은 shopUserRepository로 중복
            //확인을 하는 코드 자체가 없다는 걸 verify(never())로 고정
            UUID otherShopId = UUID.randomUUID();
            User otherOwner = userOf(UUID.randomUUID(), "owner-x@vela.test", Role.OWNER);
            Shop otherShop = Shop.builder().owner(otherOwner).name("다른샵").slug("other-shop").build();
            ReflectionTestUtils.setField(otherShop, "id", otherShopId);
            ShopUser staffElsewhere = staffShopUserOf(UUID.randomUUID(), otherShop, "new-owner@vela.test", Role.STAFF);
            lenient().when(shopUserRepository.existsByShopIdAndEmail(any(), eq("new-owner@vela.test"))).thenReturn(true);
            lenient().when(shopUserRepository.findByShopIdAndEmail(any(), eq("new-owner@vela.test"))).thenReturn(Optional.of(staffElsewhere));

            SignupRequest request = new SignupRequest("new-owner@vela.test", "password1234", "사장님", "010-0000-0000", "새매장");
            when(userRepository.existsByEmail("new-owner@vela.test")).thenReturn(false);
            when(passwordEncoder.encode("password1234")).thenReturn("encoded-password");
            when(shopRepository.existsBySlug(any())).thenReturn(false);

            SignupResponse response = authService.signup(request);

            assertThat(response.role()).isEqualTo(Role.OWNER);
            verify(userRepository).save(any());
            verify(shopUserRepository, never()).existsByShopIdAndEmail(any(), any());
            verify(shopUserRepository, never()).findByShopIdAndEmail(any(), any());
        }

        // AUTH-01-S05
        @Test
        void 기본_플랜이_있으면_가입시_자동_배정하고_구독을_ACTIVE로_만든다() {
            Plan defaultPlan = Plan.builder().name("기본 플랜").sortOrder(1).price(0).annualPrice(0).isActive(true).isDefault(true).build();
            ReflectionTestUtils.setField(defaultPlan, "id", UUID.randomUUID());
            when(planRepository.findByIsDefaultTrue()).thenReturn(Optional.of(defaultPlan));
            SignupRequest request = new SignupRequest("new-owner@vela.test", "password1234", "사장님", "010-0000-0000", "새매장");
            when(userRepository.existsByEmail("new-owner@vela.test")).thenReturn(false);
            when(passwordEncoder.encode("password1234")).thenReturn("encoded-password");
            when(shopRepository.existsBySlug(any())).thenReturn(false);

            authService.signup(request);

            ArgumentCaptor<Shop> shopCaptor = ArgumentCaptor.forClass(Shop.class);
            verify(shopRepository).save(shopCaptor.capture());
            assertThat(shopCaptor.getValue().getPlan()).isEqualTo(defaultPlan);

            ArgumentCaptor<ShopSubscription> subCaptor = ArgumentCaptor.forClass(ShopSubscription.class);
            verify(shopSubscriptionRepository).save(subCaptor.capture());
            assertThat(subCaptor.getValue().getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        }

        // AUTH-01-S06
        @Test
        void 기본_플랜이_없으면_플랜_없이_TRIALING_구독만_만든다() {
            SignupRequest request = new SignupRequest("new-owner@vela.test", "password1234", "사장님", "010-0000-0000", "새매장");
            when(userRepository.existsByEmail("new-owner@vela.test")).thenReturn(false);
            when(passwordEncoder.encode("password1234")).thenReturn("encoded-password");
            when(shopRepository.existsBySlug(any())).thenReturn(false);

            authService.signup(request);

            ArgumentCaptor<Shop> shopCaptor = ArgumentCaptor.forClass(Shop.class);
            verify(shopRepository).save(shopCaptor.capture());
            assertThat(shopCaptor.getValue().getPlan()).isNull();

            ArgumentCaptor<ShopSubscription> subCaptor = ArgumentCaptor.forClass(ShopSubscription.class);
            verify(shopSubscriptionRepository).save(subCaptor.capture());
            assertThat(subCaptor.getValue().getStatus()).isEqualTo(SubscriptionStatus.TRIALING);
        }
    }

    @Nested
    class CheckEmail {

        // AUTH-02-S01
        @Test
        void 존재하지_않는_이메일이면_exists_false() {
            when(userRepository.existsByEmail("none@vela.test")).thenReturn(false);

            CheckEmailResponse response = authService.checkEmail("none@vela.test");

            assertThat(response.exists()).isFalse();
        }

        // AUTH-02-S02
        @Test
        void 이미_존재하는_이메일이면_exists_true() {
            when(userRepository.existsByEmail("exists@vela.test")).thenReturn(true);

            CheckEmailResponse response = authService.checkEmail("exists@vela.test");

            assertThat(response.exists()).isTrue();
        }

        // AUTH-02-S03
        @Test
        void 직원_이메일이어도_User_기준으로만_판단한다() {
            // checkEmail()은 users만 보고 shop_users는 아예 안 거침 — 그 이메일이 어느 매장
            // 직원으로 실존해도 결과에 전혀 영향 없어야 함(shopId 파라미터 자체가 없어서
            // 충돌 데이터를 따로 구성할 필요도 없이, shopUserRepository 호출 자체가 0번인지만
            // 확인하면 충분함)
            when(userRepository.existsByEmail("staff-only@vela.test")).thenReturn(false);

            CheckEmailResponse response = authService.checkEmail("staff-only@vela.test");

            assertThat(response.exists()).isFalse();
            verifyNoInteractions(shopUserRepository);
        }
    }

    @Nested
    class Login {

        // AUTH-03-S01
        @Test
        void OWNER는_소유_매장으로_로그인한다() {
            UUID userId = UUID.randomUUID();
            UUID shopUserId = UUID.randomUUID();
            User owner = userOf(userId, "owner@vela.test", Role.OWNER);
            ShopUser ownerShopUser = ownerShopUserOf(shopUserId, shop, owner);
            LoginRequest request = new LoginRequest("owner@vela.test", "password1234", false, null);
            when(userRepository.findByEmail("owner@vela.test")).thenReturn(Optional.of(owner));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
            when(shopRepository.findByOwnerId(userId)).thenReturn(Optional.of(shop));
            when(shopUserRepository.findByUserIdAndShopId(userId, shopId)).thenReturn(Optional.of(ownerShopUser));

            LoginResponse response = authService.login(request);

            assertThat(response.role()).isEqualTo(Role.OWNER);
            assertThat(response.shopId()).isEqualTo(shopId);
            assertThat(response.userId()).isEqualTo(userId);
            verify(refreshTokenRepository).save(any());
        }

        // AUTH-03-S02
        @Test
        void 비밀번호가_틀리면_LOGIN_FAILED() {
            User owner = userOf(UUID.randomUUID(), "owner@vela.test", Role.OWNER);
            LoginRequest request = new LoginRequest("owner@vela.test", "wrongpassword", false, null);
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
            LoginRequest request = new LoginRequest("none@vela.test", "password1234", false, null);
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
            LoginRequest request = new LoginRequest("owner@vela.test", "password1234", false, null);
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
        void 직원은_매장의_ShopUser_자체_비밀번호로_로그인한다() {
            // 직원은 User를 안 거침: userRepository는 한 번도 안 불림
            UUID shopUserId = UUID.randomUUID();
            ShopUser shopUser = staffShopUserOf(shopUserId, shop, "staff@vela.test", Role.MANAGER);
            LoginRequest request = new LoginRequest("staff@vela.test", "password1234", true, "test-shop");
            when(shopRepository.findBySlug("test-shop")).thenReturn(Optional.of(shop));
            when(shopUserRepository.findByShopIdAndEmail(shopId, "staff@vela.test")).thenReturn(Optional.of(shopUser));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);

            LoginResponse response = authService.login(request);

            assertThat(response.role()).isEqualTo(Role.MANAGER);
            assertThat(response.shopId()).isEqualTo(shopId);
            assertThat(response.userId()).isNull();
            verify(userRepository, never()).findByEmail(any());
        }

        // AUTH-03-S06
        @Test
        void 같은_이메일이_다른_매장에_독립된_직원_계정으로도_있을_수_있다() {
            // A매장주인 owner-a@vela.test(User, 실존) + B매장 직원 owner-a@vela.test(ShopUser,
            // 완전 별개) — 같은 이메일로 둘 다 "진짜" 존재해도 안 섞이는지 확인. userRepository.
            // findByEmail("owner-a@vela.test")을 일부러 스텁해둬서, 혹시라도 코드가 실수로
            // User 쪽을 봤다면 이 가짜 사장님 데이터가 섞여 들어와 assertion이 깨지게 함
            User ownerOfShopA = User.builder().email("owner-a@vela.test").password("x").name("A매장사장").phone("010").role(Role.OWNER).build();
            // 정상 코드라면 이 스텁은 끝까지 안 쓰임(= strict stub이 "불필요한 스텁"이라고
            // 불평함) — 그게 바로 증명하려는 바라서 lenient()로 허용해둠
            lenient().when(userRepository.findByEmail("owner-a@vela.test")).thenReturn(Optional.of(ownerOfShopA));

            UUID shopBId = UUID.randomUUID();
            User otherOwner = User.builder().email("other@vela.test").password("x").name("사장2").phone("010").role(Role.OWNER).build();
            Shop shopB = Shop.builder().owner(otherOwner).name("B샵").slug("shop-b").build();
            ReflectionTestUtils.setField(shopB, "id", shopBId);

            ShopUser staffInShopB = staffShopUserOf(UUID.randomUUID(), shopB, "owner-a@vela.test", Role.STAFF);

            LoginRequest request = new LoginRequest("owner-a@vela.test", "staff-password", true, "shop-b");
            when(shopRepository.findBySlug("shop-b")).thenReturn(Optional.of(shopB));
            when(shopUserRepository.findByShopIdAndEmail(shopBId, "owner-a@vela.test")).thenReturn(Optional.of(staffInShopB));
            when(passwordEncoder.matches("staff-password", "encoded")).thenReturn(true);

            LoginResponse response = authService.login(request);

            assertThat(response.shopId()).isEqualTo(shopBId);
            assertThat(response.role()).isEqualTo(Role.STAFF);
            // 이 매장(shop-b)에서 B매장 직원으로 로그인했다는 건 확인했고, 그 과정에서
            // "실존하는" A매장주인 User(findByEmail 스텁해둔 그 객체)는 단 한 번도 조회 안
            // 됐는지까지 확인 — 즉 같은 이메일이 두 곳에 실제로 있어도 서로 완전히 독립적
            verify(userRepository, never()).findByEmail(any());
        }

        // AUTH-03-S07
        @Test
        void 직원_비밀번호가_틀리면_LOGIN_FAILED() {
            ShopUser shopUser = staffShopUserOf(UUID.randomUUID(), shop, "staff@vela.test", Role.STAFF);
            LoginRequest request = new LoginRequest("staff@vela.test", "wrongpassword", true, "test-shop");
            when(shopRepository.findBySlug("test-shop")).thenReturn(Optional.of(shop));
            when(shopUserRepository.findByShopIdAndEmail(shopId, "staff@vela.test")).thenReturn(Optional.of(shopUser));
            when(passwordEncoder.matches("wrongpassword", "encoded")).thenReturn(false);

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.LOGIN_FAILED);
        }

        // AUTH-03-S08
        @Test
        void 직원_탭인데_매장코드가_없으면_INVALID_INPUT() {
            // 회귀 테스트(2026-10-25 사용자 발견) — 예전엔 shopSlug가 비었는지만 보고 분기해서,
            // 직원 탭인데 매장코드를 안 넣은 요청이 그냥 사장님 로그인 경로로 새버렸음(프론트
            // 검증을 우회하거나 API를 직접 호출하면 재현됨). asStaff를 명시적으로 받으면서부터는
            // 매장코드 누락을 바로 거부함 — userRepository는 아예 안 불림(사장님 경로로 안 샘)
            LoginRequest request = new LoginRequest("staff@vela.test", "password1234", true, null);

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT);
            verify(userRepository, never()).findByEmail(any());
        }

        // AUTH-03-S09
        @Test
        void 매장코드가_존재하지_않으면_LOGIN_FAILED() {
            LoginRequest request = new LoginRequest("staff@vela.test", "password1234", true, "no-such-shop");
            when(shopRepository.findBySlug("no-such-shop")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.LOGIN_FAILED);
        }

        // AUTH-03-S10
        @Test
        void 이_매장_소속이_아니면_LOGIN_FAILED() {
            LoginRequest request = new LoginRequest("staff@vela.test", "password1234", true, "test-shop");
            when(shopRepository.findBySlug("test-shop")).thenReturn(Optional.of(shop));
            when(shopUserRepository.findByShopIdAndEmail(shopId, "staff@vela.test")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.LOGIN_FAILED);
        }

        // AUTH-03-S11
        @Test
        void 비활성화된_직원이면_LOGIN_FAILED() {
            ShopUser shopUser = staffShopUserOf(UUID.randomUUID(), shop, "staff@vela.test", Role.STAFF);
            shopUser.deactivate();
            LoginRequest request = new LoginRequest("staff@vela.test", "password1234", true, "test-shop");
            when(shopRepository.findBySlug("test-shop")).thenReturn(Optional.of(shop));
            when(shopUserRepository.findByShopIdAndEmail(shopId, "staff@vela.test")).thenReturn(Optional.of(shopUser));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.LOGIN_FAILED);
        }

        // AUTH-03-S12
        @Test
        void 사장님_탭이면_매장코드가_있어도_무시하고_사장님_경로로_간다() {
            // 회귀 테스트(2026-10-25) — asStaff가 이제 유일한 분기 기준이라는 걸 명확히 함.
            // 어쩌다 shopSlug에 값이 섞여 들어와도 asStaff=false면 무조건 사장님 경로
            UUID userId = UUID.randomUUID();
            UUID shopUserId = UUID.randomUUID();
            User owner = userOf(userId, "owner@vela.test", Role.OWNER);
            ShopUser ownerShopUser = ownerShopUserOf(shopUserId, shop, owner);
            LoginRequest request = new LoginRequest("owner@vela.test", "password1234", false, "test-shop");
            when(userRepository.findByEmail("owner@vela.test")).thenReturn(Optional.of(owner));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
            when(shopRepository.findByOwnerId(userId)).thenReturn(Optional.of(shop));
            when(shopUserRepository.findByUserIdAndShopId(userId, shopId)).thenReturn(Optional.of(ownerShopUser));

            LoginResponse response = authService.login(request);

            assertThat(response.role()).isEqualTo(Role.OWNER);
            verify(shopRepository, never()).findBySlug(any());
        }

        // AUTH-03-S13
        @Test
        void 이메일_미인증_OWNER는_비밀번호가_맞아도_EMAIL_NOT_VERIFIED() {
            // 2026-11-09 추가 — 비밀번호까지 확인한 뒤에 걸러야 "이 이메일이 가입돼 있는지"가
            // LOGIN_FAILED와 구분되어 새나가지 않음(비밀번호 검증보다 먼저 보면 타이밍 차이로
            // 계정 존재 여부가 유추될 수 있음)
            User unverifiedOwner = userOf(UUID.randomUUID(), "unverified@vela.test", Role.OWNER);
            ReflectionTestUtils.setField(unverifiedOwner, "emailVerified", false);
            LoginRequest request = new LoginRequest("unverified@vela.test", "password1234", false, null);
            when(userRepository.findByEmail("unverified@vela.test")).thenReturn(Optional.of(unverifiedOwner));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED);
            verify(shopRepository, never()).findByOwnerId(any());
        }

        // AUTH-03-S14 (2026-11-22 추가 — SUPER_ADMIN이 매장/사용자 관리 화면에서 비활성화한
        // 계정은 로그인 자체가 막혀야 함)
        @Test
        void 비활성화된_사용자면_비밀번호가_맞아도_ACCOUNT_DEACTIVATED() {
            User deactivatedOwner = userOf(UUID.randomUUID(), "owner@vela.test", Role.OWNER);
            deactivatedOwner.deactivate();
            LoginRequest request = new LoginRequest("owner@vela.test", "password1234", false, null);
            when(userRepository.findByEmail("owner@vela.test")).thenReturn(Optional.of(deactivatedOwner));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.ACCOUNT_DEACTIVATED);
            verify(shopRepository, never()).findByOwnerId(any());
        }

        // AUTH-03-S15
        @Test
        void OWNER_소속_매장이_비활성화됐으면_SHOP_DEACTIVATED() {
            UUID userId = UUID.randomUUID();
            User owner = userOf(userId, "owner@vela.test", Role.OWNER);
            shop.deactivate();
            LoginRequest request = new LoginRequest("owner@vela.test", "password1234", false, null);
            when(userRepository.findByEmail("owner@vela.test")).thenReturn(Optional.of(owner));
            when(passwordEncoder.matches("password1234", "encoded")).thenReturn(true);
            when(shopRepository.findByOwnerId(userId)).thenReturn(Optional.of(shop));

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_DEACTIVATED);
            verify(shopUserRepository, never()).findByUserIdAndShopId(any(), any());
        }

        // AUTH-03-S16
        @Test
        void 직원_매장이_비활성화됐으면_비밀번호_확인_전에_SHOP_DEACTIVATED() {
            // 매장 slug는 로그인 폼에 공개돼 있는 값이라, 비밀번호 검증보다 먼저 걸러도 계정
            // 존재 여부가 새지 않음(S13의 EMAIL_NOT_VERIFIED와는 다른 이유로 순서가 역전됨)
            shop.deactivate();
            LoginRequest request = new LoginRequest("staff@vela.test", "any-password", true, "test-shop");
            when(shopRepository.findBySlug("test-shop")).thenReturn(Optional.of(shop));

            assertThatThrownBy(() -> authService.login(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_DEACTIVATED);
            verify(shopUserRepository, never()).findByShopIdAndEmail(any(), any());
        }
    }

    @Nested
    class Reissue {

        // AUTH-04-S01
        @Test
        void 유효한_토큰이면_재발급하고_현재_role을_그대로_싣는다() {
            // stored.getShopUser()는 JPA 지연 로딩 연관관계라 재발급 때마다 DB에서 다시 읽힘 —
            // 로그인 이후 이 매장에서 role이 바뀌었어도(예: STAFF->MANAGER) 토큰에 캐시된 값이
            // 아니라 항상 지금 이 ShopUser의 role이 실림(재조회할 "두 번째 신원" 자체가 없어서
            // 예전처럼 별도 조회가 필요 없어짐, 2026-10-24)
            ShopUser shopUser = staffShopUserOf(UUID.randomUUID(), shop, "staff@vela.test", Role.MANAGER);
            RefreshToken stored = RefreshToken.builder()
                    .shopUser(shopUser).token("old-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            ReissueRequest request = new ReissueRequest("old-token");
            when(jwtProvider.validate("old-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("old-token")).thenReturn(Optional.of(stored));

            ReissueResponse response = authService.reissue(request);

            assertThat(response).isNotNull();
            assertThat(stored.isRevoked()).isTrue();
            verify(jwtProvider).createAccessToken(shopUser.getId(), shopId, Role.MANAGER, null);
            verify(refreshTokenRepository).save(any());
        }

        // AUTH-04-S02
        @Test
        void OWNER_세션이면_userId_클레임도_같이_실어서_재발급한다() {
            UUID userId = UUID.randomUUID();
            User owner = userOf(userId, "owner@vela.test", Role.OWNER);
            ShopUser ownerShopUser = ownerShopUserOf(UUID.randomUUID(), shop, owner);
            RefreshToken stored = RefreshToken.builder()
                    .shopUser(ownerShopUser).token("old-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            ReissueRequest request = new ReissueRequest("old-token");
            when(jwtProvider.validate("old-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("old-token")).thenReturn(Optional.of(stored));

            authService.reissue(request);

            verify(jwtProvider).createAccessToken(ownerShopUser.getId(), shopId, Role.OWNER, userId);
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
        void 이미_폐기된_토큰이면_REFRESH_TOKEN_REUSED로_이_세션을_무효화한다() {
            ShopUser shopUser = staffShopUserOf(UUID.randomUUID(), shop, "staff@vela.test", Role.STAFF);
            RefreshToken stored = RefreshToken.builder()
                    .shopUser(shopUser).token("reused-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            stored.revoke();
            ReissueRequest request = new ReissueRequest("reused-token");
            when(jwtProvider.validate("reused-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("reused-token")).thenReturn(Optional.of(stored));

            assertThatThrownBy(() -> authService.reissue(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.REFRESH_TOKEN_REUSED);
            verify(refreshTokenRepository).revokeAllByShopUserId(eq(shopUser.getId()), any());
        }

        // AUTH-04-S06
        @Test
        void 만료된_토큰이면_EXPIRED_TOKEN() {
            ShopUser shopUser = staffShopUserOf(UUID.randomUUID(), shop, "staff@vela.test", Role.STAFF);
            RefreshToken stored = RefreshToken.builder()
                    .shopUser(shopUser).token("expired-token").expiresAt(OffsetDateTime.now().minusDays(1)).build();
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
        void 비활성화된_직원이면_INVALID_TOKEN() {
            // 2026-10-24 겸사겸사 고침 — 예전엔 비활성화/삭제된 직원의 리프레시 토큰이 만료
            // 전까지 계속 유효해서, 로그인 당시 role로 계속 재발급받을 수 있는 갭이 있었음
            ShopUser shopUser = staffShopUserOf(UUID.randomUUID(), shop, "staff@vela.test", Role.STAFF);
            shopUser.deactivate();
            RefreshToken stored = RefreshToken.builder()
                    .shopUser(shopUser).token("old-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            ReissueRequest request = new ReissueRequest("old-token");
            when(jwtProvider.validate("old-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("old-token")).thenReturn(Optional.of(stored));

            assertThatThrownBy(() -> authService.reissue(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_TOKEN);
        }

        // AUTH-04-S08
        @Test
        void 삭제된_직원이면_INVALID_TOKEN() {
            ShopUser shopUser = staffShopUserOf(UUID.randomUUID(), shop, "staff@vela.test", Role.STAFF);
            shopUser.delete();
            RefreshToken stored = RefreshToken.builder()
                    .shopUser(shopUser).token("old-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            ReissueRequest request = new ReissueRequest("old-token");
            when(jwtProvider.validate("old-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("old-token")).thenReturn(Optional.of(stored));

            assertThatThrownBy(() -> authService.reissue(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_TOKEN);
        }

        // AUTH-04-S09 (2026-11-22 추가 — 이미 발급된 리프레시 토큰도 매장 비활성화가
        // 적용돼야 함. 로그인 당시엔 멀쩡했다가 그 사이 관리자가 매장을 껐을 수 있어서)
        @Test
        void 매장이_비활성화됐으면_재발급_시점에_SHOP_DEACTIVATED() {
            ShopUser shopUser = staffShopUserOf(UUID.randomUUID(), shop, "staff@vela.test", Role.STAFF);
            shop.deactivate();
            RefreshToken stored = RefreshToken.builder()
                    .shopUser(shopUser).token("old-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            ReissueRequest request = new ReissueRequest("old-token");
            when(jwtProvider.validate("old-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("old-token")).thenReturn(Optional.of(stored));

            assertThatThrownBy(() -> authService.reissue(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.SHOP_DEACTIVATED);
            assertThat(stored.isRevoked()).isFalse();
        }

        // AUTH-04-S10
        @Test
        void OWNER_세션인데_사용자가_비활성화됐으면_재발급_시점에_ACCOUNT_DEACTIVATED() {
            UUID userId = UUID.randomUUID();
            User owner = userOf(userId, "owner@vela.test", Role.OWNER);
            owner.deactivate();
            ShopUser ownerShopUser = ownerShopUserOf(UUID.randomUUID(), shop, owner);
            RefreshToken stored = RefreshToken.builder()
                    .shopUser(ownerShopUser).token("old-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            ReissueRequest request = new ReissueRequest("old-token");
            when(jwtProvider.validate("old-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("old-token")).thenReturn(Optional.of(stored));
            when(userRepository.findById(userId)).thenReturn(Optional.of(owner));

            assertThatThrownBy(() -> authService.reissue(request))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.ACCOUNT_DEACTIVATED);
        }

        // AUTH-04-S11
        @Test
        void SUPER_ADMIN_세션은_자기_매장이_비활성화돼도_재발급된다() {
            // SUPER_ADMIN이 매장 관리 화면에서 자기 소속 더미 매장(Vela Admin)을 실수로
            // 비활성화해도 스스로 잠기지 않게 하는 예외(2026-11-22)
            ShopUser adminShopUser = staffShopUserOf(UUID.randomUUID(), shop, "admin@vela.test", Role.SUPER_ADMIN);
            shop.deactivate();
            RefreshToken stored = RefreshToken.builder()
                    .shopUser(adminShopUser).token("old-token").expiresAt(OffsetDateTime.now().plusDays(7)).build();
            ReissueRequest request = new ReissueRequest("old-token");
            when(jwtProvider.validate("old-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("old-token")).thenReturn(Optional.of(stored));

            ReissueResponse response = authService.reissue(request);

            assertThat(response).isNotNull();
            verify(userRepository, never()).findById(any());
        }
    }

    @Nested
    class VerifyEmail {

        // AUTH-05-S01
        @Test
        void 유효한_토큰이면_인증_처리된다() {
            User user = userOf(UUID.randomUUID(), "pending@vela.test", Role.OWNER);
            ReflectionTestUtils.setField(user, "emailVerified", false);
            ReflectionTestUtils.setField(user, "emailVerificationToken", "valid-token");
            ReflectionTestUtils.setField(user, "emailVerificationExpiresAt", OffsetDateTime.now().plusHours(1));
            when(userRepository.findByEmailVerificationToken("valid-token")).thenReturn(Optional.of(user));

            authService.verifyEmail("valid-token");

            assertThat(user.isEmailVerified()).isTrue();
            assertThat(user.getEmailVerificationToken()).isNull();
        }

        // AUTH-05-S02
        @Test
        void 존재하지_않는_토큰이면_INVALID_VERIFICATION_TOKEN() {
            when(userRepository.findByEmailVerificationToken("unknown")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.verifyEmail("unknown"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_VERIFICATION_TOKEN);
        }

        // AUTH-05-S03
        @Test
        void 만료된_토큰이면_INVALID_VERIFICATION_TOKEN() {
            User user = userOf(UUID.randomUUID(), "pending@vela.test", Role.OWNER);
            ReflectionTestUtils.setField(user, "emailVerified", false);
            ReflectionTestUtils.setField(user, "emailVerificationToken", "expired-token");
            ReflectionTestUtils.setField(user, "emailVerificationExpiresAt", OffsetDateTime.now().minusMinutes(1));
            when(userRepository.findByEmailVerificationToken("expired-token")).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> authService.verifyEmail("expired-token"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_VERIFICATION_TOKEN);
            assertThat(user.isEmailVerified()).isFalse();
        }
    }

    @Nested
    class ResendVerification {

        // AUTH-06-S01
        @Test
        void 미인증_사용자면_새_토큰을_발급하고_메일을_다시_보낸다() {
            User user = userOf(UUID.randomUUID(), "pending@vela.test", Role.OWNER);
            ReflectionTestUtils.setField(user, "emailVerified", false);
            when(userRepository.findByEmail("pending@vela.test")).thenReturn(Optional.of(user));

            authService.resendVerification("pending@vela.test");

            assertThat(user.getEmailVerificationToken()).isNotBlank();
            verify(emailService).sendVerificationEmail(eq("pending@vela.test"), any());
        }

        // AUTH-06-S02
        @Test
        void 이미_인증된_사용자면_조용히_끝난다() {
            User user = userOf(UUID.randomUUID(), "verified@vela.test", Role.OWNER);
            when(userRepository.findByEmail("verified@vela.test")).thenReturn(Optional.of(user));

            authService.resendVerification("verified@vela.test");

            verify(emailService, never()).sendVerificationEmail(any(), any());
        }

        // AUTH-06-S03
        @Test
        void 존재하지_않는_이메일이어도_예외_없이_조용히_끝난다() {
            when(userRepository.findByEmail("none@vela.test")).thenReturn(Optional.empty());

            authService.resendVerification("none@vela.test");

            verify(emailService, never()).sendVerificationEmail(any(), any());
        }

        // AUTH-06-S04
        @Test
        void 방금_보냈으면_쿨다운으로_재발송_안_한다() {
            // 2026-11-09 추가 — 발급시각을 "만료시각 - 유효기간(24시간)"으로 역산해서, 그로부터
            // 60초가 안 지났으면 조용히 무시함(연타 방지). 1분 전에 발급된 것처럼 세팅
            User user = userOf(UUID.randomUUID(), "pending@vela.test", Role.OWNER);
            ReflectionTestUtils.setField(user, "emailVerified", false);
            ReflectionTestUtils.setField(user, "emailVerificationExpiresAt",
                    OffsetDateTime.now().plusHours(24).minusSeconds(10));
            when(userRepository.findByEmail("pending@vela.test")).thenReturn(Optional.of(user));

            authService.resendVerification("pending@vela.test");

            verify(emailService, never()).sendVerificationEmail(any(), any());
        }
    }

    @Nested
    class ForgotPassword {

        // AUTH-07-S01
        @Test
        void 존재하는_이메일이면_재설정_토큰을_발급하고_메일을_보낸다() {
            User user = userOf(UUID.randomUUID(), "owner@vela.test", Role.OWNER);
            when(userRepository.findByEmail("owner@vela.test")).thenReturn(Optional.of(user));

            authService.forgotPassword("owner@vela.test");

            assertThat(user.getPasswordResetToken()).isNotBlank();
            assertThat(user.getPasswordResetExpiresAt()).isAfter(OffsetDateTime.now());
            verify(emailService).sendPasswordResetEmail(eq("owner@vela.test"), any());
        }

        // AUTH-07-S02
        @Test
        void 존재하지_않는_이메일이어도_예외_없이_조용히_끝난다() {
            // 가입 여부를 추측할 수 있는 단서를 주지 않기 위해 존재 유무와 무관하게 항상 같은
            // 결과(예외 없음)를 반환함
            when(userRepository.findByEmail("none@vela.test")).thenReturn(Optional.empty());

            authService.forgotPassword("none@vela.test");

            verify(emailService, never()).sendPasswordResetEmail(any(), any());
        }

        // AUTH-07-S03
        @Test
        void 방금_보냈으면_쿨다운으로_재발송_안_한다() {
            User user = userOf(UUID.randomUUID(), "owner@vela.test", Role.OWNER);
            ReflectionTestUtils.setField(user, "passwordResetExpiresAt", OffsetDateTime.now().plusMinutes(60).minusSeconds(10));
            when(userRepository.findByEmail("owner@vela.test")).thenReturn(Optional.of(user));

            authService.forgotPassword("owner@vela.test");

            verify(emailService, never()).sendPasswordResetEmail(any(), any());
        }

        // AUTH-07-S04
        @Test
        void 쿨다운이_지났으면_다시_보낸다() {
            User user = userOf(UUID.randomUUID(), "owner@vela.test", Role.OWNER);
            ReflectionTestUtils.setField(user, "passwordResetExpiresAt", OffsetDateTime.now().plusMinutes(60).minusSeconds(90));
            when(userRepository.findByEmail("owner@vela.test")).thenReturn(Optional.of(user));

            authService.forgotPassword("owner@vela.test");

            verify(emailService).sendPasswordResetEmail(eq("owner@vela.test"), any());
        }
    }

    @Nested
    class ResetPassword {

        // AUTH-08-S01
        @Test
        void 유효한_토큰이면_비밀번호를_바꾸고_기존_세션을_전부_무효화한다() {
            UUID userId = UUID.randomUUID();
            User user = userOf(userId, "owner@vela.test", Role.OWNER);
            ReflectionTestUtils.setField(user, "passwordResetToken", "valid-reset-token");
            ReflectionTestUtils.setField(user, "passwordResetExpiresAt", OffsetDateTime.now().plusMinutes(30));
            ShopUser ownerShopUser = ownerShopUserOf(UUID.randomUUID(), shop, user);
            when(userRepository.findByPasswordResetToken("valid-reset-token")).thenReturn(Optional.of(user));
            when(passwordEncoder.encode("newPassword1")).thenReturn("encoded-new-password");
            when(shopUserRepository.findByUserId(userId)).thenReturn(Optional.of(ownerShopUser));

            authService.resetPassword("valid-reset-token", "newPassword1");

            assertThat(user.getPassword()).isEqualTo("encoded-new-password");
            assertThat(user.getPasswordResetToken()).isNull();
            verify(refreshTokenRepository).revokeAllByShopUserId(eq(ownerShopUser.getId()), any());
        }

        // AUTH-08-S02
        @Test
        void 존재하지_않는_토큰이면_INVALID_RESET_TOKEN() {
            when(userRepository.findByPasswordResetToken("unknown")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> authService.resetPassword("unknown", "newPassword1"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_RESET_TOKEN);
        }

        // AUTH-08-S03
        @Test
        void 만료된_토큰이면_INVALID_RESET_TOKEN() {
            User user = userOf(UUID.randomUUID(), "owner@vela.test", Role.OWNER);
            ReflectionTestUtils.setField(user, "passwordResetToken", "expired-reset-token");
            ReflectionTestUtils.setField(user, "passwordResetExpiresAt", OffsetDateTime.now().minusMinutes(1));
            when(userRepository.findByPasswordResetToken("expired-reset-token")).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> authService.resetPassword("expired-reset-token", "newPassword1"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_RESET_TOKEN);
        }

        // AUTH-08-S04
        @Test
        void 직원_토큰이면_ShopUser_비밀번호를_바꾸고_세션을_무효화한다() {
            // 2026-11-09 추가 — 사장님(User) 테이블에서 토큰을 못 찾으면 직원(ShopUser) 테이블도
            // 찾아봄(사장님/매니저가 직원 대신 트리거한 재설정 링크). 같은 공개 엔드포인트,
            // 같은 프론트 화면을 공유하는 게 핵심이라 User 조회가 비어있을 때의 폴백 경로를 검증
            ShopUser staffShopUser = staffShopUserOf(UUID.randomUUID(), shop, "staff@vela.test", Role.STAFF);
            ReflectionTestUtils.setField(staffShopUser, "passwordResetToken", "staff-reset-token");
            ReflectionTestUtils.setField(staffShopUser, "passwordResetExpiresAt", OffsetDateTime.now().plusMinutes(30));
            when(userRepository.findByPasswordResetToken("staff-reset-token")).thenReturn(Optional.empty());
            when(shopUserRepository.findByPasswordResetToken("staff-reset-token")).thenReturn(Optional.of(staffShopUser));
            when(passwordEncoder.encode("newPassword1")).thenReturn("encoded-new-password");

            authService.resetPassword("staff-reset-token", "newPassword1");

            assertThat(staffShopUser.getPassword()).isEqualTo("encoded-new-password");
            assertThat(staffShopUser.getPasswordResetToken()).isNull();
            verify(refreshTokenRepository).revokeAllByShopUserId(eq(staffShopUser.getId()), any());
        }

        // AUTH-08-S05
        @Test
        void 직원_토큰이_만료됐으면_INVALID_RESET_TOKEN() {
            ShopUser staffShopUser = staffShopUserOf(UUID.randomUUID(), shop, "staff@vela.test", Role.STAFF);
            ReflectionTestUtils.setField(staffShopUser, "passwordResetToken", "expired-staff-token");
            ReflectionTestUtils.setField(staffShopUser, "passwordResetExpiresAt", OffsetDateTime.now().minusMinutes(1));
            when(userRepository.findByPasswordResetToken("expired-staff-token")).thenReturn(Optional.empty());
            when(shopUserRepository.findByPasswordResetToken("expired-staff-token")).thenReturn(Optional.of(staffShopUser));

            assertThatThrownBy(() -> authService.resetPassword("expired-staff-token", "newPassword1"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_RESET_TOKEN);
        }
    }
}
