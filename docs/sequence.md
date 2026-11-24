# 시퀀스 다이어그램

`docs/api-spec.md`에 정리된 엔드포인트 중 핵심 흐름(분기가 있거나 여러 컴포넌트를 거치는 것)을
[Mermaid](https://mermaid.js.org/) 시퀀스 다이어그램으로 그립니다. GitHub가 \`\`\`mermaid 코드
블록을 그대로 렌더링하므로 별도 뷰어 없이 저장소에서 바로 보입니다.

`docs/api-spec.md` 12장 목록의 엔드포인트를 전부 다룹니다(2026-10-23, Auth부터 시작해서 전체
도메인으로 확장). 단순 CRUD는 다른 엔드포인트와 한 다이어그램에 묶어서 짧게, 역할 분기·멀티샵
해석·토큰 로테이션·결제 워터풀 분배처럼 그림으로 보는 게 글보다 이해가 빠른 흐름은 "주목할 점"
설명을 덧붙여 자세히 그립니다. 다이어그램은 실제 `*Service` 코드를 그대로 옮긴 것이고(코드
읽고 역산한 것이라 혹시 코드가 먼저 바뀌면 다이어그램이 뒤따라가지 못할 수 있음 — 신뢰 전에
실제 코드와 한 번 대조해보는 걸 추천), 각 흐름을 검증하는 테스트는 `docs/test-scenarios.md`를
참고하세요.

각 헤더 끝의 \`AUTH-03\` 같은 코드는 **식별 ID**입니다(2026-10-24 도입) — `docs/api-spec.md`
12장의 같은 엔드포인트 줄, `docs/test-scenarios.md`의 같은 코드가 붙은 섹션, 그리고 실제 테스트
코드의 `{ID}-S##`/`{ID}-C##` 주석과 전부 연결됩니다. 자세한 규칙은 `docs/api-spec.md` 맨 위
설명 참고.

**개인 검증 표시**(2026-10-24 도입): 사용자가 다이어그램을 직접 코드와 대조해서 "맞다"고
확인한 헤더 끝에는 ✅를 붙입니다(`docs/test-scenarios.md`의 체크박스와 같은 목적 — 작성 여부와
무관하게, 직접 검증했는지만 추적). 다음에 어디서부터 이어보면 되는지는 이 문서를 위에서부터
훑어 처음 나오는 ✅ 없는 헤더를 찾으면 됩니다.

---

## 1. Auth

> **2026-10-25 전면 재작성** — `User`/`ShopUser` 완전 분리(AWS IAM "루트 계정/하위 사용자" 모델).
> 직원(MANAGER/STAFF)은 더 이상 `User`를 거치지 않고 `ShopUser` 자신의 email/password로 완전히
> 독립된 매장별 계정이 됨. 아래 다이어그램 전부 새로 그림, ✅ 표시도 전부 리셋.

### `POST /auth/signup` `AUTH-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AuthController
    participant S as AuthService
    participant UserRepo as UserRepository
    participant ShopRepo as ShopRepository
    participant ShopUserRepo as ShopUserRepository
    participant PlanRepo as PlanRepository
    participant SubRepo as ShopSubscriptionRepository
    participant Email as EmailService

    C->>Ctrl: POST /auth/signup {email, password, name, phone, shopName}
    Ctrl->>S: signup(request)
    S->>UserRepo: existsByEmail(email)
    alt 이미 존재하는 이메일
        UserRepo-->>S: true
        S-->>Ctrl: EMAIL_DUPLICATED (409)
        Ctrl-->>C: 409
    else 신규 이메일
        UserRepo-->>S: false
        S->>S: User.builder()<br/>role=OWNER, 비밀번호 암호화
        S->>S: issueEmailVerificationToken(token, now+24h)
        S->>UserRepo: save(user)
        loop 중복 안 날 때까지
            S->>ShopRepo: existsBySlug(랜덤 slug)
        end
        S->>ShopRepo: save(shop)
        S->>ShopUserRepo: save(ownerShopUser)<br/>role=OWNER, email/name/phone은 user를 그대로 미러링
        S->>PlanRepo: findByIsDefaultTrue()
        alt 기본 플랜 있음
            PlanRepo-->>S: defaultPlan
            S->>S: shop.assignPlan(defaultPlan)
        else 기본 플랜 없음
            Note over S: defaultPlan = null
        end
        S->>SubRepo: save(ShopSubscription)<br/>status = 기본 플랜 있으면 ACTIVE, 없으면 TRIALING
        S->>Email: sendVerificationEmail(email, verifyUrl)
        S-->>Ctrl: SignupResponse(토큰 없음)
        Ctrl-->>C: 201
    end
```

**주목할 점**: 가입 = 매장 1개 + 그 매장의 OWNER용 `ShopUser` 1개 + `ShopSubscription` 1개가 한
트랜잭션에서 같이 만들어짐 — 가입 시점부터 "구독 관리" 화면에 모든 매장이 빠짐없이 나타남
(2026-11-24). 관리자가 플랜 관리에서 `is_default`로 지정해둔 플랜이 있으면 그 플랜을 즉시
배정하고 상태를 `ACTIVE`로, 없으면 플랜 없이 `TRIALING`으로 시작함. 플랜 배정 자체는
`ShopPlanAssignmentService`를 거치지 않고 `shop.assignPlan()`을 직접 호출함 — 가입 시점엔
기존 직원이 하나도 없어 "정원 초과 캐스케이드"(11-1장 참고)가 의미 없기 때문.
`ownerShopUser`의 email/name/phone은 `user`를 그대로 **미러링한 표시 전용 사본** —
`listBookableStaff()`/감사이력 표시(`createdByName` 등)가 OWNER/직원 구분 없이 항상 `ShopUser`
필드만 읽으면 되게 하기 위함(로그인은 여전히 `User`로). 이메일 인증 전엔 로그인 자체를 막기로
해서(2026-11-09) 가입 시점엔 JWT를 발급하지 않고, 인증 메일만 보낸 뒤 "인증 메일을 보냈어요"
응답만 돌려줌.

### `GET /auth/check-email` `AUTH-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AuthController
    participant S as AuthService
    participant UserRepo as UserRepository

    C->>Ctrl: GET /auth/check-email?email=...
    Ctrl->>S: checkEmail(email)
    S->>UserRepo: existsByEmail(email)
    UserRepo-->>S: boolean
    S-->>Ctrl: CheckEmailResponse(exists)
    Ctrl-->>C: 200
```

**주목할 점**: `signup()`과 완전히 같은 기준(`existsByEmail`)으로 다시 단순해짐(2026-10-25) —
`users`/`shop_users`가 완전히 분리된 네임스페이스가 되면서, "다른 매장 직원으로만 있으면
통과시켜야 한다" 같은 교차 판단이 더 이상 필요 없어짐. 직원 등록 화면(`AddStaffModal.tsx`)은
여전히 기준이 달라서(`STAFF-06`, "이 매장에 이미 있는가") 별개로 유지.

### `POST /auth/login` `AUTH-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AuthController
    participant S as AuthService
    participant UserRepo as UserRepository
    participant ShopRepo as ShopRepository
    participant ShopUserRepo as ShopUserRepository
    participant Jwt as JwtProvider
    participant RTRepo as RefreshTokenRepository

    C->>Ctrl: POST /auth/login {email, password, asStaff, shopSlug?}
    Ctrl->>S: login(request)
    alt asStaff == false (사장님 탭) — loginAsOwner
        S->>UserRepo: findByEmail(email)
        alt 이메일 없음
            UserRepo-->>S: empty
            S-->>C: LOGIN_FAILED (401)
        else 이메일 있음
            UserRepo-->>S: user
            S->>S: passwordEncoder.matches(password, user.password)
            alt 비밀번호 불일치
                S-->>C: LOGIN_FAILED (401)
            else 인증 성공
                alt user.role == SUPER_ADMIN
                    Note over S: SUPER_ADMIN은 이 탭으로 로그인 불가(2026-11-22)<br/>OTP 필수인 /admin/auth/login만 유일한 진입점
                    S-->>C: LOGIN_FAILED (401)
                else
                    alt !user.isActive
                        Note over S: SUPER_ADMIN이 매장/사용자 관리에서<br/>비활성화한 계정(2026-11-22)
                        S-->>C: ACCOUNT_DEACTIVATED (403)
                    else
                        S->>ShopRepo: findByOwnerId(user.id)
                        alt 소유 매장 없음
                            ShopRepo-->>S: empty
                            S-->>C: LOGIN_FAILED (401)
                        else
                            ShopRepo-->>S: shop
                            alt !shop.isActive
                                Note over S: SUPER_ADMIN이 매장 관리에서 비활성화한 매장(2026-11-22)
                                S-->>C: SHOP_DEACTIVATED (403)
                            else
                                S->>ShopUserRepo: findByUserIdAndShopId(user.id, shop.id)
                                ShopUserRepo-->>S: shopUser
                                Note over S,ShopUserRepo: 본인 ShopUser(=signup() 때 같이 만들어진 행)를 찾음
                                S->>S: effectiveRole = OWNER, userId 클레임 채움
                            end
                        end
                    end
                end
            end
        end
    else asStaff == true (직원 탭) — loginAsStaff
        alt shopSlug 비어있음
            S-->>C: INVALID_INPUT (400, "매장 코드를 입력해주세요.")
        else shopSlug 있음
            S->>ShopRepo: findBySlug(shopSlug)
            alt 매장코드 존재 안 함
                ShopRepo-->>S: empty
                S-->>C: LOGIN_FAILED (401)
            else
                ShopRepo-->>S: shop
                alt !shop.isActive
                    Note over S: SUPER_ADMIN이 매장 관리에서 비활성화한 매장(2026-11-22)<br/>비밀번호 확인보다 먼저 막음 — 매장 slug는 이미 URL에 공개돼 있어 정보누출 위험 없음
                    S-->>C: SHOP_DEACTIVATED (403)
                else
                    S->>ShopUserRepo: findByShopIdAndEmail(shop.id, email)
                    Note over S,UserRepo: User는 한 번도 안 거침(여기선 UserRepo 호출 자체가 없음) —<br/>ShopUser 자신의 email/password로 직접 인증(2026-10-25)
                    alt 이 매장에 그 이메일 없음
                        ShopUserRepo-->>S: empty
                        S-->>C: LOGIN_FAILED (401)
                    else
                        ShopUserRepo-->>S: shopUser
                        S->>S: passwordEncoder.matches(password, shopUser.password)
                        alt 비밀번호 불일치 또는 비활성
                            S-->>C: LOGIN_FAILED (401)
                        else
                            S->>S: effectiveRole = shopUser.role, userId = null
                        end
                    end
                end
            end
        end
    end
    S->>Jwt: createAccessToken(shopUser.id, shop.id, effectiveRole, userId)
    S->>Jwt: createRefreshToken(shopUser.id)
    S->>RTRepo: save(refreshToken)<br/>shopUser = shopUser
    S-->>Ctrl: LoginResponse(shopUserId, userId, role=effectiveRole, shopId, ...)
    Ctrl-->>C: 200
```

**주목할 점**: 사장님 탭과 직원 탭이 **완전히 분리된 두 경로**(2026-10-25) — 사장님은 `User`로
인증하고 본인의 `ShopUser`를 찾아서 토큰을 발급하고, 직원은 `User`를 아예 거치지 않고
`ShopUser` 자신의 email/password로 직접 인증함. 예전엔 한 `User`를 여러 매장이 공유해서 "전역
role과 매장 role이 다를 수 있다"는 혼동이 반복됐는데(다른 매장 OWNER가 내 매장 직원이기도 한
경우 등), 이제 애초에 공유되는 `User`가 없어서 그 혼동 자체가 구조적으로 불가능함. JWT 주체는
항상 `shopUser.id`, `userId` 클레임은 사장님 세션에서만 채워짐. 실패 사유(이메일 없음/비밀번호
틀림/매장코드 없음/소속 아님/비활성)는 전부 LOGIN_FAILED 하나로 뭉뚱그려 응답 — 공격자가 "이메일은
맞고 비밀번호만 틀렸다" 같은 걸 못 알아내게 하기 위함.

**매장/계정 비활성화 로그인 차단(2026-11-22 추가)**: SUPER_ADMIN이 `/admin/shops`·`/admin/users`
화면에서 매장이나 계정을 비활성화하면, 그 로그인 시도는 (LOGIN_FAILED와는 별개로) 명확한
`ACCOUNT_DEACTIVATED`/`SHOP_DEACTIVATED`(403)로 거부됨 — 보안상 숨길 이유가 없는 사유라
뭉뚱그리지 않음. `loginAsOwner`는 비밀번호 확인 **다음**에 계정→매장 순으로 체크하고,
`loginAsStaff`는 매장 slug가 이미 URL에 공개돼 있어 정보누출 위험이 없으므로 비밀번호 확인
**전**에 매장 비활성화를 먼저 체크함(직원 개인의 `ShopUser.isActive` 비활성화는 여전히 기존처럼
`LOGIN_FAILED`로 뭉뚱그림 — 직원 계정 하나하나의 활성 여부까지 새나가면 안 되므로). 같은 커밋에서
SUPER_ADMIN 전용 분기(`user.role == SUPER_ADMIN`이면 이 탭 자체를 거부)도 추가 — OTP 2차 인증이
필수인 `/admin/auth/login`(§12)만이 SUPER_ADMIN의 유일한 로그인 경로가 되게 함.

**`asStaff` 필드가 따로 필요한 이유(2026-10-25 추가)**: 예전엔 `shopSlug`가 비어있는지만 보고
사장님/직원을 구분했는데, 이러면 "직원 탭인데 매장 코드를 깜빡 안 적은 요청"이 프론트 검증을
우회하면(직접 API 호출 등) 그냥 사장님 로그인으로 새버리는 구멍이 있었음 — 백엔드가 "어느 탭에서
온 요청인지"를 판단할 자체 수단이 없었던 것. 그래서 프론트가 `asStaff`를 명시적으로 보내게 하고,
그 값이 없으면(`@NotNull`) 요청 자체를 400으로 거부함. `asStaff == true`인데 `shopSlug`가 비어있는
경우는 더 이상 "사장님 로그인으로 흘러가는" 게 아니라 명시적으로 `INVALID_INPUT`(400)으로 막힘.

### `POST /auth/reissue` `AUTH-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AuthController
    participant S as AuthService
    participant Jwt as JwtProvider
    participant RTRepo as RefreshTokenRepository

    C->>Ctrl: POST /auth/reissue {refreshToken}
    Ctrl->>S: reissue(request)
    S->>Jwt: validate(refreshToken)
    alt 토큰 서명/형식 무효
        Jwt-->>S: false
        S-->>C: INVALID_TOKEN (401)
    else 유효
        Jwt-->>S: true
        S->>RTRepo: findByToken(refreshToken)
        alt DB에 없음
            RTRepo-->>S: empty
            S-->>C: INVALID_TOKEN (401)
        else 있음
            RTRepo-->>S: stored
            alt stored.isRevoked == true
                Note over S,RTRepo: 이미 로테이션되어 폐기된 토큰의 재사용 시도<br/>→ 탈취 의심
                S->>RTRepo: revokeAllByShopUserId(stored.shopUser.id)
                Note over S: @Transactional(noRollbackFor=BusinessException)<br/>라 이 revoke는 아래 예외로 롤백되지 않음
                S-->>C: REFRESH_TOKEN_REUSED (401)
            else stored.isExpired == true
                S-->>C: EXPIRED_TOKEN (401)
            else 정상
                S->>S: shopUser = stored.getShopUser()<br/>(JPA 지연 로딩 — DB에서 다시 읽힘)
                alt shopUser.isDeleted 또는 !isActive
                    S-->>C: INVALID_TOKEN (401)
                    Note over S: 2026-10-25 추가 — 예전엔 비활성/삭제된 직원의<br/>리프레시 토큰이 만료 전까지 계속 유효하던 갭이 있었음
                else
                    S->>S: userId = shopUser.user?.id (OWNER면 값, 직원이면 null)<br/>shop = shopUser.shop
                    alt shopUser.role == SUPER_ADMIN
                        Note over S: SUPER_ADMIN은 자기 소속 더미 매장(Vela Admin)을<br/>실수로 비활성화해도 스스로 안 잠기도록 아래 두 체크를 건너뜀(2026-11-22)
                        S->>S: stored.revoke()
                        S->>Jwt: createAccessToken(shopUser.id, shop.id, shopUser.role, userId)
                        S->>Jwt: createRefreshToken(shopUser.id)
                        S->>RTRepo: save(newRefreshToken)<br/>shopUser = shopUser
                        S-->>Ctrl: ReissueResponse(newAccessToken, newRefreshToken)
                        Ctrl-->>C: 200
                    else
                        alt !shop.isActive
                            Note over S: 이미 발급된 리프레시 토큰에도<br/>매장 비활성화가 적용됨(2026-11-22)
                            S-->>C: SHOP_DEACTIVATED (403)
                        else
                            alt userId != null and !user.isActive
                                S->>S: userRepository.findById(userId)
                                Note over S: OWNER 세션에서만 체크(직원은 userId가 null) —<br/>계정 비활성화도 이미 발급된 토큰에 적용됨(2026-11-22)
                                S-->>C: ACCOUNT_DEACTIVATED (403)
                            else
                                S->>S: stored.revoke()
                                S->>Jwt: createAccessToken(shopUser.id, shop.id, shopUser.role, userId)
                                S->>Jwt: createRefreshToken(shopUser.id)
                                S->>RTRepo: save(newRefreshToken)<br/>shopUser = shopUser
                                S-->>Ctrl: ReissueResponse(newAccessToken, newRefreshToken)
                                Ctrl-->>C: 200
                            end
                        end
                    end
                end
            end
        end
    end
```

**주목할 점**: 리프레시 토큰은 쓸 때마다 **로테이션**됨. 이미 폐기된 토큰이 다시 들어오면
"탈취됐을 가능성"으로 보고 **이 로그인 세션**(`shopUserId` 기준)의 모든 리프레시 토큰을
무효화함 — `revokeAllByShopUserId`라서, 같은 사람이 다른 매장에 가진 다른 세션은 안 건드림
(2026-10-25, 예전 `revokeAllByUserId`는 그 사람의 **모든 매장** 세션을 한꺼번에 날렸음). role은
`stored.getShopUser()`를 다시 불러와서(JPA 지연 로딩, 캐시 안 믿음) 그 값을 그대로 씀 — 예전엔
"전역 role과 매장 role이 다를 수 있다"는 이유로 `shopUserRepository.findByUserIdAndShopId`를
또 호출해서 재조회했는데, 이제 재조회할 "두 번째 신원" 자체가 없어져서 그 호출이 통째로
사라짐(권한 상승 버그 클래스가 구조적으로 불가능해짐).

**매장/계정 비활성화가 이미 발급된 토큰에도 적용됨(2026-11-22 추가)**: 로그인 시점 체크(`AUTH-03`)
와 똑같은 두 체크(`SHOP_DEACTIVATED`/`ACCOUNT_DEACTIVATED`)를 재발급 시점에도 추가 — 안 그러면
SUPER_ADMIN이 방금 비활성화한 직원/매장이 액세스 토큰 만료 전까지는 리프레시로 계속 새 토큰을
받아 로그인 상태를 유지할 수 있는 갭이 있었음. 단, `shopUser.role == SUPER_ADMIN`이면 이 두 체크를
통째로 건너뜀 — SUPER_ADMIN 전용 더미 매장(Vela Admin)을 실수로 비활성화해도 본인이 스스로
잠기지 않게 하기 위한 예외.

### `POST /auth/logout` `AUTH-05` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Filter as JwtAuthenticationFilter
    participant Ctrl as AuthController
    participant S as AuthService
    participant RTRepo as RefreshTokenRepository

    C->>Filter: POST /auth/logout<br/>Authorization: Bearer {accessToken}
    Filter->>Filter: accessToken 파싱 → shopUserId/shopId/role/userId 추출
    Filter->>Filter: SecurityContext에 CustomUserDetails 세팅
    Filter->>Ctrl: (인증된 요청으로 전달)
    Note over Ctrl: @PreAuthorize("hasRole('OWNER') or<br/>hasRole('MANAGER') or hasRole('STAFF')")
    Ctrl->>S: logout(principal.shopUserId)
    S->>RTRepo: revokeAllByShopUserId(shopUserId)
    Note over S,RTRepo: 재사용 탐지(reissue)와 같은 메서드 재사용 —<br/>"이 로그인 세션을 못 쓰게 만든다"는 동작이 동일
    S-->>Ctrl: void
    Ctrl-->>C: 204 No Content
```

**주목할 점**: `/auth/login`·`/auth/reissue`와 달리 `/auth/logout`은 인증이 필요한 엔드포인트라
`JwtAuthenticationFilter`가 먼저 access token을 검사하고 principal을 만들어야 컨트롤러까지
도달함. 로그아웃도 `revokeAllByShopUserId`를 재사용 — **이 로그인 세션**만 무효화되고(2026-10-25),
같은 사람의 다른 매장 세션은 영향받지 않음.

> 아래부터는 매 요청이 `JwtAuthenticationFilter`를 거쳐 인증된다는 전제라, 다이어그램에서
> 필터 단계는 생략하고 컨트롤러부터 시작합니다(로그아웃 예시에서 이미 보여줬으므로 반복 안 함).

---

## 1-1. User (내 정보)

> **2026-10-25**: 이 장 전체(`USER-01`~`USER-06`)가 **OWNER 전용**으로 좁혀짐 — 직원(MANAGER/
> STAFF)은 더 이상 `User`가 없어서(`User`/`ShopUser` 완전 분리) `/users/me`를 쓸 수 없고,
> 대신 `/staff/me`(5장 `STAFF-07`~`STAFF-09`)를 씀. `PATCH /users/me`는 추가로 `ShopUser`
> 표시용 사본(OWNER 본인 행의 email/name/phone)도 같이 동기화하도록 바뀜(아래 참고).

### `GET /users/me` `USER-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as UserController
    participant S as UserService
    participant Repo as UserRepository
    participant S3Url as S3PhotoUrlService

    C->>Ctrl: GET /users/me
    Ctrl->>S: getMe(userId)
    S->>Repo: findById(userId)
    Repo-->>S: user (없으면 USER_NOT_FOUND)
    opt user.profileImageKey != null
        S->>S3Url: presignGetUrl(key)
    end
    S-->>Ctrl: UserMeResponse
    Ctrl-->>C: 200
```

### `PATCH /users/me` `USER-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as UserController
    participant S as UserService
    participant Repo as UserRepository

    participant ShopUserRepo as ShopUserRepository

    C->>Ctrl: PATCH /users/me {name, phone}
    Ctrl->>S: updateMe(userId, request)
    S->>Repo: findById(userId)
    Repo-->>S: user (없으면 USER_NOT_FOUND)
    S->>S: user.changeName(name)<br/>user.updatePhone(phone)
    S->>ShopUserRepo: findByUserId(userId)
    ShopUserRepo-->>S: shopUser 또는 empty
    opt 본인 ShopUser 행 있음
        S->>S: shopUser.changeName(name)<br/>shopUser.updatePhone(phone)
        Note over S,ShopUserRepo: 2026-10-25 추가 — 안 하면 listBookableStaff()/감사이력<br/>표시가 User를 바꿔도 옛날 이름으로 남음(ShopUser가<br/>표시용 사본을 따로 들고 있어서)
    end
    S-->>Ctrl: UserMeResponse
    Ctrl-->>C: 200
```

### `PATCH /users/me/password` `USER-03` ✅

> **변경(2026-11-02)**: 비밀번호 변경 성공 시 이 계정(ShopUser 미러 사본 기준)의 모든 refresh
> token을 무효화하도록 추가 — `logout()`/`reissue()` 재사용 탐지 때와 같은
> `revokeAllByShopUserId` 재사용. 탈취된 세션이 있었다면 비밀번호를 바꾸는 순간 같이 끊김(본인도
> 재로그인 필요 — 프론트가 이 호출 성공 후 `signOut()`으로 이어서 처리, `docs/test-scenarios.md`
> `USER-03-S01` 참고).

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as UserController
    participant S as UserService
    participant Repo as UserRepository
    participant Enc as PasswordEncoder
    participant SU as ShopUserRepository
    participant RT as RefreshTokenRepository

    C->>Ctrl: PATCH /users/me/password {currentPassword, newPassword}
    Ctrl->>S: changePassword(userId, request)
    S->>Repo: findById(userId)
    Repo-->>S: user (없으면 USER_NOT_FOUND)
    S->>Enc: matches(currentPassword, user.password)
    alt 불일치
        Enc-->>S: false
        S-->>C: INVALID_CURRENT_PASSWORD (400)
    else 일치
        Enc-->>S: true
        S->>Enc: encode(newPassword)
        S->>S: user.changePassword(encoded)
        S->>SU: findByUserId(userId)
        SU-->>S: OWNER 본인 ShopUser 미러 사본(없으면 스킵)
        S->>RT: revokeAllByShopUserId(shopUserId, now)
        S-->>Ctrl: void
        Ctrl-->>C: 200
    end
```

### `GET /users/me/avatar-presets` `USER-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as UserController
    participant S as UserService
    participant S3 as S3Client
    participant S3Url as S3PhotoUrlService

    C->>Ctrl: GET /users/me/avatar-presets
    Ctrl->>S: listAvatarPresets()
    S->>S3: listObjectsV2(prefix="profile-image/default/")
    S3-->>S: 객체 목록
    S->>S: 접두사 자체(폴더 placeholder) 제외 + 이름순 정렬
    loop 각 객체
        S->>S3Url: presignGetUrl(key)
    end
    S-->>Ctrl: List<AvatarPresetResponse>
    Ctrl-->>C: 200
```

### `PATCH /users/me/avatar` & `POST /users/me/avatar` `USER-05` ✅ `USER-06` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as UserController
    participant S as UserService
    participant Repo as UserRepository
    participant S3 as S3Client

    alt PATCH /users/me/avatar (기본 제공 이미지 선택)
        C->>Ctrl: {key}
        Ctrl->>S: selectAvatarPreset(userId, key)
        alt key가 "profile-image/default/"로 안 시작함
            S-->>C: INVALID_INPUT (400)
        else
            S->>Repo: findById(userId)
            Repo-->>S: user (없으면 USER_NOT_FOUND)
            S->>S: deleteOldCustomAvatar(user)
            Note over S,S3: 직접 업로드했던 이전 사진(profile-image/{userId}/...)만 지움 —<br/>기본 제공 이미지는 다른 유저도 같이 참조하는 공유 자산이라 절대 안 지움
            opt 이전 키가 내 커스텀 업로드였음
                S->>S3: deleteObject(oldKey)
            end
            S->>S: user.changeProfileImage(key)
            S-->>Ctrl: UserMeResponse
            Ctrl-->>C: 200
        end
    else POST /users/me/avatar (직접 업로드, multipart)
        C->>Ctrl: file
        Ctrl->>S: uploadAvatar(userId, file)
        alt contentType이 jpg/png/webp가 아님
            S-->>C: INVALID_INPUT (400)
        else
            S->>Repo: findById(userId)
            Repo-->>S: user (없으면 USER_NOT_FOUND)
            S->>S: deleteOldCustomAvatar(user) (위와 동일 가드)
            opt 이전 키가 내 커스텀 업로드였음
                S->>S3: deleteObject(oldKey)
            end
            S->>S3: putObject(새 s3Key, 파일 바이트)
            S->>S: user.changeProfileImage(새 key)
            S-->>Ctrl: UserMeResponse
            Ctrl-->>C: 200
        end
    end
```

**주목할 점**: 두 경로(기본 이미지 선택 / 직접 업로드)가 **같은 "이전 커스텀 사진 정리" 규칙**을
공유함 — `deleteOldCustomAvatar`가 이전 키가 `profile-image/{userId}/`로 시작하는 내 업로드본일
때만 S3에서 지우고, 기본 제공 이미지(`profile-image/default/...`)는 다른 유저도 쓰는 공유
자산이라 건드리지 않음.

---

## 2. Shop (매장 설정)

### `GET /shop/settings` `SHOP-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ShopController
    participant S as ShopService
    participant Repo as ShopRepository

    C->>Ctrl: GET /shop/settings
    Ctrl->>S: getSettings(shopId)
    S->>Repo: findById(shopId)
    Repo-->>S: shop (없으면 SHOP_NOT_FOUND)
    opt businessDocumentKey 있음
        S->>S: presignGetUrl + 확장자로 pdf/image 타입 판별
    end
    alt shop.plan != null
        S->>S: planName = plan.name,<br/>maxStaff/maxPhotoPerSession = plan의 값(개별 null 가능)
    else 플랜 없음
        S->>S: planName = null, 두 한도 모두 null(무제한)
    end
    S-->>Ctrl: ShopSettingsResponse
    Ctrl-->>C: 200
```

**주목할 점**: `planName`/`maxStaff`/`maxPhotoPerSession`은 2026-11-24 신규 — OWNER/MANAGER/STAFF가
자기 매장의 플랜 한도를 알 수 있는 유일한 경로(그전엔 SUPER_ADMIN 관리자 화면에서만 보였음).
`maxStaff`/`maxPhotoPerSession`이 null인 두 경우(① 플랜 자체가 없음 ② 플랜은 있는데 그 필드만
null)를 구분해야 해서 `planName`의 존재 여부를 먼저 확인함 — 프론트(`StaffPage.tsx`/
`TreatmentHistoryModal.tsx`/`BookingPhotosModal.tsx`)도 이 순서 그대로 `!settings.plan_name`을
먼저 체크한 뒤에만 한도 숫자를 사용.

### `PATCH /shop/settings` (OWNER) / `PATCH /shop/settings/business` (OWNER) `SHOP-02` ✅ `SHOP-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ShopController
    participant S as ShopService
    participant Repo as ShopRepository

    alt PATCH /shop/settings
        C->>Ctrl: {name, phone, address}
        Ctrl->>S: updateInfo(shopId, request)
        S->>Repo: findById(shopId)
        Repo-->>S: shop (없으면 SHOP_NOT_FOUND)
        S->>S: shop.updateInfo(name, phone, address)
    else PATCH /shop/settings/business
        C->>Ctrl: {businessRegistrationNumber, businessOwnerName, businessAddress}
        Ctrl->>S: updateBusinessInfo(shopId, request)
        S->>Repo: findById(shopId)
        Repo-->>S: shop (없으면 SHOP_NOT_FOUND)
        S->>S: shop.updateBusinessInfo(...)
    end
    S-->>Ctrl: ShopSettingsResponse
    Ctrl-->>C: 200
```

### `POST /shop/settings/business-document` (OWNER, multipart) / `DELETE /shop/settings/business-document` (OWNER) `SHOP-04` ✅ `SHOP-05` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ShopController
    participant S as ShopService
    participant Repo as ShopRepository
    participant S3 as S3Client

    alt POST (업로드)
        C->>Ctrl: file (사업자등록증)
        Ctrl->>S: uploadBusinessDocument(shopId, file)
        alt contentType이 jpg/png/pdf가 아님
            S-->>C: INVALID_INPUT (400)
        else
            S->>Repo: findById(shopId)
            Repo-->>S: shop (없으면 SHOP_NOT_FOUND)
            opt 기존 문서 있음
                S->>S3: deleteObject(기존 key)
            end
            S->>S3: putObject(새 s3Key, 파일 바이트)
            S->>S: shop.updateBusinessDocument(새 key)
        end
    else DELETE (삭제)
        C->>Ctrl: (바디 없음)
        Ctrl->>S: deleteBusinessDocument(shopId)
        S->>Repo: findById(shopId)
        Repo-->>S: shop (없으면 SHOP_NOT_FOUND)
        opt 기존 문서 있음
            S->>S3: deleteObject(기존 key)
        end
        S->>S: shop.updateBusinessDocument(null)
    end
    S-->>Ctrl: ShopSettingsResponse
    Ctrl-->>C: 200
```

---

## 3. Service

### `GET /services` (all) `SVC-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ServiceController
    participant S as ServiceService
    participant Repo as ServiceRepository

    C->>Ctrl: GET /services
    Ctrl->>S: listServices(shopId)
    S->>Repo: findByShopIdAndIsDeletedFalse(shopId)
    S-->>Ctrl: List<ServiceResponse>
    Ctrl-->>C: 200
```

### `POST /services` (OWNER, MANAGER) `SVC-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ServiceController
    participant S as ServiceService
    participant ShopRepo as ShopRepository
    participant ShopUserRepo as ShopUserRepository
    participant Repo as ServiceRepository

    C->>Ctrl: POST /services {name, price, durationMinutes}
    Ctrl->>S: createService(shopId, request, actorShopUserId)
    S->>ShopRepo: findById(shopId)
    ShopRepo-->>S: shop (없으면 SHOP_NOT_FOUND)
    S->>ShopUserRepo: findById(actorShopUserId)
    ShopUserRepo-->>S: actor 또는 null
    Note over S,ShopUserRepo: 없으면 null로 두고 진행(createdBy 기록용이라 필수 아님)
    S->>Repo: save(Service.builder()...)
    S-->>Ctrl: ServiceResponse
    Ctrl-->>C: 201
```

### `PATCH /services/{id}` (OWNER, MANAGER) `SVC-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ServiceController
    participant S as ServiceService
    participant Repo as ServiceRepository
    participant ShopUserRepo as ShopUserRepository
    participant MembershipPlanRepo as MembershipPlanRepository
    participant SubPlanItemRepo as SubscriptionPlanItemRepository

    C->>Ctrl: PATCH /services/{id} {name, price, durationMinutes, isActive}
    Ctrl->>S: updateService(shopId, serviceId, request, actorShopUserId)
    S->>Repo: findById(serviceId)
    Repo-->>S: service (없으면/삭제됨/다른매장 SERVICE_NOT_FOUND)
    alt 없음 OR 이미 삭제됨 OR 다른 매장 소속
        S-->>C: SERVICE_NOT_FOUND (404)
    else
        S->>ShopUserRepo: findById(actorShopUserId)
        ShopUserRepo-->>S: actor 또는 null
        S->>S: service.update(name, price, duration, isActive, actor)
        alt 활성 -> 비활성으로 전환됨 (변경 2026-11-04 / 2026-11-06)
            S->>MembershipPlanRepo: findByServiceIdAndIsActiveTrue(serviceId)
            MembershipPlanRepo-->>S: 연결된 활성 COUNT 회원권 상품들
            S->>S: 각 plan.deactivateDueToServiceChange(actor)
            S->>SubPlanItemRepo: findByServiceIdAndSubscriptionPlan_IsActiveTrue(serviceId)
            SubPlanItemRepo-->>S: 이 서비스를 구성 항목으로 포함한 활성 구독 상품의 항목들
            Note over S: 항목의 subscriptionPlan을 id로 중복 제거(같은 상품에 항목이 여러 개 걸려도 한 번만)
            S->>S: 각 distinct plan.deactivateDueToServiceChange(actor)
        end
        S-->>Ctrl: ServiceResponse
        Ctrl-->>C: 200
    end
```

### `DELETE /services/{id}` (OWNER, MANAGER) `SVC-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ServiceController
    participant S as ServiceService
    participant Repo as ServiceRepository

    C->>Ctrl: DELETE /services/{id}
    Ctrl->>S: deleteService(shopId, serviceId)
    S->>Repo: findById(serviceId)
    Repo-->>S: service (없으면/삭제됨/다른매장 SERVICE_NOT_FOUND)
    alt 없음 OR 이미 삭제됨 OR 다른 매장 소속
        S-->>C: SERVICE_NOT_FOUND (404)
    else 찾음
        alt service.isActive == true
            S-->>C: SERVICE_STILL_ACTIVE (409)
        else 비활성 상태
            S->>S: service.delete() (소프트 삭제)
            S-->>Ctrl: void
            Ctrl-->>C: 204
        end
    end
```

**주목할 점**: 하드 삭제 없음 — `isDeleted` 플래그만 세우는 소프트 삭제고, **비활성화(isActive=false)
상태여야만 삭제 가능**. 예약 생성 시점에 `service_id`를 FK로 참조하므로, 아직 쓰이고 있을지 모르는
"활성" 서비스를 그냥 지워버리면 과거 예약 조회가 깨질 수 있어서 이 2단계(먼저 끄기 → 그 다음
지우기) 가드를 둔 것. `MembershipPlan`/`SubscriptionPlan`의 삭제도 완전히 같은 패턴.

---

## 4. Customer

### `GET /customers` / `POST /customers` `CUST-01` ✅ `CUST-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerController
    participant S as CustomerService
    participant Repo as CustomerRepository
    participant ShopRepo as ShopRepository
    participant ShopUserRepo as ShopUserRepository

    alt GET /customers
        C->>Ctrl: GET /customers
        Ctrl->>S: listCustomers(shopId)
        S->>Repo: findByShopIdAndIsActiveTrue(shopId)
        Repo-->>S: List<Customer>
    else POST /customers
        C->>Ctrl: {name, phone, memo, birthDate, gender}
        Ctrl->>S: createCustomer(shopId, request, actorShopUserId)
        S->>Repo: existsByShopIdAndPhone(shopId, phone)
        alt 전화번호 중복
            S-->>C: CUSTOMER_PHONE_DUPLICATED (409)
        else
            S->>ShopRepo: findById(shopId)
            ShopRepo-->>S: shop (없으면 SHOP_NOT_FOUND)
            S->>ShopUserRepo: findById(actorShopUserId)
            ShopUserRepo-->>S: actor 또는 null
            S->>Repo: save(Customer.builder()...)
        end
    end
    S-->>Ctrl: CustomerResponse(List)
    Ctrl-->>C: 200/201
```

### `PATCH /customers/{id}` / `DELETE /customers/{id}` (DELETE는 OWNER, MANAGER) `CUST-03` ✅ `CUST-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerController
    participant S as CustomerService
    participant Repo as CustomerRepository

    alt PATCH (수정)
        C->>Ctrl: {name, phone, memo, birthDate, gender}
        Ctrl->>S: updateCustomer(shopId, customerId, request, actorUserId)
        S->>Repo: findById(customerId)
        Repo-->>S: customer (없으면/다른매장 CUSTOMER_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_NOT_FOUND (404)
        else
            alt 전화번호가 바뀌었고 중복됨
                S-->>C: CUSTOMER_PHONE_DUPLICATED (409)
            else
                S->>S: customer.updateProfile(...)
            end
        end
    else DELETE (비활성화, 하드 삭제 아님)
        C->>Ctrl: DELETE /customers/{id}
        Ctrl->>S: deleteCustomer(shopId, customerId)
        S->>Repo: findById(customerId)
        Repo-->>S: customer (없으면/다른매장 CUSTOMER_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_NOT_FOUND (404)
        else
            S->>S: customer.deactivate()
        end
    end
    S-->>Ctrl: CustomerResponse
    Ctrl-->>C: 200
```

### `PATCH /customers/{id}/blacklist` (OWNER, MANAGER) `CUST-05` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerController
    participant S as CustomerService
    participant Repo as CustomerRepository

    C->>Ctrl: PATCH /customers/{id}/blacklist {isBlacklisted, reason}
    Ctrl->>S: updateBlacklist(shopId, customerId, request, actorUserId)
    S->>Repo: findById(customerId)
    Repo-->>S: customer (없으면/다른매장 CUSTOMER_NOT_FOUND)
    alt 없음 OR 다른 매장 소속
        S-->>C: CUSTOMER_NOT_FOUND (404)
    else
        alt isBlacklisted == true
            S->>S: customer.blacklist(reason, actor)
        else
            S->>S: customer.unblacklist(actor)
        end
        S-->>Ctrl: CustomerResponse
        Ctrl-->>C: 200
    end
```

### `GET /customers/{id}/credit-transactions` / `POST /customers/{id}/credit` / `GET /customers/credit-topups` (마지막은 OWNER, MANAGER) `CUST-06` ✅ `CUST-07` ✅ `CUST-08` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerController
    participant S as CustomerService
    participant Repo as CustomerRepository
    participant CTRepo as CreditTransactionRepository

    alt GET .../credit-transactions
        C->>Ctrl: GET
        Ctrl->>S: listCreditTransactions(shopId, customerId)
        S->>Repo: findById(customerId)
        Repo-->>S: customer (없으면/다른매장 CUSTOMER_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_NOT_FOUND (404)
        else
            S->>CTRepo: findByCustomerIdOrderByCreatedAtDesc(customerId)
            CTRepo-->>S: List<CreditTransaction>
        end
    else POST .../credit (선결제 충전)
        C->>Ctrl: {payments: [{method, amount}, ...], checkoutId?}
        Ctrl->>S: addCredit(shopId, customerId, request)
        S->>Repo: findById(customerId)
        Repo-->>S: customer (없으면/다른매장 CUSTOMER_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_NOT_FOUND (404)
        else
            S->>S: totalAmount = sum(payments)<br/>method = 결제수단이 섞이면 null
            S->>S: customer.adjustCredit(totalAmount)
            S->>CTRepo: save(balanceAfter, method, checkoutId, note="선결제 충전")
        end
    else GET /customers/credit-topups (매장 전체, "선결제 충전" 수동 충전만)
        C->>Ctrl: GET
        Ctrl->>S: listCreditTopUpsForShop(shopId)
        S->>CTRepo: findByCustomer_Shop_IdAndNoteOrderByCreatedAtDesc(shopId, "선결제 충전")
        CTRepo-->>S: List<CreditTransaction>
        Note over S,CTRepo: note 문자열 매칭으로 "수동 충전"만 가려냄 —<br/>예약 결제 초과분이 자동으로 적립되는 크레딧(다른 note)은 여기 안 섞임
    end
    S-->>Ctrl: Response(List)
    Ctrl-->>C: 200
```

### `GET /customers/{id}/bookings` / `GET /customers/{id}/payment-history` `CUST-09` ✅ `CUST-10` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerController
    participant S as BookingService
    participant CustRepo as CustomerRepository
    participant Repo as BookingRepository
    participant S3Url as S3PhotoUrlService

    alt GET .../bookings (예약 이력 전체, 취소/노쇼 포함)
        C->>Ctrl: GET
        Ctrl->>S: listBookingsByCustomer(shopId, customerId)
        S->>CustRepo: findById(customerId)
        CustRepo-->>S: customer (없으면/다른매장 CUSTOMER_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_NOT_FOUND (404)
        else
            S->>Repo: findByCustomerIdOrderByStartsAtDesc(customerId)
            Repo-->>S: List<Booking>
            Note over S: BookingItem 배치 로딩 +<br/>그룹(방문) 단위로 저장된 사진을 전/후로 나눠서 묶음
            loop 사진마다
                S->>S3Url: presignGetUrl(s3Key)
            end
        end
    else GET .../payment-history (고객별 수납 이력)
        C->>Ctrl: GET
        Ctrl->>S: listPaymentHistoryForCustomer(shopId, customerId)
        S->>CustRepo: findById(customerId)
        CustRepo-->>S: customer (없으면/다른매장 CUSTOMER_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_NOT_FOUND (404)
        else
            S->>Repo: findByCustomerIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc
            Repo-->>S: List<Booking>
            Note over S: 매장 전체 수납 이력(GET /bookings/payment-history)과<br/>완전히 같은 그룹 병합 로직 재사용 — 6장 참고
        end
    end
    S-->>Ctrl: List<BookingResponse>
    Ctrl-->>C: 200
```

### `POST /customers/{id}/memberships` / `GET /customers/{id}/memberships` `CUST-11` ✅ `CUST-12` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerController
    participant S as CustomerMembershipService
    participant CustRepo as CustomerRepository
    participant PlanRepo as MembershipPlanRepository
    participant Repo as CustomerMembershipRepository
    participant TxRepo as MembershipTransactionRepository

    alt POST (구매)
        C->>Ctrl: {planId, payments: [...], checkoutId?}
        Ctrl->>S: purchase(shopId, customerId, request)
        S->>CustRepo: findById(customerId)
        CustRepo-->>S: customer (없으면/다른매장 CUSTOMER_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_NOT_FOUND (404)
        else
            S->>PlanRepo: findById(planId)
            PlanRepo-->>S: plan (없으면/삭제됨/다른매장 MEMBERSHIP_PLAN_NOT_FOUND)
            alt 상품 없음 OR 삭제됨 OR 다른 매장
                S-->>C: MEMBERSHIP_PLAN_NOT_FOUND (404)
            else
                alt plan.isActive == false
                    S-->>C: MEMBERSHIP_PLAN_INACTIVE (409)
                else
                    alt 결제 합계 != plan.price
                        S-->>C: INVALID_INPUT (400)
                    else
                        S->>S: expiresAt = validDays 있으면 now+validDays, 없으면 null(무기한)
                        S->>Repo: save(CustomerMembership.builder()...<br/>plan 스냅샷 복사 + checkoutId)
                        S->>TxRepo: save(note="회원권 구매")
                    end
                end
            end
        end
    else GET (고객의 회원권 목록)
        C->>Ctrl: GET
        Ctrl->>S: listMemberships(shopId, customerId)
        S->>CustRepo: findById(customerId)
        CustRepo-->>S: customer (없으면/다른매장 CUSTOMER_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_NOT_FOUND (404)
        else
            S->>Repo: findByCustomerIdOrderByPurchasedAtDesc(customerId)
            Repo-->>S: List<CustomerMembership>
        end
    end
    S-->>Ctrl: CustomerMembershipResponse(List)
    Ctrl-->>C: 200/201
```

### `GET /customers/{id}/memberships/{id}/transactions` `CUST-13` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerController
    participant S as CustomerMembershipService
    participant Repo as CustomerMembershipRepository
    participant TxRepo as MembershipTransactionRepository

    C->>Ctrl: GET
    Ctrl->>S: listTransactions(shopId, customerId, membershipId)
    S->>Repo: findById(membershipId)
    Repo-->>S: membership (없으면/다른고객/다른매장 CUSTOMER_MEMBERSHIP_NOT_FOUND)
    alt 없음 OR 이 고객 소속 아님 OR 다른 매장 소속
        S-->>C: CUSTOMER_MEMBERSHIP_NOT_FOUND (404)
    else
        S->>TxRepo: findByCustomerMembershipIdOrderByCreatedAtDesc(membershipId)
        TxRepo-->>S: List<MembershipTransaction>
        S-->>Ctrl: List<MembershipTransactionResponse>
        Ctrl-->>C: 200
    end
```

### `POST /customers/{id}/subscriptions` / `GET /customers/{id}/subscriptions` `CUST-14` ✅ `CUST-15` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerController
    participant S as CustomerSubscriptionService
    participant CustRepo as CustomerRepository
    participant PlanRepo as SubscriptionPlanRepository
    participant PlanItemRepo as SubscriptionPlanItemRepository
    participant Repo as CustomerSubscriptionRepository
    participant ItemRepo as CustomerSubscriptionItemRepository
    participant TxRepo as SubscriptionTransactionRepository

    alt POST (구매)
        C->>Ctrl: {planId, payments: [...], checkoutId?}
        Ctrl->>S: purchase(shopId, customerId, request)
        S->>CustRepo: findById(customerId)
        CustRepo-->>S: customer (없으면/다른매장 CUSTOMER_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_NOT_FOUND (404)
        else
            S->>PlanRepo: findById(planId)
            PlanRepo-->>S: plan (없으면/삭제됨/다른매장 SUBSCRIPTION_PLAN_NOT_FOUND)
            alt 상품 없음/삭제됨/다른 매장
                S-->>C: SUBSCRIPTION_PLAN_NOT_FOUND (404)
            else
                alt plan.isActive == false
                    S-->>C: SUBSCRIPTION_PLAN_INACTIVE (409)
                else
                    alt 결제 합계 != plan.price
                        S-->>C: INVALID_INPUT (400)
                    else
                        S->>Repo: save(CustomerSubscription(expiresAt=now+durationMonths, checkoutId))
                        S->>PlanItemRepo: findBySubscriptionPlanId(plan.id)
                        PlanItemRepo-->>S: List<SubscriptionPlanItem>
                        loop 상품의 항목(서비스)마다
                            S->>ItemRepo: save(CustomerSubscriptionItem 스냅샷 복사<br/>+ 첫 주기분 바로 지급)
                            S->>TxRepo: save(note="구독 구매")
                        end
                    end
                end
            end
        end
    else GET (고객의 구독 목록)
        C->>Ctrl: GET
        Ctrl->>S: listSubscriptions(shopId, customerId)
        S->>CustRepo: findById(customerId)
        CustRepo-->>S: customer (없으면/다른매장 CUSTOMER_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_NOT_FOUND (404)
        else
            S->>Repo: findByCustomerIdOrderByPurchasedAtDesc(customerId)
            Repo-->>S: List<CustomerSubscription>
            S->>ItemRepo: findByCustomerSubscriptionIdIn(구독id들)
            ItemRepo-->>S: List<CustomerSubscriptionItem>
            loop 항목마다
                S->>S: item.refillIfDue(now, subscription.expiresAt)
                opt 리필됨 AND 실제로 값이 바뀜
                    S->>TxRepo: save(note="정기 리필")
                end
            end
            Note over S: 별도 스케줄러 없이 "조회할 때마다" 지난 주기를 지연 계산으로 채움 —<br/>이 메서드는 @Transactional(readOnly=true)가 아님(리필 변경사항이 flush돼야 하므로)
        end
    end
    S-->>Ctrl: CustomerSubscriptionResponse(List)
    Ctrl-->>C: 200/201
```

**주목할 점**: `listSubscriptions`는 이름만 조회지만 실제로는 **지연 리필(lazy refill)**이라는
쓰기 동작을 겸함 — 정기적으로 돌아가는 배치/스케줄러가 전혀 없고, 그 대신 "지금 이 구독을 누군가
조회하거나 썼다"는 시점마다 `refillIfDue()`가 현재 시각과 마지막 리필 시점을 비교해서 몇 주기가
지났는지 계산해 한 번에 채워 넣음. 그래서 이 메서드는 다른 단순 목록 조회들과 달리
`@Transactional(readOnly = true)`를 못 씀 — 읽기 전용 트랜잭션이면 Hibernate가 변경 감지(dirty
checking) 결과를 flush 안 해서 리필이 저장 안 됨.

### `GET /customers/{id}/subscriptions/{id}/items/{id}/transactions` `CUST-16` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerController
    participant S as CustomerSubscriptionService
    participant Repo as CustomerSubscriptionRepository
    participant ItemRepo as CustomerSubscriptionItemRepository
    participant TxRepo as SubscriptionTransactionRepository

    C->>Ctrl: GET
    Ctrl->>S: listItemTransactions(shopId, customerId, subscriptionId, itemId)
    S->>Repo: findById(subscriptionId)
    Repo-->>S: subscription (없으면/다른고객/다른매장 CUSTOMER_SUBSCRIPTION_NOT_FOUND)
    alt 없음 OR 이 고객 소속 아님 OR 다른 매장 소속
        S-->>C: CUSTOMER_SUBSCRIPTION_NOT_FOUND (404)
    else
        S->>ItemRepo: findById(itemId)
        ItemRepo-->>S: item (없으면/다른구독 CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND)
        alt 없음 OR 이 구독 소속 아님
            S-->>C: CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND (404)
        else
            S->>TxRepo: findByCustomerSubscriptionItemIdOrderByCreatedAtDesc(itemId)
            TxRepo-->>S: List<SubscriptionTransaction>
            S-->>Ctrl: List<SubscriptionTransactionResponse>
            Ctrl-->>C: 200
        end
    end
```

---

## 5. Staff

> **2026-10-25 전면 재작성** — `User`/`ShopUser` 완전 분리로 `createStaff()`의 "기존 User
> 재사용" 분기가 통째로 삭제됨. 아래 다이어그램 전부 새로 그림, ✅ 표시도 전부 리셋. `/staff/me`
> 3개(`STAFF-07~09`)는 이번에 신설.

### `GET /staff/check-email` (OWNER, MANAGER) `STAFF-06` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as StaffController
    participant S as StaffService
    participant ShopUserRepo as ShopUserRepository

    C->>Ctrl: GET /staff/check-email?email=...
    Ctrl->>S: checkEmail(shopId, email)
    S->>ShopUserRepo: existsByShopIdAndEmail(shopId, email)
    ShopUserRepo-->>S: boolean
    S-->>Ctrl: exists
    Ctrl-->>C: 200
```

**주목할 점**: 2026-10-25 — `UserRepository` 의존이 통째로 사라지고 `ShopUserRepository.
existsByShopIdAndEmail` 하나로 단순해짐. 직원이 더 이상 `User`를 거치지 않으니 "이 매장에
이미 이 이메일이 있는가"만 보면 끝 — 예전처럼 `AUTH-02`와 기준을 맞출 필요도 없어짐(둘 다 이제
각자의 테이블에서 단순 존재 확인).

### `POST /staff` (OWNER, MANAGER) `STAFF-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as StaffController
    participant S as StaffService
    participant ShopRepo as ShopRepository
    participant ShopUserRepo as ShopUserRepository
    participant Enc as PasswordEncoder

    C->>Ctrl: POST /staff {email, password, name, phone, role}
    Ctrl->>S: createStaff(shopId, request, actorShopUserId)
    alt role == OWNER
        S-->>C: INVALID_INPUT (400)
    else
        S->>ShopRepo: findById(shopId)
        ShopRepo-->>S: shop (없으면 SHOP_NOT_FOUND)
        S->>ShopUserRepo: existsByShopIdAndEmail(shopId, email)
        alt 이미 이 매장에 같은 이메일
            S-->>C: EMAIL_DUPLICATED (409)
        else
            S->>S: assertStaffLimitNotExceeded(shop)
            Note over S: shop.plan == null 이거나 maxStaff == null이면 무제한.<br/>아니면 현재 활성 직원 수(OWNER 제외) >= maxStaff면 거부
            alt 정원 초과
                S-->>C: PLAN_STAFF_LIMIT_EXCEEDED (409)
            else
                S->>ShopUserRepo: findById(actorShopUserId)
                ShopUserRepo-->>S: shopUser 또는 null
                Note over S,ShopUserRepo: createdBy 감사 기록용(실패해도 null로 진행)
                S->>Enc: encode(password)
                S->>ShopUserRepo: save(ShopUser(shop, email, password, name, phone, role, createdBy))
                Note over S,ShopUserRepo: user는 설정 안 함(null) — User를 아예 안 만듦
                S-->>Ctrl: StaffResponse
                Ctrl-->>C: 201
            end
        end
    end
```

**주목할 점**: 2026-10-25 — 예전엔 "이메일이 이미 존재하면 User를 재사용할지, 이 매장에 이미
있으면 중복으로 막을지"를 가르는 2단 분기였는데, 이제 `User`를 아예 안 만들기 때문에 그 분기
자체가 사라짐. `ShopUser`가 `email`/`password`/`name`/`phone`을 전부 자기 컬럼으로 직접 가지는
완전히 독립된 매장별 계정이 됨 — 같은 사람이 여러 매장에서 일해도 매장마다 비밀번호가 다를 수
있고, 한쪽을 고쳐도 다른 쪽엔 영향 없음. `assertStaffLimitNotExceeded`는 2026-11-24 신규 — 플랜의
`maxStaff`를 초과해서 신규 직원을 등록하는 걸 막음(OWNER는 정원 계산에서 제외).

### `GET /staff` (OWNER, MANAGER) / `GET /staff/bookable` (all) `STAFF-02` ✅ `STAFF-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as StaffController
    participant S as StaffService
    participant Repo as ShopUserRepository

    alt GET /staff (직원 관리 목록)
        C->>Ctrl: GET /staff
        Ctrl->>S: listStaff(shopId)
        S->>Repo: findByShopIdAndIsDeletedFalse(shopId)
        Repo-->>S: List<ShopUser>
        S->>S: role == OWNER인 행 제외
        Note over S: 사장님은 "직원"이 아니므로 관리 목록에서 숨김
    else GET /staff/bookable (예약 담당자 선택용)
        C->>Ctrl: GET /staff/bookable
        Ctrl->>S: listBookableStaff(shopId)
        S->>Repo: findByShopIdAndIsDeletedFalse(shopId)
        Repo-->>S: List<ShopUser>
        Note over S: OWNER도 포함 — 사장님도 직접 시술을 맡을 수 있어서<br/>(OWNER 행도 email/name/phone이 User를 미러링하고 있어<br/>표시가 끊김없이 됨)
    end
    S-->>Ctrl: List<StaffResponse>
    Ctrl-->>C: 200
```

### `PATCH /staff/{id}` (OWNER, MANAGER) `STAFF-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as StaffController
    participant S as StaffService
    participant Repo as ShopUserRepository

    C->>Ctrl: PATCH /staff/{id} {name, phone, role, isActive}
    Ctrl->>S: updateStaff(shopId, shopUserId, request, actorShopUserId)
    alt role == OWNER
        S-->>C: INVALID_INPUT (400)
    else
        S->>Repo: findById(shopUserId)
        Repo-->>S: shopUser (없으면/이미 삭제됨/다른매장 STAFF_NOT_FOUND)
        alt 없음 OR 이미 삭제됨 OR 다른 매장 소속
            S-->>C: STAFF_NOT_FOUND (404)
        else
            S->>Repo: findById(actorShopUserId)
            Repo-->>S: actor 또는 null
            Note over S,Repo: updatedBy 감사 기록용(실패해도 null로 진행)
            S->>S: shopUser.changeRole(role)<br/>shopUser.changeName(name)<br/>shopUser.updatePhone(phone)<br/>shopUser.markUpdatedBy(actor)
            Note over S: 2026-10-25 — 이제 ShopUser 자신의 필드만 바꾸면 됨.<br/>예전엔 shopUser.user.changeName()처럼 공유 User를 고쳐서<br/>같은 사람이 소속된 다른 매장 이름까지 같이 바뀌는 숨은<br/>버그가 있었는데, 공유되는 User가 없어져서 구조적으로 사라짐
            alt isActive == true AND 현재 비활성
                S->>S: assertStaffLimitNotExceeded(shopUser.shop)
                Note over S: 플랜 다운그레이드로 전원 비활성화된 뒤 한 명씩<br/>다시 켤 때, 새 플랜 정원까지만 허용되게 막음(2026-11-24)
                alt 정원 초과
                    S-->>C: PLAN_STAFF_LIMIT_EXCEEDED (409)
                else
                    S->>S: shopUser.activate()
                end
            else isActive == false AND 현재 활성
                S->>S: shopUser.deactivate()
            end
            S-->>Ctrl: StaffResponse
            Ctrl-->>C: 200
        end
    end
```

### `DELETE /staff/{id}` (OWNER, MANAGER) `STAFF-05` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as StaffController
    participant S as StaffService
    participant Repo as ShopUserRepository

    C->>Ctrl: DELETE /staff/{id}
    Ctrl->>S: deleteStaff(shopId, shopUserId)
    S->>Repo: findById(shopUserId)
    Repo-->>S: shopUser (없으면/이미 삭제됨/다른매장 STAFF_NOT_FOUND)
    alt 없음 OR 이미 삭제됨 OR 다른 매장 소속
        S-->>C: STAFF_NOT_FOUND (404)
    else 찾음
        alt shopUser.isActive == true
            S-->>C: STAFF_STILL_ACTIVE (409)
        else 비활성 상태
            S->>S: shopUser.delete() (소프트 삭제)
            S-->>Ctrl: void
            Ctrl-->>C: 204
        end
    end
```

### `GET`/`PATCH /staff/me`, `PATCH /staff/me/password` (MANAGER, STAFF) `STAFF-07` ✅ `STAFF-08` ✅ `STAFF-09` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as StaffController
    participant S as StaffService
    participant Repo as ShopUserRepository
    participant Enc as PasswordEncoder
    participant RT as RefreshTokenRepository

    alt GET /staff/me
        C->>Ctrl: GET /staff/me
        Ctrl->>S: getMe(principal.shopUserId)
        S->>Repo: findById(shopUserId)
        Repo-->>S: shopUser (없으면 STAFF_NOT_FOUND)
        S-->>Ctrl: StaffMeResponse
    else PATCH /staff/me
        C->>Ctrl: PATCH /staff/me {name, phone}
        Ctrl->>S: updateMe(principal.shopUserId, request)
        S->>Repo: findById(shopUserId)
        Repo-->>S: shopUser (없으면 STAFF_NOT_FOUND)
        S->>S: shopUser.changeName(name)<br/>shopUser.updatePhone(phone)
        S-->>Ctrl: StaffMeResponse
    else PATCH /staff/me/password
        C->>Ctrl: PATCH /staff/me/password {currentPassword, newPassword}
        Ctrl->>S: changeMyPassword(principal.shopUserId, request)
        S->>Repo: findById(shopUserId)
        Repo-->>S: shopUser (없으면 STAFF_NOT_FOUND)
        S->>Enc: matches(currentPassword, shopUser.password)
        alt 불일치
            S-->>C: INVALID_CURRENT_PASSWORD (400)
        else
            S->>Enc: encode(newPassword)
            S->>S: shopUser.changePassword(encoded)
            S->>RT: revokeAllByShopUserId(shopUserId, now)
            S-->>Ctrl: void
        end
    end
    Ctrl-->>C: 200
```

**주목할 점**: 신규(2026-10-25) — 직원(MANAGER/STAFF)은 더 이상 `User`가 없어서 `/users/me`를
못 씀(그쪽은 이제 OWNER 전용으로 좁혀짐, `USER-01`~`USER-06` 참고). `principal.shopUserId`가
곧 수정 대상 행이라 `shopId` 교차 확인 자체가 필요 없음 — 토큰 주체가 자기 자신이므로 "다른
매장 소속이면 거부" 같은 가드가 원천적으로 불필요. **변경(2026-11-02)**: 비밀번호 변경 성공 시
`revokeAllByShopUserId`로 이 계정의 모든 refresh token을 무효화 — `USER-03`과 같은 이유·같은
메서드 재사용(`docs/test-scenarios.md` `STAFF-09-S01` 참고).

---

## 6. Booking

### `POST /bookings` (all) `BKG-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingController
    participant S as BookingService
    participant ShopRepo as ShopRepository
    participant CustRepo as CustomerRepository
    participant ConsultRepo as ConsultationRepository
    participant SvcRepo as ServiceRepository
    participant ShopUserRepo as ShopUserRepository
    participant BookingRepo as BookingRepository
    participant GroupRepo as BookingGroupRepository
    participant ItemRepo as BookingItemRepository

    C->>Ctrl: POST /bookings {customerId, shopUserId?, serviceId, date, startTime, note?, consultationId?}
    Ctrl->>S: createBooking(shopId, request, actorShopUserId)
    S->>ShopRepo: findById(shopId)
    ShopRepo-->>S: shop (없으면 SHOP_NOT_FOUND)
    S->>ShopUserRepo: findById(actorShopUserId)
    ShopUserRepo-->>S: actor 또는 null
    Note over S,ShopUserRepo: createdBy 감사 기록용(실패해도 null로 진행) — BookingGroup/Booking 양쪽에 씀
    S->>CustRepo: findById(customerId) + 매장 소속 확인 (CUSTOMER_NOT_FOUND)
    opt consultationId 있음 (상담에서 "예약 잡기"로 생성)
        S->>ConsultRepo: findById + 매장 소속 확인 (CONSULTATION_NOT_FOUND)
    end
    S->>GroupRepo: save(BookingGroup) + 예약번호 발급
    Note over S,GroupRepo: 서비스 1개짜리(단건)도 항상 그룹 1개 하위로 생성됨 —<br/>그룹 메모/그룹 결제수단 같은 "방문 단위" 기능을 단건에도 그대로 쓰기 위함(2026-10-13)
    S->>SvcRepo: findById(serviceId)
    SvcRepo-->>S: service (없으면/다른매장 SERVICE_NOT_FOUND)
    alt 없음 OR 다른 매장 소속
        S-->>C: SERVICE_NOT_FOUND (404)
    else
        opt shopUserId 있음
            S->>ShopUserRepo: findById(shopUserId)
            ShopUserRepo-->>S: shopUser (없으면/다른매장 STAFF_NOT_FOUND)
            alt 없음 OR 다른 매장 소속
                S-->>C: STAFF_NOT_FOUND (404)
            end
            S->>BookingRepo: findFirstByShopUserIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(겹침 체크)
            BookingRepo-->>S: 겹침 있음/없음
            alt 담당자 시간 겹침
                S-->>C: BOOKING_TIME_CONFLICT (409)
            end
        end
        S->>BookingRepo: findFirstByCustomerIdAndStatusNotInAndStartsAtLessThanAndEndsAtGreaterThan(겹침 체크)
        BookingRepo-->>S: 겹침 있음/없음
        alt 고객 시간 겹침
            S-->>C: BOOKING_TIME_CONFLICT (409)
        end
        S->>ConsultRepo: 상담 테이블에도 담당자/고객 겹침 교차 검사
        alt 상담과 시간 겹침
            S-->>C: BOOKING_TIME_CONFLICT (409)
        end
        S->>BookingRepo: save(Booking, status=CONFIRMED)
        S->>ItemRepo: save(BookingItem, 서비스 가격/소요시간 스냅샷)
        S-->>Ctrl: BookingResponse
        Ctrl-->>C: 201
    end
```

**주목할 점**: 겹침 검사가 **3군데**(담당자 vs 예약, 고객 vs 예약, 상담 테이블과의 교차검사)를
전부 통과해야 생성됨. "서비스 1개짜리 예약도 항상 그룹 하위에 만든다"는 2026-10-13 설계
전환이 핵심 — 그룹을 "DB에 반드시 남는 행"이 아니라 "결제/메모를 묶는 꼬리표"로 재정의해서,
단건과 그룹을 코드 레벨에서 분기 없이 같은 생성 경로(`createSingleBooking`)로 통일함.

### `GET /bookings` (기간 조회) `BKG-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingController
    participant S as BookingService
    participant Repo as BookingRepository
    participant ItemRepo as BookingItemRepository

    C->>Ctrl: GET /bookings?from=&to=
    Ctrl->>S: listBookings(shopId, from, to)
    S->>Repo: findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc
    Repo-->>S: List<Booking>
    S->>ItemRepo: findByBookingIdIn(배치 로딩, N+1 방지)
    ItemRepo-->>S: Map<bookingId, List<BookingItem>>
    S-->>Ctrl: List<BookingResponse>
    Ctrl-->>C: 200
```

### `GET /bookings/history` (OWNER, MANAGER — 매장 전체, 기간 제한 없음) `BKG-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingController
    participant S as BookingService
    participant Repo as BookingRepository
    participant ItemRepo as BookingItemRepository

    C->>Ctrl: GET /bookings/history
    Ctrl->>S: listAllForShop(shopId)
    S->>Repo: findByShopIdOrderByStartsAtDesc(shopId)
    Repo-->>S: List<Booking>
    S->>ItemRepo: findByBookingIdIn(배치 로딩)
    ItemRepo-->>S: Map<bookingId, List<BookingItem>>
    S-->>Ctrl: List<BookingResponse>
    Ctrl-->>C: 200
```

### `GET /bookings/payment-history` (all) `BKG-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingController
    participant S as BookingService
    participant Repo as BookingRepository
    participant ItemRepo as BookingItemRepository
    participant PayRepo as BookingPaymentRepository
    participant GroupPayRepo as BookingGroupPaymentRepository

    C->>Ctrl: GET /bookings/payment-history
    Ctrl->>S: listPaymentHistoryForShop(shopId)
    S->>Repo: findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc
    Repo-->>S: List<Booking>
    S->>ItemRepo: findByBookingIdIn(배치 로딩)
    ItemRepo-->>S: Map<bookingId, List<BookingItem>>
    S->>S: 같은 bookingGroupId로 묶고, 그 그룹에 **실제로 예약이 2개 이상**인 것만 분리
    alt 그룹 크기 1 이하 (단건 결제 경로를 탄 예약)
        S->>PayRepo: findByBookingIdInOrderByCreatedAtAsc
        PayRepo-->>S: Map<bookingId, List<BookingPayment>>
        Note over S: 서비스별 개별 행 그대로 유지(BookingResponse.from)
    else 그룹 크기 2 이상 (그룹 결제 경로를 탄 묶음)
        S->>GroupPayRepo: findByBookingGroupIdOrderByCreatedAtAsc
        GroupPayRepo-->>S: List<BookingGroupPayment>
        Note over S: 서비스별로 안 쪼개고 한 줄로 합산(BookingResponse.fromGroup)
    end
    S->>S: 개별+그룹 섞어서 결제 처리 시각(paidAt) 최근순 재정렬
    S-->>Ctrl: List<BookingResponse>
    Ctrl-->>C: 200
```

**주목할 점**: "그룹이 있다"가 기준이 아니라 **"그룹에 실제로 예약이 2개 이상 묶여있다"**가
기준임 — 단건도 이제 항상 1개짜리 그룹을 갖지만, 그런 그룹은 결제 당시 단건 경로
(`processPayment`)를 탔기 때문에 `booking_group_payments`가 비어있어서, 그대로 그룹 취급하면
결제수단이 하나도 안 보이는 버그가 생김. 그래서 그룹 크기로 다시 한번 나눠서 판단함.

### `PATCH /bookings/{id}` (all) `BKG-05` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingController
    participant S as BookingService
    participant Repo as BookingRepository
    participant ItemRepo as BookingItemRepository
    participant ShopUserRepo as ShopUserRepository
    participant SvcRepo as ServiceRepository
    participant ConsultRepo as ConsultationRepository

    C->>Ctrl: PATCH /bookings/{id} {shopUserId?, serviceId, date, startTime, status, note, totalAmount, paidAmount}
    Ctrl->>S: updateBooking(shopId, bookingId, request, actorShopUserId)
    S->>Repo: findById(bookingId) + 매장 소속 확인 (BOOKING_NOT_FOUND)
    alt 없음 OR 다른 매장
        S-->>C: BOOKING_NOT_FOUND (404)
    else
        alt paymentStatus == REFUNDED
            S-->>C: BOOKING_ALREADY_REFUNDED (409)
        else
            S->>ItemRepo: findByBookingId(bookingId)
            ItemRepo-->>S: item (없으면 BOOKING_NOT_FOUND)
            S->>ShopUserRepo: findById(actorShopUserId)
            ShopUserRepo-->>S: actor 또는 null
            S->>SvcRepo: findById(serviceId)
            SvcRepo-->>S: service (없으면/다른매장 SERVICE_NOT_FOUND)
            opt shopUserId 있음
                S->>ShopUserRepo: findById(shopUserId)
                ShopUserRepo-->>S: shopUser (없으면/다른매장 STAFF_NOT_FOUND)
                S->>Repo: 담당자 겹침 체크(AndIdNot, 자기 자신 제외)
                Repo-->>S: 겹침 있음/없음
                alt 담당자 시간 겹침
                    S-->>C: BOOKING_TIME_CONFLICT (409)
                end
            end
            S->>Repo: 고객 겹침 체크(AndIdNot, 자기 자신 제외)
            Repo-->>S: 겹침 있음/없음
            alt 고객 시간 겹침
                S-->>C: BOOKING_TIME_CONFLICT (409)
            end
            S->>ConsultRepo: 상담 테이블에도 담당자/고객 겹침 교차 검사
            alt 상담과 시간 겹침
                S-->>C: BOOKING_TIME_CONFLICT (409)
            end
            S->>S: effectiveCovered = paidAmount + max(creditDelta,0)<br/>+ max(membershipDelta,0) + max(subscriptionDelta,0)
            Note over S: 미수금 재계산 시 실결제(paidAmount)뿐 아니라 이미 적용된 차감분까지<br/>합쳐서 판단 — 안 그러면 회원권/구독/크레딧만으로 완납된 예약이<br/>메모만 고쳐도 미수금으로 잘못 떨어짐(processPayment()의 effectiveCovered와 동일 규칙)
            S->>S: booking.update(...) — 일정/담당자/메모/상태/금액만 변경<br/>(회원권·구독·크레딧 차감은 안 건드림)
            S->>S: item.update(service, ...)
            S->>S: adjustCustomerStatusCounters(취소/노쇼 집계 보정)
            S->>S: recalculateUnpaidStats(customer)
        end
    end
    S-->>Ctrl: BookingResponse
    Ctrl-->>C: 200
```

### `DELETE /bookings/{id}` (all) `BKG-06` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingController
    participant S as BookingService
    participant Repo as BookingRepository
    participant GroupRepo as BookingGroupRepository
    participant ItemRepo as BookingItemRepository

    C->>Ctrl: DELETE /bookings/{id}
    Ctrl->>S: deleteBooking(shopId, bookingId)
    S->>Repo: findById(bookingId) + 매장 소속 확인 (BOOKING_NOT_FOUND)
    alt paymentConfirmedAt != null (결제 확인을 한 번이라도 거침)
        S-->>C: BOOKING_PAYMENT_CONFIRMED (409)
        Note over S,C: 결제·수납번호·회원권/구독 차감 기록이 통째로 사라지는 사고 방지 —<br/>지우려면 수납 정보에서 "결제 삭제"로 먼저 미확정 상태로 되돌려야 함
    else 결제 확인 전
        S->>S: 고객 취소/노쇼/방문 집계 되돌림
        S->>S: customer.adjustCredit(+creditDelta) (선결제 반영분 되돌리기)
        Note over S: 결제 확인 전 삭제만 가능해서(위 가드) creditDelta가 보통 0이라<br/>실제로는 거의 발동 안 하지만, 다른 되돌리기 지점과 동일한 안전장치
        S->>ItemRepo: deleteByBookingId
        S->>Repo: delete(booking)
        opt 이 예약이 그룹의 마지막 예약이었음
            S->>GroupRepo: delete(group) (고아 방지)
        end
        S->>S: recalculateUnpaidStats(customer)
        S-->>Ctrl: void
        Ctrl-->>C: 200
    end
```

### `POST /bookings/{id}/payments` (all) `BKG-07` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingController
    participant S as BookingService
    participant Repo as BookingRepository
    participant ItemRepo as BookingItemRepository
    participant ShopUserRepo as ShopUserRepository
    participant PayRepo as BookingPaymentRepository
    participant MemRepo as CustomerMembershipRepository
    participant SubRepo as CustomerSubscriptionItemRepository
    participant CounterRepo as ReceiptNumberCounterRepository

    C->>Ctrl: POST .../payments {totalAmount, discountAmount, payments[], updatedPayments[]?, deletedPaymentIds[]?, applyCreditAmount?, useMembershipId?, useSubscriptionItemId?, resetConfirmation?, checkoutId?}
    Ctrl->>S: processPayment(shopId, bookingId, request, actorShopUserId)
    S->>Repo: findById(bookingId) + 매장 소속 확인 (BOOKING_NOT_FOUND)
    alt 없음 OR 다른 매장
        S-->>C: BOOKING_NOT_FOUND (404)
    else
        alt paymentStatus == REFUNDED
            S-->>C: BOOKING_ALREADY_REFUNDED (409)
        else
            S->>ItemRepo: findByBookingId(bookingId)
            ItemRepo-->>S: item (없으면 BOOKING_NOT_FOUND)
            S->>ShopUserRepo: findById(actorShopUserId)
            ShopUserRepo-->>S: actor 또는 null
            S->>PayRepo: deletedPaymentIds 각 줄 findByIdAndBookingId + delete<br/>(없으면 PAYMENT_NOT_FOUND)
            S->>PayRepo: updatedPayments 각 줄 findByIdAndBookingId + update<br/>(없으면 PAYMENT_NOT_FOUND, deletedPaymentIds에 겹치면 스킵)
            S->>PayRepo: 새 payments 라인 저장
            S->>PayRepo: findByBookingIdOrderByCreatedAtAsc → realPaidAmount 합계
            PayRepo-->>S: payments, realPaidAmount
            Note over S: 크레딧/회원권/구독을 전부 "되돌린 뒤 재적용"(idempotent reverse-then-reapply)<br/>— 같은 예약을 여러 번 고쳐도 잔액이 안 어긋나게 함
            S->>S: customer.adjustCredit(+이전 creditDelta) (되돌리기)
            S->>MemRepo: 이전에 쓰던 회원권 있으면 잔여 복구
            S->>SubRepo: 이전에 쓰던 구독 항목 있으면 잔여 복구
            alt resetConfirmation == true (결제 삭제)
                S->>S: booking.resetPaymentConfirmation(...) — 미확정 상태로 완전 복귀
            else 일반 결제
                S->>S: remainingDue = billedAmount - realPaidAmount
                opt useMembershipId 있음
                    S->>MemRepo: findById + 소유권/서비스일치/만료/잔액 검증
                    MemRepo-->>S: membership
                    S->>S: 금액형=min(잔액,remainingDue) 차감, 횟수형=1회로 remainingDue 전액 커버
                end
                opt useSubscriptionItemId 있음 (남은 remainingDue에 대해)
                    S->>SubRepo: findById + 소유권/서비스일치/만료 검증 + refillIfDue
                    SubRepo-->>S: item
                    S->>S: 금액형=min(잔액,남은금액) 차감, 횟수형=1회로 전액 커버
                end
                S->>S: excess = max(실결제-청구액, 0) → 초과분은 고객 크레딧으로 적립
                opt applyCreditAmount 있음
                    S->>S: min(요청액, 고객 크레딧 잔액, 남은 청구액)만큼 차감
                end
                S->>S: booking.processPayment(... creditDelta, membershipDelta, subscriptionDelta ...)
                opt 결제 확인을 처음 누른 순간(재수정 아님)
                    S->>CounterRepo: incrementAndGet → 수납번호 발급
                end
                opt checkoutId 있음 (수납 처리에서 회원권/구독/크레딧과 한 번에 묶어 결제)
                    S->>S: booking.markCheckoutId(checkoutId)
                end
            end
            S->>S: 고객 방문 집계 갱신 + 미수금 재계산
        end
    end
    S-->>Ctrl: BookingResponse
    Ctrl-->>C: 200
```

**주목할 점**: 이 엔드포인트가 전체 코드베이스에서 **가장 복잡한 분기**를 가짐. 핵심 패턴은
"이전에 썼던 회원권/구독/크레딧 반영분을 전부 되돌린 뒤(reverse), 이번 요청 기준으로 처음부터
다시 계산(reapply)"하는 것 — 같은 예약의 결제를 여러 번 고쳐도 되돌리기+재적용의 합이 항상
0이라 수치가 어긋나지 않음. 실결제가 청구액을 넘으면(초과결제) 그 차액은 자동으로 고객 선결제
크레딧에 적립됨(직원이 따로 조작 안 해도 됨).

### `GET /bookings/{id}/payments` (all) `BKG-08` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingController
    participant S as BookingService
    participant Repo as BookingRepository
    participant PayRepo as BookingPaymentRepository

    C->>Ctrl: GET .../payments
    Ctrl->>S: listPayments(shopId, bookingId)
    S->>Repo: findById(bookingId)
    Repo-->>S: booking (없으면/다른매장 BOOKING_NOT_FOUND)
    S->>PayRepo: findByBookingIdOrderByCreatedAtAsc(bookingId)
    S-->>Ctrl: List<PaymentLineItemResponse>
    Ctrl-->>C: 200
```

### `POST /bookings/{id}/refund` (OWNER, MANAGER) `BKG-09` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingController
    participant S as BookingService
    participant Repo as BookingRepository
    participant ItemRepo as BookingItemRepository
    participant ShopUserRepo as ShopUserRepository
    participant PayRepo as BookingPaymentRepository
    participant RefundRepo as BookingRefundRepository

    C->>Ctrl: POST .../refund {refunds: [{method, amount}], creditRefundAmount?, note}
    Ctrl->>S: refundBooking(shopId, bookingId, request, actorShopUserId)
    S->>Repo: findById + 매장 소속 확인 (BOOKING_NOT_FOUND)
    S->>ItemRepo: findByBookingId(bookingId)
    ItemRepo-->>S: item (없으면 BOOKING_NOT_FOUND)
    S->>ShopUserRepo: findById(actorShopUserId)
    ShopUserRepo-->>S: actor 또는 null
    alt 그룹에 예약이 2개 이상 묶여있음
        S-->>C: BOOKING_GROUP_REFUND_NOT_SUPPORTED (409)
        Note over S,C: 그룹 전체 환불은 POST /booking-groups/{id}/refund로 가야 함
    else paymentStatus == REFUNDED
        S-->>C: BOOKING_ALREADY_REFUNDED (409)
    else paymentConfirmedAt == null
        S-->>C: BOOKING_NOT_REFUNDABLE (409)
    else
        S->>PayRepo: findByBookingIdOrderByCreatedAtAsc → totalPaid 합계
        PayRepo-->>S: payments, totalPaid
        alt payments 비어있음 AND 이 예약이 쓴 크레딧도 0
            S-->>C: BOOKING_NOT_REFUNDABLE (409)
        else 환불 요청 합계 > totalPaid
            S-->>C: BOOKING_REFUND_EXCEEDS_PAID (409)
        else
            loop 환불 요청 줄마다
                S->>RefundRepo: save(BookingRefund)
            end
            opt creditRefundAmount (또는 이 예약이 쓴 크레딧 전액)
                S->>S: customer.adjustCredit(+creditRefundAmount)
            end
            S->>S: booking.markRefunded(creditRefundAmount, actor) — paymentStatus=REFUNDED(터미널)
            Note over S: totalAmount/paidAmount/membershipId 등 "그 시점 실제 결제 내역"은<br/>이력 보존을 위해 그대로 둠 — 서비스는 이미 제공됐으므로 방문/회원권/구독<br/>사용 이력은 안 건드리고 받은 돈만 돌려줌
            S->>S: 고객 환불 횟수 집계 + 미수금 재계산
        end
    end
    S-->>Ctrl: BookingResponse
    Ctrl-->>C: 200
```

### `GET /bookings/{id}/refunds` (all) `BKG-10` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingController
    participant S as BookingService
    participant Repo as BookingRepository
    participant RefundRepo as BookingRefundRepository

    C->>Ctrl: GET .../refunds
    Ctrl->>S: listRefunds(shopId, bookingId)
    S->>Repo: findById(bookingId)
    Repo-->>S: booking (없으면/다른매장 BOOKING_NOT_FOUND)
    S->>RefundRepo: findByBookingIdOrderByCreatedAtAsc(bookingId)
    S-->>Ctrl: List<RefundLineItemResponse>
    Ctrl-->>C: 200
```

---

## 6-1. Booking Group (그룹 예약)

### `POST /booking-groups` (all) `BKGRP-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingGroupController
    participant S as BookingService
    participant ShopRepo as ShopRepository
    participant ShopUserRepo as ShopUserRepository
    participant CustRepo as CustomerRepository
    participant GroupRepo as BookingGroupRepository

    C->>Ctrl: POST /booking-groups {customerId, visits: [{serviceId, shopUserId?, date, startTime, note?}, ...]}
    Ctrl->>S: createBookingGroup(shopId, request, actorShopUserId)
    S->>ShopRepo: findById(shopId)
    ShopRepo-->>S: shop (없으면 SHOP_NOT_FOUND)
    S->>ShopUserRepo: findById(actorShopUserId)
    ShopUserRepo-->>S: actor 또는 null
    S->>CustRepo: findById + 매장 소속 확인 (CUSTOMER_NOT_FOUND)
    S->>GroupRepo: save(BookingGroup) + 그룹 예약번호 1개 발급
    loop visits 배열의 서비스마다
        Note over S: POST /bookings의 createSingleBooking을 그대로 재사용<br/>(서비스/담당자 조회, 3종 겹침 검사 전부 동일)
        S->>S: createSingleBooking(... group=이 그룹)
    end
    S->>S: recalculateUnpaidStats(customer)
    S-->>Ctrl: BookingGroupResponse(groupId, bookings[], payments=[])
    Ctrl-->>C: 201
```

### `POST /booking-groups/{id}/payments` (all) `BKGRP-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingGroupController
    participant S as BookingService
    participant GroupRepo as BookingGroupRepository
    participant ShopUserRepo as ShopUserRepository
    participant Repo as BookingRepository
    participant ItemRepo as BookingItemRepository
    participant GroupPayRepo as BookingGroupPaymentRepository
    participant MemRepo as CustomerMembershipRepository
    participant SubRepo as CustomerSubscriptionItemRepository

    C->>Ctrl: POST .../payments {perBooking: [{bookingId, discountAmount?, useMembershipId?, useSubscriptionItemId?}, ...], payments[], updatedPayments[]?, deletedPaymentIds[]?, applyCreditAmount?, resetConfirmation?}
    Ctrl->>S: processGroupPayment(shopId, groupId, request, actorShopUserId)
    S->>GroupRepo: findById + 매장 소속 확인 (BOOKING_NOT_FOUND)
    S->>ShopUserRepo: findById(actorShopUserId)
    ShopUserRepo-->>S: actor 또는 null
    loop perBooking 각 항목
        S->>Repo: findById(bookingId) + 이 그룹 소속 확인 (BOOKING_NOT_FOUND)
        S->>ItemRepo: findByBookingId(booking.id)
        ItemRepo-->>S: item (없으면 BOOKING_NOT_FOUND)
    end
    S->>S: 그룹/각 예약이 전에 쓰던 회원권·구독·크레딧 전부 되돌림(reverse)
    alt resetConfirmation == true
        S->>S: 각 예약 resetPaymentConfirmation + 그룹 영수증번호 clear
        S->>GroupPayRepo: deleteByBookingGroupId(groupId)
        S->>S: group.updateCreditDelta(0)
    else 일반 결제
        S->>GroupPayRepo: deletedPaymentIds 각 줄 findByIdAndBookingGroupId + delete<br/>(없으면 PAYMENT_NOT_FOUND)
        S->>GroupPayRepo: updatedPayments 각 줄 findByIdAndBookingGroupId + update<br/>(없으면 PAYMENT_NOT_FOUND, deletedPaymentIds에 겹치면 스킵)
        rect rgb(245,245,245)
            Note over S: 1단계 — 예약별 할인 적용한 청구액(billedAmount[i])부터 구함
            loop 예약마다
                opt useMembershipId[i]
                    S->>MemRepo: 검증 + billedAmount[i] 기준으로 차감
                end
                opt useSubscriptionItemId[i] (회원권 차감 후 남은 금액 기준)
                    S->>SubRepo: 검증 + 차감
                end
                Note over S: remainingDue[i] = billedAmount[i] - 회원권 - 구독 차감분
            end
        end
        rect rgb(245,245,245)
            Note over S: 2단계 — 그룹 전체 합계 결제수단을 예약 순서대로 워터폴로 분배
            S->>GroupPayRepo: 기존 그룹 결제줄 합계부터 remainingDue[]에 순서대로 채움
            loop payments 배열의 각 줄 (카드/현금/계좌이체)
                S->>GroupPayRepo: save(BookingGroupPayment) — 그룹 전체에 쪼개지지 않고 그대로 저장
                S->>S: 남은 금액을 remainingDue[] 포인터를 이어가며 예약별로 분배(newlyPaid[i])
            end
            opt 그 포인터가 끝까지 가도 남는 금액 (그룹 전체 초과결제)
                S->>S: groupExcess에 누적
            end
        end
        rect rgb(245,245,245)
            Note over S: 3단계 — 선결제(크레딧)도 같은 워터폴, 그룹 레벨 초과분만 고객 크레딧에 적립
            opt applyCreditAmount
                S->>S: min(요청액, 고객 잔액, 그룹 전체 남은 금액)만큼 remainingDue[]에 분배
            end
            S->>S: netGroupCreditDelta = 크레딧 사용분 - groupExcess<br/>group.updateCreditDelta(netGroupCreditDelta)
        end
        opt 그룹 결제 확인을 처음 누른 순간
            S->>S: 그룹 영수증번호 발급(그룹 전체가 하나 공유)
        end
        loop 예약마다
            S->>S: booking.processPayment(finalPaid[i], creditPerBooking[i], 회원권/구독 차감분, ...)
        end
    end
    S->>S: 고객 방문 집계 + 미수금 재계산
    S-->>Ctrl: BookingGroupResponse
    Ctrl-->>C: 200
```

**주목할 점**: 단건 `processPayment`와 똑같이 "할인→회원권→구독" 순서로 예약 하나하나에 적용하는
로직은 그대로 재사용하고, **카드/현금/계좌이체/선결제처럼 "어느 서비스 돈인지 안 가리는"
결제수단만 예약 순서대로 워터폴로 분배**함 — 그래서 돈이 어디서 왔는지와 무관하게 각 예약의
`paidAmount`가 정확히 계산되지만, 실제 결제 줄(`BookingGroupPayment`)은 예약별로 쪼개지 않고
그룹에 그대로 저장됨("카드 70,001원 결제"가 서비스별로 안 쪼개져서 수납 이력에 한 줄로 보이는
이유).

### `GET /booking-groups/{id}/payments` (all) `BKGRP-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingGroupController
    participant S as BookingService
    participant GroupRepo as BookingGroupRepository
    participant PayRepo as BookingGroupPaymentRepository

    C->>Ctrl: GET .../payments
    Ctrl->>S: listGroupPayments(shopId, groupId)
    S->>GroupRepo: findById(groupId)
    GroupRepo-->>S: group (없으면/다른매장 BOOKING_NOT_FOUND)
    S->>PayRepo: findByBookingGroupIdOrderByCreatedAtAsc(groupId)
    S-->>Ctrl: List<PaymentLineItemResponse>
    Ctrl-->>C: 200
```

### `PATCH /booking-groups/{id}` (all, 메모 전용) `BKGRP-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingGroupController
    participant S as BookingService
    participant Repo as BookingGroupRepository

    C->>Ctrl: PATCH /booking-groups/{id} {note}
    Ctrl->>S: updateGroupNote(shopId, groupId, note)
    S->>Repo: findById(groupId)
    Repo-->>S: group (없으면/다른매장 BOOKING_NOT_FOUND)
    S->>S: group.updateNote(note)
    Note over S: 결제/금액 로직과 완전히 분리된 단순 업데이트 —<br/>서비스별 Booking.note와 별개로, 그룹에 속한 모든 예약 응답에 같은 값이 실림
    S-->>Ctrl: BookingGroupNoteResponse
    Ctrl-->>C: 200
```

### `POST /booking-groups/{id}/refund` (OWNER, MANAGER) `BKGRP-05` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingGroupController
    participant S as BookingService
    participant GroupRepo as BookingGroupRepository
    participant Repo as BookingRepository
    participant ShopUserRepo as ShopUserRepository
    participant PayRepo as BookingGroupPaymentRepository
    participant RefundRepo as BookingGroupRefundRepository

    C->>Ctrl: POST .../refund {refunds: [...], creditRefundAmount?, note}
    Ctrl->>S: refundBookingGroup(shopId, groupId, request, actorShopUserId)
    S->>GroupRepo: findById + 매장 소속 확인 (BOOKING_NOT_FOUND)
    S->>Repo: findByBookingGroupIdOrderByStartsAtAsc(groupId)
    Repo-->>S: List<Booking> (비어있으면 BOOKING_NOT_FOUND)
    S->>ShopUserRepo: findById(actorShopUserId)
    ShopUserRepo-->>S: actor 또는 null
    alt 예약 중 하나라도 이미 REFUNDED
        S-->>C: BOOKING_ALREADY_REFUNDED (409)
    else 예약 중 하나라도 결제 확인 전
        S-->>C: BOOKING_NOT_REFUNDABLE (409)
    else
        S->>PayRepo: findByBookingGroupIdOrderByCreatedAtAsc → totalPaid 합계
        PayRepo-->>S: payments, totalPaid
        alt payments 비어있음 AND 그룹 전체가 쓴 크레딧도 0
            S-->>C: BOOKING_NOT_REFUNDABLE (409)
        else 환불 요청 합계 > totalPaid
            S-->>C: BOOKING_REFUND_EXCEEDS_PAID (409)
        else
            loop 환불 요청 줄마다
                S->>RefundRepo: save(BookingGroupRefund) — 그룹 전체에 귀속, 예약별로 안 쪼갬
            end
            opt creditRefundAmount
                S->>S: customer.adjustCredit(+금액)
            end
            S->>S: 요청된 크레딧 환불 총액을 각 예약 자신의 creditDelta 몫까지<br/>순서대로 워터폴로 돌려줌
            loop 그룹에 속한 각 예약
                S->>S: booking.markRefunded(이_예약_몫, actor)
            end
            S->>S: 고객 미수금 재계산
        end
    end
    S-->>Ctrl: BookingGroupResponse
    Ctrl-->>C: 200
```

**주목할 점**: "서비스 하나만 부분 환불"은 지원 안 하고, 그룹에 속한 예약 전부를 **한 번에
원자적으로 REFUNDED로** 바꾸는 동작만 지원함 — 그룹 결제 확인이 항상 그룹 전체를 한 번에
처리하는 것과 대칭되는 설계.

### `GET /booking-groups/{id}/refunds` (all) `BKGRP-06` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingGroupController
    participant S as BookingService
    participant Repo as BookingGroupRefundRepository
    participant GroupRepo as BookingGroupRepository

    C->>Ctrl: GET .../refunds
    Ctrl->>S: listGroupRefunds(shopId, groupId)
    S->>GroupRepo: findById(groupId)
    GroupRepo-->>S: group (없으면/다른매장 BOOKING_NOT_FOUND)
    S->>Repo: findByBookingGroupIdOrderByCreatedAtAsc(groupId)
    S-->>Ctrl: List<RefundLineItemResponse>
    Ctrl-->>C: 200
```

### `POST /booking-groups/{id}/photos` (all, multipart) / `DELETE /booking-groups/{id}/photos/{id}` (all) `BKGRP-07` ✅ `BKGRP-08` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as BookingGroupController
    participant S as BookingPhotoService
    participant GroupRepo as BookingGroupRepository
    participant ShopUserRepo as ShopUserRepository
    participant PhotoRepo as BookingPhotoRepository
    participant S3 as S3Client
    participant S3Url as S3PhotoUrlService

    alt POST (업로드)
        C->>Ctrl: file + type(before/after)
        Ctrl->>S: uploadPhoto(shopId, groupId, type, file, actorShopUserId)
        S->>GroupRepo: findById + 매장 소속 확인 (BOOKING_NOT_FOUND)
        S->>ShopUserRepo: findById(actorShopUserId)
        ShopUserRepo-->>S: actor 또는 null
        S->>S: assertPhotoLimitNotExceeded(group, type)
        alt group.shop.plan == null
            Note over S: 플랜 없음 → 무제한 통과
        else maxPhotoPerSession == null
            S-->>C: PLAN_PHOTO_LIMIT_EXCEEDED (409)
            Note over S: 플랜은 있는데 이 필드만 null = 업로드 자체가 불가
        else
            S->>PhotoRepo: countByBookingGroupIdAndType(groupId, type)
            alt 기존 장수 >= maxPhotoPerSession
                S-->>C: PLAN_PHOTO_LIMIT_EXCEEDED (409)
            end
        end
        alt type이 before/after가 아님 OR contentType이 jpg/png/webp가 아님
            S-->>C: INVALID_INPUT (400)
        else
            S->>S3: putObject("treatment-photos/{shopId}/{groupId}/{uuid}.ext")
            S->>PhotoRepo: save(BookingPhoto)
            S->>S3Url: presignGetUrl(새 key)
            S-->>Ctrl: BookingPhotoResponse
            Ctrl-->>C: 201
        end
    else DELETE (삭제)
        C->>Ctrl: DELETE .../photos/{photoId}
        Ctrl->>S: deletePhoto(shopId, groupId, photoId)
        S->>GroupRepo: findById + 매장 소속 확인 (BOOKING_NOT_FOUND)
        S->>PhotoRepo: findByIdAndBookingGroupId(photoId, groupId)
        PhotoRepo-->>S: photo (없으면 PHOTO_NOT_FOUND)
        alt 없음
            S-->>C: PHOTO_NOT_FOUND (404)
        else
            S->>S3: deleteObject(기존 key)
            S->>PhotoRepo: delete(photo)
            Ctrl-->>C: 200
        end
    end
```

**주목할 점**: 사진은 예약(Booking)이 아니라 **그룹(방문) 단위**로 저장됨(2026-10-14 변경) — 한
방문에 서비스가 여러 개여도 전/후 사진은 보통 한 번씩만 찍으므로, 같은 그룹에 속한 예약들은 전부
같은 사진을 공유해서 보여줌(`GET /customers/{id}/bookings` 응답 참고, 4장).
`assertPhotoLimitNotExceeded`는 2026-11-24 신규 — `maxPhotoPerSession`의 null 의미가
`maxStaff`와 **정반대**임에 주의: 플랜 자체가 없으면 무제한이지만, 플랜은 있는데 이 필드만
null이면 "업로드 자체가 불가"(0장)임. 한도는 전/후(`before`/`after`) **각각 따로** 셈.

---

## 7. Consultation (상담)

### `POST /consultations` (all) `CONSULT-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ConsultationController
    participant S as ConsultationService
    participant ShopRepo as ShopRepository
    participant CustRepo as CustomerRepository
    participant ShopUserRepo as ShopUserRepository
    participant ConsultRepo as ConsultationRepository
    participant BookingRepo as BookingRepository

    C->>Ctrl: POST /consultations {customerId, shopUserId?, date, startTime, endTime, note?}
    Ctrl->>S: createConsultation(shopId, request, actorShopUserId)
    S->>ShopRepo: findById(shopId)
    ShopRepo-->>S: shop (없으면 SHOP_NOT_FOUND)
    S->>ShopUserRepo: findById(actorShopUserId)
    ShopUserRepo-->>S: actor 또는 null
    Note over S,ShopUserRepo: createdBy 감사 기록용(실패해도 null로 진행)
    S->>CustRepo: findById + 매장 소속 확인 (CUSTOMER_NOT_FOUND)
    opt shopUserId 있음
        S->>ShopUserRepo: findById + 매장 소속 확인 (STAFF_NOT_FOUND)
    end
    alt endTime <= startTime
        S-->>C: INVALID_INPUT (400)
    else
        opt shopUserId 있음 (담당자 축)
            S->>ConsultRepo: findFirstByShopUserId...(상담 테이블 자기 겹침)
            ConsultRepo-->>S: 겹침 있음/없음
            alt 겹침
                S-->>C: CONSULTATION_TIME_CONFLICT (409) "이미 다른 상담이 있어요"
            end
            S->>BookingRepo: findFirstByShopUserId...(예약 테이블 교차검사)
            BookingRepo-->>S: 겹침 있음/없음
            alt 겹침
                S-->>C: CONSULTATION_TIME_CONFLICT (409) "이미 다른 예약이 있어요"
            end
        end
        S->>ConsultRepo: findFirstByCustomerId...(상담 테이블 자기 겹침, 고객 축)
        ConsultRepo-->>S: 겹침 있음/없음
        alt 겹침
            S-->>C: CONSULTATION_TIME_CONFLICT (409)
        end
        S->>BookingRepo: findFirstByCustomerId...(예약 테이블 교차검사, 고객 축)
        BookingRepo-->>S: 겹침 있음/없음
        alt 겹침
            S-->>C: CONSULTATION_TIME_CONFLICT (409)
        end
        S->>ConsultRepo: save(Consultation, status=CONFIRMED)
        S-->>Ctrl: ConsultationResponse
        Ctrl-->>C: 201
    end
```

**주목할 점**: 겹침 검사가 **자기 테이블(상담) 2개 + Booking 테이블 교차검사 2개, 총 4번** —
같은 상담자나 고객이 같은 시간에 "상담"과 "예약" 둘 다 잡혀 있으면 막는 교차검사 범위를
사용자가 명시적으로 선택함(`BookingService.createBooking`도 반대 방향으로 Consultation 테이블을
교차검사함 — 양방향으로 서로를 막아줌).

### `GET /consultations` (all) `CONSULT-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ConsultationController
    participant S as ConsultationService
    participant Repo as ConsultationRepository

    C->>Ctrl: GET /consultations?from=&to=
    Ctrl->>S: listConsultations(shopId, from, to)
    S->>Repo: findByShopIdAndStartsAtBetweenOrderByStartsAtAscIdAsc
    Repo-->>S: List<Consultation>
    S-->>Ctrl: List<ConsultationResponse>
    Ctrl-->>C: 200
```

### `PATCH /consultations/{id}` (all) `CONSULT-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ConsultationController
    participant S as ConsultationService
    participant Repo as ConsultationRepository
    participant ShopUserRepo as ShopUserRepository

    C->>Ctrl: PATCH /consultations/{id} {shopUserId?, date, startTime, endTime, status, note}
    Ctrl->>S: updateConsultation(shopId, consultationId, request, actorShopUserId)
    S->>Repo: findById + 매장 소속 확인 (CONSULTATION_NOT_FOUND)
    S->>ShopUserRepo: findById(actorShopUserId)
    ShopUserRepo-->>S: actor 또는 null
    opt shopUserId 있음
        S->>ShopUserRepo: findById + 매장 소속 확인 (STAFF_NOT_FOUND)
    end
    alt endTime <= startTime
        S-->>C: INVALID_INPUT (400)
    else
        Note over S: POST와 동일한 4단계 겹침 검사(자기 자신은 AndIdNot으로 제외)
        S->>S: consultation.update(shopUser, startsAt, endsAt, status, note, actor)
        S-->>Ctrl: ConsultationResponse
        Ctrl-->>C: 200
    end
```

### `DELETE /consultations/{id}` (all) `CONSULT-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ConsultationController
    participant S as ConsultationService
    participant Repo as ConsultationRepository
    participant BookingRepo as BookingRepository

    C->>Ctrl: DELETE /consultations/{id}
    Ctrl->>S: deleteConsultation(shopId, consultationId)
    S->>Repo: findById + 매장 소속 확인 (CONSULTATION_NOT_FOUND)
    S->>BookingRepo: existsByConsultationId(consultationId)
    alt 이 상담에서 나온 예약이 있음
        S-->>C: CONSULTATION_HAS_BOOKINGS (409)
    else
        S->>Repo: delete(consultation)
        S-->>Ctrl: void
        Ctrl-->>C: 200
    end
```

**주목할 점**: 상담에서 "예약 잡기"로 만들어진 예약이 하나라도 있으면 그 상담은 못 지움 — 예약의
`consultation_id` FK가 그 상담을 참조하고 있어서, 상담을 먼저 지우면 "이 예약이 어느 상담에서
나왔는지" 추적이 끊어지기 때문.

---

## 8. Dashboard

### `GET /dashboard` (OWNER, MANAGER) `DASH-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as DashboardController
    participant S as DashboardService
    participant BookingRepo as BookingRepository
    participant ItemRepo as BookingItemRepository
    participant CustRepo as CustomerRepository
    participant ConsultRepo as ConsultationRepository

    C->>Ctrl: GET /dashboard
    Ctrl->>S: getDashboard(shopId)
    rect rgb(245,245,245)
        Note over S: 오늘/어제 예약 건수
        S->>BookingRepo: findByShopIdAndStartsAtBetween(오늘 범위) — 취소 제외
        BookingRepo-->>S: List<Booking>
        S->>BookingRepo: findByShopIdAndStartsAtBetween(어제 범위) — 취소 제외
        BookingRepo-->>S: List<Booking>
    end
    rect rgb(245,245,245)
        Note over S: 최근 6개월 월별 매출(이번 달/지난 달 비교용 포함)
        S->>BookingRepo: findByShopIdAndPaymentConfirmedAtIsNotNullOrderByPaymentConfirmedAtDesc<br/>(6개월치만 필터)
        BookingRepo-->>S: List<Booking>
        S->>S: 월별로 묶어서 paidAmount 합산 × 6
    end
    rect rgb(245,245,245)
        Note over S: 이번 달 인기 서비스 Top 5
        S->>ItemRepo: findByBookingShopIdAndBookingStartsAtBetween(이번 달)
        ItemRepo-->>S: List<BookingItem>
        S->>S: 서비스명으로 그룹핑 후 건수 내림차순 상위 5개
    end
    rect rgb(245,245,245)
        Note over S: 직원별 오늘 현황(완료/전체) — 예약은 결제완료(PAID) 기준,<br/>상담은 결제 개념이 없어 종료시각이 지났는지로 판단
        S->>S: 오늘 예약을 담당자별로 그룹핑 → PAID 건수 집계
        S->>ConsultRepo: findByShopIdAndStartsAtBetween(오늘) — 취소 제외
        ConsultRepo-->>S: List<Consultation>
        S->>S: 오늘 상담을 담당자별로 그룹핑 → 종료시각 지난 건수 집계
    end
    rect rgb(245,245,245)
        Note over S: 미수금 있는 고객 전체 + 이번/지난달 신규 고객 수
        S->>CustRepo: findByShopIdAndUnpaidAmountGreaterThanOrderByUnpaidAmountDesc(0)
        CustRepo-->>S: List<Customer>
        S->>CustRepo: countByShopIdAndCreatedAtBetween(이번 달 / 지난 달)
        CustRepo-->>S: count
    end
    S-->>Ctrl: DashboardResponse
    Ctrl-->>C: 200
```

**주목할 점**: 여러 도메인(Booking/Customer/Consultation)에 걸친 **읽기 전용 집계**라 어느 한쪽
서비스에 끼워 넣지 않고 별도 도메인으로 분리됨. "완료"는 `BookingStatus.COMPLETED` 같은 전용
상태가 아니라 **결제 완료(PaymentStatus.PAID) 여부**로 판단 — 프론트가 아직 예약상태/결제상태를
하나로 합친 모델을 써서 COMPLETED를 UI 어디서도 실제로 설정할 수 없기 때문. 직원 "오늘 휴무"
카드는 코드베이스에 휴무/연차 개념 자체가 없어서 범위 밖으로 빠짐.

### `GET /dashboard/staff` (STAFF) `DASH-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as DashboardController
    participant S as DashboardService
    participant ShopUserRepo as ShopUserRepository
    participant BookingRepo as BookingRepository
    participant ItemRepo as BookingItemRepository
    participant ConsultRepo as ConsultationRepository

    C->>Ctrl: GET /dashboard/staff
    Ctrl->>S: getStaffDashboard(shopId, actorShopUserId)
    S->>ShopUserRepo: findById(actorShopUserId)
    alt 없음
        ShopUserRepo-->>S: empty
        S-->>C: STAFF_NOT_FOUND (404)
    else
        ShopUserRepo-->>S: self
        S->>BookingRepo: findByShopIdAndStartsAtBetween(오늘) → 본인이 담당자인 것만 필터
        BookingRepo-->>S: List<Booking>
        S->>ItemRepo: findByBookingIdIn(배치 로딩)
        ItemRepo-->>S: Map<bookingId, BookingItem>
        S->>ConsultRepo: findByShopIdAndStartsAtBetween(오늘) → 본인이 담당자인 것만 필터
        ConsultRepo-->>S: List<Consultation>
        S-->>Ctrl: StaffDashboardResponse(오늘 예약/상담만, 매출·미수금 없음)
        Ctrl-->>C: 200
    end
```

**주목할 점**: `GET /dashboard`(OWNER/MANAGER용)와 완전히 분리된 메서드 — 매장 전체 매출/미수금처럼
민감한 집계는 응답에 아예 담지 않고, **본인이 담당자로 배정된 오늘 예약/상담만** 돌려줌. 기존
`getDashboard()` 로직은 한 줄도 안 건드리고 별도 메서드로 추가됨(2026-10-19).


---

## 9. Membership (회원권)

### `POST /membership-plans` (OWNER, MANAGER) `MBR-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as MembershipPlanController
    participant S as MembershipPlanService
    participant ShopRepo as ShopRepository
    participant SvcRepo as ServiceRepository
    participant ShopUserRepo as ShopUserRepository
    participant Repo as MembershipPlanRepository

    C->>Ctrl: POST /membership-plans {name, type, serviceId?, price, grantedAmount?, grantedCount?, validDays?}
    Ctrl->>S: createPlan(shopId, request, actorShopUserId)
    S->>ShopRepo: findById(shopId)
    ShopRepo-->>S: shop (없으면 SHOP_NOT_FOUND)
    S->>ShopUserRepo: findById(actorShopUserId)
    ShopUserRepo-->>S: actor 또는 null
    alt type == COUNT (횟수형)
        alt serviceId == null
            S-->>C: INVALID_INPUT (400) "서비스를 선택해주세요"
        else
            S->>SvcRepo: findById(serviceId)
            SvcRepo-->>S: service (없으면/다른매장 SERVICE_NOT_FOUND)
            alt 없음 OR 다른 매장 소속
                S-->>C: SERVICE_NOT_FOUND (404)
            end
        end
    else type == AMOUNT (금액형)
        alt serviceId != null
            S-->>C: INVALID_INPUT (400) "서비스를 지정할 수 없습니다"
        end
    end
    alt type == AMOUNT
        alt grantedAmount == null
            S-->>C: INVALID_INPUT (400)
        else grantedCount != null
            S-->>C: INVALID_INPUT (400) "충전 횟수를 입력할 수 없습니다"
        end
    else type == COUNT
        alt grantedCount == null
            S-->>C: INVALID_INPUT (400)
        else grantedAmount != null
            S-->>C: INVALID_INPUT (400) "충전 금액을 입력할 수 없습니다"
        end
    end
    S->>Repo: save(MembershipPlan.builder()...)
    S-->>Ctrl: MembershipPlanResponse
    Ctrl-->>C: 201
```

**주목할 점**: 금액형/횟수형이 **서로 반대쪽 필드를 명시적으로 금지**함(둘 다 `INVALID_INPUT`) —
"안 쓰면 그냥 무시" 방식이 아니라 "잘못 섞어 보내면 바로 에러"로 막아서, 저장된 데이터에 두 타입이
섞인 반쪽짜리 상태가 생기지 않게 함. `SubscriptionPlanItem`의 항목별 검증도 같은 철학(이월
여부까지 한 축 더 있음).

### `GET /membership-plans` (all) `MBR-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as MembershipPlanController
    participant S as MembershipPlanService
    participant Repo as MembershipPlanRepository

    C->>Ctrl: GET /membership-plans
    Ctrl->>S: listPlans(shopId)
    S->>Repo: findByShopIdAndIsDeletedFalse(shopId)
    S-->>Ctrl: List<MembershipPlanResponse>
    Ctrl-->>C: 200
```

### `PATCH /membership-plans/{id}` / `DELETE /membership-plans/{id}` (OWNER, MANAGER) `MBR-03` ✅ `MBR-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as MembershipPlanController
    participant S as MembershipPlanService
    participant Repo as MembershipPlanRepository
    participant ShopUserRepo as ShopUserRepository

    alt PATCH (수정)
        C->>Ctrl: {name, serviceId?, price, grantedAmount?, grantedCount?, validDays, isActive}
        Ctrl->>S: updatePlan(shopId, planId, request, actorShopUserId)
        S->>Repo: findById(planId)
        Repo-->>S: plan (없으면/삭제됨/다른매장 MEMBERSHIP_PLAN_NOT_FOUND)
        alt 없음 OR 삭제됨 OR 다른 매장
            S-->>C: MEMBERSHIP_PLAN_NOT_FOUND (404)
        else
            Note over S: 생성 때와 같은 타입별 검증(resolveService + validateGrantedValues) 재적용
            alt isActive=true AND 연결된 서비스가 비활성/삭제 (변경 2026-11-04)
                S-->>C: MEMBERSHIP_PLAN_SERVICE_INACTIVE (409)
            else
                S->>ShopUserRepo: findById(actorShopUserId)
                ShopUserRepo-->>S: actor 또는 null
                S->>S: plan.update(name, service, price, grantedAmount, grantedCount, validDays, isActive, actor)
                S-->>Ctrl: MembershipPlanResponse
                Ctrl-->>C: 200
            end
        end
    else DELETE (소프트 삭제)
        C->>Ctrl: DELETE
        Ctrl->>S: deletePlan(shopId, planId)
        S->>Repo: findById(planId)
        Repo-->>S: plan (없으면/삭제됨/다른매장 MEMBERSHIP_PLAN_NOT_FOUND)
        alt 없음 OR 삭제됨 OR 다른 매장
            S-->>C: MEMBERSHIP_PLAN_NOT_FOUND (404)
        else
            alt plan.isActive == true
                S-->>C: MEMBERSHIP_PLAN_STILL_ACTIVE (409)
            else
                S->>S: plan.delete()
                S-->>Ctrl: void
                Ctrl-->>C: 204
            end
        end
    end
```

### `GET /memberships` (all) / `PATCH /memberships/{id}` (OWNER, MANAGER) `MBR-05` ✅ `MBR-06` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerMembershipController
    participant S as CustomerMembershipService
    participant Repo as CustomerMembershipRepository
    participant TxRepo as MembershipTransactionRepository
    participant ShopUserRepo as ShopUserRepository

    alt GET /memberships (매장 전체 현황)
        C->>Ctrl: GET
        Ctrl->>S: listAllForShop(shopId)
        S->>Repo: findByCustomer_Shop_IdOrderByPurchasedAtDesc(shopId)
        Repo-->>S: List<CustomerMembership>
    else PATCH /memberships/{id} (유효기간 + 잔여량 조정)
        C->>Ctrl: {expiresAt, remainingValue?}
        Ctrl->>S: adjust(shopId, membershipId, request, actorShopUserId)
        S->>Repo: findById(membershipId)
        Repo-->>S: membership (없으면/다른매장 CUSTOMER_MEMBERSHIP_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_MEMBERSHIP_NOT_FOUND (404)
        else
            S->>ShopUserRepo: findById(actorShopUserId)
            ShopUserRepo-->>S: actor 또는 null
            S->>S: membership.updateExpiresAt(expiresAt)<br/>membership.markUpdatedBy(actor)
            opt remainingValue가 옴
                S->>S: before = membership.remainingValue<br/>membership.setRemainingValue(new)<br/>delta = new - before
                alt delta != 0
                    S->>TxRepo: save(note="직원 조정")
                else delta == 0
                    Note over S,TxRepo: 값이 실제로 안 바뀌었으면 장부에 안 남김
                end
            end
        end
    end
    S-->>Ctrl: Response(List/단건)
    Ctrl-->>C: 200
```

**주목할 점**: 조정이 "장부에 남을지 말지"는 **값이 실제로 바뀌었는지(delta != 0)**로만 결정됨 —
직원이 조정 화면에서 아무 변경 없이 저장을 눌러도 `MembershipTransaction`에 0원짜리 기록이
쌓이지 않도록 하는 가드. `SubscriptionItem.adjustItemRemaining`도 동일한 패턴.

### `POST /memberships/{id}/refund` / `GET /memberships/{id}/refunds` (환불 POST는 OWNER, MANAGER) `MBR-07` ✅ `MBR-08` ✅

> 2026-10-14 구현, 2026-10-31 뒤늦게 문서화(§9 "뒤늦게 문서화된 이유" 참고).

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerMembershipController
    participant S as CustomerMembershipService
    participant Repo as CustomerMembershipRepository
    participant TxRepo as MembershipTransactionRepository
    participant RefundRepo as MembershipRefundRepository
    participant ShopUserRepo as ShopUserRepository

    alt POST .../refund
        C->>Ctrl: {refunds: [{method, amount}], note?}
        Ctrl->>S: refund(shopId, membershipId, request, actorShopUserId)
        S->>Repo: findById(membershipId)
        Repo-->>S: membership (없으면/다른매장 CUSTOMER_MEMBERSHIP_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_MEMBERSHIP_NOT_FOUND (404)
        else
            alt membership.isRefunded == true
                S-->>C: MEMBERSHIP_ALREADY_REFUNDED (409)
            else pricePaid <= 0
                S-->>C: MEMBERSHIP_NOT_REFUNDABLE (409)
            else 환불 요청 합계 > pricePaid
                S-->>C: MEMBERSHIP_REFUND_EXCEEDS_PAID (409)
            else
                S->>ShopUserRepo: findById(actorShopUserId)
                ShopUserRepo-->>S: actor 또는 null
                loop 환불 요청 줄마다
                    S->>RefundRepo: save(MembershipRefund)
                end
                S->>S: before = remainingValue<br/>membership.setRemainingValue(0)<br/>delta = 0 - before
                opt delta != 0
                    S->>TxRepo: save(note="환불로 잔여 소멸")
                end
                S->>S: membership.markRefunded(actor) — 재사용 완전 차단(터미널)
            end
        end
    else GET .../refunds
        C->>Ctrl: GET
        Ctrl->>S: listRefunds(shopId, membershipId)
        S->>Repo: findById(membershipId)
        Repo-->>S: membership (없으면/다른매장 CUSTOMER_MEMBERSHIP_NOT_FOUND)
        S->>RefundRepo: findByCustomerMembershipIdOrderByCreatedAtAsc(membershipId)
    end
    S-->>Ctrl: Response(단건/List)
    Ctrl-->>C: 200
```

**주목할 점**: 예약 환불(`BKG-09`)과 거의 같은 패턴(직원이 직접 금액/방법 입력, `ProcessRefundRequest`
재사용)이지만, 예약은 "받은 돈만 돌려주고 나머지 이력은 안 건드리는" 반면 회원권은 환불 즉시
**남은 금액/횟수를 0으로 소멸**시켜서 재사용을 완전히 막음 — 구매 금액 일부만 환불해도 잔여
전체가 사라지는 구조(부분 환불이라는 개념 자체가 없음). `creditRefundAmount`는
`ProcessRefundRequest`에 필드는 있지만 이 도메인에선 안 읽음(무시).

---

## 10. Subscription (정기구독)

### `POST /subscription-plans` (OWNER, MANAGER) `SUB-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as SubscriptionPlanController
    participant S as SubscriptionPlanService
    participant ShopRepo as ShopRepository
    participant SvcRepo as ServiceRepository
    participant Repo as SubscriptionPlanRepository
    participant ItemRepo as SubscriptionPlanItemRepository
    participant ShopUserRepo as ShopUserRepository

    C->>Ctrl: POST /subscription-plans {name, price, durationMonths, items: [...]}
    Ctrl->>S: createPlan(shopId, request, actorShopUserId)
    S->>ShopRepo: findById(shopId)
    ShopRepo-->>S: shop (없으면 SHOP_NOT_FOUND)
    S->>ShopUserRepo: findById(actorShopUserId)
    ShopUserRepo-->>S: actor 또는 null
    S->>Repo: save(SubscriptionPlan.builder()...)
    loop 요청의 항목(item)마다
        alt item.type == AMOUNT (금액형, 서비스 무관)
            alt serviceId 지정됨 OR name 없음 OR amountPerCycle 없음 OR countPerCycle 있음
                S-->>C: INVALID_INPUT (400)
            else
                alt allowRollover인데 rolloverCapAmount 없음, 또는 반대
                    S-->>C: INVALID_INPUT (400)
                end
            end
        else item.type == COUNT (횟수형, 서비스 전용)
            alt serviceId 없음 OR name 있음 OR countPerCycle 없음 OR amountPerCycle 있음 OR 이월 설정함
                S-->>C: INVALID_INPUT (400)
            else
                S->>SvcRepo: findById(serviceId)
                SvcRepo-->>S: service (없으면/다른매장 SERVICE_NOT_FOUND)
                alt 없음 OR 다른 매장 소속
                    S-->>C: SERVICE_NOT_FOUND (404)
                end
            end
        end
        S->>ItemRepo: save(SubscriptionPlanItem)
    end
    S-->>Ctrl: SubscriptionPlanResponse
    Ctrl-->>C: 201
```

**주목할 점**: 회원권 상품보다 검증 축이 하나 더 많음 — 금액형/횟수형 구분에 **이월(rollover) 허용
여부**까지 교차 검증함(횟수형은 이월 자체가 아예 불가능, 금액형만 "이월 허용 + 한도" 쌍으로
설정 가능). 항목은 리스트라 **루프 안에서 항목 개수만큼 같은 검증이 반복**됨.

### `GET /subscription-plans` (all) `SUB-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as SubscriptionPlanController
    participant S as SubscriptionPlanService
    participant Repo as SubscriptionPlanRepository
    participant ItemRepo as SubscriptionPlanItemRepository

    C->>Ctrl: GET /subscription-plans
    Ctrl->>S: listPlans(shopId)
    S->>Repo: findByShopIdAndIsDeletedFalse(shopId)
    Repo-->>S: List<SubscriptionPlan>
    S->>ItemRepo: findBySubscriptionPlanIdIn(상품id들)
    ItemRepo-->>S: List<SubscriptionPlanItem>
    S->>S: 상품id별로 항목들을 묶어서 응답에 같이 실음
    S-->>Ctrl: List<SubscriptionPlanResponse>
    Ctrl-->>C: 200
```

### `PATCH /subscription-plans/{id}` / `DELETE /subscription-plans/{id}` (OWNER, MANAGER) `SUB-03` ✅ `SUB-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as SubscriptionPlanController
    participant S as SubscriptionPlanService
    participant Repo as SubscriptionPlanRepository
    participant ItemRepo as SubscriptionPlanItemRepository

    participant ShopUserRepo as ShopUserRepository

    alt PATCH (수정)
        C->>Ctrl: {name, price, durationMonths, isActive, items: [...]}
        Ctrl->>S: updatePlan(shopId, planId, request, actorShopUserId)
        S->>Repo: findById(planId)
        Repo-->>S: plan (없으면/삭제됨/다른매장 SUBSCRIPTION_PLAN_NOT_FOUND)
        alt 없음 OR 삭제됨 OR 다른 매장
            S-->>C: SUBSCRIPTION_PLAN_NOT_FOUND (404)
        else
            S->>ShopUserRepo: findById(actorShopUserId)
            ShopUserRepo-->>S: actor 또는 null
            S->>ItemRepo: deleteBySubscriptionPlanId(planId)
            Note over S,ItemRepo: 기존 항목을 전부 지우고 요청에 온 항목으로 통째로 새로 만듦<br/>(항목별 diff/patch 없음 — 생성 때와 같은 검증을 그대로 재사용하기 위한 선택)
            loop 새 항목마다
                S->>ItemRepo: save(SubscriptionPlanItem) (생성 때와 동일한 검증)
            end
            alt isActive=true AND 새로 만든 항목 중 COUNT이고 서비스가 비활성/삭제된 게 있음 (변경 2026-11-06)
                S-->>C: SUBSCRIPTION_PLAN_SERVICE_INACTIVE (409, 트랜잭션 전체 롤백)
            else
                S->>S: plan.update(name, price, durationMonths, isActive, actor)
                S-->>Ctrl: SubscriptionPlanResponse
                Ctrl-->>C: 200
            end
        end
    else DELETE (소프트 삭제)
        C->>Ctrl: DELETE
        Ctrl->>S: deletePlan(shopId, planId)
        S->>Repo: findById(planId)
        Repo-->>S: plan (없으면/삭제됨/다른매장 SUBSCRIPTION_PLAN_NOT_FOUND)
        alt 없음 OR 삭제됨 OR 다른 매장
            S-->>C: SUBSCRIPTION_PLAN_NOT_FOUND (404)
        else
            alt plan.isActive == true
                S-->>C: SUBSCRIPTION_PLAN_STILL_ACTIVE (409)
            else
                S->>S: plan.delete()
                S-->>Ctrl: void
                Ctrl-->>C: 204
            end
        end
    end
```

**주목할 점**: 수정은 항목을 하나씩 비교해서 고치지 않고 **전부 지우고 요청 내용으로 새로
만듦**(`deleteBySubscriptionPlanId` 후 재생성) — 이미 이 상품으로 구매한 고객의
`CustomerSubscriptionItem`은 구매 시점에 스냅샷으로 복사해둬서 상품 쪽 항목이 통째로 바뀌어도
영향 없음.

### `GET /subscriptions` (all) `SUB-05` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerSubscriptionController
    participant S as CustomerSubscriptionService
    participant Repo as CustomerSubscriptionRepository
    participant ItemRepo as CustomerSubscriptionItemRepository
    participant TxRepo as SubscriptionTransactionRepository

    C->>Ctrl: GET /subscriptions (매장 전체 현황)
    Ctrl->>S: listAllForShop(shopId)
    S->>Repo: findByCustomer_Shop_IdOrderByPurchasedAtDesc(shopId)
    Repo-->>S: List<CustomerSubscription>
    S->>ItemRepo: findByCustomerSubscriptionIdIn(구독id들)
    ItemRepo-->>S: List<CustomerSubscriptionItem>
    loop 항목마다
        S->>S: item.refillIfDue(now, subscription.expiresAt)
        opt 리필됨 AND 실제로 값이 바뀜
            S->>TxRepo: save(note="정기 리필")
        end
    end
    Note over S: 고객 상세의 listSubscriptions와 같은 지연 리필 로직 재사용(4장 참고) —<br/>구독 1개에 항목(서비스)이 여러 개면 항목 하나당 한 줄로 평탄화해서 반환
    S-->>Ctrl: List<CustomerSubscriptionOverviewResponse>
    Ctrl-->>C: 200
```

### `PATCH /subscriptions/{id}` (유효기간 조정) / `PATCH /subscriptions/items/{id}` (항목별 잔여량 조정) — 둘 다 OWNER, MANAGER `SUB-06` ✅ `SUB-07` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerSubscriptionController
    participant S as CustomerSubscriptionService
    participant Repo as CustomerSubscriptionRepository
    participant ItemRepo as CustomerSubscriptionItemRepository
    participant TxRepo as SubscriptionTransactionRepository
    participant ShopUserRepo as ShopUserRepository

    alt PATCH /subscriptions/{id}
        C->>Ctrl: {expiresAt}
        Ctrl->>S: updateExpiry(shopId, subscriptionId, request, actorShopUserId)
        S->>Repo: findById(subscriptionId)
        Repo-->>S: subscription (없으면/다른매장 CUSTOMER_SUBSCRIPTION_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_SUBSCRIPTION_NOT_FOUND (404)
        else
            S->>ShopUserRepo: findById(actorShopUserId)
            ShopUserRepo-->>S: actor 또는 null
            S->>S: subscription.updateExpiresAt(expiresAt)<br/>subscription.markUpdatedBy(actor)
        end
    else PATCH /subscriptions/items/{id}
        C->>Ctrl: {remainingValue}
        Ctrl->>S: adjustItemRemaining(shopId, itemId, request, actorShopUserId)
        S->>ItemRepo: findById(itemId)
        ItemRepo-->>S: item (없으면/다른매장 CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND (404)
        else
            S->>ShopUserRepo: findById(actorShopUserId)
            ShopUserRepo-->>S: actor 또는 null
            S->>S: before = item.remainingValue<br/>item.setRemainingValue(new)<br/>item.markUpdatedBy(actor)<br/>delta = new - before
            alt delta != 0
                S->>TxRepo: save(note="직원 조정")
            end
        end
    end
    S-->>Ctrl: Response
    Ctrl-->>C: 200
```

### `POST /subscriptions/{id}/refund` / `GET /subscriptions/{id}/refunds` (환불 POST는 OWNER, MANAGER) `SUB-08` ✅ `SUB-09` ✅

> 2026-10-14 구현, 2026-10-31 뒤늦게 문서화(§10 "뒤늦게 문서화된 이유" 참고). 회원권 환불
> (`MBR-07`/`MBR-08`)과 거의 같은 패턴인데, 구독 하나에 항목이 여러 개일 수 있어서 "항목
> 전체를 순회하며 전부 0으로 소멸"이 핵심 차이.

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as CustomerSubscriptionController
    participant S as CustomerSubscriptionService
    participant Repo as CustomerSubscriptionRepository
    participant ItemRepo as CustomerSubscriptionItemRepository
    participant TxRepo as SubscriptionTransactionRepository
    participant RefundRepo as SubscriptionRefundRepository
    participant ShopUserRepo as ShopUserRepository

    alt POST .../refund
        C->>Ctrl: {refunds: [{method, amount}], note?}
        Ctrl->>S: refund(shopId, subscriptionId, request, actorShopUserId)
        S->>Repo: findById(subscriptionId)
        Repo-->>S: subscription (없으면/다른매장 CUSTOMER_SUBSCRIPTION_NOT_FOUND)
        alt 없음 OR 다른 매장 소속
            S-->>C: CUSTOMER_SUBSCRIPTION_NOT_FOUND (404)
        else
            alt subscription.isRefunded == true
                S-->>C: SUBSCRIPTION_ALREADY_REFUNDED (409)
            else pricePaid <= 0
                S-->>C: SUBSCRIPTION_NOT_REFUNDABLE (409)
            else 환불 요청 합계 > pricePaid
                S-->>C: SUBSCRIPTION_REFUND_EXCEEDS_PAID (409)
            else
                S->>ShopUserRepo: findById(actorShopUserId)
                ShopUserRepo-->>S: actor 또는 null
                loop 환불 요청 줄마다
                    S->>RefundRepo: save(SubscriptionRefund)
                end
                S->>ItemRepo: findByCustomerSubscriptionId(subscriptionId)
                ItemRepo-->>S: List<CustomerSubscriptionItem>
                loop 구독의 항목마다
                    S->>S: before = item.remainingValue<br/>item.setRemainingValue(0)<br/>delta = 0 - before
                    opt delta != 0
                        S->>TxRepo: save(note="환불로 잔여 소멸")
                    end
                end
                S->>S: subscription.markRefunded(actor) — 재사용 완전 차단(터미널)
            end
        end
    else GET .../refunds
        C->>Ctrl: GET
        Ctrl->>S: listRefunds(shopId, subscriptionId)
        S->>Repo: findById(subscriptionId)
        Repo-->>S: subscription (없으면/다른매장 CUSTOMER_SUBSCRIPTION_NOT_FOUND)
        S->>RefundRepo: findByCustomerSubscriptionIdOrderByCreatedAtAsc(subscriptionId)
    end
    S-->>Ctrl: Response(List — POST는 항목별 CustomerSubscriptionOverviewResponse,<br/>GET은 SubscriptionRefundLineItemResponse)
    Ctrl-->>C: 200
```

**주목할 점**: `POST` 응답이 단건이 아니라 **배열**인 게 `MBR-07`과의 핵심 차이 — 구독 하나에
항목이 여러 개일 수 있어서(`CustomerSubscriptionOverviewResponse`를 항목마다 하나씩, `GET
/subscriptions`와 같은 평탄화 모양으로) 반환함. 환불 금액 자체는 구독 레벨(`subscription.
pricePaid`/`markRefunded`)에서 한 번만 검증·기록되고, 잔여 소멸만 그 구독에 속한 **모든
항목에 걸쳐 반복**됨 — AMOUNT 이월 항목이든 COUNT 항목이든 구분 없이 전부 0으로.

---

## 11. Admin (관리자)

> **2026-11-22 신규.** SUPER_ADMIN 전용 콘솔 — 사장님/직원 로그인(`AuthController`/`AuthService`)
> 과 완전히 독립된 코드 경로(`AdminAuthController`/`AdminAuthService`)로 의도적으로 분리함. 같은
> 코드를 공유하면 ① 일반 로그인 쪽이 털렸을 때 관리자 계정까지 같이 위험해지고 ② 비밀번호 하나만
> 새도 바로 들어가게 된다는 우려 때문. SUPER_ADMIN 계정도 내부적으로 매장 1개(slug=`__admin__`)
> + `ShopUser` 1개를 가짐(1회성 마이그레이션으로 생성) — JWT 파이프라인(`shopUserId`/`shopId`
> non-nullable)을 전혀 안 건드리고 그대로 통과시키기 위한 기술적 앵커일 뿐, 이 더미 매장엔 실제
> 예약/고객 데이터가 전혀 안 쌓임.

### `POST /admin/auth/login` `ADM-AUTH-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminAuthController
    participant S as AdminAuthService
    participant UserRepo as UserRepository
    participant Totp as AdminTotpVerifier
    participant ShopRepo as ShopRepository
    participant ShopUserRepo as ShopUserRepository
    participant Jwt as JwtProvider
    participant RTRepo as RefreshTokenRepository

    C->>Ctrl: POST /admin/auth/login {email, password, totpCode}
    Ctrl->>S: login(request)
    S->>UserRepo: findByEmail(email)
    alt 없음 또는 role != SUPER_ADMIN
        Note over S,UserRepo: role이 아닌 User는 이메일이 맞아도 여기서 바로 거부 —<br/>사장님 계정으로 이 엔드포인트에 못 들어옴
        S-->>C: LOGIN_FAILED (401)
    else SUPER_ADMIN 맞음
        UserRepo-->>S: user
        S->>S: passwordEncoder.matches(password, user.password)
        alt 비밀번호 불일치
            S-->>C: LOGIN_FAILED (401)
        else
            S->>Totp: verify(user.totpSecret, totpCode)
            alt TOTP 불일치
                Totp-->>S: false
                S-->>C: LOGIN_FAILED (401)
            else
                Totp-->>S: true
                S->>ShopRepo: findByOwnerId(user.id)
                S->>ShopUserRepo: findByUserIdAndShopId(user.id, shop.id)
                Note over S,ShopUserRepo: 1회성 마이그레이션으로 만들어둔<br/>더미 Shop/ShopUser를 그대로 찾음
                S->>Jwt: createAccessToken(shopUser.id, shop.id, SUPER_ADMIN, user.id)
                S->>Jwt: createRefreshToken(shopUser.id)
                S->>RTRepo: save(refreshToken)
                S-->>Ctrl: LoginResponse
                Ctrl-->>C: 200
            end
        end
    end
```

**주목할 점**: 비밀번호와 TOTP 코드가 **둘 다** 맞아야 토큰이 발급됨 — 외부 API 호출 없이 서버가
직접 RFC 6238 알고리즘으로 계산/검증함(`AdminTotpVerifier`, `dev.samstevens.totp` 라이브러리
래핑). 응답 모양은 `/auth/login`(`AUTH-03`)과 완전히 같은 `LoginResponse` — 발급된 토큰은 기존
`JwtAuthenticationFilter`/`CustomUserDetails`를 1바이트도 안 바꾸고 그대로 통과함(`role=SUPER_ADMIN`
JWT 클레임만 다름). `AuthService.loginAsOwner()`는 반대로 `user.role == SUPER_ADMIN`이면
거부하도록 막아놔서(`AUTH-03` 참고), 이 로그인 경로가 SUPER_ADMIN의 유일한 진입점이 됨.

### `GET /settings/maintenance` `ADM-SET-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminSettingsController
    participant S as AdminSettingsService
    participant Repo as AdminSettingRepository

    C->>Ctrl: GET /settings/maintenance
    Note over Ctrl: 인증 불필요(public) — 점검 중엔<br/>로그인 화면 자체도 이 값을 봐야 함
    Ctrl->>S: getMaintenanceStatus()
    S->>Repo: findByKey("maintenance_mode")
    alt 설정 행 자체가 없음
        Repo-->>S: empty
        S-->>C: INTERNAL_ERROR (500)
    else
        Repo-->>S: setting
        S->>S: objectMapper.readValue(setting.value, MaintenanceStatusResponse)
        alt JSON 파싱 실패(데이터 오염 등)
            S->>S: 기본값 {enabled:false, message:""}
        else
            S->>S: 파싱된 값 그대로
        end
        S-->>Ctrl: MaintenanceStatusResponse
        Ctrl-->>C: 200
    end
```

**주목할 점**: 저장된 값이 깨져 있어도(수동 DB 수정 실수 등) 절대 500을 내지 않고 "점검 꺼짐"으로
안전하게 떨어짐 — 이 값이 로그인 화면/앱 최상단 가드가 매 진입마다 읽는 경로라, 파싱 실패로
사이트 전체가 막히는 사고를 막기 위함. 반대로 설정 **행 자체**(키 `maintenance_mode`)가 없으면
시드가 안 된 비정상 상태로 보고 `INTERNAL_ERROR`(마이그레이션이 초기값을 항상 심어두므로 운영
중에는 사실상 발생 안 함).

### `PUT /admin/settings/maintenance` `ADM-SET-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminSettingsController
    participant S as AdminSettingsService
    participant Repo as AdminSettingRepository
    participant UserRepo as UserRepository

    C->>Ctrl: PUT /admin/settings/maintenance {enabled, message}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: updateMaintenanceStatus(request, principal.userId)
    S->>Repo: findByKey("maintenance_mode")
    Repo-->>S: setting
    S->>S: value = objectMapper.writeValueAsString({enabled, message})
    S->>UserRepo: findById(actorUserId)
    S->>Repo: setting.update(value, updatedBy)
    S-->>Ctrl: MaintenanceStatusResponse(enabled, message)
    Ctrl-->>C: 200
```

**주목할 점**: `admin_settings`의 `maintenance_mode` 행 하나를 그대로 덮어씀(히스토리 테이블
없음 — 변경 이력은 공지사항(`CHLG-*`)이 대신하는 설계). `GET`은 완전 공개, `PUT`만 SUPER_ADMIN
전용이라는 비대칭 권한이 이 엔드포인트 쌍의 핵심.

### `GET /changelog` `CHLG-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ChangelogController
    participant S as ChangelogService
    participant Repo as ChangelogEntryRepository

    C->>Ctrl: GET /changelog
    Note over Ctrl: all(+SUPER_ADMIN) — 헤더 알림 아이콘이 호출
    Ctrl->>S: list()
    S->>Repo: findAll()
    Repo-->>S: List<ChangelogEntry>
    S->>S: sort by TYPE_SORT_PRIORITY(URGENT=0, NOTICE=1, UPDATE=2)<br/>then releasedAt 역순
    S-->>Ctrl: List<ChangelogEntryResponse>
    Ctrl-->>C: 200
```

**주목할 점**: **긴급 > 공지 > 업데이트** 순서, 같은 유형 안에서는 게시일 최신순(2026-11-22 정렬
기준 확정). `is_active=false`인 항목도 이 목록엔 그대로 포함됨(관리자 화면에서 다시 켤 수 있어야
해서) — 사용자용 헤더 뱃지/목록에서의 필터링은 프론트 책임.

### `POST /admin/changelog` `CHLG-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ChangelogController
    participant S as ChangelogService
    participant UserRepo as UserRepository
    participant Repo as ChangelogEntryRepository

    C->>Ctrl: POST /admin/changelog {type, version?, title, description, releasedAt, isActive}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: create(request, principal.userId)
    S->>UserRepo: findById(actorUserId)
    S->>S: normalizeVersion(type, version)
    alt type == UPDATE and version 공백
        S-->>C: INVALID_INPUT (400, "버전을 입력해주세요.")
    else
        Note over S: type != UPDATE면 version을 무조건 null로 고정<br/>(프론트가 실수로 값을 보내도 데이터는 깨끗하게 유지)
        S->>Repo: save(ChangelogEntry)
        S-->>Ctrl: ChangelogEntryResponse
        Ctrl-->>C: 201
    end
```

**주목할 점**: `version`은 `type=UPDATE`일 때만 의미가 있고 필수 — 그 외 타입은 뭘 보내도 항상
`null`로 저장됨.

### `PUT /admin/changelog/{id}` `CHLG-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ChangelogController
    participant S as ChangelogService
    participant Repo as ChangelogEntryRepository
    participant S3 as S3Client

    C->>Ctrl: PUT /admin/changelog/{id} {type, version?, title, description, releasedAt, isActive}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: update(entryId, request)
    S->>Repo: findById(entryId)
    alt 없음
        S-->>C: CHANGELOG_ENTRY_NOT_FOUND (404)
    else
        Repo-->>S: entry
        S->>S: oldImages = extractImageFilenames(entry.description)<br/>(정규식 /changelog/images/{uuid}.{ext})
        S->>S: entry.update(...) — description도 새 값으로 교체
        S->>S: newImages = extractImageFilenames(entry.description)
        S->>S: toDelete = oldImages − newImages
        loop toDelete의 각 파일
            S->>S3: deleteObject(changelog-images/{filename})
        end
        S-->>Ctrl: ChangelogEntryResponse
        Ctrl-->>C: 200
    end
```

**주목할 점**: 이미지 레지스트리 테이블 없이 **본문 HTML 자체를 출처**로 삼아 고아 이미지를
정리함 — 수정 전/후 본문에서 이미지 파일명을 정규식으로 추출해 집합 차이(old−new)만 S3에서
지움. 데이터 볼륨이 작은 공지사항 특성상 이 정도로 충분하다는 판단.

### `DELETE /admin/changelog/{id}` `CHLG-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ChangelogController
    participant S as ChangelogService
    participant Repo as ChangelogEntryRepository
    participant S3 as S3Client

    C->>Ctrl: DELETE /admin/changelog/{id}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: delete(entryId)
    S->>Repo: findById(entryId)
    alt 없음
        S-->>C: CHANGELOG_ENTRY_NOT_FOUND (404)
    else
        Repo-->>S: entry
        S->>S: images = extractImageFilenames(entry.description)
        loop images의 각 파일
            S->>S3: deleteObject(changelog-images/{filename})
        end
        S->>Repo: delete(entry)
        Ctrl-->>C: 204
    end
```

**주목할 점**: `CHLG-03`과 같은 추출 로직을 재사용 — 삭제 시엔 `newFilenames`를 빈 집합으로 넘기는
셈이라 본문에 있던 이미지가 전부 삭제 대상이 됨.

### `POST /changelog/seen` `CHLG-05` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ChangelogController
    participant S as ChangelogService
    participant UserRepo as UserRepository

    C->>Ctrl: POST /changelog/seen
    Ctrl->>S: markSeen(principal.userId)
    alt userId == null (STAFF 세션)
        Note over S: User/ShopUser 분리로 STAFF는 userId 클레임이 없음 —<br/>조용히 무시(예외 없음)
        S-->>Ctrl: void
    else
        S->>UserRepo: findById(actorUserId)
        UserRepo-->>S: user
        S->>S: user.markChangelogSeen(now())
        S-->>Ctrl: void
    end
    Ctrl-->>C: 204
```

**주목할 점**: STAFF 세션이 호출해도 500/400 없이 그냥 무시됨 — 실제로는 프론트가 STAFF에게
변경로그 뱃지 자체를 안 보여줘서 이 엔드포인트를 호출할 일이 없지만, 방어적으로 한 번 더 막아둠.

### `POST /admin/changelog/images` (multipart) `CHLG-06` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as ChangelogController
    participant S as ChangelogService
    participant S3 as S3Client

    C->>Ctrl: POST /admin/changelog/images (multipart file)
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")<br/>리치 텍스트 에디터의 이미지 버튼/드래그앤드롭/붙여넣기가 호출
    Ctrl->>S: uploadImage(file)
    S->>S: contentType 검증(jpeg/png/webp/gif만)
    alt 허용 안 되는 타입
        S-->>C: INVALID_INPUT (400)
    else
        S->>S: filename = {uuid}.{ext}
        S->>S3: putObject(changelog-images/{filename})
        S-->>Ctrl: UploadChangelogImageResponse(filename)
        Ctrl-->>C: 201
    end
```

**주목할 점**: 비공개 버킷에 `changelog-images/{uuid}.{ext}` 키로 저장하고 **파일명만** 돌려줌 —
에디터는 이 파일명으로 `/changelog/images/{filename}`(`CHLG-07`) 경로를 본문에 `<img src>`로 바로
박아 넣음.

### `GET /changelog/images/{filename}` `CHLG-07` ✅

```mermaid
sequenceDiagram
    participant C as Client (브라우저 img 태그)
    participant Ctrl as ChangelogController
    participant S as ChangelogService
    participant S3 as S3PhotoUrlService

    C->>Ctrl: GET /changelog/images/{filename}
    Note over Ctrl: 완전 공개 — <img src>는 Authorization 헤더를 못 보냄
    Ctrl->>S: presignImageUrl(filename)
    S->>S: filename이 uuid.ext 형식인지 정규식 검증
    alt 형식 불일치(경로 조작 시도 등)
        S-->>C: PHOTO_NOT_FOUND (404)
    else
        S->>S3: presignGetUrl(changelog-images/{filename})
        S3-->>S: signedUrl (1시간 유효)
        S-->>Ctrl: signedUrl
        Ctrl-->>C: 302 Redirect
    end
```

**주목할 점**: presign 자체는 순수 로컬 HMAC 서명이라 호출마다 네트워크 비용이 없음 — 매번 새로
서명해서 302 리다이렉트만 해주는 얇은 레이어. 실제 객체는 여전히 비공개 버킷에 남아있고, 엄격한
파일명 패턴 검증이 이 공개 엔드포인트가 고정 prefix 밖의 임의 키에 접근하는 걸 막아줌.

### `GET /tutorials` `TUT-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as TutorialController
    participant S as TutorialService
    participant Repo as TutorialRepository

    C->>Ctrl: GET /tutorials?routePath=...
    Note over Ctrl: all(+SUPER_ADMIN) — 각 화면 헤더의 "도움말" 버튼이 현재 경로로 호출
    Ctrl->>S: findByRoutePath(routePath)
    S->>Repo: findByRoutePath(routePath)
    alt 등록된 투어 없음
        Repo-->>S: empty
        S-->>C: 204 No Content
    else
        Repo-->>S: tutorial
        S->>S: parseSteps(tutorial.steps) — JSON 문자열 → 배열
        alt JSON 파싱 실패(레거시/오염 데이터)
            S->>S: List.of()로 안전하게 떨어짐
        end
        S-->>Ctrl: TutorialResponse(steps 배열 포함)
        Ctrl-->>C: 200
    end
```

**주목할 점**: `steps`는 DB엔 JSON 문자열 한 컬럼으로 저장되고 응답에서만 배열로 펼쳐짐. 프론트는
`driver.js`로 각 스텝의 `selector`를 순서대로 스포트라이트+툴팁 표시함 — 이 앱은 CSS Modules를
써서 실제 클래스명에 빌드 해시가 붙으므로, 관리자가 셀렉터를 등록할 땐 `[class*="로컬이름_"]`
형태(포함 매칭)를 써야 운영 빌드에서도 읽힘.

### `PUT /admin/tutorials` `TUT-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as TutorialController
    participant S as TutorialService
    participant UserRepo as UserRepository
    participant Repo as TutorialRepository

    C->>Ctrl: PUT /admin/tutorials {routePath, title, steps[]}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: upsert(request, principal.userId)
    alt steps가 빈 배열
        S-->>C: INVALID_INPUT (400)
    else
        S->>UserRepo: findById(actorUserId)
        S->>S: stepsJson = objectMapper.writeValueAsString(steps)
        S->>Repo: findByRoutePath(routePath)
        alt 이미 등록된 경로
            Repo-->>S: 기존 tutorial
        else
            S->>S: Tutorial.builder() 신규 생성
        end
        S->>S: tutorial.update(title, stepsJson, updatedBy)
        S->>Repo: save(tutorial)
        S-->>Ctrl: TutorialResponse
        Ctrl-->>C: 200
    end
```

**주목할 점**: `route_path` 기준 **upsert** — 이미 등록된 경로면 그대로 덮어씀. `steps`는 1개 이상
필수(`@NotEmpty`), 각 스텝의 `selector`/`title`/`content`도 전부 필수.

### `DELETE /admin/tutorials/{id}` `TUT-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as TutorialController
    participant S as TutorialService
    participant Repo as TutorialRepository

    C->>Ctrl: DELETE /admin/tutorials/{id}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: delete(tutorialId)
    S->>Repo: findById(tutorialId)
    alt 없음
        S-->>C: TUTORIAL_NOT_FOUND (404)
    else
        Repo-->>S: tutorial
        S->>Repo: delete(tutorial)
        Ctrl-->>C: 204
    end
```

### `GET /admin/tutorials` `TUT-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as TutorialController
    participant S as TutorialService
    participant Repo as TutorialRepository

    C->>Ctrl: GET /admin/tutorials
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: list()
    S->>Repo: findAll()
    Repo-->>S: List<Tutorial>
    S->>S: 각 tutorial.steps를 parseSteps()로 펼침
    S-->>Ctrl: List<TutorialResponse>
    Ctrl-->>C: 200
```

**주목할 점**: 관리 화면 목록용 — `TUT-01`과 같은 파싱 로직(안전한 degrade 포함)을 그대로 재사용.

### `GET /admin/shops` `ADM-SHOP-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminShopController
    participant S as AdminShopService
    participant Repo as ShopRepository
    participant S3 as S3PhotoUrlService

    C->>Ctrl: GET /admin/shops?page=&size=&name=&isActive=
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: list(page, size, name, isActive)
    S->>S: Pageable = PageRequest.of(page, size, Sort.DESC createdAt)
    S->>Repo: search(name, isActive, pageable)
    Repo-->>S: Page<Shop>
    loop 각 shop
        alt businessDocumentKey 있음
            S->>S3: presignGetUrl(businessDocumentKey)
        end
        S->>S: AdminShopResponse.from(shop, certUrl)
    end
    S-->>Ctrl: PaginatedShopsResponse
    Ctrl-->>C: 200
```

**주목할 점**: `name`은 매장명/slug/대표자명(owner 이름)에 대한 부분일치 검색(대소문자 무시,
`ShopRepository.search`가 QueryDSL/JPQL로 세 컬럼을 OR 조건으로 묶음). `plan_name`은 아직 구독/
플랜 도메인과 안 엮여있어 항상 `null`(플랜 기능을 다단계 요금제로 안 가기로 해서 보류 중).

### `PATCH /admin/shops/{id}` `ADM-SHOP-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminShopController
    participant S as AdminShopService
    participant Repo as ShopRepository
    participant PlanSvc as ShopPlanAssignmentService

    C->>Ctrl: PATCH /admin/shops/{id} {name, isActive, businessNumber, businessName, representativeName, businessType, businessItem, businessAddress, planId}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: update(shopId, request, principal.shopUserId)
    S->>Repo: findById(shopId)
    alt 없음
        S-->>C: SHOP_NOT_FOUND (404)
    else
        Repo-->>S: shop
        S->>S: shop.rename(name)
        alt isActive == true
            S->>S: shop.activate()
        else
            S->>S: shop.deactivate()
            Note over S: 이 순간부터 이 매장 소속 직원 전부<br/>로그인 차단(AUTH-03 SHOP_DEACTIVATED)
        end
        S->>S: shop.updateAdminBusinessDetails(...)
        S->>PlanSvc: assign(shop, planId, actorShopUserId)
        Note over PlanSvc: 2026-11-24 — "구독 관리"(ADM-SUB-03)와<br/>완전히 공유하는 로직(11-2장 참고).<br/>다운그레이드로 정원 초과 시 직원 전원<br/>비활성화 + 알림까지 여기서 처리됨
        S-->>Ctrl: AdminShopResponse
        Ctrl-->>C: 200
    end
```

**주목할 점**: 매장명/활성상태/사업자 정보 6개 필드를 한 번에 수정. `deactivate()`가 저장되는 순간
`AUTH-03`/`AUTH-04`의 `SHOP_DEACTIVATED` 체크가 그 매장 소속 전원(OWNER+직원)에 즉시 적용됨(이미
발급된 리프레시 토큰 포함). 상호명/업태/종목은 이 화면 전용으로 신규 추가된 컬럼 — 기존 오너 본인
설정 화면(`SHOP-03`)엔 사업자등록번호/대표자명/주소만 있었음. **2026-11-24 추가**: `planId` 배정은
`ShopPlanAssignmentService.assign()`에 위임 — 이 메서드 자체의 상세 동작(플랜 조회/해제/
다운그레이드 캐스케이드)은 11-1장 "Plan" 섹션에서 별도로 다룸(여러 엔드포인트가 공유하는 로직이라
중복 작성 안 함).

### `GET /admin/shops/{id}/staff` `ADM-SHOP-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminShopController
    participant S as AdminShopService
    participant ShopRepo as ShopRepository
    participant ShopUserRepo as ShopUserRepository

    C->>Ctrl: GET /admin/shops/{id}/staff
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: listStaff(shopId)
    S->>ShopRepo: existsById(shopId)
    alt 없음
        S-->>C: SHOP_NOT_FOUND (404)
    else
        S->>ShopUserRepo: findByShopIdAndIsDeletedFalse(shopId)
        ShopUserRepo-->>S: List<ShopUser>
        S->>S: sort by ROLE_SORT_PRIORITY(Owner=0, Manager=1, Staff=2)<br/>then name
        S-->>Ctrl: List<AdminShopStaffResponse>
        Ctrl-->>C: 200
    end
```

**주목할 점**: 매장 상세 모달의 "직원 계정" 탭에서 조회 전용으로만 씀(수정 기능 없음) — Owner >
Manager > Staff 순, 같은 역할 안에서는 이름순.

### `GET /admin/users` `ADM-USER-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminUserController
    participant S as AdminUserService
    participant UserRepo as UserRepository
    participant ShopRepo as ShopRepository

    C->>Ctrl: GET /admin/users?page=&size=&search=&role=&isActive=
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: list(page, size, search, role, isActive)
    S->>UserRepo: search(search, role, isActive, pageable)
    UserRepo-->>S: Page<User>
    loop 각 user
        S->>ShopRepo: findByOwnerId(user.id)
        S->>S: AdminUserResponse.from(user, ownedShopName)
    end
    S-->>Ctrl: PaginatedUsersResponse
    Ctrl-->>C: 200
```

**주목할 점**: `User`/`ShopUser` 분리(2026-10-25) 이후론 **이 테이블엔 OWNER와 SUPER_ADMIN만
존재**함 — MANAGER/STAFF는 `ShopUser` 전용 역할이라 `User` 행 자체가 없어서 이 목록엔 안 뜸.

### `PATCH /admin/users/{id}/role` `ADM-USER-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminUserController
    participant S as AdminUserService
    participant Repo as UserRepository

    C->>Ctrl: PATCH /admin/users/{id}/role {role}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: updateRole(userId, role, principal.userId)
    alt role != OWNER and role != SUPER_ADMIN
        Note over S: User.role엔 MANAGER/STAFF가 존재할 수 없음 —<br/>프론트의 예전 선택지가 실수로 보냈을 경우를 대비한 방어
        S-->>C: INVALID_INPUT (400)
    else
        alt userId == actorUserId
            Note over S: 본인 계정의 역할은 못 바꿈(자기잠금 방지)
            S-->>C: INVALID_INPUT (400)
        else
            S->>Repo: findById(userId)
            alt 없음
                S-->>C: USER_NOT_FOUND (404)
            else
                Repo-->>S: user
                S->>S: user.changeRole(role)
                S-->>Ctrl: AdminUserResponse
                Ctrl-->>C: 200
            end
        end
    end
```

**주목할 점**: `OWNER`↔`SUPER_ADMIN` 사이만 변경 가능. 본인 계정은 못 바꿈(자기잠금 방지) — 이
가드 순서(역할 화이트리스트 먼저, 자기잠금 다음)는 코드 순서 그대로.

### `PATCH /admin/users/{id}/status` `ADM-USER-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminUserController
    participant S as AdminUserService
    participant Repo as UserRepository

    C->>Ctrl: PATCH /admin/users/{id}/status {isActive}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: updateStatus(userId, isActive, principal.userId)
    alt userId == actorUserId
        Note over S: 본인 계정은 비활성화 못 함(자기잠금 방지)
        S-->>C: INVALID_INPUT (400)
    else
        S->>Repo: findById(userId)
        alt 없음
            S-->>C: USER_NOT_FOUND (404)
        else
            Repo-->>S: user
            alt isActive == true
                S->>S: user.activate()
            else
                S->>S: user.deactivate()
                Note over S: 이 순간부터 이 사용자(OWNER)의<br/>로그인 차단(AUTH-03 ACCOUNT_DEACTIVATED)
            end
            S-->>Ctrl: AdminUserResponse
            Ctrl-->>C: 200
        end
    end
```

**주목할 점**: `deactivate()`가 저장되는 순간 `AUTH-03`/`AUTH-04`의 `ACCOUNT_DEACTIVATED` 체크가
그 사용자(OWNER)에 즉시 적용됨(이미 발급된 리프레시 토큰 포함). 본인 계정은 비활성화 못 함.

---

## 11-1. Plan (플랜 관리)

> **2026-11-24 신규.** SUPER_ADMIN 전용, Vela가 매장에 과금하는 SaaS 요금제 — 매장이 자기
> 고객에게 파는 9·10장의 MembershipPlan/SubscriptionPlan과 완전히 별개(`domain/plan/` vs
> `domain/subscription/`). 플랜에는 두 가지 한도가 있고 **null의 의미가 서로 반대**임:
> `maxStaff`가 null이면 무제한, `maxPhotoPerSession`이 null이면 0(업로드 불가). 매장에 플랜
> 자체가 없으면(`shop.plan == null`) 두 한도 전부 무제한 — 플랜 개념이 생기기 전부터 있던
> 매장을 안 깨뜨리기 위함.

### `GET /admin/plans` `PLAN-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminPlanController
    participant S as AdminPlanService
    participant Repo as PlanRepository

    C->>Ctrl: GET /admin/plans?page=&size=&name=&is_active=
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: list(page, size, name, isActive)
    S->>S: Pageable = PageRequest.of(page, size, Sort.ASC sortOrder)
    S->>Repo: search(name, isActive, pageable)
    Repo-->>S: Page<Plan>
    S-->>Ctrl: PaginatedPlansResponse
    Ctrl-->>C: 200
```

**주목할 점**: `sortOrder` 오름차순 정렬 — 플랜 관리 화면에서 관리자가 직접 지정한 노출 순서.

### `POST /admin/plans` `PLAN-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminPlanController
    participant S as AdminPlanService
    participant Repo as PlanRepository

    C->>Ctrl: POST /admin/plans {name, description, sortOrder, price, annualPrice, maxStaff, maxPhotoPerSession, isActive, isDefault}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: create(request)
    alt isDefault == true
        S->>Repo: findByIsDefaultTrue()
        alt 기존 기본 플랜 있음
            Repo-->>S: existingDefault
            S->>S: existingDefault.changeDefault(false)
            Note over S: 기본 플랜은 항상 많아야 1개
        end
    end
    S->>S: Plan.builder()... build()
    S->>Repo: save(plan)
    S-->>Ctrl: PlanResponse
    Ctrl-->>C: 201
```

**주목할 점**: `isDefault=true`로 생성하면 기존에 기본이던 플랜(있다면)을 같은 트랜잭션 안에서
자동으로 해제함 — 두 플랜이 동시에 기본이 되는 상태가 생기지 않도록 서비스 레이어가 보장.

### `PATCH /admin/plans/{id}` `PLAN-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminPlanController
    participant S as AdminPlanService
    participant Repo as PlanRepository

    C->>Ctrl: PATCH /admin/plans/{id} {...동일 바디, isDefault}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: update(planId, request)
    S->>Repo: findById(planId)
    alt 없음
        S-->>C: PLAN_NOT_FOUND (404)
    else
        Repo-->>S: plan
        S->>S: plan.update(name, description, sortOrder, price, annualPrice, maxStaff, maxPhotoPerSession, isActive)
        alt isDefault == true
            S->>Repo: findByIsDefaultTrue()
            alt 기존 기본 플랜 있고 자기 자신이 아님
                Repo-->>S: existingDefault
                S->>S: existingDefault.changeDefault(false)
            end
        end
        S->>S: plan.changeDefault(isDefault)
        S-->>Ctrl: PlanResponse
        Ctrl-->>C: 200
    end
```

**주목할 점**: 생성과 같은 바디 전체를 받아 통째로 덮어씀(부분 수정 아님). 자기 자신이 이미
기본이면 `existingDefault.getId() == planId`라 해제 분기를 안 타고 그대로 둠(불필요한 쓰기 방지).

### `DELETE /admin/plans/{id}` `PLAN-04` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminPlanController
    participant S as AdminPlanService
    participant Repo as PlanRepository

    C->>Ctrl: DELETE /admin/plans/{id}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: delete(planId)
    S->>Repo: findById(planId)
    alt 없음
        S-->>C: PLAN_NOT_FOUND (404)
    else
        Repo-->>S: plan
        S->>Repo: delete(plan)
        Ctrl-->>C: 204
    end
```

**주목할 점**: `shops.plan_id`가 `ON DELETE SET NULL`이라 DB 레벨에서 자동으로 처리됨 — 이 플랜을
쓰던 매장들은 삭제 즉시 "플랜 없음"(무제한) 상태로 떨어지고, 서비스 코드에서 별도로 매장들을
순회하며 해제할 필요가 없음.

### `GET /admin/plans/{id}/shops` `PLAN-05` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminPlanController
    participant S as AdminPlanService
    participant PlanRepo as PlanRepository
    participant ShopRepo as ShopRepository

    C->>Ctrl: GET /admin/plans/{id}/shops
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: listSubscribingShops(planId)
    S->>PlanRepo: existsById(planId)
    alt 없음
        S-->>C: PLAN_NOT_FOUND (404)
    else
        S->>ShopRepo: findByPlanIdAndSlugNot(planId, "__admin__")
        Note over ShopRepo: SUPER_ADMIN 로그인용 내부 앵커 매장은<br/>실제 매장이 아니라서 항상 제외
        ShopRepo-->>S: List<Shop>
        S-->>Ctrl: List<PlanShopResponse>
        Ctrl-->>C: 200
    end
```

**주목할 점**: **User가 아니라 Shop 기준으로 조회**(2026-11-23 설계 확정) — 플랜은 매장 단위
과금이라 "이 플랜을 누가 쓰는가"의 단위도 매장이어야 함.

### 공용 로직: `ShopPlanAssignmentService.assign()`

> 독립된 REST 엔드포인트가 아니라, "매장 관리"(`ADM-SHOP-02`)와 "구독 관리"(`ADM-SUB-03`) **두
> 화면이 공유하는 내부 컴포넌트**. 두 화면 중 어느 쪽에서 플랜을 바꾸든 정확히 같은 결과(배정
> + 다운그레이드 캐스케이드)가 나오게 하기 위해 한 곳에만 둠(2026-11-23).

```mermaid
sequenceDiagram
    participant Caller as AdminShopService 또는<br/>AdminSubscriptionService
    participant S as ShopPlanAssignmentService
    participant PlanRepo as PlanRepository
    participant ShopUserRepo as ShopUserRepository
    participant ActivitySvc as ShopActivityService

    Caller->>S: assign(shop, newPlanId, actorShopUserId)
    alt newPlanId == 현재 shop.plan.id
        Note over S: 아무것도 안 함(불필요한 조회/알림 방지)
    else
        alt newPlanId != null
            S->>PlanRepo: findById(newPlanId)
            alt 없음
                S-->>Caller: PLAN_NOT_FOUND (예외)
            end
            PlanRepo-->>S: newPlan
        else
            Note over S: newPlan = null(플랜 해제)
        end
        S->>S: shop.assignPlan(newPlan)
        alt newPlan != null and newPlan.maxStaff != null
            S->>ShopUserRepo: countByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shopId, OWNER)
            ShopUserRepo-->>S: activeCount
            alt activeCount > newPlan.maxStaff
                S->>ShopUserRepo: findByShopIdAndRoleNotAndIsActiveTrueAndIsDeletedFalse(shopId, OWNER)
                ShopUserRepo-->>S: List<ShopUser>
                loop 각 직원
                    S->>S: shopUser.deactivate()
                end
                S->>ActivitySvc: record(shopId, actorShopUserId,<br/>"구독 플랜이 변경됐어요. 직원을 다시<br/>활성화해주세요(최대 N명)", PLAN, null)
            end
        end
    end
```

**주목할 점**: 정원 초과 시 "누구를 남길지"를 시스템이 임의로 정하지 않고 **직원 전원을 일단
비활성화**한 뒤, 사장님이 직원관리 화면에서 직접 한 명씩 다시 켜게 함 — 재활성화 시점에
`StaffService.assertStaffLimitNotExceeded`(5장 `STAFF-01`/`STAFF-04` 참고)가 새 정원까지만
허용해줘서 자연스럽게 인원수가 맞춰짐. 정원이 늘거나 플랜이 아예 해제된 경우(`maxStaff == null`)는
아무도 안 건드림. 알림은 `ShopActivityTargetType.PLAN`(`targetId=null`)으로 남고, 프론트
`useActivityStream.ts`가 이 타입일 때만 종모양 알림과 별개로 토스트도 띄움.

---

## 11-2. Subscription (구독 관리)

> **2026-11-24 신규.** SUPER_ADMIN 전용. 매장당 구독 행이 정확히 1개(`shop_subscriptions.shop_id`
> UNIQUE) — 기존 매장은 V9 마이그레이션이 일괄 백필했고(플랜이 이미 있으면 `ACTIVE`, 없으면
> `TRIALING`), 그 이후 가입하는 매장은 `AuthService.signup()`이 자동으로 만들어줌(1장 `AUTH-01`
> 참고). 플랜 배정 자체는 이 도메인이 안 갖고 여전히 `Shop.plan`이 유일한 출처 — 상태(`TRIALING`/
> `ACTIVE`/`PAUSED`/`CANCELLED`)/결제주기/기간 메타데이터만 이 테이블에 얹음. 아직 결제 연동
> 전이라 상태 전이는 전부 관리자 수동.

### `GET /admin/subscriptions` `ADM-SUB-01` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminSubscriptionController
    participant S as AdminSubscriptionService
    participant Repo as ShopSubscriptionRepository

    C->>Ctrl: GET /admin/subscriptions?page=&size=&shop_name=&status=
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: list(page, size, shopName, status)
    alt status != null
        S->>S: toStatus(status) — 소문자 문자열을 enum으로 파싱
        alt 잘못된 값
            S-->>C: INVALID_INPUT (400)
        end
    end
    S->>Repo: search(shopName, statusEnum, pageable)
    Note over Repo: SUPER_ADMIN 내부 앵커 매장은 여기서도 항상 제외
    Repo-->>S: Page<ShopSubscription>
    S-->>Ctrl: PaginatedSubscriptionsResponse
    Ctrl-->>C: 200
```

**주목할 점**: 응답의 `status`/`billing_cycle`은 프론트가 쓰는 소문자 리터럴
(`trialing`/`active`/`monthly` 등)로 내려줌(`enum.name().toLowerCase()`) — Java enum 이름
그대로(대문자)가 아님.

### `GET /admin/subscriptions/{id}/histories` `ADM-SUB-02` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminSubscriptionController
    participant S as AdminSubscriptionService
    participant Repo as ShopSubscriptionRepository
    participant HistoryRepo as ShopSubscriptionHistoryRepository

    C->>Ctrl: GET /admin/subscriptions/{id}/histories
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: listHistories(subscriptionId)
    S->>Repo: existsById(subscriptionId)
    alt 없음
        S-->>C: SHOP_SUBSCRIPTION_NOT_FOUND (404)
    else
        S->>HistoryRepo: findByShopSubscriptionIdOrderByCreatedAtDesc(subscriptionId)
        HistoryRepo-->>S: List<ShopSubscriptionHistory>
        S-->>Ctrl: List<SubscriptionHistoryResponse>
        Ctrl-->>C: 200
    end
```

**주목할 점**: 플랜/상태 이름을 FK가 아니라 **문자열 스냅샷**으로 저장 — 나중에 그 플랜이
지워지거나 이름이 바뀌어도 이력은 그 당시 값 그대로 남음.

### `PATCH /admin/subscriptions/{id}` `ADM-SUB-03` ✅

```mermaid
sequenceDiagram
    participant C as Client
    participant Ctrl as AdminSubscriptionController
    participant S as AdminSubscriptionService
    participant Repo as ShopSubscriptionRepository
    participant PlanSvc as ShopPlanAssignmentService
    participant HistoryRepo as ShopSubscriptionHistoryRepository

    C->>Ctrl: PATCH /admin/subscriptions/{id} {planId, status, currentPeriodStart, currentPeriodEnd, cancelledAt, reason}
    Note over Ctrl: @PreAuthorize("hasRole('SUPER_ADMIN')")
    Ctrl->>S: update(subscriptionId, request, principal.shopUserId)
    S->>Repo: findById(subscriptionId)
    alt 없음
        S-->>C: SHOP_SUBSCRIPTION_NOT_FOUND (404)
    else
        Repo-->>S: subscription
        S->>S: newStatus = toStatus(request.status)
        alt status 값이 잘못됨
            S-->>C: INVALID_INPUT (400)
            Note over S: 플랜 배정을 건드리기 전에 먼저 검증함 —<br/>순서를 반대로 하면 "잘못된 요청인데<br/>플랜만 바뀌는" 반쪽 실패가 생길 수 있음
        else
            S->>S: previousPlanName/previousStatus 기록(비교용)
            S->>PlanSvc: assign(shop, planId, actorShopUserId)
            Note over PlanSvc: 11-1장 "공용 로직" 참고 —<br/>다운그레이드 캐스케이드 포함
            S->>S: subscription.update(newStatus, periodStart, periodEnd, cancelledAt)
            alt 플랜 또는 상태가 실제로 바뀜
                S->>HistoryRepo: save(이전/이후 스냅샷 + reason)
            end
            S-->>Ctrl: SubscriptionResponse
            Ctrl-->>C: 200
        end
    end
```

**주목할 점**: 플랜/상태 둘 다 안 바뀌었으면(그냥 "저장"만 누른 경우) 이력을 안 남김 — 프론트가
변경 이력 탭에서 이전/이후를 비교해 다른 것만 보여주므로, 아무것도 안 바뀐 저장까지 쌓이면
의미 없는 이력만 늘어남.
