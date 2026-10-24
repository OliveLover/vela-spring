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

각 섹션 제목의 장 번호는 `docs/api-spec.md`의 장 번호와 동일합니다.

---

## 1. Auth

### `POST /auth/login` — public

**서비스**: `AuthServiceTest.Login` (`domain/auth/service/AuthServiceTest.java`)
- OWNER는 소유 매장으로 로그인한다
- 비밀번호가 틀리면 LOGIN_FAILED
- 이메일이 없으면 LOGIN_FAILED
- OWNER인데 소유 매장이 없으면 LOGIN_FAILED
- 직원은 매장코드로 찾은 매장에서의 role을 토큰에 싣는다 *(유저 전역 role이 아니라 그 매장에서의 role을 쓰는 멀티샵 핵심 로직)*
- 같은 유저가 여러 매장에 소속돼도 매장코드로 정확한 매장을 고른다 *(한 사람이 알바처럼 여러
  매장에서 일하면 User는 하나인데 ShopUser 행은 매장마다 따로 있고 role도 다를 수 있음 —
  `findByUserIdAndShopId`로 유저+매장을 같이 좁혀야 하는 이유를 직접 검증: 같은 이메일로 매장
  코드만 바꿔 두 번 로그인해서 서로 다른 매장/role이 올바르게 섞이지 않는지 확인)*
- 다른 매장 OWNER가 내 매장에 직원으로도 소속돼있으면 매장코드로 직원 role을 받는다 *(2026-10-24
  회귀 테스트 — `StaffService.createStaff()`는 이메일이 이미 존재하면 전역 role과 무관하게 계정을
  재사용해서 ShopUser만 새로 추가하므로, "다른 매장의 OWNER를 내 매장 직원으로 영입"하는 것도
  막혀있지 않음. 그런데 예전 `login()`은 `user.role == OWNER`만 보고 먼저 분기해서, 이런 사람이
  shopSlug를 정확히 보내도 무시하고 항상 본인 소유 매장으로 로그인시켜버리는 버그가 있었음 —
  사용자가 코드를 직접 읽다가 발견. 분기 기준을 "shopSlug 유무"로 바꿔서 고치고, `findByOwnerId`가
  호출 안 됐는지(버그 경로를 안 탔는지)까지 `verify`로 고정)*
- 직원이 매장코드 없이 로그인하면 LOGIN_FAILED
- 매장코드가 존재하지 않으면 LOGIN_FAILED
- 이 매장 소속이 아니면 LOGIN_FAILED
- 비활성화된 직원이면 LOGIN_FAILED

**컨트롤러**: `AuthControllerTest` (`domain/auth/controller/AuthControllerTest.java`)
- 로그인에 성공하면 200과 토큰을 반환한다
- 이메일이 비어있으면 400
- 비밀번호가 비어있으면 400

### `POST /auth/reissue` — public

**서비스**: `AuthServiceTest.Reissue` (`domain/auth/service/AuthServiceTest.java`)
- 직원 토큰을 재발급하면 그 매장에서의 role을 다시 조회한다 *(로그인 이후 이 매장에서 role이
  바뀌었을 수 있어 토큰에 캐시된 값을 안 믿고 매번 다시 조회)*
- OWNER는 매장조회 없이 OWNER role을 유지한다
- 토큰이 유효하지 않으면 INVALID_TOKEN
- 저장된 토큰이 없으면 INVALID_TOKEN
- 이미 폐기된 토큰이면 REFRESH_TOKEN_REUSED로 전체 세션을 무효화한다 *(토큰 재사용 탐지 → 탈취
  의심 시 해당 유저의 모든 리프레시 토큰 폐기)*
- 만료된 토큰이면 EXPIRED_TOKEN
- 저장된 매장정보가 없으면 INVALID_TOKEN
- 매장에서의 role을 못 찾으면 INVALID_TOKEN

**컨트롤러**: `AuthControllerTest` (`domain/auth/controller/AuthControllerTest.java`)
- 재발급에 성공하면 200과 새 토큰을 반환한다
- refresh_token이 비어있으면 400

> `signup`/`check-email`/`logout`은 단순 CRUD라 범위 밖(테스트 없음).

---

## 3. Service

### `GET`/`POST`/`PATCH /services`, `DELETE /services/{id}`

**서비스**: `ServiceServiceTest` (`domain/service/service/ServiceServiceTest.java`)
- `CreateService`: 매장과 요청값으로 서비스를 생성하고 응답한다 / 매장이 없으면 SHOP_NOT_FOUND /
  actor로 조회되는 ShopUser가 없어도 createdBy null로 생성된다
- `ListServices`: 삭제되지 않은 매장 서비스만 반환한다
- `UpdateService`: 정상 수정하면 변경된 값으로 응답한다 / 존재하지 않는 서비스면 SERVICE_NOT_FOUND
  / 다른 매장 소속 서비스면 SERVICE_NOT_FOUND로 가린다 / 이미 삭제된 서비스면 SERVICE_NOT_FOUND
- `DeleteService`: 활성 상태면 삭제를 거부한다 / 비활성 상태면 소프트 삭제된다 / 다른 매장 소속이면
  SERVICE_NOT_FOUND로 가린다

**컨트롤러**: `ServiceControllerTest` (`domain/service/controller/ServiceControllerTest.java`)
- 생성은 OWNER/MANAGER만 허용한다(role 파라미터) / 생성은 STAFF를 거부한다 / 생성시 이름이
  비어있으면 400
- 목록조회는 모든 role이 허용된다
- 수정은 STAFF를 거부한다 / 수정은 OWNER/MANAGER를 허용한다
- 삭제는 STAFF를 거부한다 / 삭제는 OWNER/MANAGER를 허용한다

---

## 4. Customer

### `GET`/`POST /customers`, `PATCH /customers/{id}`, `DELETE /customers/{id}`, `PATCH /customers/{id}/blacklist`, `GET /customers/{id}/credit-transactions`, `POST /customers/{id}/credit`, `GET /customers/credit-topups`

**서비스**: `CustomerServiceTest` (`domain/customer/service/CustomerServiceTest.java`)
- `ListCustomers`: 활성 고객만 반환한다
- `CreateCustomer`: 고객을 생성한다 / 전화번호가 중복되면 예외
- `UpdateCustomer`: 고객 정보를 수정한다 / 전화번호 변경시 중복이면 예외 / 다른 매장 소속이면
  CUSTOMER_NOT_FOUND
- `UpdateBlacklist`: 블랙리스트로 등록한다 / 블랙리스트를 해제한다 / 고객이 없으면 CUSTOMER_NOT_FOUND
- `ListCreditTransactions`: 고객의 크레딧 거래내역을 반환한다 / 다른 매장 소속이면 CUSTOMER_NOT_FOUND
- `AddCredit`: 선결제를 충전한다 / 다른 매장 소속이면 CUSTOMER_NOT_FOUND
- `ListCreditTopUpsForShop`: 매장의 선결제 충전내역을 반환한다
- `DeleteCustomer`: 고객을 비활성화한다 / 다른 매장 소속이면 CUSTOMER_NOT_FOUND

**컨트롤러**: `CustomerControllerTest` (`domain/customer/controller/CustomerControllerTest.java`)
- 고객 목록조회는 모든 role이 허용된다
- 고객 생성은 모든 role이 허용된다 / 고객 생성시 이름이 없으면 400
- 고객 수정은 모든 role이 허용된다
- 고객 삭제는 STAFF를 거부한다 / 고객 삭제는 OWNER/MANAGER를 허용한다
- 블랙리스트 등록은 STAFF를 거부한다 / 블랙리스트 등록은 OWNER/MANAGER를 허용한다
- 크레딧 거래내역 조회는 모든 role이 허용된다
- 선결제 충전은 모든 role이 허용된다 / 선결제 충전시 결제내역이 비어있으면 400
- 매장 선결제 충전내역 조회는 STAFF를 거부한다 / OWNER/MANAGER를 허용한다

### `GET /customers/{id}/bookings`, `GET /customers/{id}/payment-history`

**서비스**: `BookingServiceTest.ListBookingsByCustomer` / `ListPaymentHistoryForCustomer`
(`domain/booking/service/BookingServiceTest.java`)
- `ListBookingsByCustomer`: 예약이 없으면 빈 목록을 반환한다 / 그룹 없는 예약은 사진 없이
  반환한다 / 그룹에 속한 예약은 전후 사진을 타입별로 나눠 반환한다 / 고객이 없으면
  CUSTOMER_NOT_FOUND / 다른 매장 소속이면 CUSTOMER_NOT_FOUND로 가린다
- `ListPaymentHistoryForCustomer`: 결제확인된 예약들을 최근순으로 반환한다 / 결제확인된 예약이
  없으면 빈 목록을 반환한다 / 고객이 없으면 CUSTOMER_NOT_FOUND / 다른 매장 소속이면
  CUSTOMER_NOT_FOUND로 가린다

**컨트롤러**: `CustomerControllerTest`
- 예약 목록조회는 모든 role이 허용된다
- 결제이력 조회는 모든 role이 허용된다

### `POST`/`GET /customers/{id}/memberships`, `GET /customers/{id}/memberships/{id}/transactions`

**서비스**: `CustomerMembershipServiceTest.Purchase` / `ListMemberships` / `ListTransactions`
(`domain/membership/service/CustomerMembershipServiceTest.java`)
- `Purchase`: 상품을 구매한다 / 결제 합계가 상품가격과 다르면 INVALID_INPUT / 상품이 비활성이면
  MEMBERSHIP_PLAN_INACTIVE / 상품이 없으면 MEMBERSHIP_PLAN_NOT_FOUND / 고객이 다른 매장 소속이면
  CUSTOMER_NOT_FOUND
- `ListMemberships`: 고객의 회원권목록을 구매일 최신순으로 반환한다 / 다른 매장 소속이면
  CUSTOMER_NOT_FOUND
- `ListTransactions`: 거래내역을 반환한다 / 회원권이 없으면 CUSTOMER_MEMBERSHIP_NOT_FOUND / 다른
  고객 소속이면·다른 매장 소속이면 CUSTOMER_MEMBERSHIP_NOT_FOUND로 가린다

**컨트롤러**: `CustomerControllerTest`
- 회원권 구매는 모든 role이 허용된다 / 회원권 구매시 상품을 안 고르면 400
- 회원권 목록조회는 모든 role이 허용된다
- 회원권 거래내역 조회는 모든 role이 허용된다

### `POST`/`GET /customers/{id}/subscriptions`, `GET /customers/{id}/subscriptions/{id}/items/{id}/transactions`

**서비스**: `CustomerSubscriptionServiceTest.Purchase` / `ListSubscriptions` / `ListItemTransactions`
(`domain/subscription/service/CustomerSubscriptionServiceTest.java`)
- `Purchase`: 정상 구매하면 구독과 상품의 항목들을 그대로 생성한다 / 결제수단이 섞이면 null로
  저장된다 / 고객이 없으면·다른 매장 고객이면 CUSTOMER_NOT_FOUND / 상품이 없으면·삭제된 상품이면·
  다른 매장 상품이면 SUBSCRIPTION_PLAN_NOT_FOUND / 판매중단된 상품이면
  SUBSCRIPTION_PLAN_INACTIVE / 결제 합계가 상품가격과 다르면 INVALID_INPUT
- `ListSubscriptions`: 고객의 구독 목록을 최근 구매순으로 반환한다 / 리필 시점이 지난 항목은
  채워지고 정기 리필 거래가 남는다 *(스케줄러 없이 조회 시점에 지연 계산하는 핵심 로직)* / 리필
  시점이 안 지났으면 그대로 두고 거래를 안 남긴다 / 고객이 없으면·다른 매장 고객이면
  CUSTOMER_NOT_FOUND
- `ListItemTransactions`: 항목의 거래 내역을 최근순으로 반환한다 / 구독이 없으면·다른 고객
  소속이면·다른 매장 소속이면 CUSTOMER_SUBSCRIPTION_NOT_FOUND / 항목이 없으면·항목이 다른 구독
  소속이면 CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND

**컨트롤러**: `CustomerControllerTest`
- 구독 구매는 모든 role이 허용된다 / 결제내역이 비어있으면 role과 무관하게 400
- 구독 목록조회는 모든 role이 허용된다
- 항목별 거래내역 조회는 모든 role이 허용된다

---

## 5. Staff

### `POST`/`GET /staff`, `GET /staff/bookable`, `PATCH`/`DELETE /staff/{id}`

**서비스**: `StaffServiceTest` (`domain/staff/service/StaffServiceTest.java`)
- `CreateStaff`: 신규 이메일이면 유저를 새로 만들어 직원으로 등록한다 / 기존 유저이고 이 매장에
  없으면 계정을 재사용한다 *(멀티샵 계정 재사용 핵심 로직)* / 기존 유저가 이미 이 매장 소속이면
  EMAIL_DUPLICATED / OWNER role로 생성하면 INVALID_INPUT / 매장이 없으면 SHOP_NOT_FOUND
- `ListStaff`: OWNER를 제외한 직원 목록을 반환한다
- `ListBookableStaff`: OWNER를 포함한 전체 목록을 반환한다
- `UpdateStaff`: 직원 정보를 수정한다 / 비활성에서 활성으로 전환한다 / 활성에서 비활성으로
  전환한다 / OWNER role로 변경하면 INVALID_INPUT / 직원이 없으면 STAFF_NOT_FOUND / 다른 매장
  소속이면 STAFF_NOT_FOUND로 가린다
- `DeleteStaff`: 비활성 직원을 삭제한다 / 활성 직원이면 STAFF_STILL_ACTIVE *(활성 상태면 삭제 못
  하는 가드)* / 직원이 없으면 STAFF_NOT_FOUND / 다른 매장 소속이면 STAFF_NOT_FOUND로 가린다

**컨트롤러**: `StaffControllerTest` (`domain/staff/controller/StaffControllerTest.java`)
- 생성은 STAFF를 거부한다 / OWNER/MANAGER를 허용한다 / 생성시 이메일 형식이 틀리면 400
- 목록조회는 STAFF를 거부한다 / OWNER/MANAGER를 허용한다
- 예약담당자 목록조회는 모든 role이 허용된다 *(`/staff/bookable`만 STAFF도 허용되는 권한 차이)*
- 수정은 STAFF를 거부한다 / OWNER/MANAGER를 허용한다 / 수정시 이름이 없으면 400
- 삭제는 STAFF를 거부한다 / OWNER/MANAGER를 허용한다

---

## 6. Booking / 6-1. Booking Group / 6-2. Refund

> `BookingService` 하나가 예약·그룹·결제·환불을 전부 담당하는 1400줄짜리 클래스라, 테스트도 전부
> `BookingServiceTest.java` 한 파일에 `@Nested` 클래스로 모여 있습니다.

### `POST /bookings`

**서비스**: `BookingServiceTest.CreateBooking`
- 예약을 생성한다
- 매장이 없으면 SHOP_NOT_FOUND
- 고객이 없으면·다른 매장 소속이면 CUSTOMER_NOT_FOUND
- 상담이 다른 매장 소속이면 CONSULTATION_NOT_FOUND
- 서비스가 없으면·다른 매장 소속이면 SERVICE_NOT_FOUND
- 담당자가 다른 매장 소속이면 STAFF_NOT_FOUND
- 담당자 시간이 겹치면·고객 시간이 겹치면·상담과 시간이 겹치면 BOOKING_TIME_CONFLICT

**컨트롤러**: `BookingControllerTest`
- 생성은 모든 role이 허용된다 / 생성시 고객을 안 고르면 400

### `GET /bookings`

**서비스**: `BookingServiceTest.ListBookings`
- 기간 내 예약 목록을 반환한다 / 예약이 없으면 빈 목록을 반환한다

**컨트롤러**: `BookingControllerTest` — 목록조회는 모든 role이 허용된다

### `GET /bookings/history`

**서비스**: `BookingServiceTest.ListAllForShop`
- 매장 전체 예약을 최근순으로 반환한다 / 예약이 없으면 빈 목록을 반환한다

**컨트롤러**: `BookingControllerTest` — 예약이력조회는 STAFF를 거부한다 / OWNER/MANAGER를
허용한다

### `GET /bookings/payment-history`

**서비스**: `BookingServiceTest.ListPaymentHistoryForShop`
- 그룹 없는 예약은 개별 행으로 반환한다
- 그룹에 예약이 2개 이상이면 한 줄로 합쳐서 반환한다 *(핵심 로직)*
- 그룹에 예약이 1개뿐이면 개별 행으로 반환한다 *(단건 결제 경로를 탄 1개짜리 그룹은 합치지 않는
  분기 — 핵심 로직)*
- 결제확인된 예약이 없으면 빈 목록을 반환한다

**컨트롤러**: `BookingControllerTest` — 수납이력조회는 모든 role이 허용된다

### `PATCH /bookings/{id}`

**서비스**: `BookingServiceTest.UpdateBooking`
- 예약을 수정한다
- 이미 환불된 예약이면 BOOKING_ALREADY_REFUNDED
- 예약이 없으면·다른 매장 소속이면 BOOKING_NOT_FOUND
- 서비스가 없으면 SERVICE_NOT_FOUND
- 담당자 시간이 겹치면·고객 시간이 겹치면·상담과 시간이 겹치면 BOOKING_TIME_CONFLICT

**컨트롤러**: `BookingControllerTest` — 수정은 모든 role이 허용된다

### `DELETE /bookings/{id}`

**서비스**: `BookingServiceTest.DeleteBooking`
- 예약을 삭제한다
- 결제 확인된 예약이면 BOOKING_PAYMENT_CONFIRMED
- 예약이 없으면 BOOKING_NOT_FOUND
- 그룹의 마지막 예약이면 그룹도 같이 삭제된다 / 그룹에 다른 예약이 남아있으면 그룹은 유지된다

**컨트롤러**: `BookingControllerTest` — 삭제는 모든 role이 허용된다

### `POST /bookings/{id}/payments`

**서비스**: `BookingServiceTest.ProcessPayment`
- 결제를 등록하고 완납 처리한다
- 이미 환불된 예약이면 BOOKING_ALREADY_REFUNDED
- 예약이 없으면 BOOKING_NOT_FOUND
- 저장된 결제 내역 수정이 반영된다 / 저장된 결제 내역 삭제가 반영된다
- 수정할 결제 내역이 없으면 PAYMENT_NOT_FOUND
- 결제 삭제로 전체 리셋하면 미확정 상태로 돌아간다
- 선결제 잔액 사용이 반영된다
- 초과결제분이 선결제 잔액으로 적립된다
- 회원권 차감이 반영된다 / 회원권이 만료됐으면 MEMBERSHIP_EXPIRED
- 구독 차감이 반영된다

**컨트롤러**: `BookingControllerTest` — 결제등록은 모든 role이 허용된다

### `GET /bookings/{id}/payments`

**서비스**: `BookingServiceTest.ListPayments`
- 결제 내역을 반환한다 / 예약이 없으면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingControllerTest` — 결제내역조회는 모든 role이 허용된다

### `POST /bookings/{id}/refund`

**서비스**: `BookingServiceTest.RefundBooking`
- 환불을 처리한다
- 그룹에 예약이 2개 이상이면 BOOKING_GROUP_REFUND_NOT_SUPPORTED *(그룹 전체 환불은
  `refundBookingGroup`으로 따로 가야 한다는 가드)*
- 이미 환불된 예약이면 BOOKING_ALREADY_REFUNDED
- 결제 확인 전이면 BOOKING_NOT_REFUNDABLE
- 환불 금액이 받은 금액을 넘으면 BOOKING_REFUND_EXCEEDS_PAID
- 선결제 환불이 크레딧에 반영된다

**컨트롤러**: `BookingControllerTest` — 환불은 STAFF를 거부한다 / OWNER/MANAGER를 허용한다

### `GET /bookings/{id}/refunds`

**서비스**: `BookingServiceTest.ListRefunds`
- 환불 내역을 반환한다 / 예약이 없으면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingControllerTest` — 환불내역조회는 모든 role이 허용된다

### `POST /booking-groups`

**서비스**: `BookingServiceTest.CreateBookingGroup`
- 그룹 예약을 생성한다
- 고객이 없으면·다른 매장 소속이면 CUSTOMER_NOT_FOUND

**컨트롤러**: `BookingGroupControllerTest` — 생성은 모든 role이 허용된다 / 생성시 서비스가
비어있으면 400

### `POST /booking-groups/{id}/payments`

**서비스**: `BookingServiceTest.ProcessGroupPayment`
- 그룹 결제를 카드 한 줄로 처리한다 *(예약별 할인/회원권/구독 적용 후 남은 청구액에 결제수단을
  워터폴로 분배하는 핵심 로직)*
- 그룹이 없으면·다른 매장 소속이면·그룹에 속하지 않은 예약이면 BOOKING_NOT_FOUND
- 전체 삭제하면 미확정 상태로 돌아간다

**컨트롤러**: `BookingGroupControllerTest` — 그룹결제는 모든 role이 허용된다 / 그룹결제시 예약을
안 고르면 400

### `GET /booking-groups/{id}/payments`

**서비스**: `BookingServiceTest.ListGroupPayments`
- 그룹 결제 내역을 반환한다 / 그룹이 없으면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingGroupControllerTest` — 그룹결제내역조회는 모든 role이 허용된다

### `PATCH /booking-groups/{id}`

**서비스**: `BookingServiceTest.UpdateGroupNote`
- 메모를 수정한다
- 그룹이 없으면·다른 매장 소속이면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingGroupControllerTest` — 메모수정은 모든 role이 허용된다

### `POST /booking-groups/{id}/refund`

**서비스**: `BookingServiceTest.RefundBookingGroup`
- 그룹 전체를 환불한다
- 그룹이 없으면 BOOKING_NOT_FOUND
- 이미 환불된 예약이 있으면 BOOKING_ALREADY_REFUNDED
- 결제 확인 전 예약이 있으면 BOOKING_NOT_REFUNDABLE
- 환불 금액이 받은 금액을 넘으면 BOOKING_REFUND_EXCEEDS_PAID

**컨트롤러**: `BookingGroupControllerTest` — 그룹환불은 STAFF를 거부한다 / OWNER/MANAGER를
허용한다

### `GET /booking-groups/{id}/refunds`

**서비스**: `BookingServiceTest.ListGroupRefunds`
- 그룹 환불 내역을 반환한다 / 그룹이 없으면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingGroupControllerTest` — 그룹환불내역조회는 모든 role이 허용된다

### `POST /booking-groups/{id}/photos`

**서비스**: `BookingPhotoServiceTest.UploadPhoto` (`domain/booking/service/BookingPhotoServiceTest.java`)
- 사진을 업로드한다
- 잘못된 파일 형식이면·잘못된 type 값이면 INVALID_INPUT
- 그룹이 없으면·다른 매장 소속이면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingGroupControllerTest` — 사진업로드는 모든 role이 허용된다(멀티파트)

### `DELETE /booking-groups/{id}/photos/{id}`

**서비스**: `BookingPhotoServiceTest.DeletePhoto`
- 사진을 삭제한다
- 사진이 없으면 PHOTO_NOT_FOUND
- 그룹이 없으면 BOOKING_NOT_FOUND

**컨트롤러**: `BookingGroupControllerTest` — 사진삭제는 모든 role이 허용된다

---

## 7. Consultation

### `POST /consultations`

**서비스**: `ConsultationServiceTest.CreateConsultation` (`domain/consultation/service/ConsultationServiceTest.java`)
- 상담을 생성한다
- 종료시간이 시작시간보다 빠르면 INVALID_INPUT
- 매장이 없으면 SHOP_NOT_FOUND
- 고객이 없으면·다른 매장 소속이면 CUSTOMER_NOT_FOUND
- 상담자가 다른 매장 소속이면 STAFF_NOT_FOUND
- 담당자가 같은 시간에 다른 상담이 있으면 CONSULTATION_TIME_CONFLICT
- 담당자가 같은 시간에 예약이 있으면 교차검사로 CONSULTATION_TIME_CONFLICT *(상담↔예약 교차
  겹침검사 4분기 중 담당자·상담 축)*
- 고객이 같은 시간에 다른 상담이 있으면 CONSULTATION_TIME_CONFLICT
- 고객이 같은 시간에 예약이 있으면 교차검사로 CONSULTATION_TIME_CONFLICT *(교차검사 4분기 중
  고객·예약 축)*

**컨트롤러**: `ConsultationControllerTest` (`domain/consultation/controller/ConsultationControllerTest.java`)
- 생성은 모든 role이 허용된다 / 생성시 고객을 안 고르면 400

### `GET /consultations`

**서비스**: `ConsultationServiceTest.ListConsultations`
- 기간 내 상담 목록을 반환한다

**컨트롤러**: `ConsultationControllerTest` — 목록조회는 모든 role이 허용된다

### `PATCH /consultations/{id}`

**서비스**: `ConsultationServiceTest.UpdateConsultation`
- 상담을 수정한다
- 종료시간이 시작시간보다 빠르면 INVALID_INPUT
- 상담이 없으면·다른 매장 소속이면 CONSULTATION_NOT_FOUND

**컨트롤러**: `ConsultationControllerTest` — 수정은 모든 role이 허용된다 / 수정시 상태가 없으면 400

### `DELETE /consultations/{id}`

**서비스**: `ConsultationServiceTest.DeleteConsultation`
- 상담을 삭제한다
- 상담에서 나온 예약이 있으면 CONSULTATION_HAS_BOOKINGS
- 상담이 없으면·다른 매장 소속이면 CONSULTATION_NOT_FOUND

**컨트롤러**: `ConsultationControllerTest` — 삭제는 모든 role이 허용된다

---

## 9. Membership

### `POST`/`GET`/`PATCH /membership-plans`, `DELETE /membership-plans/{id}`

**서비스**: `MembershipPlanServiceTest` (`domain/membership/service/MembershipPlanServiceTest.java`)
- `CreatePlan`: 금액형/횟수형 회원권을 정상 생성한다 / 매장이 없으면 SHOP_NOT_FOUND / 횟수형인데
  서비스를 안 고르면·금액형인데 서비스를 같이 고르면 INVALID_INPUT / 횟수형 서비스가 다른 매장
  소속이면 SERVICE_NOT_FOUND / 금액형인데 충전금액이 없으면·충전횟수를 같이 입력하면
  INVALID_INPUT / 횟수형인데 충전횟수가 없으면·충전금액을 같이 입력하면 INVALID_INPUT *(금액형/
  횟수형 2갈래 입력 검증의 모든 교차 조합)*
- `ListPlans`: 삭제되지 않은 매장 상품 목록을 반환한다
- `UpdatePlan`: 정상 수정하면 변경된 값으로 응답한다 / 상품이 없으면·다른 매장 소속이면·이미
  삭제된 상품이면 MEMBERSHIP_PLAN_NOT_FOUND
- `DeletePlan`: 활성 상태면 삭제를 거부한다 / 비활성 상태면 소프트 삭제된다 / 다른 매장 소속이면
  MEMBERSHIP_PLAN_NOT_FOUND로 가린다

**컨트롤러**: `MembershipPlanControllerTest` (`domain/membership/controller/MembershipPlanControllerTest.java`)
- 생성은 OWNER/MANAGER만 허용한다 / STAFF를 거부한다 / 생성시 이름이 비어있으면 400
- 목록조회는 모든 role이 허용된다
- 수정은 STAFF를 거부한다 / OWNER/MANAGER를 허용한다
- 삭제는 STAFF를 거부한다 / OWNER/MANAGER를 허용한다

### `GET /memberships`, `PATCH /memberships/{id}`

**서비스**: `CustomerMembershipServiceTest.ListAllForShop` / `Adjust`
- `ListAllForShop`: 매장 전체 회원권을 구매일 최신순으로 반환한다
- `Adjust`: 유효기간과 잔여값을 같이 조정하면 장부에 남는다 / remainingValue가 null이면 잔여값은
  그대로 두고 장부에 안 남긴다 / 조정값이 기존과 같으면 델타가 0이라 장부에 안 남긴다 *("잔여값이
  실제로 바뀔 때만 장부에 남긴다"는 조건 분기가 핵심* / 회원권이 없으면·다른 매장 소속이면
  CUSTOMER_MEMBERSHIP_NOT_FOUND

**컨트롤러**: `CustomerMembershipControllerTest` (`domain/membership/controller/CustomerMembershipControllerTest.java`)
- 매장 전체 조회는 모든 role이 허용된다
- 조정은 STAFF를 거부한다 / OWNER/MANAGER를 허용한다

---

## 10. Subscription

### `POST`/`GET`/`PATCH /subscription-plans`, `DELETE /subscription-plans/{id}`

**서비스**: `SubscriptionPlanServiceTest` (`domain/subscription/service/SubscriptionPlanServiceTest.java`)
- `CreatePlan`: 금액형/횟수형 항목을 포함해 정상 생성한다 / 금액형 항목에 서비스를 지정하면·
  이름이 없으면·주기당 금액이 없으면·주기당 횟수를 넣으면 INVALID_INPUT / 이월 허용인데 한도가
  없으면·이월 비허용인데 한도를 넣으면 INVALID_INPUT / 횟수형 항목에 서비스가 없으면·이름을
  넣으면·주기당 금액을 넣으면·이월을 설정하면 INVALID_INPUT *(회원권보다 한 축(이월) 더 복잡한
  입력 검증의 모든 교차 조합)* / 횟수형 서비스가 다른 매장 소속이면 SERVICE_NOT_FOUND / 매장이
  없으면 SHOP_NOT_FOUND
- `ListPlans`: 삭제되지 않은 매장 상품을 항목과 함께 반환한다
- `UpdatePlan`: 정상 수정하면 기존 항목을 지우고 새로 만든다 / 상품이 없으면·다른 매장 소속이면·
  이미 삭제된 상품이면 SUBSCRIPTION_PLAN_NOT_FOUND
- `DeletePlan`: 활성 상태면 삭제를 거부한다 / 비활성 상태면 소프트 삭제된다 / 다른 매장 소속이면
  SUBSCRIPTION_PLAN_NOT_FOUND로 가린다

**컨트롤러**: `SubscriptionPlanControllerTest` (`domain/subscription/controller/SubscriptionPlanControllerTest.java`)
- 생성은 OWNER/MANAGER만 허용한다 / STAFF를 거부한다 / 생성시 항목이 비어있으면 400
- 목록조회는 모든 role이 허용된다
- 수정은 STAFF를 거부한다 / OWNER/MANAGER를 허용한다
- 삭제는 STAFF를 거부한다 / OWNER/MANAGER를 허용한다

### `GET /subscriptions`, `PATCH /subscriptions/{id}`, `PATCH /subscriptions/items/{id}`

**서비스**: `CustomerSubscriptionServiceTest.ListAllForShop` / `UpdateExpiry` / `AdjustItemRemaining`
- `ListAllForShop`: 매장 전체 구독을 항목 단위로 평탄화해서 반환한다
- `UpdateExpiry`: 유효기간을 정상 조정한다 / 구독이 없으면·다른 매장 소속이면
  CUSTOMER_SUBSCRIPTION_NOT_FOUND
- `AdjustItemRemaining`: 남은 값을 직접 조정하면 장부에 남는다 / 조정값이 기존과 같으면 델타가
  0이라 장부에 안 남긴다 / 항목이 없으면·다른 매장 소속 항목이면
  CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND

**컨트롤러**: `CustomerSubscriptionControllerTest` (`domain/subscription/controller/CustomerSubscriptionControllerTest.java`)
- 매장 전체 조회는 모든 role이 허용된다
- 유효기간 조정은 STAFF를 거부한다 / OWNER/MANAGER를 허용한다 / 유효기간이 비어있으면 400
- 항목 조정은 STAFF를 거부한다 / OWNER/MANAGER를 허용한다

---

## 아직 테스트가 없는 엔드포인트 (16개)

`auth/signup`·`auth/check-email`·`auth/logout`, `users/me` 전체(6개), `shop/settings` 전체(5개),
`dashboard` 2개. 전부 단순 CRUD/조회 위주라 상대적으로 리스크가 낮다고 판단해 범위 밖으로
남겨뒀습니다(2026-10-20 판단, `docs/api-spec.md` 12장 참고).
