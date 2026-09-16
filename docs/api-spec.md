# Vela Backend API 명세 (Spring 재구성판)

- **Base URL**: `/api/v1`
- **인증**: `Authorization: Bearer {access_token}`
- **직렬화**: snake_case (`spring.jackson.property-naming-strategy=SNAKE_CASE`)
- **날짜**: `LocalDate` → `2026-05-27`, `LocalDateTime` → `2026-05-27T10:00:00`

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
    "message": "해당 시간대에 이미 예약이 있습니다."
  }
}
```

### shop_id 처리

프론트가 `?shop_id=` 를 붙여 보내지만, **서버는 JWT의 `shopId`를 신뢰 소스로 사용**한다.
쿼리로 넘어온 값이 토큰과 다르면 `403 FORBIDDEN_SHOP_ACCESS`.
→ 멀티테넌시 격리 지점. 모든 조회/수정 서비스 메서드에서 검증.

### 페이지네이션

목록 API는 `?page=0&size=20` 지원 (기본 `size=20`).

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
| 400 | `OVERPAYMENT` | 미수금을 초과하는 결제 금액 |
| 401 | `LOGIN_FAILED` | 이메일 또는 비밀번호 불일치 (구분 안 함) |
| 401 | `INVALID_TOKEN` | 토큰 없음/변조 |
| 401 | `EXPIRED_TOKEN` | Access 만료 → 재발급 필요 |
| 401 | `REFRESH_TOKEN_REUSED` | 이미 로테이션되어 폐기된 refresh_token 재사용 → 탈취 의심, 해당 유저 세션 전체 무효화 |
| 403 | `ACCESS_DENIED` | 역할 권한 부족 |
| 403 | `FORBIDDEN_SHOP_ACCESS` | 타 매장 리소스 접근 |
| 404 | `USER_NOT_FOUND` / `SHOP_NOT_FOUND` / `STAFF_NOT_FOUND` / `BOOKING_NOT_FOUND` / `CUSTOMER_NOT_FOUND` / `SERVICE_NOT_FOUND` | |
| 409 | `EMAIL_DUPLICATED` | 이메일 중복 |
| 409 | `SLUG_DUPLICATED` | 매장 slug 중복 (현재는 서버가 자동 생성하는 값이라 실질적으로 발생 안 함) |
| 409 | `CUSTOMER_PHONE_DUPLICATED` | 같은 매장 내 고객 전화번호 중복 |
| 409 | `BOOKING_TIME_CONFLICT` | 담당자 시간대 겹침 |
| 409 | `INVALID_STATUS_TRANSITION` | 허용되지 않은 상태 전이 |
| 422 | `SHOP_CLOSED` | 영업시간/휴무일 밖 예약 |
| 422 | `CUSTOMER_BLACKLISTED` | 블랙리스트 고객 예약 |
| 500 | `INTERNAL_ERROR` | 서버 오류 |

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

> **변경**: `shop_slug`를 요청에서 뺐습니다. 주 사용자가 한국인 사장님들인데 가입 시점부터
> 영문 URL 주소를 지어내라고 하는 게 마찰이 커서, 서버가 `shop-` + 랜덤 8자로 자동 채번합니다
> (`AuthService.generateUniqueSlug()`). 지금은 이 slug를 노출하는 공개 페이지가 없어서
> 사장님이 신경 쓸 이유도 없는 값입니다. 나중에 고객용 예약 페이지가 생기면, 그때 설정
> 화면에서 원하는 사람만 커스텀 주소로 바꾸게 열어줄 것 — `SLUG_DUPLICATED` 에러코드는
> 그 대비로 남겨둠.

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

가입 폼에서 "중복확인" 버튼용. 이메일 형식 자체가 잘못되면 `400 INVALID_INPUT`.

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

### `GET /shops/me`
```json
{
  "shop_id": "uuid",
  "name": "벨라 헤어",
  "slug": "vela-hair",
  "phone": "051-123-4567",
  "address": "부산시 ...",
  "slot_interval": 30,
  "is_active": true,
  "hours": [
    { "day_of_week": 0, "is_open": false, "open_time": null, "close_time": null },
    { "day_of_week": 1, "is_open": true, "open_time": "10:00", "close_time": "20:00" }
  ]
}
```

### `PATCH /shops/me` — `OWNER`
```json
{ "name": "벨라 헤어", "phone": "...", "address": "...", "slot_interval": 30 }
```

### `PUT /shops/me/hours` — `OWNER`
7개 전체 교체.
```json
{
  "hours": [
    { "day_of_week": 0, "is_open": false },
    { "day_of_week": 1, "is_open": true, "open_time": "10:00", "close_time": "20:00" }
  ]
}
```

### `GET /shops/me/holidays?year=2026&month=6` — 전체
### `POST /shops/me/holidays` — `OWNER`, `MANAGER`
`{ "date": "2026-06-06", "reason": "현충일" }`
### `DELETE /shops/me/holidays/{holidayId}` — `OWNER`, `MANAGER`

---

## 3. Service — 조회 전체 / 쓰기 `OWNER`, `MANAGER` `[미구현]`

### `GET /services?is_active=true`
```json
[
  {
    "service_id": "uuid",
    "shop_id": "uuid",
    "name": "커트",
    "price": 30000,
    "duration_minutes": 60,
    "is_active": true,
    "created_at": "2025-01-01T00:00:00"
  }
]
```

### `POST /services`
`{ "name": "커트", "price": 30000, "duration_minutes": 60, "is_active": true }`

### `PATCH /services/{serviceId}` — 부분 수정
### `DELETE /services/{serviceId}`
예약 이력이 있으면 하드 삭제 대신 `is_active=false` 처리 (`booking_services.name/price_at_booking`에 스냅샷이 남아 이력은 보존됨).

---

## 4. Customer — 조회/생성 전체 / 블랙리스트 `OWNER`, `MANAGER` `[미구현]`

### `GET /customers?keyword=김&is_blacklisted=false&page=0&size=20`
```json
{
  "content": [
    {
      "customer_id": "uuid",
      "shop_id": "uuid",
      "name": "김민지",
      "phone": "010-1234-5678",
      "memo": "단골, 커트 선호",
      "visit_count": 12,
      "no_show_count": 0,
      "cancel_count": 1,
      "unpaid_amount": 0,
      "unpaid_count": 0,
      "last_visited_at": "2026-05-10T14:00:00",
      "is_blacklisted": false,
      "blacklist_reason": null,
      "created_at": "2025-01-15T00:00:00"
    }
  ],
  "page": 0, "size": 20, "total_elements": 3, "total_pages": 1
}
```
> 집계 필드(`visit_count`, `unpaid_amount` 등)는 예약/결제 이벤트 시 서버가 갱신. 클라이언트 입력 불가.

### `POST /customers`
`{ "name": "김민지", "phone": "010-1234-5678", "memo": "" }`
같은 매장 내 `phone` 중복 시 `409 CUSTOMER_PHONE_DUPLICATED`

### `PATCH /customers/{customerId}` — name/phone/memo만
### `DELETE /customers/{customerId}` — `OWNER`, `MANAGER`

### `PATCH /customers/{customerId}/blacklist` — `OWNER`, `MANAGER`
`{ "is_blacklisted": true, "reason": "노쇼 반복" }`

### `GET /customers/{customerId}/bookings?page=0&size=20`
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

## 5. Staff — `OWNER`, `MANAGER` `[구현됨: POST /staff, GET /staff, PATCH /staff/{shopUserId}]`

> **변경 1**: 원래 설계는 이메일 초대(초대 토큰 생성 → 이메일 발송 → 토큰으로 가입) 방식이었는데,
> 이메일 발송 인프라까지 갖추는 게 1인 개발 범위에 비해 너무 커서 뺐습니다. 대신 OWNER가
> 폼에서 이메일/비밀번호/이름/전화번호/역할을 직접 입력해서 계정을 바로 만듭니다.
> `staff_invites` 같은 테이블도 안 만들었고, 아래 "초대 흐름" 섹션 전체가 이 방식으로 대체됐습니다.
>
> **변경 2**: 원래 "퇴사 처리"를 `DELETE /staff/{shopUserId}`로 따로 뒀는데, 어차피 소프트 삭제라
> 역할/연락처 수정이랑 같은 PATCH로 묶었습니다. `is_active`를 `false`로 보내면 퇴사(비활성화),
> `true`로 보내면 재입사(재활성화) — 별도 DELETE 엔드포인트는 없습니다.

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

매장 소속 직원 전체 목록 (활성/비활성 모두 포함, 필터링은 프론트에서 처리). 페이지네이션 없음.
```json
[
  {
    "shop_user_id": "uuid",
    "user_id": "uuid",
    "name": "김매니저",
    "email": "manager@vela.com",
    "phone": "010-1111-2222",
    "role": "MANAGER",
    "is_active": true,
    "created_at": "2025-01-01T00:00:00+09:00"
  }
]
```
> **변경 3**: 원 설계엔 `joined_at`/`left_at`을 내려주는 걸로 되어 있었는데, "입사일"이라고
> 하기엔 계정 생성일과 실제 근무 시작일이 다를 수 있어서 혼동을 줄 것 같아 뺐습니다.
> 대신 계정이 실제로 만들어진 시점인 `created_at`만 내려줍니다.

### `PATCH /staff/{shopUserId}` — `OWNER`, `MANAGER`

역할 / 연락처 / 활성상태를 한 번에 변경. 세 필드 모두 필수(`role`은 `@NotNull`).
```json
{ "phone": "010-9999-8888", "role": "MANAGER", "is_active": true }
```
`role`은 `MANAGER` 또는 `STAFF`만 허용 (`OWNER` 지정 시 `400 INVALID_INPUT`).
`is_active`를 기존 상태에서 `false`→`true`로 바꾸면 재입사(재활성화) 처리.

Response `200`은 `POST /staff`와 동일한 형태.

에러: `STAFF_NOT_FOUND`(다른 매장 소속이거나 없는 `shopUserId`), `INVALID_INPUT`(role=OWNER), `403 ACCESS_DENIED`

---

## 6. Booking — 핵심 `[미구현]`

역할별: 조회/생성/수정은 전체, 삭제는 `OWNER`, `MANAGER`.
`STAFF`는 기본적으로 **본인 담당 예약만** 수정 가능 (`?mine=true` 강제).

### `GET /bookings?from=2026-05-27&to=2026-06-02&staff_id=&status=`
캘린더 뷰용. 기간 필수, 최대 31일.
```json
[
  {
    "booking_id": "uuid",
    "shop_id": "uuid",
    "customer_id": "uuid",
    "customer_name": "김민지",
    "shop_user_id": "uuid",
    "staff_name": "김매니저",
    "starts_at": "2026-05-27T10:00:00",
    "ends_at": "2026-05-27T11:00:00",
    "services": [
      { "service_id": "uuid", "name": "커트", "price_at_booking": 30000 }
    ],
    "status": "confirmed",
    "total_amount": 30000,
    "paid_amount": 0,
    "unpaid_amount": 30000,
    "payment_status": "unpaid",
    "note": null,
    "created_at": "2026-05-20T09:00:00"
  }
]
```

### `GET /bookings/{bookingId}` — 상세 (+ `histories` 포함)

### `POST /bookings`
```json
{
  "customer_id": "uuid",
  "shop_user_id": "uuid",
  "starts_at": "2026-05-27T10:00:00",
  "service_ids": ["uuid", "uuid"],
  "note": "펌 상담 후 결정"
}
```
서버 계산:
- `ends_at` = `starts_at` + Σ`duration_minutes`
- `total_amount` = Σ`price` (예약 시점 가격을 `booking_services.price_at_booking`에 스냅샷)

검증 순서:
1. 고객 블랙리스트 → `422 CUSTOMER_BLACKLISTED`
2. 영업시간/휴무일 → `422 SHOP_CLOSED`
3. 담당자 시간대 겹침 → `409 BOOKING_TIME_CONFLICT`
   `WHERE shop_user_id = ? AND status NOT IN ('cancelled','no_show') AND starts_at < :ends AND ends_at > :starts`

### `PATCH /bookings/{bookingId}`
`starts_at`, `shop_user_id`, `service_ids`, `note` 변경. 변경 시 겹침 재검증 + `booking_histories` 기록.

### `PATCH /bookings/{bookingId}/status`
```json
{ "status": "no_show", "reason": "연락 두절" }
```

허용 전이:
```
pending   → confirmed | cancelled
confirmed → completed | no_show | cancelled
completed → (종료)
no_show   → (종료)
cancelled → (종료)
```
위반 시 `409 INVALID_STATUS_TRANSITION`.

부수 효과:
- `completed` → 고객 `visit_count +1`, `last_visited_at` 갱신
- `no_show` → 고객 `no_show_count +1`
- `cancelled` → 고객 `cancel_count +1`

### `DELETE /bookings/{bookingId}` — `OWNER`, `MANAGER`

### `GET /bookings/available-slots?date=2026-05-27&staff_id=uuid&service_ids=a,b`
영업시간 − 휴무 − 기존 예약을 뺀 예약 가능 시각 목록.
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

### `POST /bookings/{bookingId}/payments` — 결제 등록
```json
{ "amount": 30000, "payment_method": "card" }
```
`revenues` 행 생성 + 예약 `paid_amount`/`unpaid_amount`/`payment_status` 갱신 + 고객 `unpaid_amount` 갱신. 한 트랜잭션.

부분 결제 허용 → `payment_status`가 `partial`이 됨. 초과 결제는 `400 OVERPAYMENT`.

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

---

## 9. 역할별 접근 요약

| 리소스 | OWNER | MANAGER | STAFF |
|---|:---:|:---:|:---:|
| shop 설정 / 영업시간 | RW | R | R |
| 휴무일 | RW | RW | R |
| service | RW | RW | R |
| customer | RW | RW | RW(블랙리스트 제외) |
| staff 계정 생성 | RW | ✕ | ✕ |
| staff 역할 변경 / 활성상태 변경 | RW | RW | ✕ |
| booking | RW | RW | R전체 / W본인담당 |
| booking 삭제 | ✓ | ✓ | ✕ |
| revenue 목록 / 통계 | ✓ | ✓ | 본인 실적만 |
| 환불 | ✓ | ✓ | ✕ |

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
PUT    /shops/me/hours                       OWNER           [미구현]
GET    /shops/me/holidays                    all             [미구현]
POST   /shops/me/holidays                    OWNER, MANAGER  [미구현]
DELETE /shops/me/holidays/{id}               OWNER, MANAGER  [미구현]

GET    /services                             all             [미구현]
POST   /services                             OWNER, MANAGER  [미구현]
PATCH  /services/{id}                        OWNER, MANAGER  [미구현]
DELETE /services/{id}                        OWNER, MANAGER  [미구현]

GET    /customers                            all             [미구현]
POST   /customers                            all             [미구현]
PATCH  /customers/{id}                       all             [미구현]
DELETE /customers/{id}                       OWNER, MANAGER  [미구현]
PATCH  /customers/{id}/blacklist             OWNER, MANAGER  [미구현]
GET    /customers/{id}/bookings              all             [미구현]

POST   /staff                                OWNER           [구현됨]
GET    /staff                                OWNER, MANAGER  [구현됨]
PATCH  /staff/{id}                           OWNER, MANAGER  [구현됨]

GET    /bookings                             all             [미구현]
GET    /bookings/{id}                        all             [미구현]
POST   /bookings                             all             [미구현]
PATCH  /bookings/{id}                        all             [미구현]
PATCH  /bookings/{id}/status                 all             [미구현]
DELETE /bookings/{id}                        OWNER, MANAGER  [미구현]
GET    /bookings/available-slots             all             [미구현]
POST   /bookings/{id}/payments               all             [미구현]
POST   /bookings/{id}/refunds                OWNER, MANAGER  [미구현]

GET    /revenues                             all             [미구현]
GET    /revenues/summary                     OWNER, MANAGER  [미구현]

GET    /dashboard                            all             [미구현]
```

구현 7 / 미구현 30, 총 37개 (초대 흐름 6개 → 직접생성/조회/수정 3개로 대체, 퇴사용 DELETE는 PATCH로 흡수돼서 원래 39개에서 37개로 줄었습니다).
