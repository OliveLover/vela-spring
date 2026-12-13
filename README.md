# Vela — 미용실/뷰티샵 예약·결제 SaaS 백엔드

![기간](https://img.shields.io/badge/개발기간-2026.09~진행중-blue)
![인원](https://img.shields.io/badge/개발인원-1인-green)
![상태](https://img.shields.io/badge/상태-테스트%20운영중-orange)

1인 미용실부터 체인형 뷰티샵까지 쓸 수 있는 예약·결제·고객관리 SaaS의 백엔드입니다. Go + AWS
Cognito로 먼저 운영하던 서비스를 Spring Boot로 전면 재작성하고 있으며, 실제 매장에서 돌아가는
운영 서비스([velabook.co.kr](https://www.velabook.co.kr))입니다.

화면 스크린샷은 [프론트엔드 README](https://github.com/OliveLover/vela-frontend#스크린샷)를 참고해주세요.

## Tech Stack

- **Java 25**, **Spring Boot 4.1**, Spring Web MVC, Spring Security
- **Spring Data JPA** + **PostgreSQL** (Neon), **Flyway** 마이그레이션 (V1~V11)
- **JWT**(jjwt) 기반 인증, **TOTP**(구글 OTP 앱) 기반 관리자 2단계 인증
- **AWS**: S3(이미지 업로드), SES(이메일 인증/비밀번호 재설정), Lightsail(배포 서버),
  CloudFront(API 앞단, origin 검증으로 직접 접근 차단)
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
현재 571개 시나리오 중 428개(약 75%)를 직접 검증 완료했습니다.

## AI 활용 방식

이 프로젝트는 Claude Code와 함께 개발하되, **설계 결정과 검증 책임은 본인이 진다**는 원칙으로
진행했습니다.

- **테스트**: AI가 운영 코드를 먼저 읽고 분기를 뽑아 테스트 초안을 작성 → 본인이 코드까지 직접
  읽고 "맞다"고 확인한 것만 `test-scenarios.md`에 체크 표시(위 테스트 섹션 참고). 작성 여부와
  검증 여부를 분리해서 추적합니다.
- **버그 수정**: 동시성 레이스 컨디션처럼 재현이 까다로운 문제는 "재현 테스트 작성 → 실패 확인
  (red) → 수정 → 통과 확인(green)" 순서를 지켜서, AI가 짠 수정이 실제로 문제를 고쳤는지
  직접 증명하는 방식으로 검증했습니다.
- **문서 동기화**: 엔드포인트 코드(`AUTH-03` 등)로 API 스펙·시퀀스 다이어그램·테스트 시나리오
  세 문서를 연결하는 체계 자체를 AI와 같이 설계했고, 기능이 추가될 때마다 세 문서를 함께
  갱신합니다.

## 배운 점

- **레이스 컨디션은 "안 터지면 안전한 것"이 아니다**: 동시성 버그를 고친 뒤 재현 테스트를 처음
  짰을 때 통과해버려서 당황했는데, 알고 보니 전혀 관련 없는 기능(매장별 예약번호 발급 UPSERT)이
  부수적으로 레이스를 가리고 있었습니다. 재현이 안 될 땐 "이미 안전해서"가 아니라 "다른 요인이
  가리고 있어서"일 수 있다는 걸 직접 겪었습니다.
- **null의 의미는 필드마다 다를 수 있다**: 같은 "플랜 한도" 개념 안에서도 `maxStaff`의
  null은 무제한, `maxPhotoPerSession`의 null은 0(불가)으로 정반대 의미입니다. 한 쪽 필드의
  null 처리 패턴을 다른 필드에 그대로 복사하면 안 된다는 걸 설계하면서 깨달았습니다.
- **Flyway 마이그레이션은 한 번 적용되면 불변**: 이미 운영 DB에 적용된 마이그레이션 파일을
  고치면 체크섬이 깨져서 배포가 실패합니다. 실수를 발견해도 기존 파일을 고치지 않고 새
  마이그레이션을 추가해서 바로잡아야 합니다.
- **커밋 안 된 작업은 "한 적 없는 작업"과 같다**: 로컬에만 쌓여있던 커밋 5개를 몇 주 뒤에야
  한꺼번에 push한 적이 있습니다. CI가 push 시점에만 돌기 때문에, 그 사이엔 테스트를 통과한
  코드인지조차 확인할 방법이 없었습니다.

## 알려진 한계 / 앞으로 고칠 것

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
