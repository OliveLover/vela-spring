# 테스트 시나리오 정리

이 문서는 `docs/api-spec.md`에 `[테스트 작성됨]`으로 표시된 엔드포인트들의 **실제 테스트 코드가
어떤 시나리오를 검증하는지**를 엔드포인트별로 정리합니다.

**작성 방식**: 테스트는 먼저 짜여진 시나리오 명세서를 보고 구현한 게 아니라, **운영 코드(Service/
Controller)를 먼저 읽고 그 안의 분기(성공 경로·소유권 가드·에러 코드·role 권한)를 역으로 테스트
시나리오로 뽑아서 짠 화이트박스 방식**입니다. 그래서 아래 목록은 "사용자가 화면에서 어떻게
쓰는가" 기준이 아니라 "코드가 어떤 조건에서 어떻게 분기하는가" 기준으로 짜여 있습니다. 각 시나리오
제목은 실제 테스트 메서드명(한글, `_`는 공백으로 표기)을 그대로 가져왔습니다.

**한계**: `processPayment`/`processGroupPayment`처럼 회원권·구독·크레딧이 동시에 걸리는 복잡한
금액 로직은 모든 조합을 다 검증하지 않고 대표 시나리오만 골라 확인했습니다. 실제 사용자 흐름
기준의 E2E 검증(화면에 어떻게 보이는지)은 이 문서의 범위가 아니며, Playwright나 `verify_*.mjs`
같은 실제 API 호출 스크립트가 맡는 영역입니다.

**식별 ID**(2026-10-24 도입): 각 엔드포인트 헤더 옆의 `AUTH-03` 같은 코드가 `docs/api-spec.md`
12장과 `docs/sequence.md`의 같은 코드를 가리킵니다. 시나리오 각각에 붙은 `AUTH-03-S05`
(서비스)/`AUTH-03-C01`(컨트롤러) 같은 하위 코드는 실제 테스트 코드의 `@Test` 바로 위 주석과
`grep`으로 1:1 대응됩니다 — 예를 들어 `grep -rn "AUTH-03-S05" src/test`로 그 시나리오를 검증하는
테스트 메서드를 바로 찾을 수 있습니다. 번호는 도메인별 로컬 순번(append-only)이라 나중에
시나리오가 추가돼도 기존 번호는 안 바뀝니다.

각 섹션 제목의 장 번호는 `docs/api-spec.md`의 장 번호와 동일합니다.

**개인 검증 체크박스**(2026-10-24 도입): 아래 각 시나리오 줄의 `- [ ]`는 AI가 짠 테스트를
사용자가 직접 코드까지 읽고 "맞다"고 확인했는지 추적하는 용도입니다(테스트 작성 여부와는
별개 — 작성됐다고 바로 체크되는 게 아니라, 사용자가 직접 리뷰해야 체크됨). 다음에 어디서부터
리뷰를 이어가면 되는지는 이 문서를 위에서부터 훑어 처음 나오는 `- [ ]`(체크 안 된 줄)를 찾으면
됩니다.

---

## 1. Auth

> **2026-10-25 전면 재작성** — `User`/`ShopUser`를 완전히 분리하는 재설계(AWS IAM의 "루트
> 계정(User)/하위 사용자(ShopUser)" 모델)를 하면서 이 장 전체의 메커니즘이 통째로 바뀌었습니다.
> 직원(MANAGER/STAFF)은 더 이상 `User`를 공유하지 않고 `ShopUser` 자신의 `email`/`password`/
> `name`/`phone`으로 완전히 독립된 매장별 계정이 됐습니다. 이 변경으로 "한 User를 여러 매장이
> 공유해서 생기던" 버그 체인(가입 차단, check-email 불일치, 재발급 권한 상승 등 — 전부 바로 위
> 체인지로그에 기록됨)이 재현 자체가 불가능해져서, 그 버그들을 검증하던 회귀 테스트는 전부
> 삭제하고 새 메커니즘 기준으로 다시 짰습니다. 아래 체크박스는 전부 리셋 — 전부 재검증 필요.

### `POST /auth/signup` — public `AUTH-01`

**서비스**: `AuthServiceTest.Signup` (`domain/auth/service/AuthServiceTest.java`)
- [x] `AUTH-01-S01` 정상 가입하면 매장과 OWNER ShopUser를 같이 생성한다 *(OWNER의 ShopUser도
  email/name/phone을 User에서 그대로 미러링해서 생성되는지까지 ArgumentCaptor로 확인)*
- [x] `AUTH-01-S02` 이미 존재하는 이메일이면 EMAIL_DUPLICATED *(2026-10-25 — `users` 테이블엔
  이제 매장 소유자만 들어가므로(직원은 더 이상 User를 안 만듦), 다시 단순한 `existsByEmail`
  기준으로 돌아옴)*
- [x] `AUTH-01-S03` 슬러그가 겹치면 다시 뽑아서 유니크한 슬러그로 생성한다 *(`generateUniqueSlug()`의
  `do-while` 재시도 로직 — `existsBySlug`를 `true, false` 순서로 스텁해서 첫 번째 충돌 후 실제로
  재시도가 일어나는지 `verify(times(2))`로 직접 확인)*
- [x] `AUTH-01-S04` 이미 다른 매장 직원 이메일이어도 가입 가능하다 *(2026-11-01 신설 — `AUTH-03-S06`
  과 같은 취지의 회귀 테스트. 진짜 충돌하는 `ShopUser`를 다른 매장에 만들어서 lenient로 깔아두고,
  `signup()`이 `shopUserRepository`로 중복 확인을 하는 코드 자체가 없다는 걸
  `verify(never())`로 고정. red-green 검증 완료(프로덕션에 그 체크를 잠깐 추가해서 이 테스트만
  정확히 실패하는 것 확인 후 원복))*
- [ ] `AUTH-01-S05` 기본 플랜이 있으면 가입시 자동 배정하고 구독을 ACTIVE로 만든다 *(2026-11-24
  신규 — `planRepository.findByIsDefaultTrue()`가 있는 플랜을 반환하면 `shop.assignPlan()` +
  `ShopSubscription(status=ACTIVE)`까지 같이 저장되는지 확인)*
- [ ] `AUTH-01-S06` 기본 플랜이 없으면 플랜 없이 TRIALING 구독만 만든다 *(`findByIsDefaultTrue()`가
  빈 값이면 플랜 배정 없이 `ShopSubscription(status=TRIALING)`만 생기는지 확인 — 모든 신규 매장이
  빠짐없이 구독 행을 갖게 하기 위한 안전망)*

> 컨트롤러 테스트는 없음(`@Valid` 검증만 있는 단순 바인딩이라 범위 밖).

### `GET /auth/check-email` — public `AUTH-02`

**서비스**: `AuthServiceTest.CheckEmail` (`domain/auth/service/AuthServiceTest.java`)
- [x] `AUTH-02-S01` 존재하지 않는 이메일이면 exists false
- [x] `AUTH-02-S02` 이미 존재하는 이메일이면 exists true *(2026-10-25 — `signup()`과 마찬가지로
  단순 `existsByEmail`로 돌아옴. "다른 매장 직원으로만 있으면" 같은 교차 판단은 더 이상 필요
  없음 — `users`/`shop_users`가 완전히 분리된 네임스페이스라서)*
- [x] `AUTH-02-S03` 직원 이메일이어도 User 기준으로만 판단한다 *(2026-11-01 신설 — `checkEmail()`
  이 `shopUserRepository`를 아예 안 건드리는지 `verifyNoInteractions`로 확인. `shopId` 파라미터
  자체가 없는 엔드포인트라 충돌 데이터를 따로 구성할 필요 없이 호출 횟수 0만 보면 충분)*

> 컨트롤러 테스트는 없음(단순 바인딩이라 범위 밖).

### `POST /auth/login` — public `AUTH-03`

> `asStaff` 필드 추가(2026-10-25): 예전엔 `shopSlug` 비어있는지만 보고 사장님/직원 탭을
> 추론했는데, "직원 탭인데 매장 코드를 안 적은 요청"이 프론트 검증을 우회하면 사장님 로그인으로
> 새버리는 구멍이 있었음(사용자가 직접 로그인 흐름을 추론만으로 발견). 프론트가 `asStaff`를
> 명시적으로 보내게 바꿔서 백엔드가 직접 판단하도록 수정.

**서비스**: `AuthServiceTest.Login` (`domain/auth/service/AuthServiceTest.java`)
- [x] `AUTH-03-S01` OWNER는 소유 매장으로 로그인한다 *(User 인증 → `findByOwnerId`로 매장 →
  `findByUserIdAndShopId`로 본인 ShopUser까지 찾아서 응답에 `userId`도 실리는지 확인)*
- [x] `AUTH-03-S02` 비밀번호가 틀리면 LOGIN_FAILED
- [x] `AUTH-03-S03` 이메일이 없으면 LOGIN_FAILED
- [x] `AUTH-03-S04` OWNER인데 소유 매장이 없으면 LOGIN_FAILED
- [x] `AUTH-03-S05` 직원은 매장의 ShopUser 자체 비밀번호로 로그인한다 *(2026-10-25 — 직원 로그인이
  `User`를 완전히 안 거침: `userRepository.findByEmail`이 한 번도 호출 안 되는지
  `verify(never())`로 직접 확인. 응답의 `userId`는 null)*
- [x] `AUTH-03-S06` 같은 이메일이 다른 매장에 독립된 직원 계정으로도 있을 수 있다 *(회귀 테스트 —
  한쪽은 자기 매장을 소유한 User(사장님 탭), 다른 쪽은 완전히 별개 매장의 독립된 직원 ShopUser
  (직원 탭, 비밀번호도 다름)로 서로 아무 연관이 없음을 확인. `userRepository`가 전혀 안 불림)*
- [x] `AUTH-03-S07` 직원 비밀번호가 틀리면 LOGIN_FAILED
- [x] `AUTH-03-S08` 직원 탭인데 매장코드가 없으면 INVALID_INPUT *(2026-10-25 — `asStaff=true`인데
  `shopSlug`가 비어있으면 바로 400으로 막음. `userRepository`는 전혀 안 불림)*
- [x] `AUTH-03-S09` 매장코드가 존재하지 않으면 LOGIN_FAILED
- [x] `AUTH-03-S10` 이 매장 소속이 아니면 LOGIN_FAILED
- [x] `AUTH-03-S11` 비활성화된 직원이면 LOGIN_FAILED
- [x] `AUTH-03-S12` 사장님 탭이면 매장코드가 있어도 무시하고 사장님 경로로 간다 *(2026-10-25 —
  `asStaff=false`가 최종 기준이라 `shopSlug`를 같이 보내도 라우팅엔 영향 없음을 확인.
  `shopRepository.findBySlug`가 전혀 안 불림)*
- [ ] `AUTH-03-S13` 이메일 미인증 OWNER는 비밀번호가 맞아도 EMAIL_NOT_VERIFIED *(2026-11-09 —
  비밀번호까지 확인한 뒤에 걸러야 "이 이메일이 가입돼 있는지"가 LOGIN_FAILED와 구분되어
  새나가지 않음. 뒤늦게 문서화)*
- [ ] `AUTH-03-S14` 비활성화된 사용자면 비밀번호가 맞아도 ACCOUNT_DEACTIVATED *(2026-11-22 추가 —
  SUPER_ADMIN이 매장/사용자 관리 화면에서 비활성화한 계정은 로그인 자체가 막혀야 함)*
- [ ] `AUTH-03-S15` OWNER 소속 매장이 비활성화됐으면 SHOP_DEACTIVATED
- [ ] `AUTH-03-S16` 직원 매장이 비활성화됐으면 비밀번호 확인 전에 SHOP_DEACTIVATED *(매장 slug는
  로그인 폼에 이미 공개된 값이라, 비밀번호 검증보다 먼저 걸러도 계정 존재 여부가 안 새어나감 —
  S13의 EMAIL_NOT_VERIFIED와는 반대로 순서가 역전됨)*

**컨트롤러**: `AuthControllerTest` (`domain/auth/controller/AuthControllerTest.java`)
- [x] `AUTH-03-C01` 로그인에 성공하면 200과 토큰을 반환한다
- [x] `AUTH-03-C02` 이메일이 비어있으면 400
- [x] `AUTH-03-C03` 비밀번호가 비어있으면 400
- [x] `AUTH-03-C04` asStaff가 없으면 400 *(2026-10-25 신설 — `@NotNull` 검증)*

### `POST /auth/reissue` — public `AUTH-04`

**서비스**: `AuthServiceTest.Reissue` (`domain/auth/service/AuthServiceTest.java`)
- [x] `AUTH-04-S01` 유효한 토큰이면 재발급하고 현재 role을 그대로 싣는다 *(2026-10-25 — `stored.
  getShopUser()`는 JPA 지연 로딩이라 재발급마다 DB에서 다시 읽힘. 재조회할 "두 번째 신원" 자체가
  없어져서 예전처럼 `shopUserRepository.findByUserIdAndShopId`를 또 호출할 필요가 없어짐)*
- [x] `AUTH-04-S02` OWNER 세션이면 userId 클레임도 같이 실어서 재발급한다
- [x] `AUTH-04-S03` 토큰이 유효하지 않으면 INVALID_TOKEN
- [x] `AUTH-04-S04` 저장된 토큰이 없으면 INVALID_TOKEN
- [x] `AUTH-04-S05` 이미 폐기된 토큰이면 REFRESH_TOKEN_REUSED로 이 세션을 무효화한다 *(토큰 재사용
  탐지 → 탈취 의심 시 `revokeAllByShopUserId` 호출. 2026-10-25 — 무효화 범위가 "그 사람의 모든
  매장 세션"에서 "이 로그인 세션 하나"로 좁아짐, `RefreshToken.shopUser` 단일 FK 덕분)*
- [x] `AUTH-04-S06` 만료된 토큰이면 EXPIRED_TOKEN
- [x] `AUTH-04-S07` 비활성화된 직원이면 INVALID_TOKEN *(2026-10-25 겸사겸사 고침 — 예전엔 비활성화/
  삭제된 직원의 리프레시 토큰이 만료 전까지 계속 유효하던 갭이 있었음)*
- [x] `AUTH-04-S08` 삭제된 직원이면 INVALID_TOKEN
- [ ] `AUTH-04-S09` 매장이 비활성화됐으면 재발급 시점에 SHOP_DEACTIVATED *(2026-11-22 추가 — 이미
  발급된 리프레시 토큰도 매장 비활성화가 적용돼야 함. 로그인 당시엔 멀쩡했다가 그 사이 관리자가
  매장을 껐을 수 있어서. `stored.isRevoked()`가 여전히 false인지까지 확인해서 "거부됐지만 토큰
  자체는 안 폐기됨"을 명확히 함)*
- [ ] `AUTH-04-S10` OWNER 세션인데 사용자가 비활성화됐으면 재발급 시점에 ACCOUNT_DEACTIVATED
- [ ] `AUTH-04-S11` SUPER_ADMIN 세션은 자기 매장이 비활성화돼도 재발급된다 *(SUPER_ADMIN이 매장
  관리 화면에서 자기 소속 더미 매장(Vela Admin)을 실수로 비활성화해도 스스로 안 잠기게 하는
  예외 — `userRepository.findById`가 전혀 안 불리는지까지 `verify(never())`로 확인)*

**컨트롤러**: `AuthControllerTest` (`domain/auth/controller/AuthControllerTest.java`)
- [x] `AUTH-04-C01` 재발급에 성공하면 200과 새 토큰을 반환한다
- [x] `AUTH-04-C02` refresh_token이 비어있으면 400

> `logout`(`AUTH-05`)은 단순 CRUD라 범위 밖(테스트 없음, ID는 api-spec.md에 부여돼 있지만 하위
> 시나리오 없음).

---

## 1-1. User (내 정보)

> 2026-11-02 추가 — 비밀번호 변경 시 refresh token을 무효화하도록 고치면서(아래 `USER-03-S01`
> 참고), 그동안 테스트가 전혀 없던 `UserService` 전체(`getMe`/`updateMe`/`changePassword`)에
> 처음 테스트를 붙였습니다. `listAvatarPresets`/`selectAvatarPreset`/`uploadAvatar`(`USER-04`~
> `USER-06`)는 S3 연동이라 이번 범위 밖 — 아래 "아직 테스트가 없는 엔드포인트" 참고.

### `GET /users/me` — all `USER-01`

**서비스**: `UserServiceTest` (`domain/user/service/UserServiceTest.java`)
- [x] `USER-01-S01` 프로필 사진이 없으면 `pictureUrl` null로 반환
- [x] `USER-01-S02` 존재하지 않으면 `USER_NOT_FOUND`

### `PATCH /users/me` — all `USER-02`

**서비스**: `UserServiceTest`
- [x] `USER-02-S01` 이름/전화번호를 바꾸고, OWNER 본인 `ShopUser` 표시 사본도 같이 동기화
  *(안 하면 직원목록·감사이력 표시가 옛날 이름으로 남음)*
- [x] `USER-02-S02` 미러 `ShopUser`가 없어도 `User` 본인 정보는 정상 변경

### `PATCH /users/me/password` — all `USER-03`

**서비스**: `UserServiceTest`
- [x] `USER-03-S01` 현재 비밀번호가 맞으면 변경하고 **모든 refresh token을 무효화한다**
  *(2026-11-02 추가 — 비밀번호를 바꾸는 이유 중 하나가 "내 계정에 누가 접근했을까봐"인데, 그동안
  세션을 전혀 안 끊어서 탈취된 세션이 있어도 자연 만료까지 계속 유효하던 갭. `logout()`과 같은
  `revokeAllByShopUserId` 재사용)*
- [x] `USER-03-S02` 현재 비밀번호가 틀리면 `INVALID_CURRENT_PASSWORD`이고 토큰은 건드리지 않는다
- [x] `USER-03-S03` OWNER 본인 `ShopUser` 행이 없어도 비밀번호 변경 자체는 성공한다

---

## 2. Shop

> **2026-11-24 신규** — `GET /shop/settings`에 플랜 한도 노출 로직이 추가되면서 `domain/shop`
> 패키지에 처음으로 테스트가 생김(`SHOP-01`). `SHOP-02`~`SHOP-05`는 여전히 단순 CRUD/업로드라
> 범위 밖(아래 "아직 테스트가 없는 엔드포인트" 참고).

### `GET /shop/settings` — all `SHOP-01`

**서비스**: `ShopServiceTest.GetSettings` (`domain/shop/service/ShopServiceTest.java`)
- [ ] `SHOP-01-S01` 플랜이 없으면 두 한도 모두 null로 무제한을 의미한다
- [ ] `SHOP-01-S02` 플랜이 있으면 그 플랜의 한도를 그대로 내려준다
- [ ] `SHOP-01-S03` 플랜은 있는데 한도 값이 null이면 0(불가)을 의미하며 무제한과 구분된다
  *(`planName`이 채워져 있다는 점으로 "플랜 없음"과 구분됨 — `max_staff`/`max_photo_per_session`
  자체만 보면 두 경우가 똑같이 null이라 구분이 안 됨)*

> 컨트롤러 테스트는 없음(단순 바인딩이라 범위 밖).

---

## 3. Service

### `GET /services` — all `SVC-01`

**서비스**: `ServiceServiceTest.ListServices`
- [x] `SVC-01-S01` 삭제되지 않은 매장 서비스만 반환한다

**컨트롤러**: `ServiceControllerTest`
- [x] `SVC-01-C01` 목록조회는 모든 role이 허용된다

### `POST /services` — OWNER, MANAGER `SVC-02`

**서비스**: `ServiceServiceTest.CreateService`
- [x] `SVC-02-S01` 매장과 요청값으로 서비스를 생성하고 응답한다
- [x] `SVC-02-S02` 매장이 없으면 SHOP_NOT_FOUND
- [x] `SVC-02-S03` actor로 조회되는 ShopUser가 없어도 createdBy null로 생성된다

**컨트롤러**: `ServiceControllerTest`
- [x] `SVC-02-C01` 생성은 OWNER/MANAGER만 허용한다
- [x] `SVC-02-C02` 생성은 STAFF를 거부한다
- [x] `SVC-02-C03` 생성시 이름이 비어있으면 400

### `PATCH /services/{id}` — OWNER, MANAGER `SVC-03`

**서비스**: `ServiceServiceTest.UpdateService`
- [x] `SVC-03-S01` 정상 수정하면 변경된 값으로 응답한다
- [x] `SVC-03-S02` 존재하지 않는 서비스면 SERVICE_NOT_FOUND
- [x] `SVC-03-S03` 다른 매장 소속 서비스면 SERVICE_NOT_FOUND로 가린다
- [x] `SVC-03-S04` 이미 삭제된 서비스면 SERVICE_NOT_FOUND
- [x] `SVC-03-S05` 활성에서 비활성으로 바뀌면 연결된 활성 회원권 상품을 연쇄적으로 비활성화한다
- [x] `SVC-03-S06` 비활성 상태를 그대로 유지하면 회원권/구독 상품 조회조차 하지 않는다
- [x] `SVC-03-S07` 비활성에서 활성으로 바뀌는 경우에도 회원권/구독 상품은 건드리지 않는다
- [x] `SVC-03-S08` 활성에서 비활성으로 바뀌면 구성 항목으로 포함한 활성 구독 상품도 연쇄적으로 비활성화한다
- [x] `SVC-03-S09` 같은 구독 상품에 걸린 항목이 여러 개여도 그 상품은 한 번만 비활성화된다

**컨트롤러**: `ServiceControllerTest`
- [x] `SVC-03-C01` 수정은 STAFF를 거부한다
- [x] `SVC-03-C02` 수정은 OWNER/MANAGER를 허용한다

### `DELETE /services/{id}` — OWNER, MANAGER `SVC-04`

**서비스**: `ServiceServiceTest.DeleteService`
- [x] `SVC-04-S01` 활성 상태면 삭제를 거부한다
- [x] `SVC-04-S02` 비활성 상태면 소프트 삭제된다
- [x] `SVC-04-S03` 다른 매장 소속이면 SERVICE_NOT_FOUND로 가린다

**컨트롤러**: `ServiceControllerTest`
- [x] `SVC-04-C01` 삭제는 STAFF를 거부한다
- [x] `SVC-04-C02` 삭제는 OWNER/MANAGER를 허용한다

---

## 4. Customer

### `GET /customers` — all `CUST-01`

**서비스**: `CustomerServiceTest.ListCustomers`
- [x] `CUST-01-S01` 활성 고객만 반환한다

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-01-C01` 고객 목록조회는 모든 role이 허용된다

### `POST /customers` — all `CUST-02`

**서비스**: `CustomerServiceTest.CreateCustomer`
- [x] `CUST-02-S01` 고객을 생성한다
- [x] `CUST-02-S02` 전화번호가 중복되면 예외

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-02-C01` 고객 생성은 모든 role이 허용된다
- [x] `CUST-02-C02` 고객 생성시 이름이 없으면 400

### `PATCH /customers/{id}` — all `CUST-03`

**서비스**: `CustomerServiceTest.UpdateCustomer`
- [x] `CUST-03-S01` 고객 정보를 수정한다
- [x] `CUST-03-S02` 전화번호 변경시 중복이면 예외
- [x] `CUST-03-S03` 다른 매장 소속이면 CUSTOMER_NOT_FOUND

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-03-C01` 고객 수정은 모든 role이 허용된다

### `DELETE /customers/{id}` — OWNER, MANAGER `CUST-04`

**서비스**: `CustomerServiceTest.DeleteCustomer`
- [x] `CUST-04-S01` 고객을 비활성화한다
- [x] `CUST-04-S02` 다른 매장 소속이면 CUSTOMER_NOT_FOUND

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-04-C01` 고객 삭제는 STAFF를 거부한다
- [x] `CUST-04-C02` 고객 삭제는 OWNER/MANAGER를 허용한다

### `PATCH /customers/{id}/blacklist` — OWNER, MANAGER `CUST-05`

**서비스**: `CustomerServiceTest.UpdateBlacklist`
- [x] `CUST-05-S01` 블랙리스트로 등록한다
- [x] `CUST-05-S02` 블랙리스트를 해제한다
- [x] `CUST-05-S03` 고객이 없으면 CUSTOMER_NOT_FOUND

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-05-C01` 블랙리스트 등록은 STAFF를 거부한다
- [x] `CUST-05-C02` 블랙리스트 등록은 OWNER/MANAGER를 허용한다

### `GET /customers/{id}/credit-transactions` — all `CUST-06`

**서비스**: `CustomerServiceTest.ListCreditTransactions`
- [x] `CUST-06-S01` 고객의 크레딧 거래내역을 반환한다
- [x] `CUST-06-S02` 다른 매장 소속이면 CUSTOMER_NOT_FOUND

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-06-C01` 크레딧 거래내역 조회는 모든 role이 허용된다

### `POST /customers/{id}/credit` — all `CUST-07`

**서비스**: `CustomerServiceTest.AddCredit`
- [x] `CUST-07-S01` 선결제를 충전한다
- [x] `CUST-07-S02` 다른 매장 소속이면 CUSTOMER_NOT_FOUND

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-07-C01` 선결제 충전은 모든 role이 허용된다
- [x] `CUST-07-C02` 선결제 충전시 결제내역이 비어있으면 400

### `GET /customers/credit-topups` — OWNER, MANAGER `CUST-08`

**서비스**: `CustomerServiceTest.ListCreditTopUpsForShop`
- [x] `CUST-08-S01` 매장의 선결제 충전내역을 반환한다 *(note="선결제 충전" 문자열 매칭으로 수동
  충전만 가려냄 — 예약 결제 초과분이 자동 적립되는 크레딧은 안 섞임)*

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-08-C01` 매장 선결제 충전내역 조회는 STAFF를 거부한다
- [x] `CUST-08-C02` 매장 선결제 충전내역 조회는 OWNER/MANAGER를 허용한다

### `GET /customers/{id}/bookings` — all `CUST-09`

**서비스**: `BookingServiceTest.ListBookingsByCustomer` (`domain/booking/service/BookingServiceTest.java`)
- [x] `CUST-09-S01` 예약이 없으면 빈 목록을 반환한다
- [x] `CUST-09-S02` 그룹 없는 예약은 사진 없이 반환한다
- [x] `CUST-09-S03` 그룹에 속한 예약은 전후 사진을 타입별로 나눠 반환한다
- [x] `CUST-09-S04` 고객이 없으면 CUSTOMER_NOT_FOUND
- [x] `CUST-09-S05` 다른 매장 소속이면 CUSTOMER_NOT_FOUND로 가린다

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-09-C01` 예약 목록조회는 모든 role이 허용된다

### `GET /customers/{id}/payment-history` — all `CUST-10`

**서비스**: `BookingServiceTest.ListPaymentHistoryForCustomer`
- [x] `CUST-10-S01` 결제확인된 예약들을 최근순으로 반환한다
- [x] `CUST-10-S02` 결제확인된 예약이 없으면 빈 목록을 반환한다
- [x] `CUST-10-S03` 고객이 없으면 CUSTOMER_NOT_FOUND
- [x] `CUST-10-S04` 다른 매장 소속이면 CUSTOMER_NOT_FOUND로 가린다

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-10-C01` 결제이력 조회는 모든 role이 허용된다

### `POST /customers/{id}/memberships` — all `CUST-11`

**서비스**: `CustomerMembershipServiceTest.Purchase` (`domain/membership/service/CustomerMembershipServiceTest.java`)
- [x] `CUST-11-S01` 상품을 구매한다
- [x] `CUST-11-S02` 결제 합계가 상품가격과 다르면 INVALID_INPUT
- [x] `CUST-11-S03` 상품이 비활성이면 MEMBERSHIP_PLAN_INACTIVE
- [x] `CUST-11-S04` 상품이 없으면 MEMBERSHIP_PLAN_NOT_FOUND
- [x] `CUST-11-S05` 고객이 다른 매장 소속이면 CUSTOMER_NOT_FOUND

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-11-C01` 회원권 구매는 모든 role이 허용된다
- [x] `CUST-11-C02` 회원권 구매시 상품을 안 고르면 400

### `GET /customers/{id}/memberships` — all `CUST-12`

**서비스**: `CustomerMembershipServiceTest.ListMemberships`
- [x] `CUST-12-S01` 고객의 회원권목록을 구매일 최신순으로 반환한다
- [x] `CUST-12-S02` 다른 매장 소속이면 CUSTOMER_NOT_FOUND

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-12-C01` 회원권 목록조회는 모든 role이 허용된다

### `GET /customers/{id}/memberships/{id}/transactions` — all `CUST-13`

**서비스**: `CustomerMembershipServiceTest.ListTransactions`
- [x] `CUST-13-S01` 거래내역을 반환한다
- [x] `CUST-13-S02` 회원권이 없으면 CUSTOMER_MEMBERSHIP_NOT_FOUND
- [x] `CUST-13-S03` 다른 고객 소속이면 CUSTOMER_MEMBERSHIP_NOT_FOUND로 가린다
- [x] `CUST-13-S04` 다른 매장 소속이면 CUSTOMER_MEMBERSHIP_NOT_FOUND로 가린다

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-13-C01` 회원권 거래내역 조회는 모든 role이 허용된다

### `POST /customers/{id}/subscriptions` — all `CUST-14`

**서비스**: `CustomerSubscriptionServiceTest.Purchase` (`domain/subscription/service/CustomerSubscriptionServiceTest.java`)
- [x] `CUST-14-S01` 정상 구매하면 구독과 상품의 항목들을 그대로 생성한다
- [x] `CUST-14-S02` 결제수단이 섞이면 null로 저장된다
- [x] `CUST-14-S03` 고객이 없으면 CUSTOMER_NOT_FOUND
- [x] `CUST-14-S04` 다른 매장 고객이면 CUSTOMER_NOT_FOUND로 가린다
- [x] `CUST-14-S05` 상품이 없으면 SUBSCRIPTION_PLAN_NOT_FOUND
- [x] `CUST-14-S06` 삭제된 상품이면 SUBSCRIPTION_PLAN_NOT_FOUND
- [x] `CUST-14-S07` 다른 매장 상품이면 SUBSCRIPTION_PLAN_NOT_FOUND로 가린다
- [x] `CUST-14-S08` 판매중단된 상품이면 SUBSCRIPTION_PLAN_INACTIVE
- [x] `CUST-14-S09` 결제 합계가 상품가격과 다르면 INVALID_INPUT

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-14-C01` 구독 구매는 모든 role이 허용된다
- [x] `CUST-14-C02` 결제내역이 비어있으면 role과 무관하게 400

### `GET /customers/{id}/subscriptions` — all `CUST-15`

**서비스**: `CustomerSubscriptionServiceTest.ListSubscriptions`
- [x] `CUST-15-S01` 고객의 구독 목록을 최근 구매순으로 반환한다
- [x] `CUST-15-S02` 리필 시점이 지난 항목은 채워지고 정기 리필 거래가 남는다 *(스케줄러 없이 조회
  시점에 지연 계산하는 핵심 로직)*
- [x] `CUST-15-S03` 리필 시점이 안 지났으면 그대로 두고 거래를 안 남긴다
- [x] `CUST-15-S04` 고객이 없으면 CUSTOMER_NOT_FOUND
- [x] `CUST-15-S05` 다른 매장 고객이면 CUSTOMER_NOT_FOUND로 가린다

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-15-C01` 구독 목록조회는 모든 role이 허용된다

### `GET /customers/{id}/subscriptions/{id}/items/{id}/transactions` — all `CUST-16`

**서비스**: `CustomerSubscriptionServiceTest.ListItemTransactions`
- [x] `CUST-16-S01` 항목의 거래 내역을 최근순으로 반환한다
- [x] `CUST-16-S02` 구독이 없으면 CUSTOMER_SUBSCRIPTION_NOT_FOUND
- [x] `CUST-16-S03` 다른 고객 소속 구독이면 CUSTOMER_SUBSCRIPTION_NOT_FOUND로 가린다
- [x] `CUST-16-S04` 다른 매장 소속 구독이면 CUSTOMER_SUBSCRIPTION_NOT_FOUND로 가린다
- [x] `CUST-16-S05` 항목이 없으면 CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND
- [x] `CUST-16-S06` 항목이 다른 구독 소속이면 CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND

**컨트롤러**: `CustomerControllerTest`
- [x] `CUST-16-C01` 항목별 거래내역 조회는 모든 role이 허용된다

---

## 5. Staff

> **2026-10-25 전면 재작성** — `User`/`ShopUser` 완전 분리로 `createStaff()`의 "기존 User
> 재사용" 분기 자체가 삭제됨(더 이상 재사용할 공유 계정이 없음). 이 장 전체 체크박스 리셋.

### `GET /staff/check-email` — OWNER, MANAGER `STAFF-06`

**서비스**: `StaffServiceTest.CheckEmail` (`domain/staff/service/StaffServiceTest.java`)
- [x] `STAFF-06-S01` 이 매장에 없는 이메일이면 exists false
- [x] `STAFF-06-S02` 이미 이 매장에 있으면 exists true *(2026-10-25 — `shopUserRepository.
  existsByShopIdAndEmail` 하나로 단순화됨. `UserRepository` 의존 자체가 없어짐)*

> 컨트롤러 테스트는 없음(단순 바인딩이라 범위 밖).

### `POST /staff` — OWNER, MANAGER `STAFF-01`

**서비스**: `StaffServiceTest.CreateStaff` (`domain/staff/service/StaffServiceTest.java`)
- [x] `STAFF-01-S01` 새 직원을 매장 범위 자체 계정으로 등록한다 *(2026-10-25 — User를 안 만들고
  ShopUser 자신의 email/password(암호화)/name/phone으로 바로 생성되는지 ArgumentCaptor로 확인,
  `saved.getUser()`가 null인지까지 확인)*
- [x] `STAFF-01-S02` 이미 이 매장에 같은 이메일이 있으면 EMAIL_DUPLICATED *(예전엔 "기존 유저 재사용
  vs 진짜 중복"을 가르는 분기였는데, 이제 재사용 자체가 없어져서 단순 중복 체크 하나로 통합됨)*
- [x] `STAFF-01-S03` OWNER role로 생성하면 INVALID_INPUT
- [x] `STAFF-01-S04` 매장이 없으면 SHOP_NOT_FOUND
- [ ] `STAFF-01-S05` 플랜 최대 직원수를 넘으면 PLAN_STAFF_LIMIT_EXCEEDED *(2026-11-24 신규 — 새로
  만드는 직원은 항상 `isActive=true`로 시작하므로 생성 시점에도 정원 체크가 걸려야 함)*
- [ ] `STAFF-01-S06` 플랜 정원 이내면 생성된다

**컨트롤러**: `StaffControllerTest` (`domain/staff/controller/StaffControllerTest.java`)
- [x] `STAFF-01-C01` 생성은 STAFF를 거부한다
- [x] `STAFF-01-C02` 생성은 OWNER/MANAGER를 허용한다
- [x] `STAFF-01-C03` 생성시 이메일 형식이 틀리면 400

### `GET /staff` — OWNER, MANAGER `STAFF-02`

**서비스**: `StaffServiceTest.ListStaff`
- [x] `STAFF-02-S01` OWNER를 제외한 직원 목록을 반환한다

**컨트롤러**: `StaffControllerTest`
- [x] `STAFF-02-C01` 목록조회는 STAFF를 거부한다
- [x] `STAFF-02-C02` 목록조회는 OWNER/MANAGER를 허용한다

### `GET /staff/bookable` — all `STAFF-03`

**서비스**: `StaffServiceTest.ListBookableStaff`
- [x] `STAFF-03-S01` OWNER를 포함한 전체 목록을 반환한다

**컨트롤러**: `StaffControllerTest`
- [x] `STAFF-03-C01` 예약담당자 목록조회는 모든 role이 허용된다 *(`/staff/bookable`만 STAFF도 허용되는
  권한 차이)*

### `PATCH /staff/{id}` — OWNER, MANAGER `STAFF-04`

**서비스**: `StaffServiceTest.UpdateStaff`
- [x] `STAFF-04-S01` 직원 정보를 수정한다
- [x] `STAFF-04-S02` 비활성에서 활성으로 전환한다
- [x] `STAFF-04-S03` 활성에서 비활성으로 전환한다
- [x] `STAFF-04-S04` OWNER role로 변경하면 INVALID_INPUT
- [x] `STAFF-04-S05` 직원이 없으면 STAFF_NOT_FOUND
- [x] `STAFF-04-S06` 다른 매장 소속이면 STAFF_NOT_FOUND로 가린다
- [ ] `STAFF-04-S07` 플랜 다운그레이드로 정원을 넘었으면 재활성화시 PLAN_STAFF_LIMIT_EXCEEDED
  *(2026-11-24 신규 — 비활성→활성 전환에만 걸리는 체크, 활성 상태 유지나 활성→비활성 전환에는
  영향 없음)*
- [ ] `STAFF-04-S08` 플랜 정원 이내면 재활성화된다

**컨트롤러**: `StaffControllerTest`
- [x] `STAFF-04-C01` 수정은 STAFF를 거부한다
- [x] `STAFF-04-C02` 수정은 OWNER/MANAGER를 허용한다
- [x] `STAFF-04-C03` 수정시 이름이 없으면 400

### `DELETE /staff/{id}` — OWNER, MANAGER `STAFF-05`

**서비스**: `StaffServiceTest.DeleteStaff`
- [x] `STAFF-05-S01` 비활성 직원을 삭제한다
- [x] `STAFF-05-S02` 활성 직원이면 STAFF_STILL_ACTIVE *(활성 상태면 삭제 못 하는 가드)*
- [x] `STAFF-05-S03` 직원이 없으면 STAFF_NOT_FOUND
- [x] `STAFF-05-S04` 다른 매장 소속이면 STAFF_NOT_FOUND로 가린다

**컨트롤러**: `StaffControllerTest`
- [x] `STAFF-05-C01` 삭제는 STAFF를 거부한다
- [x] `STAFF-05-C02` 삭제는 OWNER/MANAGER를 허용한다

### `GET /staff/me` — MANAGER, STAFF `STAFF-07`

**신규(2026-10-25)** — 직원 자기 정보 조회. `/users/me`는 OWNER 전용으로 좁혀져서(직원 세션엔
`userId`가 없음), 직원용으로 따로 만듦. `principal.getShopUserId()`로 바로 자기 행을 찾아서
`shopId` 교차 확인 자체가 필요 없음(토큰 주체가 곧 그 행).

**서비스**: `StaffServiceTest.Me` (`domain/staff/service/StaffServiceTest.java`)
- [x] `STAFF-07-S01` 내 정보를 조회한다

**컨트롤러**: `StaffControllerTest` (`domain/staff/controller/StaffControllerTest.java`)
- [x] `STAFF-07-C01` 내 정보 조회는 OWNER를 거부한다
- [x] `STAFF-07-C02` 내 정보 조회는 MANAGER/STAFF를 허용한다

### `PATCH /staff/me` — MANAGER, STAFF `STAFF-08`

**서비스**: `StaffServiceTest.Me`
- [x] `STAFF-08-S01` 내 이름과 전화번호를 수정한다

**컨트롤러**: `StaffControllerTest`
- [x] `STAFF-08-C01` 내 정보 수정은 OWNER를 거부한다
- [x] `STAFF-08-C02` 내 정보 수정은 MANAGER/STAFF를 허용한다

### `PATCH /staff/me/password` — MANAGER, STAFF `STAFF-09`

**서비스**: `StaffServiceTest.Me`
- [x] `STAFF-09-S01` 현재 비밀번호가 맞으면 변경하고 **모든 refresh token을 무효화한다**
  *(2026-11-02 추가 — `USER-03-S01`과 동일한 이유·동일한 `revokeAllByShopUserId` 재사용)*
- [x] `STAFF-09-S02` 현재 비밀번호가 틀리면 INVALID_CURRENT_PASSWORD이고 토큰은 건드리지 않는다

**컨트롤러**: `StaffControllerTest`
- [x] `STAFF-09-C01` 비밀번호 변경은 OWNER를 거부한다
- [x] `STAFF-09-C02` 비밀번호 변경은 MANAGER/STAFF를 허용한다

---

## 6. Booking / 6-1. Booking Group / 6-2. Refund

> `BookingService` 하나가 예약·그룹·결제·환불을 전부 담당하는 1400줄짜리 클래스라, 테스트도 전부
> `BookingServiceTest.java` 한 파일에 `@Nested` 클래스로 모여 있습니다.

### `POST /bookings` — all `BKG-04`

**서비스**: `BookingServiceTest.CreateBooking`
- [x] `BKG-04-S01` 예약을 생성한다
- [x] `BKG-04-S02` 매장이 없으면 SHOP_NOT_FOUND
- [x] `BKG-04-S03` 고객이 없으면 CUSTOMER_NOT_FOUND
- [x] `BKG-04-S04` 고객이 다른 매장 소속이면 CUSTOMER_NOT_FOUND
- [x] `BKG-04-S05` 상담이 다른 매장 소속이면 CONSULTATION_NOT_FOUND
- [x] `BKG-04-S06` 서비스가 없으면 SERVICE_NOT_FOUND
- [x] `BKG-04-S07` 서비스가 다른 매장 소속이면 SERVICE_NOT_FOUND
- [x] `BKG-04-S08` 담당자가 다른 매장 소속이면 STAFF_NOT_FOUND
- [x] `BKG-04-S09` 담당자 시간이 겹치면 BOOKING_TIME_CONFLICT
- [x] `BKG-04-S10` 고객 시간이 겹치면 BOOKING_TIME_CONFLICT
- [x] `BKG-04-S11` 상담과 시간이 겹치면 BOOKING_TIME_CONFLICT

**컨트롤러**: `BookingControllerTest`
- [x] `BKG-04-C01` 생성은 모든 role이 허용된다
- [x] `BKG-04-C02` 생성시 고객을 안 고르면 400

### `GET /bookings` — all `BKG-01`

**서비스**: `BookingServiceTest.ListBookings`
- [x] `BKG-01-S01` 기간 내 예약 목록을 반환한다
- [x] `BKG-01-S02` 예약이 없으면 빈 목록을 반환한다

**컨트롤러**: `BookingControllerTest`
- [x] `BKG-01-C01` 목록조회는 모든 role이 허용된다

### `GET /bookings/history` — OWNER, MANAGER `BKG-02`

**서비스**: `BookingServiceTest.ListAllForShop`
- [x] `BKG-02-S01` 매장 전체 예약을 최근순으로 반환한다
- [x] `BKG-02-S02` 예약이 없으면 빈 목록을 반환한다

**컨트롤러**: `BookingControllerTest`
- [x] `BKG-02-C01` 예약이력조회는 STAFF를 거부한다
- [x] `BKG-02-C02` 예약이력조회는 OWNER/MANAGER를 허용한다

### `GET /bookings/payment-history` — OWNER, MANAGER, STAFF `BKG-03`

**서비스**: `BookingServiceTest.ListPaymentHistoryForShop`
- [x] `BKG-03-S01` 그룹 없는 예약은 개별 행으로 반환한다
- [x] `BKG-03-S02` 그룹에 예약이 2개 이상이면 한 줄로 합쳐서 반환한다 *(핵심 로직)*
- [x] `BKG-03-S03` 그룹에 예약이 1개뿐이면 개별 행으로 반환한다 *(단건 결제 경로를 탄 1개짜리 그룹은
  합치지 않는 분기 — 핵심 로직)*
- [x] `BKG-03-S04` 결제확인된 예약이 없으면 빈 목록을 반환한다

**컨트롤러**: `BookingControllerTest`
- [x] `BKG-03-C01` 수납이력조회는 모든 role이 허용된다

### `PATCH /bookings/{id}` — all `BKG-05`

**서비스**: `BookingServiceTest.UpdateBooking`
- [x] `BKG-05-S01` 예약을 수정한다
- [x] `BKG-05-S02` 이미 환불된 예약이면 BOOKING_ALREADY_REFUNDED
- [x] `BKG-05-S03` 예약이 없으면 BOOKING_NOT_FOUND
- [x] `BKG-05-S04` 다른 매장 소속이면 BOOKING_NOT_FOUND로 가린다
- [x] `BKG-05-S05` 서비스가 없으면 SERVICE_NOT_FOUND
- [x] `BKG-05-S06` 담당자 시간이 겹치면 BOOKING_TIME_CONFLICT
- [x] `BKG-05-S07` 고객 시간이 겹치면 BOOKING_TIME_CONFLICT
- [x] `BKG-05-S08` 상담과 시간이 겹치면 BOOKING_TIME_CONFLICT

**컨트롤러**: `BookingControllerTest`
- [x] `BKG-05-C01` 수정은 모든 role이 허용된다

### `DELETE /bookings/{id}` — all `BKG-06`

**서비스**: `BookingServiceTest.DeleteBooking`
- [x] `BKG-06-S01` 예약을 삭제한다
- [x] `BKG-06-S02` 결제 확인된 예약이면 BOOKING_PAYMENT_CONFIRMED
- [x] `BKG-06-S03` 예약이 없으면 BOOKING_NOT_FOUND
- [x] `BKG-06-S04` 그룹의 마지막 예약이면 그룹도 같이 삭제된다
- [x] `BKG-06-S05` 그룹에 다른 예약이 남아있으면 그룹은 유지된다

**컨트롤러**: `BookingControllerTest`
- [x] `BKG-06-C01` 삭제는 모든 role이 허용된다

### `POST /bookings/{id}/payments` — all `BKG-07`

**서비스**: `BookingServiceTest.ProcessPayment`
- [x] `BKG-07-S01` 결제를 등록하고 완납 처리한다
- [x] `BKG-07-S02` 이미 환불된 예약이면 BOOKING_ALREADY_REFUNDED
- [x] `BKG-07-S03` 예약이 없으면 BOOKING_NOT_FOUND
- [x] `BKG-07-S04` 저장된 결제 내역 수정이 반영된다
- [x] `BKG-07-S05` 저장된 결제 내역 삭제가 반영된다
- [x] `BKG-07-S06` 수정할 결제 내역이 없으면 PAYMENT_NOT_FOUND
- [x] `BKG-07-S07` 결제 삭제로 전체 리셋하면 미확정 상태로 돌아간다
- [x] `BKG-07-S08` 선결제 잔액 사용이 반영된다
- [x] `BKG-07-S09` 초과결제분이 선결제 잔액으로 적립된다
- [x] `BKG-07-S10` 회원권 차감이 반영된다
- [x] `BKG-07-S11` 회원권이 만료됐으면 MEMBERSHIP_EXPIRED
- [x] `BKG-07-S12` 구독 차감이 반영된다

**컨트롤러**: `BookingControllerTest`
- [x] `BKG-07-C01` 결제등록은 모든 role이 허용된다

### `GET /bookings/{id}/payments` — all `BKG-08`

**서비스**: `BookingServiceTest.ListPayments`
- [x] `BKG-08-S01` 결제 내역을 반환한다
- [x] `BKG-08-S02` 예약이 없으면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingControllerTest`
- [x] `BKG-08-C01` 결제내역조회는 모든 role이 허용된다

### `POST /bookings/{id}/refund` — OWNER, MANAGER `BKG-09`

**서비스**: `BookingServiceTest.RefundBooking`
- [x] `BKG-09-S01` 환불을 처리한다
- [x] `BKG-09-S02` 그룹에 예약이 2개 이상이면 BOOKING_GROUP_REFUND_NOT_SUPPORTED *(그룹 전체 환불은
  `refundBookingGroup`으로 따로 가야 한다는 가드)*
- [x] `BKG-09-S03` 이미 환불된 예약이면 BOOKING_ALREADY_REFUNDED
- [x] `BKG-09-S04` 결제 확인 전이면 BOOKING_NOT_REFUNDABLE
- [x] `BKG-09-S05` 환불 금액이 받은 금액을 넘으면 BOOKING_REFUND_EXCEEDS_PAID
- [x] `BKG-09-S06` 선결제 환불이 크레딧에 반영된다

**컨트롤러**: `BookingControllerTest`
- [x] `BKG-09-C01` 환불은 STAFF를 거부한다
- [x] `BKG-09-C02` 환불은 OWNER/MANAGER를 허용한다

### `GET /bookings/{id}/refunds` — all `BKG-10`

**서비스**: `BookingServiceTest.ListRefunds`
- [x] `BKG-10-S01` 환불 내역을 반환한다
- [x] `BKG-10-S02` 예약이 없으면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingControllerTest`
- [x] `BKG-10-C01` 환불내역조회는 모든 role이 허용된다

### `POST /booking-groups` — all `BKGRP-01`

**서비스**: `BookingServiceTest.CreateBookingGroup`
- [x] `BKGRP-01-S01` 그룹 예약을 생성한다
- [x] `BKGRP-01-S02` 고객이 없으면 CUSTOMER_NOT_FOUND
- [x] `BKGRP-01-S03` 고객이 다른 매장 소속이면 CUSTOMER_NOT_FOUND

**컨트롤러**: `BookingGroupControllerTest`
- [x] `BKGRP-01-C01` 생성은 모든 role이 허용된다
- [x] `BKGRP-01-C02` 생성시 서비스가 비어있으면 400

### `POST /booking-groups/{id}/payments` — all `BKGRP-02`

**서비스**: `BookingServiceTest.ProcessGroupPayment`
- [x] `BKGRP-02-S01` 그룹 결제를 카드 한 줄로 처리한다 *(예약별 할인/회원권/구독 적용 후 남은 청구액에
  결제수단을 워터폴로 분배하는 핵심 로직)*
- [x] `BKGRP-02-S02` 그룹이 없으면 BOOKING_NOT_FOUND
- [x] `BKGRP-02-S03` 다른 매장 소속이면 BOOKING_NOT_FOUND
- [x] `BKGRP-02-S04` 그룹에 속하지 않은 예약이면 BOOKING_NOT_FOUND
- [x] `BKGRP-02-S05` 전체 삭제하면 미확정 상태로 돌아간다

**컨트롤러**: `BookingGroupControllerTest`
- [x] `BKGRP-02-C01` 그룹결제는 모든 role이 허용된다
- [x] `BKGRP-02-C02` 그룹결제시 예약을 안 고르면 400

### `GET /booking-groups/{id}/payments` — all `BKGRP-03`

**서비스**: `BookingServiceTest.ListGroupPayments`
- [x] `BKGRP-03-S01` 그룹 결제 내역을 반환한다
- [x] `BKGRP-03-S02` 그룹이 없으면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingGroupControllerTest`
- [x] `BKGRP-03-C01` 그룹결제내역조회는 모든 role이 허용된다

### `PATCH /booking-groups/{id}` — all `BKGRP-04`

**서비스**: `BookingServiceTest.UpdateGroupNote`
- [x] `BKGRP-04-S01` 메모를 수정한다
- [x] `BKGRP-04-S02` 그룹이 없으면 BOOKING_NOT_FOUND
- [x] `BKGRP-04-S03` 다른 매장 소속이면 BOOKING_NOT_FOUND로 가린다

**컨트롤러**: `BookingGroupControllerTest`
- [x] `BKGRP-04-C01` 메모수정은 모든 role이 허용된다

### `POST /booking-groups/{id}/refund` — OWNER, MANAGER `BKGRP-05`

**서비스**: `BookingServiceTest.RefundBookingGroup`
- [x] `BKGRP-05-S01` 그룹 전체를 환불한다
- [x] `BKGRP-05-S02` 그룹이 없으면 BOOKING_NOT_FOUND
- [x] `BKGRP-05-S03` 이미 환불된 예약이 있으면 BOOKING_ALREADY_REFUNDED
- [x] `BKGRP-05-S04` 결제 확인 전 예약이 있으면 BOOKING_NOT_REFUNDABLE
- [x] `BKGRP-05-S05` 환불 금액이 받은 금액을 넘으면 BOOKING_REFUND_EXCEEDS_PAID

**컨트롤러**: `BookingGroupControllerTest`
- [x] `BKGRP-05-C01` 그룹환불은 STAFF를 거부한다
- [x] `BKGRP-05-C02` 그룹환불은 OWNER/MANAGER를 허용한다

### `GET /booking-groups/{id}/refunds` — all `BKGRP-06`

**서비스**: `BookingServiceTest.ListGroupRefunds`
- [x] `BKGRP-06-S01` 그룹 환불 내역을 반환한다
- [x] `BKGRP-06-S02` 그룹이 없으면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingGroupControllerTest`
- [x] `BKGRP-06-C01` 그룹환불내역조회는 모든 role이 허용된다

### `POST /booking-groups/{id}/photos` — all `BKGRP-07`

**서비스**: `BookingPhotoServiceTest.UploadPhoto` (`domain/booking/service/BookingPhotoServiceTest.java`)
- [x] `BKGRP-07-S01` 사진을 업로드한다
- [x] `BKGRP-07-S02` 잘못된 파일 형식이면 INVALID_INPUT
- [x] `BKGRP-07-S03` 잘못된 type 값이면 INVALID_INPUT
- [x] `BKGRP-07-S04` 그룹이 없으면 BOOKING_NOT_FOUND
- [x] `BKGRP-07-S05` 다른 매장 소속이면 BOOKING_NOT_FOUND로 가린다
- [ ] `BKGRP-07-S06` 플랜이 배정돼있는데 최대업로드장수가 비어있으면 PLAN_PHOTO_LIMIT_EXCEEDED
  *(2026-11-24 신규 — `maxStaff`와 null 의미가 정반대: 플랜이 있는데 이 필드만 null이면 0장/불가)*
- [ ] `BKGRP-07-S07` 전후 타입별 최대장수를 넘으면 PLAN_PHOTO_LIMIT_EXCEEDED *(before/after
  각각 독립적으로 카운트됨을 확인)*
- [ ] `BKGRP-07-S08` 최대장수 이내면 업로드된다

**컨트롤러**: `BookingGroupControllerTest`
- [x] `BKGRP-07-C01` 사진업로드는 모든 role이 허용된다(멀티파트)

### `DELETE /booking-groups/{id}/photos/{id}` — all `BKGRP-08`

**서비스**: `BookingPhotoServiceTest.DeletePhoto`
- [x] `BKGRP-08-S01` 사진을 삭제한다
- [x] `BKGRP-08-S02` 사진이 없으면 PHOTO_NOT_FOUND
- [x] `BKGRP-08-S03` 그룹이 없으면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingGroupControllerTest`
- [x] `BKGRP-08-C01` 사진삭제는 모든 role이 허용된다

---

## 7. Consultation

### `POST /consultations` — all `CONSULT-01`

**서비스**: `ConsultationServiceTest.CreateConsultation` (`domain/consultation/service/ConsultationServiceTest.java`)
- [x] `CONSULT-01-S01` 상담을 생성한다
- [x] `CONSULT-01-S02` 종료시간이 시작시간보다 빠르면 INVALID_INPUT
- [x] `CONSULT-01-S03` 매장이 없으면 SHOP_NOT_FOUND
- [x] `CONSULT-01-S04` 고객이 없으면 CUSTOMER_NOT_FOUND
- [x] `CONSULT-01-S05` 고객이 다른 매장 소속이면 CUSTOMER_NOT_FOUND
- [x] `CONSULT-01-S06` 상담자가 다른 매장 소속이면 STAFF_NOT_FOUND
- [x] `CONSULT-01-S07` 담당자가 같은 시간에 다른 상담이 있으면 CONSULTATION_TIME_CONFLICT
- [x] `CONSULT-01-S08` 담당자가 같은 시간에 예약이 있으면 교차검사로 CONSULTATION_TIME_CONFLICT
  *(상담↔예약 교차 겹침검사 4분기 중 담당자·상담 축)*
- [x] `CONSULT-01-S09` 고객이 같은 시간에 다른 상담이 있으면 CONSULTATION_TIME_CONFLICT
- [x] `CONSULT-01-S10` 고객이 같은 시간에 예약이 있으면 교차검사로 CONSULTATION_TIME_CONFLICT *(교차검사
  4분기 중 고객·예약 축)*

**컨트롤러**: `ConsultationControllerTest` (`domain/consultation/controller/ConsultationControllerTest.java`)
- [x] `CONSULT-01-C01` 생성은 모든 role이 허용된다
- [x] `CONSULT-01-C02` 생성시 고객을 안 고르면 400

### `GET /consultations` — all `CONSULT-02`

**서비스**: `ConsultationServiceTest.ListConsultations`
- [x] `CONSULT-02-S01` 기간 내 상담 목록을 반환한다

**컨트롤러**: `ConsultationControllerTest`
- [x] `CONSULT-02-C01` 목록조회는 모든 role이 허용된다

### `PATCH /consultations/{id}` — all `CONSULT-03`

**서비스**: `ConsultationServiceTest.UpdateConsultation`
- [x] `CONSULT-03-S01` 상담을 수정한다
- [x] `CONSULT-03-S02` 종료시간이 시작시간보다 빠르면 INVALID_INPUT
- [x] `CONSULT-03-S03` 상담이 없으면 CONSULTATION_NOT_FOUND
- [x] `CONSULT-03-S04` 다른 매장 소속이면 CONSULTATION_NOT_FOUND로 가린다

**컨트롤러**: `ConsultationControllerTest`
- [x] `CONSULT-03-C01` 수정은 모든 role이 허용된다
- [x] `CONSULT-03-C02` 수정시 상태가 없으면 400

### `DELETE /consultations/{id}` — all `CONSULT-04`

**서비스**: `ConsultationServiceTest.DeleteConsultation`
- [x] `CONSULT-04-S01` 상담을 삭제한다
- [x] `CONSULT-04-S02` 상담에서 나온 예약이 있으면 CONSULTATION_HAS_BOOKINGS
- [x] `CONSULT-04-S03` 상담이 없으면 CONSULTATION_NOT_FOUND
- [x] `CONSULT-04-S04` 다른 매장 소속이면 CONSULTATION_NOT_FOUND로 가린다

**컨트롤러**: `ConsultationControllerTest`
- [x] `CONSULT-04-C01` 삭제는 모든 role이 허용된다

---

## 9. Membership

### `POST /membership-plans` — OWNER, MANAGER `MBR-01`

**서비스**: `MembershipPlanServiceTest.CreatePlan` (`domain/membership/service/MembershipPlanServiceTest.java`)
- [x] `MBR-01-S01` 금액형 회원권을 정상 생성한다
- [x] `MBR-01-S02` 횟수형 회원권을 정상 생성한다
- [x] `MBR-01-S03` 매장이 없으면 SHOP_NOT_FOUND
- [x] `MBR-01-S04` 횟수형인데 서비스를 안 고르면 INVALID_INPUT
- [x] `MBR-01-S05` 횟수형 서비스가 다른 매장 소속이면 SERVICE_NOT_FOUND
- [x] `MBR-01-S06` 금액형인데 서비스를 같이 고르면 INVALID_INPUT
- [x] `MBR-01-S07` 금액형인데 충전금액이 없으면 INVALID_INPUT
- [x] `MBR-01-S08` 금액형인데 충전횟수를 같이 입력하면 INVALID_INPUT
- [x] `MBR-01-S09` 횟수형인데 충전횟수가 없으면 INVALID_INPUT
- [x] `MBR-01-S10` 횟수형인데 충전금액을 같이 입력하면 INVALID_INPUT

  *(위 4개(S07~S10)는 금액형/횟수형 2갈래 입력 검증의 모든 교차 조합)*

**컨트롤러**: `MembershipPlanControllerTest` (`domain/membership/controller/MembershipPlanControllerTest.java`)
- [x] `MBR-01-C01` 생성은 OWNER/MANAGER만 허용한다
- [x] `MBR-01-C02` 생성은 STAFF를 거부한다
- [x] `MBR-01-C03` 생성시 이름이 비어있으면 400

### `GET /membership-plans` — all `MBR-02`

**서비스**: `MembershipPlanServiceTest.ListPlans`
- [x] `MBR-02-S01` 삭제되지 않은 매장 상품 목록을 반환한다
- [x] `MBR-02-S02` 연결된 서비스가 비활성화되어 있으면 serviceInactive가 true다
- [x] `MBR-02-S03` 금액형 회원권은 서비스가 없어 serviceInactive가 항상 false다

**컨트롤러**: `MembershipPlanControllerTest`
- [x] `MBR-02-C01` 목록조회는 모든 role이 허용된다

### `PATCH /membership-plans/{id}` — OWNER, MANAGER `MBR-03`

**서비스**: `MembershipPlanServiceTest.UpdatePlan`
- [x] `MBR-03-S01` 정상 수정하면 변경된 값으로 응답한다
- [x] `MBR-03-S02` 상품이 없으면 MEMBERSHIP_PLAN_NOT_FOUND
- [x] `MBR-03-S03` 다른 매장 소속 상품이면 MEMBERSHIP_PLAN_NOT_FOUND로 가린다
- [x] `MBR-03-S04` 이미 삭제된 상품이면 MEMBERSHIP_PLAN_NOT_FOUND
- [x] `MBR-03-S05` 연결된 서비스가 비활성화된 상태에서 활성화하려면 MEMBERSHIP_PLAN_SERVICE_INACTIVE
- [x] `MBR-03-S06` 연결된 서비스가 삭제된 상태에서 활성화하려면 MEMBERSHIP_PLAN_SERVICE_INACTIVE
- [x] `MBR-03-S07` 연결된 서비스가 비활성이어도 비활성 상태를 유지하는 수정은 허용된다

**컨트롤러**: `MembershipPlanControllerTest`
- [x] `MBR-03-C01` 수정은 STAFF를 거부한다
- [x] `MBR-03-C02` 수정은 OWNER/MANAGER를 허용한다

### `DELETE /membership-plans/{id}` — OWNER, MANAGER `MBR-04`

**서비스**: `MembershipPlanServiceTest.DeletePlan`
- [x] `MBR-04-S01` 활성 상태면 삭제를 거부한다
- [x] `MBR-04-S02` 비활성 상태면 소프트 삭제된다
- [x] `MBR-04-S03` 다른 매장 소속이면 MEMBERSHIP_PLAN_NOT_FOUND로 가린다

**컨트롤러**: `MembershipPlanControllerTest`
- [x] `MBR-04-C01` 삭제는 STAFF를 거부한다
- [x] `MBR-04-C02` 삭제는 OWNER/MANAGER를 허용한다

### `GET /memberships` — all `MBR-05`

**서비스**: `CustomerMembershipServiceTest.ListAllForShop` (`domain/membership/service/CustomerMembershipServiceTest.java`)
- [x] `MBR-05-S01` 매장 전체 회원권을 구매일 최신순으로 반환한다

**컨트롤러**: `CustomerMembershipControllerTest` (`domain/membership/controller/CustomerMembershipControllerTest.java`)
- [x] `MBR-05-C01` 매장 전체 조회는 모든 role이 허용된다

### `PATCH /memberships/{id}` — OWNER, MANAGER `MBR-06`

**서비스**: `CustomerMembershipServiceTest.Adjust`
- [x] `MBR-06-S01` 유효기간과 잔여값을 같이 조정하면 장부에 남는다
- [x] `MBR-06-S02` remainingValue가 null이면 잔여값은 그대로 두고 장부에 안 남긴다
- [x] `MBR-06-S03` 조정값이 기존과 같으면 델타가 0이라 장부에 안 남긴다 *("잔여값이 실제로 바뀔 때만
  장부에 남긴다"는 조건 분기가 핵심)*
- [x] `MBR-06-S04` 회원권이 없으면 CUSTOMER_MEMBERSHIP_NOT_FOUND
- [x] `MBR-06-S05` 다른 매장 소속 회원권이면 CUSTOMER_MEMBERSHIP_NOT_FOUND로 가린다

**컨트롤러**: `CustomerMembershipControllerTest`
- [x] `MBR-06-C01` 조정은 STAFF를 거부한다
- [x] `MBR-06-C02` 조정은 OWNER/MANAGER를 허용한다

### `POST /memberships/{id}/refund` — OWNER, MANAGER `MBR-07`

**서비스**: `CustomerMembershipServiceTest.Refund` (`domain/membership/service/CustomerMembershipServiceTest.java`)
- [x] `MBR-07-S01` 환불하면 잔여값이 0으로 소멸하고 장부에 남는다
- [x] `MBR-07-S02` 환불 요청 합계가 pricePaid를 넘으면 MEMBERSHIP_REFUND_EXCEEDS_PAID
- [x] `MBR-07-S03` 이미 환불된 회원권이면 MEMBERSHIP_ALREADY_REFUNDED
- [x] `MBR-07-S04` pricePaid가 0 이하면 MEMBERSHIP_NOT_REFUNDABLE
- [x] `MBR-07-S05` 회원권이 없으면 CUSTOMER_MEMBERSHIP_NOT_FOUND
- [x] `MBR-07-S06` 다른 매장 소속이면 CUSTOMER_MEMBERSHIP_NOT_FOUND로 가린다
- [x] `MBR-07-S07` 잔여값이 이미 0이면 델타가 0이라 장부에 안 남긴다

**컨트롤러**: `CustomerMembershipControllerTest`
- [x] `MBR-07-C01` 환불은 STAFF를 거부한다
- [x] `MBR-07-C02` 환불은 OWNER/MANAGER를 허용한다

### `GET /memberships/{id}/refunds` — all `MBR-08`

**서비스**: `CustomerMembershipServiceTest.ListRefunds`
- [x] `MBR-08-S01` 환불 내역을 반환한다
- [x] `MBR-08-S02` 회원권이 없으면 CUSTOMER_MEMBERSHIP_NOT_FOUND
- [x] `MBR-08-S03` 다른 매장 소속이면 CUSTOMER_MEMBERSHIP_NOT_FOUND로 가린다

**컨트롤러**: `CustomerMembershipControllerTest`
- [x] `MBR-08-C01` 환불내역 조회는 모든 role이 허용된다

> 2026-11-01 추가 — `MBR-07`/`MBR-08`은 2026-10-14에 이미 구현돼 있었지만 2026-10-31까지 테스트가
> 아예 없었던 엔드포인트(위 "아직 테스트가 없는 엔드포인트" 참고).

---

## 10. Subscription

### `POST /subscription-plans` — OWNER, MANAGER `SUB-01`

**서비스**: `SubscriptionPlanServiceTest.CreatePlan` (`domain/subscription/service/SubscriptionPlanServiceTest.java`)
- [x] `SUB-01-S01` 금액형 항목을 포함해 정상 생성한다
- [x] `SUB-01-S02` 횟수형 항목을 포함해 정상 생성한다
- [x] `SUB-01-S03` 금액형 항목에 서비스를 지정하면 INVALID_INPUT
- [x] `SUB-01-S04` 금액형 항목에 이름이 없으면 INVALID_INPUT
- [x] `SUB-01-S05` 금액형 항목에 주기당 금액이 없으면 INVALID_INPUT
- [x] `SUB-01-S06` 금액형 항목에 주기당 횟수를 넣으면 INVALID_INPUT
- [x] `SUB-01-S07` 이월 허용인데 한도가 없으면 INVALID_INPUT
- [x] `SUB-01-S08` 이월 비허용인데 한도를 넣으면 INVALID_INPUT
- [x] `SUB-01-S09` 횟수형 항목에 서비스가 없으면 INVALID_INPUT
- [x] `SUB-01-S10` 횟수형 항목에 이름을 넣으면 INVALID_INPUT
- [x] `SUB-01-S11` 횟수형 항목에 주기당 금액을 넣으면 INVALID_INPUT
- [x] `SUB-01-S12` 횟수형 항목에 이월을 설정하면 INVALID_INPUT
- [x] `SUB-01-S13` 횟수형 서비스가 다른 매장 소속이면 SERVICE_NOT_FOUND
- [x] `SUB-01-S14` 매장이 없으면 SHOP_NOT_FOUND

  *(S03~S12는 회원권보다 한 축(이월) 더 복잡한 입력 검증의 모든 교차 조합)*

**컨트롤러**: `SubscriptionPlanControllerTest` (`domain/subscription/controller/SubscriptionPlanControllerTest.java`)
- [x] `SUB-01-C01` 생성은 OWNER/MANAGER만 허용한다
- [x] `SUB-01-C02` 생성은 STAFF를 거부한다
- [x] `SUB-01-C03` 생성시 항목이 비어있으면 400

### `GET /subscription-plans` — all `SUB-02`

**서비스**: `SubscriptionPlanServiceTest.ListPlans`
- [x] `SUB-02-S01` 삭제되지 않은 매장 상품을 항목과 함께 반환한다
- [x] `SUB-02-S02` 구성 항목 중 하나라도 서비스가 비활성화되어 있으면 serviceInactive가 true다
- [x] `SUB-02-S03` 금액형 항목만 있으면 serviceInactive가 항상 false다

**컨트롤러**: `SubscriptionPlanControllerTest`
- [x] `SUB-02-C01` 목록조회는 모든 role이 허용된다

### `PATCH /subscription-plans/{id}` — OWNER, MANAGER `SUB-03`

**서비스**: `SubscriptionPlanServiceTest.UpdatePlan`
- [x] `SUB-03-S01` 정상 수정하면 기존 항목을 지우고 새로 만든다
- [x] `SUB-03-S02` 상품이 없으면 SUBSCRIPTION_PLAN_NOT_FOUND
- [x] `SUB-03-S03` 다른 매장 소속이면 SUBSCRIPTION_PLAN_NOT_FOUND로 가린다
- [x] `SUB-03-S04` 이미 삭제된 상품이면 SUBSCRIPTION_PLAN_NOT_FOUND
- [x] `SUB-03-S05` 구성 항목에 비활성 서비스가 있는 상태에서 활성화하려면 SUBSCRIPTION_PLAN_SERVICE_INACTIVE
- [x] `SUB-03-S06` 구성 항목에 삭제된 서비스가 있는 상태에서 활성화하려면 SUBSCRIPTION_PLAN_SERVICE_INACTIVE
- [x] `SUB-03-S07` 구성 항목에 비활성 서비스가 있어도 비활성 상태를 유지하는 수정은 허용된다

**컨트롤러**: `SubscriptionPlanControllerTest`
- [x] `SUB-03-C01` 수정은 STAFF를 거부한다
- [x] `SUB-03-C02` 수정은 OWNER/MANAGER를 허용한다

### `DELETE /subscription-plans/{id}` — OWNER, MANAGER `SUB-04`

**서비스**: `SubscriptionPlanServiceTest.DeletePlan`
- [x] `SUB-04-S01` 활성 상태면 삭제를 거부한다
- [x] `SUB-04-S02` 비활성 상태면 소프트 삭제된다
- [x] `SUB-04-S03` 다른 매장 소속이면 SUBSCRIPTION_PLAN_NOT_FOUND로 가린다

**컨트롤러**: `SubscriptionPlanControllerTest`
- [x] `SUB-04-C01` 삭제는 STAFF를 거부한다
- [x] `SUB-04-C02` 삭제는 OWNER/MANAGER를 허용한다

### `GET /subscriptions` — all `SUB-05`

**서비스**: `CustomerSubscriptionServiceTest.ListAllForShop` (`domain/subscription/service/CustomerSubscriptionServiceTest.java`)
- [x] `SUB-05-S01` 매장 전체 구독을 항목 단위로 평탄화해서 반환한다

**컨트롤러**: `CustomerSubscriptionControllerTest` (`domain/subscription/controller/CustomerSubscriptionControllerTest.java`)
- [x] `SUB-05-C01` 매장 전체 조회는 모든 role이 허용된다

### `PATCH /subscriptions/{id}` — OWNER, MANAGER `SUB-06`

**서비스**: `CustomerSubscriptionServiceTest.UpdateExpiry`
- [x] `SUB-06-S01` 유효기간을 정상 조정한다
- [x] `SUB-06-S02` 구독이 없으면 CUSTOMER_SUBSCRIPTION_NOT_FOUND
- [x] `SUB-06-S03` 다른 매장 소속이면 CUSTOMER_SUBSCRIPTION_NOT_FOUND로 가린다

**컨트롤러**: `CustomerSubscriptionControllerTest`
- [x] `SUB-06-C01` 유효기간 조정은 STAFF를 거부한다
- [x] `SUB-06-C02` 유효기간 조정은 OWNER/MANAGER를 허용한다
- [x] `SUB-06-C03` 유효기간이 비어있으면 400

### `PATCH /subscriptions/items/{id}` — OWNER, MANAGER `SUB-07`

**서비스**: `CustomerSubscriptionServiceTest.AdjustItemRemaining`
- [x] `SUB-07-S01` 남은 값을 직접 조정하면 장부에 남는다
- [x] `SUB-07-S02` 조정값이 기존과 같으면 델타가 0이라 장부에 안 남긴다
- [x] `SUB-07-S03` 항목이 없으면 CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND
- [x] `SUB-07-S04` 다른 매장 소속 항목이면 CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND로 가린다

**컨트롤러**: `CustomerSubscriptionControllerTest`
- [x] `SUB-07-C01` 항목 조정은 STAFF를 거부한다
- [x] `SUB-07-C02` 항목 조정은 OWNER/MANAGER를 허용한다

### `POST /subscriptions/{id}/refund` — OWNER, MANAGER `SUB-08`

**서비스**: `CustomerSubscriptionServiceTest.Refund` (`domain/subscription/service/CustomerSubscriptionServiceTest.java`)
- [x] `SUB-08-S01` 환불하면 모든 항목의 잔여값이 0으로 소멸하고 장부에 남는다 *(항목 2개로 "전체
  순회" 동작까지 확인 — red-green 검증 완료)*
- [x] `SUB-08-S02` 환불 요청 합계가 pricePaid를 넘으면 SUBSCRIPTION_REFUND_EXCEEDS_PAID
- [x] `SUB-08-S03` 이미 환불된 구독이면 SUBSCRIPTION_ALREADY_REFUNDED
- [x] `SUB-08-S04` pricePaid가 0 이하면 SUBSCRIPTION_NOT_REFUNDABLE
- [x] `SUB-08-S05` 구독이 없으면 CUSTOMER_SUBSCRIPTION_NOT_FOUND
- [x] `SUB-08-S06` 다른 매장 소속이면 CUSTOMER_SUBSCRIPTION_NOT_FOUND로 가린다
- [x] `SUB-08-S07` 항목의 잔여값이 이미 0이면 그 항목은 장부에 안 남긴다

**컨트롤러**: `CustomerSubscriptionControllerTest`
- [x] `SUB-08-C01` 환불은 STAFF를 거부한다
- [x] `SUB-08-C02` 환불은 OWNER/MANAGER를 허용한다

### `GET /subscriptions/{id}/refunds` — all `SUB-09`

**서비스**: `CustomerSubscriptionServiceTest.ListRefunds`
- [x] `SUB-09-S01` 환불 내역을 반환한다
- [x] `SUB-09-S02` 구독이 없으면 CUSTOMER_SUBSCRIPTION_NOT_FOUND
- [x] `SUB-09-S03` 다른 매장 소속이면 CUSTOMER_SUBSCRIPTION_NOT_FOUND로 가린다

**컨트롤러**: `CustomerSubscriptionControllerTest`
- [x] `SUB-09-C01` 환불내역 조회는 모든 role이 허용된다

> 2026-11-01 추가 — `SUB-08`/`SUB-09`도 `MBR-07`/`MBR-08`과 같은 날(2026-10-14) 구현됐지만
> 테스트가 없던 엔드포인트. `SUB-08-S01`(여러 항목 전체 순회)은 red-green 검증 완료(실제 코드의
> 항목 순회 로직을 잠깐 1개로 제한해서 이 테스트가 정확히 실패하는 것 확인 후 원복).

---

## 12. Admin (관리자)

> 2026-11-22 신규 — SUPER_ADMIN 전용 콘솔. 20개 엔드포인트 전부 처음부터 서비스+컨트롤러
> 테스트를 같이 작성했습니다. 아래 체크박스는 전부 미검증(`- [ ]`) — 사용자가 아직 직접 리뷰
> 안 함. 이 작업 중 기존 10개 컨트롤러 테스트 파일의 `@EnumSource(Role.class)`가 2026-10-24
> `Role.SUPER_ADMIN` 추가 이후 한 번도 전체 스위트를 안 돌려본 탓에 생긴 잠재 실패 40건을
> 발견해서 같이 고쳤습니다(해당 파일들의 `@EnumSource(Role.class)` → `@EnumSource(value =
> Role.class, names = {"OWNER", "MANAGER", "STAFF"})`로 교정 — 이번 작업이 만든 회귀가 아니라
> 기존 갭이었음).

### `POST /admin/auth/login` — public `ADM-AUTH-01`

**서비스**: `AdminAuthServiceTest` (`domain/admin/service/AdminAuthServiceTest.java`)
- [ ] `ADM-AUTH-01-S01` 비밀번호와 TOTP가 모두 맞으면 SUPER_ADMIN 토큰을 발급한다
- [ ] `ADM-AUTH-01-S02` SUPER_ADMIN이 아니면 비밀번호가 맞아도 LOGIN_FAILED *(`.filter(u -> u.getRole()
  == SUPER_ADMIN)`이 비밀번호 검증보다 먼저 걸러내는지 — `passwordEncoder.matches`가 전혀 안
  불리는지까지 확인)*
- [ ] `ADM-AUTH-01-S03` 비밀번호가 틀리면 LOGIN_FAILED
- [ ] `ADM-AUTH-01-S04` 비밀번호는 맞는데 TOTP가 틀리면 LOGIN_FAILED
- [ ] `ADM-AUTH-01-S05` 존재하지 않는 이메일이면 LOGIN_FAILED

**컨트롤러**: `AdminAuthControllerTest` (`domain/admin/controller/AdminAuthControllerTest.java`)
- [ ] `ADM-AUTH-C01` 로그인이 성공하면 200과 토큰을 돌려준다
- [ ] `ADM-AUTH-C02` TOTP코드가 비어있으면 400

### `GET /settings/maintenance` — public `ADM-SET-01`

**서비스**: `AdminSettingsServiceTest` (`domain/admin/service/AdminSettingsServiceTest.java`)
- [ ] `ADM-SET-01-S01` 저장된 값을 그대로 파싱해서 돌려준다
- [ ] `ADM-SET-01-S02` 깨진 JSON이면 기본값(비활성)으로 안전하게 떨어진다
- [ ] `ADM-SET-01-S03` 설정행 자체가 없으면 INTERNAL_ERROR

**컨트롤러**: `AdminSettingsControllerTest` (`domain/admin/controller/AdminSettingsControllerTest.java`)
- [ ] `ADM-SET-C01` 점검상태 조회는 인증 없이도 허용한다
- [ ] `ADM-SET-C02` 점검상태 변경은 SUPER_ADMIN이 아니면 거부한다

### `PUT /admin/settings/maintenance` — `SUPER_ADMIN` `ADM-SET-02`

**서비스**: `AdminSettingsServiceTest`
- [ ] `ADM-SET-02-S01` 켜고 안내문구를 같이 저장한다

**컨트롤러**: `AdminSettingsControllerTest`
- [ ] `ADM-SET-C03` 점검상태 변경은 SUPER_ADMIN이면 허용한다

### `GET /changelog` — all `CHLG-01`

**서비스**: `ChangelogServiceTest.ListEntries` (`domain/admin/service/ChangelogServiceTest.java`)
- [ ] `CHLG-01-S01` 긴급/공지/업데이트 순서로 정렬하고 같은 유형은 게시일 최신순이다

**컨트롤러**: `ChangelogControllerTest` (`domain/admin/controller/ChangelogControllerTest.java`)
- [ ] `CHLG-C01` 목록조회는 SUPER_ADMIN을 포함한 모든 role이 허용된다

### `POST /admin/changelog` — `SUPER_ADMIN` `CHLG-02`

**서비스**: `ChangelogServiceTest.Create`
- [ ] `CHLG-02-S01` UPDATE 타입은 버전이 없으면 INVALID_INPUT
- [ ] `CHLG-02-S02` NOTICE 타입은 버전을 보내도 항상 null로 저장한다

**컨트롤러**: `ChangelogControllerTest`
- [ ] `CHLG-C02` 생성은 SUPER_ADMIN이 아니면 거부한다
- [ ] `CHLG-C03` 생성은 SUPER_ADMIN이면 201

### `PUT /admin/changelog/{id}` — `SUPER_ADMIN` `CHLG-03`

**서비스**: `ChangelogServiceTest.Update`
- [ ] `CHLG-03-S01` 본문에서 빠진 이미지만 S3에서 지운다 *(`ArgumentCaptor<DeleteObjectRequest>`로
  지워진 키가 정확히 빠진 이미지 하나뿐인지 확인 — 남은/새 이미지는 안 지워짐)*
- [ ] `CHLG-03-S02` 존재하지 않으면 CHANGELOG_ENTRY_NOT_FOUND

**컨트롤러**: `ChangelogControllerTest`
- [ ] `CHLG-C07` 수정은 SUPER_ADMIN이면 200

### `DELETE /admin/changelog/{id}` — `SUPER_ADMIN` `CHLG-04`

**서비스**: `ChangelogServiceTest.Delete`
- [ ] `CHLG-04-S01` 본문에 있던 이미지를 전부 S3에서 지우고 삭제한다

**컨트롤러**: `ChangelogControllerTest`
- [ ] `CHLG-C04` 삭제는 STAFF를 거부한다

### `POST /changelog/seen` — all `CHLG-05`

**서비스**: `ChangelogServiceTest.MarkSeen`
- [ ] `CHLG-05-S01` actorUserId가 null이면 조용히 끝난다 *(STAFF 세션은 userId 클레임이 없어서
  호출해도 예외 없이 무시)*
- [ ] `CHLG-05-S02` 있으면 본인의 마지막 확인 시각을 갱신한다

**컨트롤러**: `ChangelogControllerTest`
- [ ] `CHLG-C08` 읽음처리는 SUPER_ADMIN을 포함한 모든 role이 허용된다

### `POST /admin/changelog/images` (multipart) — `SUPER_ADMIN` `CHLG-06`

**서비스**: `ChangelogServiceTest.UploadImage`
- [ ] `CHLG-06-S01` 허용된 타입이 아니면 INVALID_INPUT
- [ ] `CHLG-06-S02` png면 업로드하고 확장자를 그대로 붙인 파일명을 돌려준다

**컨트롤러**: `ChangelogControllerTest`
- [ ] `CHLG-C05` 이미지 업로드는 SUPER_ADMIN이면 201과 파일명을 돌려준다

### `GET /changelog/images/{filename}` — public `CHLG-07`

**서비스**: `ChangelogServiceTest.PresignImageUrl`
- [ ] `CHLG-07-S01` 파일명 형식이 아니면 PHOTO_NOT_FOUND *(경로 조작 시도 방어)*
- [ ] `CHLG-07-S02` 올바른 형식이면 changelog-images prefix로 presign한다

**컨트롤러**: `ChangelogControllerTest`
- [ ] `CHLG-C06` 이미지 리다이렉트는 인증 없이 302로 응답한다

### `GET /tutorials` — all `TUT-01`

**서비스**: `TutorialServiceTest.FindByRoutePath` (`domain/admin/service/TutorialServiceTest.java`)
- [ ] `TUT-01-S01` 저장된 스텝 JSON을 파싱해서 돌려준다
- [ ] `TUT-01-S02` 등록된 경로가 없으면 빈 Optional
- [ ] `TUT-01-S03` 깨진 JSON이 저장돼 있어도 예외없이 빈 스텝으로 처리한다 *(레거시/오염 데이터
  방어 — 실제 `ObjectMapper`로 진짜 JSON 왕복 검증, 모킹 안 함)*

**컨트롤러**: `TutorialControllerTest` (`domain/admin/controller/TutorialControllerTest.java`)
- [ ] `TUT-C01` 경로조회는 SUPER_ADMIN을 포함한 모든 role이 허용된다
- [ ] `TUT-C02` 등록된 투어가 없으면 204

### `PUT /admin/tutorials` — `SUPER_ADMIN` `TUT-02`

**서비스**: `TutorialServiceTest.Upsert`
- [ ] `TUT-02-S01` 새 경로면 생성하고 스텝을 JSON으로 직렬화해서 저장한다
- [ ] `TUT-02-S02` 이미 있는 경로면 기존 튜토리얼을 그대로 수정한다

**컨트롤러**: `TutorialControllerTest`
- [ ] `TUT-C04` 저장은 SUPER_ADMIN이면 허용한다
- [ ] `TUT-C05` 저장시 스텝이 비어있으면 400

### `DELETE /admin/tutorials/{id}` — `SUPER_ADMIN` `TUT-03`

**서비스**: `TutorialServiceTest.Delete`
- [ ] `TUT-03-S01` 존재하는 튜토리얼을 삭제한다
- [ ] `TUT-03-S02` 존재하지 않으면 TUTORIAL_NOT_FOUND

**컨트롤러**: `TutorialControllerTest`
- [ ] `TUT-C06` 삭제는 MANAGER를 거부한다

### `GET /admin/tutorials` — `SUPER_ADMIN` `TUT-04`

**컨트롤러**: `TutorialControllerTest`
- [ ] `TUT-C03` 관리자목록조회는 SUPER_ADMIN이 아니면 거부한다
- [ ] `TUT-C07` 관리자목록조회는 SUPER_ADMIN이면 200

> 목록조회(`list()`)는 별도 서비스 레벨 시나리오 코드 없이 컨트롤러 테스트만 둠 — 조회 전용
> 단순 위임이라 서비스 쪽에서 따로 검증할 분기가 없음.

**컨트롤러**: `TutorialControllerTest`
- [ ] `TUT-C06` 삭제는 MANAGER를 거부한다

### `GET /admin/shops` — `SUPER_ADMIN` `ADM-SHOP-01`

**서비스**: `AdminShopServiceTest.ListShops` (`domain/admin/service/AdminShopServiceTest.java`)
- [ ] `ADM-SHOP-01-S01` 검색결과를 페이지 응답으로 변환하고 필터를 그대로 넘긴다
- [ ] `ADM-SHOP-01-S02` 사업자등록증 키가 없으면 presign을 호출하지 않는다

**컨트롤러**: `AdminShopControllerTest` (`domain/admin/controller/AdminShopControllerTest.java`)
- [ ] `ADM-SHOP-C01` 목록조회는 SUPER_ADMIN이 아니면 거부한다
- [ ] `ADM-SHOP-C02` 목록조회는 SUPER_ADMIN이면 허용한다

### `PATCH /admin/shops/{id}` — `SUPER_ADMIN` `ADM-SHOP-02`

**서비스**: `AdminShopServiceTest.UpdateShop`
- [ ] `ADM-SHOP-02-S01` 매장명/활성상태/사업자정보를 한번에 수정한다
- [ ] `ADM-SHOP-02-S02` 존재하지 않는 매장이면 SHOP_NOT_FOUND
- [ ] `ADM-SHOP-02-S03` 플랜 배정을 ShopPlanAssignmentService에 위임한다 *(2026-11-24 신규 —
  "매장 관리"와 "구독 관리"(`ADM-SUB-03`)가 플랜 변경 캐스케이드를 완전히 공유하는지 확인하는
  핵심 테스트. 상세 분배 로직은 `ShopPlanAssignmentServiceTest`(`PLAN-ASSIGN-S01`~`S07`)로 분리)*
- [ ] `ADM-SHOP-02-S04` ShopPlanAssignmentService가 던진 예외를 그대로 전파한다

**컨트롤러**: `AdminShopControllerTest`
- [ ] `ADM-SHOP-C03` 수정은 SUPER_ADMIN이면 허용한다
- [ ] `ADM-SHOP-C04` 수정시 매장명이 비어있으면 400

### `GET /admin/shops/{id}/staff` — `SUPER_ADMIN` `ADM-SHOP-03`

**서비스**: `AdminShopServiceTest.ListStaff`
- [ ] `ADM-SHOP-03-S01` 존재하지 않는 매장이면 SHOP_NOT_FOUND
- [ ] `ADM-SHOP-03-S02` 역할순으로 정렬하고 같은 역할은 이름순이다 *(Owner > Manager > Staff)*

**컨트롤러**: `AdminShopControllerTest`
- [ ] `ADM-SHOP-C05` 직원목록조회는 MANAGER를 거부한다
- [ ] `ADM-SHOP-C06` 직원목록조회는 SUPER_ADMIN이면 허용한다

### `GET /admin/users` — `SUPER_ADMIN` `ADM-USER-01`

**서비스**: `AdminUserServiceTest.ListUsers` (`domain/admin/service/AdminUserServiceTest.java`)
- [ ] `ADM-USER-01-S01` 소유한 매장이 있으면 shopsInfo에 매장명을 담는다
- [ ] `ADM-USER-01-S02` 소유한 매장이 없으면 shopsInfo가 null이다

**컨트롤러**: `AdminUserControllerTest` (`domain/admin/controller/AdminUserControllerTest.java`)
- [ ] `ADM-USER-C01` 목록조회는 SUPER_ADMIN이 아니면 거부한다
- [ ] `ADM-USER-C02` 목록조회는 SUPER_ADMIN이면 허용한다

### `PATCH /admin/users/{id}/role` — `SUPER_ADMIN` `ADM-USER-02`

**서비스**: `AdminUserServiceTest.UpdateRole`
- [ ] `ADM-USER-02-S01` OWNER와 SUPER_ADMIN 사이는 역할을 바꿀 수 있다
- [ ] `ADM-USER-02-S02` MANAGER나 STAFF로는 바꿀 수 없다 *(`User.role`엔 존재할 수 없는 값 —
  프론트의 예전 선택지가 실수로 보냈을 경우를 대비한 방어)*
- [ ] `ADM-USER-02-S03` 본인 계정의 역할은 바꿀 수 없다 *(자기잠금 방지)*
- [ ] `ADM-USER-02-S04` 존재하지 않는 사용자면 USER_NOT_FOUND

**컨트롤러**: `AdminUserControllerTest`
- [ ] `ADM-USER-C03` 역할변경은 principal의 userId를 액터로 넘긴다 *(자기잠금 가드가 서비스에서
  동작하려면 필수)*
- [ ] `ADM-USER-C04` 역할변경은 역할이 비어있으면 400

### `PATCH /admin/users/{id}/status` — `SUPER_ADMIN` `ADM-USER-03`

**서비스**: `AdminUserServiceTest.UpdateStatus`
- [ ] `ADM-USER-03-S01` 다른 사용자는 비활성화할 수 있다
- [ ] `ADM-USER-03-S02` 본인 계정은 비활성화할 수 없다 *(자기잠금 방지)*

**컨트롤러**: `AdminUserControllerTest`
- [ ] `ADM-USER-C05` 상태변경은 principal의 userId를 액터로 넘긴다
- [ ] `ADM-USER-C06` 상태변경은 STAFF를 거부한다

---

## 12-1. Plan (플랜 관리)

> **2026-11-24 신규.** SUPER_ADMIN 전용 SaaS 요금제 CRUD + 구독 매장 조회.

### `GET /admin/plans` — `SUPER_ADMIN` `PLAN-01`

**서비스**: `AdminPlanServiceTest.ListPlans` (`domain/plan/service/AdminPlanServiceTest.java`)
- [ ] `PLAN-01-S01` 검색결과를 페이지 응답으로 변환하고 필터를 그대로 넘긴다

**컨트롤러**: `AdminPlanControllerTest` (`domain/plan/controller/AdminPlanControllerTest.java`)
- [ ] `PLAN-C01` 목록조회는 STAFF를 거부한다
- [ ] `PLAN-C02` 목록조회는 SUPER_ADMIN이면 허용한다

### `POST /admin/plans` — `SUPER_ADMIN` `PLAN-02`

**서비스**: `AdminPlanServiceTest.CreatePlan`
- [ ] `PLAN-02-S01` 요청받은 필드 그대로 플랜을 생성한다
- [ ] `PLAN-02-S02` maxStaff와 maxPhotoPerSession은 null이면 무제한 의미로 그대로 저장한다
- [ ] `PLAN-02-S03` isDefault가 true면 기존 기본 플랜을 해제하고 새로 지정한다

**컨트롤러**: `AdminPlanControllerTest`
- [ ] `PLAN-C03` 생성은 SUPER_ADMIN이면 201
- [ ] `PLAN-C04` 생성시 이름이 비어있으면 400

### `PATCH /admin/plans/{id}` — `SUPER_ADMIN` `PLAN-03`

**서비스**: `AdminPlanServiceTest.UpdatePlan`
- [ ] `PLAN-03-S01` 존재하는 플랜을 요청받은 필드로 덮어쓴다
- [ ] `PLAN-03-S02` 존재하지 않으면 PLAN_NOT_FOUND
- [ ] `PLAN-03-S03` isDefault를 true로 바꾸면 다른 기존 기본 플랜을 해제한다
- [ ] `PLAN-03-S04` 이미 자기 자신이 기본이면 그대로 유지한다 *(불필요한 해제/재지정 쓰기 방지)*

**컨트롤러**: `AdminPlanControllerTest`
- [ ] `PLAN-C05` 수정은 SUPER_ADMIN이면 허용한다

### `DELETE /admin/plans/{id}` — `SUPER_ADMIN` `PLAN-04`

**서비스**: `AdminPlanServiceTest.DeletePlan`
- [ ] `PLAN-04-S01` 존재하는 플랜을 삭제한다
- [ ] `PLAN-04-S02` 존재하지 않으면 PLAN_NOT_FOUND

**컨트롤러**: `AdminPlanControllerTest`
- [ ] `PLAN-C06` 삭제는 STAFF를 거부한다
- [ ] `PLAN-C07` 삭제는 SUPER_ADMIN이면 204

### `GET /admin/plans/{id}/shops` — `SUPER_ADMIN` `PLAN-05`

**서비스**: `AdminPlanServiceTest.ListSubscribingShops`
- [ ] `PLAN-05-S01` 존재하지 않는 플랜이면 PLAN_NOT_FOUND
- [ ] `PLAN-05-S02` 이 플랜을 구독중인 매장목록을 Shop 기준으로 반환한다 *(User가 아니라 Shop
  기준 — 2026-11-23 설계 확정)*

**컨트롤러**: `AdminPlanControllerTest`
- [ ] `PLAN-C08` 구독매장조회는 SUPER_ADMIN이면 허용한다
- [ ] `PLAN-C09` 구독매장조회는 MANAGER를 거부한다

### (공용 로직) `ShopPlanAssignmentService.assign()` `PLAN-ASSIGN`

> 독립된 엔드포인트가 아니라 "매장 관리"(`ADM-SHOP-02-S03`)와 "구독 관리"(`ADM-SUB-03-S01`)가
> 공유하는 내부 컴포넌트. 상세 캐스케이드 로직은 여기 한 곳에서만 검증.

**서비스**: `ShopPlanAssignmentServiceTest` (`domain/plan/service/ShopPlanAssignmentServiceTest.java`)
- [ ] `PLAN-ASSIGN-S01` planId가 있으면 플랜을 배정한다
- [ ] `PLAN-ASSIGN-S02` planId가 null이면 플랜을 해제한다
- [ ] `PLAN-ASSIGN-S03` 존재하지 않는 플랜이면 PLAN_NOT_FOUND
- [ ] `PLAN-ASSIGN-S04` 같은 플랜이면 아무것도 안 한다 *(불필요한 조회/알림 방지)*
- [ ] `PLAN-ASSIGN-S05` 다운그레이드로 정원을 넘으면 직원 전원을 비활성화하고 알림을 남긴다
- [ ] `PLAN-ASSIGN-S06` 새 정원 이내면 직원을 건드리지 않는다
- [ ] `PLAN-ASSIGN-S07` 새 플랜의 정원이 무제한이면 직원을 건드리지 않는다

> 컨트롤러 테스트는 없음(독립 엔드포인트가 아니므로 범위 밖) — `ADM-SHOP-02`/`ADM-SUB-03`의
> 컨트롤러 테스트가 이 로직의 호출 경로를 커버함.

---

## 12-2. Subscription (구독 관리)

> **2026-11-24 신규.** SUPER_ADMIN 전용. 매장당 구독 행 정확히 1개, 상태/결제주기/기간
> 메타데이터 관리 + 변경 이력. 플랜 배정 자체는 `PLAN-ASSIGN`에 위임.

### `GET /admin/subscriptions` — `SUPER_ADMIN` `ADM-SUB-01`

**서비스**: `AdminSubscriptionServiceTest.List` (`domain/billing/service/AdminSubscriptionServiceTest.java`)
- [ ] `ADM-SUB-01-S01` 검색결과를 페이지 응답으로 변환한다
- [ ] `ADM-SUB-01-S02` status가 없으면 필터없이 조회한다
- [ ] `ADM-SUB-01-S03` status값이 잘못되면 INVALID_INPUT *(2026-11-24 추가 — "테스트코드 더
  추가할 케이스있는지" 리뷰 중 발견: `SubscriptionStatus.valueOf()`를 try/catch 없이 호출하던
  갭을 고치면서 같이 추가. `list()`/`update()` 둘 다 같은 `toStatus()` 헬퍼를 거침)*

**컨트롤러**: `AdminSubscriptionControllerTest` (`domain/billing/controller/AdminSubscriptionControllerTest.java`)
- [ ] `ADM-SUB-C01` 목록조회는 STAFF를 거부한다
- [ ] `ADM-SUB-C02` 목록조회는 SUPER_ADMIN이면 허용한다

### `GET /admin/subscriptions/{id}/histories` — `SUPER_ADMIN` `ADM-SUB-02`

**서비스**: `AdminSubscriptionServiceTest.ListHistories`
- [ ] `ADM-SUB-02-S01` 이력을 최신순으로 반환한다
- [ ] `ADM-SUB-02-S02` 구독이 없으면 SHOP_SUBSCRIPTION_NOT_FOUND

**컨트롤러**: `AdminSubscriptionControllerTest`
- [ ] `ADM-SUB-C03` 이력조회는 SUPER_ADMIN이면 허용한다
- [ ] `ADM-SUB-C04` 이력조회는 MANAGER를 거부한다

### `PATCH /admin/subscriptions/{id}` — `SUPER_ADMIN` `ADM-SUB-03`

**서비스**: `AdminSubscriptionServiceTest.Update`
- [ ] `ADM-SUB-03-S01` 플랜 배정을 ShopPlanAssignmentService에 위임한다
- [ ] `ADM-SUB-03-S02` 상태와 기간을 갱신한다
- [ ] `ADM-SUB-03-S03` 상태가 바뀌면 이력을 남긴다
- [ ] `ADM-SUB-03-S04` 플랜이 바뀌면 이력에 이름 스냅샷을 남긴다
- [ ] `ADM-SUB-03-S05` 아무것도 안 바뀌면 이력을 안 남긴다 *("저장"만 누른 경우까지 이력에 쌓이지
  않게 함)*
- [ ] `ADM-SUB-03-S06` 구독이 없으면 SHOP_SUBSCRIPTION_NOT_FOUND
- [ ] `ADM-SUB-03-S07` status값이 잘못되면 플랜 배정도 건드리지 않고 INVALID_INPUT *(2026-11-24
  추가 — status를 플랜 배정 전에 먼저 검증하도록 순서를 바꾼 것까지 같이 확인: 플랜은 그대로고
  `shopPlanAssignmentService`가 전혀 호출 안 됐는지 `verify(never())`로 고정)*

**컨트롤러**: `AdminSubscriptionControllerTest`
- [ ] `ADM-SUB-C05` 수정은 SUPER_ADMIN이면 허용한다
- [ ] `ADM-SUB-C06` 수정시 상태가 비어있으면 400
- [ ] `ADM-SUB-C07` 수정은 STAFF를 거부한다

---

## 아직 테스트가 없는 엔드포인트 (10개)

`auth/logout`(`AUTH-05`), `users/me`의 아바타 관련 3개(`USER-04`~`USER-06`, S3 연동 — `USER-01`~
`USER-03`은 2026-11-02에 테스트 추가됨, 위 1-1장 참고), `shop/settings`의 나머지 4개
(`SHOP-02`~`SHOP-05`, `SHOP-01`은 2026-11-24에 테스트 추가됨, 위 2장 참고),
`dashboard`(`DASH-01`, `DASH-02`). 전부 단순 CRUD/조회(또는 S3 업로드) 위주라 상대적으로
리스크가 낮다고 판단해 범위 밖으로 남겨뒀습니다(2026-10-20 판단, `docs/api-spec.md` 14장 참고) —
단, `auth/signup`(`AUTH-01`)과 `auth/check-email`(`AUTH-02`)은 겉보기엔 CRUD 같았지만 실제로는
이메일 중복 체크·슬러그 재시도 루프(`AUTH-01`) / `signup()`과 기준이 어긋나면 프론트를 막아버리는
숨은 연결(`AUTH-02`) 같은 로직이 있어서 2026-10-24에 재분류해서 테스트를 추가했습니다(위 1장
참고) — "단순해 보인다"는 판단도 항상 맞는 건 아니라는 교훈. ID는 api-spec.md와 sequence.md에
이미 부여돼 있어서, 나중에 테스트를 추가하면 바로 이어서 쓰면 됩니다.

~~`memberships/{id}/refund(s)`(`MBR-07`, `MBR-08`), `subscriptions/{id}/refund(s)`(`SUB-08`,
`SUB-09`)~~ → **2026-11-01 해결**: 테스트 작성 완료(위 9장/10장 참고).
