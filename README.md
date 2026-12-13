# Vela — 미용실/뷰티샵 예약·결제 SaaS 백엔드

1인 미용실부터 체인형 뷰티샵까지 쓸 수 있는 예약·결제·고객관리 SaaS의 백엔드입니다. Go + AWS
Cognito로 먼저 운영하던 서비스를 Spring Boot로 전면 재작성하고 있으며, 실제 매장에서 돌아가는
운영 서비스([velabook.co.kr](https://www.velabook.co.kr))입니다.

화면 스크린샷은 [프론트엔드 README](https://github.com/OliveLover/vela-frontend#스크린샷)를 참고해주세요.

## Tech Stack

- **Java 25**, **Spring Boot 4.1**, Spring Web MVC, Spring Security
- **Spring Data JPA** + **PostgreSQL** (Neon), **Flyway** 마이그레이션 (V1~V11)
- **JWT**(jjwt) 기반 인증, **TOTP**(구글 OTP 앱) 기반 관리자 2단계 인증
- **AWS S3** (사진 업로드), **AWS SES** (이메일 인증/비밀번호 재설정)
- **JUnit 5 + Mockito**, Gradle

## 아키텍처

도메인 단위로 패키지를 나눈 구조이며(`domain/auth`, `domain/booking`, `domain/billing`,
`domain/consultation`, `domain/membership`, `domain/subscription`, `domain/plan`, `domain/admin`
등 15개 도메인), 멀티테넌시(매장 단위 데이터 격리)를 **3단 방어**로 강제합니다.

1. `SecurityFilterChain` — JWT 검증, 인증 안 된 요청 차단
2. `@PreAuthorize` — role(OWNER/MANAGER/STAFF/SUPER_ADMIN) 기반 권한 검사 (107곳)
3. 서비스 레이어 — JWT의 `shopId`와 리소스의 소유 매장이 일치하는지 명시적으로 재확인
   (다른 매장 리소스는 전부 "없는 것"으로 가려서 404로 응답 — 403이 아니라 404인 이유는
   리소스 존재 여부 자체를 노출하지 않기 위함)

예약 도메인은 "단건 예약 = 그룹 1개"로 모델을 통일해서, 서비스 1개짜리 예약과 여러 서비스를
묶은 그룹 예약이 같은 결제/환불 로직을 공유합니다. SUPER_ADMIN 전용 관리자 패널은 매장
가입자와 완전히 분리된 인증 체계(비밀번호 + TOTP)로 동작합니다.

## 테스트

테스트는 운영 코드를 먼저 읽고 분기(성공 경로·소유권 가드·에러 코드·role 권한)를 역으로 뽑아
짜는 화이트박스 방식입니다. 테스트 클래스 41개, `@Test` 메서드 514개.

각 엔드포인트에는 `AUTH-03`처럼 짧은 코드를 붙여서 세 문서를 서로 연결합니다.

- [`docs/api-spec.md`](docs/api-spec.md) — 엔드포인트별 요청/응답 스펙
- [`docs/sequence.md`](docs/sequence.md) — 주요 플로우의 mermaid 시퀀스 다이어그램
- [`docs/test-scenarios.md`](docs/test-scenarios.md) — 시나리오별 실제 테스트 코드 매핑

`docs/test-scenarios.md`는 "AI가 작성한 테스트를 내가 직접 코드까지 읽고 확인했는지"를 체크박스로
추적합니다 — 작성됐다고 바로 신뢰하지 않고, 검증 책임을 분리해서 진행 상황을 남기는 방식입니다.

## 알려진 한계 / 앞으로 고칠 것

- **예약 동시성**: `BookingService`가 겹침 여부를 조회한 뒤 저장하는 구조라, 같은 시간대에
  동시 요청 두 개가 들어오면 둘 다 겹침 검사를 통과할 수 있는 레이스 컨디션이 있습니다.
  비관적 락 또는 PostgreSQL `EXCLUDE` 제약으로 막는 방향을 검토 중입니다.
- `BookingService`가 예약 생성/수정/그룹/수납 로직을 한 클래스에서 전부 처리하고 있어
  (1,400줄+) 수납 관련 로직을 별도 서비스로 분리할 필요가 있습니다.

## 로컬 실행

```bash
# JWT_SECRET 환경변수만 있으면 나머지(DB 연결 등)는 application-dev.yaml 기본값으로 동작합니다.
export JWT_SECRET=아무-임의-문자열
./gradlew bootRun
```

```bash
./gradlew test
```
