# FINDINGS — 테스트 보강, 버그 수정 기록

작성일: 2026-11-11 (최초 작업 브랜치 `test/coverage-and-ci`) · 최종 갱신: 2026-12-01 (main `323d061`)

## 현재 상태 (2026-12-02)

- 테스트: 351 tests / skipped 0 / failures 0 / errors 0 (`./gradlew clean build`). 라인 커버리지는 5절 4 참고.
- CI: `build`(H2 테스트) + `postgres-smoke`(PostgreSQL 16에서 기동·마이그레이션·동시 예약 확인) 모두 통과.
- 코드로 고칠 항목은 남아 있지 않다. 1~5절은 작업 당시 기록이며, 각 항목의 처리 상태는 해당 절에 표시했다.

관련 PR (모두 main에 머지):

| PR | 브랜치 | 내용 |
|---|---|---|
| #1 | `test/coverage-and-ci` | 테스트 보강(61→298), CI 추가, Location·Resource 조직 격리 수정 |
| #2 | `fix/findings-bugs` | 3절 버그 9건 수정 |
| #3, #4 | `docs/findings-section4`, `fix/findings-section4` | 4절 정리 및 수정 |
| #5, #6 | `docs/findings-section5`, `fix/findings-section5` | 5절 정리 및 수정 |
| #7 | `fix/availability-validation` | 5절 "새로 본 것" 수정(가용성 규칙 요일·중복·시간 범위) |
| #8 | `fix/findings-remaining` | 남은 경쟁 조건, PostgreSQL 스모크 CI, `flyway-database-postgresql` |
| #9, #10 | `docs/findings-refresh`, `docs/findings-401-clients` | 현재 상태 절 추가, 401 클라이언트 확인 결과 기록 |
| #11 | `fix/manager-role-grant` | MANAGER 역할 부여를 OWNER만 가능하게(3절 #4) |
| (이 변경) | `fix/suspended-user-access` | 정지·비활성 사용자를 다음 요청부터 차단(3절 #2) |

남은 것 (코드 수정이 아닌 결정·작업):

| 구분 | 항목 | 비고 |
|---|---|---|
| 의도된 영향 | 배포 전 발급 토큰 무효 → 1회 재로그인 (3절 #1) | 바꾸지 않는 것이 맞음 |
| 사용자 작업 | pstack 플레이북 (5절 #1) | 사용자가 `/pstack:poteto-mode`를 직접 입력해야 함 |
| 배포 체크 | `JWT_SECRET` 환경 변수 필수 | 없으면 기동 실패 |
| 배포 체크 | 401 응답이 `ApiErrorResponse` 형식으로 바뀜 | 로컬 확인 결과 영향받는 클라이언트 없음(4절 참고). 외부 배포 클라이언트가 있다면 그쪽만 확인 |
| 배포 체크 | V3 유니크 제약 `(resource_id, day_of_week)` | 운영 DB에 같은 자원·요일 규칙이 중복돼 있으면 먼저 정리 |

## 0. 먼저 알아둘 것

- 요청은 `/pstack:poteto-mode` 플레이북으로 진행하는 것이었으나, 이 스킬은 `disable-model-invocation`으로 **모델이 직접 호출할 수 없게 막혀 있다**(사용자가 직접 입력해야 함). 제한을 우회하지 않았고, pstack 없이 일반 방식으로 같은 목표를 수행했다.
- 코드에 `@RequireRole`은 존재하지 않는다(CLAUDE.md에만 언급). 역할 검사는 `OrganizationService.addMember` 한 곳에 인라인으로만 있다.

## 1. 테스트 수

`slotops-api`에서 `./gradlew clean test` 기준.

| | tests | skipped | failures | errors |
|---|---|---|---|---|
| 기준선 (main `14cbd4a`) | 61 | 0 | 0 | 0 |
| 최초 작업 종료 (PR #1) | 298 | 11 | 0 | 0 |
| 3절 수정 후 (PR #2) | 309 | 0 | 0 | 0 |
| 5절 수정 후 (PR #6) | 330 | 0 | 0 | 0 |
| PR #8 머지 후 (main `323d061`) | 337 | 0 | 0 | 0 |
| 3절 #4 수정 후 (PR #11) | 339 | 0 | 0 | 0 |
| 현재 (3절 #2 수정 후) | 351 | 0 | 0 | 0 |

- 최초 작업에서 실행되어 통과하는 테스트: 61 → 287.
- 당시 skipped 11개는 전부 아래 3절의 버그 재현 테스트(`@Disabled` + 사유)였다. `@Disabled`를 일시 제거해 11개 모두 실제로 실패함을 확인한 뒤 되돌렸다. 이후 PR #2에서 버그를 고치며 모두 활성화했다.
- 최초 작업에서는 기존 테스트 파일을 수정하지 않았다.

## 2. 추가한 테스트 (최초 작업, PR #1)

| 파일 | 수 | 검증 내용 |
|---|---|---|
| `global/security/JwtTokenProviderTest` | 6 | 토큰 생성/파싱, 만료·위조·다른 키·쓰레기 값 거부 |
| `auth/api/AuthControllerTest` | 17 (3 disabled) | 회원가입(해시 저장, 중복, 검증), 로그인(토큰으로 보호 API 호출, 이메일 존재 여부 비노출), 리프레시 |
| `global/security/JwtAuthenticationFilterTest` | 9 | 실제 필터 체인: 토큰 없음/형식 오류/만료/다른 키 → 401, 유효 토큰의 userId 전달, 공개 엔드포인트 허용 |
| `global/security/CrossOrgAccessTest` | 92 | 실제 JWT + `OrgAccessAspect`로 조직 격리 검증. 조직 범위 엔드포인트 33개 × (타 조직 멤버 403 / 미인증 401) + 자기 조직 경로로 타 조직 하위 ID 접근 차단. 매 요청 후 상대 조직 데이터 불변 확인 |
| `organization/api/OrganizationControllerTest` | 27 (2 disabled) | 생성 시 OWNER 부여, slug 검증·중복, 조회 권한, 멤버 추가 역할 규칙(OWNER/MANAGER 가능, STAFF·비멤버 불가) |
| `location/api/LocationControllerTest` | 17 (3 disabled) | CRUD, 부분 수정, 검증, 타 조직 지점 차단 |
| `resource/api/ResourceControllerTest` | 29 (3 disabled) | CRUD, 필드별 검증, 이미지 순서·삭제, 지점/조직 범위 |
| `reservation/api/PublicReservationRulesTest` | 21 | 영업시간, 리드타임, 당일 마감, 블랙아웃, 버퍼, 취소 후 슬롯 해제, 가격, 고객 재사용, 알림 채널(EMAIL/SMS) |
| `reservation/application/ReservationPolicyValidatorTest` | 9 | 인원·시간 범위·슬롯 단위·정원 규칙 |
| `reservation/application/ReservationCodeGeneratorTest` | 2 | 코드 형식, 무작위성 |
| `payment/domain/PaymentTest` | 8 | 결제 상태 전이와 금액, 환불 반올림 |

테스트 픽스처: `src/test/resources/sql/two-orgs.sql`(조직 2개 전체 시드) 추가.

## 3. 발견한 버그

### 고친 것 (별도 커밋 `1708f85`)

**Location·Resource 엔드포인트에 조직 멤버십 검사가 없었다.** `LocationController`, `ResourceController`에 `@RequireOrgAccess`가 빠져 있어, 로그인한 사용자라면 누구든 다른 조직의 지점·자원을 조회·수정·삭제할 수 있었다(10개 엔드포인트). `CrossOrgAccessTest`로 재현 후 수정.

- 두 컨트롤러에 `@RequireOrgAccess` 추가.
- 두 컨트롤러는 경로 변수명이 `orgId`가 아니라 `organizationId`라서, `OrgAccessAspect`가 둘 다 읽도록 변경.
- **확인 필요**: 프로덕션 동작이 바뀌는 수정이다(비멤버 200 → 403). 의도와 맞는지 리뷰해 달라.

### 기록했던 버그 9건 — 수정 완료 (브랜치 `fix/findings-bugs`, 2026-11-27)

번호는 원래 `@Disabled` 사유의 번호와 같다. `@Disabled`는 모두 제거됐고, `./gradlew clean test` 기준 309 tests / skipped 0 / failures 0 / errors 0.

| # | 내용 | 수정 | 커밋 |
|---|---|---|---|
| 1 | 액세스 토큰을 리프레시 토큰으로(반대도) 쓸 수 있었다 | 토큰에 `typ`(access/refresh) 클레임 추가. JWT 필터는 access만, `/auth/refresh`는 refresh만 통과 | `ed4bcd7` |
| 2 | 정지·비활성 사용자도 로그인·리프레시됐다 | 로그인(비밀번호 확인 후)·리프레시에서 ACTIVE 아니면 403 `ACCOUNT_NOT_ACTIVE`. JWT 필터는 DB 조회 안 함 | `56ddb91` |
| 3 | 이메일 없는 회원가입이 500 | `SignupRequest`/`LoginRequest.email`에 `@NotBlank` | `6dd1257` |
| 4 | MANAGER가 OWNER 역할을 부여할 수 있었다 | OWNER 부여는 호출자가 OWNER일 때만(아니면 403) | `33d6c76` |
| 5 | 존재하지 않는 사용자를 멤버로 추가 | 대상 사용자 존재 확인, 없으면 404 `USER_NOT_FOUND` | `6a6f821` |
| 6 | 존재하지 않는 타임존이 저장됐다 | 정규식 대신 `@ValidZoneId`(`ZoneId.of`) 검증. `Etc/GMT+9` 같은 유효 ID도 이제 허용 | `97d301a` |
| 7 | PUT 요청에 검증이 없었다 | `UpdateLocationRequest`/`UpdateResourceRequest`에 제약 + 컨트롤러 `@Valid`. null은 "변경 안 함" 유지 | `a1bb6f7` |
| 8 | 하위 데이터가 있는 지점·자원 삭제가 500 | 삭제 전 확인 후 409 `LOCATION_IN_USE`/`RESOURCE_IN_USE`(지점: 자원 존재 / 자원: 예약·운영 규칙·블랙아웃 존재) | `f4961c7` |
| 9 | 최소 예약 시간 > 최대 예약 시간인 자원이 생성됐다 | `CreateResourceRequest`에 클래스 수준 검증, 오류는 `maxBookingMinutes` 필드로 보고 | `c30b6ce` |

수정하며 남은 것(판단 필요):

- **#1 배포 영향**(의도된 영향, 그대로 둠): 배포 전에 발급된 토큰에는 `typ`가 없어 전부 무효가 된다. 사용자는 한 번 다시 로그인해야 한다. 옛 토큰을 받아 주면 #1 버그가 되살아나므로 고치지 않는다.
- **#2 한계**: 해결(`9d740a8`, 2026-12-02). 정지 시점에 이미 발급된 액세스 토큰이 만료(1시간)까지 유효해, 정지된 사용자가 예약 승인·취소, 지점·자원 수정 같은 운영 작업을 계속할 수 있었다. 조직 멤버십 확인(`OrgAccessGuard`, `OrganizationService`)이 사용자 계정을 조인해 ACTIVE만 통과시킨다. 이미 요청마다 하던 멤버십 조회에 조건만 붙인 것이라 추가 조회가 없고, JWT 필터는 여전히 DB를 보지 않는다. 멤버십 행이 없는 조직 생성·내 조직 목록은 계정 상태를 직접 확인해 403 `ACCOUNT_NOT_ACTIVE`. 다시 ACTIVE가 되면 같은 토큰으로 바로 접근된다. 한계: 토큰 단위 폐기(기기별 로그아웃, 비밀번호 변경 시 전체 무효화)는 여전히 없다. 필요해지면 토큰 버전(`tokenVersion`)이나 `jti` 블랙리스트가 필요하다.
- **#8 경쟁 조건**: 해결. 자원 삭제는 `7fc2aca`, 나머지는 `820ae17`. 운영 규칙·블랙아웃 추가/수정은 자원 행 락을, 자원 생성과 지점 삭제는 지점 행 락을 먼저 잡는다. 따라서 확인 후 삭제 사이에 하위 데이터가 끼어들 수 없다.
- **#4 범위**: 해결(`4c79ad2`, 2026-12-02 정책 결정). OWNER·MANAGER 역할은 OWNER만 부여할 수 있고, MANAGER는 STAFF만 추가할 수 있다. 그 외는 403 `FORBIDDEN`. 기존에 MANAGER가 추가한 MANAGER 멤버는 그대로 남는다.
- 이 절의 수정 자체에는 운영 스키마 변경이 없었다. 이후 V2(4절 3), V3(5절)가 추가됐다.

## 4. 사람이 확인할 항목

2026-11-30 기준 상태. 3~7은 브랜치 `fix/findings-section4`에서 수정.

| # | 항목 | 상태 | 현황 |
|---|---|---|---|
| 1 | 3절 수정 커밋 `1708f85`(Location·Resource `@RequireOrgAccess`)이 의도한 동작인지 | 완료 | PR #1 머지로 main에 반영됨(비멤버 200 → 403) |
| 2 | #1, #2, #4 보안 버그 우선 처리 | 완료 | PR #2에서 수정. 3절 참고 |
| 3 | 테스트 스키마 ≠ 운영 스키마 | 완료 (`6e9eb83`) | `MigrationSchemaTest` 추가: H2에서 Flyway 마이그레이션을 실행하고 운영과 같은 `ddl-auto=validate`로 엔티티를 검증. **실제 불일치 발견**: `organization_members`에 `created_at`/`updated_at`이 없어 V1만 적용된 PostgreSQL에서는 앱이 기동하지 못했을 것. `V2__align_schema_with_entities.sql`로 추가 |
| 4 | CLAUDE.md의 `integrationTest`, `spotlessCheck`가 없음 | 완료 (`3a6ba4a`) | 플러그인을 추가하지 않고 CLAUDE.md·AGENTS.md를 실제 빌드에 맞춤 |
| 5 | JWT 시크릿 평문 기본값 | 완료 (`723a12c`) | `jwt.secret: ${JWT_SECRET}`(기본값 없음). 없으면 기동 실패. README에 로컬 실행법 추가 |
| 6 | 타 조직 자원 접근 시 404 대신 403 | 완료 (`2000e81`) | 조직이 다르면 404 `RESOURCE_NOT_FOUND`. `CrossOrgAccessTest`의 허용값을 403/404 → 404로 강화 |
| 7 | 401 응답 형태가 다른 오류와 다름 | 완료 (`f601de9`) | 401도 `ApiErrorResponse`(`{code: "UNAUTHORIZED", message, fieldErrors: []}`). 미사용 `ErrorResponse` 삭제 |

남은 것 / 주의:

- **3의 한계**: 해결. CI에 `postgres-smoke` 잡 추가(`963de0f`, 스크립트 수정 `1cc4cf2`·`121c3e8`). postgres:16 서비스에 운영 설정 그대로 앱을 띄워 Flyway V1~V3 적용과 엔티티 검증을 확인한다. **이 잡이 운영 기동 실패를 찾았다**: `flyway-core`만 있고 `flyway-database-postgresql`이 없어 "Unsupported Database: PostgreSQL 16"으로 앱이 뜨지 않았다. 의존성을 추가해 해결(`dea2fee`, 버전은 Spring Boot BOM 관리). 단위·통합 테스트 자체는 여전히 H2다(Testcontainers는 도입하지 않음).
- **3의 테스트 설정**: 공용 테스트 URL의 `DATABASE_TO_UPPER=false`를 쓰면 Hibernate가 마이그레이션으로 만든 소문자 테이블을 못 찾는다. 그래서 이 테스트만 그 옵션을 뺀 별도 H2 DB를 쓴다.
- `src/test/resources/db/testdata/V2__seed_base_data.sql`: 쓰이지 않아 삭제(`950fc26`).
- **5·7은 동작 변경**: 운영 배포 시 `JWT_SECRET` 환경 변수가 반드시 있어야 하고, 401 응답 JSON을 파싱하던 클라이언트가 있다면 바꿔야 한다.
- **7의 클라이언트 영향 확인** (2026-12-02): 옛 401 형식(`{status, error, message, path}`)을 파싱하는 클라이언트는 없다.
  - 이 저장소에는 프론트엔드·클라이언트 코드가 없다. 옛 형식을 쓰던 곳은 `JwtAuthenticationFilterTest`뿐이었고 `f601de9`에서 함께 바꿨다.
  - `docs/` API 문서에는 401 응답 본문 정의가 없다.
  - 같은 컴퓨터의 다른 portfolio 프로젝트 중 slotops API를 호출하는 곳은 없다.
  - 이 컴퓨터 밖의 외부 클라이언트는 확인 범위 밖이다.

## 5. 못 한 것

2026-11-30 기준 상태. 2~4는 브랜치 `fix/findings-section5`에서 처리. 테스트 310 → 330개.

| # | 항목 | 상태 | 현황 |
|---|---|---|---|
| 1 | pstack 플레이북 사용 | 해결 불가(모델 쪽) | `poteto-mode`는 모델이 호출할 수 없게 막혀 있다. 쓰려면 사용자가 직접 `/pstack:poteto-mode`를 입력해야 한다 |
| 2 | 일부 서비스 테스트가 얕음 | 완료 (`e8d026d`) | 가용성 규칙 수정·삭제와 블랙아웃 조회·삭제의 정상 경로 및 다른 자원 ID 접근 404, 스태프 메모(길이 제한, 타 조직 예약 404, 빈 목록), 부가 상품(조직 격리·이름순, 무료 허용, 검증), 대시보드(범위 없음, 빈 범위, 잘못된 범위 400, 타 조직 제외) 테스트 19개 추가 |
| 3 | 동시 예약 경쟁 조건 | 완료 (`7fc2aca`) | `ConcurrentReservationTest`(같은 슬롯 8건 동시 요청)로 재현: 수정 전 3회 모두 8건 전부 예약됨. 예약 생성이 자원 행에 `PESSIMISTIC_WRITE` 락을 먼저 잡도록 수정 → 1건만 201, 나머지 409. 자원 삭제도 같은 락을 잡아 3절 #8의 "확인 후 삭제" 경쟁도 막음 |
| 4 | 커버리지 수치(JaCoCo) | 완료 (`da16967`) | Gradle 내장 `jacoco` 플러그인. `test` 후 `build/reports/jacoco/test/html/index.html` 생성. 현재 라인 95.5%, 분기 83.0%. 최소 기준(임계값)은 넣지 않았다 |

남은 것 / 새로 본 것:

- **3의 검증 환경**: 해결. `postgres-smoke` 잡이 실제 PostgreSQL에서 같은 슬롯 동시 예약 8건을 보내 201 1건, 409 7건, 저장 1건을 확인한다. 락은 자원 단위라 같은 자원의 예약 생성은 직렬화된다(트래픽이 큰 자원이면 대기 발생).
- **가용성 규칙 수정 시 `dayOfWeek`가 무시되던 문제**: 수정(`815ccd3`). 수정 요청의 `dayOfWeek`를 반영한다. 조사 중 더 큰 문제를 발견했다: 예약 검증은 자원·요일당 규칙이 하나라고 가정하는데 이를 막는 장치가 없었다. 생성·수정 시 같은 요일 규칙이 있으면 409 `RULE_ALREADY_EXISTS`, `V3__unique_availability_rule_per_day.sql`로 `(resource_id, day_of_week)` 유니크 제약 추가. 운영 DB에 이미 중복이 있으면 V3가 실패하므로 먼저 정리해야 한다.
- **시작 < 종료 검증이 없던 문제**: 수정(`815ccd3`). 가용성 규칙과 블랙아웃 모두 종료가 시작보다 늦지 않으면 400 `INVALID_TIME_RANGE`. 자정을 넘는 영업시간(예: 22:00–02:00)은 기존 예약 검증도 지원하지 않으므로 허용하지 않는다.
- 같은 요일 규칙 동시 생성 시 500: 해결(`820ae17`). 규칙 생성·수정이 자원 행 락을 잡아 중복 검사가 직렬화된다. `ConcurrentAvailabilityRuleTest`로 재현(수정 전 유니크 제약 위반) 후 수정 → 201 1건, 409 7건.
