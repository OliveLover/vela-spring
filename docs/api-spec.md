# Vela Backend API 명세 (Spring 재구성판)

- **Base URL**: `/api/v1`
- **인증**: `Authorization: Bearer {access_token}`
- **직렬화**: snake_case (`spring.jackson.property-naming-strategy=SNAKE_CASE`)
- **날짜**: `LocalDate` → `2026-05-27`, `LocalDateTime`/`OffsetDateTime` → `2026-05-27T10:00:00+09:00`

> 이 문서는 원래 Go/Gin 기준으로 설계했던 걸 Spring으로 재구성하면서 정리한 버전입니다.
> 혼자 개발하기엔 범위가 너무 커서, 실제 구현하면서 몇 군데는 더 단순하게 바꿨습니다 (아래 각주 참고).
> 구현 상태는 각 섹션 제목 옆에 `[구현됨]` / `[미구현]`으로 표시했습니다.

---

## 0. 공통 규약

### 응답 포맷

성공:
```json
{
  "success": true,
  "data": { }
}
```

실패:
```json
{
  "success": false,
  "error": {
    "code": "BOOKING_TIME_CONFLICT",
    "message": "김매니저 담당자는 10:00~11:00에 이미 다른 예약이 있어요."
  }
}
```
> **변경**: 일부 에러(현재는 `BOOKING_TIME_CONFLICT`)는 고정 문구 대신 상황에 맞는 메시지를 그 자리에서
> 만들어 내려줍니다 (`BusinessException(ErrorCode, String message)` 오버로드). `code`는 그대로
> 분기 처리용으로 쓰고, `message`는 사용자에게 그대로 보여주는 용도로 씁니다.

### shop_id 처리

프론트가 `?shop_id=` 를 붙여 보내지만, **서버는 JWT의 `shopId`를 신뢰 소스로 사용**한다.
쿼리로 넘어온 값이 토큰과 다르면 `403 FORBIDDEN_SHOP_ACCESS`.
→ 멀티테넌시 격리 지점. 모든 조회/수정 서비스 메서드에서 검증.

### 페이지네이션

> **변경**: 실제 구현에서는 어느 목록 API도 페이지네이션을 하지 않습니다 (`GET /customers`,
> `GET /services`, `GET /staff`, `GET /staff/bookable`, `GET /bookings` 전부 배열을 그대로 반환).
> 1인/소규모 매장 운영 데이터 규모에선 필요 없다고 판단해 아래 원 설계는 보류 상태입니다.
> **나중에 데이터가 많아지면 다시 검토** (2026-09-27 기준 보류 결정).

목록 API는 `?page=0&size=20` 지원 (기본 `size=20`). *(미구현 — 현재는 전체 목록 반환)*

```json
{
  "content": [ ],
  "page": 0,
  "size": 20,
  "total_elements": 137,
  "total_pages": 7
}
```

### 에러 코드

| HTTP | code | 설명 |
|---|---|---|
| 400 | `INVALID_INPUT` | 검증 실패 (`@Valid`, `@Validated`) |
| 400 | `OVERPAYMENT` | 미수금을 초과하는 결제 금액 *(Revenue 미구현이라 아직 안 씀)* |
| 401 | `LOGIN_FAILED` | 이메일 또는 비밀번호 불일치 (구분 안 함) |
| 401 | `INVALID_TOKEN` | 토큰 없음/변조 |
| 401 | `EXPIRED_TOKEN` | Access 만료 → 재발급 필요 |
| 401 | `REFRESH_TOKEN_REUSED` | 이미 로테이션되어 폐기된 refresh_token 재사용 → 탈취 의심, 해당 유저 세션 전체 무효화 |
| 403 | `ACCESS_DENIED` | 역할 권한 부족 |
| 403 | `FORBIDDEN_SHOP_ACCESS` | 타 매장 리소스 접근 *(정의만 되어있고 아직 던지는 곳 없음)* |
| 404 | `USER_NOT_FOUND` / `SHOP_NOT_FOUND` / `STAFF_NOT_FOUND` / `SERVICE_NOT_FOUND` / `CUSTOMER_NOT_FOUND` / `BOOKING_NOT_FOUND` | |
| 409 | `EMAIL_DUPLICATED` | 이메일 중복 |
| 409 | `SLUG_DUPLICATED` | 매장 slug 중복 (현재는 서버가 자동 생성하는 값이라 실질적으로 발생 안 함) |
| 409 | `CUSTOMER_PHONE_DUPLICATED` | 같은 매장 내 고객 전화번호 중복 |
| 409 | `BOOKING_TIME_CONFLICT` | 담당자 시간대 겹침 (동적 메시지 — 담당자명 + 겹치는 시간대 포함) |
| 409 | `INVALID_STATUS_TRANSITION` | 허용되지 않은 상태 전이 *(상태 전이 API 미구현이라 아직 안 씀)* |
| 409 | `SERVICE_STILL_ACTIVE` | 활성 상태인 서비스는 삭제 불가 (비활성화 먼저 필요) |
| 409 | `STAFF_STILL_ACTIVE` | 활성 상태인 직원은 삭제 불가 (비활성화 먼저 필요) |
| 422 | `CUSTOMER_BLACKLISTED` | 블랙리스트 고객 예약 *(예약 생성 시 블랙리스트 체크 아직 안 함)* |
| 500 | `INTERNAL_ERROR` | 서버 오류 |

### 나중에 할 일 (2026-09-27 기준, 지금은 보류)

- **목록 API 페이지네이션**: `GET /customers`/`/services`/`/staff`/`/staff/bookable`/`/bookings`
  전부 shop 전체 목록을 한 번에 반환하고, 검색/필터/페이지 나누기는 프론트에서 처리 중.
  지금 데이터 규모(1인/소규모 매장)에선 문제없지만, 데이터 많아지면(수백~수천 건) 매번
  전체를 다 받아오는 게 느려질 수 있어서 그때 백엔드 페이지네이션으로 옮길 예정.
- **예약 타임라인 동시 표시 인원 한계** (2026-09-29 재확인): 프론트 `BookingsPage`의 하루 타임라인은
  한 시간대에 겹치는 예약을 옆으로 나란히 배치하는데, 블록 하나당 최소 64px을 보장하는 식이라
  화면 폭에 따라 대략 13~25명 정도까지는 안 잘리고 보임. 25개를 한 시간대에 몰아넣고 직접
  테스트해본 결과 **블록끼리 겹쳐서 그려지는 일은 없음**(레인 배치 알고리즘이 항상 서로 다른
  칸에 배정)을 확인했고, 그 이상 동시에 겹치면 `.timelineBody`가 `overflow-x: auto`라 가로
  스크롤로 나머지를 볼 수 있는 것도 확인함. 다만 "옆으로 더 있어요" 같은 안내가 전혀 없어서
  스크롤해야 한다는 걸 사용자가 알아채기 어려운 게 진짜 문제. 실사용에서 그 정도 동시 예약이
  거의 없을 거라 지금은 보류, 필요해지면 오른쪽 끝에 "+N명" 배지나 화살표 같은 오버플로 안내
  UI 추가 예정.
- ~~고객 집계 통계(`visit_count`/`no_show_count`/`cancel_count`/`unpaid_amount`/
  `unpaid_count`)가 하나도 갱신 안 됨~~ → **2026-10-01 전부 구현**: `BookingService`의
  `adjustCustomerStatusCounters`/`adjustVisitCounter`/`recalculateUnpaidStats`가
  예약 생성/수정(`PATCH /bookings/{id}`)/결제(`POST /bookings/{id}/payments`)/삭제
  시점마다 호출됨.
  - `visit_count`/`last_visited_at`: 결제가 처음 발생(0→양수)하면 +1·갱신, 전부 취소(양수→0)되면
    -1.
  - `cancel_count`/`no_show_count`: 상태가 취소/노쇼로 바뀌면 +1, 그 반대로 돌아가면 -1.
  - `unpaid_amount`/`unpaid_count`: 증감이 아니라 매번 그 고객의 취소/노쇼 아닌 예약을 전부
    다시 훑어서 재계산(`findByCustomerIdAndStatusNotIn`). 각 예약의 `총액-할인-결제액`
    **원값(음수 가능)을 전부 더한 뒤 합계만 0으로 클램프**해서, 한 예약의 초과 결제가 같은
    고객의 다른 미수금을 상쇄하도록 함(예약 단위로 먼저 클램프해서 더하면 초과분이 그냥
    사라지는 버그가 있었음 — 발견하고 바로 고침). `unpaid_count`는 예약 단위로 클램프된
    값이 0보다 큰 예약의 개수.
  - 예약 생성 시점에도 `recalculateUnpaidStats`를 호출해서, 결제 전인 새 예약도 바로
    미수금에 잡히게 함.
- **직원 여러 명이 동시에 쓸 때의 동시성 문제 (2026-09-29 조사)**: 아래 세 가지, 지금은 발생 확률이
  낮아서(같은 예약/시간대를 밀리초 단위로 동시에 건드려야 함) 보류.
  - **웹소켓이 프론트에만 있고 백엔드엔 없음**: 프론트 `useBookingSocket`이 `/ws?shop_id=`로
    접속해서 다른 사람이 예약을 바꾸면 실시간으로 목록을 새로고침하게 되어 있는데, 백엔드엔
    이 엔드포인트가 아예 구현돼 있지 않음(관련 의존성/핸들러 없음). 그래서 지금은 직원 A가
    예약을 바꿔도 직원 B 화면엔 자동으로 안 보이고, B가 뭔가 조작하거나 날짜를 이동하는 등
    새로 fetch가 일어나야만 반영됨. 직원이 2명 이상인 매장에서는 실사용에 영향이 있을 수 있어서
    이 항목만 먼저 처리할 수도 있음.
  - **예약 생성 시 시간 겹침 체크가 SELECT 후 INSERT라 race condition 있음**
    (`BookingService.createBooking`): DB에 유니크 제약이나 락이 없어서, 같은 직원의 같은
    시간대를 두 사람이 거의 동시에 예약 요청하면 둘 다 겹침 체크를 통과해서 더블부킹이 될 수
    있음.
  - **결제 등록도 비슷하게 lost update 가능성 있음** (`BookingService.processPayment`): 결제
    내역을 저장한 뒤 그 예약의 `booking_payments` 전체를 다시 합산해서 `paid_amount`에 쓰는데,
    같은 예약에 두 사람이 정확히 같은 순간 결제를 등록하면 나중에 커밋되는 쪽이 앞사람 결제
    내역을 못 보고 합산해서 `paid_amount`가 실제보다 적게 저장될 수 있음(결제 내역 행 자체는
    안 없어지고 남아있음).
  - **(2026-10-01 추가) `PATCH /bookings/{id}`가 "바뀐 필드만"이 아니라 전체 필드를 통째로
    받아서 덮어씀, 버전 체크 없음**: 프론트가 그 순간 화면이 들고 있는 예약 전체 값(날짜/시간/
    서비스/담당자/상태/메모/금액)을 매번 다 보내는 구조라, A가 담당자를 바꾸는 사이 B가 같은
    예약을 (오래된 화면 그대로) 메모만 고쳐서 저장하면 B의 요청엔 여전히 옛날 담당자 값이
    들어있어서 A가 방금 바꾼 담당자를 B가 모르게 덮어씀. `updated_at` 비교 같은 낙관적 락이
    없어서 서버는 이걸 구분 못 함. 직원이 2명 이상인 매장에서 "방금 고친 게 없어졌다"는 경험으로
    이어질 수 있어서, 위 웹소켓 항목 다음으로 우선순위 있음.
  - ~~결제 처리/예약 상태 변경 시 `qk.customers.*` 캐시 무효화 안 됨~~ → **2026-10-01 해결**:
    `useProcessPayment`/`useUpdateBooking`/`useDeleteBooking`의 `onSuccess`에서
    `qk.customers.all(userId)`도 같이 invalidate하도록 고침(`useBookings.ts`의
    `invalidateCustomers`). 결제·취소·노쇼·삭제 직후 리로드 없이 고객 관리로 이동해도
    방문/취소/노쇼 집계가 바로 최신값으로 뜨는 것까지 Playwright로 확인함.

---

## 1. Auth `[구현됨: signup/login/reissue/check-email]` `[미구현: logout/me]`

### `POST /auth/signup` — 사장 회원가입 (인증 불필요)

매장 생성까지 한 트랜잭션. 가입한 유저는 항상 `OWNER`.

Request
```json
{
  "email": "owner@vela.com",
  "password": "Password123!",
  "name": "김사장",
  "phone": "010-1234-5678",
  "shop_name": "벨라 헤어"
}
```

> **변경 1**: `shop_slug`를 요청에서 뺐습니다. 주 사용자가 한국인 사장님들인데 가입 시점부터
> 영문 URL 주소를 지어내라고 하는 게 마찰이 커서, 서버가 `shop-` + 랜덤 8자로 자동 채번합니다
> (`AuthService.generateUniqueSlug()`). 지금은 이 slug를 노출하는 공개 페이지가 없어서
> 사장님이 신경 쓸 이유도 없는 값입니다. 나중에 고객용 예약 페이지가 생기면, 그때 설정
> 화면에서 원하는 사람만 커스텀 주소로 바꾸게 열어줄 것 — `SLUG_DUPLICATED` 에러코드는
> 그 대비로 남겨둠.
>
> **변경 2**: 회원가입 시 사장님용 `shop_users` 행도 함께 생성합니다 (`role=OWNER`).
> 사장님도 직접 시술을 맡는 경우가 있어서, 예약 담당자로 배정 가능하려면 다른 직원들과
> 마찬가지로 `shop_users`에 행이 있어야 합니다 (`bookings.shop_user_id`가 이 테이블을 참조).
> 이 행은 `GET /staff`(직원 관리 목록)에서는 필터링돼서 안 보이고, `GET /staff/bookable`
> (예약 담당자 선택용)에서만 노출됩니다. 자세한 내용은 5장 참고.

Response `201`
```json
{
  "user_id": "uuid",
  "email": "owner@vela.com",
  "name": "김사장",
  "role": "OWNER",
  "shop_id": "uuid",
  "access_token": "eyJ...",
  "refresh_token": "eyJ..."
}
```

에러: `EMAIL_DUPLICATED`

---

### `GET /auth/check-email?email=` (인증 불필요) — 신규, 원 설계엔 없던 엔드포인트

가입 폼/직원 추가 폼에서 "중복확인" 버튼용. 이메일 형식 자체가 잘못되면 `400 INVALID_INPUT`.

Response `200`
```json
{ "exists": true }
```

---

### `POST /auth/login` (인증 불필요)

Request
```json
{ "email": "owner@vela.com", "password": "Password123!" }
```

Response `200`
```json
{
  "user_id": "uuid",
  "name": "김사장",
  "email": "owner@vela.com",
  "role": "OWNER",
  "shop_id": "uuid",
  "shop_name": "벨라 헤어",
  "access_token": "eyJ...",
  "refresh_token": "eyJ..."
}
```

`OWNER`는 `shops.owner_id`로, `MANAGER`/`STAFF`는 `shop_users` 소속으로 매장을 찾는다
(`AuthService.resolveShop()`). 비활성(퇴사) 처리된 `shop_users` 행이면 `403 ACCESS_DENIED`.

에러: `401 LOGIN_FAILED` (이메일/비번 구분하지 않음)

---

### `POST /auth/reissue` (인증 불필요)

Request `{ "refresh_token": "eyJ..." }`
Response `200` `{ "access_token": "eyJ...", "refresh_token": "eyJ..." }`

Refresh 토큰 로테이션. 이미 사용된 토큰 재사용 시 `401 REFRESH_TOKEN_REUSED` + 해당 유저 전체 세션 무효화.

---

### `POST /auth/logout` `[미구현]`

Refresh 토큰 삭제. Response `204`

### `GET /auth/me` `[미구현]`

Response `200`
```json
{
  "user_id": "uuid",
  "name": "김사장",
  "email": "owner@vela.com",
  "role": "OWNER",
  "shop_id": "uuid",
  "shop_name": "벨라 헤어"
}
```

---

## 2. Shop — `OWNER` (조회는 전체 역할) `[미구현]`

> **변경**: 영업시간(`shop_hours`)/휴무일(`shop_holidays`) 관리 기능은 스펙에서 완전히 뺐습니다.
> 지금은 사장님/직원이 내부에서 직접 예약을 입력하는 구조라, 시스템이 "영업시간 밖" 예약을
> 막아줄 필요가 약하다고 판단했습니다 (외부 고객이 직접 예약하는 페이지가 생기면 그때 다시
> 검토). 테이블(`shop_hours`, `shop_holidays`)도 `V1__init.sql`에서 제거했고, 관련 에러코드
> `SHOP_CLOSED`도 뺐습니다.

### `GET /shops/me`
```json
{
  "shop_id": "uuid",
  "name": "벨라 헤어",
  "slug": "vela-hair",
  "phone": "051-123-4567",
  "address": "부산시 ...",
  "slot_interval": 30,
  "is_active": true
}
```

### `PATCH /shops/me` — `OWNER`
```json
{ "name": "벨라 헤어", "phone": "...", "address": "...", "slot_interval": 30 }
```

---

## 3. Service `[구현됨: 전체]`

조회는 전체 역할, 생성/수정/삭제는 `OWNER`, `MANAGER`.

### `GET /services` — `OWNER`, `MANAGER`, `STAFF`

삭제(`is_deleted=true`)되지 않은 서비스 전체 목록 (비활성 포함, 필터링은 프론트에서 처리). 페이지네이션 없음.
```json
[
  {
    "service_id": "uuid",
    "name": "커트",
    "price": 30000,
    "duration_minutes": 60,
    "is_active": true,
    "created_at": "2025-01-01T00:00:00+09:00"
  }
]
```

### `POST /services` — `OWNER`, `MANAGER`
```json
{ "name": "커트", "price": 30000, "duration_minutes": 60 }
```
`price >= 0`, `duration_minutes >= 1` 검증.

### `PATCH /services/{serviceId}` — `OWNER`, `MANAGER` — 전체 필드 필수(부분 수정 아님)
```json
{ "name": "커트", "price": 30000, "duration_minutes": 60, "is_active": false }
```

### `DELETE /services/{serviceId}` — `OWNER`, `MANAGER`

> **변경**: 하드 삭제이긴 하지만 실제로는 `is_deleted=true` 소프트 삭제로 처리해서
> `booking_services`에 남은 스냅샷(`name`/`price_at_booking`)으로 이력은 보존됩니다.
> **`is_active=true`(활성) 상태인 서비스는 삭제할 수 없고, 먼저 비활성화해야 합니다** —
> 실수로 운영 중인 서비스를 지워버리는 걸 막기 위한 가드. 위반 시 `409 SERVICE_STILL_ACTIVE`.

에러: `SERVICE_NOT_FOUND`, `SERVICE_STILL_ACTIVE`(활성 상태에서 삭제 시도)

---

## 4. Customer `[구현됨: 목록/생성/수정/삭제/블랙리스트]` `[미구현: 이력 조회]`

조회/생성/수정은 전체 역할, 블랙리스트/삭제는 `OWNER`, `MANAGER`.

### `GET /customers` — `OWNER`, `MANAGER`, `STAFF`

삭제(`is_active=false`)되지 않은 고객 전체 목록. 페이지네이션 없음, 검색/필터 쿼리 파라미터 미지원
(프론트에서 전체 목록 받아 클라이언트 필터링).
```json
[
  {
    "customer_id": "uuid",
    "name": "김민지",
    "phone": "010-1234-5678",
    "memo": "단골, 커트 선호",
    "birth_date": "1990-05-12",
    "gender": "FEMALE",
    "visit_count": 12,
    "no_show_count": 0,
    "cancel_count": 1,
    "unpaid_amount": 0,
    "unpaid_count": 0,
    "last_visited_at": "2026-05-10T14:00:00+09:00",
    "is_blacklisted": false,
    "blacklist_reason": null,
    "created_at": "2025-01-15T00:00:00+09:00"
  }
]
```
> 집계 필드(`visit_count`, `unpaid_amount` 등)는 예약/결제 이벤트 시 서버가 갱신하는 용도로 설계됐지만,
> Booking/Revenue 쪽 연동이 아직 없어서 **현재는 항상 0으로 고정**됩니다. `birth_date`/`gender`는 선택 입력.

### `POST /customers` — `OWNER`, `MANAGER`, `STAFF`
```json
{
  "name": "김민지",
  "phone": "010-1234-5678",
  "memo": "",
  "birth_date": "1990-05-12",
  "gender": "FEMALE"
}
```
같은 매장 내 `phone` 중복 시 `409 CUSTOMER_PHONE_DUPLICATED`.

### `PATCH /customers/{customerId}` — `OWNER`, `MANAGER`, `STAFF`

`name`/`phone`/`memo`/`birth_date`/`gender` 전체 필드 필수(부분 수정 아님, 블랙리스트 상태는 여기서 안 바뀜).
전화번호를 바꾸는 경우에만 중복 재검증.

### `PATCH /customers/{customerId}/blacklist` — `OWNER`, `MANAGER`
```json
{ "is_blacklisted": true, "reason": "노쇼 반복" }
```

### `DELETE /customers/{customerId}` — `OWNER`, `MANAGER`

`is_active=false` 소프트 삭제. **Service/Staff와 달리 "비활성 상태여야만 삭제 가능" 가드는 없음**
(고객에게는 별도 활성/비활성 토글 개념이 없어 삭제 = 바로 비활성화).

에러: `CUSTOMER_NOT_FOUND`, `CUSTOMER_PHONE_DUPLICATED`

### `GET /customers/{customerId}/bookings?page=0&size=20` `[미구현]`
해당 고객의 시술 이력.
```json
{
  "content": [
    {
      "booking_id": "uuid",
      "starts_at": "2026-05-10T14:00:00",
      "service_names": ["커트", "클리닉"],
      "staff_name": "김매니저",
      "total_amount": 80000,
      "paid_amount": 80000,
      "payment_method": "card",
      "status": "completed"
    }
  ]
}
```

---

## 5. Staff `[구현됨: 전체]`

> **변경 1**: 원래 설계는 이메일 초대(초대 토큰 생성 → 이메일 발송 → 토큰으로 가입) 방식이었는데,
> 이메일 발송 인프라까지 갖추는 게 1인 개발 범위에 비해 너무 커서 뺐습니다. 대신 OWNER가
> 폼에서 이메일/비밀번호/이름/전화번호/역할을 직접 입력해서 계정을 바로 만듭니다.
> `staff_invites` 같은 테이블도 안 만들었고, 아래 "초대 흐름" 섹션 전체가 이 방식으로 대체됐습니다.
>
> **변경 2**: 활성/비활성 토글과 완전 삭제를 분리했습니다. `PATCH /staff/{id}`의 `is_active`로
> 퇴사(비활성화)/재입사(재활성화)를 토글하고, **완전 삭제는 별도 `DELETE /staff/{id}`**로 하되
> **비활성 상태인 직원만 삭제 가능**합니다(운영 중인 직원이 실수로 지워지는 걸 막기 위함).
> 활성 상태에서 삭제 시도하면 `409 STAFF_STILL_ACTIVE`.

### `POST /staff` — `OWNER` 전용

```json
{
  "email": "staff@vela.com",
  "password": "Password123!",
  "name": "이스태프",
  "phone": "010-2222-3333",
  "role": "STAFF"
}
```
`role`은 `MANAGER` 또는 `STAFF`만 허용 (`OWNER` 지정 시 `400 INVALID_INPUT`).

Response `201`
```json
{
  "shop_user_id": "uuid",
  "user_id": "uuid",
  "name": "이스태프",
  "email": "staff@vela.com",
  "phone": "010-2222-3333",
  "role": "STAFF",
  "is_active": true,
  "created_at": "2026-05-27T10:00:00+09:00"
}
```

에러: `EMAIL_DUPLICATED`, `INVALID_INPUT`(role=OWNER), `403 ACCESS_DENIED`(OWNER 아닌 유저가 호출)

이렇게 만든 계정은 `POST /auth/login`으로 바로 로그인 가능 (일반 로그인과 동일).

### `GET /staff` — `OWNER`, `MANAGER`

매장 소속 직원 목록 (활성/비활성 모두 포함, **사장님 본인은 제외** — 직원 CRUD 대상이 아니므로).
페이지네이션 없음. 응답 형태는 `POST /staff`와 동일한 객체의 배열.

> **변경 3**: 원 설계엔 `joined_at`/`left_at`을 내려주는 걸로 되어 있었는데, "입사일"이라고
> 하기엔 계정 생성일과 실제 근무 시작일이 다를 수 있어서 혼동을 줄 것 같아 뺐습니다.
> 대신 계정이 실제로 만들어진 시점인 `created_at`만 내려줍니다.

### `GET /staff/bookable` — `OWNER`, `MANAGER`, `STAFF` — 신규, 원 설계엔 없던 엔드포인트

예약 담당자 선택 드롭다운 전용. `GET /staff`와 달리 **사장님(OWNER)도 포함된 전체 목록**을 반환.
응답 형태는 `GET /staff`와 동일.

### `PATCH /staff/{shopUserId}` — `OWNER`, `MANAGER`

이름 / 역할 / 연락처 / 활성상태를 한 번에 변경. `name`/`role` 필수, `phone`은 선택.
```json
{ "name": "이스태프", "phone": "010-9999-8888", "role": "MANAGER", "is_active": true }
```
`role`은 `MANAGER` 또는 `STAFF`만 허용 (`OWNER` 지정 시 `400 INVALID_INPUT`).
`is_active`를 기존 상태에서 `false`→`true`로 바꾸면 재입사(재활성화) 처리.

Response `200`은 `POST /staff`와 동일한 형태.

에러: `STAFF_NOT_FOUND`(다른 매장 소속이거나 없는 `shopUserId`), `INVALID_INPUT`(role=OWNER, 또는 name 공백), `403 ACCESS_DENIED`

### `DELETE /staff/{shopUserId}` — `OWNER`, `MANAGER`

완전 삭제(`is_deleted=true` 소프트 삭제, 목록에서 항상 숨김). **비활성(`is_active=false`) 상태인 직원만 삭제 가능.**

에러: `STAFF_NOT_FOUND`, `STAFF_STILL_ACTIVE`(활성 상태에서 삭제 시도)

---

## 6. Booking `[구현됨: 생성/조회/수정/삭제/결제 등록]` `[미구현: 상세조회/상태전이 API/가능시간조회]`

역할 구분 없이 `OWNER`, `MANAGER`, `STAFF` 전체가 모든 예약을 조회/생성/수정/삭제 가능.

> **변경 1**: 원 설계는 `STAFF`가 본인 담당 예약만 수정 가능하게(`?mine=true` 강제) 제한하려 했지만,
> 실제 구현에서는 역할별 차등 없이 전체 CRUD를 열어뒀습니다. 소규모 매장에서 직원끼리 서로의
> 예약을 조정해야 하는 경우가 잦다고 판단해서입니다.
>
> **변경 2**: 예약 하나당 시술은 **`service_ids` 배열이 아니라 `service_id` 단일 값**입니다.
> 원 설계는 한 예약에 여러 시술을 묶는 걸 가정했지만, 구현 범위를 줄이려고 예약:시술을 1:1로
> 단순화했습니다 (`booking_services` 테이블 자체는 1:N이 가능한 구조로 남아있어서, 나중에
> 여러 시술을 붙이고 싶으면 스키마 변경 없이 서비스 레이어만 확장하면 됩니다).
>
> **변경 3**: `starts_at`(datetime 통짜)를 요청받는 대신 **`date` + `start_time`을 분리해서** 받습니다.
> 프론트가 타임존 변환 로직을 따로 안 짜도 되게 하려는 목적 — 서버가 시스템 타임존(KST) 기준으로
> 합쳐서 저장합니다 (`BookingService.toOffsetDateTime()`). `end_time`은 요청으로 안 받고 서버가
> 선택된 서비스의 `duration_minutes`로 항상 새로 계산합니다(클라이언트가 보낸 종료시간은 무시).
>
> **변경 4**: 예약 상태(`status`)와 결제 상태(`payment_status`)가 DB/엔티티 레벨에서는 분리되어
> 있지만, **프론트가 아직 이 둘을 합친 옛 모델**(`confirmed`/`in_progress`/`paid`/`unpaid`/`cancelled`/
> `noshow` 하나의 문자열)을 쓰고 있어서, `BookingResponse`가 응답 시점에 둘을 하나로 합치고
> (`toFrontendStatus()`), `PATCH` 요청 시점에 반대로 다시 풀어냅니다(`paid_amount`와
> `total_amount`를 비교해서 결제상태를 역산). 상태 전이/결제 기능을 제대로 붙일 때 프론트 모델도
> 같이 정리할 예정 — 그 전까지는 원 설계에 있던 `PATCH /bookings/{id}/status`(별도 상태 전이
> 엔드포인트)도 없고, "허용 전이" 검증(`INVALID_STATUS_TRANSITION`)도 없습니다. `PATCH
> /bookings/{id}`로 상태값까지 한 번에 덮어씁니다.
>
> **변경 4-1** (2026-09-29): `in_progress`("시술중")를 상태값에 추가했습니다. 담당 직원이 실제로
> 시술을 시작했다는 표시용으로, `confirmed`와 `paid`/`unpaid` 사이의 중간 단계입니다. 결제가
> 완료되면(`payment_status = PAID`) `in_progress`보다 결제 상태가 우선해서 `paid`로 보입니다
> (`toFrontendStatus()` 우선순위: `cancelled`/`noshow` → 결제완료/미수금 → `in_progress` →
> `confirmed`). 프론트에서 담당자가 배정 안 된 예약에 담당자를 새로 지정해서 저장하면 자동으로
> `in_progress`로 전환되는 것도 프론트 쪽 로직입니다(백엔드는 그냥 넘어온 `status` 값을 그대로
> 받을 뿐, 담당자 배정과 상태를 묶는 로직은 없음).
>
> **변경 4-2** (2026-10-01): `bookings.payment_confirmed_at`(V5)을 추가해서 "'결제 확인'을 한
> 번이라도 눌렀는지"를 따로 기록합니다. 고객이 한 푼도 안 내서 `paid_amount=0`인 채로 결제를
> 확인해도, 여태까진 "아직 결제를 손도 안 댄 예약"과 색/상태가 똑같이 `confirmed`로 보였는데
> (`payment_status`가 `PARTIAL`이 아니라 `UNPAID`라서), 이제 `payment_confirmed_at`이 채워져
> 있고 `unpaid_amount > 0`이면 `unpaid`(미수금)로 보여줍니다. `POST /bookings/{id}/payments`를
> 부를 때마다 이 값을 현재 시각으로 채우되, "결제 정보"의 '삭제'(`deleted_payment_ids`로
> 기존 내역을 전부 지우고 남은 게 하나도 없는 요청)로는 반대로 `null`로 되돌려서
> `confirmed`(파란색)으로 완전히 복귀합니다(`Booking.resetPaymentConfirmation()`).
>
> **변경 5**: 예약 생성/수정 시 **블랙리스트 체크는 아직 구현 안 했고, 영업시간/휴무일 체크는
> 아예 스펙에서 뺐습니다**(2장 참고 — 내부 입력 구조라 필요성이 낮다고 판단). 검증하는 건
> 담당자 시간대 겹침 하나뿐입니다.
>
> **변경 6**: `GET /bookings/{bookingId}` 단건 상세 조회, `GET /bookings/available-slots` 예약
> 가능 시간 조회, 환불(`POST /bookings/{id}/refunds`), `booking_histories` 기록—전부 아직
> 없습니다. 단건 상세가 필요하면 지금은 `GET /bookings`로 받은 목록에서 프론트가 필터링해서
> 씁니다.
>
> **변경 7**: 결제 등록(`POST /bookings/{id}/payments`)은 구현했지만 원 설계(7장 Revenue)와
> 모양이 다릅니다. 별도 `revenues` 테이블 대신 **`booking_payments` 테이블**에 카드/현금/계좌이체로
> 나눠 낸 각 줄을 그대로 쌓고(호출마다 새 줄 추가 + 같은 요청 안에서 기존 줄 수정/삭제도 가능), 예약의 `paid_amount`는 그
> 예약의 `booking_payments` 합계로 다시 계산합니다. 한 번의 요청에 여러 결제 수단 줄을 같이
> 보낼 수 있어서(카드 2번 등 분할결제) 원 설계의 "한 번에 한 건" 모델보다 유연합니다. 다만
> 초과결제 검증(`OVERPAYMENT`)과 **고객 `unpaid_amount` 갱신은 아직 안 합니다** — "나중에 할 일"
> 참고.

### `GET /bookings?from=2026-05-27&to=2026-06-02` — `OWNER`, `MANAGER`, `STAFF`

기간 필수(둘 다 `LocalDate`, ISO 형식), 담당자/상태 필터 파라미터는 아직 없음(프론트에서 필터링).
```json
[
  {
    "booking_id": "uuid",
    "customer_id": "uuid",
    "customer_name": "김민지",
    "shop_user_id": "uuid",
    "staff_name": "김매니저",
    "service_id": "uuid",
    "service_name": "커트",
    "date": "2026-05-27",
    "start_time": "10:00:00",
    "end_time": "11:00:00",
    "status": "confirmed",
    "note": "펌 상담 후 결정",
    "total_amount": 30000,
    "discount_amount": 0,
    "paid_amount": 0,
    "unpaid_amount": 30000,
    "payments": []
  }
]
```
`status`는 `confirmed` / `in_progress` / `paid` / `unpaid` / `cancelled` / `noshow` 중 하나 (변경 4, 4-1 참고).
`shop_user_id`/`staff_name`은 담당자 미지정 예약이면 `null`.
`payments`는 결제 내역(`payment_id`/`method`/`amount`/`paid_at`) 배열 — N+1 쿼리를 피하려고 **목록 조회에서는
항상 빈 배열**이고, 생성/수정/`POST /payments` 같은 단건 응답에서만 실제로 채워집니다.

### `POST /bookings` — `OWNER`, `MANAGER`, `STAFF`
```json
{
  "customer_id": "uuid",
  "shop_user_id": "uuid",
  "service_id": "uuid",
  "date": "2026-05-27",
  "start_time": "10:00:00",
  "note": "펌 상담 후 결정"
}
```
`shop_user_id`는 선택(담당자 미지정 허용), 나머지는 필수.

서버 계산:
- `ends_at` = (`date` + `start_time`을 KST로 합친 값) + 선택된 서비스의 `duration_minutes`
- `total_amount` = 선택된 서비스의 `price` (예약 시점 가격을 `booking_services.price_at_booking`에 스냅샷)
- `status` = 항상 `CONFIRMED`로 시작 (대기 승인 절차 없음 — 관리자가 직접 등록)
- `payment_status` = 항상 `UNPAID`로 시작

검증: 담당자(`shop_user_id`)가 지정된 경우만 시간대 겹침 확인 →
`WHERE shop_user_id = ? AND status NOT IN ('cancelled','no_show') AND starts_at < :ends AND ends_at > :starts`
→ `409 BOOKING_TIME_CONFLICT` (담당자명 + 겹치는 예약의 시간대를 담은 메시지)

에러: `CUSTOMER_NOT_FOUND`, `SERVICE_NOT_FOUND`, `STAFF_NOT_FOUND`, `BOOKING_TIME_CONFLICT`

### `PATCH /bookings/{bookingId}` — `OWNER`, `MANAGER`, `STAFF`
```json
{
  "shop_user_id": "uuid",
  "service_id": "uuid",
  "date": "2026-05-27",
  "start_time": "11:00:00",
  "status": "paid",
  "note": "",
  "total_amount": 30000,
  "paid_amount": 30000
}
```
`service_id`/`date`/`start_time`/`status`/`total_amount`/`paid_amount` 필수, `shop_user_id`/`note`는 선택.
시술이 바뀌면 `booking_services` 스냅샷(`name`/`price_at_booking`/`duration_minutes`)도 새 서비스 기준으로 갱신.
담당자가 지정된 경우 자기 자신은 제외하고 시간대 겹침 재검증.

에러: `BOOKING_NOT_FOUND`, `SERVICE_NOT_FOUND`, `STAFF_NOT_FOUND`, `BOOKING_TIME_CONFLICT`

### `POST /bookings/{bookingId}/payments` — `OWNER`, `MANAGER`, `STAFF`
```json
{
  "total_amount": 30000,
  "discount_amount": 5000,
  "payments": [
    { "method": "CARD", "amount": 10000 },
    { "method": "CASH", "amount": 15000 }
  ],
  "updated_payments": [
    { "payment_id": "uuid", "method": "CASH", "amount": 12000 }
  ],
  "deleted_payment_ids": ["uuid"],
  "note": "카드/현금 나눠 결제",
  "reset_confirmation": false
}
```
`total_amount`(=서비스 원가, 할인 전 금액) 필수. `discount_amount`는 할인액(생략 시 0)으로 `bookings.discount_amount`에
별도 저장되고 `total_amount`는 원가 그대로 유지됩니다. `payments`는 새로 추가할 결제 줄, `updated_payments`는 기존 줄의
수정(방법/금액), `deleted_payment_ids`는 삭제할 기존 줄 — 셋 다 빈 배열/생략 가능(금액/메모만 고칠 때).
프론트는 결제 모달에서 '결제 확인'을 누를 때 이 모든 변경을 한 요청으로 보냅니다.

`reset_confirmation`(2026-10-01 추가, 기본 false)은 결제 모달의 **'결제 삭제'(전체 삭제) 버튼에서만 true**로
보냅니다. true면 `payment_confirmed_at`을 `null`로 되돌리고 `status`가 `IN_PROGRESS`였으면 `CONFIRMED`로도
되돌립니다(`Booking.resetPaymentConfirmation()`) — "예약 상태로 돌아갑니다"라고 안내하는 그 동작입니다.
false(일반 '결제 확인')면 결제 내역을 전부 지워서 남은 게 0건이어도 `payment_confirmed_at`은 그대로
채워 넣어서 `unpaid`(미수금)로 남습니다 — "결제 내역 한 줄만 지우고 결제 확인"과 "아예 결제를 취소"를
구분하기 위함(처음엔 "남은 결제가 0건이면 리셋"으로 추측했다가, 둘 다 같은 모양이 돼서 전자의 경우에도
`IN_PROGRESS`였던 예약이 되돌아와 버리는 버그가 있어서 이 플래그로 명시적으로 바꿈).

서버 동작(한 트랜잭션): `deleted_payment_ids` 삭제 → `updated_payments` 반영(삭제된 id는 무시) → `payments` 신규 저장 →
그 예약의 `booking_payments` 전체 합계로 `paid_amount` 재계산 → `paid_amount` vs (`total_amount` − `discount_amount`)로
`payment_status`(`UNPAID`/`PARTIAL`/`PAID`)와 `unpaid_amount` 갱신 → `reset_confirmation` 값에 따라
`processPayment()` 또는 `resetPaymentConfirmation()` 적용. 예약의 일정/담당자는 안 건드림.

응답의 `payments`에 그 예약의 전체 결제 이력이 시간순으로 담겨 옴(각 줄에 `payment_id` 포함).

에러: `BOOKING_NOT_FOUND`, `SERVICE_NOT_FOUND`, `PAYMENT_NOT_FOUND`(이 예약에 속하지 않는 결제 줄 id), `INVALID_INPUT`(잘못된 `method` 값)

### `GET /bookings/{bookingId}/payments` — `OWNER`, `MANAGER`, `STAFF`

그 예약의 결제 이력(`payment_id`/`method`/`amount`/`paid_at`)을 시간순으로 반환. 목록 조회(`GET /bookings`)는 N+1을 피하려고
`payments`를 비워 내려주므로, 결제 모달이 열릴 때 이 엔드포인트로 따로 조회합니다.

에러: `BOOKING_NOT_FOUND`

### `DELETE /bookings/{bookingId}` — `OWNER`, `MANAGER`, `STAFF`

하드 삭제 (`booking_services` 스냅샷도 함께 삭제, 취소 상태로 남기는 게 아니라 행 자체가 사라짐).

에러: `BOOKING_NOT_FOUND`

### `GET /bookings/{bookingId}` `[미구현]` — 상세 (+ `histories` 포함)

### `PATCH /bookings/{bookingId}/status` `[미구현]`
```json
{ "status": "no_show", "reason": "연락 두절" }
```

허용 전이(원 설계, 아직 검증 안 함):
```
pending   → confirmed | cancelled
confirmed → completed | no_show | cancelled
completed → (종료)
no_show   → (종료)
cancelled → (종료)
```
위반 시 `409 INVALID_STATUS_TRANSITION`.

부수 효과(미구현):
- `completed` → 고객 `visit_count +1`, `last_visited_at` 갱신
- `no_show` → 고객 `no_show_count +1`
- `cancelled` → 고객 `cancel_count +1`

### `GET /bookings/available-slots?date=2026-05-27&staff_id=uuid&service_ids=a,b` `[미구현]`
기존 예약을 뺀 예약 가능 시각 목록 (영업시간/휴무일 개념은 없으므로 그 부분은 제외).
```json
{
  "date": "2026-05-27",
  "slot_interval": 30,
  "duration_minutes": 90,
  "slots": ["10:00", "10:30", "13:00", "13:30"]
}
```

---

## 7. Revenue `[미구현]`

> 결제 등록 자체는 6장의 `POST /bookings/{id}/payments`로 구현했습니다(변경 7 참고). 여기 남은
> `revenues` 테이블/리포팅(합계·직원별·방식별 집계)과 환불은 아직 없습니다.

### `POST /bookings/{bookingId}/refunds` — `OWNER`, `MANAGER`
`{ "amount": 30000, "reason": "고객 요청" }`

### `GET /revenues?from=2026-05-01&to=2026-05-31&staff_id=&page=0&size=20`
```json
{
  "content": [
    {
      "revenue_id": "uuid",
      "booking_id": "uuid",
      "customer_name": "이수진",
      "staff_name": "이스태프",
      "service_names": ["염색"],
      "amount": 80000,
      "type": "payment",
      "payment_method": "card",
      "recorded_at": "2026-05-27T12:30:00"
    }
  ]
}
```

### `GET /revenues/summary?from=2026-05-01&to=2026-05-31`
```json
{
  "total_revenue": 3240000,
  "total_refund": 80000,
  "net_revenue": 3160000,
  "booking_count": 87,
  "unpaid_amount": 210000,
  "by_payment_method": { "cash": 800000, "card": 2200000, "transfer": 240000 },
  "by_staff": [
    { "staff_name": "김매니저", "revenue": 1800000, "booking_count": 48 }
  ],
  "daily": [
    { "date": "2026-05-01", "revenue": 120000, "booking_count": 4 }
  ]
}
```

---

## 8. Dashboard `[미구현]`

### `GET /dashboard?date=2026-05-27`
```json
{
  "today": {
    "booking_count": 12,
    "completed_count": 8,
    "no_show_count": 1,
    "revenue": 640000
  },
  "upcoming": [
    {
      "booking_id": "uuid",
      "starts_at": "2026-05-27T15:00:00",
      "customer_name": "박지현",
      "service_names": ["파마"],
      "staff_name": "박스태프",
      "status": "confirmed"
    }
  ],
  "unpaid_total": 210000,
  "weekly_revenue": [
    { "date": "2026-05-21", "revenue": 380000 }
  ]
}
```
`STAFF` 호출 시 본인 담당 건만 집계.

> 참고: 지금은 `BookingsPage` 사이드바의 "오늘 예약 수" / "이번달 총 예약 수"를
> 프론트가 `GET /bookings`로 월간 범위를 통째로 받아서 직접 집계하는 걸로 대체하고 있습니다.

---

## 9. 역할별 접근 요약

| 리소스 | OWNER | MANAGER | STAFF |
|---|:---:|:---:|:---:|
| shop 설정 `[미구현]` | RW | R | R |
| service | RW | RW | R |
| customer | RW | RW | RW(블랙리스트/삭제 제외) |
| staff 계정 생성 | RW | ✕ | ✕ |
| staff 역할/이름/활성상태 변경, 완전삭제 | RW | RW | ✕ |
| staff 목록 조회(`GET /staff`) | R | R | ✕ |
| staff 예약담당자용 조회(`GET /staff/bookable`) | R | R | R |
| booking (생성/조회/수정/삭제) | RW | RW | RW |
| revenue 목록 / 통계 `[미구현]` | ✓ | ✓ | 본인 실적만 |
| 환불 `[미구현]` | ✓ | ✓ | ✕ |

---

## 10. 엔드포인트 전체 목록

```
POST   /auth/signup                          public          [구현됨]
GET    /auth/check-email                     public          [구현됨]
POST   /auth/login                           public          [구현됨]
POST   /auth/reissue                         public          [구현됨]
POST   /auth/logout                          all             [미구현]
GET    /auth/me                              all             [미구현]

GET    /shops/me                             all             [미구현]
PATCH  /shops/me                             OWNER           [미구현]

GET    /services                             all             [구현됨]
POST   /services                             OWNER, MANAGER  [구현됨]
PATCH  /services/{id}                        OWNER, MANAGER  [구현됨]
DELETE /services/{id}                        OWNER, MANAGER  [구현됨]

GET    /customers                            all             [구현됨]
POST   /customers                            all             [구현됨]
PATCH  /customers/{id}                       all             [구현됨]
DELETE /customers/{id}                       OWNER, MANAGER  [구현됨]
PATCH  /customers/{id}/blacklist             OWNER, MANAGER  [구현됨]
GET    /customers/{id}/bookings              all             [미구현]

POST   /staff                                OWNER           [구현됨]
GET    /staff                                OWNER, MANAGER  [구현됨]
GET    /staff/bookable                       all             [구현됨]
PATCH  /staff/{id}                           OWNER, MANAGER  [구현됨]
DELETE /staff/{id}                           OWNER, MANAGER  [구현됨]

GET    /bookings                             all             [구현됨]
POST   /bookings                             all             [구현됨]
PATCH  /bookings/{id}                        all             [구현됨]
DELETE /bookings/{id}                        all             [구현됨]
GET    /bookings/{id}                        all             [미구현]
PATCH  /bookings/{id}/status                 all             [미구현]
GET    /bookings/available-slots             all             [미구현]
POST   /bookings/{id}/payments               all             [구현됨]
GET    /bookings/{id}/payments               all             [구현됨]
POST   /bookings/{id}/refunds                OWNER, MANAGER  [미구현]

GET    /revenues                             all             [미구현]
GET    /revenues/summary                     OWNER, MANAGER  [미구현]

GET    /dashboard                            all             [미구현]
```

구현 24 / 미구현 12, 총 36개.
(Service/Customer/Staff CRUD, `/staff/bookable`, Booking 생성·조회·수정·삭제·결제등록이 이번에 추가됨.
Staff는 완전삭제용 `DELETE`가 새로 생겼고, Customer는 페이지네이션·이력조회·영업시간 연동이 아직 빠짐.
Booking은 상세조회/상태전이/가능시간조회/환불이 아직 빠짐 — 6장 각주 참고.)
