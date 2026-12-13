# Vela Backend API 명세 (Spring 재구성판)

- **Base URL**: `/api/v1`
- **인증**: `Authorization: Bearer {access_token}`
- **직렬화**: snake_case (`spring.jackson.property-naming-strategy=SNAKE_CASE`)
- **날짜**: `LocalDate` → `2026-05-27`, `LocalDateTime`/`OffsetDateTime` → `2026-05-27T10:00:00+09:00`

> 이 문서는 원래 Go/Gin 기준으로 설계했던 걸 Spring으로 재구성하면서 정리한 버전입니다.
> 혼자 개발하기엔 범위가 너무 커서, 실제 구현하면서 몇 군데는 더 단순하게 바꿨습니다 (아래 각주 참고).
> 구현 상태는 각 섹션 제목 옆에 `[구현됨]` / `[미구현]`으로 표시했습니다. 13장 엔드포인트
> 전체 목록에는 테스트 코드가 작성된 엔드포인트에 `[테스트 작성됨]`도 추가로 붙입니다
> (2026-10-20부터, 테스트 작성 진행에 맞춰 하나씩 채워나가는 중 — 아직 없는 엔드포인트가
> 기본값). 이 태그는 "테스트 코드가 존재한다"는 뜻이지 "모든 케이스가 검증 완료됐다"는
> 뜻이 아님 — 커버리지는 테스트 코드 자체를 봐야 정확히 앎.
>
> 13장 각 엔드포인트 줄 끝의 \`AUTH-03\` 같은 코드는 **식별 ID**입니다(2026-10-24 도입) —
> `{도메인 접두사}-{그 도메인 안에서의 순번}` 형태로, api/테스트/시퀀스 다이어그램 3곳을
> grep 한 번으로 연결하기 위한 용도입니다. 같은 ID가 `docs/test-scenarios.md`의 해당
> 엔드포인트 헤더와 `docs/sequence.md`의 해당 다이어그램 헤더에도 붙어 있고, 실제 테스트
> 코드에는 `{ID}-S{순번}`(서비스 유닛테스트)·`{ID}-C{순번}`(컨트롤러 테스트) 형태의 주석으로
> 각 `@Test` 위에 달려 있습니다(예: `// AUTH-03-S05`). 번호는 도메인별 로컬 순번이라 한
> 도메인에 엔드포인트가 추가돼도 다른 도메인 번호는 안 밀리고, 테스트 하위 번호는 추가될
> 때마다 다음 번호를 이어 붙이는 append-only라 기존 번호는 안 바뀝니다.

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
| 400 | `OVERPAYMENT` | 미수금을 초과하는 결제 금액 *(아직 어디서도 던지지 않음)* |
| 400 | `INVALID_VERIFICATION_TOKEN` | 이메일 인증 토큰이 없거나 만료 — 2026-11-09 |
| 400 | `INVALID_RESET_TOKEN` | 비밀번호 재설정 토큰이 없거나 만료 — 2026-11-09 |
| 403 | `EMAIL_NOT_VERIFIED` | 사장님(User) 로그인 시도인데 이메일 인증 전 — 2026-11-09 |
| 409 | `PASSWORD_RESET_COOLDOWN` | 사장님/매니저가 같은 직원에게 재설정 메일을 60초 안에 또 보내려 함 — 2026-11-09 |
| 401 | `LOGIN_FAILED` | 이메일 또는 비밀번호 불일치 (구분 안 함) |
| 401 | `INVALID_TOKEN` | 토큰 없음/변조 |
| 401 | `EXPIRED_TOKEN` | Access 만료 → 재발급 필요 |
| 401 | `REFRESH_TOKEN_REUSED` | 이미 로테이션되어 폐기된 refresh_token 재사용 → 탈취 의심, 해당 유저 세션 전체 무효화 |
| 403 | `ACCESS_DENIED` | 역할 권한 부족 |
| 403 | `FORBIDDEN_SHOP_ACCESS` | 타 매장 리소스 접근 *(정의만 되어있고 아직 던지는 곳 없음)* |
| 404 | `USER_NOT_FOUND` / `SHOP_NOT_FOUND` / `STAFF_NOT_FOUND` / `SERVICE_NOT_FOUND` / `CUSTOMER_NOT_FOUND` / `BOOKING_NOT_FOUND` / `CONSULTATION_NOT_FOUND` | |
| 409 | `EMAIL_DUPLICATED` | 이메일 중복 |
| 409 | `SLUG_DUPLICATED` | 매장 slug 중복 (현재는 서버가 자동 생성하는 값이라 실질적으로 발생 안 함) |
| 409 | `CUSTOMER_PHONE_DUPLICATED` | 같은 매장 내 고객 전화번호 중복 |
| 409 | `BOOKING_TIME_CONFLICT` | 담당자/고객 시간대 겹침 — 예약을 만들거나 고치려는데 **예약 또는 상담**과 겹치면(상담↔예약 교차 검사, 2026-10-11) 던짐. 동적 메시지(담당자명/고객명 + 겹치는 시간대 + 충돌 대상이 "예약"/"상담" 중 뭔지) |
| 409 | `BOOKING_PAYMENT_CONFIRMED` | 결제 확인된(`paid`/`unpaid`) 예약은 삭제 불가 (수납 삭제로 먼저 리셋 필요) |
| 409 | `BOOKING_NOT_REFUNDABLE` | 환불할 결제 내역이 없음(결제 확인 전, 또는 결제 금액·크레딧 둘 다 0) — 2026-10-10 |
| 409 | `BOOKING_ALREADY_REFUNDED` | 이미 환불된 예약/그룹 재환불 시도 — 2026-10-10 |
| 409 | `BOOKING_GROUP_REFUND_NOT_SUPPORTED` | 그룹에 **예약이 2개 이상** 묶여있는데 단건 환불 엔드포인트(`POST /bookings/{id}/refund`)로 호출 — 그룹은 전용 엔드포인트(6-2장) 사용 — 2026-10-10, 조건 2026-10-13 수정(6-1장 "단건도 항상 그룹을 가짐" 참고) |
| 409 | `BOOKING_REFUND_EXCEEDS_PAID` | 환불 요청 금액 합계가 실제로 받은 결제 금액을 초과 — 2026-10-10 |
| 409 | `CONSULTATION_TIME_CONFLICT` | 상담자/고객 시간대 겹침 — 상담을 만들거나 고치려는데 **상담 또는 예약**과 겹치면 던짐(교차 검사) — 2026-10-11 |
| 409 | `CONSULTATION_HAS_BOOKINGS` | 이 상담에서 생성된 예약(`consultation_id`로 연결)이 있어 삭제 불가 — 2026-10-11 |
| 404 | `PHOTO_NOT_FOUND` | 존재하지 않는(또는 이미 삭제된) 시술 사진 — 2026-10-13 |
| 400 | `FILE_TOO_LARGE` | 업로드 파일이 10MB 초과 — 2026-10-13 |
| 409 | `INVALID_STATUS_TRANSITION` | 허용되지 않은 상태 전이 *(상태 전이 API 미구현이라 아직 안 씀)* |
| 409 | `SERVICE_STILL_ACTIVE` | 활성 상태인 서비스는 삭제 불가 (비활성화 먼저 필요) |
| 409 | `STAFF_STILL_ACTIVE` | 활성 상태인 직원은 삭제 불가 (비활성화 먼저 필요) |
| 404 | `CUSTOMER_MEMBERSHIP_NOT_FOUND` / `MEMBERSHIP_PLAN_NOT_FOUND` | 9장 |
| 409 | `MEMBERSHIP_PLAN_STILL_ACTIVE` / `MEMBERSHIP_PLAN_INACTIVE` | 9장 |
| 409 | `MEMBERSHIP_EXPIRED` / `MEMBERSHIP_NO_REMAINING` / `MEMBERSHIP_SERVICE_MISMATCH` | 9장 — 예약 결제에서 회원권 차감 시 |
| 404 | `CUSTOMER_SUBSCRIPTION_NOT_FOUND` / `CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND` / `SUBSCRIPTION_PLAN_NOT_FOUND` | 10장 |
| 409 | `SUBSCRIPTION_PLAN_STILL_ACTIVE` / `SUBSCRIPTION_PLAN_INACTIVE` | 10장 |
| 409 | `SUBSCRIPTION_EXPIRED` / `SUBSCRIPTION_NO_REMAINING` / `SUBSCRIPTION_SERVICE_MISMATCH` | 10장 — 예약 결제에서 구독 차감 시 |
| 422 | `CUSTOMER_BLACKLISTED` | 블랙리스트 고객 예약 *(예약 생성 시 블랙리스트 체크 아직 안 함)* |
| 500 | `INTERNAL_ERROR` | 서버 오류 |

### 나중에 할 일 (2026-09-27 기준, 지금은 보류)

- **이메일 기반 계정 인증 + 비밀번호 찾기** (2026-11-02 기록): 사장님 회원가입 시 이메일 소유
  확인(인증 메일 링크/코드), 그리고 "비밀번호를 잊어버렸어요" 셀프서비스 플로우(재설정 링크
  이메일 발송 → 클릭 → 새 비밀번호 입력) 둘 다 구조상 추가 가능(랜덤 토큰 발급 → 이메일 발송 →
  토큰 검증 후 처리, 패턴은 동일). 코드 자체보다 **이메일 발송 인프라가 아예 없는 게 실질적인
  걸림돌** — 이미 AWS S3를 쓰고 있어서 AWS SES가 제일 자연스러운 선택지지만, SES는 가입 직후
  "샌드박스 모드"라 미리 등록한 주소로만 보낼 수 있고 실제 임의의 이메일로 보내려면 AWS에
  프로덕션 액세스를 신청해서 승인받아야 함(보통 하루~며칠 소요) + 도메인 인증(SPF/DKIM) 권장.
  Resend/SendGrid 등 서드파티도 비슷한 수준의 사전 셋업이 필요. 당장은 범위 밖, 나중에 착수.
  - **OWNER 계정 비밀번호 분실** 문제도 같이 걸림: 직원(ShopUser)은 위에 사장님/매니저가 있어
    "관리자가 직접 새 비번 설정"으로 풀 수 있지만, OWNER는 위에 아무도 없어서 이 방식이 안 통함.
    플랫폼 관리자(`SUPER_ADMIN`/`ADMIN`) 콘솔에서 사장님 계정 비밀번호를 초기화해주는 안을
    논의했으나 **이것도 아직 미구현** — 이메일 인증/비밀번호 찾기 작업 착수할 때 같이 재검토하기로
    함(2026-11-02).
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
  - `visit_count`/`last_visited_at`: **결제 금액이 아니라 결제 확인(체크아웃) 여부 기준**
    (`payment_confirmed_at`이 `null → 값 있음`으로 바뀌면 +1·갱신, 반대로 돌아가면 -1).
    처음엔 "결제 금액이 0→양수로 바뀌면 +1"로 했었는데, 그러면 0원으로 결제 확인한(전액
    미수금) 손님은 실제로 방문했는데도 방문 횟수에 안 잡히는 버그가 있어서 기준을 바꿈
    (2026-10-01).
  - `cancel_count`/`no_show_count`: 상태가 취소/노쇼로 바뀌면 +1, 그 반대로 돌아가면 -1.
  - `unpaid_amount`/`unpaid_count`: 증감이 아니라 매번 그 고객의 취소/노쇼 아닌 예약 중
    **`payment_confirmed_at`이 찍힌(결제 확인을 거친) 예약만** 다시 훑어서 재계산
    (2026-10-01부터 — 그 전엔 결제 확인 여부와 무관하게 취소/노쇼만 아니면 다 포함해서,
    아직 시술도 안 한 확정 예약까지 미수금으로 잡히는 문제가 있었음). 각 예약의
    `총액-할인-결제액` **원값(음수 가능)을 전부 더한 뒤 합계만 0으로 클램프**해서, 한
    예약의 초과 결제가 같은 고객의 다른 미수금을 상쇄하도록 함(예약 단위로 먼저 클램프해서
    더하면 초과분이 그냥 사라지는 버그가 있었음 — 발견하고 바로 고침). `unpaid_count`는
    예약 단위로 클램프된 값이 0보다 큰, 결제 확인된 예약의 개수.
  - 예약 생성 시점에도 `recalculateUnpaidStats`를 호출하지만, 새 예약은 아직 결제 확인
    전이라 바로 미수금에 잡히진 않음 — 결제 확인을 눌러야(0원이어도) 비로소 집계에 들어감.
- **직원 여러 명이 동시에 쓸 때의 동시성 문제 (2026-09-29 조사)**: 아래 세 가지, 지금은 발생 확률이
  낮아서(같은 예약/시간대를 밀리초 단위로 동시에 건드려야 함) 보류.
  - **웹소켓이 프론트에만 있고 백엔드엔 없음**: 프론트 `useBookingSocket`이 `/ws?shop_id=`로
    접속해서 다른 사람이 예약을 바꾸면 실시간으로 목록을 새로고침하게 되어 있는데, 백엔드엔
    이 엔드포인트가 아예 구현돼 있지 않음(관련 의존성/핸들러 없음). 그래서 지금은 직원 A가
    예약을 바꿔도 직원 B 화면엔 자동으로 안 보이고, B가 뭔가 조작하거나 날짜를 이동하는 등
    새로 fetch가 일어나야만 반영됨. 직원이 2명 이상인 매장에서는 실사용에 영향이 있을 수 있어서
    이 항목만 먼저 처리할 수도 있음.
  - ~~예약 생성 시 시간 겹침 체크가 SELECT 후 INSERT라 race condition 있음~~ →
    **2026-12-13 해결**: 겹침 체크 직전에 `ShopUserRepository.findByIdForUpdate()` /
    `CustomerRepository.findByIdForUpdate()`(`@Lock(PESSIMISTIC_WRITE)`)로 담당자·고객 행을
    잠가서 "겹침 조회 → 저장" 구간을 트랜잭션 단위로 직렬화함. 기존 Booking 행을 잠그는 방식
    (`SELECT ... FOR UPDATE`)은 INSERT-INSERT 레이스(둘 다 아직 존재하지 않는 새 예약이라 잠글
    대상 자체가 없음)엔 못 쓰므로, 항상 존재하는 담당자/고객 행을 뮤텍스로 삼는 방식을 택함.
    `BookingService`(`createSingleBooking`/`updateBooking`)와 `ConsultationService`
    (`createConsultation`/`updateConsultation`)가 같은 행을 잠그므로 예약↔상담 교차 겹침 체크도
    같이 직렬화됨. PostgreSQL `EXCLUDE` 제약도 검토했으나, 예약↔상담처럼 테이블을 넘나드는
    교차 겹침 규칙은 단일 테이블 제약만으로 표현이 안 돼서 보류.
    재현/회귀 테스트는 `ConsultationConcurrencyTest`(고객 10명이 같은 상담자·같은 시간대에 동시
    생성 시도 → 정확히 1개만 성공)로 작성함 — `BookingService.createBooking()`이 아니라
    `ConsultationService.createConsultation()`으로 테스트한 이유: Booking 쪽은 "매장+날짜별
    예약번호 발급"(`booking_number_counters` UPSERT)이 겹침 체크보다 먼저 일어나서, 그 UPSERT
    자체가 우연히 같은 매장·같은 날짜의 모든 생성 요청을 이미 직렬화해버려 이 락 없이도 테스트가
    거의 항상 통과함(직접 확인함) — 번호 발급 절차가 없는 상담 쪽이 이 락의 효과를 깨끗하게
    증명함. 락을 빼고 돌리면 10개 중 전부(10/10)가 동시에 성공해버리는 것까지 직접 확인.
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
- **회원권(실제론 두 종류)**: 조사해보니 "회원권"이 하나가 아니라 ① **토탈회원권**(금액형,
  특정 서비스에 안 묶이고 아무 시술에나 쓰는 선결제 — 사실상 지금 만든 범용 크레딧과 거의 같은
  개념, 유효기간만 빠짐)과 ② **횟수제 회원권**("발관리 6회권"처럼 특정 서비스에 묶여서 정해진
  횟수만큼 차감, 보통 낱개 결제보다 할인가) 두 가지였음. 둘 다 유효기간 관리가 필요함.
  - ~~크레딧 잔액 변동 이력이 안 남음~~ → **2026-10-02 1단계 해결**: `credit_transactions`
    테이블(V7) 추가, `BookingService.logCreditChange()`가 결제 처리/예약 삭제로 크레딧 잔액이
    바뀔 때마다 한 줄씩 남김(적립/사용 구분, 그 시점 잔액 스냅샷 포함). `GET
    /customers/{id}/credit-transactions`로 조회 가능(아직 프론트 UI는 없음 — 고객 상세
    "회원권" 탭 만들 때 같이 노출 예정).
  - **2단계 — 횟수제 회원권 신규 구축** → **2026-10-02 해결**: `membership_plans`(상품) +
    `customer_memberships`(고객이 산 회원권, 타입[금액형/횟수형], 서비스(횟수형만 필수),
    총액/총횟수, 남은액/남은횟수, 구매일, 유효기간) + `membership_transactions`(장부,
    credit_transactions와 같은 패턴) 테이블 구축. 범용 크레딧(`customers.credit_amount`)과는
    완전히 분리된 별도 구조(9장 참고).
  - **3단계 — 예약 결제에서 회원권 차감** → **2026-10-02 해결**: `POST /bookings/{id}/payments`에
    `use_membership_id` 추가(V10, `bookings.membership_id`/`membership_delta`). 결제 모달의
    "카드/현금/계좌이체/선결제 차감" 옆에 "회원권 차감" 추가(3장 참고).

---

## 1. Auth `[구현됨: 전체]`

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
  "shop_user_id": "uuid",
  "user_id": "uuid",
  "email": "owner@vela.com",
  "name": "김사장",
  "role": "OWNER",
  "shop_id": "uuid"
}
```

> **변경(2026-11-09)**: 이메일 인증 전엔 로그인 자체를 막기로 하면서, **가입 응답에 더 이상
> `access_token`/`refresh_token`이 없습니다**(원래 설계는 가입 즉시 자동 로그인이었음) — 대신
> 인증 메일을 바로 발송하고(`EmailService.sendVerificationEmail`, AWS SES), 프론트는 이 응답을
> 받으면 "인증 메일을 보냈어요" 안내만 보여주고 로그인 화면으로 보냅니다. 아래 `POST
> /auth/verify-email`로 인증을 마쳐야 `POST /auth/login`이 통과합니다.

에러: `EMAIL_DUPLICATED`

> **2026-11-24 추가**: 매장/OWNER `ShopUser` 생성 직후, **구독(`shop_subscriptions`) 행도
> 자동으로 함께 생성**합니다. 플랜 관리 화면에서 "기본 구독"으로 지정해둔 플랜(`plans.is_default`,
> 많아야 1개)이 있으면 그 플랜을 바로 배정하고 구독 상태를 `active`로, 없으면 플랜 없이
> `trialing` 상태만 만듭니다(둘 다 `billing_cycle=monthly` 기본값). 이게 있어야 "구독
> 관리"(12-2장) 화면에 신규 가입 매장이 빠짐없이 나타남 — 이 로직이 생기기 전(V9/V10
> 마이그레이션 직후) 가입한 매장은 구독 행 자체가 없는 갭이 있었는데, 기존 매장은 V9가
> 일괄 백필했고 그 이후 가입자부터는 이 로직이 커버함.

---

### `GET /auth/check-email?email=` (인증 불필요) — 신규, 원 설계엔 없던 엔드포인트

가입 폼/직원 추가 폼에서 "중복확인" 버튼용. 이메일 형식 자체가 잘못되면 `400 INVALID_INPUT`.

Response `200`
```json
{ "exists": true }
```

---

### `POST /auth/login` (인증 불필요)

> **변경(2026-10-19)**: 한 사람이 알바처럼 **여러 매장에 동시에 소속**될 수 있게 되면서(아래
> "직원 매장 겸직" 참고), `MANAGER`/`STAFF`는 "유저 → 매장"으로 거슬러 올라가는 방식(기존
> `AuthService.resolveShop()`)이 더 이상 안전하지 않음 — 매장을 하나로 특정할 수 없어짐.
> 그래서 직원 로그인은 **매장 코드(`shop_slug`)로 매장을 먼저 정하고, 그 매장 소속 중 이
> 유저가 맞는지 확인**하는 순서로 바뀜. `OWNER`는 매장을 하나만 소유하므로(`shops.owner_id`)
> 그대로 소유자 기준 조회, `shop_slug` 없이도 로그인 가능.

Request
```json
{ "email": "owner@vela.com", "password": "Password123!", "as_staff": false, "shop_slug": "ccfc67c597" }
```
> **변경(2026-10-25)**: `as_staff`(필수, `Boolean`)를 추가했습니다. 예전엔 `shop_slug`가
> 비어있는지만 보고 사장님/직원 탭을 추론했는데, "직원 탭인데 매장코드를 안 적은 요청"이
> 프론트 검증(클라이언트 측 체크)을 우회하면 그냥 사장님 로그인 경로로 새버리는 구멍이
> 있었음(사용자가 로그인 흐름을 추론만으로 직접 발견). 이제 프론트가 어느 탭에서 보낸
> 요청인지 명시적으로 알려주고, 백엔드가 그 값만으로 직접 판단합니다 — `as_staff: true`인데
> `shop_slug`가 없으면 `400 INVALID_INPUT`으로 명확히 막힘.

`shop_slug`는 `as_staff: false`(사장님)면 생략 가능(보내도 무시됨), **`as_staff: true`(직원)는
필수** — 없으면 `400 INVALID_INPUT`, 있어도 매장/계정이 안 맞으면 `401 LOGIN_FAILED`(틀린 이유는
구분해서 안 알려주는 기존 관례와 동일). 매장 코드는 `GET /shop/settings`의 `slug` 필드로
사장님이 확인해서 직원에게 공유함(10자리 영숫자, 2장 참고).

> **변경(2026-11-09)**: `as_staff: false`(사장님) 로그인은 비밀번호까지 맞아도 **이메일 인증
> 전이면 `403 EMAIL_NOT_VERIFIED`**로 막힙니다(아래 "이메일 인증" 참고). `as_staff: true`(직원)는
> 이메일 인증 개념이 아예 없어서 이 체크 자체가 없습니다 — `ShopUser`는 사장님/매니저가 직접
> 계정을 만들어주는 방식이라 본인 소유 이메일인지 확인할 필요가 없다고 판단.

Response `200`
```json
{
  "shop_user_id": "uuid",
  "user_id": "uuid",
  "name": "김사장",
  "email": "owner@vela.com",
  "role": "OWNER",
  "shop_id": "uuid",
  "shop_name": "벨라 헤어",
  "access_token": "eyJ...",
  "refresh_token": "eyJ...",
  "picture_url": "https://...s3...presigned...(nullable, 1시간 유효)"
}
```
> **변경(2026-10-25)**: JWT 주체(subject)가 `user_id`에서 `shop_user_id`로 바뀌었습니다(1-1장
> 각주의 `User`/`ShopUser` 분리 참고) — 모든 세션에 예외 없이 존재(직원은 `User`가 없어서
> `user_id`가 `null`). `shop_user_id`를 응답에 추가한 게 이 변경의 일부입니다.

`role`은 전역 `User.role`이 아니라 **이 매장에서의 `ShopUser.role`** — 같은 사람이 매장마다
역할이 다를 수 있음(예: A매장은 `MANAGER`, B매장은 `STAFF`). `POST /auth/reissue`도 매번
다시 조회해서 반영(로그인 이후 역할이 바뀌었을 수 있으므로).

비활성(퇴사) 처리된 `shop_users` 행이면 `401 LOGIN_FAILED`.

에러: `401 LOGIN_FAILED` (이메일/비번/매장코드 중 뭐가 틀렸는지 구분하지 않음)

> **직원 매장 겸직(멀티샵) 지원(2026-10-19)**: `shop_users.id`가 애초에 유니크 UUID이고
> `UNIQUE(shop_id, user_id)` 제약도 "같은 유저가 다른 매장에 또 소속되는 것"을 막지 않으므로,
> `users.email`은 그대로 전역 유니크를 유지하면서(한 사람 = 한 계정/비밀번호) 여러 매장에 걸친
> 겸직을 지원함. `POST /staff`(직원 등록) 시 이메일이 이미 존재하면 더 이상 바로
> `EMAIL_DUPLICATED`로 막지 않고, **이 매장에는 아직 소속이 아닌지**만 확인 — 아니면(이미
> 이 매장 소속) 진짜 중복, 맞으면 기존 계정(비밀번호도 그대로 유지, 요청에 담긴 비밀번호는
> 무시)에 이 매장 소속(`ShopUser`)만 새로 추가. `refresh_tokens`에 `shop_id` 컬럼이 추가되어
> (`V2__add_shop_id_to_refresh_tokens.sql`) 로그인 시점에 고른 매장을 토큰에 같이 저장 —
> `POST /auth/reissue`가 매장을 다시 추측하지 않고 그 값을 그대로 재사용함(재발급 시점엔
> 더 이상 "유저당 매장 하나"를 가정할 수 없으므로).

---

### `POST /auth/reissue` (인증 불필요)

Request `{ "refresh_token": "eyJ..." }`
Response `200` `{ "access_token": "eyJ...", "refresh_token": "eyJ..." }`

Refresh 토큰 로테이션. 이미 사용된 토큰 재사용 시 `401 REFRESH_TOKEN_REUSED` + 해당 유저 전체 세션 무효화.

---

### `POST /auth/logout` `[구현됨]` (2026-10-18)

인증 필요. Response `204` (바디 없음)

로그인한 사용자(JWT에서 추출)의 refresh_token을 전부 폐기(`refreshTokenRepository.
revokeAllByUserId()`, reissue 재사용 탐지 때 쓰는 것과 동일한 메서드 재사용). 이후 그 토큰들로
`/auth/reissue`를 시도하면 `401 REFRESH_TOKEN_REUSED`. 프론트 `lib/auth.ts`의 `logout()`이 이미
이 경로를 호출하고 있었는데(실패해도 무시하고 로컬 정리만 하던 상태) 이번에 백엔드가 생기면서
실제로 서버 세션도 같이 끊어짐.

> **`GET /auth/me`(whoami) 삭제됨(2026-10-18)**: 원래 설계는 토큰만 들고 새로고침했을 때 서버에
> "내가 누군지" 재확인하는 용도였는데, 실제로는 로그인 응답을 통째로 `authStore`(zustand,
> localStorage persist)에 저장해서 새로고침해도 로컬 값을 그대로 쓰는 방식을 택해 애초에
> 필요가 없어짐(프론트에서 호출하는 곳 자체가 없었음). 로그인한 사용자 자신의 정보 조회/수정
> 자체는 아래 "1-1. User(내 정보)"의 `GET /users/me`로 실제 구현됨 — 응답 모양이 다름
> (shop_id/shop_name 대신 phone/picture_url 포함, 매장 컨텍스트가 아니라 순수 계정 정보).

---

### 이메일 인증 + 비밀번호 찾기 `[구현됨: 전체]` — 신규 (2026-11-09)

> 사장님(User) 전용. 직원(ShopUser)은 이메일 인증 개념이 없고, 비밀번호 분실 시 셀프서비스가
> 아니라 **사장님/매니저가 대신 재설정 메일을 보내줌**(5장 `POST /staff/{id}/reset-password`
> 참고) — 아래 `POST /auth/reset-password` 한 엔드포인트를 양쪽이 공유함(토큰이 전역에서
> 유일한 식별자라 어느 테이블 소속인지 안 가리고 `User`→`ShopUser` 순서로 찾아봄).
>
> 메일 발송은 AWS SES(`EmailService`, `software.amazon.awssdk:ses`) — 실패해도 예외를 던지지
> 않고 로그만 남겨서, SES 장애가 가입/비밀번호 찾기 자체를 막지 않게 함. 인증/재설정 토큰은
> DB에 새 컬럼을 추가하는 대신 전부 `UUID 2개를 이어붙인 32자리` 랜덤 문자열(`generateToken()`).
> 재발송 버튼 연타로 메일이 스팸처럼 여러 통 나가는 걸 막기 위해 **60초 쿨다운**이 있는데,
> "언제 발급했는지"를 저장하는 새 컬럼 없이 `만료시각 − 유효기간`으로 역산해서 판단합니다.

### `POST /auth/verify-email` (인증 불필요)

가입 메일의 인증 링크(`{FRONTEND_BASE_URL}/verify-email?token=...`)를 클릭하면 프론트가 이 토큰을
그대로 실어 호출. 유효기간 **24시간**.
```json
{ "token": "..." }
```
Response `200`(빈 데이터). 에러: `400 INVALID_VERIFICATION_TOKEN`(토큰이 없거나 만료).

### `POST /auth/resend-verification` (인증 불필요)

인증 메일을 다시 받기(로그인 페이지의 "인증 메일 다시 받기" 링크용).
```json
{ "email": "owner@vela.com" }
```
Response `200`(빈 데이터, 항상 성공처럼 응답) — **존재하지 않는 이메일/이미 인증된 이메일이어도
조용히 끝남**(가입 여부를 추측할 수 있는 단서를 주지 않기 위함). 60초 쿨다운에 걸려도 에러
없이 조용히 무시(같은 이유 — 셀프서비스 플로우라 "쿨다운이다"라는 정보조차 안 줌, 아래
사장님이 직원에게 보내는 경우와는 다른 원칙).

### `POST /auth/forgot-password` (인증 불필요)

로그인 페이지의 "비밀번호를 잊으셨나요?" → 이메일 입력.
```json
{ "email": "owner@vela.com" }
```
Response `200`(빈 데이터, 위와 같은 이유로 항상 성공처럼 응답 + 쿨다운도 조용히 무시). 유효기간
**60분**.

### `POST /auth/reset-password` (인증 불필요)

재설정 메일의 링크(`{FRONTEND_BASE_URL}/reset-password?token=...`)에서 새 비밀번호 입력 후 제출.
사장님(User)/직원(ShopUser) 공용 — 토큰으로 어느 쪽인지 자동 판별.
```json
{ "token": "...", "new_password": "newPassword123!" }
```
`new_password`는 8자 이상. Response `200`(빈 데이터). 성공 시 **그 계정의 모든 refresh token을
무효화**(비밀번호 변경과 동일한 보안 패턴, `PATCH /users/me/password`와 같은 원칙) — 재로그인
필요. 에러: `400 INVALID_RESET_TOKEN`(토큰이 없거나 만료).

---

## 1-1. User — 내 정보(마이페이지) `[구현됨: 전체]`

헤더 "내 계정" 드롭다운 → 마이페이지(`/owner/my-page`)에서 씀. 매장(Shop) 정보가 아니라 로그인한
`User` 개인의 이름/연락처/비밀번호/프로필 사진만 다룸 — 2장의 매장 설정과는 완전히 별개 도메인.

### `GET /users/me`

Response `200`
```json
{
  "user_id": "uuid",
  "email": "owner@vela.com",
  "name": "김사장",
  "phone": "01012345678",
  "role": "OWNER",
  "picture_url": "https://...s3...presigned...(nullable, 1시간 유효)"
}
```

### `PATCH /users/me`

Request `{ "name": "김사장", "phone": "01012345678" }` → Response `200` (위와 동일 모양)

### `PATCH /users/me/password`

Request `{ "current_password": "...", "new_password": "..." }` (8자 이상) → Response `200` (빈 데이터)

에러: `400 INVALID_CURRENT_PASSWORD`

> **변경(2026-11-02)**: 성공 시 이 계정의 모든 refresh token을 무효화합니다(`logout()`과 동일한
> `revokeAllByShopUserId` 재사용) — 탈취된 세션이 있었다면 비밀번호 변경 순간 같이 끊김. 지금 요청을
> 보낸 세션도 예외 없이 끊기므로, 프론트는 성공 응답을 받으면 바로 로그아웃 처리(`signOut()`)하고
> 다시 로그인하라고 안내합니다 — `PATCH /staff/me/password`(5장 `STAFF-09`)도 동일.

### `GET /users/me/avatar-presets`

기본 제공 프로필 사진 목록 — DB 테이블 없이 S3 `profile-image/default/` 폴더를 요청마다 그대로
나열(`listObjectsV2`)해서 만듦. 이미지만 올리고 내리면 코드 변경 없이 목록이 바뀜(관리자가 직접
S3에 넣어둔 상태, 2026-10-18 기준 3장). 나중에 순서/노출 제어나 메타데이터가 필요해지면
`avatar_presets` 테이블로 승격 예정 — 아직 안 함.

Response `200`
```json
[{ "key": "profile-image/default/gorani-1.png", "url": "https://...presigned..." }, ...]
```

### `PATCH /users/me/avatar`

기본 제공 이미지 중 하나를 선택. Request `{ "key": "profile-image/default/gorani-1.png" }` →
Response `200`(`GET /users/me`와 동일 모양). `key`가 `profile-image/default/`로 시작하지 않으면
`400 INVALID_INPUT`(다른 사용자의 비공개 사진 키를 넣는 것 방지).

### `POST /users/me/avatar` (multipart)

직접 업로드. `file` 파트 하나(jpg/png/webp, 10MB 이하) → Response `200`(동일 모양). 이전에 직접
올렸던 사진이 있으면 교체 시 S3에서 자동 삭제(기본 제공 이미지는 공유 자산이라 안 지움).

> **참고**: `POST /auth/login` 응답에도 `picture_url` 필드가 추가되어, 로그인 시점부터 바로
> 반영됩니다(헤더/사이드바 아바타).

---

## 2. Shop `[구현됨: 기본 정보/사업자 정보]`

> **변경**: 영업시간(`shop_hours`)/휴무일(`shop_holidays`) 관리 기능은 스펙에서 완전히 뺐습니다.
> 지금은 사장님/직원이 내부에서 직접 예약을 입력하는 구조라, 시스템이 "영업시간 밖" 예약을
> 막아줄 필요가 약하다고 판단했습니다 (외부 고객이 직접 예약하는 페이지가 생기면 그때 다시
> 검토). 테이블(`shop_hours`, `shop_holidays`)도 `V1__init.sql`에서 제거했고, 관련 에러코드
> `SHOP_CLOSED`도 뺐습니다. `POST`/`DELETE /shop/holidays` 설계와 프론트 `settings.api.ts`의
> 호출 함수(`upsertHoliday`/`deleteHoliday`, 실제로 어느 화면에서도 호출 안 하던 죽은 코드)도
> 2026-10-18에 같이 정리(아래 엔드포인트 목록·프론트 코드에서 제거).
>
> **변경(2026-10-18)**: 원 설계였던 `GET`/`PATCH /shops/me`(shop_id/name/slug/phone/address/
> slot_interval)는 완전히 폐기하고, 대신 실제 구현을 그동안 프론트가 불러오던 경로
> `/shop/settings`에 맞춰 새로 만들었습니다. `slot_interval`(예약 슬롯 간격)은 어디서도 안 쓰여서
> 화면·컬럼 둘 다 제거. "기본 정보"(매장명/전화번호/주소)와 "사업자 정보"(사업자등록번호/
> 대표자명/사업장주소/사업자등록증 파일)를 화면처럼 별도 섹션·별도 엔드포인트로 나눔.

### `GET /shop/settings`

조회는 전체 역할. Response `200`
```json
{
  "shop_id": "uuid",
  "name": "벨라 헤어",
  "phone": "051-123-4567",
  "address": "부산시 ...",
  "business_registration_number": "123-45-67890",
  "business_owner_name": "김사장",
  "business_address": "부산시 ...",
  "business_document_url": "https://...presigned...(nullable, 1시간 유효)",
  "business_document_type": "image | pdf (nullable)",
  "plan_name": "테스트 플랜 (nullable — 플랜 자체가 없으면 null)",
  "max_staff": "2 (nullable — plan_name도 null이면 무제한, plan_name은 있는데 이 값만 null이면 0/무제한 아님)",
  "max_photo_per_session": "3 (nullable — max_staff와 같은 규칙, 단 plan_name 있는데 null이면 0/업로드 불가)"
}
```
**2026-11-24 추가** — 플랜 한도 노출용 3개 필드. `plan_name`이 `null`이면 플랜 자체가 없어서
`max_staff`/`max_photo_per_session` 둘 다 무제한으로 봐야 함(기존에 플랜 개념이 없던 매장을
안 깨뜨리기 위한 설계). `plan_name`이 있는데 `max_staff`/`max_photo_per_session` 개별 값이
`null`이면 그 항목만 0을 의미함 — **두 null의 의미가 다르므로 `plan_name`의 존재 여부로
먼저 구분해야 함**(숫자만 보면 "플랜 없어서 무제한"인지 "플랜은 있는데 0"인지 구분 불가).
`StaffService`/`BookingPhotoService`의 서버 측 제한과 동일한 값을 그대로 노출해서, 화면에서
미리 한도를 보여주고 다 찼을 때 버튼을 비활성화할 수 있게 함(12-1장 참고). 이전까지는
SUPER_ADMIN 전용 관리자 API에만 플랜 정보가 있어서 일반 매장 세션(OWNER/MANAGER/STAFF)이 자기
매장의 한도를 알 방법이 아예 없었음 — 이 엔드포인트가 그 유일한 통로.

### `PATCH /shop/settings` — `OWNER`

기본 정보(매장명/전화번호/주소)만. Request `{ "name": "...", "phone": "...", "address": "..." }`
→ Response `200`(위와 동일 모양)

### `PATCH /shop/settings/business` — `OWNER`

사업자 정보 텍스트 필드만(파일 제외). Request
```json
{ "business_registration_number": "...", "business_owner_name": "...", "business_address": "..." }
```

### `POST /shop/settings/business-document` (multipart) — `OWNER`

사업자등록증 업로드. `file` 파트 하나(jpg/png/pdf, 10MB 이하) → Response `200`(동일 모양). 기존
파일이 있으면 교체 시 S3에서 자동 삭제. `business_document_type`은 PDF면 `"pdf"`, 그 외(jpg/png)는
`"image"`로 응답에 채워짐(확장자 기준 판별).

### `DELETE /shop/settings/business-document` — `OWNER`

사업자등록증 삭제. Response `200`(`business_document_url`/`type`이 `null`로 돌아옴)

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

> **변경(2026-11-04)**: `is_active`를 `true → false`로 바꾸면(활성→비활성 전환 시에만), 이
> 서비스를 연결 서비스로 쓰는 **활성 상태의 횟수형(COUNT) 회원권 상품**을 전부 연쇄적으로
> 비활성화합니다 — 서비스가 사라졌는데 그 회원권이 계속 팔리는 걸 막기 위함. 이미 이 회원권을
> 구매한 고객의 잔여 횟수는 영향 없음(`CustomerMembership`이 구매 시점 서비스를 별도 FK로
> 들고 있어 그대로 유효). 그 외의 전환(비활성 유지, 비활성→활성)은 회원권 상품을 건드리지 않음.
>
> **추가(2026-11-06)**: 같은 전환에서, 이 서비스를 **구성 항목으로 포함한 활성 구독 상품**도
> 연쇄적으로 비활성화합니다 — 구독은 상품 1개에 항목이 여러 개라, 그중 이 서비스를 쓰는 항목이
> 하나라도 있으면 그 상품 전체가 비활성화돼요(부분 비활성 아님, §10 `PATCH
> /subscription-plans/{planId}` 참고). 같은 상품에 이 서비스를 쓰는 항목이 여러 개여도 상품은
> 한 번만 비활성화됨(중복 제거).

### `DELETE /services/{serviceId}` — `OWNER`, `MANAGER`

> **변경**: 하드 삭제이긴 하지만 실제로는 `is_deleted=true` 소프트 삭제로 처리해서
> `booking_services`에 남은 스냅샷(`name`/`price_at_booking`)으로 이력은 보존됩니다.
> **`is_active=true`(활성) 상태인 서비스는 삭제할 수 없고, 먼저 비활성화해야 합니다** —
> 실수로 운영 중인 서비스를 지워버리는 걸 막기 위한 가드. 위반 시 `409 SERVICE_STILL_ACTIVE`.

에러: `SERVICE_NOT_FOUND`, `SERVICE_STILL_ACTIVE`(활성 상태에서 삭제 시도)

---

## 4. Customer `[구현됨: 목록/생성/수정/삭제/블랙리스트/예약 이력/수납 이력]`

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
    "refund_count": 0,
    "unpaid_amount": 0,
    "unpaid_count": 0,
    "credit_amount": 0,
    "last_visited_at": "2026-05-10T14:00:00+09:00",
    "is_blacklisted": false,
    "blacklist_reason": null,
    "created_at": "2025-01-15T00:00:00+09:00"
  }
]
```
> 집계 필드(`visit_count`/`no_show_count`/`cancel_count`/`unpaid_amount`/`unpaid_count`/`last_visited_at`)는
> 예약 생성/수정/결제/삭제 시점마다 `BookingService`가 갱신합니다 (6장 "나중에 할 일" 중
> 2026-10-01 항목 참고). `credit_amount`(2026-10-02 추가)는 초과결제/선결제로 쌓인 범용 크레딧
> 잔액 — `POST /bookings/{id}/payments`의 `apply_credit_amount`로만 바뀝니다(6장 참고).
> `refund_count`(2026-10-13 추가, V29)는 환불된 예약 건수 — 단건 환불 1건당 +1, 그룹 환불은 그
> 그룹에 묶인 예약 수만큼(6-2장 `POST /bookings/{id}/refund`·`POST /booking-groups/{id}/refund`
> 둘 다에서 `Customer.recordRefund()` 호출) 증가만 하고 되돌리는 흐름은 없음(환불 자체가 터미널
> 상태라서). 이 컬럼이 생기기 전에 이미 환불돼있던 예약들은 마이그레이션에서
> `bookings.payment_status = 'refunded'` 건수로 고객별 백필함. `birth_date`/`gender`는 선택 입력.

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

### `GET /customers/{customerId}/credit-transactions` — `OWNER`, `MANAGER`, `STAFF` — 신규 (2026-10-02)

고객의 선결제 크레딧 잔액(`credit_amount`) 변동 장부를 최신순으로 반환. 페이지네이션 없음.
```json
[
  {
    "transaction_id": "uuid",
    "booking_id": "uuid",
    "amount": -10000,
    "balance_after": 30000,
    "note": "예약 결제에 선결제 잔액 사용",
    "created_at": "2026-10-02T10:30:00+09:00"
  }
]
```
`amount`는 양수=적립(잔액 증가), 음수=사용(잔액 감소). `balance_after`는 이 거래 직후 잔액이라 과거
거래를 다시 합산 안 해도 특정 시점 잔액을 바로 알 수 있음. `booking_id`는 그 예약이 나중에 삭제되면
`null`로 남음(`ON DELETE SET NULL`) — 장부 기록 자체는 안 지워짐.

> 왜 생겼나: `customers.credit_amount`는 지금 잔액만 있지 "왜 이 금액이 됐는지" 이력이 없어서,
> `BookingService.processPayment()`/`deleteBooking()`에서 크레딧 잔액이 실제로 바뀔 때마다
> `credit_transactions`에 한 줄씩 남기도록 함(`logCreditChange()`). 회원권(횟수제 포함) 작업
> 전에, 로그 가능한 구조부터 먼저 갖추기로 함 — "나중에 할 일" 참고.

에러: `CUSTOMER_NOT_FOUND`

### `GET /customers/{customerId}/bookings` — `OWNER`, `MANAGER`, `STAFF` — 2026-10-02 구현

해당 고객의 예약 전체(취소/노쇼 포함, 최근순). 페이지네이션 없음 — 원 설계는 `page`/`size` 쿼리를
받는 걸로 돼 있었지만, 다른 목록 API들처럼 전체를 반환하고 필터링은 프론트에서 하는 걸로 단순화함
(0장 페이지네이션 각주 참고). 응답 형태는 `GET /bookings`(6장)와 동일한 `BookingResponse` 배열.
수납 화면에서 "이 고객 미수금 예약이 뭐가 있지?"를 찾을 때 씀(실제 결제 처리는 그대로
`POST /bookings/{id}/payments`를 씀).

에러: `CUSTOMER_NOT_FOUND`

### `GET /customers/{customerId}/payment-history` — `OWNER`, `MANAGER`, `STAFF` — 신규 (2026-10-13)

고객 상세 모달의 "수납 이력" 탭용. `GET /bookings/payment-history`(6장)와 완전히 같은 그룹 합산
로직(그룹에 예약이 2개 이상일 때만 서비스별로 안 쪼개고 합침, 6-1장 참고)을 한 고객으로 좁혀서
반환 — `listPaymentHistoryForShop`에서 공용 로직을 `buildPaymentHistoryResponses()`로 뽑아
`listPaymentHistoryForCustomer`와 공유. 응답 형태는 `BookingResponse` 배열, 결제 확인을 한 번이라도
누른 예약만 결제 처리 시점 최근순.

고객 상세 모달에서 기존에 쓰던 가짜 엔드포인트(`GET /shop/customers/{id}/payments`, 실제로 구현된
적 없는 경로라 500 에러만 나던 프론트 목업 전용 코드)를 이걸로 교체.

에러: `CUSTOMER_NOT_FOUND`

### `POST /customers/{customerId}/credit` — `OWNER`, `MANAGER`, `STAFF` — 신규 (2026-10-02, `payments` 배열로 변경)

예약과 무관하게 "지금 N원 선결제로 충전"을 처리. 수납 화면의 "선결제 충전" 액션용 — 초과결제로
자동 적립되는 것과 달리, 직원이 명시적으로 충전 금액/결제수단을 입력해서 호출. 수납 화면이 카드+현금처럼
한 번에 여러 결제수단으로 나눠 내는 걸 지원하므로 단일 `amount`/`method` 대신 `payments` 배열로 받음
(booking 결제의 `PaymentLineItemRequest`, 3장 참고와 같은 모양, 최대 5줄 UI 제약은 프론트에서만 둠).
```json
{ "payments": [{ "method": "CARD", "amount": 60000 }, { "method": "CASH", "amount": 40000 }] }
```
충전 금액 = `payments` 합계. `credit_transactions`에는 합계 금액으로 한 줄 남기는데, `method`는
`payments`의 결제수단이 전부 같을 때만 그 값을 채우고 섞여 있으면 `null`(장부 한 줄로는 분할
결제수단을 다 담을 수 없어서 — 예약 결제 중 자동 적립/소비된 거래의 `method`가 `null`인 것과 같은 이유).
응답은 갱신된 `CustomerResponse`(4장).

에러: `CUSTOMER_NOT_FOUND`, `INVALID_INPUT`(`payments`가 비었거나, 줄의 `method` 값이 잘못됐거나, 금액이 0 이하)

### `GET /customers/credit-topups` — `OWNER`, `MANAGER` — 신규 (2026-10-14, 이번에 문서화 — 구현은 더 전에 돼 있었음)

"수납 이력" 화면의 "선결제 충전" 행 노출용 — 고객 하나가 아니라 **매장 전체**의 수동 충전
내역(위 `POST /customers/{id}/credit`로 만들어진 것만, `note = '선결제 충전'` 문자열 매칭)을
한 번에 반환. 예약 결제 중 자동으로 적립/소비되는 크레딧 조정(초과결제 적립 등)은 `note`가 달라서
제외됨. 페이지네이션 없음, 최근순.

매장 전체 입금 흐름이라 민감 정보로 보고 **STAFF는 제외**(6장 "수납 이력" 변경 메모 참고) —
STAFF가 수납 이력 화면을 열면 프론트가 이 쿼리 자체를 안 보내서 "선결제 충전" 행만 안 보이고
나머지(예약/회원권/구독 결제 내역)는 그대로 보임.

---

## 5. Staff `[구현됨: 전체]`

> **변경 1**: 원래 설계는 이메일 초대(초대 토큰 생성 → 이메일 발송 → 토큰으로 가입) 방식이었는데,
> 이메일 발송 인프라까지 갖추는 게 1인 개발 범위에 비해 너무 커서 뺐습니다. 대신 OWNER/MANAGER가
> 폼에서 이메일/비밀번호/이름/전화번호/역할을 직접 입력해서 계정을 바로 만듭니다.
> `staff_invites` 같은 테이블도 안 만들었고, 아래 "초대 흐름" 섹션 전체가 이 방식으로 대체됐습니다.
>
> **변경 2**: 활성/비활성 토글과 완전 삭제를 분리했습니다. `PATCH /staff/{id}`의 `is_active`로
> 퇴사(비활성화)/재입사(재활성화)를 토글하고, **완전 삭제는 별도 `DELETE /staff/{id}`**로 하되
> **비활성 상태인 직원만 삭제 가능**합니다(운영 중인 직원이 실수로 지워지는 걸 막기 위함).
> 활성 상태에서 삭제 시도하면 `409 STAFF_STILL_ACTIVE`.
>
> **변경(2026-10-25, `User`/`ShopUser` 완전 분리)**: 직원(`ShopUser`)은 더 이상 사장님의 `User`
> 계정을 공유하지 않고 **자기 자신의 `email`/`password`/`name`/`phone`을 직접 가진 완전히 독립된
> 매장별 계정**입니다. 예전 설계(바로 아래 각주로 남겨둔 과거 내용)는 "같은 사람이 여러 매장에서
> 알바하면 기존 계정을 재사용"했는데, 그 구조가 가입 차단·권한 상승 등 버그 체인의 근본 원인으로
> 드러나서(1장 변경이력 참고) 통째로 걷어냈습니다. 지금은 **같은 이메일이어도 매장마다 완전히
> 별개 계정**(비밀번호도 매장마다 다를 수 있음)이고, `POST /staff` 요청에 담긴 값은 항상 그대로
> 새 계정 생성에 쓰입니다 — "기존 계정 재사용" 분기 자체가 코드에서 사라졌습니다.

### `POST /staff` — `OWNER`, `MANAGER` (2026-10-19부터 `MANAGER`도 가능)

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
  "user_id": null,
  "name": "이스태프",
  "email": "staff@vela.com",
  "phone": "010-2222-3333",
  "role": "STAFF",
  "is_active": true,
  "created_at": "2026-05-27T10:00:00+09:00",
  "created_by_name": "김사장",
  "updated_by_name": null,
  "picture_url": null,
  "password_reset_expires_at": null
}
```
`user_id`는 **직원은 항상 `null`**(더 이상 `User`를 안 만듦 — 2026-10-25) — OWNER 본인의
`ShopUser` 행을 `GET /staff/bookable`로 조회할 때만 값이 채워짐. `created_by_name`/
`updated_by_name`은 이 계정을 만들거나 마지막으로 고친 사장님/매니저 이름(없으면 `null`).
`password_reset_expires_at`은 아래 `POST /staff/{id}/reset-password` 참고.

에러: `EMAIL_DUPLICATED`(**이 매장**에 이미 그 이메일로 등록된 직원이 있는 경우),
`INVALID_INPUT`(role=OWNER), `403 ACCESS_DENIED`(OWNER/MANAGER 아닌 유저가 호출)

이렇게 만든 계정은 `POST /auth/login`에 `as_staff: true` + `shop_slug`로 바로 로그인 가능
(1장 참고) — 이메일 인증 같은 절차 없이 곧바로 사용 가능.

**2026-11-24 추가** — 새 직원은 항상 활성 상태로 만들어지므로, 생성 시점에도 플랜의
`max_staff` 정원 체크가 걸림(`PLAN_STAFF_LIMIT_EXCEEDED`, 409). 플랜이 없거나 `max_staff`가
null(무제한)이면 제한 없음(12-1장 참고).

### `GET /staff/check-email?email=` — `OWNER`, `MANAGER` — 신규 (2026-10-25) `STAFF-06`

"직원 추가" 폼의 중복확인 버튼용. `GET /auth/check-email`(1장)과 이름은 비슷하지만 기준이
다름 — 이건 **이 매장**에 이미 그 이메일로 등록된 직원이 있는지만 봄(`User` 테이블 전혀 안
건드림). 응답 `{ "exists": true }`.

### `GET /staff` — `OWNER`, `MANAGER`

매장 소속 직원 목록 (활성/비활성 모두 포함, **사장님 본인은 제외** — 직원 CRUD 대상이 아니므로).
페이지네이션 없음. 응답 형태는 `POST /staff`와 동일한 객체의 배열.

> **변경 3**: 원 설계엔 `joined_at`/`left_at`을 내려주는 걸로 되어 있었는데, "입사일"이라고
> 하기엔 계정 생성일과 실제 근무 시작일이 다를 수 있어서 혼동을 줄 것 같아 뺐습니다.
> 대신 계정이 실제로 만들어진 시점인 `created_at`만 내려줍니다.

### `GET /staff/bookable` — `OWNER`, `MANAGER`, `STAFF` — 신규, 원 설계엔 없던 엔드포인트

예약 담당자 선택 드롭다운 전용. `GET /staff`와 달리 **사장님(OWNER)도 포함된 전체 목록**을 반환.
응답 형태는 `GET /staff`와 동일(OWNER 행만 `user_id`가 값을 가짐).

### `PATCH /staff/{shopUserId}` — `OWNER`, `MANAGER`

이름 / 역할 / 연락처 / 활성상태를 한 번에 변경. `name`/`role` 필수, `phone`은 선택.
```json
{ "name": "이스태프", "phone": "010-9999-8888", "role": "MANAGER", "is_active": true }
```
`role`은 `MANAGER` 또는 `STAFF`만 허용 (`OWNER` 지정 시 `400 INVALID_INPUT`).
`is_active`를 기존 상태에서 `false`→`true`로 바꾸면 재입사(재활성화) 처리. 이 직원 **자신의**
`email`/`name`/`phone`만 바뀌고(2026-10-25부터 완전히 독립 계정이라), 같은 사람이 다른 매장에도
소속돼 있어도 그쪽엔 전혀 영향 없음.

Response `200`은 `POST /staff`와 동일한 형태.

에러: `STAFF_NOT_FOUND`(다른 매장 소속이거나 없는 `shopUserId`), `INVALID_INPUT`(role=OWNER, 또는 name 공백), `403 ACCESS_DENIED`,
`PLAN_STAFF_LIMIT_EXCEEDED`(409, 2026-11-24 추가 — 비활성→활성 재활성화 시에만 체크. 플랜
다운그레이드로 직원 전원이 강제 비활성화된 뒤 사장님이 한 명씩 다시 켤 때, 이 체크가 새 정원까지만
허용해줘서 자연스럽게 인원수가 맞춰짐 — 12-1장 참고)

### `DELETE /staff/{shopUserId}` — `OWNER`, `MANAGER`

완전 삭제(`is_deleted=true` 소프트 삭제, 목록에서 항상 숨김). **비활성(`is_active=false`) 상태인 직원만 삭제 가능.**

에러: `STAFF_NOT_FOUND`, `STAFF_STILL_ACTIVE`(활성 상태에서 삭제 시도)

### `POST /staff/{shopUserId}/reset-password` — `OWNER`, `MANAGER` — 신규 (2026-11-09) `STAFF-10`

직원은 이메일 인증이 없어서 셀프서비스 "비밀번호 찾기"가 불가능 — 대신 **사장님/매니저가 직원관리
화면에서 대신 트리거**해서 그 직원 이메일로 재설정 링크를 보내줍니다(링크를 누르면 1-1장 각주의
`POST /auth/reset-password`로 연결, 사장님용과 같은 엔드포인트·화면 재사용).

Response `200`은 `POST /staff`와 동일한 형태(`password_reset_expires_at`이 새 값으로 채워짐) —
**갱신된 만료시각을 그대로 돌려줘서**, 프론트가 모달을 닫았다 다시 열어도 쿨다운 남은 시간을
정확히 다시 계산할 수 있게 함(서버가 유일한 진실 소스, 2026-11-10 — 클라이언트 메모리에만 있던
타이머 상태가 모달 재오픈 시 날아가던 버그를 이렇게 고침).

에러: `STAFF_NOT_FOUND`, `409 PASSWORD_RESET_COOLDOWN`(60초 안에 같은 직원에게 또 보내려 함 —
셀프서비스 쪽(`forgot-password`)과 달리 **명시적 에러로 알려줌**, 로그인한 사장님이 자기 직원에게
보내는 거라 숨길 이유가 없어서).

### 직원 자기 정보(`/staff/me`) — `MANAGER`, `STAFF` — 신규 (2026-10-25)

`GET /users/me`(1-1장)는 **`OWNER` 전용**으로 좁혀졌습니다(직원 세션엔 `userId` 클레임이 아예
없어서) — `MANAGER`/`STAFF`는 대신 이 세 엔드포인트로 자기 정보를 다룹니다. 토큰 주체
(`shopUserId`) 자체가 수정 대상 행이라 `shopId` 교차 확인이 필요 없습니다.

#### `GET /staff/me` `STAFF-07`

Response `200`
```json
{
  "shop_user_id": "uuid",
  "email": "staff@vela.com",
  "name": "이스태프",
  "phone": "010-2222-3333",
  "role": "STAFF",
  "picture_url": "https://...s3...presigned...(nullable, 1시간 유효)"
}
```

#### `PATCH /staff/me` `STAFF-08`

Request `{ "name": "이스태프", "phone": "010-9999-8888" }` → Response `200`(위와 동일 모양).

#### `PATCH /staff/me/password` `STAFF-09`

Request `{ "current_password": "...", "new_password": "..." }`(8자 이상) → Response `200`(빈
데이터). 에러: `400 INVALID_CURRENT_PASSWORD`. 성공 시 **이 계정의 모든 refresh token 무효화**
(`PATCH /users/me/password`와 동일한 보안 패턴, 1-1장 참고) — 지금 요청을 보낸 세션도 예외 없이
끊기므로, 프론트는 성공 응답을 받으면 바로 로그아웃 처리 후 재로그인 안내.

#### `GET /staff/me/avatar-presets` `STAFF-11`

기본 제공 프로필 사진 목록 — `GET /users/me/avatar-presets`(1-1장)와 완전히 같은 S3 공유 자산
(`profile-image/default/`)을 봄, 도메인만 다를 뿐 로직은 동일(`listAvatarPresets()` 복제).

#### `PATCH /staff/me/avatar` `STAFF-12`

기본 제공 이미지 선택. Request `{ "key": "profile-image/default/gorani-1.png" }` → Response
`200`(`GET /staff/me`와 동일 모양).

#### `POST /staff/me/avatar` (multipart) `STAFF-13`

직접 업로드(jpg/png/webp, 10MB 이하) → Response `200`(동일 모양). 이전 직접 업로드 사진은 교체
시 S3에서 자동 삭제.

> **프로필 사진은 본인만 바꿀 수 있습니다** — 직원 관리 화면(`PATCH /staff/{id}`, OWNER/MANAGER)
> 에서는 **조회만** 가능하고 수정은 못 함(`POST /staff` 응답의 `picture_url`은 항상 그 직원이
> 스스로 설정한 값, 사장님이 대신 바꿔줄 방법 없음 — 의도된 설계, 2026-11-09).

---

## 6. Booking `[구현됨: 생성/조회/수정/삭제/결제 등록/매장 전체 이력/수납 이력/시술 사진]`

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
> **변경 6**(2026-10-18 폐기 확정): `GET /bookings/{bookingId}` 단건 상세 조회, `PATCH
> /bookings/{bookingId}/status` 상태 전이 전용 엔드포인트, `GET /bookings/available-slots` 예약
> 가능 시간 조회, `booking_histories` 기록 — 전부 설계를 완전히 접었습니다. 단건 상세는 `GET
> /bookings`로 받은 목록에서 프론트가 필터링해서 쓰고, 상태 전이는 `PATCH /bookings/{id}`가
> 상태값까지 포함해서 통째로 덮어쓰는 걸로 대체됐습니다(전이 규칙 검증은 없지만 지금까지 문제
> 없음). `available-slots`는 지금처럼 직원이 캘린더를 보고 직접 입력하는 내부 운영툴 범위에선
> 필요 없음 — 나중에 고객이 직접 예약을 잡는 화면을 만들게 되면 그때 다시 설계. (환불은
> 2026-10-10에 구현됨 — 6-2장 참고. 원 설계의 `POST /bookings/{id}/refunds`와는 경로가 다름.)
>
> **변경 7**: 결제 등록(`POST /bookings/{id}/payments`)은 구현했지만 원 설계(옛 Revenue 장,
> 2026-10-11 문서에서 삭제 — 아래 참고)와 모양이 다릅니다. 별도 `revenues` 테이블 대신 **`booking_payments` 테이블**에 카드/현금/계좌이체로
> 나눠 낸 각 줄을 그대로 쌓고(호출마다 새 줄 추가 + 같은 요청 안에서 기존 줄 수정/삭제도 가능), 예약의 `paid_amount`는 그
> 예약의 `booking_payments` 합계로 다시 계산합니다. 한 번의 요청에 여러 결제 수단 줄을 같이
> 보낼 수 있어서(카드 2번 등 분할결제) 원 설계의 "한 번에 한 건" 모델보다 유연합니다. 초과결제
> 검증(`OVERPAYMENT`)은 아직 안 합니다. 고객 `unpaid_amount`/`unpaid_count` 갱신은 **2026-10-01
> 구현 완료** — "나중에 할 일" 섹션 참고.

### `GET /bookings?from=2026-05-27&to=2026-06-02` — `OWNER`, `MANAGER`, `STAFF`

기간 필수(둘 다 `LocalDate`, ISO 형식), 담당자/상태 필터 파라미터는 아직 없음(프론트에서 필터링).
```json
[
  {
    "booking_id": "uuid",
    "customer_id": "uuid",
    "customer_name": "김민지",
    "customer_phone": "010-1234-5678",
    "customer_birth_date": "1990-05-01",
    "customer_gender": "FEMALE",
    "shop_user_id": "uuid",
    "staff_name": "김매니저",
    "staff_role": "MANAGER",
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
    "payments": [],
    "membership_id": null,
    "membership_amount": 0,
    "subscription_item_id": null,
    "subscription_amount": 0,
    "credit_delta": 0,
    "created_by_name": "테스트사장",
    "updated_by_name": "테스트사장",
    "paid_at": null,
    "paid_by_name": null,
    "receipt_number": null,
    "booking_number": "20261010001",
    "booking_group_id": null,
    "group_note": null,
    "is_group_row": false,
    "group_booking_ids": [],
    "consultation_id": null,
    "refunds": []
  }
]
```
`status`는 `confirmed` / `in_progress` / `paid` / `unpaid` / `cancelled` / `noshow` 중 하나 (변경 4, 4-1 참고).
`shop_user_id`/`staff_name`/`staff_role`은 담당자 미지정 예약이면 `null`.
`customer_phone`/`customer_birth_date`/`customer_gender`(2026-10-06 추가)는 "예약 이력" 화면에서
동명이인을 구별하는 용도 — `customer_phone`은 고객 필수값이라 항상 있고, 나머지 둘은 고객 선택
입력이라 `null`일 수 있음. `staff_role`(2026-10-06 추가)은 담당자 이름 앞에 직급(OWNER/MANAGER/
STAFF) 배지를 붙이는 용도.
`created_by_name`/`updated_by_name`(2026-10-06 추가)은 이 예약을 **실제로 시스템에 등록/수정한
사람** — `shop_user_id`/`staff_name`(담당자, 시술을 맡는 직원)과는 다른 개념으로, 그 시점에 로그인해서
API를 호출한 사람(`bookings.created_by_shop_user_id`/`updated_by_shop_user_id`, V14 마이그레이션).
예약 생성 시 둘 다 생성자로 채워지고, 이후 `PATCH /bookings/{id}` 또는 `POST /bookings/{id}/payments`를
호출할 때마다 `updated_by_name`만 그 호출자로 갱신됨. 마이그레이션 이전 예약은 소급 기록이 없어서
둘 다 `null`.
`membership_id`/`membership_amount`(2026-10-02 추가)는 이 예약이 현재 사용 중인 회원권과 그게 커버한
금액(money 단위, 횟수형도 money로 환산된 값) — `booking_payments`엔 안 남는 회원권 차감을 결제 모달
재조회 시 다시 보여주고(기존 카드/현금 내역처럼 한 줄로) 삭제(=리버스)도 가능하게 하려고 노출함.
회원권을 안 썼으면 `membership_id`는 `null`, `membership_amount`는 0. 이름/타입 등 상세 정보는 프론트가
`GET /customers/{id}/memberships`로 이미 불러온 목록에서 이 id로 찾아서 조합(9장 참고).
`subscription_item_id`/`subscription_amount`(2026-10-03 추가)는 완전히 같은 이유로 노출되는 구독
버전(10장 참고) — 횟수형 항목은 항상 고정 1회 차감이라 `subscription_amount`가 그 차감이 커버한
금액(=그 시점 남은 청구액)과 같지만, 금액형 항목(2026-10-04 추가)은 회원권 금액형처럼
`min(잔액, 남은 청구액)`만큼만 부분 차감될 수 있어서 `subscription_amount`가 남은 청구액보다
작을 수 있습니다.
`credit_delta`(2026-10-02 추가)는 이 예약이 고객 선결제 크레딧에 끼친 순영향(양수=소비, 음수=초과결제로
적립) — 같은 이유로 노출. 결제 모달 재조회 시 '선결제 차감'도 회원권처럼 한 줄로 복원해서 보여줌
(음수면 적립이라 복원할 "쓴 줄"이 없으므로 복원 안 함).
`payments`는 결제 내역(`payment_id`/`method`/`amount`/`paid_at`) 배열 — N+1 쿼리를 피하려고 **목록 조회에서는
항상 빈 배열**이고, 생성/수정/`POST /payments` 같은 단건 응답에서만 실제로 채워집니다.
`paid_at`/`paid_by_name`(2026-10-07 추가)은 "수납 이력" 화면용 — 결제가 처리된 시각과 처리한 사람.
`updated_by_name`은 메모 수정 등으로도 바뀌어서 결제 처리자를 못 가리키므로 별도 필드로 분리.
`receipt_number`(2026-10-10 추가)는 결제 확인을 **처음** 누른 시점에 한 번만 발급되는 "YYYYMMDD순번"
수납번호(날짜 8자리 + 3자리 0패딩 순번, 매장·날짜별 카운터 — `receipt_number_counters` 테이블,
999건 넘으면 자연히 자릿수 늘어남, 대쉬 없음). 재수정해도 그대로 유지되고, `reset_confirmation: true`로
결제를 되돌리면 `null`로 비워졌다가 다음에 다시 결제하면 새 번호가 발급됨(영수증 취소 후 재발행과
같은 개념). 아직 결제 전이면 `null`.
`booking_number`(2026-10-10 추가)는 **예약을 생성한 시점**에 한 번만 발급되는 같은 형식의 번호 —
수납번호와 완전히 별개 순번(`booking_number_counters`)이고, 결제 여부/재수정과 무관하게 그 예약이
존재하는 한 계속 유지됨(삭제되지 않는 한 `null`이 되는 경우가 없음).
`booking_group_id`/`group_note`/`is_group_row`/`group_booking_ids`는 그룹 예약용 필드 — 6-1장 참고.
`refunds`(2026-10-10 추가)는 환불 내역 배열 — `payments`와 같은 이유로 **목록 조회에서는 항상 빈
배열**이고, 환불 처리 응답/`GET /bookings/{id}/refunds` 조회에서만 채워짐(6-2장 참고).
`consultation_id`(2026-10-11 추가)는 이 예약이 어느 상담에서 나왔는지 — 상담 상세에서 "예약
잡기"로 생성한 예약만 값이 있고, 그 외엔 `null`(7장 참고).

### `GET /bookings/history` — `OWNER`, `MANAGER` — 신규 (2026-10-06)

**매장 전체** 예약을 날짜 범위 없이 전부 반환(취소/노쇼 포함, 최근순) — 프론트 "예약 이력"
페이지용("서비스 이력"이라는 이름으로 먼저 만들었다가, 취소/노쇼까지 포함된 예약 생명주기 전체를
보여주는 화면이라 "예약 이력"으로 다시 정리함, 2026-10-06). 응답 형태는 위 `GET /bookings`와
완전히 동일한 `BookingResponse` 배열(`payments`는 여기서도 항상 빈 배열). 회원권/구독 현황
(`GET /memberships`, `GET /subscriptions`)과 같은 패턴으로 날짜 필터 없이 통째로 내려주고
검색/상태 필터/페이지네이션은 프론트에서 처리. STAFF는 권한 없음(예약 생성/조회는 되지만 전체
이력 조회는 OWNER/MANAGER만 — 서비스 관리가 STAFF 메뉴에 없는 것과 같은 기준).

### `GET /bookings/payment-history` — `OWNER`, `MANAGER`, `STAFF`(2026-10-19부터) — 신규 (2026-10-07)

결제 확인을 **한 번이라도 누른**(`payment_confirmed_at IS NOT NULL`, 0원 확인 포함) 예약만 전부 반환,
결제 처리 시점(`paid_at`) 최근순 — "수납 이력" 화면용. 응답 형태는 `GET /bookings`와 동일한
`BookingResponse` 배열이되, 두 그룹으로 나눠 처리됨:
- `booking_group_id IS NULL`인 예약(단건)은 지금처럼 한 줄씩 그대로.
- `booking_group_id IS NOT NULL`인 예약들은 **같은 그룹끼리 묶어서 한 줄로 합친 행**(2026-10-09
  추가, `BookingResponse.fromGroup()`)으로 내려감 — 서비스명은 ", "로 join, 담당자명은 중복
  제거 후 join, 금액 필드(청구액/할인/수납액/미수금/회원권/구독 차감)는 전부 합산, 결제수단별
  금액(`payments`)은 그 그룹 자신의 `booking_group_payments`를 그대로 매핑(예약별로 안 쪼개짐
  — 6-1장 참고), 상태는 묶인 예약 중 하나라도 `unpaid`면 그룹도 `unpaid`, 날짜/시각은 가장
  이른 예약 기준, `is_group_row: true` + `group_booking_ids`(그 그룹에 속한 모든 예약 id)로
  표시됨. 단건 행은 `is_group_row: false`, `group_booking_ids: []`.
- 최종 리스트는 그룹 합산 행과 단건 행을 합쳐서 `paid_at` 기준으로 다시 정렬(둘이 섞여서 최근순으로
  나와야 하므로).

> **변경(2026-10-19)**: STAFF도 사이드바 "수납" 메뉴(수납 처리+수납 이력)를 쓸 수 있게 되면서
> 이 엔드포인트도 STAFF에게 열었음(`GET /bookings/history`(예약 이력)는 여전히 OWNER/MANAGER만
> — 이 둘은 별개 판단). 반대로 "선결제 충전" 집계(`GET /customers/credit-topups`, 4장 참고)는
> 매장 전체 입금 흐름이라 민감 정보로 보고 그대로 OWNER/MANAGER만 유지 — STAFF가 이 화면을
> 열면 프론트가 그 쿼리 자체를 안 보내서 "선결제 충전" 행은 안 보이고 나머지(예약/회원권/구독
> 결제 내역)만 보임.

### `POST /bookings` — `OWNER`, `MANAGER`, `STAFF`
```json
{
  "customer_id": "uuid",
  "shop_user_id": "uuid",
  "service_id": "uuid",
  "date": "2026-05-27",
  "start_time": "10:00:00",
  "note": "펌 상담 후 결정",
  "consultation_id": null
}
```
`shop_user_id`는 선택(담당자 미지정 허용), 나머지는 필수. `consultation_id`(2026-10-11 추가)는
상담 상세에서 "예약 잡기"로 생성할 때만 보내는 선택 필드 — 7장 참고.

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
  "reset_confirmation": false,
  "apply_credit_amount": 0,
  "use_membership_id": null,
  "use_subscription_item_id": null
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

`apply_credit_amount`(2026-10-02 추가, 기본 0)은 고객의 선결제 잔액(`customers.credit_amount`)을 이 예약에 쓰겠다고
직원이 **명시적으로** 선택했을 때만 보냅니다(자동 적용 안 함). 서버가 `min(요청값, 고객 잔액, 남은 미수금)`으로
clamp하므로, 음수나 과도한 값을 보내도 안전합니다.

`use_membership_id`(2026-10-02 추가, 기본 null)는 직원이 결제 모달에서 **'회원권 차감'으로 특정 회원권을
선택**했을 때만 그 `customer_memberships.id`를 보냅니다. 타입에 따라 차감 방식이 다름:
- **금액형(AMOUNT)**: `min(그 회원권의 남은 금액, 남은 청구액)`만큼만 차감(크레딧과 같은 clamp 방식) —
  남은 청구액을 다 못 채우면 나머지는 여전히 미수금/크레딧/실결제로 채워야 함.
- **횟수형(COUNT)**: 이 예약의 시술(`booking_services.service_id`)이 그 회원권의 연결 서비스와
  **정확히 일치**해야 하고(아니면 `409 MEMBERSHIP_SERVICE_MISMATCH`), 남은 횟수가 1 이상이어야 함. 선택하면
  **고정 1회 차감으로 그 시점 남은 청구액 전부를 커버**(금액이 얼마든 1회 소모, 부분 차감 없음).
- 둘 다 만료(`expires_at` 지남)면 `409 MEMBERSHIP_EXPIRED`, 잔액/횟수가 0이면 `409 MEMBERSHIP_NO_REMAINING`,
  다른 고객 소유거나 존재하지 않으면 `404 CUSTOMER_MEMBERSHIP_NOT_FOUND`. 이미 남은 청구액이 0원이면(실결제/
  할인만으로 이미 다 채워짐) 선택해도 아무것도 차감 안 함(횟수형이 괜히 1회 소모되는 것 방지).

`use_subscription_item_id`(2026-10-03 추가, 2026-10-04 금액형 지원, 기본 null)는 직원이 **'구독
차감'으로 특정 구독 항목**(`customer_subscription_items.id`, 10장 참고)을 선택했을 때만 보냅니다.
회원권과 완전히 같은 타입별 분기:
- **횟수형(COUNT)**: 이 예약의 시술이 그 항목의 연결 서비스와 일치해야 하고(아니면
  `409 SUBSCRIPTION_SERVICE_MISMATCH`), **고정 1회 차감으로 남은 청구액 전부를 커버**.
- **금액형(AMOUNT)**: 서비스에 안 묶여 있어서 서비스 일치 검증을 아예 안 함(회원권 금액형과
  동일) — `min(그 항목의 남은 금액, 남은 청구액)`만큼만 차감.

차감 직전에 지연 리필을 한 번 더 검사하고도 잔액/횟수가 0이면 `409 SUBSCRIPTION_NO_REMAINING`,
만료면 `409 SUBSCRIPTION_EXPIRED`, 소유 불일치/미존재면 `404 CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND`.

서버 동작(한 트랜잭션): `deleted_payment_ids` 삭제 → `updated_payments` 반영(삭제된 id는 무시) → `payments` 신규 저장 →
그 예약의 `booking_payments` 전체 합계로 실결제액(`paid_amount`) 재계산 → **이 예약이 이전에 고객 크레딧 잔액/회원권/구독에
끼쳤던 순영향(`bookings.credit_delta`, `membership_id`+`membership_delta`, `subscription_item_id`+`subscription_delta`)을
먼저 되돌림**(리버스) → `use_membership_id` 검증 후 차감(위 규칙) → 남은 청구액에서 그만큼 뺀 금액을 기준으로
`use_subscription_item_id` 검증 후 차감 → 다시 남은 금액을 기준으로 `apply_credit_amount`를 clamp해서 크레딧
소비분 확정(즉 **회원권 → 구독 → 선결제 크레딧** 순으로 소비), 실결제가 청구액(`total_amount` − `discount_amount`)을
넘는 초과분은 반대로 크레딧 잔액에 적립(`Customer.adjustCredit()`) → 실결제+소비한 크레딧+회원권+구독 커버분 합계로
`payment_status`(`UNPAID`/`PARTIAL`/`PAID`)와 `unpaid_amount` 갱신 → `reset_confirmation` 값에 따라
`processPayment()`(크레딧/회원권/구독 순영향도 같이 저장) 또는 `resetPaymentConfirmation()`(전부 0/null로 리셋) 적용.
예약의 일정/담당자는 안 건드림. 회원권 차감/복구는 `membership_transactions`에, 구독은 `subscription_transactions`에
각각 한 줄씩 남음(6장 크레딧 장부와 같은 패턴, `note`로 "예약 결제에 사용"/"결제 수정으로 복구" 구분).

> **왜 생겼나** (2026-10-02): 원래는 고객의 미수금 총액(`recalculateUnpaidStats`)을 예약별 원값(클램프 전, 음수
> 가능)을 다 더해서 구했는데, 그러면 한 예약의 초과결제가 다른 예약의 미수금을 "암묵적으로" 상쇄해버려서,
> 상쇄당한 예약만 따로 열어보면 여전히 미수금으로 보이는 문제가 있었음(직원이 보고 또 받으려 할 위험 —
> 이중 수금). 이제 초과분은 `customers.credit_amount`에 명시적으로 적립되고, 다른 예약에 쓰려면 직원이
> `apply_credit_amount`로 직접 선택해야 상쇄가 일어남. `recalculateUnpaidStats`도 이제 예약별로 이미 클램프된
> `unpaid_amount`를 그냥 더하는 것으로 단순화됨(암묵적 상쇄 로직 제거).

응답의 `payments`에 그 예약의 전체 결제 이력이 시간순으로 담겨 옴(각 줄에 `payment_id` 포함).

에러: `BOOKING_NOT_FOUND`, `SERVICE_NOT_FOUND`, `PAYMENT_NOT_FOUND`(이 예약에 속하지 않는 결제 줄 id),
`CUSTOMER_MEMBERSHIP_NOT_FOUND`, `MEMBERSHIP_EXPIRED`, `MEMBERSHIP_NO_REMAINING`, `MEMBERSHIP_SERVICE_MISMATCH`,
`CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND`, `SUBSCRIPTION_EXPIRED`, `SUBSCRIPTION_NO_REMAINING`,
`SUBSCRIPTION_SERVICE_MISMATCH`, `INVALID_INPUT`(잘못된 `method` 값)

### `GET /bookings/{bookingId}/payments` — `OWNER`, `MANAGER`, `STAFF`

그 예약의 결제 이력(`payment_id`/`method`/`amount`/`paid_at`)을 시간순으로 반환. 목록 조회(`GET /bookings`)는 N+1을 피하려고
`payments`를 비워 내려주므로, 결제 모달이 열릴 때 이 엔드포인트로 따로 조회합니다.

에러: `BOOKING_NOT_FOUND`

### `DELETE /bookings/{bookingId}` — `OWNER`, `MANAGER`, `STAFF`

하드 삭제 (`booking_services` 스냅샷도 함께 삭제, 취소 상태로 남기는 게 아니라 행 자체가 사라짐).

**결제 확인된 예약은 삭제 불가(2026-10-10 추가)**: `paymentConfirmedAt != null`(`status`가
`paid`든 `unpaid`든 상관없이 — 결제 확인을 한 번이라도 눌렀으면 둘 다 이 값이 찍힘)이면
`BOOKING_PAYMENT_CONFIRMED`(409)로 거부됨. 이미 결제·수납번호·회원권/구독 차감 기록이 남은
예약을 그대로 하드 삭제해버리면 그 돈 기록이 통째로 사라지는 사고(매출 집계 누락, 회원권/구독
차감분이 영영 안 돌아옴 등)를 막기 위함. 지우려면 먼저 `POST /bookings/{id}/payments`를
`reset_confirmation: true`로 호출해서 결제 확정을 되돌린 뒤(이 과정에서 회원권/구독 사용분도
기존 reverse 로직으로 정상 복구됨) 다시 삭제를 호출해야 함. 프론트도 `status`가 `paid`/`unpaid`인
동안은 삭제 버튼을 `disabled` 처리해서 같은 기준으로 미리 막음(`BookingFormModal.tsx`).
→ 이 가드 덕분에 바로 아래 "나중에 할 일"의 "예약 삭제 시 구독 복구" 이슈는 실질적으로 더 이상
재현 불가능해짐(결제 확인된 예약을 지우려면 항상 리셋을 먼저 거쳐야 하고, 리셋 자체가 이미
회원권/구독을 정상적으로 복구하므로).

**그룹의 마지막 예약이면 `booking_groups`도 같이 정리(2026-10-10 추가)**: 삭제 후 그 그룹에
남은 예약이 0건이면 `BookingGroup` 행도 함께 삭제(의미 없는 고아 방지). `booking_group_payments`는
FK가 `ON DELETE CASCADE`라 자동으로 같이 지워짐. 그룹에 다른 예약이 남아있으면 그룹 행은
그대로 둠(FK가 `ON DELETE`절 없는 기본 `RESTRICT`라서, 혹시 이 카운트 로직에 버그가 있어도
DB가 참조 무결성으로 막아줌).

에러: `BOOKING_NOT_FOUND`, `BOOKING_PAYMENT_CONFIRMED`

---

## 6-1. Booking Group (그룹 예약) `[구현됨: 생성/그룹 결제/그룹 결제내역 조회/메모]` — 신규 (2026-10-07~10-10)

> **왜 생겼나**: 한 고객이 한 번 방문해서 서로 다른 시간/서비스/담당자로 여러 건을 예약하는 경우
> (예: 14:00 커트@A직원 → 14:30 염색@B직원 → 15:30 네일@C직원), 원래 구조로는 세 건이 서로
> 무관해서 결제를 세 번 따로 해야 했음. 이 건들을 "같은 방문"으로 묶어서 결제를 한 번에 끝낼 수
> 있게 하려고 `booking_groups`(V18)를 추가함.
>
> **"단건 = 그룹 1개" 설계 원칙** (2026-10-07, 2026-10-13 변경): 처음엔 그룹을 "DB에 반드시 있는
> 것"이 아니라 "결제 화면이 받는 예약 묶음(1개 이상)"으로만 봐서, 묶음 크기가 1이면
> `bookings.booking_group_id`가 계속 `null`인 채로 기존 단건 로직과 100% 동일하게 동작시켰음(백필
> 마이그레이션 없이 이 기능을 넣을 수 있었던 이유). 그런데 시술 사진/그룹 메모처럼 "이 방문
> 전체"에 걸리는 기능이 하나둘 늘면서, 단건 예약에도 그걸 걸 수 있는 자리가 필요해짐 —
> **2026-10-13부터 `POST /bookings`(단건)도 매번 `BookingGroup`을 하나 만들어서 그 밑에 예약을
> 넣음**(`createBooking()`이 `createBookingGroup()`과 같은 그룹 생성 헬퍼(`createGroupShell()`)를
> 공유). 결과적으로 **이제 모든 예약은 그룹을 가짐** — 단건은 그냥 "멤버가 1개뿐인 그룹"이 됨.
>
> 이 변경은 기존에 "그룹이 있다(`booking.getBookingGroup() != null`)"를 "이 예약은 2개 이상
> 묶인 진짜 그룹의 일부다"의 동의어로 쓰던 코드 4곳을 깨뜨림(전부 "그룹이 있다" → "그룹에 예약이
> **2개 이상** 있다"로 조건을 고쳐서 해결함):
> 1. `BookingResponse`의 `receipt_number` — 1개짜리 그룹은 단건 결제(`processPayment`) 경로를
>    타서 영수증번호가 그룹이 아니라 **예약 자신**에 찍히므로, 그룹의 영수증번호가 실제로 채워져
>    있을 때만 그룹 값을 쓰고 아니면 예약 자신 값으로 폴백.
> 2. `GET /bookings/payment-history`의 그룹 합산 로직 — 1개짜리 그룹까지 합쳐버리면 그 결제수단
>    내역(`booking_group_payments`, 그룹결제 전용 경로에서만 채워짐)이 비어서 결제수단이 안 보이는
>    버그가 생기므로, 그룹에 실제로 2개 이상 있을 때만 서비스별로 안 쪼개고 합침.
> 3. `POST /bookings/{id}/refund`의 가드(`BOOKING_GROUP_REFUND_NOT_SUPPORTED`) — 그룹에 2개 이상
>    있을 때만 막고, 1개짜리 그룹은 단건 환불 그대로 허용.
> 4. (영향 없음으로 확인됨) `booking_number` 응답 로직 — 그룹은 멤버 수와 무관하게 생성 시점에
>    항상 번호가 발급되므로 그대로 "그룹이 있으면 그룹 값" 유지해도 안전함.
>
> 반대로 **프론트는 한 줄도 안 바뀜** — `PaymentModal`/`BookingsPage`의 그룹 판단이 전부 "같은
> `booking_group_id`로 필터링했을 때 예약이 몇 개 나오는지"(배열 길이) 기준이라, 1개짜리 그룹도
> 필터링하면 자연히 예약 1개만 나와서 기존 단건 흐름과 완전히 같은 모양이 됨. 다만 **기존에 이미
> 쌓여있던 단건 예약들은 이 변경으로 소급 적용되지 않음**(여전히 `booking_group_id = null`) —
> 그 예약들을 묶어서 보고 싶으면 지우고 그룹 예약으로 다시 만들어야 함, 백필 안 함.

### 스키마

```
booking_groups
  id                       UUID PK
  shop_id, customer_id     FK
  created_by_shop_user_id  FK (nullable)
  credit_delta             INTEGER  — 그룹 레벨 초과결제가 크레딧에 끼친 순영향(아래 참고)
  note                     TEXT     — 방문 전체 메모(서비스별 개별 메모 대신, 2026-10-08 V19)
  receipt_number           VARCHAR(20)  — 수납번호(2026-10-10 V22, 아래 참고)
  booking_number           VARCHAR(20)  — 예약번호(2026-10-10 V23, 아래 참고)

bookings.booking_group_id  UUID FK → booking_groups.id (nullable, ON DELETE 절 없음=RESTRICT)

booking_group_payments     — booking_payments(6장 변경7)와 완전히 같은 모양이지만 FK가
  id, booking_group_id, method, amount, created_at, updated_at    booking_group_id (V20)
  (ON DELETE CASCADE — 그룹이 지워지면 같이 지워짐)
```

### `POST /booking-groups` — `OWNER`, `MANAGER`, `STAFF`
```json
{
  "customer_id": "uuid",
  "visits": [
    { "service_id": "uuid", "shop_user_id": "uuid", "date": "2026-10-10", "start_time": "14:00", "note": "" },
    { "service_id": "uuid", "shop_user_id": "uuid", "date": "2026-10-10", "start_time": "14:30", "note": "" }
  ]
}
```
`customer_id`/`visits`는 필수, `visits`는 최소 1개. 각 visit의 `service_id`/`date`/`start_time`은
필수, `shop_user_id`(담당자 미지정 허용)/`note`는 선택 — 6장 `POST /bookings`와 같은 필수/선택
기준. `BookingGroup` 하나를 만들고, `visits` 배열의 각 항목마다 6장 `POST /bookings`와 완전히 같은
생성 로직(겹침 체크 포함, `createSingleBooking()` 공용 헬퍼로 재사용)을 돌려서 `booking_group_id`가
채워진 `Booking`을 그만큼 만듦. 그룹 생성 직후 `booking_number`를 한 번 발급해서 그룹 전체가
공유(아래 참고). 응답:
```json
{ "group_id": "uuid", "bookings": [ /* BookingResponse 배열 */ ], "payments": [] }
```
에러: `CUSTOMER_NOT_FOUND`, `SERVICE_NOT_FOUND`, `STAFF_NOT_FOUND`, `BOOKING_TIME_CONFLICT`(6장과 동일)

### `POST /booking-groups/{groupId}/payments` — `OWNER`, `MANAGER`, `STAFF`
```json
{
  "per_booking": [
    { "booking_id": "uuid", "discount_amount": 5000, "use_membership_id": null, "use_subscription_item_id": null, "note": "" },
    { "booking_id": "uuid", "discount_amount": 0 }
  ],
  "payments": [{ "method": "CARD", "amount": 70001 }],
  "updated_payments": [{ "payment_id": "uuid", "method": "CASH", "amount": 20000 }],
  "deleted_payment_ids": ["uuid"],
  "apply_credit_amount": 0,
  "note": "",
  "reset_confirmation": false
}
```
`per_booking`은 필수(최소 1개) — 그룹에 속한 예약 전부를 안 보내도 되고, **지금 결제할 것만**
보내면 됨(예: 일부가 취소/노쇼라 결제 대상에서 빠지는 경우). 각 줄의 `booking_id`만 필수,
`discount_amount`/`use_membership_id`/`use_subscription_item_id`/`note`는 전부 선택(생략 시
할인 0원·회원권/구독 미적용·메모 없음 — 6장 단건 결제와 같은 기준). `payments`/`updated_payments`/
`deleted_payment_ids`도 전부 선택(생략/빈 배열 가능 — 금액/메모만 고칠 때는 안 보내도 됨).

**핵심 설계**: 할인/회원권/구독처럼 "어느 서비스 몫인지 명확한 돈"은 지금처럼 예약
(`Booking`) 하나하나에 그대로 적용하고(6장 `POST /bookings/{id}/payments`의 회원권/구독 적용
로직을 예약마다 그대로 재사용), 카드/현금/계좌이체처럼 "어느 서비스 몫인지 안 가리는 돈"만
그룹 전체 합계 기준으로 입력받아 **예약별로 쪼개지 않고 그룹(`BookingGroup`) 자신의
`booking_group_payments`에 그대로 저장**함. `updated_payments`/`deleted_payment_ids`도 이제
예약이 아니라 **그룹 레벨**로 한 번만 보냄(개별 `per_booking[i]`엔 더 이상 결제수단 필드 없음).

처리 순서(한 트랜잭션): ① 그룹이 전에 썼던 회원권/구독/크레딧 반영분을 전부 리버스(그룹 레벨
`credit_delta`도 같이) → ② `reset_confirmation: true`면 각 예약을 `resetPaymentConfirmation()`으로
되돌리고 `booking_group_payments` 전체 삭제 + `receipt_number`도 `null`로 비우고 끝(아래
"전체 삭제" 참고) → ③ 그룹 레벨 `deleted_payment_ids`/`updated_payments` 반영 → ④ 예약별
할인 적용 후 청구액(`billedAmount`) 계산 → ⑤ **예약별로 회원권 → 구독 차감을 `billedAmount`
전액 기준으로 먼저 계산**(이미 받은 카드/현금 금액과 무관하게) → ⑥ 그렇게 구한
"회원권/구독 차감 후 남은 금액"(`remainingDue`)에, 그룹에 이미 저장돼 있던 결제줄 합계 →
이번에 새로 받은 결제줄 순서로 하나의 연속된 워터폴을 채움(예약 순서대로) → ⑦ 그 워터폴을
다 채우고도 돈이 남으면(예: 결제 후에 할인/구독을 늘려서 청구액이 줄어든 경우) 그룹 레벨
초과분(`groupExcess`)으로 따로 떼서 고객 크레딧에 적립 → ⑧ 선결제 크레딧 차감도 같은 워터풀
방식으로 남은 금액에 적용 → ⑨ 각 예약에 `processPayment()` 적용(기존 단건 로직 그대로) → ⑩
그룹 결제 확인이 **처음**이면(`group.receipt_number == null`) 수납번호 발급.

> **왜 ⑤·⑥번 순서가 중요한가** (2026-10-10 버그 수정): 처음엔 "그룹에 이미 저장된 결제줄
> 합계를 예약 순서대로 billedAmount 용량만큼 채워서 existingPaid를 구한 다음, 그 나머지로
> 회원권/구독 한도를 계산"하는 순서였음. 근데 이러면 이미 카드로 전액 결제된 그룹에 나중에
> 회원권을 추가로 적용하려 할 때, 그 예약 몫이 "이미 카드로 다 받은 걸로" 계산돼서 회원권 적용
> 한도가 0으로 막혀버리는 버그가 있었음(재수정 시나리오에서만 드러남 — 최초 결제 때는 문제
> 없었음). 회원권/구독은 "이미 받은 돈과 무관하게 서비스 원가 기준으로 얼마나 깎을 수 있는지"를
> 먼저 정하고, 그 다음에 "깎고 남은 금액을 기존+신규 결제수단이 메운다"는 순서로 바꿔서 해결함.
> 같은 이유로 "그룹 결제수단 중 어느 예약 몫에도 안 들어가는 초과분"(⑦)을 놓치지 않고 그룹
> 레벨 크레딧으로 챙기는 것도 이 수정에서 같이 들어감(전에는 조용히 누락돼서 "카드로 더
> 받았는데 수납 금액은 적게 표시"되는 버그가 있었음).

**전체 삭제**(`reset_confirmation: true`): 그룹에 속한 모든 예약을 `resetPaymentConfirmation()`으로
되돌리고(결제 전 상태로), `booking_group_payments`를 통째로 지우고, 그룹 `credit_delta`를 0으로,
`receipt_number`를 `null`로 비움. 다음에 다시 결제하면 새 수납번호가 발급됨(영수증 취소 후
재발행과 같은 개념).

**`note` 필드가 두 군데 있고 상황에 따라 쓰이는 쪽이 다름**: 일반 결제 확인(`reset_confirmation:
false`)에서는 각 예약에 **`per_booking[i].note`**가 그 예약 각각의 메모로 저장되고(최상위
`note`는 이 경로에서는 안 씀), **전체 삭제**(`reset_confirmation: true`)에서는 반대로 **최상위
`note`** 하나가 그룹에 속한 모든 예약에 똑같이 적용됨(`per_booking[].note`는 이 경로에서는
무시됨). 헷갈리기 쉬운 부분이라 명시: 평소엔 예약별 메모, 삭제할 땐 공통 메모 하나.

응답: `POST /booking-groups`와 같은 모양, `payments`엔 그 시점 그룹의 저장된 결제줄이 그대로 담김.

에러: `BOOKING_NOT_FOUND`(그룹/예약 소속 불일치 포함), `PAYMENT_NOT_FOUND`(그룹에 속하지 않는
결제줄 id), 6장 `POST /bookings/{id}/payments`의 회원권/구독 관련 에러 전부(`MEMBERSHIP_EXPIRED` 등)

### `GET /booking-groups/{groupId}/payments` — `OWNER`, `MANAGER`, `STAFF`

그 그룹 자신의 결제 내역(`payment_id`/`method`/`amount`/`paid_at`, 예약별로 안 쪼개짐)을
시간순으로 반환. 6장 `GET /bookings/{id}/payments`의 그룹 버전 — 결제 모달이 그룹 예약으로
열릴 때 이 엔드포인트로 조회.

에러: `BOOKING_NOT_FOUND`

### `PATCH /booking-groups/{groupId}` — `OWNER`, `MANAGER`, `STAFF`
```json
{ "note": "이 방문 전체에 대한 메모" }
```
그룹 전체 메모만 갱신(결제/금액 로직과 완전히 분리된 단순 업데이트, 2026-10-08). 서비스별
`Booking.note`와는 별개 필드.

에러: `BOOKING_NOT_FOUND`

### `POST /booking-groups/{groupId}/photos` (multipart) — `OWNER`, `MANAGER`, `STAFF` — 신규
(2026-10-13, 2026-10-14 그룹 단위로 변경)

시술 전/후 사진 업로드. 고객 상세 → "시술 히스토리" 탭에서 씀. 폼 필드: `type`(`before`|`after`,
필수), `file`(이미지 파일, 필수). 처음엔 예약(`booking_id`) 단위로 저장했다가(2026-10-13), 바로
다음 날 **방문(그룹) 단위**로 바꿈 — 전/후 사진은 보통 서비스 하나하나가 아니라 방문 전체 기준으로
한 장씩 찍는 거라, 그룹 안 서비스 하나만 지워도 사진은 남아있어야 하는데 예약 단위로 저장하면 그
서비스와 함께 삭제돼버렸음. 단건도 항상 1개짜리 그룹을 가지므로(6-1장 위쪽 참고) 예외 없이
전부 그룹에 귀속 가능.

서버 동작: 소유권 확인(그룹이 이 매장 것인지) → `Content-Type`이 `image/jpeg`/`image/png`/
`image/webp` 중 하나가 아니면 `400 INVALID_INPUT` → S3 키
`treatment-photos/{shopId}/{groupId}/{uuid}.{ext}`로 `s3Client.putObject` 업로드 →
`booking_photos`(V28, V2 — `booking_id` 대신 `booking_group_id`로 교체)에 `type`/`s3_key`/
`uploaded_by_shop_user_id` 한 줄 저장. 응답에 즉시 쓸 수 있는 presigned GET URL(1시간 유효,
`S3PhotoUrlService`)을 같이 내려줌.
```json
{ "photo_id": "uuid", "type": "BEFORE", "url": "https://...X-Amz-Signature=..." }
```
사진은 **비공개**로 저장(S3엔 키만 있고 공개 URL 없음) — 조회 때마다(`GET /customers/{id}/bookings`의
`before_photos`/`after_photos`) presigned URL을 새로 생성해서 내려줌. 같은 그룹에 속한 예약들은
전부 동일한 사진 목록을 돌려받음(화면에서 합칠 필요 없이 그대로 씀). 업로드 용량 제한 10MB
(`spring.servlet.multipart.max-file-size`, 초과 시 `400 FILE_TOO_LARGE`).

에러: `BOOKING_NOT_FOUND`(그룹 소속 불일치 포함), `INVALID_INPUT`(잘못된 `type` 값 또는 허용 안
되는 파일 형식), `FILE_TOO_LARGE`, `PLAN_PHOTO_LIMIT_EXCEEDED`(409, 2026-11-24 추가 — 전/후
타입별로 각각 체크. 플랜이 없으면 무제한(기존 매장 그대로 유지), 플랜은 있는데
`max_photo_per_session`이 null이면 0장(업로드 자체 불가) — `max_staff`의 "비우면 무제한"과는
반대 의미라 주의. 다운그레이드 전에 이미 올려둔 사진은 그대로 유지되고 새로 올리는 것부터만
새 한도가 적용됨 — 12-1장 참고)

### `DELETE /booking-groups/{groupId}/photos/{photoId}` — `OWNER`, `MANAGER`, `STAFF` — 신규
(2026-10-13, 2026-10-14 그룹 단위로 변경)

S3 객체와 `booking_photos` 행을 같이 삭제. 그룹에 속한 예약을 하나만 지울 때는(`DELETE
/bookings/{id}`) 사진을 따로 안 건드림 — 그룹에 다른 예약이 남아있으면 사진도 그대로 남고, 그
예약이 **그룹의 마지막 예약**이라 그룹 자체가 같이 삭제될 때만 `booking_photos`도 `ON DELETE
CASCADE`로 자동 정리됨(아래 "그룹의 마지막 예약이 지워지면 그룹도 같이 정리" 참고).

에러: `BOOKING_NOT_FOUND`(그룹 소속 불일치 포함), `PHOTO_NOT_FOUND`

### 수납번호 / 예약번호 (2026-10-10, V22/V23)

둘 다 "YYYYMMDD순번"(날짜 8자리 + 순번 3자리 0패딩, 대쉬 없음 — 999건 넘으면 자릿수 자연히
늘어남) 형식이지만 **완전히 독립된 두 순번**(`receipt_number_counters` / `booking_number_counters`,
둘 다 `(shop_id, date)` 기준 매장·날짜별 카운터, `INSERT ... ON CONFLICT ... DO UPDATE ...
RETURNING`으로 원자적 증가 — 동시 요청에도 번호가 안 겹침):

- **예약번호**(`booking_number`): 예약(단건) 또는 그룹을 **생성한 시점**에 한 번만 발급, 결제
  여부/재수정과 무관하게 그 예약/그룹이 삭제되기 전까지 계속 유지.
- **수납번호**(`receipt_number`): 결제 확인을 **처음** 누른 시점에 한 번만 발급, 재수정해도
  유지되지만 `reset_confirmation: true`로 결제를 되돌리면 `null`로 비워졌다가 다음 결제 때 새
  번호가 발급됨.

그룹이면 그룹(`BookingGroup`) 쪽에만 발급되고 그룹에 속한 개별 `Booking`의 `booking_number`/
`receipt_number`는 계속 `null`로 남음 — `BookingResponse.from()`이 응답을 만들 때 "이 예약이
그룹에 속해 있으면 그룹의 번호를, 아니면 자기 자신의 번호를" 조회해서 채워주므로, 그룹에 속한
예약을 응답으로 받아도 `booking_number`/`receipt_number`가 `null`로 보이는 일은 없음.

### 그룹의 마지막 예약이 지워지면 그룹도 같이 정리 (2026-10-10)

`DELETE /bookings/{bookingId}`(6장)로 그룹에 속한 예약을 지울 때, 그 그룹에 남은 예약이 0건이
되면 `BookingGroup` 행도 같이 지움(의미 없는 고아 방지) — `booking_group_payments`/`booking_photos`는
FK가 `ON DELETE CASCADE`라 자동으로 같이 지워짐(사진은 2026-10-14부터 그룹 단위 저장이라, 그룹에
다른 예약이 남아있는 동안은 사진이 안 지워지고 그대로 남음). 아직 남은 예약이 있으면 그룹 행은 그대로 둠
(`bookings.booking_group_id`가 `ON DELETE` 절 없는 기본 `RESTRICT`라서, 이 카운트 로직에 버그가
있어도 DB가 참조 무결성으로 막아줌).

### 손 안 댄 것 (의도적으로 범위 밖)

- 캘린더에서 그룹 블록끼리 시각적으로 묶어 보여주기(테두리 색 공유, 뱃지 등).
- 기존에 이미 결제 확인됐던 그룹들의 `booking_payments`를 `booking_group_payments`로 백필 —
  **V21에서 이미 함**(V20 적용 이전에 결제된 그룹들의 결제수단을 같은 그룹·같은 결제수단끼리
  합쳐서 백필). 이후 새로 생기는 그룹은 처음부터 `booking_group_payments`에 바로 쌓이므로
  추가 백필 불필요.
- `DELETE /bookings/{id}`가 회원권/구독 사용분을 안 되돌리는 기존 버그 — 2026-10-10 가드
  (6장 `DELETE /bookings/{bookingId}` 참고) 덕분에 사실상 도달 불가능해져서 실질적으로 해결됨.

---

## 6-2. 환불 (Refund) `[구현됨: 단건/그룹 전체]` — 신규 (2026-10-10~11)

> **왜 생겼나**: 수납 이력 화면에서 돋보기(상세보기) → "환불 처리"를 누르면 그 결제를 환불할 수
> 있어야 함. 서비스는 이미 제공된 거라 방문 횟수·회원권/구독 사용 이력은 그대로 두고, **실제로
> 받은 돈만 돌려줌**. `PaymentStatus.REFUNDED`(기존에 선언만 돼 있고 안 쓰이던 enum 값)를 이제
> 실제로 씀.
>
> **핵심 설계 원칙**:
> - **되돌릴 수 없음**(재결제/재수정 불가 — 터미널 상태). 프론트는 "환불" 글자를 정확히 입력해야
>   확인 버튼이 활성화되는 2차 확인을 거침.
> - **돈만 건드림**: `totalAmount`/`discountAmount`/`paidAmount`/`membershipDelta`/`subscriptionDelta`
>   등 "그 시점에 실제로 결제됐던 내역"은 전부 그대로 둠(이력 보존) — `unpaidAmount`만 0으로,
>   `paymentStatus`만 `REFUNDED`로 바뀜.
> - 카드/현금/계좌이체는 직원이 **결제수단·금액을 직접 고름**(원래 낸 수단과 다르게, 또는 일부만
>   돌려줄 수도 있음 — 단 합계는 실제로 받은 금액을 못 넘음, 넘으면 `BOOKING_REFUND_EXCEEDS_PAID`).
>   기본으로 자동 채워주는 금액은 없음(직원이 매번 명시적으로 입력).
> - 선결제(크레딧)는 `credit_refund_amount`만큼(생략하면 썼던 크레딧 전액) `customers.credit_amount`로
>   되돌리고 `credit_transactions`에 기록.
> - 권한은 `OWNER`/`MANAGER`만(`STAFF`는 환불 처리 불가, 조회는 가능) — "돈이 나가는 민감한 액션"이라서.

### `POST /bookings/{bookingId}/refund` — `OWNER`, `MANAGER` — 그룹에 예약이 2개 이상 묶인 경우 외엔 전부(단건 + 1개짜리 그룹)
```json
{
  "refunds": [{ "method": "CARD", "amount": 10000 }, { "method": "CASH", "amount": 5000 }],
  "credit_refund_amount": 0,
  "note": "고객 요청"
}
```
`refunds`는 돌려줄 결제수단별 금액(생략/빈 배열 가능 — 크레딧만 돌려줄 때), `credit_refund_amount`는
선택(생략 시 이 예약이 썼던 크레딧 전액), `note`는 선택.

서버 동작: `refunds`의 각 줄을 `booking_refunds`(`booking_payments`와 같은 모양 + `refunded_by`/`note`)에
새 줄로 저장 → `credit_refund_amount`를 `max(0, min(요청값, 이 예약의 creditDelta))`로 clamp해서
고객 크레딧에 적립 → `booking.markRefunded()`(creditDelta만 그만큼 줄이고, `unpaidAmount=0`,
`paymentStatus=REFUNDED`) → `recalculateUnpaidStats`.

에러: `BOOKING_NOT_FOUND`, `BOOKING_GROUP_REFUND_NOT_SUPPORTED`(그룹에 예약이 2개 이상 묶여있으면
— 1개짜리 그룹은 이 엔드포인트 그대로 허용, 2개 이상이면 바로 아래 그룹 전용 엔드포인트 사용 —
6-1장 "단건도 항상 그룹을 가짐" 참고), `BOOKING_ALREADY_REFUNDED`, `BOOKING_NOT_REFUNDABLE`
(결제 확인 전, 또는 결제 금액·크레딧 둘 다 0), `BOOKING_REFUND_EXCEEDS_PAID`

### `GET /bookings/{bookingId}/refunds` — `OWNER`, `MANAGER`, `STAFF`

그 예약의 환불 내역(`refund_id`/`method`/`amount`/`refunded_by_name`/`note`/`refunded_at`)을
시간순으로 반환. `GET /bookings/{id}/payments`의 환불 버전.

에러: `BOOKING_NOT_FOUND`

### `POST /booking-groups/{groupId}/refund` — `OWNER`, `MANAGER` — 그룹 전체를 한 번에 환불

요청 모양은 단건과 완전히 동일(`refunds`/`credit_refund_amount`/`note`). **"서비스 하나만 부분
환불"은 지원 안 함** — 그룹에 속한 예약 전부를 한 번에 `REFUNDED`로 바꾸는 원자적 동작만 지원
(그룹 결제 확인이 항상 그룹 전체를 한 번에 처리하는 것과 대칭). 카드/현금/계좌이체는 그룹 결제가
예약별로 안 쪼개져 있던 것과 같은 이유로 `booking_group_refunds`(`booking_group_payments`와 같은
모양)에 그룹 단위로 저장.

> **그룹 크레딧 환불 계산**: 환불 가능한 최대 크레딧 = **각 예약 자신의 `creditDelta`(양수만) 합계**.
> `BookingGroup.creditDelta`(그룹 결제 재수정용 내부 집계값 — 그룹 레벨 초과분과 적용분의
> 순영향)는 **더하지 않음** — 초과분이 없는 보통 케이스에서는 이미 `sum(booking.creditDelta)`와
> 같은 값이라, 더하면 이중으로 돌려주게 됨. 요청한 크레딧 환불 총액은 각 예약의 `creditDelta` 몫까지
> 예약 순서대로 워터폴로 분배해서 `markRefunded()` 호출(결제 워터풀과 같은 패턴).

응답: `POST /booking-groups`와 같은 `BookingGroupResponse` 모양(`bookings` 전부 `status: "refunded"`,
`payments`는 그 시점 그룹 결제 내역).

에러: `BOOKING_NOT_FOUND`(그룹 소속 불일치), `BOOKING_ALREADY_REFUNDED`(그룹 내 예약 중 하나라도
이미 환불됐으면), `BOOKING_NOT_REFUNDABLE`(그룹 내 예약 중 하나라도 결제 확인 전이면),
`BOOKING_REFUND_EXCEEDS_PAID`

### `GET /booking-groups/{groupId}/refunds` — `OWNER`, `MANAGER`, `STAFF`

그 그룹 자신의 환불 내역을 시간순으로 반환. `GET /booking-groups/{id}/payments`의 환불 버전.

에러: `BOOKING_NOT_FOUND`

### 수납 이력 화면과의 연동

`GET /bookings/payment-history`(6장)의 그룹 합산 행(`is_group_row: true`) 상태 계산도 `REFUNDED`를
인식하도록 같이 수정됨(2026-10-11) — 그룹에 속한 예약 중 하나라도 `REFUNDED`면 합산 행도
`"refunded"`(기존엔 `unpaid`/`paid` 둘만 구분했음). 프론트 `PaymentReceiptModal`은 `row.is_group_row`
여부로 단건/그룹 환불 API를 자동으로 분기해서 호출(같은 확인 화면 UI 재사용).

### 손 안 댄 것 (의도적으로 범위 밖)

- 환불을 되돌려서 재결제하는 흐름(환불 자체가 터미널 상태라 "환불 취소"/"재결제" 개념 없음) —
  필요성 제기됨(2026-10-11, "환불한 걸 재결제하는 경우도 있나") 하지만 보류, 설계 전.
- 그룹 안 서비스 하나만 부분 환불 — 의도적으로 범위 밖(위 설계 원칙 참고, 워터폴 분배 모호성 문제
  재발 방지).
- 회원권/구독 구매 자체의 환불(잔여 사용량 비율로 환불 금액 산정) — 여전히 설계 전(10장 각주 참고).

---

## 7. Consultation (상담) `[구현됨: 생성/조회/수정/삭제]` — 신규 (2026-10-11)

> **왜 생겼나**: 이 챕터 번호(7)는 원래 한 번도 구현되지 않았던 "Revenue"(결제/환불 리포팅) 설계가
> 차지하고 있었습니다. 수납 이력(`GET /bookings/payment-history`, 6장)이 이미 그 역할을 실제로
> 하고 있고, 프론트의 "매출" 화면도 원래 목업 데이터만 쓰던 죽은 화면이라 2026-10-11에 기능 자체를
> 삭제했습니다(`revenues` 테이블도 V27로 드롭 — V1에서 만들어진 뒤 한 번도 안 쓰인 고아 테이블이었음).
> 빈 챕터 번호를 새로 생긴 "상담" 기능에 재사용합니다.
>
> 상담은 예약과 구조가 비슷하지만 **서비스가 없어서** 소요시간을 자동으로 못 구하고, 대신 시작/
> 종료 시간을 직접 입력받습니다. 결제 개념이 전혀 없고(`PaymentStatus` 없음), 상태는 예약과 같은
> `BookingStatus`(`CONFIRMED`/`IN_PROGRESS`/`CANCELLED`/`NO_SHOW`)를 그대로 재사용합니다. 상담을
> 진행하는 사람("상담자", `Consultation.shopUser`)은 나중에 그 상담에서 나온 예약의 담당자
> ("시술담당자", `Booking.shopUser`)와 완전히 독립적인 배정입니다.

### 스키마

```
consultations
  id                       UUID PK
  shop_id, customer_id     FK (not-null)
  shop_user_id             FK (nullable, 상담자)
  starts_at, ends_at       TIMESTAMPTZ (둘 다 직접 입력, 서비스 소요시간 파생 계산 없음)
  status                   VARCHAR(20)  — BookingStatus 재사용(DB에는 lowercase 문자열로 저장)
  note                     TEXT         — 상담일지, 자유 텍스트 하나
  created_by/updated_by    FK (nullable, shop_user)

bookings.consultation_id   UUID FK → consultations.id (nullable, ON DELETE 절 없음=RESTRICT)
  — 상담에서 "예약 잡기"로 생성한 예약만 값이 있음(한 상담 → 여러 예약 가능)
```

### `POST /consultations` — `OWNER`, `MANAGER`, `STAFF`
```json
{
  "customer_id": "uuid",
  "shop_user_id": "uuid",
  "date": "2026-10-14",
  "start_time": "14:00",
  "end_time": "14:30",
  "note": "펌 상담"
}
```
`customer_id`/`date`/`start_time`/`end_time` 필수, `shop_user_id`(미지정 허용)/`note`는 선택.
**`end_time`을 직접 받는 게 `POST /bookings`와의 핵심 차이**(서비스가 없어 소요시간을 못 구함) —
`start_time < end_time` 검증(`INVALID_INPUT`).

겹침 검사는 **상담↔예약 교차 검사**(2026-10-11, 범위를 명시적으로 이렇게 정함) — 상담자/고객
기준으로 자기 테이블(`consultations`) 2번 + `bookings` 테이블 2번, 총 4번 검사. 같은 상담자가
같은 시간에 상담과 예약 둘 다 잡혀 있는 걸 막기 위함(취소/노쇼는 검사 대상 제외).

응답은 `ConsultationResponse`:
```json
{
  "consultation_id": "uuid",
  "customer_id": "uuid", "customer_name": "박회원", "customer_phone": "010-...",
  "customer_birth_date": null, "customer_gender": null,
  "shop_user_id": "uuid", "staff_name": "김매니저", "staff_role": "MANAGER",
  "date": "2026-10-14", "start_time": "14:00:00", "end_time": "14:30:00",
  "status": "confirmed", "note": "펌 상담",
  "created_by_name": "테스트사장", "updated_by_name": "테스트사장"
}
```
`status`는 `confirmed`/`in_progress`/`cancelled`/`noshow` 중 하나(결제 상태가 없어 예약처럼 합칠
게 없음 — `BookingStatus`를 그냥 소문자로 직접 매핑).

에러: `CUSTOMER_NOT_FOUND`, `STAFF_NOT_FOUND`, `INVALID_INPUT`(종료시간 ≤ 시작시간),
`CONSULTATION_TIME_CONFLICT`(상담↔상담 또는 상담↔예약 겹침), `BOOKING_TIME_CONFLICT`(반대
방향 — 예약을 만들다가 상담과 겹치면 이쪽 에러코드로 던져짐, 6장 참고)

### `GET /consultations?from=2026-10-01&to=2026-10-31` — `OWNER`, `MANAGER`, `STAFF`

기간 필수(`GET /bookings`와 같은 방식). `ConsultationResponse` 배열.

### `PATCH /consultations/{consultationId}` — `OWNER`, `MANAGER`, `STAFF`
```json
{
  "shop_user_id": "uuid",
  "date": "2026-10-14", "start_time": "14:00", "end_time": "14:30",
  "status": "cancelled",
  "note": "펌 상담"
}
```
`PATCH /bookings/{id}`와 같은 패턴 — 날짜/시간/담당자/메모/상태를 한 번에 덮어씀, 별도 상태
전이 엔드포인트 없음. 겹침 재검증은 생성 때와 동일(자기 자신은 `AndIdNot`으로 제외, 교차 검사
대상인 `bookings` 쪽엔 제외할 자기 자신이 있을 수 없어서 그냥 plain 겹침 메서드 사용).

에러: `CONSULTATION_NOT_FOUND`, `STAFF_NOT_FOUND`, `INVALID_INPUT`, `CONSULTATION_TIME_CONFLICT`,
`BOOKING_TIME_CONFLICT`

### `DELETE /consultations/{consultationId}` — `OWNER`, `MANAGER`, `STAFF`

하드 삭제. **이 상담에서 나온 예약이 있으면(`bookings.consultation_id`로 연결) 삭제 불가** —
`409 CONSULTATION_HAS_BOOKINGS`. 결제 확인 가드(6장 `DELETE /bookings/{id}`)와 같은 이유로,
연결된 예약이 고아 FK를 가리키게 되는 걸 막기 위함. 상담 자체는 결제 개념이 없어서 그 외엔
가드 없음(예약과 달리 `BOOKING_PAYMENT_CONFIRMED` 같은 제약 없음).

에러: `CONSULTATION_NOT_FOUND`, `CONSULTATION_HAS_BOOKINGS`

### 상담 → 예약 전환 ("예약 잡기")

전용 엔드포인트는 없음 — 상담 상세에서 "예약 잡기"를 누르면 프론트가 그 상담의 고객 정보를
미리 채운 `POST /bookings` 생성 화면을 열고, 저장 시 평소와 같은 `POST /bookings` 요청에
`consultation_id`(6장 참고)만 그 상담의 id로 채워서 보냄. 백엔드는 그 id가 있으면 shop 소속
검증 후 `Booking.consultation` FK로 연결만 할 뿐, 상담자(`Consultation.shopUser`)와 예약
담당자(`Booking.shopUser`) 사이에 아무 제약도 걸지 않음(완전히 독립).

### 손 안 댄 것 (의도적으로 범위 밖)

- 모바일 하단 리스트(날짜별 그룹 리스트)에 상담 포함 — 데스크톱 캘린더 타임라인만 대상.
- 상담 자체에 결제/금액 개념 추가 — 전혀 없음, 상담에서 나온 예약만 결제 대상.
- 상세 UI 다듬기 — 기능은 완성됐지만 사용자가 "디테일 UI는 나중에 잡을게"로 명시적으로 미룸(2026-10-11).

---

## 8. Dashboard `[구현됨]` (2026-10-18, 2026-10-19 STAFF용 분리)

> **변경**: 원 설계(날짜 쿼리 기반, 주간 매출, 예정 예약 목록, `STAFF`는 본인 담당만 집계)는
> 그동안 프론트 `DashboardPage.tsx`가 전부 하드코딩 목업 데이터로만 버티던 걸 실제로 연결하면서
> 프론트 화면이 이미 쓰고 있던 모양(월별 매출/서비스 인기도/오늘 스태프별 예약/미수금 고객)에
> 맞춰 다시 설계했습니다. 직원 "오늘 휴무" 카드는 프론트에 있었지만 직원 휴무/연차 개념 자체가
> 코드베이스 어디에도 없어서 이번 범위에서 뺐습니다(나중에 그 기능이 생기면 그때 추가).
>
> **변경(2026-10-19)**: 처음엔 역할 구분 없이 매장 전체 기준으로 집계해서 `STAFF`도 전체
> 매출/미수금을 그대로 볼 수 있었는데, "직원한테 매장 전체 매출까지 보여줄 필요는 없다"는
> 판단으로 `STAFF`는 `GET /dashboard`에서 제외하고 **본인 몫만 담은 축소 버전**
> (`GET /dashboard/staff`)을 따로 만들어 분리했습니다. `MANAGER`는 그대로 `GET /dashboard`
> 전체 버전을 씀(매장 운영을 사장님 대신 맡는 역할이라 OWNER와 동일하게 취급).

### `GET /dashboard` — `OWNER`, `MANAGER`

쿼리 파라미터 없음(항상 "오늘"·"이번 달" 기준). Response `200`
```json
{
  "today_booking_count": 8,
  "today_booking_count_yesterday": 6,
  "month_revenue": 4600000,
  "last_month_revenue": 3800000,
  "total_unpaid_amount": 160000,
  "unpaid_customer_count": 3,
  "new_customer_count_this_month": 12,
  "new_customer_count_last_month": 9,
  "monthly_sales": [
    { "month": "2026-05", "amount": 3200000 }
  ],
  "service_popularity": [
    { "service_name": "커트", "count": 48 }
  ],
  "staff_today": [
    { "shop_user_id": "uuid", "staff_name": "김매니저", "completed_count": 4, "total_count": 5 }
  ],
  "consultation_today": [
    { "shop_user_id": "uuid", "staff_name": "김매니저", "completed_count": 2, "total_count": 3 }
  ],
  "unpaid_customers": [
    { "customer_id": "uuid", "name": "이수진", "unpaid_amount": 80000, "unpaid_count": 1 }
  ]
}
```
- `today_booking_count`: 오늘 예약 중 취소 제외 건수(노쇼는 포함 — 당일 일정으로는 잡혀있었으므로).
- `month_revenue`/`last_month_revenue`/`monthly_sales`: `payment_confirmed_at`이 찍힌 예약의
  `paid_amount` 합계를 그 결제 확인 시점 기준 월로 집계(수납 이력 화면과 같은 날짜 기준).
  `monthly_sales`는 이번 달 포함 최근 6개월, 오래된 달부터 순서대로.
- `total_unpaid_amount`/`unpaid_customer_count`/`unpaid_customers`: `Customer.unpaid_amount`가
  이미 결제 처리 때마다 다시 계산돼 있는 값이라 그대로 재사용(새로 집계 안 함). `unpaid_customers`는
  미수금 전체(제한 없음, 카드 자체 스크롤).
  `service_popularity`: 이번 달 예약의 `booking_services`(스냅샷 이름) 기준 건수, 상위 5개.
- `staff_today`: 오늘 취소 제외 예약을 담당자별로 묶어서 `completed_count`(결제 완료 `PAID`
  기준)/`total_count`.
- `consultation_today`(2026-10-19 추가): 오늘 취소 제외 상담을 상담자별로 묶어서 같은 모양으로
  집계. 상담엔 결제 개념이 없어서 `completed_count`는 종료 예정 시각이 이미 지났는지로 판단.

> 참고: `BookingsPage` 사이드바의 "오늘 예약 수" / "이번달 총 예약 수"는 여전히 프론트가
> `GET /bookings`로 월간 범위를 통째로 받아서 직접 집계하는 방식 그대로(이 엔드포인트와 무관).

### `GET /dashboard/staff` — `STAFF` 전용 — 신규 (2026-10-19)

매장 전체 매출/미수금 같은 민감한 집계는 응답에 아예 안 담고, **본인이 담당자로 배정된 오늘
예약/상담만** 반환. 쿼리 파라미터 없음. Response `200`
```json
{
  "today_bookings": [
    {
      "booking_id": "uuid",
      "customer_name": "이수진",
      "service_name": "커트",
      "start_time": "15:00:00",
      "end_time": "15:30:00",
      "status": "confirmed"
    }
  ],
  "today_consultations": [
    {
      "consultation_id": "uuid",
      "customer_name": "박지현",
      "start_time": "11:00:00",
      "end_time": "11:30:00",
      "status": "confirmed"
    }
  ]
}
```
`status`는 `GET /bookings`의 `status`(예약)/`GET /consultations`의 `status`(상담)와 동일한
프론트 모델(`confirmed`/`in_progress`/`paid`/`unpaid`/`cancelled`/`noshow`/`refunded`,
상담은 결제 개념이 없어 `confirmed`/`in_progress`/`cancelled`/`noshow`만). 취소/노쇼 포함
전부 내려감(오늘 뭘 안 해도 되는지도 알아야 하므로).

`OWNER`/`MANAGER`가 호출하면 `403`(반대로 `STAFF`가 `GET /dashboard`를 호출해도 `403`).

---

## 9. Membership (회원권) `[구현됨: 상품 CRUD, 고객 구매/조회, 결제 모달에서 차감, 매장 전체 현황, 고객 단위 조정(유효기간+잔여량), 환불]`

> 2026-10-02 신규. 조사해보니 "회원권"이 하나가 아니라 두 종류였음 — ① **금액형(AMOUNT, "토탈회원권")**:
> 특정 서비스에 안 묶이고 아무 시술에나 쓰는 선결제. ② **횟수형(COUNT)**: "발관리 6회권"처럼 특정
> 서비스에 묶여서 정해진 횟수만큼 차감, 보통 낱개 결제보다 할인가. 둘 다 유효기간(구매일로부터
> N일, 무기한 가능) 관리. 범용 크레딧(`customers.credit_amount`, 6장 참고)과는 완전히 분리된
> 별도 구조 — 합치면 금액형엔 유효기간을 못 넣고, 횟수형은 아예 다른 차원의 값이라 억지로 합칠
> 이유가 없다고 판단함.
>
> **상품(`membership_plans`)과 실제 구매 기록(`customer_memberships`)을 분리**했습니다 — 예약의
> Service/BookingItem과 같은 패턴입니다. 상품이 나중에 가격을 바꾸거나 삭제돼도, 이미 고객이 산
> 회원권은 구매 시점 이름/가격/충전량 그대로 유지됩니다(`customer_memberships`가 스냅샷).
> 사용 이력은 `membership_transactions`에 `credit_transactions`(6장)와 같은 패턴으로 남습니다.
>
> 예약 결제 시 "회원권 차감"(`POST /bookings/{id}/payments`의 `use_membership_id`, 3장 참고)과
> 매장 전체 "회원권 이력" 조회(`GET /memberships`)까지 전부 구현 완료 — 아래 "나중에 할 일"은
> 남은 항목만 정리.

### `POST /membership-plans` — `OWNER`, `MANAGER`
```json
{
  "name": "발관리 6회권",
  "type": "COUNT",
  "service_id": "uuid",
  "price": 270000,
  "granted_count": 6,
  "valid_days": 180
}
```
`type`은 `AMOUNT` 또는 `COUNT`. **`AMOUNT`는 `service_id` 없이 `granted_amount` 필수**(`granted_count`는
못 넣음), **`COUNT`는 `service_id`+`granted_count` 필수**(`granted_amount`는 못 넣음) — 어기면
`400 INVALID_INPUT`. `valid_days`는 생략하면 무기한.

### `GET /membership-plans` — `OWNER`, `MANAGER`, `STAFF`

삭제 안 된 상품 전체 목록(비활성 포함, 필터링은 프론트에서). 페이지네이션 없음.
```json
[
  {
    "plan_id": "uuid",
    "name": "발관리 6회권",
    "type": "COUNT",
    "service_id": "uuid",
    "service_name": "발관리",
    "price": 270000,
    "granted_amount": null,
    "granted_count": 6,
    "valid_days": 180,
    "is_active": true,
    "service_inactive": false,
    "created_at": "2026-10-02T12:00:00+09:00"
  }
]
```
> **추가(2026-11-04)**: `service_inactive`는 COUNT 타입이고 연결된 서비스가 비활성화됐거나
> 삭제됐으면 `true`(AMOUNT는 서비스가 없어 항상 `false`). 프론트가 "서비스가 종료되어 못
> 씁니다" 안내를 보여줄 때 씀.

### `PATCH /membership-plans/{planId}` — `OWNER`, `MANAGER`

`type`은 수정 불가(이미 팔린 회원권과 섞이면 의미가 깨짐 — 바꾸고 싶으면 비활성화 후 새 상품
생성). 나머지 필드(이름/서비스/가격/충전량/유효일수/활성상태)는 생성과 같은 검증 규칙으로 전체 수정.

> **추가(2026-11-04)**: 연결된 서비스(COUNT 타입)가 비활성화/삭제된 상태에서 `is_active`를
> `true`로 바꾸려고 하면 `409 MEMBERSHIP_PLAN_SERVICE_INACTIVE`로 거부됩니다 — 서비스가 없는
> 채로 다시 팔리는 걸 막기 위함. 서비스를 먼저 살리거나(`PATCH /services/{id}`), 이 요청의
> `service_id`를 다른 활성 서비스로 바꾸면 활성화할 수 있음. 서비스가 비활성인 채로 `is_active`를
> `false`로 유지하는 수정(이름만 바꾸는 등)은 그대로 허용됨.
>
> 참고로 서비스 쪽을 비활성화하면(`PATCH /services/{id}`) 이 상품이 **연쇄적으로** 자동
> 비활성화될 수 있습니다 — §3 `PATCH /services/{serviceId}` 참고.

### `DELETE /membership-plans/{planId}` — `OWNER`, `MANAGER`

Service와 같은 패턴 — `is_deleted=true` 소프트 삭제, **활성 상태면 삭제 불가**(먼저 비활성화 필요).
위반 시 `409 MEMBERSHIP_PLAN_STILL_ACTIVE`.

에러: `MEMBERSHIP_PLAN_NOT_FOUND`, `SERVICE_NOT_FOUND`(COUNT인데 잘못된 service_id), `INVALID_INPUT`,
`MEMBERSHIP_PLAN_SERVICE_INACTIVE`(서비스가 비활성/삭제된 채로 활성화 시도)

### `POST /customers/{customerId}/memberships` — `OWNER`, `MANAGER`, `STAFF` — `payments` 배열로 변경 (2026-10-02)

고객에게 회원권을 판매(등록). 상품 값을 그대로 스냅샷으로 복사. 수납 화면에서 카드+현금처럼 나눠
낼 수 있어서 결제는 `payments` 배열로 받음(크레딧 충전 `POST /customers/{id}/credit`와 같은 모양) —
합계가 상품 가격과 정확히 같아야 함.
```json
{
  "plan_id": "uuid",
  "payments": [{ "method": "CARD", "amount": 150000 }, { "method": "CASH", "amount": 120000 }]
}
```
Response `201`
```json
{
  "membership_id": "uuid",
  "name": "발관리 6회권",
  "type": "COUNT",
  "service_id": "uuid",
  "service_name": "발관리",
  "total_amount": null,
  "remaining_amount": null,
  "total_count": 6,
  "remaining_count": 6,
  "price_paid": 270000,
  "payment_method": null,
  "purchased_at": "2026-10-02T12:00:00+09:00",
  "expires_at": "2027-03-31T12:00:00+09:00",
  "is_expired": false
}
```
`payment_method`는 `payments`의 결제수단이 전부 같을 때만 그 값, 섞여 있으면 `null`(6장 크레딧
충전과 같은 규칙). 비활성 상품 구매 시도 시 `409 MEMBERSHIP_PLAN_INACTIVE`. `payments` 합계가
상품 가격과 다르면 `400 INVALID_INPUT`. 구매 즉시 `membership_transactions`에
"회원권 구매"(양수, 충전량만큼) 한 줄이 같이 남음.

### `GET /customers/{customerId}/memberships` — `OWNER`, `MANAGER`, `STAFF`

그 고객이 산 회원권 전체(구매일 최신순, 만료/소진 여부와 무관하게 다 보여줌 — 필터링은 프론트에서).

### `GET /customers/{customerId}/memberships/{membershipId}/transactions` — `OWNER`, `MANAGER`, `STAFF`

그 회원권 하나의 적립/사용 장부(최신순). 형태는 `GET /customers/{id}/credit-transactions`(6장)와 동일.

에러: `CUSTOMER_NOT_FOUND`, `CUSTOMER_MEMBERSHIP_NOT_FOUND`, `MEMBERSHIP_PLAN_NOT_FOUND`, `MEMBERSHIP_PLAN_INACTIVE`

### `GET /memberships` — `OWNER`, `MANAGER`, `STAFF` — 신규 (2026-10-04)

고객 한 명이 아니라 **매장 전체** 회원권을 구매일 최신순으로 전부 평탄하게 내려줌 — 프론트
"회원권 이력" 페이지용. 응답 한 줄 = 회원권 하나, `GET /customers/{id}/memberships` 응답에
`customer_id`/`customer_name`/`customer_phone`을 평탄하게 끼워 넣은 모양(`CustomerMembershipOverviewResponse`).

### `PATCH /memberships/{membershipId}` — `OWNER`, `MANAGER` — 신규 (2026-10-04), 2026-10-05 `remaining_value` 추가

회원권의 **유효기간 + 남은 금액/횟수**를 직접 조정(이름/가격/충전량 등 나머지 스냅샷 필드는
안 건드림).
```json
{ "expires_at": "2027-01-01T14:59:59Z", "remaining_value": 7 }
```
`expires_at`을 `null`로 보내면 무기한 전환. `remaining_value`는 타입(AMOUNT/COUNT)에 맞는 필드
(`remaining_amount`/`remaining_count`)에 서비스 레이어가 알아서 반영 — **0 이상이면 원래
충전량(`total_amount`/`total_count`)을 넘겨도 제한 없음**(예약 차감용 `adjustRemaining()`과
달리 의도적인 관리자 보정이라 상한 클램프가 없음). 값이 실제로 바뀌면
`membership_transactions`에 `note: "직원 조정"`으로 변화량(`amount`)과 조정 후 잔액
(`balance_after`)을 기록. 두 필드 다 생략 가능(둘 다 `null`이면 아무것도 안 바뀜).

프론트에서는 고객 상세 모달의 "회원권" 탭(카드 목록 → 돋보기 버튼 → `MembershipDetailModal`)에서
씀 — 2026-10-05부터 실제로 사용되는 UI가 생김.

에러(공통): `CUSTOMER_MEMBERSHIP_NOT_FOUND`

### `POST /memberships/{membershipId}/refund` — `OWNER`, `MANAGER` — 신규 (2026-10-14, 뒤늦게 문서화 2026-10-31)

회원권 환불. 예약 환불(`POST /bookings/{id}/refund`, 6장)과 같은 `ProcessRefundRequest` 바디를
재사용 — 환불 금액/방법은 항상 **직원이 직접 입력**(상점마다 환불 정책이 달라서 시스템이 자동
계산/강제하지 않음), `creditRefundAmount`는 이 도메인엔 의미가 없어 무시됨.
```json
{
  "refunds": [{ "method": "CARD", "amount": 150000 }],
  "note": "고객 요청으로 환불"
}
```
`refunds` 합계가 `price_paid`(구매 당시 결제 금액)를 넘으면 `409 MEMBERSHIP_REFUND_EXCEEDS_PAID`.
이미 환불된 회원권이면 `409 MEMBERSHIP_ALREADY_REFUNDED`, `price_paid`가 0 이하(무료 지급 등)면
`409 MEMBERSHIP_NOT_REFUNDABLE`. 성공 시 **남은 금액/횟수는 즉시 0으로 소멸**(재사용 완전 차단) —
`membership_transactions`에 `note: "환불로 잔여 소멸"`로 변화량 기록 남김. 환불 자체는
`membership_refunds`에 줄 단위로 저장(`booking_refunds`와 동일 패턴). 응답은 `PATCH /memberships/{id}`
와 같은 `CustomerMembershipOverviewResponse`.

### `GET /memberships/{membershipId}/refunds` — all — 신규 (2026-10-14, 뒤늦게 문서화 2026-10-31)

그 회원권의 환불 내역(시간순). `payments`/`refunds` 줄 조회들과 같은 모양.
```json
[
  { "refund_id": "uuid", "method": "CARD", "amount": 150000, "refunded_by_name": "사장", "note": "고객 요청으로 환불", "refunded_at": "2026-10-14T12:00:00+09:00" }
]
```

에러(둘 다): `CUSTOMER_MEMBERSHIP_NOT_FOUND`

> **뒤늦게 문서화된 이유**: 두 엔드포인트 다 2026-10-14에 실제로 구현·배포까지 됐지만(회원권/구독
> 환불 기능 작업 때), 이 §12 목록·`docs/sequence.md`·`docs/test-scenarios.md` 어디에도 ID가
> 안 붙어있던 걸 2026-10-31 Customer/Staff/Booking 등 전 도메인 시퀀스 다이어그램 재검증 작업
> 중에 발견해서 뒤늦게 문서화함. 2026-11-01 테스트도 작성 완료(`docs/test-scenarios.md` 참고) —
> 잔여값이 모든 경우에 정확히 소멸하는지 red-green 검증까지 거침.

### 나중에 할 일
- ~~결제 모달에서 "회원권 차감" 연동~~ → **2026-10-02 해결**: `POST /bookings/{id}/payments`에
  `use_membership_id` 추가(3장 참고). COUNT 타입은 `service_id` 일치 검증 + 고정 1회 차감,
  AMOUNT 타입은 남은 금액만큼 clamp 차감. `bookings.membership_id`/`membership_delta`(V10)로
  재수정 시 리버스 후 재적용, `membership_transactions`에 사용/복구 기록 남김.
- ~~프론트 "회원권 관리" 페이지~~ → **2026-10-02 해결**: 서비스 관리 페이지와 같은 패턴으로 구축.
- ~~매장 전체 회원권 현황 조회/유효기간 수정~~ → **2026-10-04 해결**: 위 `GET /memberships`,
  `PATCH /memberships/{id}` 참고.
- ~~고객 상세에 "회원권" 탭~~ → **2026-10-05 해결**: 매장 전체 페이지 대신 고객 상세 모달
  (`CustomerFormModal`)에 "회원권"/"정기구독" 탭을 각각 분리해서 추가 — 검색+만료/소진 필터+
  페이지네이션(3개씩) + 돋보기 버튼으로 `PATCH /memberships/{id}` 조정까지 한 곳에서 처리.
  만료일로부터 3개월 지난 항목은 프론트에서 목록에 안 보이게 숨김(백엔드 필터링 아님).
- **만료 처리**: 지금은 `is_expired`를 조회 시점에 `expires_at`과 비교해서 계산만 함. 만료된
  회원권의 잔여량을 자동으로 0 처리하거나 별도 배치로 정리하는 로직은 없음(소규모라 아직은
  "만료 지났으면 그냥 못 씀" 정도로 충분하다고 판단, 필요해지면 재검토).

---

## 10. Subscription (정기구독) `[구현됨: 상품 CRUD, 고객 구매/조회, 결제 모달에서 차감, 매장 전체 현황, 고객 단위 조정(유효기간+항목별 잔여량), 환불]`

> 2026-10-03 신규, 2026-10-04 금액형(AMOUNT)·이월·서비스 무관(service-less) 항목 추가. 회원권
> (9장)과는 다른 세 번째 결제 소비 수단 — "6개월 구독에 큐티클제거 3회/월 + 포인트 30,000원/월"
> 처럼 **한 상품에 여러 항목**이 각각 자기만의 주기(WEEK/MONTH)로 묶여 있는 구조. 회원권은 상품
> 하나 = 서비스 하나(횟수형) 또는 서비스 없음(금액형)이라 이 다중 항목·다중 주기 구성을 표현할
> 수 없어서 별도 도메인으로 분리함.
>
> **항목(`subscription_plan_items`/`customer_subscription_items`)도 회원권처럼 금액형(AMOUNT)/
> 횟수형(COUNT) 두 종류**:
> - **COUNT**: 특정 서비스(`service_id`)에 묶임(필수), 주기당 `count_per_cycle`회. **항상 이월
>   없음** — 매 주기 `count_per_cycle`로 그대로 리셋(덧셈 아님).
> - **AMOUNT**: 회원권 금액형처럼 **서비스에 안 묶임**(아무 시술에나 사용 가능) — `service_id`를
>   보내면 안 되고, 대신 `name`으로 직접 이름을 지음(예: "포인트"). 주기당 `amount_per_cycle`원.
>   상품 단위로 **`allow_rollover` 이월 옵션**을 켤 수 있음 — 꺼져있으면(기본값) COUNT와 동일하게
>   매 주기 그대로 리셋, 켜져있으면 매 리필마다
>   `remaining_amount = amount_per_cycle + min(이전 remaining_amount, rollover_cap_amount)`로
>   재계산(상한이 있어서 몇 주기를 건너뛰어도 무한히 안 쌓임 — `rollover_cap_amount` 필수).
>   **COUNT 타입은 의도적으로 이월을 지원하지 않음**: 사용자가 직접 검토 후 내린 결정 — 이월이
>   생기면 나중에 환불 기능을 만들 때 "이 잔여분이 어느 구매/주기에서 왔는지" 추적이 필요해져서
>   복잡해짐. AMOUNT 이월도 같은 문제가 있어서 환불 설계 시 반드시 재검토 필요
>   (`project_vela_subscription_plan` 메모 참고).
> - 스케줄러/배치 없이 조회·사용 시점에 지연 계산(`CustomerSubscriptionItem.refillIfDue()`) —
>   회원권 `is_expired`와 같은 "조회할 때 계산" 철학.
>
> **상품(`subscription_plans`+`subscription_plan_items`)과 실제 구매 기록
> (`customer_subscriptions`+`customer_subscription_items`)을 분리**한 스냅샷 패턴(회원권/예약과
> 동일) — 상품을 나중에 수정/삭제해도 이미 판 구독은 구매 시점 구성 그대로 유지됩니다.
> 상품의 항목(`subscription_plan_items`)은 **개별 수정이 없고 수정 시 통째로 지우고 다시
> 생성**(`PATCH`가 `items` 배열을 전부 교체). 사용/리필 이력은 `subscription_transactions`에
> 회원권·크레딧과 같은 패턴으로 남습니다.

### `POST /subscription-plans` — `OWNER`, `MANAGER`
```json
{
  "name": "큐티클 + 포인트 구독",
  "price": 100000,
  "duration_months": 3,
  "items": [
    { "service_id": "uuid(큐티클제거)", "type": "COUNT", "count_per_cycle": 3, "cycle_unit": "MONTH", "allow_rollover": false },
    { "name": "포인트", "type": "AMOUNT", "amount_per_cycle": 30000, "cycle_unit": "MONTH", "allow_rollover": true, "rollover_cap_amount": 20000 }
  ]
}
```
`cycle_unit`은 `WEEK` 또는 `MONTH`, 항목마다 다르게 섞어도 됨. `items`는 최소 1개 필수. 항목별
`type`에 따라 필드가 갈림(어기면 `400 INVALID_INPUT`):
- `COUNT`: `service_id`+`count_per_cycle` 필수. `name`/`amount_per_cycle`/`rollover_cap_amount`
  넣으면 안 됨. `allow_rollover`는 `false`(또는 생략)만 가능.
- `AMOUNT`: `name`+`amount_per_cycle` 필수. `service_id`/`count_per_cycle` 넣으면 안 됨.
  `allow_rollover: true`면 `rollover_cap_amount` 필수, `false`(또는 생략)면 `rollover_cap_amount`
  넣으면 안 됨. `allow_rollover` 자체는 `Boolean`(nullable)이라 아예 안 보내도 `false` 취급.

### `GET /subscription-plans` — `OWNER`, `MANAGER`, `STAFF`

삭제 안 된 상품 전체 목록(비활성 포함). 각 상품에 `items` 배열 포함, 각 항목은
```json
{
  "item_id": "uuid", "service_id": null, "service_name": "포인트",
  "type": "AMOUNT", "count_per_cycle": null, "amount_per_cycle": 30000,
  "cycle_unit": "MONTH", "allow_rollover": true, "rollover_cap_amount": 20000,
  "service_inactive": false
}
```
`service_id`는 COUNT만 값이 있고 AMOUNT는 항상 `null`. `service_name`은 COUNT면 실제 서비스명,
AMOUNT면 직접 지은 `name`이 그대로 들어감(둘 다 항상 값이 있음 — 프론트는 이 필드 하나만 보면 됨).

> **추가(2026-11-06)**: 항목의 `service_inactive`는 COUNT 타입이고 연결된 서비스가
> 비활성화됐거나 삭제됐으면 `true`(AMOUNT는 항상 `false`). 상품 응답에도 같은 이름의
> `service_inactive`가 있는데, 이건 **항목 중 하나라도** `service_inactive`가 true면 true —
> 프론트가 "서비스가 종료되어 못 씁니다" 안내를 어디에 보여줄지(상품 배너 vs 항목별 표시)
> 둘 다 판단할 수 있게 함.

### `PATCH /subscription-plans/{planId}` — `OWNER`, `MANAGER`

`items`는 **통째로 교체**(기존 줄 전부 삭제 후 요청으로 재생성) — 이미 팔린 구독
(`customer_subscription_items`)은 스냅샷이라 영향 없음. 나머지(이름/가격/기간/활성상태)도 전체 수정.

> **추가(2026-11-06)**: 구성 항목 중 하나라도(COUNT 타입) 연결된 서비스가 비활성/삭제된
> 상태에서 `is_active`를 `true`로 바꾸려고 하면 `409 SUBSCRIPTION_PLAN_SERVICE_INACTIVE`로
> 거부됩니다 — 회원권과 같은 원칙. 서비스를 먼저 살리거나, 그 항목을 요청에서 빼거나 다른
> 서비스로 바꾸면 활성화할 수 있음. 비활성 상태를 유지하는 수정(이름만 바꾸는 등)은 그대로 허용.
>
> 서비스 쪽을 비활성화하면(`PATCH /services/{id}`) 이 구성 항목으로 포함한 구독 상품이
> **연쇄적으로** 자동 비활성화될 수 있습니다 — 회원권은 "상품 1개 = 서비스 1개"라 서비스가
> 죽으면 상품도 바로 죽지만, 구독은 상품 1개에 항목이 여러 개라 그중 **하나만** 죽어도 상품
> 전체가 비활성화됩니다(부분 비활성 대신 단순한 전체 비활성을 택함 — §3 `PATCH
> /services/{serviceId}` 참고). 이미 산 고객의 구독은 영향 없음(`customer_subscriptions`/
> `customer_subscription_items`가 구매 시점 스냅샷).

### `DELETE /subscription-plans/{planId}` — `OWNER`, `MANAGER`

회원권 상품과 같은 패턴 — **활성 상태면 삭제 불가**. 위반 시 `409 SUBSCRIPTION_PLAN_STILL_ACTIVE`.

에러: `SUBSCRIPTION_PLAN_NOT_FOUND`, `SERVICE_NOT_FOUND`, `INVALID_INPUT`,
`SUBSCRIPTION_PLAN_SERVICE_INACTIVE`(서비스가 비활성/삭제된 채로 활성화 시도)

### `POST /customers/{customerId}/subscriptions` — `OWNER`, `MANAGER`, `STAFF`

고객에게 구독을 판매(등록). 상품 값+모든 항목을 스냅샷으로 복사, 만료일은 구매일+`duration_months`.
결제는 회원권처럼 `payments` 배열(합계가 상품 가격과 정확히 같아야 함).
```json
{ "plan_id": "uuid", "payments": [{ "method": "CARD", "amount": 100000 }] }
```
Response `201`
```json
{
  "subscription_id": "uuid",
  "name": "큐티클 + 포인트 구독",
  "price_paid": 100000,
  "payment_method": "CARD",
  "purchased_at": "2026-10-04T12:00:00+09:00",
  "expires_at": "2027-01-04T12:00:00+09:00",
  "is_expired": false,
  "items": [
    {
      "item_id": "uuid", "service_id": null, "service_name": "포인트",
      "type": "AMOUNT", "count_per_cycle": null, "amount_per_cycle": 30000,
      "cycle_unit": "MONTH", "allow_rollover": true, "rollover_cap_amount": 20000,
      "remaining_count": null, "remaining_amount": 30000,
      "next_refill_at": "2026-11-04T12:00:00+09:00"
    }
  ]
}
```
구매 직후엔 이전 주기가 없어서 이월 계산 없이 `amount_per_cycle`(또는 `count_per_cycle`)이
그대로 초기값. 비활성 상품 구매 시도 시 `409 SUBSCRIPTION_PLAN_INACTIVE`. `payments` 합계가
상품 가격과 다르면 `400 INVALID_INPUT`. 구매 즉시 각 항목에 `subscription_transactions`
"구독 구매" 한 줄씩 남음.

### `GET /customers/{customerId}/subscriptions` — `OWNER`, `MANAGER`, `STAFF`

그 고객이 산 구독 전체(구매일 최신순). **조회할 때마다 각 항목의 지난 주기를 검사해서
지연 리필을 적용**(COUNT/AMOUNT-이월없음은 리셋, AMOUNT-이월있음은 위 공식으로 재계산) —
변화가 있으면 `subscription_transactions`에 "정기 리필" 기록.

### `GET /customers/{customerId}/subscriptions/{subscriptionId}/items/{itemId}/transactions` — `OWNER`, `MANAGER`, `STAFF`

그 구독 항목 하나의 적립(구매/리필)/사용 장부(최신순). `amount`는 COUNT면 횟수, AMOUNT면 원 단위.

에러: `CUSTOMER_NOT_FOUND`, `CUSTOMER_SUBSCRIPTION_NOT_FOUND`, `CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND`,
`SUBSCRIPTION_PLAN_NOT_FOUND`, `SUBSCRIPTION_PLAN_INACTIVE`

### `GET /subscriptions` — `OWNER`, `MANAGER`, `STAFF` — 신규 (2026-10-04)

고객 한 명이 아니라 **매장 전체** 구독을 구매일 최신순으로 전부 내려줌 — 프론트 "정기구독 이력"
페이지용. 한 구독에 항목이 여러 개일 수 있어서 **항목 하나당 한 줄로 평탄화**(결제 모달의 구독
차감 피커와 같은 방식) — 응답 한 줄 = `GET /customers/{id}/subscriptions` 한 항목에
`subscription_id`/`customer_id`/`customer_name`/`customer_phone`/구독 레벨 필드(`name`,
`price_paid`, `payment_method`, `purchased_at`, `expires_at`, `is_expired`)를 평탄하게 끼워 넣은
모양(`CustomerSubscriptionOverviewResponse`). 조회 시점 지연 리필도 똑같이 적용됨.

### `PATCH /subscriptions/{subscriptionId}` — `OWNER`, `MANAGER` — 신규 (2026-10-05)

구독의 **유효기간만** 수정(이름/가격 등 나머지 스냅샷 필드는 안 건드림). 회원권과 달리 구독엔
무기한이 없어서 `expires_at`은 항상 값이 있어야 함(`@NotNull`, 생략/`null`이면 `400`).
```json
{ "expires_at": "2027-05-10T14:59:59Z" }
```
에러: `CUSTOMER_SUBSCRIPTION_NOT_FOUND`

### `PATCH /subscriptions/items/{itemId}` — `OWNER`, `MANAGER` — 신규 (2026-10-05)

구독 항목 **하나**(서비스별)의 남은 금액/횟수를 직접 조정 — 주기당 지급량
(`amount_per_cycle`/`count_per_cycle`)을 넘겨도 제한 없음(회원권 `remaining_value`와 같은
관리자 보정 철학). 구독 레벨이 아니라 항목 레벨 id로 호출하는 점에 주의 — 구독 하나에 항목이
여러 개면 항목마다 따로 호출해야 함.
```json
{ "remaining_value": 7 }
```
`remaining_value`는 `@NotNull` + `@Min(0)`(음수면 `400`). 값이 실제로 바뀌면
`subscription_transactions`에 `note: "직원 조정"`으로 변화량/조정 후 잔액 기록.

에러: `CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND`

프론트에서는 두 엔드포인트 다 고객 상세 모달의 "정기구독" 탭(카드 목록 → 돋보기 버튼 →
`SubscriptionAdjustModal`)에서 한 모달로 같이 씀 — "저장" 한 번에 바뀐 값들(유효기간 1건 +
항목별 N건)만 골라 순서대로 호출(동시에 보내면 React Query 캐시 재조회 응답이 역전될 수 있어서
`await`로 하나씩 순차 처리).

### 예약 결제에서 구독 차감

`POST /bookings/{id}/payments`에 `use_subscription_item_id` 추가(3장의 `use_membership_id`와 완전히
같은 방식, 회원권과 거의 동일한 타입별 분기):
- **COUNT**: 이 예약의 시술(`service_id`)이 그 구독 항목에 연결된 서비스와 **일치해야 하고**
  (`409 SUBSCRIPTION_SERVICE_MISMATCH`), **고정 1회 차감으로 남은 청구액 전부를 커버**.
- **AMOUNT**: 서비스에 안 묶여 있어서 **서비스 일치 검증 자체를 건너뜀**(회원권 금액형과 동일 —
  아무 예약에나 사용 가능). 남은 청구액과 잔액 중 **작은 값만큼만 clamp 차감**(회원권 금액형과
  동일한 `min(remaining, remainingDue)` 규칙).

차감 직전에 조회와 같은 지연 리필을 한 번 더 검사(결제 시점에 이미 다음 주기로 넘어가 있었는데
아직 아무도 조회를 안 한 경우 대비). 리필 후에도 잔액/횟수가 0이면 `409 SUBSCRIPTION_NO_REMAINING`.
만료된 구독이면 `409 SUBSCRIPTION_EXPIRED`.

처리 순서는 **회원권 → 구독 → 선결제 크레딧** — 회원권으로 못 채운 나머지 청구액을 구독이,
구독으로도 못 채운 나머지를 크레딧이 채움. `bookings.subscription_item_id`/`subscription_delta`로
회원권과 똑같은 "리버스 후 재적용" 패턴(재수정/삭제 시 먼저 복구 후 다시 계산, COUNT는 복구도
항상 +1, AMOUNT는 실제 차감됐던 금액만큼 복구) 및 결제 모달 재조회 시 복원
(`BookingResponse.subscription_item_id`/`subscription_amount`)을 지원. 재수정 시 "이미 적용돼
있던 항목을 그대로 유지"하는 경우엔 만료/소진 검증을 건너뜀(회원권과 동일한 `isSameAsBefore` 로직).

### `POST /subscriptions/{id}/refund` — `OWNER`, `MANAGER` — 신규 (2026-10-14, 뒤늦게 문서화 2026-10-31)

구독 환불. 회원권 환불(9장)과 같은 `ProcessRefundRequest` 바디 재사용(환불 금액/방법은 항상
직원이 직접 입력), 단 **구독 하나에 항목이 여러 개일 수 있어서 응답이 단건이 아니라 배열**
(`CustomerSubscriptionOverviewResponse` 목록, 항목 하나당 한 줄 — `GET /subscriptions`와 같은
평탄화 모양).
```json
{
  "refunds": [{ "method": "CARD", "amount": 100000 }],
  "note": "고객 요청으로 환불"
}
```
`refunds` 합계가 `price_paid`를 넘으면 `409 SUBSCRIPTION_REFUND_EXCEEDS_PAID`. 이미 환불된
구독이면 `409 SUBSCRIPTION_ALREADY_REFUNDED`, `price_paid`가 0 이하면 `409
SUBSCRIPTION_NOT_REFUNDABLE`. 성공 시 **그 구독에 속한 모든 항목의 잔여 금액/횟수가 전부 0으로
소멸**(항목마다 이월 여부와 무관하게 동일하게 적용, 비례 계산 없음) — `subscription_transactions`에
항목마다 `note: "환불로 잔여 소멸"`로 기록. 환불 자체는 `subscription_refunds`에 줄 단위로 저장.

### `GET /subscriptions/{id}/refunds` — all — 신규 (2026-10-14, 뒤늦게 문서화 2026-10-31)

그 구독의 환불 내역(시간순). 회원권 환불 내역 조회와 같은 모양.

에러(둘 다): `CUSTOMER_SUBSCRIPTION_NOT_FOUND`

> **뒤늦게 문서화된 이유**: 회원권 환불(9장 `MBR-07`/`MBR-08`)과 같은 이유 — 2026-10-14에
> 회원권/구독 환불이 같이 구현·배포됐지만 문서화가 안 됐던 걸, 2026-10-31 전 도메인 시퀀스
> 다이어그램 재검증 작업 중 회원권 쪽을 먼저 찾고 나서 "구독도 똑같이 빠져있을 것"이라고
> 예상하고 확인해서 발견함. 2026-11-01 테스트도 작성 완료(`docs/test-scenarios.md` 참고) —
> 구독 하나에 항목이 여러 개여도 전부 소멸하는지(`SUB-08-S01`)는 red-green 검증까지 거침.

### 나중에 할 일
- ~~고객 상세에 "구독" 탭~~ → **2026-10-05 해결**: 고객 상세 모달(`CustomerFormModal`)에
  "회원권"/"정기구독" 탭을 각각 분리해서 추가 — 검색+만료/소진 필터+페이지네이션(3개씩) +
  돋보기 버튼으로 `PATCH /subscriptions/{id}`·`PATCH /subscriptions/items/{id}` 조정까지 한 곳
  에서 처리. 매장 전체 "정기구독 이력" 페이지(`GET /subscriptions`)는 그대로 유지. 만료일로부터
  3개월 지난 항목은 프론트에서 목록에 안 보이게 숨김(백엔드 필터링 아님).
- ~~프론트 전체~~ → **2026-10-02~10-04 해결**: "정기구독 관리" 상품 페이지(금액형/이월 설정 폼
  포함), 결제 모달 "구독 차감" 버튼/피커(금액형은 회원권처럼 편집 가능한 차감액 입력), 수납
  페이지 "구독 판매" 액션, "정기구독 이력" 페이지까지 전부 구축됨.
- ~~예약 삭제 시 구독 복구~~ → **2026-10-10 사실상 해결**: `deleteBooking()` 자체는 여전히
  크레딧만 되돌리고 회원권/구독 사용분을 안 되돌리는 코드지만, 이제 `paymentConfirmedAt != null`인
  예약은 삭제 자체가 `BOOKING_PAYMENT_CONFIRMED`로 막혀서 이 경로를 탈 수가 없음 — 지우려면
  반드시 먼저 결제를 리셋해야 하고, 리셋이 이미 회원권/구독을 정상 복구함. 회원권 쪽도 동일 전제로
  막혀 있어서 같은 이유로 이제 안전함(코드 자체를 고친 게 아니라 도달 불가능하게 만든 것 — 코드는
  여전히 미완성 상태로 남아있으니 나중에 `deleteBooking()`을 다른 용도로 재사용할 일이 생기면
  주의할 것).
- ~~환불 기능~~ → **2026-10-14 해결**: 아래 `POST`/`GET /subscriptions/{id}/refund(s)` 참고.
  2026-10-05에 고민했던 "남은 사용량÷원 충전량 비율로 환불액 자동 산정" 방식은 **채택 안 함** —
  AMOUNT 이월 잔액의 "어느 구매/주기에서 온 돈인지" 추적 문제를 실제로 풀지 않고, 회원권/예약
  환불과 같은 "직원이 금액을 직접 입력" 방식으로 단순화해서 그 문제 자체를 우회함(비율 계산이
  필요 없어짐). 대신 환불하면 **모든 항목의 잔여량이 통째로 0으로 소멸**(이월 여부와 무관하게
  항목별 비례 계산 없음) — 부분 환불이라는 개념이 없는 건 회원권과 동일.
- **구매 시점 유효기간 보정 UX**: 지금은 `expires_at = 구매 시각 + duration_months`로 서버가
  고정 계산. 사용자가 구매 시점에 달력으로 시작/종료일을 직접 보정하고 싶어함(월말 정렬 등) —
  아직 설계 중, `project_vela_subscription_plan` 메모 참고.

---

## 11. Notification (알림) `[구현됨: 전체]` — 신규 (2026-11-10)

> 헤더 종모양 아이콘 — 같은 매장 안에서 오너/직원이 한 액션(직원 추가·수정, 서비스 추가·수정,
> 회원권/정기구독 상품 추가·수정, 회원권/정기구독 판매, 예약 생성, 예약 결제 완료·취소, 선결제
> 충전)을 **실시간으로** 다른 접속자들에게 보여주는 활동 로그. `ShopActivity` 한 테이블이
> 두 가지 역할을 동시에 함 — (1) **감사 로그**(audit log): 누가 뭘 언제 했는지 영구 보존(삭제
> 로직 없음, `GET /notifications`는 항상 최근 30개만 보여주지만 DB엔 전부 남음), (2) **실시간
> 피드의 데이터 소스**: 새 행이 저장되는 순간 SSE로 그 매장에 연결된 모든 브라우저 탭에 바로
> 전달됨.
>
> **왜 SSE인가**: 폴링처럼 불필요한 요청을 반복하지 않고, WebSocket처럼 양방향이 필요 없는
> "서버 → 클라이언트 단방향 알림"에 딱 맞는 가벼운 표준 HTTP 기술이라 선택. Spring의
> `SseEmitter`는 비동기라 연결 하나당 서버 스레드를 계속 붙잡지 않음 — 매장당 몇 명 수준의
> 동시 접속(또는 매장 100개 이상 규모까지)엔 전혀 부담 없는 방식(단일 인스턴스 배포 전제,
> 나중에 서버를 여러 대로 늘리면 인스턴스별로 연결 목록이 따로 놀아서 Redis pub/sub 같은 걸
> 끼워야 함 — 지금은 그 단계 아님).
>
> **인증**: 브라우저 `EventSource`는 커스텀 헤더(`Authorization`)를 못 보내서, 이 스트림만
> 예외적으로 **쿼리스트링 `?token=`으로도 JWT를 받습니다**(`JwtAuthenticationFilter`가 헤더
> 없으면 쿼리파라미터를 fallback으로 봄 — 다른 모든 엔드포인트는 여전히 헤더만 씀).

### `GET /notifications/stream` — `OWNER`, `MANAGER`, `STAFF` `NOTIF-01`

SSE 스트림 구독(`Content-Type: text/event-stream`). 쿼리스트링으로 토큰 전달:
`GET /notifications/stream?token=eyJ...`. 연결 직후 `event: connected` 한 번, 이후 같은 매장에
새 활동이 생길 때마다 `event: activity`로 아래와 같은 데이터가 옴(`GET /notifications` 응답
항목 하나와 동일한 모양):
```
event: activity
data: {"activity_id":"uuid","actor_name":"김사장","message":"김사장님이 예약을 생성했어요","created_at":"2026-11-10T21:23:10+09:00","target_type":"BOOKING","target_id":"uuid","target_date":"2026-11-10"}
```
연결은 30분 유휴 시 타임아웃(브라우저 `EventSource`가 자동 재연결).

### `GET /notifications` — `OWNER`, `MANAGER`, `STAFF` `NOTIF-02`

최근 활동 30개(최신순). 페이지네이션 없음 — 그 이상은 DB엔 남아있지만 이 알림 피드에선 안 보여줌
(§0 "나중에 할 일" 페이지네이션 정책과 같은 "지금 규모엔 과함" 판단).
```json
[
  {
    "activity_id": "uuid",
    "actor_name": "김사장",
    "message": "김사장님이 예약을 생성했어요",
    "created_at": "2026-11-10T21:23:10+09:00",
    "target_type": "BOOKING",
    "target_id": "uuid",
    "target_date": "2026-11-10"
  }
]
```
`target_type`/`target_id`/`target_date`는 **알림 클릭 시 해당 화면으로 바로 이동**시키기 위한
정보(전부 nullable). `target_type`은 `BOOKING`/`STAFF`/`SERVICE`/`MEMBERSHIP_PLAN`/
`SUBSCRIPTION_PLAN`/`CUSTOMER` 중 하나. `target_date`는 `BOOKING`일 때만 값이 있음(캘린더를
그 날짜로 먼저 넘긴 뒤 상세를 열기 위함). 그룹 예약(여러 서비스 한 방문)도 `target_type`은
그냥 `BOOKING`이고 `target_id`는 그 그룹에 속한 예약 중 아무 하나(대표 1건)의 id — 프론트
예약 상세 화면이 `booking_group_id`로 같은 그룹 멤버를 전부 찾아서 보여주는 기존 로직을
그대로 재사용하기 때문에, 그룹 전용 타입/id가 따로 필요 없음.

> **기록되는 액션(2026-11-10 기준)**: 서비스 추가/수정, 회원권/정기구독 상품 추가/수정, 고객에게
> 회원권/정기구독 판매, 선결제 충전, 직원 추가/수정, 예약 생성(단건·그룹), 예약 결제 완료/취소
> (단건·그룹). 그 외 액션(환불, 상담, 서비스/상품 삭제 등)은 아직 연결 안 됨 — 필요해지면
> 각 서비스 메서드에 `shopActivityService.record(shopId, actorShopUserId, "메시지", targetType,
> targetId)` 한 줄만 추가하면 되는 구조.

---

## 12. Admin (관리자) `[구현됨: 전체]` — 신규 (2026-11-22)

> SUPER_ADMIN 전용 콘솔. 사장님/직원 로그인(`AuthController`/`AuthService`)과 **완전히 독립된
> 코드 경로**로 의도적으로 분리함(`AdminAuthController`/`AdminAuthService`) — 같은 코드를
> 공유하면 한쪽이 털렸을 때 관리자 계정까지 같이 위험해지고, 비밀번호 하나만 새도 바로 들어가게
> 된다는 우려 때문. 인증은 TOTP(Google Authenticator, RFC 6238) 2차 인증이 필수이고, 외부 API
> 호출 없이 서버가 직접 계산/검증함(`AdminTotpVerifier`, `dev.samstevens.totp` 라이브러리).
>
> SUPER_ADMIN 계정도 내부적으로 매장 1개(`Shop`, slug=`__admin__`)+`ShopUser` 1개를 가짐(1회성
> 마이그레이션으로 생성) — JWT 파이프라인(`shopUserId`/`shopId` non-nullable)을 전혀 안 건드리고
> 그대로 통과시키기 위한 기술적 앵커일 뿐, 이 더미 매장엔 실제 예약/고객 데이터가 전혀 안 쌓임.

### `POST /admin/auth/login` — public `ADM-AUTH-01`

```json
{ "email": "admin@velabook.co.kr", "password": "...", "totp_code": "123456" }
```
비밀번호와 TOTP 코드가 둘 다 맞아야 `SUPER_ADMIN` 역할의 토큰이 발급됨. `role=SUPER_ADMIN`이 아닌
`User`는 비밀번호가 맞아도 거부(`LOGIN_FAILED`) — 사장님 계정으로는 이 엔드포인트에 들어올 수 없음.
응답 모양은 `/auth/login`과 동일한 `LoginResponse`.

### `GET /settings/maintenance` — public `ADM-SET-01`

점검모드 on/off + 안내문구. 로그인 화면에서도 봐야 해서 인증 없이 공개(민감정보 없음).
```json
{ "enabled": false, "message": "" }
```

### `PUT /admin/settings/maintenance` — `SUPER_ADMIN` `ADM-SET-02`

`admin_settings`의 `maintenance_mode` 행 하나를 덮어씀(히스토리 없음, 설계상 의도 — 변경 이력은
공지사항이 대신함). 저장된 값이 JSON 파싱에 실패하면(데이터 오염 등) 조회 시 `enabled: false`로
안전하게 떨어짐.

### `GET /changelog` — all(+`SUPER_ADMIN`) `CHLG-01`

공지사항 목록. **긴급 > 공지 > 업데이트** 순서, 같은 유형 안에서는 게시일(`released_at`) 최신순
(2026-11-22 정렬 기준 확정). `is_active=false`인 항목도 이 목록엔 포함됨(관리자 화면에서 다시 켤 수
있어야 해서) — 헤더의 사용자용 뱃지/목록만 `is_active` 필터링함(프론트 책임).
```json
[{ "id": "uuid", "type": "URGENT", "version": null, "title": "...", "description": "<p>...</p>",
   "released_at": "2026-11-22", "is_active": true }]
```

### `POST /admin/changelog` — `SUPER_ADMIN` `CHLG-02`

```json
{ "type": "UPDATE", "version": "1.2.0", "title": "...", "description": "<p>...</p>",
  "released_at": "2026-11-22", "is_active": true }
```
`type=UPDATE`일 때만 `version`이 필수(서비스 레이어 검증, `INVALID_INPUT`) — 그 외 타입은 뭘
보내도 항상 `null`로 저장됨(데이터 정합성 보장).

### `PUT /admin/changelog/{id}` — `SUPER_ADMIN` `CHLG-03`

본문(`description`, 리치 텍스트 HTML)에서 더 이상 참조되지 않는 이미지를 S3에서 같이 정리함 —
수정 전/후 본문에서 `/changelog/images/{uuid}.{ext}` 패턴을 정규식으로 추출해 집합 차이(old−new)만
`DeleteObjectRequest`로 지움. 이미지 레지스트리 테이블 없이 HTML 자체를 출처로 삼는 방식(데이터
볼륨이 작아 이 정도로 충분하다는 판단).

### `DELETE /admin/changelog/{id}` — `SUPER_ADMIN` `CHLG-04`

본문에 있던 이미지를 전부 S3에서 지운 뒤 엔트리를 삭제.

### `POST /changelog/seen` — all(+`SUPER_ADMIN`) `CHLG-05`

본인(`User`)의 `last_seen_changelog_at`을 지금 시각으로 갱신. **STAFF 세션은 `userId` 클레임이
없어서(User/ShopUser 분리, 2026-10-24) 호출해도 조용히 무시**(예외 없음) — 프론트도 STAFF에게는
애초에 뱃지 자체를 안 보여줘서 이 엔드포인트를 호출할 일이 없음.

### `POST /admin/changelog/images` (multipart) — `SUPER_ADMIN` `CHLG-06`

리치 텍스트 에디터의 이미지 버튼/드래그앤드롭/붙여넣기가 호출. `jpg/png/webp/gif`만 허용
(`INVALID_INPUT`), `changelog-images/{uuid}.{ext}` 키로 비공개 버킷에 저장하고 파일명만 돌려줌.
```json
{ "filename": "3f2a1b9c-....png" }
```

### `GET /changelog/images/{filename}` — public `CHLG-07`

본문에 박힌 `<img src>`가 직접 호출(`Authorization` 헤더를 못 보냄). 파일명 형식을 엄격히
검증(`^[0-9a-fA-F-]{36}\.(jpg|jpeg|png|webp|gif)$`)한 뒤 presigned GET URL로 **302 리다이렉트**만
해줌 — presign 자체는 순수 로컬 HMAC 서명이라 호출마다 네트워크 비용 없음, 실제 객체는 여전히
비공개 버킷에 남아있음.

### `GET /tutorials` — all(+`SUPER_ADMIN`) `TUT-01`

현재 경로의 가이드 투어를 조회(쿼리 `routePath`). 등록된 게 없으면 `204 No Content`.
```json
{ "id": "uuid", "route_path": "/owner/bookings", "title": "예약 관리 화면 가이드",
  "steps": [{ "selector": "[class*=\"addBtn_\"]", "title": "예약 추가", "content": "..." }],
  "updated_at": "..." }
```
`steps`는 DB엔 JSON 문자열 한 컬럼으로 저장되고(`Tutorial.steps`), 응답에서만 배열로 펼쳐짐.
프론트는 `driver.js`로 각 스텝의 `selector`를 순서대로 스포트라이트+툴팁 표시함. 이 앱은 CSS
Modules를 써서 실제 클래스명에 빌드 해시가 붙으므로(`sidebarAddBtn_12nd0_181`처럼), 관리자가
셀렉터를 입력할 땐 정확한 클래스 대신 `[class*="로컬이름_"]` 형태(포함 매칭)를 써야 함 — 운영
빌드에서도 읽을 수 있는 이름 접두사는 항상 남는다는 걸 확인함(해시만 쓰는 게 아님).

### `PUT /admin/tutorials` — `SUPER_ADMIN` `TUT-02`

```json
{ "route_path": "/owner/bookings", "title": "예약 관리 화면 가이드",
  "steps": [{ "selector": ".addBtn", "title": "...", "content": "..." }] }
```
`route_path` 기준 upsert — 이미 등록된 경로면 그대로 덮어씀. `steps`는 1개 이상 필수
(`@NotEmpty`, `INVALID_INPUT`), 각 스텝의 `selector`/`title`/`content`도 전부 필수.

### `DELETE /admin/tutorials/{id}` — `SUPER_ADMIN` `TUT-03`

### `GET /admin/tutorials` — `SUPER_ADMIN` `TUT-04`

전체 가이드 투어 목록(관리 화면용).

### `GET /admin/shops` — `SUPER_ADMIN` `ADM-SHOP-01`

매장 전체 목록(쿼리 `page`, `size`, `name`, `is_active`). `name`은 매장명/slug/대표자명(owner의
이름)에 대한 부분일치 검색(대소문자 무시). `plan_name`은 아직 구독/플랜 도메인과 안 엮여있어
항상 `null`(2026-11-22 기준 — 플랜 기능 자체를 다단계 요금제로 안 가기로 해서 보류 중).
```json
{ "items": [{ "shop_id": "uuid", "name": "벨라", "slug": "...", "plan_name": null,
  "owner_name": "이현규", "business_number": null, "is_active": true, "created_at": "..." }],
  "total": 2, "page": 0, "size": 15 }
```

### `PATCH /admin/shops/{id}` — `SUPER_ADMIN` `ADM-SHOP-02`

매장명/활성상태/사업자 정보(사업자등록번호/상호명/대표자명/업태/종목/사업장주소)를 한 번에 수정.
상호명/업태/종목은 이 화면 전용으로 2026-11-22 새로 추가된 컬럼(기존 오너 본인 설정 화면의
"사업자 정보"엔 등록번호/대표자명/주소만 있었음).

**2026-11-24 추가** — 요청에 `plan_id`가 실려오면 플랜 배정도 같이 처리함(`null`이면 해제).
이 로직은 "구독 관리" 화면(`ADM-SUB-03`)과 완전히 공유하는 `ShopPlanAssignmentService`에
위임됨 — 다운그레이드로 새 플랜의 `max_staff`를 넘으면 그 매장 직원 전원을 비활성화하고 알림을
남기는 캐스케이드까지 포함(자세한 건 12-1장 "플랜 관리" 참고).

### `GET /admin/shops/{id}/staff` — `SUPER_ADMIN` `ADM-SHOP-03`

그 매장의 직원(`ShopUser`) 전체 목록 — Owner > Manager > Staff 순, 같은 역할 안에서는 이름순으로
정렬해서 돌려줌. 매장 상세 모달의 "직원 계정" 탭에서 조회 전용으로 씀(수정 기능 없음).

### `GET /admin/users` — `SUPER_ADMIN` `ADM-USER-01`

사용자(`User`) 전체 목록(쿼리 `page`, `size`, `search`, `role`, `is_active`). User/ShopUser
분리(2026-10-24) 이후론 **이 테이블엔 OWNER와 SUPER_ADMIN만 존재**함 — MANAGER/STAFF는
`ShopUser` 전용 역할이라 `User` 행 자체가 없음. `shops_info`는 그 User가 소유한 매장 이름(항상
0개 또는 1개, 2026-11-22부터 ★ 표시는 뺌 — 이 화면에 뜨는 행이 전부 소유자라 구분할 의미가
없어서).

### `PATCH /admin/users/{id}/role` — `SUPER_ADMIN` `ADM-USER-02`

```json
{ "role": "SUPER_ADMIN" }
```
`OWNER`/`SUPER_ADMIN` 사이만 변경 가능(`MANAGER`/`STAFF`로는 못 바꿈 — `User.role`엔 존재할 수
없는 값이라 `INVALID_INPUT`). **본인 계정의 역할은 못 바꿈**(자기잠금 방지, `INVALID_INPUT`).

### `PATCH /admin/users/{id}/status` — `SUPER_ADMIN` `ADM-USER-03`

```json
{ "is_active": false }
```
**본인 계정은 비활성화 못 함**(자기잠금 방지). 매장/계정 비활성화는 2026-11-22부터 실제 로그인
차단으로 이어짐 — 자세한 흐름은 `docs/sequence.md` §11 및 `AUTH-03`/`AUTH-04` 참고.

### 나중에 할 일

- `/admin/stats` — 통계 관리는 당분간 사이드바 메뉴에서 숨김(화면은 남아있지만 여전히 목업).
  플랜/구독 관리는 2026-11-24에 실제로 만들어짐(바로 아래 12-1/12-2장 참고) — 더 이상 보류 아님.

---

## 12-1. Plan (플랜 관리) `[구현됨: 전체]` — 신규 (2026-11-24)

> SUPER_ADMIN 전용. Vela가 매장에 과금하는 SaaS 요금제 — 매장이 자기 고객에게 파는
> `MembershipPlan`/`SubscriptionPlan`(9·10장)과 완전히 별개 도메인(백엔드 패키지도
> `domain/plan/`으로 분리, `domain/subscription/`과 안 겹침). 다단계 요금제는 이 시장(단일 매장
> 소상공인)엔 안 맞는다고 판단해서([[project_vela_saas_monetization_roadmap]] 참고) 당장은
> "테스트 플랜" 1개만 운영하지만, CRUD 구조 자체는 플랜 N개를 받을 수 있게 만듦 — 나중에 실제로
> 여러 요금제가 필요해져도 이 구조를 그대로 쓸 수 있음.
>
> 플랜에는 두 가지 한도가 있음: `max_staff`(최대 활성 직원 수, OWNER 제외)와
> `max_photo_per_session`(예약 1건=1방문당 시술 전/후 각각 업로드 가능한 사진 장수). 둘 다
> **null의 의미가 서로 반대**라는 게 핵심: `max_staff`가 null이면 무제한, `max_photo_per_session`이
> null이면 0(업로드 불가)을 의미함(`PlanFormModal.tsx`의 "비우면 무제한" / "비우면 불가" 힌트
> 문구 그대로). 매장에 플랜 자체가 배정 안 돼 있으면(`shop.plan == null`) 두 한도 전부 무제한 —
> 기존에 플랜 개념이 없던 시절의 매장들을 깨뜨리지 않기 위한 설계. 실제 제한은
> `StaffService.createStaff`/`updateStaff`(재활성화 시점)와 `BookingPhotoService.uploadPhoto`에서
> 검증됨(각각 `PLAN_STAFF_LIMIT_EXCEEDED`/`PLAN_PHOTO_LIMIT_EXCEEDED`, 409) — 일반 매장 세션은
> 자기 매장의 두 한도를 `GET /shop/settings`(1장)로 조회할 수 있음(`plan_name`이 없으면 플랜
> 자체가 없다는 뜻 — 이게 있어야 `max_staff`/`max_photo_per_session`의 null이 "무제한"인지
> "0"인지 구분됨).

### `GET /admin/plans` — `SUPER_ADMIN` `PLAN-01`

플랜 목록(쿼리 `page`, `size`, `name`, `is_active`), 정렬 순서(`sort_order`) 오름차순.
```json
{ "items": [{ "id": "uuid", "name": "테스트 플랜", "description": "...", "sort_order": 1,
  "price": 0, "annual_price": 0, "max_staff": 2, "max_photo_per_session": 3,
  "is_active": true, "is_default": true, "created_at": "...", "updated_at": "..." }],
  "total": 1, "page": 0, "size": 20 }
```

### `POST /admin/plans` — `SUPER_ADMIN` `PLAN-02`

```json
{ "name": "새 플랜", "description": "...", "sort_order": 2, "price": 10000, "annual_price": 100000,
  "max_staff": 5, "max_photo_per_session": 7, "is_active": true, "is_default": false }
```
`is_default=true`로 생성하면 기존에 기본이던 플랜(있다면)을 자동으로 해제함 — 기본 플랜은
항상 많아야 1개(`AdminPlanService.clearExistingDefault`).

### `PATCH /admin/plans/{id}` — `SUPER_ADMIN` `PLAN-03`

생성과 같은 바디 전체를 받아 통째로 덮어씀. `is_default`를 true로 바꾸면 생성 때와 동일하게
기존 기본 플랜을 해제(자기 자신이 이미 기본이면 아무 일도 안 함).

### `DELETE /admin/plans/{id}` — `SUPER_ADMIN` `PLAN-04`

`shops.plan_id`가 `ON DELETE SET NULL`이라, 이 플랜을 쓰던 매장들은 삭제 즉시 "플랜 없음"(무제한)
상태로 떨어짐 — 별도 처리 불필요.

### `GET /admin/plans/{id}/shops` — `SUPER_ADMIN` `PLAN-05`

이 플랜을 구독 중인 매장 목록 — **User가 아니라 Shop 기준으로 조회**(플랜은 매장 단위 과금이지
사용자 단위가 아님, 2026-11-23 설계 확정). SUPER_ADMIN 로그인용 내부 앵커 매장(`__admin__`)은
항상 제외.
```json
[{ "shop_id": "uuid", "name": "벨라", "slug": "...", "owner_name": "이현규",
   "is_active": true, "created_at": "..." }]
```

---

## 12-2. Subscription (구독 관리) `[구현됨: 전체]` — 신규 (2026-11-24)

> SUPER_ADMIN 전용. 매장이 어느 플랜을 언제부터 구독 중인지(상태/결제주기/기간)를 관리자가 수동
> 관리하는 화면 — 아직 실제 결제/PG 연동 전이라 상태 전이가 전부 수동임. 매장당 구독 행이
> **정확히 1개**(1:1, `shop_subscriptions.shop_id UNIQUE`) — 기존 매장 전부에게 V9 마이그레이션이
> 한 번에 백필했고(플랜이 이미 있으면 `active`, 없으면 `trialing`), 2026-11-24부터는
> `AuthService.signup()`이 가입 때마다 자동으로 만들어줘서(바로 아래 AUTH-01 참고) 빠지는 매장이
> 없음. 플랜 배정 자체(`plan_id`)는 이 도메인이 직접 안 갖고 여전히 `Shop.plan`이 유일한
> 출처 — `PATCH` 요청에 `plan_id`가 오면 "매장 관리"(`ADM-SHOP-02`)와 완전히 같은
> `ShopPlanAssignmentService`에 위임해서 두 화면이 서로 다르게 동작하지 않게 함(다운그레이드
> 캐스케이드 포함).

### `GET /admin/subscriptions` — `SUPER_ADMIN` `ADM-SUB-01`

구독 목록(쿼리 `page`, `size`, `shop_name`, `status`). `status`는 소문자
(`trialing`/`active`/`paused`/`cancelled`) — 잘못된 값이면 `INVALID_INPUT`(400). 내부 앵커
매장은 여기서도 항상 제외.
```json
{ "items": [{ "subscription_id": "uuid", "shop_id": "uuid", "plan_id": "uuid",
  "shop_name": "벨라", "plan_name": "테스트 플랜", "status": "trialing", "billing_cycle": "monthly",
  "trial_ends_at": null, "current_period_start": null, "current_period_end": null,
  "cancelled_at": null, "created_at": "..." }], "total": 1, "page": 0, "size": 16 }
```

### `GET /admin/subscriptions/{id}/histories` — `SUPER_ADMIN` `ADM-SUB-02`

플랜/상태 변경 이력 — 둘 중 하나라도 실제로 바뀐 경우에만 한 줄 남음(아무것도 안 바뀌었는데
"저장"만 누른 경우는 기록 안 됨). 플랜/상태 이름을 FK가 아니라 **문자열 스냅샷**으로 저장해서,
나중에 그 플랜이 지워져도 이력은 그대로 남음.
```json
[{ "id": "uuid", "previous_plan_name": null, "new_plan_name": "테스트 플랜",
   "previous_status": "trialing", "new_status": "active", "reason": "수동 전환",
   "created_at": "..." }]
```

### `PATCH /admin/subscriptions/{id}` — `SUPER_ADMIN` `ADM-SUB-03`

```json
{ "plan_id": "uuid", "status": "active", "current_period_start": "2026-11-01",
  "current_period_end": "2026-12-01", "cancelled_at": null, "reason": "수동 전환" }
```
`status`를 먼저 파싱해서 잘못된 값이면(`INVALID_INPUT`) 플랜 배정을 건드리기 전에 바로 거부함
— 순서를 반대로 하면 "잘못된 요청인데 플랜만 바뀌어버리는" 반쪽짜리 실패가 생길 수 있어서 의도
적으로 이 순서로 검증함. 플랜 배정은 `ShopPlanAssignmentService`에 위임(위 12-1장 참고).

---

## 13. 역할별 접근 요약

| 리소스 | OWNER | MANAGER | STAFF |
|---|:---:|:---:|:---:|
| 알림 조회·실시간 구독(`GET /notifications`, `GET /notifications/stream`) | R | R | R |
| shop 설정 | RW | R | R |
| service | RW | RW | R |
| customer | RW | RW | RW(블랙리스트/삭제 제외) |
| staff 계정 생성 | RW | RW | ✕ |
| staff 역할/이름/활성상태 변경, 완전삭제 | RW | RW | ✕ |
| staff 목록 조회(`GET /staff`) | R | R | ✕ |
| staff 예약담당자용 조회(`GET /staff/bookable`) | R | R | R |
| booking (생성/조회/수정/삭제) | RW | RW | RW |
| booking 매장 전체 이력(`GET /bookings/history`) | R | R | ✕ |
| booking 수납 이력(`GET /bookings/payment-history`) | R | R | R |
| 대시보드 전체 집계(`GET /dashboard`) | R | R | ✕ |
| 대시보드 본인 요약(`GET /dashboard/staff`) | ✕ | ✕ | R |
| 선결제 충전 집계(`GET /customers/credit-topups`) | R | R | ✕ |
| membership 상품 관리(`membership-plans` 생성/수정/삭제) | RW | RW | R |
| membership 고객 구매/조회 | RW | RW | RW |
| membership 매장 전체 현황 조회(`GET /memberships`) | R | R | R |
| membership 유효기간/잔여량 조정(`PATCH /memberships/{id}`) | RW | RW | ✕ |
| subscription 상품 관리(`subscription-plans` 생성/수정/삭제) | RW | RW | R |
| subscription 고객 구매/조회 | RW | RW | RW |
| subscription 매장 전체 현황 조회(`GET /subscriptions`) | R | R | R |
| subscription 유효기간/항목별 잔여량 조정(`PATCH /subscriptions/{id}`, `PATCH /subscriptions/items/{id}`) | RW | RW | ✕ |
| 환불 처리(`POST /bookings/{id}/refund`, `POST /booking-groups/{id}/refund`) | RW | RW | ✕ |
| 환불 내역 조회(`GET .../refunds`) | R | R | R |
| consultation (생성/조회/수정/삭제) | RW | RW | RW |

---

## 14. 엔드포인트 전체 목록

```
POST   /auth/signup                          public          [구현됨] [테스트 작성됨] `AUTH-01`
GET    /auth/check-email                     public          [구현됨] [테스트 작성됨] `AUTH-02`
POST   /auth/login                           public          [구현됨] [테스트 작성됨] `AUTH-03`
POST   /auth/reissue                         public          [구현됨] [테스트 작성됨] `AUTH-04`
POST   /auth/logout                          all             [구현됨] `AUTH-05`
POST   /auth/verify-email                    public          [구현됨] `AUTH-06`
POST   /auth/resend-verification             public          [구현됨] `AUTH-07`
POST   /auth/forgot-password                 public          [구현됨] `AUTH-08`
POST   /auth/reset-password                  public          [구현됨] `AUTH-09`

GET    /users/me                             all             [구현됨] [테스트 작성됨] `USER-01`
PATCH  /users/me                             all             [구현됨] [테스트 작성됨] `USER-02`
PATCH  /users/me/password                    all             [구현됨] [테스트 작성됨] `USER-03`
GET    /users/me/avatar-presets              all             [구현됨] `USER-04`
PATCH  /users/me/avatar                      all             [구현됨] `USER-05`
POST   /users/me/avatar                      all             [구현됨] `USER-06`

GET    /shop/settings                        all             [구현됨] [테스트 작성됨] `SHOP-01`
PATCH  /shop/settings                        OWNER           [구현됨] `SHOP-02`
PATCH  /shop/settings/business                OWNER           [구현됨] `SHOP-03`
POST   /shop/settings/business-document      OWNER           [구현됨] `SHOP-04`
DELETE /shop/settings/business-document      OWNER           [구현됨] `SHOP-05`

GET    /services                             all             [구현됨] [테스트 작성됨] `SVC-01`
POST   /services                             OWNER, MANAGER  [구현됨] [테스트 작성됨] `SVC-02`
PATCH  /services/{id}                        OWNER, MANAGER  [구현됨] [테스트 작성됨] `SVC-03`
DELETE /services/{id}                        OWNER, MANAGER  [구현됨] [테스트 작성됨] `SVC-04`

GET    /customers                            all             [구현됨] [테스트 작성됨] `CUST-01`
POST   /customers                            all             [구현됨] [테스트 작성됨] `CUST-02`
PATCH  /customers/{id}                       all             [구현됨] [테스트 작성됨] `CUST-03`
DELETE /customers/{id}                       OWNER, MANAGER  [구현됨] [테스트 작성됨] `CUST-04`
PATCH  /customers/{id}/blacklist             OWNER, MANAGER  [구현됨] [테스트 작성됨] `CUST-05`
GET    /customers/{id}/credit-transactions   all             [구현됨] [테스트 작성됨] `CUST-06`
POST   /customers/{id}/credit                all             [구현됨] [테스트 작성됨] `CUST-07`
GET    /customers/credit-topups              OWNER, MANAGER  [구현됨] [테스트 작성됨] `CUST-08`
GET    /customers/{id}/bookings              all             [구현됨] [테스트 작성됨] `CUST-09`
GET    /customers/{id}/payment-history       all             [구현됨] [테스트 작성됨] `CUST-10`
POST   /customers/{id}/memberships           all             [구현됨] [테스트 작성됨] `CUST-11`
GET    /customers/{id}/memberships           all             [구현됨] [테스트 작성됨] `CUST-12`
GET    /customers/{id}/memberships/{id}/transactions
                                              all             [구현됨] [테스트 작성됨] `CUST-13`
POST   /customers/{id}/subscriptions         all             [구현됨] [테스트 작성됨] `CUST-14`
GET    /customers/{id}/subscriptions         all             [구현됨] [테스트 작성됨] `CUST-15`
GET    /customers/{id}/subscriptions/{id}/items/{id}/transactions
                                              all             [구현됨] [테스트 작성됨] `CUST-16`

POST   /membership-plans                     OWNER, MANAGER  [구현됨] [테스트 작성됨] `MBR-01`
GET    /membership-plans                     all             [구현됨] [테스트 작성됨] `MBR-02`
PATCH  /membership-plans/{id}                OWNER, MANAGER  [구현됨] [테스트 작성됨] `MBR-03`
DELETE /membership-plans/{id}                OWNER, MANAGER  [구현됨] [테스트 작성됨] `MBR-04`
GET    /memberships                          all             [구현됨] [테스트 작성됨] `MBR-05`
PATCH  /memberships/{id}                     OWNER, MANAGER  [구현됨] [테스트 작성됨] `MBR-06`
POST   /memberships/{id}/refund              OWNER, MANAGER  [구현됨] [테스트 작성됨] `MBR-07`
GET    /memberships/{id}/refunds             all             [구현됨] [테스트 작성됨] `MBR-08`

POST   /subscription-plans                   OWNER, MANAGER  [구현됨] [테스트 작성됨] `SUB-01`
GET    /subscription-plans                   all             [구현됨] [테스트 작성됨] `SUB-02`
PATCH  /subscription-plans/{id}              OWNER, MANAGER  [구현됨] [테스트 작성됨] `SUB-03`
DELETE /subscription-plans/{id}              OWNER, MANAGER  [구현됨] [테스트 작성됨] `SUB-04`
GET    /subscriptions                        all             [구현됨] [테스트 작성됨] `SUB-05`
PATCH  /subscriptions/{id}                   OWNER, MANAGER  [구현됨] [테스트 작성됨] `SUB-06`
PATCH  /subscriptions/items/{id}             OWNER, MANAGER  [구현됨] [테스트 작성됨] `SUB-07`
POST   /subscriptions/{id}/refund            OWNER, MANAGER  [구현됨] [테스트 작성됨] `SUB-08`
GET    /subscriptions/{id}/refunds           all             [구현됨] [테스트 작성됨] `SUB-09`

POST   /staff                                OWNER, MANAGER  [구현됨] [테스트 작성됨] `STAFF-01`
GET    /staff                                OWNER, MANAGER  [구현됨] [테스트 작성됨] `STAFF-02`
GET    /staff/bookable                       all             [구현됨] [테스트 작성됨] `STAFF-03`
PATCH  /staff/{id}                           OWNER, MANAGER  [구현됨] [테스트 작성됨] `STAFF-04`
DELETE /staff/{id}                           OWNER, MANAGER  [구현됨] [테스트 작성됨] `STAFF-05`
GET    /staff/check-email                    OWNER, MANAGER  [구현됨] [테스트 작성됨] `STAFF-06`
GET    /staff/me                             MANAGER, STAFF  [구현됨] [테스트 작성됨] `STAFF-07`
PATCH  /staff/me                             MANAGER, STAFF  [구현됨] [테스트 작성됨] `STAFF-08`
PATCH  /staff/me/password                    MANAGER, STAFF  [구현됨] [테스트 작성됨] `STAFF-09`
POST   /staff/{id}/reset-password            OWNER, MANAGER  [구현됨] `STAFF-10`
GET    /staff/me/avatar-presets              MANAGER, STAFF  [구현됨] `STAFF-11`
PATCH  /staff/me/avatar                      MANAGER, STAFF  [구현됨] `STAFF-12`
POST   /staff/me/avatar                      MANAGER, STAFF  [구현됨] `STAFF-13`

GET    /bookings                             all             [구현됨] [테스트 작성됨] `BKG-01`
GET    /bookings/history                     OWNER, MANAGER  [구현됨] [테스트 작성됨] `BKG-02`
GET    /bookings/payment-history             OWNER, MANAGER, STAFF  [구현됨] [테스트 작성됨] `BKG-03`
POST   /bookings                             all             [구현됨] [테스트 작성됨] `BKG-04`
PATCH  /bookings/{id}                        all             [구현됨] [테스트 작성됨] `BKG-05`
DELETE /bookings/{id}                        all             [구현됨] [테스트 작성됨] `BKG-06`
POST   /bookings/{id}/payments               all             [구현됨] [테스트 작성됨] `BKG-07`
GET    /bookings/{id}/payments               all             [구현됨] [테스트 작성됨] `BKG-08`
POST   /bookings/{id}/refund                 OWNER, MANAGER  [구현됨] [테스트 작성됨] `BKG-09`
GET    /bookings/{id}/refunds                all             [구현됨] [테스트 작성됨] `BKG-10`

POST   /booking-groups                       all             [구현됨] [테스트 작성됨] `BKGRP-01`
POST   /booking-groups/{id}/payments         all             [구현됨] [테스트 작성됨] `BKGRP-02`
GET    /booking-groups/{id}/payments         all             [구현됨] [테스트 작성됨] `BKGRP-03`
PATCH  /booking-groups/{id}                  all             [구현됨] [테스트 작성됨] `BKGRP-04`
POST   /booking-groups/{id}/refund           OWNER, MANAGER  [구현됨] [테스트 작성됨] `BKGRP-05`
GET    /booking-groups/{id}/refunds          all             [구현됨] [테스트 작성됨] `BKGRP-06`
POST   /booking-groups/{id}/photos           all             [구현됨] [테스트 작성됨] `BKGRP-07`
DELETE /booking-groups/{id}/photos/{id}      all             [구현됨] [테스트 작성됨] `BKGRP-08`

POST   /consultations                        all             [구현됨] [테스트 작성됨] `CONSULT-01`
GET    /consultations                        all             [구현됨] [테스트 작성됨] `CONSULT-02`
PATCH  /consultations/{id}                   all             [구현됨] [테스트 작성됨] `CONSULT-03`
DELETE /consultations/{id}                   all             [구현됨] [테스트 작성됨] `CONSULT-04`

GET    /dashboard                            OWNER, MANAGER  [구현됨] `DASH-01`
GET    /dashboard/staff                      STAFF           [구현됨] `DASH-02`

GET    /notifications/stream (SSE)           all             [구현됨] `NOTIF-01`
GET    /notifications                        all             [구현됨] `NOTIF-02`

POST   /admin/auth/login                     public          [구현됨] [테스트 작성됨] `ADM-AUTH-01`
GET    /settings/maintenance                 public          [구현됨] [테스트 작성됨] `ADM-SET-01`
PUT    /admin/settings/maintenance           SUPER_ADMIN     [구현됨] [테스트 작성됨] `ADM-SET-02`
GET    /changelog                            all             [구현됨] [테스트 작성됨] `CHLG-01`
POST   /admin/changelog                      SUPER_ADMIN     [구현됨] [테스트 작성됨] `CHLG-02`
PUT    /admin/changelog/{id}                 SUPER_ADMIN     [구현됨] [테스트 작성됨] `CHLG-03`
DELETE /admin/changelog/{id}                 SUPER_ADMIN     [구현됨] [테스트 작성됨] `CHLG-04`
POST   /changelog/seen                       all             [구현됨] [테스트 작성됨] `CHLG-05`
POST   /admin/changelog/images               SUPER_ADMIN     [구현됨] [테스트 작성됨] `CHLG-06`
GET    /changelog/images/{filename}          public          [구현됨] [테스트 작성됨] `CHLG-07`
GET    /tutorials                            all             [구현됨] [테스트 작성됨] `TUT-01`
PUT    /admin/tutorials                      SUPER_ADMIN     [구현됨] [테스트 작성됨] `TUT-02`
DELETE /admin/tutorials/{id}                 SUPER_ADMIN     [구현됨] [테스트 작성됨] `TUT-03`
GET    /admin/tutorials                      SUPER_ADMIN     [구현됨] [테스트 작성됨] `TUT-04`
GET    /admin/shops                          SUPER_ADMIN     [구현됨] [테스트 작성됨] `ADM-SHOP-01`
PATCH  /admin/shops/{id}                     SUPER_ADMIN     [구현됨] [테스트 작성됨] `ADM-SHOP-02`
GET    /admin/shops/{id}/staff               SUPER_ADMIN     [구현됨] [테스트 작성됨] `ADM-SHOP-03`
GET    /admin/users                          SUPER_ADMIN     [구현됨] [테스트 작성됨] `ADM-USER-01`
PATCH  /admin/users/{id}/role                SUPER_ADMIN     [구현됨] [테스트 작성됨] `ADM-USER-02`
PATCH  /admin/users/{id}/status              SUPER_ADMIN     [구현됨] [테스트 작성됨] `ADM-USER-03`
GET    /admin/plans                          SUPER_ADMIN     [구현됨] [테스트 작성됨] `PLAN-01`
POST   /admin/plans                          SUPER_ADMIN     [구현됨] [테스트 작성됨] `PLAN-02`
PATCH  /admin/plans/{id}                     SUPER_ADMIN     [구현됨] [테스트 작성됨] `PLAN-03`
DELETE /admin/plans/{id}                     SUPER_ADMIN     [구현됨] [테스트 작성됨] `PLAN-04`
GET    /admin/plans/{id}/shops               SUPER_ADMIN     [구현됨] [테스트 작성됨] `PLAN-05`
GET    /admin/subscriptions                  SUPER_ADMIN     [구현됨] [테스트 작성됨] `ADM-SUB-01`
GET    /admin/subscriptions/{id}/histories   SUPER_ADMIN     [구현됨] [테스트 작성됨] `ADM-SUB-02`
PATCH  /admin/subscriptions/{id}             SUPER_ADMIN     [구현됨] [테스트 작성됨] `ADM-SUB-03`
```

**구현 96 / 미구현 0, 총 96개.** (유일한 기준 총계 — 위 목록의 `[구현됨]`/`[미구현]` 태그 개수를 센 값.
새 엔드포인트를 추가/삭제할 때마다 위 목록과 이 줄만 같이 고치면 됨. 아래 날짜별 기록은 그 시점의
변경 내역(델타)일 뿐이고 각자 누적 총계를 다시 안 적음 — 과거엔 여기저기서 총계를 따로 적다가
서로 어긋나는 문제가 있었음, 2026-10-14 정리. **2026-11-10 재정정**: 이 줄 자체가 2026-10-14
이후 몇 차례 갱신을 안 거쳐 "82"로 멈춰있던 걸 발견 — 실제 목록을 다시 세어 86(2026-11-06
시점 마지막 프로즈 기록과 일치)으로 바로잡은 뒤, 이번 세션 추가분 +10을 더해 96)

**테스트 작성됨 75 / 96.** (위 목록의 `[테스트 작성됨]` 태그 개수 — 테스트 코드를 새로 쓸 때마다 위
목록과 이 줄만 같이 고치면 됨. 구현 총계와 마찬가지로 이 줄이 유일한 기준. **2026-11-10 재정정**:
위와 같은 이유로 "68"에 멈춰있던 걸 75(2026-11-02 시점 마지막 프로즈 기록)로 바로잡음 — 이번
세션에 추가된 10개(AUTH-06~09, STAFF-10~13, NOTIF-01~02)는 전부 테스트 코드 없이 API 직접 호출로만
검증해서 이 숫자엔 안 더해짐. 2026-10-20:
`GET`/`POST`/`PATCH /services`/`DELETE /services/{id}` 4개로 시작해서, `POST`/
`GET /customers/{id}/subscriptions` + `GET /customers/{id}/subscriptions/{id}/items/{id}/transactions`
3개, `POST`/`GET`/`PATCH /membership-plans`/`DELETE /membership-plans/{id}` +
`GET /memberships`/`PATCH /memberships/{id}` 6개, `POST`/`GET`/`PATCH /subscription-plans`/
`DELETE /subscription-plans/{id}` + `GET /subscriptions`/`PATCH /subscriptions/{id}`/
`PATCH /subscriptions/items/{id}` 7개 추가. 각각
`domain/service/service/ServiceServiceTest`+`domain/service/controller/ServiceControllerTest`,
`domain/subscription/service/CustomerSubscriptionServiceTest`+
`domain/customer/controller/CustomerControllerTest`,
`domain/membership/service/{MembershipPlanServiceTest,CustomerMembershipServiceTest}`+
`domain/membership/controller/{MembershipPlanControllerTest,CustomerMembershipControllerTest}`,
`domain/subscription/service/{SubscriptionPlanServiceTest,CustomerSubscriptionServiceTest}`+
`domain/subscription/controller/{SubscriptionPlanControllerTest,CustomerSubscriptionControllerTest}` 참고)

(Service/Customer/Staff CRUD, `/staff/bookable`, Booking 생성·조회·수정·삭제·결제등록이 이번에 추가됨.
Staff는 완전삭제용 `DELETE`가 새로 생겼고, Customer는 페이지네이션·이력조회·영업시간 연동이 아직 빠짐.
Booking은 상세조회/상태전이/가능시간조회/환불이 아직 빠짐 — 6장 각주 참고. 2026-10-02: 크레딧 장부
(`credit-transactions`) + 회원권 상품/구매/조회(`membership-plans`, `memberships`) 7개 엔드포인트 추가.
2026-10-03: 정기구독 상품/구매/조회(`subscription-plans`, `subscriptions`) 7개 엔드포인트 추가.
2026-10-04: 매장 전체 현황 조회 `GET /memberships`·`GET /subscriptions`, 회원권 유효기간 수정
`PATCH /memberships/{id}` 3개 엔드포인트 추가 + 구독 항목 금액형(AMOUNT)/이월/서비스 무관 지원
(엔드포인트 추가 없이 기존 구독 상품/구매 API의 요청·응답 필드만 확장).
2026-10-05: 회원권 조정(`PATCH /memberships/{id}`)에 `remaining_value` 추가(기존 엔드포인트 필드
확장, 신규 엔드포인트 아님) + 구독 조정 `PATCH /subscriptions/{id}`·`PATCH /subscriptions/items/{id}`
2개 엔드포인트 신규 추가, 고객 상세 모달에 "회원권"/"정기구독" 탭으로 프론트 연동 완료.
2026-10-06: 매장 전체 "예약 이력" 조회 `GET /bookings/history` 1개 엔드포인트 추가(처음엔 "서비스
이력"으로 설계했다가 취소/노쇼까지 포함하는 예약 생명주기 전체를 보여주는 화면이라 "예약 이력"으로
재정리), 사이드바 "예약" 메뉴를 "예약 관리"/"예약 이력" 하위메뉴를 가진 상위메뉴로 재구성(서비스
메뉴는 원래 플랫 구조로 유지). 이어서 같은 날 `BookingResponse`에 `customer_phone`/
`customer_birth_date`/`customer_gender`/`staff_role`/`created_by_name`/`updated_by_name` 필드 추가
(엔드포인트 추가 없이 기존 `GET /bookings`·`GET /bookings/history`·예약 생성/수정/결제 응답 전부에
반영, V14 마이그레이션으로 `bookings.created_by_shop_user_id`/`updated_by_shop_user_id` 추가).
2026-10-07: "수납 이력" 조회 `GET /bookings/payment-history` 1개 엔드포인트 추가(결제 확인을 한
번이라도 누른 예약만, 결제 처리 시점 최근순). 2026-10-10: 그룹 예약(한 방문·여러 서비스를 묶어서
한 번에 결제) `POST /booking-groups`·`POST /booking-groups/{id}/payments`·`GET
/booking-groups/{id}/payments`·`PATCH /booking-groups/{id}` 4개 엔드포인트 신규 추가(6-1장 참고) +
`GET /bookings/payment-history`가 그룹 예약들을 한 줄로 합쳐 보여주도록 확장(엔드포인트 추가 없이
기존 응답 로직만 변경) + `BookingResponse`에 `receipt_number`/`booking_number`/`booking_group_id`/
`group_note`/`is_group_row`/`group_booking_ids` 필드 추가(엔드포인트 추가 없이 기존 예약 관련
응답 전부에 반영) + `DELETE /bookings/{id}`에 결제 확인된 예약 삭제 방지 가드 추가.
이 목록 자체의 오류 2건도 같은 날 바로잡음(기능 변경 아님, 기록 누락): `GET
/customers/{id}/bookings`는 실제로는 이미 구현돼 있었는데 `[미구현]`으로 잘못 표시돼 있었고,
`POST /customers/{customerId}/credit`(6장에 이미 상세 문서화돼 있던 엔드포인트, 2026-10-02 추가)는
이 목록에서 통째로 빠져 있었음 — 둘 다 반영해서 정정.)

2026-10-10~11: **환불(Refund)** 단건/그룹 전체 신규 구현 — `POST /bookings/{id}/refund`·
`GET /bookings/{id}/refunds`·`POST /booking-groups/{id}/refund`·`GET /booking-groups/{id}/refunds`
4개 엔드포인트 추가(6-2장 참고, 그룹은 전체를 한 번에 환불하는 것만 지원·서비스 하나만 부분
환불은 범위 밖). 원 설계에 있던 `POST /bookings/{id}/refunds`(미구현 placeholder, 경로도 다름)는
이걸로 대체되어 목록에서 제거. **상담(Consultation)** 신규 구현 — `POST /consultations`·
`GET /consultations`·`PATCH /consultations/{id}`·`DELETE /consultations/{id}` 4개 엔드포인트
추가(7장 참고, 겹침 검사는 상담↔예약 교차 검사까지 포함) + `Booking`에 `consultation_id` FK
추가(상담에서 "예약 잡기"로 생성한 예약을 추적). **매출(Revenue) 기능 완전 삭제** — 원래 한
번도 구현되지 않았던 설계(옛 7장)였고, 프론트 "매출" 화면도 목업 데이터만 쓰던 죽은 화면이라
수납 이력(`GET /bookings/payment-history`)으로 충분하다고 판단해 프론트 페이지/메뉴/라우트와
백엔드 고아 테이블(`revenues`, V1에서 생성된 뒤 한 번도 안 쓰임, V27로 드롭)을 전부 삭제 —
`GET /revenues`·`GET /revenues/summary`(둘 다 미구현 placeholder) 목록에서 제거, 그 챕터 번호(7)는
상담 문서로 재사용. 합산: 환불 4개 + 상담 4개 = 구현됨 +8, 미구현이던 placeholder 3개(옛 환불
경로 1개 + revenues 2개) 제거 = 미구현 −3.

2026-10-13: **시술 전/후 사진** 신규 구현 — `POST /bookings/{id}/photos`(multipart)·
`DELETE /bookings/{id}/photos/{id}` 2개 엔드포인트 추가(`booking_photos` 테이블 V28, S3 비공개
저장 + 조회 시 presigned URL 재발급) — **경로는 바로 다음 날 `/booking-groups/{id}/photos`로
바뀜, 아래 2026-10-14 항목 참고**. `BookingResponse`에 `before_photos`/`after_photos`
필드 추가(엔드포인트 추가 없이 `GET /customers/{id}/bookings` 응답에만 채워짐, 목록/캘린더 조회는
빈 배열). 프론트는 고객 상세의 "시술 히스토리" 탭이 원래 구현된 적 없는 가짜 백엔드
(`GET /shop/customers/{id}/histories`)를 바라보던 걸 실제 예약 이력(`GET /customers/{id}/bookings`)
기반으로 교체 — 업로드 버튼이 카드/전후 그룹마다 숨겨진 input 하나를 공유해서 어디에 올리는지
구분 못 하던 기존 버그도 같이 고침.

**고객 상세 수납 이력** 신규 구현 — `GET /customers/{customerId}/payment-history` 1개 엔드포인트
추가(4장 참고, `GET /bookings/payment-history`와 그룹 합산 로직 공유). 프론트가 원래 구현된 적
없는 가짜 백엔드(`GET /shop/customers/{id}/payments`, 500 에러만 나던 목업 전용 코드)를 바라보던
걸 이걸로 교체, "미수금 처리"(부분 정산) 가짜 UI도 같이 제거(이 앱 전체에서 미수금 완납은 예약
자신의 결제 모달로만 하고, 수납 이력 행에서 직접 정산하는 기능은 애초에 다른 화면에도 없었음) —
대신 상단 수납 이력 페이지와 동일하게 `PaymentReceiptModal`(조회+환불)을 재사용.

**고객 환불 횟수 집계**(`refund_count`, V29 + 백필) — 엔드포인트 추가 없이 `CustomerResponse`
필드만 추가(`visit_count`/`no_show_count`/`cancel_count`와 같은 자리), `Customer.recordRefund()`를
단건/그룹 환불 양쪽에서 호출(4장 참고). 고객관리 그리드·고객 상세 모달에 "환불" 통계로 노출.

**"단건도 항상 `BookingGroup`을 가짐"** 아키텍처 변경(6-1장에 상세) — `POST /bookings`(단건)도
이제 `createBookingGroup()`과 같은 헬퍼로 1개짜리 그룹을 만들어서 묶음. 엔드포인트/요청·응답
스키마 변경은 없고(`booking_group_id`가 이제 항상 채워진다는 점만 다름), "그룹이 있다"를 "그룹에
예약이 2개 이상 있다"의 동의어로 잘못 쓰고 있던 기존 로직 3곳(영수증번호 응답, 수납 이력 그룹
합산, 단건 환불 가드)을 같이 수정.

새 에러 코드: `PHOTO_NOT_FOUND`(404), `FILE_TOO_LARGE`(400) — 0장 에러 코드 표 참고.

합산: 시술 사진 2개 + 고객별 수납 이력 1개 = +3.

2026-10-14: **마이그레이션 스쿼시** — 개발 중 DB를 초기화하는 시점에 맞춰 V1~V29를
`V1__init.sql` 하나로 통합(V2~V29 삭제). 스키마/엔드포인트 자체는 전혀 안 바뀜, 파일만
정리(기존 DB에 V1~V29가 이미 적용된 환경엔 적용 불가 — 새/초기화된 DB 전용).

**시술 사진을 예약 단위에서 방문(그룹) 단위로 변경** — `POST /bookings/{id}/photos`·
`DELETE /bookings/{id}/photos/{id}`를 `POST /booking-groups/{id}/photos`·
`DELETE /booking-groups/{id}/photos/{id}`로 옮김(6-1장 참고, V2 마이그레이션으로
`booking_photos.booking_id` → `booking_group_id` 교체). 단건도 항상 1개짜리 그룹을 가지므로
(위 "단건도 항상 BookingGroup을 가짐" 참고) 예외 없이 전부 적용 가능해져서 바로 옮길 수 있었음.
전/후 사진은 서비스 하나하나가 아니라 방문 전체 기준으로 한 장씩 찍는 게 보통이라, 그룹 안
서비스 하나만 지워도 사진은 남아있어야 하는데 예약 단위 저장은 그 서비스와 함께 사진이
삭제돼버리는 문제가 있었음 — 그룹 단위로 바꾸면서 자연히 해결됨(`ON DELETE CASCADE`가 그룹
자체가 없어질 때만 걸림). 엔드포인트 개수는 그대로(이동만, +0).

2026-10-18: **동의서(Consent Form) 서명 저장 기능을 만들었다가 전체 롤백** — 템플릿 업로드/다중
페이지/PDF 변환/서명·작성일 입력란 지정/고객 서명 제출/무효 처리까지 다 구현하고 검증까지
끝냈었지만, 구현 중간에 "이거 개인정보보호법 등 컴플라이언스를 따로 검토해야 하는 거 아니냐"는
논의가 나왔고, 당장 처리할 범위가 아니라고 판단해서 DB 테이블·마이그레이션·백엔드 도메인
전체(`domain/consent`)·프론트 라우트/메뉴/화면을 전부 되돌렸음. 애초에 이 문서에 한 번도
반영된 적이 없는 기능이라 엔드포인트 목록엔 변동 없음(+0) — 나중에 컴플라이언스 검토 후
다시 시작하면 그때 이 문서에 추가.

**User(내 정보/마이페이지) 신규 구현** — `GET`/`PATCH /users/me`·`PATCH /users/me/password`·
`GET /users/me/avatar-presets`·`PATCH /users/me/avatar`·`POST /users/me/avatar` 6개 엔드포인트
추가(1-1장 신설, 참고). 헤더 "내 계정" 드롭다운 → 사이드바 "관리" 하위메뉴에 "마이페이지" 추가,
비밀번호 변경은 별도 모달로 분리. `users` 테이블에 `profile_image_key` 추가(V4), `POST
/auth/login` 응답에 `picture_url` 필드 추가(엔드포인트 신규 아님, 기존 응답 확장). 기본
제공 프로필 사진은 DB 테이블 없이 S3 `profile-image/default/` 폴더를 그때그때 나열하는 방식 —
나중에 관리자가 직접 올리는 화면이 생기면 `avatar_presets` 테이블로 승격 예정, 아직 미착수.

이 작업 중에 **기존 문서 오류를 하나 발견해서 바로잡음**(기능 변경 아님, 기록 정정): 2장의
`GET`/`PATCH /shops/me`를 예전에 "실제로는 `/shop/settings`로 이름만 바뀌어 구현됐다"고 잘못
기록했었는데, 실제로 백엔드를 호출해보니 그런 컨트롤러 자체가 없어서 500이 남 — 프론트
"매장 설정" 화면(`/owner/settings`)은 이미 완성돼 있지만 백엔드가 없어서 지금 실제로 동작하지
않는 상태. `GET`/`PATCH /shop/settings`·`POST`/`DELETE /shop/holidays/{date}` 4개를 미구현
목록에 추가(2장 참고, 실제 미구현 발견분이라 +4).

합산: User 내 정보 +6(구현됨), 매장 설정 발견분 +4(미구현), 동의서 롤백 +0. **구현 69 / 미구현
12, 총 81개**(13장 참고).

**`POST /auth/logout` 신규 구현** — `refreshTokenRepository.revokeAllByUserId()`를 재사용(reissue
재사용 탐지 때 쓰는 것과 동일한 메서드)해서 로그인한 사용자의 refresh_token을 전부 폐기함.
프론트는 이미 이 경로를 호출하고 있었지만(실패해도 무시하던 상태) 백엔드가 없어서 로그아웃
후에도 유출된 refresh_token으로 재발급이 가능한 상태였음 — 이번에 막힘. 엔드포인트 상태만
전환(미구현 → 구현됨), 개수는 그대로(+0, 이동). **구현 70 / 미구현 11, 총 81개**(1장·13장
참고).

**매장 설정(Shop Settings) 신규 구현** — 위에서 발견한 "프론트는 다 돼있는데 백엔드가 아예
없어서 500 나던" 문제를 실제로 해결함. `GET`/`PATCH /shop/settings`·
`PATCH /shop/settings/business`·`POST`/`DELETE /shop/settings/business-document` 5개
엔드포인트 신규 추가(2장 참고, `domain/shop`에 컨트롤러/서비스/DTO 전부 새로 생김 — 그동안
엔티티만 있고 그 외엔 아무것도 없었음). 원 설계였던 `GET`/`PATCH /shops/me`는 폐기(목록에서
제거, −2). `shops.slot_interval` 컬럼 삭제 + `business_registration_number`/
`business_owner_name`/`business_address`/`business_document_key` 4개 컬럼 추가(V5). 사업자등록증
업로드는 다른 사진 업로드들과 동일 패턴(S3 비공개 저장 + presigned URL, jpg/png/pdf 10MB 이하,
교체 시 이전 파일 자동 삭제). 프론트 "매장 설정" 화면의 "예약 슬롯 간격" 섹션은 안 쓰여서 같이
제거, "사업자 정보" 섹션은 그동안 저장 버튼이 아무것도 안 하던 가짜 UI였던 걸 이번에 실제로
연결(조회/수정/업로드/삭제 전부). 합산: +5(구현됨) −2(미구현 placeholder 제거) = **구현 75 /
미구현 7, 총 82개**(2장·13장 참고).

**`GET /auth/me` 설계 자체를 폐기** — 원래부터 프론트에서 호출하는 곳이 없었고(whoami 대체
로직은 `authStore`가 로그인 응답을 그대로 들고 있는 방식), 같은 역할을 하는 `GET /users/me`가
이미 있어서 중복 설계를 그냥 지움(1장 참고, 미구현 placeholder 제거이므로 −1). **구현 75 /
미구현 6, 총 81개**(1장·13장 참고).

**`POST`/`DELETE /shop/holidays` 설계도 같이 폐기** — 영업시간/휴무일 관리 자체를 스펙에서
완전히 뺀 지 오래됐는데(2장 변경 메모 참고) 이 두 placeholder만 목록에 남아있었음. 프론트
`settings.api.ts`의 `upsertHoliday`/`deleteHoliday`(호출하는 화면 없는 죽은 코드)도 같이 삭제.
미구현 placeholder 제거이므로 −2. **구현 75 / 미구현 4, 총 79개**(2장·13장 참고).

**예약 상세조회/상태전이/가능시간조회 설계도 전부 폐기(2026-10-18)** — `GET /bookings/{id}`,
`PATCH /bookings/{id}/status`, `GET /bookings/available-slots` 3개 placeholder 제거(6장 참고).
지금은 직원이 캘린더를 직접 보고 입력하는 내부 운영툴 범위만 생각하기로 확정 — "고객이 직접
예약 잡는 화면"(외부 고객용, 이 문서가 말하는 손님단) 같은 건 지금 스코프에서 아예 고려하지
않음, 포트폴리오로 마감하는 프로토타입 단계라 나중에 실제로 그 방향으로 갈 때 처음부터 다시
설계. 미구현 placeholder 제거이므로 −3. **구현 75 / 미구현 1, 총 76개**(6장·13장 참고).

**대시보드(Dashboard) 신규 구현 — 마지막 남은 미구현 1개까지 전부 완료.** `GET /dashboard`
1개 엔드포인트(8장 참고, `domain/dashboard` 신규 — Booking/Customer 양쪽에 걸친 읽기 전용
집계라 어느 한쪽 도메인에 안 넣고 분리). 그동안 프론트가 전부 하드코딩 목업으로 버티던 화면을
실제 데이터로 교체. `CustomerRepository`에 `countByShopIdAndCreatedAtBetween`/
`findByShopIdAndUnpaidAmountGreaterThanOrderByUnpaidAmountDesc`, `BookingItemRepository`에
`findByBookingShopIdAndBookingStartsAtBetween` 추가(전부 기존 엔드포인트 응답엔 영향 없는
내부 집계용 리포지토리 메서드). 직원 "오늘 휴무" 카드는 휴무 개념 자체가 코드베이스에 없어서
이번 범위에서 뺌(사용자 확인). 미구현 placeholder 전환이므로 +1/−1. **구현 76 / 미구현 0,
총 76개**(8장·13장 참고) — 이 문서의 모든 설계된 엔드포인트가 구현 완료된 상태.

2026-10-19: **직원 매장 겸직(멀티샵) 지원 + 슬러그 로그인 재설계.** 한 사람이 여러 매장에
동시에 소속될 수 있게 되면서(1장 참고), `POST /auth/login`이 "유저 → 매장" 역순 조회 대신
"매장 코드(`shop_slug`)로 매장을 먼저 정하고 그 소속인지 확인"하는 방식으로 바뀜 — `MANAGER`/
`STAFF`는 `shop_slug` 필수, 응답 `role`도 전역이 아니라 그 매장에서의 `ShopUser.role`을 반영.
`refresh_tokens.shop_id` 컬럼 추가(`V2__add_shop_id_to_refresh_tokens.sql`)로 재발급 시
매장을 다시 추측하지 않고 로그인 시점 값을 그대로 재사용. `POST /staff`는 이메일이 이미 다른
매장에 등록돼 있으면 그 기존 계정에 이 매장 소속만 추가(비밀번호 등은 유지)하도록 바뀌었고,
**`MANAGER`도 호출 가능**하게 권한을 넓힘(프론트 "직원 추가" 버튼이 MANAGER에게도 노출돼
있던 것과 어긋나던 기존 버그 수정, 5장 변경 4 참고). 엔드포인트 신규/삭제 없음(+0, 기존
`POST /auth/login`·`POST /staff`의 동작·권한만 확장).

**대시보드 STAFF 분리.** "직원한테 매장 전체 매출까지 보여줄 필요는 없다"는 판단으로 `STAFF`를
`GET /dashboard`(OWNER/MANAGER 전용으로 축소)에서 빼고, 본인이 담당한 오늘 예약/상담만 담은
`GET /dashboard/staff`를 신규로 분리(8장 참고). `GET /dashboard` 응답에 그동안 빠져있던
`consultation_today` 필드도 같이 보강(엔드포인트 신규 아님, 기존 응답 설명 보정). STAFF
사이드바 메뉴도 "관리 > 마이페이지"(`/shop/my-page` 라우트 신규, `GET /users/me` 그대로 재사용
— 엔드포인트 신규 아님), "수납"(처리+이력), "회원권/정기구독 이력"까지 넓어지면서,
`GET /bookings/payment-history`도 STAFF까지 허용(6장 참고, "선결제 충전" 집계만 민감 정보로
보고 OWNER/MANAGER 유지). 이번에 `GET /customers/credit-topups`(2026-10-14에 이미 구현돼
있었는데 이 문서에 반영된 적이 없던 걸 발견해서 같이 문서화, 4장 참고)도 처음으로 목록에
추가됨. 신규 엔드포인트 +1(`GET /dashboard/staff`) + 기존 구현분 문서화 +1
(`GET /customers/credit-topups`) = **구현 78 / 미구현 0, 총 78개**(4장·6장·8장·13장 참고).

2026-10-20: **테스트 코드 작성 시작, 13장 목록에 `[테스트 작성됨]` 태그 신설.** 그동안 구현 검증은
전부 손으로 짠 Node 스크립트로 실제 API를 호출해보는 방식뿐이었고, 회귀를 자동으로 잡아주는
테스트 코드는 하나도 없었음(`VelaApplicationTests`의 컨텍스트 로딩 스모크테스트가 유일) —
이제 핵심 로직부터 하나씩 JUnit 테스트로 채워나가기로 함. 첫 대상은 Service 도메인
(`GET`/`POST`/`PATCH`/`DELETE /services`, 5장) — `ServiceServiceTest`(단위, 리포지토리 전부
mock — 매장 범위를 벗어난 리소스 접근을 막는 가드처럼 이 세션에서 반복됐던 버그 패턴을
회귀 테스트로 고정) + `ServiceControllerTest`(`@WebMvcTest` + 실제 `SecurityConfig` import —
role별 `@PreAuthorize` 허용/거부를 엔드포인트 단위로 고정). 엔드포인트 신규/삭제 없음(+0,
기존 4개에 태그만 추가) — **테스트 작성됨 4 / 78**(13장 참고). 이후 세션에서 도메인별로 이어서
채워나갈 예정(다음 후보: `BookingService.processPayment`/`processGroupPayment`,
`AuthService.login`/`reissue`의 멀티샵 매장 해석 로직).

2026-10-20: **구독(Subscription) 도메인 테스트 추가** — `POST`/`GET /customers/{id}/subscriptions`
+ `GET /customers/{id}/subscriptions/{id}/items/{id}/transactions`(4장) 3개. 단위 테스트
`CustomerSubscriptionServiceTest`는 구매 시 결제 합계 검증(상품가와 다르면 거부)·상품/고객
소유권 가드에 더해, **조회 시점에 지난 주기를 지연 계산으로 채워 넣는 리필 로직**
(`refillIfDue`, 스케줄러 없이 조회/사용 때마다 계산하는 비자명한 구조라 핵심 로직으로 판단)과
거래 항목이 실제로 그 구독 소속인지 가리는 가드까지 커버. 컨트롤러 테스트
`CustomerControllerTest`는 이 3개 엔드포인트 전부 OWNER/MANAGER/STAFF 전 role 허용(거부할
role이 없어 ServiceControllerTest와 달리 403 케이스 없음) + 유효성 검증만 고정. 엔드포인트
신규/삭제 없음(+0, 기존 3개에 태그만 추가) — **테스트 작성됨 7 / 78**(13장 참고).

2026-10-20: **회원권(Membership) 도메인 테스트 추가** — `POST`/`GET`/`PATCH /membership-plans`/
`DELETE /membership-plans/{id}`(9장 상품 CRUD) + `GET /memberships`/`PATCH /memberships/{id}`
(매장 전체 현황·조정) 6개. 상품 CRUD는 ServiceService/ServiceController와 거의 같은 모양이지만
`MembershipPlanServiceTest`에 **금액형/횟수형 2갈래 입력 검증**(횟수형은 서비스+충전횟수
필수·충전금액 금지, 금액형은 반대 — `resolveService`+`validateGrantedValues`의 모든 교차
조합)을 추가로 고정. `CustomerMembershipServiceTest`는 이번 요청 범위인 `listAllForShop`/
`adjust`만 다루고(구매/환불/거래내역 조회는 이 요청에 없어 범위 밖 — 필요해지면 다음에),
**잔여값이 실제로 바뀔 때만 장부에 남기는 조건**(델타 0/null/양수 케이스 구분)을 핵심으로
검증. 엔드포인트 신규/삭제 없음(+0, 기존 6개에 태그만 추가) — **테스트 작성됨 13 / 78**
(13장 참고).

2026-10-20: **정기구독(Subscription) 도메인 테스트 추가** — `POST`/`GET`/`PATCH /subscription-plans`/
`DELETE /subscription-plans/{id}`(10장 상품 CRUD) + `GET /subscriptions`/`PATCH /subscriptions/{id}`/
`PATCH /subscriptions/items/{id}`(매장 전체 현황·유효기간 조정·항목별 잔여값 조정) 7개.
`SubscriptionPlanServiceTest`는 회원권 상품보다 한 축 더 복잡한 입력 검증(금액형/횟수형 +
이월 허용 여부 교차)을 전부 고정. `updateExpiry`/`adjustItemRemaining` 테스트는 기존
`CustomerSubscriptionServiceTest`(구매/목록/거래내역 테스트가 이미 있던 파일)에 새
`@Nested` 클래스로 추가 — 같은 서비스 클래스라 파일을 새로 안 만듦. `CustomerSubscriptionOverviewResponse.from()`이
`BaseTimeEntity`의 `updatedAt`을 비교하는데(`resolveLatestUpdatedByName`), 실제 저장을
안 거치는 단위 테스트에선 이 값이 기본적으로 `null`이라 `.isAfter()` 호출 시 NPE가 나는 걸
발견해서 `ReflectionTestUtils`로 직접 채워 피함(`BaseTimeEntity`를 쓰는 다른 엔티티 조회
테스트에서도 같은 함정이 있을 수 있으니 주의). 엔드포인트 신규/삭제 없음(+0, 기존 7개에
태그만 추가) — **테스트 작성됨 20 / 78**(13장 참고). 핵심 도메인(예약/회원권/구독) CRUD+현황
조회 레이어는 이것으로 한 바퀴 돔 — 다음은 `BookingService.processPayment`/
`processGroupPayment`(워터폴 분배 로직), `AuthService.login`/`reissue`(멀티샵 매장 해석)
같은 더 복잡한 핵심 로직으로 넘어갈 예정.

2026-10-20: **고객(Customer) 도메인 테스트 추가** — `GET`/`POST /customers`, `PATCH
/customers/{id}`, `DELETE /customers/{id}`, `PATCH /customers/{id}/blacklist`, `GET
/customers/{id}/credit-transactions`, `POST /customers/{id}/credit`, `GET
/customers/credit-topups`(4장), `GET /customers/{id}/bookings`, `GET
/customers/{id}/payment-history`(6장), `POST`/`GET /customers/{id}/memberships`, `GET
/customers/{id}/memberships/{id}/transactions`(9장) 13개. 신규 `CustomerServiceTest`는
`CustomerService`의 8개 메서드 전부(목록/생성/수정/삭제/블랙리스트 등록·해제/크레딧 조회·충전/매장
전체 충전내역)를 다루고, `CreditTransactionResponse`/`CreditTransactionOverviewResponse`가 둘 다
`BaseTimeEntity.createdAt`에 `atZoneSameInstant`를 호출해서 실제 저장을 안 거치는 단위 테스트에서
NPE가 나는 걸 `ReflectionTestUtils`로 피함(지난 배치의 `updatedAt` 함정과 같은 패턴). 신규
`BookingServiceTest`는 이번 요청 범위인 `listBookingsByCustomer`/`listPaymentHistoryForCustomer`
2개만 다룸(`BookingService`는 의존성이 20개나 되는 1400줄짜리 클래스라 `@InjectMocks`로 생성자
자동 와이어링을 써서 수동 생성자 호출 보일러플레이트를 피함 — `processPayment`/
`processGroupPayment` 같은 결제 핵심 로직은 이번 범위 밖, 다음 후보로 남겨둠). `purchase`/
`listMemberships`/`listTransactions` 테스트는 기존 `CustomerMembershipServiceTest`(이전 배치에서
`listAllForShop`/`adjust`만 다루던 파일)에 새 `@Nested` 클래스로 추가 — 같은 서비스 클래스라 파일을
새로 안 만듦. 컨트롤러 테스트는 13개 전부 기존 `CustomerControllerTest`(구독 3개를 이미 다루던
파일)에 추가 — "all" 허용 엔드포인트는 role 전체 허용만, OWNER/MANAGER 전용 3개(`DELETE
/customers/{id}`, `PATCH /customers/{id}/blacklist`, `GET /customers/credit-topups`)는 STAFF
403까지 고정. 엔드포인트 신규/삭제 없음(+0, 기존 13개에 태그만 추가) — **테스트 작성됨 33 / 78**
(13장 참고).

2026-10-20: **Staff 도메인 테스트 추가** — `POST`/`GET /staff`, `GET /staff/bookable`, `PATCH`/
`DELETE /staff/{id}`(8장) 5개. 신규 `StaffServiceTest`는 `createStaff()`의 "이메일이 이미
존재하면 이 매장 소속 여부만 확인하고 없으면 신규 `User`를 만든다"는 멀티샵 계정 재사용 분기(이번
세션 초반에 고친 버그의 회귀 테스트)와, `deleteStaff()`의 "활성 상태면 삭제 못 한다"는 가드를
핵심으로 짚음. 컨트롤러 테스트 `StaffControllerTest`는 생성/목록/수정/삭제 4개는 OWNER/MANAGER만
허용(STAFF 403)이고 `GET /staff/bookable`만 예약 담당자 선택용이라 STAFF까지 전부 허용 — 이 권한
차이를 고정. 엔드포인트 신규/삭제 없음(+0, 기존 5개에 태그만 추가) — **테스트 작성됨 38 / 78**
(13장 참고).

2026-10-20: **Booking·Booking-groups·Consultation 도메인 테스트 추가** — 예약(10개, 6장)·그룹
예약(8개, 6-1장)·상담(4개, 6-3장) 총 22개, 이번 세션 최대 규모 배치. `BookingServiceTest`(이전
배치에서 `listBookingsByCustomer`/`listPaymentHistoryForCustomer` 2개만 다루던 파일)에
`CreateBooking`/`ListBookings`/`ListAllForShop`/`ListPaymentHistoryForShop`/`UpdateBooking`/
`DeleteBooking`/`ProcessPayment`/`ListPayments`/`RefundBooking`/`ListRefunds`/
`CreateBookingGroup`/`ProcessGroupPayment`/`ListGroupPayments`/`UpdateGroupNote`/
`RefundBookingGroup`/`ListGroupRefunds` 16개 `@Nested` 클래스를 새로 추가(83개 테스트) — 같은
`BookingService` 클래스(생성자 의존성 20개)라 파일을 안 나눔. `listPaymentHistoryForShop`의
"그룹에 예약이 실제로 2개 이상 묶여있을 때만 한 줄로 합친다"는 조건(1개짜리 그룹은 단건 결제
경로를 탔으므로 그대로 개별 행)을 핵심 로직으로 짚어 3가지 분기를 모두 고정. `processPayment`/
`processGroupPayment`의 회원권/구독/크레딧 워터풀 분배는 모든 금액 조합을 다 테스트하지 않고
대표 시나리오(완납·초과결제·선결제 사용·회원권/구독 차감 각 1회, 그룹은 카드 한 줄로 전체 결제 +
전체 삭제)만 고정 — 세부 입력 검증은 이미 `MembershipPlanServiceTest`/`SubscriptionPlanServiceTest`가
커버하고 있어 범위 밖으로 둠. 신규 `BookingPhotoServiceTest`(별도 컴포넌트라 파일 분리, 8개) —
사진이 예약이 아니라 그룹(방문) 단위로 저장되는 것(2026-10-14 변경)과 S3Client 반환값을 서비스가
안 써서 스텁 없이도 테스트되는 것을 확인. 신규 `ConsultationServiceTest`(19개)는 `checkOverlap()`의
"자기 테이블(상담) 2개 + Booking 테이블 교차검사 2개, 총 4번" 겹침 로직을 담당자/고객 축 각각
독립적으로(`shopUserId=null`로 담당자 체크를 건너뛰게 만들어 불필요한 stub 없이) 고정. 컨트롤러
테스트는 신규 `BookingControllerTest`(31개)·`BookingGroupControllerTest`(26개, 멀티파트 사진
업로드/삭제 포함)·`ConsultationControllerTest`(14개) 3개 파일 — 환불(단건/그룹)만 OWNER/MANAGER,
나머지는 전부 OWNER/MANAGER/STAFF 허용이라는 권한 매트릭스를 그대로 고정. 엔드포인트 신규/삭제
없음(+0, 기존 22개에 태그만 추가) — **테스트 작성됨 60 / 78**(13장 참고).

2026-10-20: **인증(Auth) 도메인 테스트 추가** — `POST /auth/login`·`POST /auth/reissue`(1장) 2개.
나머지 auth 엔드포인트(`signup`/`check-email`/`logout`)와 `users/me`·`shop/settings`·`dashboard`
(18개)는 단순 CRUD/조회라 리스크가 낮다고 판단해 범위 밖으로 남김 — 이 둘만 멀티샵 지원 작업 때
직접 고친 적 있는 핵심 로직이라 추가. 신규 `AuthServiceTest`(17개)는 `login()`의 "OWNER는 소유
매장으로 바로, 직원은 매장 코드(slug)로 매장을 먼저 정하고 그 매장에서의 role(유저 전역 role이
아님)을 토큰에 싣는다"는 멀티샵 분기와, `reissue()`의 "로그인 시점에 저장해둔 매장을 그대로
재사용하고(추측 안 함) 재사용 탐지 시 그 유저의 모든 세션을 무효화한다"는 토큰 로테이션 로직을
핵심으로 짚음. 신규 `AuthControllerTest`(5개)는 이 2개 엔드포인트가 `SecurityConfig`에서
`permitAll`이라 인증 없이 호출되는 것과 `@Valid` 검증만 고정(멀티샵 role 분기 등 실제 로직은
`AuthServiceTest`가 이미 커버). 엔드포인트 신규/삭제 없음(+0, 기존 2개에 태그만 추가) —
**테스트 작성됨 62 / 78**(13장 참고).

2026-10-24: **`POST /auth/signup`(`AUTH-01`) 테스트 추가** — 처음엔 "단순 CRUD"로 범위 밖에
뒀었는데, 사용자가 안의 실제 로직(이메일 중복 체크, 슬러그 재시도 루프)을 지적해서 재분류함.
`AuthServiceTest.Signup`(3개): 정상 가입하면 매장+OWNER용 ShopUser를 같이 생성한다 / 이메일이
이미 존재하면 EMAIL_DUPLICATED / 슬러그가 겹치면 다시 뽑아서 유니크한 슬러그로 생성한다
(`generateUniqueSlug()`의 `do-while` 재시도 로직 — `existsBySlug`를 `true, false` 순서로
스텁해서 재시도가 실제로 일어나는지 `verify(times(2))`로 직접 확인). 엔드포인트 신규/삭제
없음(+0, 기존 1개에 태그만 추가) — **테스트 작성됨 63 / 78**(13장 참고).

2026-10-24: **"알바하다 자기 가게 차리기" 봉쇄 버그 + 연쇄된 권한 상승 버그 수정** —
`StaffService.createStaff()`는 이메일이 이미 존재하면 기존 `User`를 재사용해서 직원으로만
등록하는데, `signup()`은 그 이메일이 `User`로 존재하기만 해도 무조건 `EMAIL_DUPLICATED`로
막고 있었음. 그래서 다른 매장 직원으로 먼저 등록된 사람은 영원히 자기 가게를 못 차리는
버그였음(사용자 발견). "이미 **자기 소유 매장**이 있는가"로 기준을 바꿔서, 없으면 기존 `User`를
재사용해서 새 매장의 OWNER로 만들어줌(`AUTH-01-S02` 재검증 필요하도록 변경, `AUTH-01-S04` 추가).
이 수정 과정에서 같은 패턴의 버그가 `reissue()`에도 있는 걸 추가로 발견함: "다른 매장 OWNER가
내 매장 직원이기도 한" 사람이 그 매장에서 로그인한 토큰을 재발급하면, `user.role`(전역)이
OWNER라는 이유만으로 **실제로는 그 매장에서 STAFF인데도 OWNER 권한 토큰이 재발급**되는 권한
상승 버그였음 — OWNER도 `signup()` 때 자기 매장에 `ShopUser`(role=OWNER)가 항상 같이 만들어지므로,
전역 role과 무관하게 항상 `ShopUser`를 조회하는 쪽으로 통일해서 고침(`AUTH-04-S02` 재검증
필요하도록 변경, `AUTH-04-S09` 추가). `login()`의 사장님 탭 분기도 같은 이유로 `user.role`
사전 체크를 제거(결과는 기존과 동일, `findByOwnerId` 결과만으로 판단). 엔드포인트 신규/삭제
없음(+0) — 테스트 작성됨 수는 변동 없음(기존 테스트 2개 교체 + 신규 2개 추가, `docs/
test-scenarios.md`/`docs/sequence.md` 참고).

2026-10-24: **위 수정을 사용자가 직접 웹에서 테스트하다가 발견한 연쇄 버그 2개 수정** —
`GET /auth/check-email`(`AUTH-02`)이 여전히 `existsByEmail`만 보고 있어서, `signup()`은 이제
통과시킬 사람(자기 소유 매장 없는 직원 계정)인데도 **프론트 가입 폼이 이 응답으로 제출 버튼
자체를 막아버려서** 수정이 사실상 무의미해지는 문제였음. `checkEmail()`을 `signup()`과 같은
기준("이미 자기 소유 매장이 있는가")으로 맞춤(`AUTH-02` 재분류: CRUD로 보고 범위 밖이었다가
테스트 추가, `AUTH-02-S01~S03`). 같은 조사 중 `POST /staff`(직원 등록) 화면도 똑같이
`check-email`을 썼는데, 이쪽은 "이 매장에 이미 소속돼 있는가"(`createStaff()`의 재사용 기준)가
달라야 해서, 신규 엔드포인트 `GET /staff/check-email`(`STAFF-06`)을 따로 만들어 분리함(기존
`AUTH-02`는 가입 화면 전용으로 유지) — 이건 알고 보니 원래부터 있던 버그로, "같은 사람이 여러
매장에서 알바"하는 `createStaff()`의 재사용 로직을 프론트에서 한 번도 제대로 못 써봤던 상태였음.
신규 엔드포인트 +1 — **구현 79 / 미구현 0, 총 79개, 테스트 작성됨 65 / 79**(13장 참고).

2026-10-25: **`User`/`ShopUser` 완전 분리 — IAM 루트 계정/하위 사용자 모델로 재설계.**
위에서 반복 패치했던 버그 체인(가입 차단, check-email 불일치, 재발급 권한 상승)의 근본
원인이 "직원(ShopUser)이 매장 소유자(User)를 공유 FK로 참조하는 구조" 자체였음을 사용자가
AWS IAM 비유로 짚어서, 패치 대신 구조를 바꿈:
- `ShopUser.user_id`가 선택값이 됨. 직원은 더 이상 `User`를 안 만들고(`email`/`password`/
  `name`/`phone`을 `ShopUser` 자신이 직접 가짐), 매장별로 완전히 독립된 계정이 됨 — 한
  사람이 여러 매장에서 일해도 서로 비밀번호가 다를 수 있고, 한쪽을 고쳐도 다른 쪽엔 영향
  없음. OWNER 본인의 `ShopUser` 행만 `user_id`를 채우고 나머지 필드는 `User`를 미러링한
  표시 전용 사본.
- JWT 주체(subject)가 `userId`에서 `shopUserId`로 바뀜(모든 세션에 항상 존재 — OWNER도
  가입 시 자기 매장의 `ShopUser`를 항상 같이 가짐). `userId`는 OWNER 세션에서만 채워지는
  별도 nullable 클레임으로 남아 `/users/me`를 계속 지원.
- `RefreshToken.user`+`.shop` 2개 FK를 `.shopUser` 하나로 통합 — 로그아웃/재사용탐지
  무효화 범위가 "그 사람의 모든 세션"에서 "이 로그인 세션 하나"로 좁아짐(부수적 개선).
- `login()`이 사장님 탭(User 인증)과 직원 탭(ShopUser 자체 인증, User 테이블 아예 안 건드림)
  으로 완전히 분리됨. `reissue()`는 재조회할 "두 번째 신원" 자체가 없어져서 권한 혼동
  버그가 구조적으로 불가능해짐(겸사겸사 "비활성/삭제된 직원의 토큰이 계속 유효하던 갭"도
  고침).
- `checkEmail()`/`signup()`의 "자기 소유 매장이 있는가" 조인이 통째로 필요 없어짐 —
  `users` 테이블엔 이제 OWNER만 들어가서 단순 `existsByEmail`로 되돌아감. `StaffService.
  createStaff()`의 "기존 User 재사용" 분기도 전부 삭제(더 이상 재사용할 공유 계정이 없음).
  `updateStaff()`가 직원 이름을 고치면 그 사람의 다른 매장 계정까지 바뀌던 숨은 버그도
  구조적으로 사라짐.
- 직원 자기 정보 수정용 신규 엔드포인트 `GET`/`PATCH /staff/me`, `PATCH /staff/me/password`
  (`STAFF-07`~`STAFF-09`) 추가 — `/users/me`는 OWNER 전용으로 좁힘(직원 세션엔 `userId`가
  없어서).
- 표시 로직 15개 파일(`BookingResponse`/`ConsultationResponse`/`StaffResponse`/
  `ServiceResponse`/`CustomerResponse`/회원권·구독 응답 DTO들/`DashboardService`/
  `BookingService`/`ConsultationService`)이 `shopUser.getUser().getName()` 대신
  `shopUser.getName()`을 직접 읽도록 수정. 작업자 조회 패턴이 있던 13개 파일도
  `shopUserRepository.findByUserIdAndShopId(actorUserId, shopId)`(2컬럼 조합 조회) →
  `findById(actorShopUserId)`(단순 PK 조회)로 단순화.
- DB 마이그레이션 `V2__shop_user_self_contained_identity.sql` — `shop_users`에
  `email`/`password`/`name`/`phone` 컬럼 추가 + `user_id` NOT NULL 해제, 기존 직원 행의
  로그인 정보를 연결된 `users` 행에서 복사해온 뒤(기존에 여러 매장이 공유하던 계정을 실제로
  쪼갬) 분리, 스태프 전용으로만 존재하던 `users` 행 정리, `UNIQUE(shop_id, user_id)` →
  `UNIQUE(shop_id, email)`. `refresh_tokens`도 `user_id`+`shop_id` → `shop_user_id`로 교체
  (개발 중 데이터라 기존 세션은 비우고 재로그인 전제).
- `AuthServiceTest`/`StaffServiceTest` 전면 재작성(멀티샵 계정 재사용·권한 혼동 관련 옛
  회귀 테스트는 재현 자체가 불가능해져 삭제), 감사-스탬프 패턴이 있던 서비스 테스트들은
  스텁 메서드만 기계적으로 교체. 프론트는 `userId`가 195곳에서 전부 캐시 키로만 쓰이는
  걸 확인하고 그 부분은 안 건드렸고, `MyPagePage`(OWNER/직원 분기), 로그인·가입 응답의
  `shop_user_id` 필드, `StaffMember.user_id`(nullable화)만 수정. 신규 엔드포인트 +3(`STAFF-07`
  `~STAFF-09`) — **구현 82 / 미구현 0, 총 82개, 테스트 작성됨 68 / 82**(13장 참고).
  `docs/test-scenarios.md`/`docs/sequence.md`의 Auth·Staff 도메인 상세 시나리오/다이어그램은
  이 재설계로 메커니즘이 통째로 바뀌어서 전면 재작성이 필요 — 이번엔 범위 밖으로 남겨둠
  (다음에 이어서 정리).

2026-10-25: **로그인 요청에 `asStaff` 필드 추가 — 사장님/직원 탭 구분을 `shopSlug` 유무
추론 대신 명시적으로.** 기존엔 `shopSlug`가 비어있는지만 보고 사장님/직원 경로를 갈랐는데,
직원 탭인데 매장 코드를 안 적은 요청이 프론트 검증(클라이언트 측에서만 막던 것)을 우회하면
그대로 사장님 로그인 경로로 새버리는 구멍이 있었음(사용자가 로그인 흐름을 추론만으로 직접
발견). `LoginRequest`에 필수(`@NotNull`) `asStaff: Boolean` 필드를 추가해 백엔드가 직접
판단하도록 바꿈 — `asStaff=true`인데 `shopSlug`가 없으면 이제 `400 INVALID_INPUT`으로 명확히
막힘. 엔드포인트/필드 개수 변화 없음(요청 바디 필드 1개 추가뿐) — `AUTH-03` 테스트
시나리오/`sequence.md` 다이어그램 갱신 완료(`AUTH-03-S08` 재분류, `AUTH-03-S12`/`AUTH-03-C04`
신설, 총 테스트 작성됨 수는 70으로 증가).

2026-10-25: **인증 실패 시 403이 아니라 401을 반환하도록 `JwtAuthenticationEntryPoint` 추가.**
토큰이 없거나 유효하지 않은 요청이 `anyRequest().authenticated()`에 걸리면, Spring Security
기본 엔트리포인트(`Http403ForbiddenEntryPoint`)가 `403`+빈 바디를 내려주고 있었음 — 위 에러
코드 표(§0)에는 `INVALID_TOKEN`이 `401`로 문서화돼 있었는데 실제 동작은 그렇지 않았던
간극. 프론트 `client.ts`의 "401이면 refresh 후 1회 재시도" 안전망이 정확히 `401`만 체크해서,
클라이언트 측 선제 만료 감지를 놓치는 경우(시계 오차 등) 이 안전망이 걸리지 않는 문제로
이어짐 — 토큰 유효시간을 10초/60초로 줄여 실제 API 호출로 재현·검증한 뒤 발견. `SecurityConfig`
에 `exceptionHandling(authenticationEntryPoint(...))` 연결, `401 INVALID_TOKEN` + 표준
`ApiResponse` 에러 바디로 응답하도록 수정(`@PreAuthorize` 권한 부족 시의 기존 `403
ACCESS_DENIED` 동작은 영향 없음 — 별도 경로). 엔드포인트 개수 변화 없음(횡단 보안 인프라
수정).

2026-10-31: **`POST`/`GET /memberships/{id}/refund(s)` 뒤늦게 문서화.** 2026-10-14에 이미
구현·배포됐던 회원권 환불 엔드포인트 2개가 이 §12 목록·`docs/sequence.md`·
`docs/test-scenarios.md` 전부에서 ID를 안 받고 빠져있던 걸, 전 도메인 시퀀스 다이어그램
재검증 작업(Customer→Staff→Booking→Consultation→Dashboard→Membership 순으로 진행) 중
`CustomerMembershipController`를 직접 읽다가 발견. 코드 변경 없이 문서만 새로 작성(9장
참고) — `MBR-07`(환불)/`MBR-08`(환불 내역 조회) 신규 ID 부여. 테스트는 아직 없음. 신규
엔드포인트 +2 — **구현 84 / 미구현 0, 총 84개, 테스트 작성됨 68 / 84**(13장 참고).

2026-10-31: **`POST`/`GET /subscriptions/{id}/refund(s)` 뒤늦게 문서화.** 회원권 환불
(바로 위 항목)과 같은 날(2026-10-14) 같이 구현·배포됐던 구독 환불 엔드포인트 2개도 똑같이
빠져있던 걸, 회원권 쪽을 문서화한 직후 "구독도 똑같이 빠져있을 것"이라고 예상하고 확인해서
발견. 10장의 기존 "환불 기능: 아직 설계 전" 메모도 같이 정리(실제로는 이미 구현돼 있었고,
구상했던 "이월 잔액 비례 환불" 방식 대신 회원권과 같은 "직원 직접 입력 + 전량 소멸" 방식으로
단순화돼 있었음). 코드 변경 없이 문서만 새로 작성(10장 참고) — `SUB-08`(환불)/`SUB-09`(환불
내역 조회) 신규 ID 부여. 테스트는 아직 없음. 신규 엔드포인트 +2 — **구현 86 / 미구현 0,
총 86개, 테스트 작성됨 68 / 86**(13장 참고).

2026-11-01: **`MBR-07`/`MBR-08`/`SUB-08`/`SUB-09`(회원권·구독 환불) 테스트 작성.** 위 두
항목에서 "테스트는 아직 없음"으로 남겨뒀던 걸 해소 — 돈이 나가는 민감한 로직이라 우선순위
높게 작성함. 성공/초과환불/중복환불/환불불가/소유권 가드 전부 커버, 구독은 "구독 하나에
여러 항목이 있으면 전부 소멸"하는 핵심 동작(`SUB-08-S01`)을 실제 코드의 항목 순회 로직을
잠깐 깨뜨려 이 테스트만 정확히 실패하는 것까지 확인한 뒤(red) 원복(green)해서 검증.
엔드포인트 개수 변화 없음(테스트만 추가) — **구현 86 / 미구현 0, 총 86개, 테스트 작성됨
72 / 86**(13장 참고).

2026-11-02: **비밀번호 변경 시 refresh token 전체 무효화 추가 + `USER-01`/`USER-02`/`USER-03`
테스트 신규 작성.** 사용자가 직접 브라우저로 클릭 테스트하던 중 "비밀번호를 바꿔도 로그아웃이
안 되는 게 맞냐"는 질문에서 발견 — 탈취된 세션이 있었다면 비밀번호를 바꿔도 그 세션은 자연
만료까지 계속 유효하던 보안 갭이었음. `PATCH /users/me/password`/`PATCH /staff/me/password`
둘 다 성공 시 `revokeAllByShopUserId`(기존 `logout()`/재사용 탐지와 동일 메서드)로 수정 —
프론트도 성공 시 조용히 닫던 걸 "확인 누르면 로그아웃" 흐름으로 같이 변경. 그동안 테스트가
전혀 없었던 `UserService`(`getMe`/`updateMe`/`changePassword`)에 처음 테스트를 붙임
(`USER-04`~`USER-06`은 S3 연동이라 범위 밖). 엔드포인트 개수 변화 없음 — **구현 86 / 미구현 0,
총 86개, 테스트 작성됨 75 / 86**(13장 참고).

2026-11-04: **서비스 삭제/비활성화가 연결된 횟수형 회원권을 "조용히 고장"내던 갭을 메움.**
서비스가 소프트 삭제(`is_deleted=true`)라 FK는 안 끊기지만, 비활성화되는 순간 예약 생성
드롭다운에서 빠지면서 그 서비스에 묶인 COUNT 회원권을 가진 고객이 잔여 횟수를 영영 못 쓰게
되는 문제를 사용자가 직접 질문해서 발견(`docs/sequence.md` 참고용 토론 없이 대화로 설계).
(1) `PATCH /services/{id}`가 `is_active: true→false`로 전환될 때 연결된 활성 COUNT 회원권
상품을 연쇄적으로 비활성화(신규 판매 차단, `MembershipPlan.deactivateDueToServiceChange`).
(2) `MembershipPlanResponse`에 `service_inactive` 필드 추가, 프론트 상세 모달에 안내 배너.
(3) `PATCH /membership-plans/{id}`가 서비스 비활성/삭제 상태에서 `is_active: true`로 되돌리는
시도를 `409 MEMBERSHIP_PLAN_SERVICE_INACTIVE`로 거부. (4) **이미 이 회원권을 보유한 고객은
계속 쓸 수 있어야 한다**는 요구사항에 맞춰, 프론트 예약 생성 화면(`BookingFormModal`)이
"고객이 보유한 만료 전·잔여 횟수 있는 COUNT 회원권에 연결된 서비스"는 비활성이어도 서비스
드롭다운에 예외로 끼워 넣도록 수정(백엔드는 애초에 예약 생성 시 서비스 `is_active`를 전혀
검증하지 않아 변경 불필요 — `GET /services`도 `is_deleted`만 거르고 `is_active`는 안 걸러서
프론트가 이미 전체 목록을 들고 있었음, 숨기던 건 프론트 필터뿐이었음). 엔드포인트 신규/삭제
없음, 기존 `SVC-03`/`MBR-02`/`MBR-03`에 시나리오만 보강 — **구현 86 / 미구현 0, 총 86개,
테스트 작성됨 75 / 86**(13장 참고, 카운트는 엔드포인트 단위라 변화 없음).

2026-11-06: **서비스 삭제/비활성화 갭을 구독(Subscription) 상품까지 확장.** 위 회원권 건을
사용자가 직접 보더니 "구독 쪽도 똑같이 해주자"고 요청 — 다만 구독은 상품 1개에 구성 항목이
여러 개라(서비스별로 각각 다를 수 있음) 회원권의 "상품 1개 = 서비스 1개" 전제가 안 맞음.
논의 끝에 "항목 하나라도 깨지면 상품 전체를 비활성화"(부분 비활성 대신 단순한 전체 비활성)로
확정. (1) `PATCH /services/{id}`가 활성→비활성 전환될 때, 그 서비스를 구성 항목으로 포함한
활성 구독 상품도 연쇄적으로 비활성화(`SubscriptionPlan.deactivateDueToServiceChange`, 같은
상품에 걸린 항목이 여러 개여도 상품은 한 번만 비활성화되게 중복 제거). (2)
`SubscriptionPlanItemResponse`/`SubscriptionPlanResponse` 양쪽에 `service_inactive` 추가 —
항목 단위(그 항목만) + 상품 단위(항목 중 하나라도 true면 true) 둘 다 내려줘서, 프론트가 상품
배너와 항목별 "(종료됨)" 표시를 둘 다 할 수 있게 함. (3) `PATCH /subscription-plans/{id}`가
구성 항목 중 비활성/삭제된 서비스가 있는 채로 `is_active: true`로 되돌리는 시도를 `409
SUBSCRIPTION_PLAN_SERVICE_INACTIVE`로 거부. (4) 프론트 `BookingFormModal`의 "보유 중이면
종료된 서비스도 예약 가능" 예외 로직을 회원권뿐 아니라 구독(`useCustomerSubscriptions`)까지
보도록 확장. 엔드포인트 신규/삭제 없음, 기존 `SVC-03`/`SUB-02`/`SUB-03`에 시나리오만 보강 —
**구현 86 / 미구현 0, 총 86개, 테스트 작성됨 75 / 86**(13장 참고).

2026-11-09: **이메일 인증 + 비밀번호 찾기(사장님) + 직원 비밀번호 재설정(사장님이 대신)
신규 구현 — 뒤늦게 문서화.** AWS SES로 메일 발송 인프라를 처음 갖춤(`EmailService`,
`software.amazon.awssdk:ses`, 메일 실패해도 예외 안 던지고 로그만 남겨서 본 작업을 안 막음).
`POST /auth/signup`이 더 이상 가입 즉시 토큰을 주지 않고(1장 참고) 이메일 인증을 거쳐야
`POST /auth/login`이 통과하도록 바뀜(`403 EMAIL_NOT_VERIFIED`). `POST`
`/auth/verify-email`·`/auth/resend-verification`·`/auth/forgot-password`·`/auth/reset-password`
4개(1장) + `POST /staff/{id}/reset-password`(5장, 직원은 셀프서비스가 없어 사장님/매니저가
대신 트리거) 총 5개 엔드포인트 신규. 전부 60초 재발송 쿨다운(새 컬럼 없이 `만료시각−유효기간`
역산), 토큰은 `UUID 2개 이어붙인 32자리` 랜덤 문자열. 같은 날 메일 본문에 링크를 하이퍼링크로
못 누르던 문제도 수정(HTML 바디 추가, 기존 `.text()`만 있던 `Body`에 `.html()` 병행).
**STAFF-10 쿨다운 버그**: 처음엔 직원 상세 모달을 닫았다 열면 남은 쿨다운이 클라이언트 메모리
상태라 날아가 보이던 버그가 있었음 — `StaffResponse`에 `password_reset_expires_at`을 실어
서버값을 그대로 보여주도록 고침(2026-11-10). 테스트는 아직 없음(직접 API 호출로만 검증).
신규 엔드포인트 +5 — **구현 91 / 미구현 0, 총 91개, 테스트 작성됨 75 / 91**(13장 참고).

2026-11-09: **직원 프로필 사진 추가 — 뒤늦게 문서화.** `GET /staff/me/avatar-presets`·
`PATCH /staff/me/avatar`·`POST /staff/me/avatar`(multipart) 3개(5장) — `GET`/`PATCH`/
`POST /users/me/avatar*`(1-1장)와 완전히 같은 로직의 직원용 복제. **본인만 변경 가능**,
직원 관리 화면(사장님/매니저)에서는 조회만 됨(의도된 설계). 테스트는 아직 없음. 신규
엔드포인트 +3 — **구현 94 / 미구현 0, 총 94개, 테스트 작성됨 75 / 94**(13장 참고).

2026-11-10: **알림(Notification) — SSE 실시간 활동 피드 신규 구현.** 헤더 종모양 아이콘에
같은 매장 오너/직원의 행동(직원·서비스·회원권/구독 상품 CRUD, 회원권/구독 판매, 예약 생성·결제,
선결제 충전)을 실시간으로 보여줌. `GET /notifications`·`GET /notifications/stream`(SSE) 2개
신규(11장). `JwtAuthenticationFilter`에 쿼리스트링 `?token=` fallback 추가(브라우저
`EventSource`가 커스텀 헤더를 못 보내서 이 스트림에만 필요). `ShopActivity` 테이블은 삭제
로직 없이 영구 보존(감사 로그 겸용) — 조회(`GET /notifications`)만 최근 30개로 제한. 같은 날
알림 클릭 시 해당 화면(예약 캘린더+상세모달 / 직원·서비스·회원권·구독·고객 상세모달)으로 바로
이동하는 기능도 추가(`target_type`/`target_id`/`target_date` 필드, 11장 참고) — 그룹 예약도
별도 타입 없이 그 그룹에 속한 예약 하나의 id로 충분(프론트가 이미 `booking_group_id`로 묶어서
보여주는 기존 로직 재사용). 테스트는 아직 없음(Playwright + 직접 API 호출로 실사용 계정까지
포함해 검증). 신규 엔드포인트 +2 — **구현 96 / 미구현 0, 총 96개, 테스트 작성됨 75 /
96**(13장 참고).

2026-11-10: **5장(Staff) 문서 전면 수정 — 2026-10-25 `User`/`ShopUser` 분리 이후 한 번도
안 고쳐져 있던 걸 발견해서 바로잡음(기능 변경 없음, 기록 정정).** "변경 4" 각주가 여전히
"이메일이 다른 매장에 있으면 기존 계정을 재사용한다"는 **폐기된** 동작을 현재 동작인 것처럼
설명하고 있었고, `POST /staff` 응답 예시에도 그때 이미 없어진 `user_id` 값(이제 직원은 항상
`null`)이 그대로 남아있었음 — 전부 현재 코드 기준으로 재작성. `GET /staff/check-email`·
`GET`/`PATCH /staff/me`·`PATCH /staff/me/password`는 이미 13장 목록·테스트엔 `STAFF-06~09`로
있었는데 5장 본문 설명 자체가 아예 없던 것도 같이 채움. 1장도 같은 이유로 `POST /auth/login`
요청 예시에 `as_staff` 필드가 빠져있던 걸 추가(2026-10-25에 구현은 됐는데 본문 예시만 안
고쳐져 있었음). 엔드포인트 개수 변화 없음(문서만 정정) — 13장 캐노니컬 총계 줄 자체가
2026-10-14 이후 "82"에 멈춰있던 것도 이번에 86으로 재정정(위 §13 각주 참고).

2026-11-22: **Admin(관리자) 도메인 신규 구현 — 12장 전체.** SUPER_ADMIN 전용 콘솔. 관리자
인증(TOTP 2차 인증) 1, 점검모드 2, 공지사항(리치 텍스트+이미지 업로드, S3 orphan 정리) 7,
가이드투어(driver.js) 4, 매장 관리 3, 사용자 관리(자기잠금 방지 포함) 3, 총 20개. 전부 처음부터
서비스+컨트롤러 테스트를 같이 작성함(아래 참고). 같은 날 `AuthService.loginAsOwner/
loginAsStaff/reissue`에 매장/계정 비활성화 로그인 차단 로직을 추가하고 테스트
(`AUTH-03-S14~S16`, `AUTH-04-S09~S11`)도 붙였으나, 기존 `AUTH-03`/`AUTH-04` 엔드포인트 코드
안에서의 테스트 추가라 엔드포인트 총계엔 영향 없음(+0). 이 작업 중 기존 `@EnumSource(Role.class)`
파라미터화 테스트 10개 파일(예약/고객/회원권/구독/서비스/직원 등)이 2026-10-24 `Role.SUPER_ADMIN`
추가 이후 한 번도 전체 스위트를 안 돌려본 탓에 생긴 잠재 실패 40건을 발견 — 전부
`@EnumSource(value = Role.class, names = {"OWNER", "MANAGER", "STAFF"})`로 고쳐 해결(이번 작업이
만든 회귀가 아니라 기존 갭이었음, 전체 스위트 재실행으로 0 실패 확인). 신규 엔드포인트 +20 —
**구현 116 / 미구현 0, 총 116개, 테스트 작성됨 95 / 116**(14장 참고).

2026-11-24: **Plan(플랜 관리) 5 + Subscription(구독 관리) 3, 총 8개 신규 구현 — 12-1/12-2장.**
SUPER_ADMIN 전용. 플랜은 매장 단위 과금 요금제(직원 수/시술 사진 업로드 한도), 구독은 매장별
상태(체험중/활성/일시정지/해지)·결제주기·기간을 수동 관리하는 화면. 둘 다 처음부터 서비스+컨트롤러
테스트를 같이 작성함. 플랜 배정 로직(+다운그레이드 시 정원 초과 직원 자동 비활성화 캐스케이드)은
두 화면이 공유하는 `ShopPlanAssignmentService`로 분리(`PLAN-ASSIGN-S01~07`, 엔드포인트 코드 아님 —
`ADM-SHOP-02`/`ADM-SUB-03` 양쪽이 내부적으로 이걸 씀, 12-1장 참고). 같은 날 기존 엔드포인트
5개에 플랜 한도 관련 테스트/동작을 추가(엔드포인트 신규/삭제 없음, +0): `POST /staff`·
`PATCH /staff/{id}`(직원 수 제한, `PLAN_STAFF_LIMIT_EXCEEDED`), `POST /booking-groups/{id}/photos`
(시술 사진 장수 제한, `PLAN_PHOTO_LIMIT_EXCEEDED`), `POST /auth/signup`(가입 시 기본 구독 자동
생성), `GET /shop/settings`(플랜 한도 노출 — 이 엔드포인트는 이번에 **처음으로 테스트 작성**,
`SHOP-01-S01~S03`). 신규 엔드포인트 +8, 기존 엔드포인트 중 테스트 신규 작성 +1(`SHOP-01`) —
**구현 124 / 미구현 0, 총 124개, 테스트 작성됨 104 / 124**(14장 참고).
