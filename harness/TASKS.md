# TASKS

상태: TODO | IN_PROGRESS | DONE | PARTIAL | BLOCKED | FAILED
지시 · 보고 형식: M§7. T-003 이후 블록은 선행 Task 결과를 보고 Claude가 쓴다 (확인 전 확정 금지).

| ID | 제목 | 담당 | 상태 | 선행 |
|---|---|---|---|---|
| T-000 | 환경 점검 (STEP 0) | Claude | DONE | - |
| T-001 | 하네스 구성 (STEP 1) | Claude | DONE | T-000 |
| T-002 | DB · API 계약 · 게임 규칙 · FLOW 설계 (STEP 2) | Claude | DONE | T-001 |
| T-003 | 백엔드 골격 (STEP 3) | Codex (+ Claude 검증 · 리뷰 수정) | DONE | T-002 |
| T-004 | 공통 엔진: 생성 · 판정 · 대상 회차 (STEP 4) | Codex (+ Claude 검증) | DONE | T-003 |
| T-005 | 수집: 일본 · 미국 + 백필 + 관리자 API + 수집 · 저장 로그(U-04) (STEP 5) | Codex (+ Claude 검증 · 수정) | DONE | T-004 |
| T-006 | 집계 · 보관 · AI 전략 · L1 · 스케줄러 + 판정 · AI 호출 로그(U-04) (STEP 6) | Codex | DONE | T-005 |
| T-007 | Slack 알림 · 채팅 · 나라별 API · Swagger + `NAME_SEEDED` 엔진 · 생성 API 검증(U-05) (STEP 7) | Codex | DONE | T-006 |
| T-008 | 프론트엔드 기능 위주 기본 화면 + 방식 선택(랜덤 · 내 생일 · 내 이름) · 입력칸(U-05) (STEP 8) | Codex | DONE | T-007 |
| T-009 | 통합 검증 · README · FLOW 갱신 · Phase 1 보고 (STEP 9) | Codex 검증 · Claude 보고 | DONE | 전체 |
| T-010 | 화면 디자인 (Hallmark redesign, M§2.1-1) | Claude | DONE | T-008 |

---

## T-001 하네스 구성

- **작업 목표:** M§6 STEP 1. 저장소 구조(A§4-1)와 에이전트 규칙 · 하네스 · 메모리 문서를 만든다.
- **담당:** Claude
- **수정 가능 파일:** 저장소 루트 문서, `docs/` · `harness/` · `memory/`, 하위 프로젝트 `AGENTS.md`, `.gitignore`, `README.md`
- **완료 조건:** `git init` → `main` 첫 커밋 → `dev` 생성 · 이후 작업은 `dev`. `AGENTS.md` §4 스타일 · §5 설정 규칙. `.env.local` · `.env.secret`가 Git에 올라가지 않음 (`git status`로 확인).
- **결과:** DONE. U-01(env · 비밀값 분리) 반영. 템플릿(`*.example`) 파일은 만들지 않음 (사용자 요청).

## T-002 설계 (DB · API 계약 · 게임 규칙 · FLOW)

- **작업 목표:** 구현 전에 데이터 구조 · API · 게임 규칙 · 전체 흐름을 확정한다.
- **담당:** Claude
- **참조:** A§3 · §5 · §6 · §7 · §8 · §11-2, M§6-1
- **수정 가능 파일:** `docs/DATABASE.md` · `docs/API_CONTRACT.md` · `docs/FLOW.md` · `docs/DECISIONS.md`, `harness/data-raw/`, 게임 규칙 yml 초안(`docs/` 안 코드 블록 또는 `harness/data-raw/`, T-003에서 `application.yml`로 옮김)
- **작업 범위:**
  1. `DATABASE.md`: A§5-3 테이블 상세화 (컬럼 타입 · 키 · 인덱스 · 유니크(게임, 추첨일) · 보관) + `ai_status`(A§6-3-1).
  2. `API_CONTRACT.md`: A§11-2 요청 · 응답 JSON, 오류 형식, 관리자 토큰 헤더.
  3. 게임 규칙 yml 초안: ロト6 · ロト7 · Powerball · Mega Millions (규칙 시대 · 등수표 · 추첨 일정 · 구매 링크).
  4. **Mega Ball 현재 범위 · Powerball 규칙 시대를 NY Open Data 실제 데이터로 확인** (원본은 `harness/data-raw/`).
  5. `FLOW.md`: M§6-1 다이어그램 전부 + Mermaid 문법 확인.
- **완료 조건:** 위 4개 문서 작성, 실데이터 확인 결과와 출처 기록, `npx -y @mermaid-js/mermaid-cli -i docs/FLOW.md -o /tmp/flow.md` 오류 없음.
- **사용자 결정:** U-03 — 당첨 번호 보존 예외 없음, 회차별 1~5등 개수만 영구.
- **결과:** DONE. `docs/DATABASE.md`(6개 테이블) · `docs/API_CONTRACT.md`(+ 부록 A 게임 규칙 yml) · `docs/FLOW.md`(그림 10개, mermaid-cli 통과). 미국 규칙 시대 · Mega Ball 1~24를 NY Open Data 실데이터(PB 2,033회 · MM 2,563회)와 공식 페이지로 확인 (`harness/data-raw/T-002_rules_check.md`). 결정 D-03 · D-04 · D-05, 미확인 Q-05.

## T-003 백엔드 골격

- **작업 목표:** 이후 Task가 기능만 얹으면 되도록, 빌드 · 설정 · DB 스키마 · 공통 예외가 동작하는 Spring Boot 프로젝트를 만든다.
- **담당:** Codex (write)
- **참조:** `AGENTS.md` §4 · §5, `lotto-service-backend/AGENTS.md`, `docs/DATABASE.md`, `docs/API_CONTRACT.md` §0 · 부록 A, A§4-2 · §6-3-1(설정 키) · §12, D-01 · D-02 · U-01
- **수정 가능 파일:** `lotto-service-backend/` 전체. **단 `.env.local` · `.env.secret`은 읽기만** (수정 · 출력 · 로그 금지)
- **작업 범위:**
  1. Gradle Wrapper 9.9.3, Spring Boot 4.2.0, Java toolchain 17, 패키지 루트 `com.lotto`(`LottoApplication`). 의존성은 이 Task에 쓰는 것만: web(MVC) · webflux(WebClient용, 서버는 servlet 유지) · data-jpa · validation · flyway(+ MySQL 모듈) · mysql-connector-j · lombok · actuator · test · Testcontainers(MySQL).
  2. yml: `application.yml`(공통) + `application-local.yml` · `-dev.yml` · `-prod.yml` · `-test.yml`. 각 프로필은 `optional:file:.env.{profile}[.properties]`와 `optional:file:.env.secret[.properties]`를 import (U-01). `ddl-auto: validate`, `hibernate.jdbc.time_zone: UTC`. `application-local.yml`은 Git 제외 파일이지만 로컬 실행용으로 만든다.
  3. 바인딩: `common/properties`의 `@ConfigurationProperties` + `PropertiesConfig`(`@ConfigurationPropertiesScan`). 이번엔 **게임 규칙(부록 A 그대로 옮김) · AI(A§6-3-1 키) · API 경로**만. 시작 시 검증: 게임마다 시대 1개 이상, 시대 날짜 오름차순, 현재 시대에 `divisions` 있음, 범위 · 개수 정상 → 틀리면 기동 실패.
  4. 공통 예외: `ErrorCode` · `ErrorResponse` · `GlobalExceptionHandler`(`@ControllerAdvice`), 문구는 `messages.properties` (API_CONTRACT §0 형식).
  5. Flyway `V1__init.sql` = DATABASE.md 6개 테이블 + `ai_status` 1행. 엔티티 6개(`common/entity`)와 Spring Data 리포지토리. 번호 문자열 ↔ 정수 목록 변환은 엔티티 한 곳 (D-05).
  6. WebClient: Boot 자동 구성 `WebClient.Builder`를 쓴다. 공통 타임아웃이 꼭 필요할 때만 `WebClientConfig`를 만든다.
  7. health: actuator `/actuator/health`만 노출.
- **완료 조건:** `./gradlew build` 통과. 테스트: ① Testcontainers MySQL 8.4에서 컨텍스트 기동 (Flyway V1 + validate) ② 게임 규칙 바인딩 · 검증 (정상 1 + 잘못된 설정 1) ③ 예외 핸들러 응답 형식. 로컬 `lotto-mysql`로 `bootRun`(local) → `/actuator/health` UP 확인 후 **8080 종료**.
- **필수 테스트:** `cd lotto-service-backend && GRADLE_USER_HOME="$PWD/.gradle-home" ./gradlew build`, `./gradlew bootRun --args='--spring.profiles.active=local'` + `curl -fsS http://localhost:8080/actuator/health`
- **금지:** 하드코딩(URL · 경로 · 제한값 · 쿼리), 이번 범위 밖 기능(생성 · 수집 · AI 호출 · 채팅 · Swagger), `@Data` · 필드 `@Autowired` · RestTemplate, 루트 · 다른 폴더 수정, 커밋.
- **보고:** M§7 형식.
- **결과:** DONE. Codex 보고는 BLOCKED (샌드박스에서 네트워크 · Docker 소켓 불가 → Gradle 빌드 · Testcontainers · bootRun 미실행). Claude가 같은 명령을 실행해 확인: `./gradlew build` 성공 · 테스트 6개 통과 (Testcontainers `mysql:8.4`에서 Flyway V1 + validate 포함), local bootRun → `/actuator/health` UP, 로컬 `lotto-mysql`에 V1 적용 · `ai_status` 1행, 8080 종료.
- **Claude 직접 수정 (리뷰 지적의 작은 수정, M§2.1):** ① `GlobalExceptionHandler`가 예상 못 한 예외를 로그 없이 삼킴 → `log.error` 추가 ② 주석뿐인 `.env.dev` · `.env.prod` 삭제 (dev · prod 환경이 생기면 만든다) ③ 테스트에 `.env.secret`를 불러오던 `application-test.yml`과 `@ActiveProfiles("test")` 삭제 ④ 백엔드 README의 env 표 중복 → 루트 README 링크. Codex 지적(`draw.extra_numbers` NULL 문구)은 DATABASE.md §0 문구를 고쳐 해결.
- **다음 Task 메모:** 도메인 예외(404 · 409 · 필드별 400 문구)는 API를 만드는 Task에서 `ErrorCode`에 붙인다. `*_at`은 UTC `LocalDateTime`으로 넣는다.

## T-004 공통 엔진: 번호 생성 · 판정 · 대상 회차

- **작업 목표:** DB · API 없이 동작하는 순수 엔진을 만들고 단위 테스트로 검증한다. 저장 · 스케줄 · 컨트롤러는 이후 Task.
- **담당:** Codex (write) → Claude 빌드 재실행 · 리뷰
- **참조:** A§5-1 · §5-2 · §6-1 · §6-2, `docs/API_CONTRACT.md` 부록 A(등수표 의미) · POST picks 규칙, D-04, `AGENTS.md` §4 · §5
- **수정 가능 파일:** `lotto-service-backend/src/main/java/com/lotto/common/service/` · `common/properties/` · `src/main/resources/application.yml`(`lotto.pick` 설정 추가만) · `src/test/java/com/lotto/common/`
- **작업 범위:**
  1. 규칙 조회: (게임, 날짜) → 그 날짜의 규칙 시대, 현재 규칙. 게임 키가 없으면 예외.
  2. 대상 회차: 지금 시각 이후 가장 가까운 추첨일 (게임 timezone · draw-days · draw-time). `Clock` 주입으로 테스트.
  3. `PickEngine` 생성: `RANDOM`(SecureRandom) · `SEEDED`(SHA-256(게임:추첨일:입력:세트번호) → 결정적 난수, JVM이 달라도 같은 결과) · `WEIGHTED`(A§6-2 가중치, 비복원 추첨, 가중치 계산 입력은 과거 회차 목록 + 전략 값). 같은 풀 게임은 본번호만, 별도 풀은 본번호 + 추가 번호를 각자 범위에서. 결과는 오름차순, 중복 없음. 세트 수 1~최대값(설정 `lotto.pick.max-count: 5`).
  4. 판정(`GradeService`의 순수 메서드): (규칙, 사용자 번호, 당첨 번호) → `prizeRank`(0 = 낙첨) · `matchedMain` · `matchedExtra`. 같은 풀은 사용자 본번호 중 보너스와 같은 수, 별도 풀은 추가 번호끼리. 등수표 의미는 부록 A.
- **완료 조건:** `./gradlew build` 통과. 단위 테스트: 4게임 모두 생성 결과의 개수 · 범위 · 중복 없음 · 정렬, 같은 풀은 extra 비어 있음 · 별도 풀은 1개 / SEEDED 같은 입력 = 같은 결과, 세트 번호 다르면 다름 / WEIGHTED 가중치 큰 번호가 더 자주 (고정 시드로 결정적) / 판정 표 테스트: ロト6 1~5등 + 낙첨, ロト7 6등(3+1, 3+2), Powerball 9등(0+1) · 1+0 낙첨 / 대상 회차: 추첨 시각 직전 · 직후, 요일 넘김, 미국 서머타임 전환 주간.
- **필수 테스트:** Codex 샌드박스에서 Gradle이 안 되면 그 사실만 보고 (Claude가 `GRADLE_USER_HOME="$PWD/.gradle-home" ./gradlew build` 실행).
- **금지:** DB 쓰기 · 컨트롤러 · 스케줄러, 게임별 if 분기(규칙 데이터로만 처리), 하드코딩, 범위 밖 파일, 커밋.
- **보고:** M§7 형식.
- **결과:** DONE. Codex 보고 PARTIAL(샌드박스 Gradle 소켓 차단). Claude가 `./gradlew build` 실행 → 전체 35개 통과 (T-004 신규 29개: 규칙 조회 3 · 대상 회차 8(서머타임 포함) · 판정 10 · 생성 8). 클래스: `GameRuleService` · `DrawScheduleService` · `PickEngine`(`random` · `seeded` · `weighted`) · `GradeService.grade` · `Numbers`, 설정 `lotto.pick.max-count`.
- **Claude 직접 수정:** `ClockConfig`를 `common/service` → `common/config`로 이동 (설정 클래스 위치 통일).
- **다음 Task 메모:** 엔진은 잘못된 입력에 메시지 없는 `IllegalArgumentException`을 던진다 → API Task(T-007)에서 400(`INVALID_REQUEST`) · 404(알 수 없는 게임)로 바꿔 응답한다. SEEDED는 세트 번호마다 시드가 달라 세트끼리 같은 조합이 나올 확률이 아주 작게 남는다 (허용).

## T-005 수집: 일본 · 미국 + 백필 + 관리자 API

- **작업 목표:** 4게임의 실제 과거 당첨 번호를 검증해서 DB에 넣고, 같은 수집을 반복해도 중복 · 덮어쓰기가 없게 한다. 관리자가 수집 실행 · 직접 입력 · 상태 조회를 할 수 있게 한다.
- **담당:** Codex (write) → Claude 빌드 · 실제 수집 실행 · 리뷰
- **참조:** A§8-1 · §8-2 · §8-3(실패 정의만) · §5-2, `docs/DATABASE.md` §1 · §5, `docs/API_CONTRACT.md` §0 · §2(관리자 API 3개), `harness/data-raw/T-002_rules_check.md`, `AGENTS.md` §4.1(U-04 로그) · §5, D-04 · D-05
- **원본 샘플 (네트워크 없이 형식 확인용):** `harness/data-raw/chaosworld/*.js` (Shift_JIS, 2026-12-06 받음), `harness/data-raw/T-002_nyopendata_*.json`
- **수정 가능 파일:** `lotto-service-backend/src/` 아래 `common/` · `japan/` · `usa/` 패키지, `application.yml`, `messages.properties`, `src/test/` (+ `src/test/resources/`), `build.gradle`(테스트 의존성 MockWebServer 추가만)
- **작업 범위:**
  1. 설정 `lotto.collector`: 일본 `base-url`(`https://www.ne.jp/asahi/chaosworld/loto6/`) · 게임별 번호 · 날짜 파일 이름 · 인코딩(Shift_JIS) · 최소 요청 간격(하루 1회, A§8-2), 미국 `base-url`(`https://data.ny.gov/resource/`) · 게임별 데이터셋 ID(`d6yy-54nr` · `5xaw-6ayf`) · 쿼리 파라미터(`$limit` · `$order`), 공통 타임아웃. 어떤 수집기가 어떤 게임을 맡는지도 설정으로.
  2. 수집기 (나라 패키지 `collector/`): `ChaosWorldClient` + `ChaosWorldParser`(번호 파일 · 날짜 파일 결합, n번째 날짜 = n회차), `NyOpenDataClient`(Powerball은 `winning_numbers` 마지막 숫자, Mega Millions는 `mega_ball`). 결과는 공통 형식 (게임, 추첨일, 회차 번호?, 본번호, 추가 번호). 전체 파일 · 전체 데이터셋을 받는다 (첫 실행 = 백필).
  3. `CollectService` (common): 받기(트랜잭션 밖) → 검증 → 짧은 트랜잭션으로 저장. 검증: 그 날짜의 규칙 시대로 개수 · 범위 · 중복 · 같은 풀이면 본번호와 추가 번호 겹침 없음, 일본은 회차 연속성(1부터 빠짐 없음), 날짜 중복 없음. **하나라도 실패하면 이번 결과 전체를 버리고 실패**. 이미 있는 회차가 다른 번호로 오면 덮어쓰지 않고 실패 (`last_error`에 기록, Slack은 T-007). 새 회차만 넣는다. 새 회차가 없으면 실패 아님(`NO_NEW`).
  4. `collect_status` 갱신: 성공 → 실패 수 0 · `last_success_at`, 실패 → 실패 수 +1 · `last_failure_at` · `last_error`(비밀값 · URL 쿼리 없이 짧게). 행이 없으면 만든다. 알림 상태 전이는 T-007.
  5. 관리자 API (API_CONTRACT §2): `POST /api/admin/collect` · `POST /api/admin/draws` · `GET /api/admin/collect/status`. 토큰 헤더 검사는 `/api/admin/**` 공통 한 곳, 상수 시간 비교, `ADMIN_TOKEN`이 비어 있으면 모두 401. 도메인 예외(`ErrorCode`를 담은 예외 1개) → 400 · 401 · 404 · 409 응답. T-004 엔진의 `IllegalArgumentException`도 400으로.
  6. 로그 (U-04, AGENTS.md §4.1): `[COLLECT]` 시작 · 원본 받음(건수 · 바이트 · 소요) · 검증 실패(이유) · 저장 결과(새 회차 · 건너뜀 · 최신 회차 · 소요)를 여러 줄 블록으로. 회차별 로그는 `debug` 한 줄.
- **완료 조건:** `./gradlew build` 통과. 테스트: ① 파서 — 잘라낸 실제 샘플(테스트 리소스, 앞 몇 회차만), 칸 수 틀림 · 회차 빠짐 · 범위 밖 → 실패 ② 클라이언트 — MockWebServer로 정상 · HTTP 403 · 타임아웃 ③ `CollectService` 통합(Testcontainers) — 같은 수집 2회 → 행 수 그대로, 기존 회차 번호 다름 → 덮어쓰지 않고 실패 · 실패 수 증가, 검증 실패 → 저장 0건 ④ 관리자 API — 토큰 없음 401, 직접 입력 201 · 같은 값 200 · 다른 값 409 · 범위 밖 400.
- **필수 테스트:** 샌드박스에서 Gradle이 안 되면 한 번만 시도하고 보고만 한다. Claude가 `./gradlew build`와 **실제 수집(로컬 `lotto-mysql`, 4게임) · 2회 실행 중복 확인**을 한다.
- **금지:** 스케줄러 · 판정 연결 · Slack(다음 Task), User-Agent 위장 · 차단 우회, 원본 파일 전체를 테스트 리소스로 복사, 하드코딩, `@Query` 문자열(쿼리는 파생 메서드 또는 `jpa-named-queries.properties`), 커밋.
- **보고:** M§7 형식.
- **결과:** DONE. Codex 보고 PARTIAL(샌드박스 Gradle 차단). Claude 실행: `./gradlew build` 48/48. **실제 수집**(로컬 `lotto-mysql`, `POST /api/admin/collect`): ロト6 2,160회(~2026-12-03) · ロト7 706회(~2026-12-04) · Mega Millions 2,563회(~2026-12-04) · Powerball 2,034회(~2026-12-05). 2차 실행 → 4게임 `NO_NEW`, 행 수 그대로, 날짜 중복 0. 단 일본 2차는 요청 간격으로 원본을 다시 받지 않음 → 일본 재수집 중복 방지는 통합 테스트로 확인. 토큰 없이 401.
- **Claude 직접 수정:** ① 일본 요청 간격 `24h` → `20h` (매일 같은 시각 실행이 몇 ms 일러도 건너뛰는 버그) ② `ChaosWorldClient`의 메모리 간격 검사 삭제 (DB 기준 검사와 중복, 재시작 시 사라짐) ③ 간격으로 건너뛸 때 로그 추가 ④ Jackson 3 deprecated `isTextual` · `asText` → `isString` · `stringValue` ⑤ **시각 9시간 밀림 버그**: `hibernate.jdbc.time_zone: UTC`가 이미 UTC인 `LocalDateTime`을 한 번 더 변환 → 설정 삭제 + 회귀 테스트 추가(수정 전 실패 확인) + 로컬 DB 값 보정 (D-06).
- **Codex 결정 (승인):** MockWebServer가 Boot 4.2.0 BOM에 없어 JDK `HttpServer`로 정상 · 403 · 타임아웃 테스트. IllegalArgumentException은 전역 400.

## T-006 판정 · 집계 · 보관 · AI 전략 · L1 · 스케줄러

- **작업 목표:** 새 회차가 들어오면 판정 → 집계 → AI 성적 기록 → 다음 회차 AI 전략(Ollama) → AI 5세트 저장까지 자동으로 돌고, 21일 지난 번호를 정리한다. Ollama가 없거나 틀리면 기본값으로 계속 돈다.
- **담당:** Codex (write) → Claude 빌드 · Ollama 실호출 · 로컬 파이프라인 실행 · 리뷰
- **참조:** A§6-1 ~ §6-4(L1만) · §6-3-1 전체 · §7, `docs/DATABASE.md` §1 ~ §4 · §6, `docs/FLOW.md` §3-1 · §3-4 · §3-6, `AGENTS.md` §4.1(U-04 로그) · §5, D-03 · D-04 · D-06, U-03, `harness/data-raw/T-000_ollama_chat.txt`(실제 응답 예)
- **수정 가능 파일:** `lotto-service-backend/src/main/java/com/lotto/common/`(`service` · `ai` · `config` · `properties` · `entity` · `repository`), `src/main/resources/`(`application.yml` · `messages.properties` · `prompts/strategy.txt` · `META-INF/jpa-named-queries.properties`), `src/test/`
- **작업 범위:**
  1. **판정 · 집계 (`GradeService` · `StatsService`):** `draw.graded_at IS NULL`인 회차마다 그 회차 대상 `pick`을 `GradeService.grade`로 판정 → `draw_pick_stats`를 (알고리즘 × 등수, 낙첨 0 포함, 일치 수 합계) 다시 쓰기 → 그 회차 `strategy`의 `score_*` 기록 → `graded_at`. 회차 하나 = 트랜잭션 하나. 과거 백필 회차(번호 없음)도 같은 흐름으로 `graded_at`만 찍힌다.
  2. **보관 정리 (`StatsService.cleanup`):** DATABASE.md §3 조건 그대로 (AI 제외, 판정 끝난 것만, 일수는 설정 `lotto.retention.pick-days: 21`). 날짜는 주입된 `Clock` 기준.
  3. **`OllamaClient` (common/ai):** WebClient. `GET {url}{health-path}`로 서버 · 모델 존재 확인 → `POST {url}{path}` (`stream:false` · `think` · `keep_alive` · `options.temperature` · `format` JSON 스키마, A§6-3-1 요청 예와 같은 모양). 연결 실패 · 타임아웃만 `retry.max-attempts` · `backoff`로 재시도, 4xx · JSON 오류는 재시도 안 함. 응답 DTO는 필요한 필드만(`message.content` · `done` · `total_duration` · `load_duration` · `eval_count`). 동시 1건(순서대로 호출, 별도 스레드 풀 없음).
  4. **`StrategyService`:** 다음 회차(`DrawScheduleService`)에 `strategy`가 없으면 → 현재 규칙 시대 회차로 요약(자주 나온 번호 · 오래 안 나온 번호 상위 N, 회차 수) + **L1 요약**(최근 10회(설정) 내 전략 · 성적 · 같은 회차 RANDOM 평균 일치 수) → `prompts/strategy.txt` 템플릿 → Ollama → `message.content` JSON 파싱 · **범위 재검증**(cold · hot 0~1, window 5~50, reason ≤200자) → 저장. `lotto.ai.enabled=false` · 서버 없음 · 타임아웃 · 연결 실패 · 형식 오류면 기본값 `(0.5, 0.5, 10)`(설정) + `fallback=true` + `fallback_reason` + 기본 설명(`messages.properties`). 소요 시간 · 토큰 수 저장(ns → ms). `ai_status` 갱신 (성공 → 0, 실패 → +1 · `last_error`). Slack 알림은 T-007 (연속 실패 수만 남긴다). 그 다음 `PickEngine.weighted`로 AI 5세트 → `pick`(`WEIGHTED_AI`, `strategy_id`). 이미 있으면 다시 만들지 않는다. **Ollama 호출 중에는 트랜잭션을 열지 않는다.**
  5. **배치 · 스케줄러:** `LottoBatchService`(이름 자유) = 수집(T-005 `CollectService`) → 판정 · 집계 → 게임마다 순서대로 전략 · AI 5세트. 매일 보관 정리. `@Scheduled(cron = "${...}", zone = "${...}")`, 스케줄러 전체는 `@ConditionalOnProperty(lotto.scheduler.enabled)` **기본 false**. 수동 실행은 관리자 API가 아니라 테스트 · 로컬에서 서비스 직접 호출로 충분 (새 API 만들지 않음).
  6. **로그 (U-04):** `[GRADE]` · `[STATS]` · `[CLEANUP]`(회차 · 건수 · 소요), `[AI]`(health 결과 · 요청: 게임 · 대상 회차 · 모델 · 프롬프트 길이 / 응답: 소요 · 토큰 · 전략 값 · fallback 여부와 이유 / 재시도 횟수), `[SCHEDULER]`(시작 · 끝 · 전체 소요) — 여러 줄 블록. AI 원문은 `debug`로 앞부분만(길이 설정값).
- **완료 조건:** `./gradlew build` 통과. 테스트: ① Ollama 5가지 — 정상 JSON / 범위 밖 값 / 깨진 JSON / 타임아웃 / 연결 거부 → 뒤 넷은 기본값 + `fallback=true` + 이유, 타임아웃 · 연결 거부는 재시도 횟수 확인, 범위 밖 · 깨진 JSON은 재시도 없음 (MockWebServer가 BOM에 없으므로 T-005처럼 JDK `HttpServer`) ② `@Tag("live")` 실호출 1개 (기본 빌드 제외) ③ Testcontainers: 회차 판정 → 집계 행(낙첨 0 포함, 합계 일치) → AI 성적 → 재실행해도 결과 같음, `Clock`을 22일 뒤로 → RANDOM · SEEDED 삭제 · WEIGHTED_AI 남음 · 판정 전 번호 남음 ④ 전략이 이미 있으면 Ollama를 다시 부르지 않음 ⑤ 스케줄러 기본 비활성(빈 없음).
- **필수 테스트:** 샌드박스에서 Gradle이 안 되면 한 번만 시도하고 보고만. Claude가 `./gradlew build`, `./gradlew test -PincludeTags=live`(Tailscale), 로컬 DB로 배치 1회(`AI_ENABLED=true`) 실행 후 4게임 전략 · AI 5세트 저장을 확인한다.
- **금지:** Slack · 채팅 · 나라별 controller(T-007), 새 관리자 API, 트랜잭션 안 외부 호출, 프롬프트 · 수치 하드코딩, Java 안 `@Query` 문자열, 커밋.
- **보고:** M§7 형식.

### T-006 결과 — DONE (2026-12-06)

- Codex: 구현 · 테스트 작성 (샌드박스에서 Gradle 실행 불가 → PARTIAL 보고). Claude가 빌드 · live · 로컬 배치 실행.
- **Claude 직접 수정 (리뷰 지적의 작은 수정):** ① `StatsService` — 번호 없는 회차(첫 실행 7,463회)마다 info 블록이 찍혀 로그가 넘침 → 해당 회차는 debug 한 줄, 전체는 `[GRADE] 판정 · 집계 완료` 요약 블록 ② `LottoBatchService` — 한 게임 전략 실패가 나머지 게임을 막지 않게 게임별 예외 격리 + `log.error`.
- **발견:** `.env.local` `DB_URL`의 `serverTimezone=UTC`가 UTC 시각을 9시간 앞당김 (D-06 추가). URL에서 제거, README 예시 수정, 이번 배치가 쓴 행 +9시간 보정.

## T-007 Slack 알림 · 채팅 · 공개 API · Swagger + NAME_SEEDED (U-05)

- **작업 목표:** 방문자가 쓰는 공개 API(게임 목록 · 메인 표 · AI 성적 · 최신 번호 · 번호 생성 · AI 추천)와 채팅이 동작하고, 수집 · AI가 연속 실패하면 Slack으로 알림이 간다. 번호 생성에 `NAME_SEEDED`(U-05)를 더한다.
- **담당:** Codex (write) → Claude 빌드 · bootRun 실호출 · 리뷰
- **참조:** A§2 · §4-2 · §6-1 · §6-3-1(ai_status 알림) · §7 · §8-3 · §11-1 · §11-2, `docs/API_CONTRACT.md` 전체, `docs/FLOW.md` §3-2 · §3-3 · 채팅 · 알림 흐름, `docs/DATABASE.md` §5 · §6, `memory/USER_REQUIREMENTS.md` U-03 · U-04 · U-05, `AGENTS.md` §4 · §5
- **수정 가능 파일:** `lotto-service-backend/build.gradle`(의존성 2개만: `spring-boot-starter-websocket`, `org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.1`), `src/main/java/com/lotto/`(common · japan · usa 아래), `src/main/resources/`(`application*.yml` 중 커밋되는 것 · `messages.properties` · `META-INF/jpa-named-queries.properties`), `src/test/`. T-004 ~ T-006 파일은 아래 연결에 필요한 만큼만 고친다 (다시 설계하지 않음).
- **작업 범위:**
  1. **NAME_SEEDED (U-05):** `PickEngine.nameSeeded(game, drawDate, name, count)` — 정규화(앞뒤 공백 제거 → `Normalizer.Form.NFKC` → `toLowerCase(Locale.ROOT)`) 후 길이(코드 포인트) 1 ~ `lotto.pick.name-max-length: 20`, 밖이면 `IllegalArgumentException`. 시드 문자열 `game:drawDate:정규화한 이름:세트번호` → **기존 `seededRandom` · `uniformPick`을 그대로** 쓴다 (생일 방식과 공통 부분을 private 메서드 하나로 묶어 둘 다 호출. 복사 금지). 이름은 로그 · DB · 예외 메시지에 넣지 않는다.
  2. **공개 API (API_CONTRACT §1):** `GET games` · `GET stats/draws`(limit 기본 10 · 최대 50, 설정값) · `GET stats/ai` · 나라별 `GET draws/latest` · `POST picks` · `GET recommendations`. 경로는 기존 `lotto.api.path.*`. 공통 로직은 `common/service`(예: 조회 · 번호 생성 서비스) 한 곳, 나라별 `japan/controller/JapanLottoController` · `usa/controller/UsaLottoController`는 얇게 (경로의 `{country}`가 컨트롤러 나라와 다르거나 게임의 country와 다르면 404). `picks`: `algorithm` `RANDOM` · `SEEDED` · `NAME_SEEDED`, `WEIGHTED_AI`·그 밖은 400, 방식별 필수 입력 검증, 만든 번호 `pick` 저장(입력값 저장 안 함), 대상 회차는 `DrawScheduleService`. `games.ready`: 그 게임에 `draw`가 있고 `collect_status.alert_state`가 `NONE`이면 true. 오류: 검증 400(`INVALID_REQUEST`), 없는 게임 · 추천 없음 404(`NOT_FOUND`) — `ErrorCode` · `GlobalExceptionHandler` 재사용. 시각 응답은 UTC `…Z`.
  3. **관리자 상태 API 보강:** `GET admin/collect/status`에 API_CONTRACT의 `ai` 블록이 없으면 추가.
  4. **채팅 (A§11-1, API_CONTRACT §3):** 일반 WebSocket `/ws/chat`(STOMP 없음, 경로 yml), 메모리 저장. 설정 `lotto.chat.*`: 메시지 간격 5s(IP당), 본문 200자, 닉네임 12자, 보관 12h, 기록 전송 최대 개수, 차단 시간, 링크 패턴, 금칙어 목록, 허용 Origin. 위반은 그 사람에게만 `ERROR`(코드 `RATE_LIMITED` · `TOO_LONG` · `BLOCKED_WORD` · `LINK_NOT_ALLOWED` · `BANNED` · `INVALID_MESSAGE`, 문구 `messages.properties`). 관리자 `DELETE admin/chat/messages/{id}`(204/404, `DELETED` 방송) · `POST admin/chat/bans`(204, IP 형식 검증). IP는 접속 원격 주소 (프록시 헤더는 신뢰하지 않음 — `shortcut:` 주석). IP는 다른 사용자에게 보내지 않고 로그엔 마스킹. 만료 정리는 접속 · 전송 때 하거나 단순 스케줄 (스케줄러 꺼져 있어도 동작해야 함).
  5. **Slack (A§8-3 · §6-3-1):** `common/notify/SlackWebhookClient` — 참고 프로젝트 로직(아래)을 WebClient로: 웹훅 URL이 비면 보내지 않고 `[NOTIFY]` 건너뜀 로그, `https` + 호스트 `hooks.slack.com` · `hooks.slack-gov.com`(또는 테스트용 `http` localhost · 127.0.0.1)만, userInfo · fragment 있으면 거부, `{"text": …}` POST, 응답 2xx + 본문 `ok`면 성공. URL은 로그 · 예외 메시지에 넣지 않는다. 설정 `lotto.notify.slack.webhook-url: ${SLACK_WEBHOOK_URL:}`. **알림 규칙:** 수집 게임별 연속 실패 `lotto.notify.failure-threshold: 3` 도달 시 1회(`alert_state=FAILURE`), 지연(최근 예정 추첨 시각 + `lotto.notify.delay-grace` 지났는데 그 회차 없음) 1회(`DELAY`), 복구 시 1회 후 `NONE`. AI는 `ai_status` 연속 실패 3회(같은 설정) 시 1회(`alerted_at`), 성공 시 `alerted_at` NULL. 문구는 `messages.properties`(A§8-3 예 형식). **알림 실패는 수집 · 배치를 멈추지 않는다** (예외 잡고 `[NOTIFY]` 로그). 수집 충돌(덮어쓰기 거부)도 실패로 세어 같은 규칙. 지연 확인은 배치(`LottoBatchService`) 수집 직후.
  6. **Swagger:** springdoc. 공개 · 관리자 API가 보이고 관리자 API에 `X-Admin-Token` 헤더 표시. `application-prod.yml`에서 `springdoc.api-docs.enabled: false` · `swagger-ui.enabled: false`. 관리자 토큰 필터가 Swagger 경로를 막지 않는지 확인.
  7. **로그 (U-04):** `[NOTIFY]`(종류 · 게임 · 결과, URL 없음), 채팅은 연결 · 차단 · 삭제만 한 줄(본문 · 닉네임 · 이름 · 생일 없음, IP 마스킹).
- **참고 코드 (읽기만):** `~/Documents/ChatGPT/깃-개인 프로젝트/technology-projects/spring-slack-notification-test/src/main/java/io/github/parkwoong/slack/SlackWebhookClient.java` · `SlackProperties.java` — 이 두 파일만. 그 프로젝트의 `.env*` · 설정 파일은 열지 않는다. Controller는 가져오지 않는다.
- **완료 조건 · 필수 테스트:** `./gradlew build` 통과 (Claude가 실행). ① U-05: 같은 입력 → 같은 번호, `" 홍길동 "`=`"홍길동"`, `"ABC"`=`"abc"`=`"ＡＢＣ"`(전각), 회차가 다르면 다른 번호, 0자 · 공백만 · 21자 → API 400, 별도 풀 게임(Powerball) 정상 · 범위 안, 생일 방식 결과는 기존과 같음(회귀) ② 공개 API Testcontainers: games(ready) · stats/draws(판정된 회차만 · limit 상한) · stats/ai · latest · picks 3방식 저장 행(algorithm만, 이름 없음) · recommendations 200/404 · 잘못된 country 404 · `WEIGHTED_AI` 요청 400 ③ Slack: JDK `HttpServer`로 `ok` 성공 · 비-ok 실패 · 잘못된 URL 거부 · URL 비면 미전송, 연속 3회 → 1회만 · 복구 1회 · 알림 실패해도 수집 결과 정상, AI 3회 연속 실패 1회 ④ 채팅: 실제 WebSocket 클라이언트로 HISTORY · MESSAGE 방송 · 간격 위반 · 길이 · 링크 · 금칙어 · 차단 · 관리자 삭제 방송 ⑤ Swagger `/v3/api-docs` 200(관리자 토큰 없이), prod 프로필에선 비활성.
- **금지:** 화면(T-008), 새 Flyway 마이그레이션(필요하면 "발견된 문제"에 보고), 하드코딩(경로 · 수치 · 정규식 · 금칙어 · 문구), Java 안 `@Query`, 이름 · 생일 · IP 원문 · 웹훅 URL 로깅, 커밋.
- **보고:** M§7 형식.

### T-007 결과 — DONE (2026-12-06)

- Codex: 구현 · 테스트 작성 (샌드박스 Gradle 불가 → PARTIAL 보고). Claude가 의존성 받기 · 빌드 · bootRun 실호출.
- **Claude 직접 수정 (리뷰 지적의 작은 수정):** ① `ChatHandler` — 기록이 12시간 동안 무제한으로 쌓임 → `history-limit`(100)개만 보관 ② 링크 정규식 — `좋아요.감사합니다`처럼 마침표 뒤 한글을 링크로 막음 → 최상위 도메인은 영문만 (테스트 추가) ③ API_CONTRACT 채팅 오류 코드를 구현과 맞춤 (`INVALID_NICKNAME` · `BANNED_WORD` → `INVALID_MESSAGE` · `BLOCKED_WORD`, 화면 구현 전이라 영향 없음).
- 공개 경로는 계약 그대로, yml에서 나라 접두사(`/api/{country:japan}/{game}`) + 엔드포인트로 나눔.

## T-008 프론트엔드 기능 위주 기본 화면 (+ U-05 방식 선택)

- **작업 목표:** 방문자가 메인에서 게임별 최신 번호 · 회차별 등수 표를 보고, 게임 페이지에서 번호를 만들고(랜덤 · 내 생일 · 내 이름, 1~5세트) AI 추천 5세트와 이유를 보고, 번호를 복사해 구매처로 가고, 채팅할 수 있다. **디자인은 하지 않는다** (T-010, Claude). 기능 · 연동 · 문구만.
- **담당:** Codex (write) → Claude 백엔드 + 프론트 실행 · Playwright · 리뷰
- **선행 준비 (Claude 완료):** `create-next-app@16.5.0`(App Router · TS · Tailwind · `src/`) 골격, `npm install`, `@playwright/test` + chromium. **Next.js 16은 학습 데이터와 다를 수 있다 — `node_modules/next/dist/docs/`에서 쓰는 API를 먼저 확인한다** (`lotto-service-frontend/AGENTS.md`).
- **참조:** A§2(확률 고지) · §8-2(출처 문구) · §9(구매하러 가기) · §11-1 · §11-3 1단계, `docs/API_CONTRACT.md` §0 · §1 · §3, `docs/FLOW.md` §3-2 · §3-3, U-05, `lotto-service-frontend/AGENTS.md`
- **수정 가능 파일:** `lotto-service-frontend/` 아래 (`package.json`은 `scripts`만 — 새 의존성 금지, `node_modules` · `AGENTS.md` 제외)
- **작업 범위:**
  1. **연동 방식:** 서버 컴포넌트는 `BACKEND_URL`(서버 전용 env, 기본 `http://localhost:8080`)로 직접 조회. 브라우저 요청(번호 생성)은 `next.config.ts` rewrites로 `/api/:path*` → 백엔드 (CORS 없이). 채팅은 `NEXT_PUBLIC_CHAT_WS_URL`(기본 `ws://localhost:8080/ws/chat`)로 직접 WebSocket. API 타입은 API_CONTRACT 그대로 한 파일에.
  2. **메인 `/`:** `GET /api/games` → 게임마다 이름 · 다음 추첨일 · 최신 당첨 번호(`draws/latest`, 일본은 회차 번호 표시) · 회차별 등수 표(`stats/draws`, 최근 10회: 날짜 · 회차 · 총 번호 수 · 1~5등 개수 · 6등 이하) · 게임 페이지 링크. `ready=false`면 "준비 중".
  3. **게임 페이지 `/[country]/[game]`:** 규칙 요약(본번호 범위 · 개수, 추가 번호), 다음 추첨일.
     - **번호 만들기 (U-05):** 방식 선택 **랜덤 / 내 생일 / 내 이름** → 선택에 따라 생일(`type="date"`, 미래 날짜 막기) 또는 이름 입력칸(최대 20자 표시) + **세트 수 드롭다운 1~5 (기본 1)** + 만들기 버튼. `POST picks`(`RANDOM` · `SEEDED` · `NAME_SEEDED`). 결과: 세트별 번호(별도 풀은 추가 번호 구분), 세트 복사 · 전체 복사 버튼. 400이면 백엔드 `message` 표시. 생일 · 이름은 저장하지 않는다 (localStorage · URL · 콘솔 로그 금지).
     - **AI 추천:** `recommendations` → 5세트 + "AI 설명"(`reason`) + 모델 · 기본값 여부(`fallback=true`면 "기본 전략" 표시). 404면 "준비 중". 생성 버튼과 같은 페이지 (위치 변경 없음).
     - **구매하러 가기:** 게임의 `buyLinks`, 새 탭 `rel="noopener noreferrer"`, 문구 "외부 사이트 · 거주자만 구매 가능 · 연령 제한".
     - **고지 (모든 게임 화면):** "추첨은 무작위이며 어떤 방식도 당첨 확률을 바꾸지 않습니다." + 출처: 일본 "출처: 비공식 집계 사이트, 공식 결과는 みずほ銀行에서 확인", 미국 "출처: NY Open Data". 문구는 한 파일(`src/` 아래 messages 모듈)에 모은다.
  4. **채팅 `/chat`** (메인 · 게임 페이지에서 링크): 닉네임(12자) · 메시지(200자) 입력, `HISTORY` · `MESSAGE` · `DELETED` 반영, `ERROR`는 `message` 표시, 끊기면 "연결 끊김" + 재연결 버튼. 닉네임은 이 탭에서만 유지(sessionStorage 허용).
  5. **폰트:** `next/font/google` 제거하고 시스템 폰트 (빌드 때 외부 요청 없음).
  6. **Playwright 스모크 1개** (`npm run test:e2e`, `playwright.config.ts`, 서버는 이미 떠 있다고 가정 · `baseURL` env): 메인에 4게임 표 → Powerball 페이지 → 내 이름 `"홍길동"` 2세트 생성 → 다시 `" 홍길동 "` 생성 시 같은 번호 → AI 설명 보임 → 고지 문구 보임.
- **완료 조건:** `npm run lint` · `npx tsc --noEmit` · `npm run build` 통과 (샌드박스에서 가능하면 실행, 안 되면 보고). Claude가 백엔드(local) + `npm run dev`로 화면 확인 · Playwright 실행.
- **금지:** 디자인 작업(색 · 레이아웃 꾸미기 · 아이콘 · 애니메이션 — 기본 HTML 구조와 최소 간격만), 새 npm 의존성, Ollama 직접 호출, 백엔드 수정, "확률 UP" 류 문구, 비밀값 `NEXT_PUBLIC_*`, 커밋.
- **보고:** M§7 형식.

### T-008 결과 — DONE (2026-12-06)

- Codex: 화면 3개(`/` · `/[country]/[game]` · `/chat`) + 스모크, 샌드박스에서 lint · tsc · build 통과.
- Claude: 골격 · 의존성 설치(샌드박스 네트워크 없음), 백엔드(local) + `next start`로 Playwright 1/1, 스크린샷으로 메인 4게임 표 · 이름 방식 3세트 · AI 추천 · 구매 링크 · 고지 · 채팅 연결 확인. 코드 수정 없음.
- 남은 것: 기존 로컬 전략 3개의 AI 설명에 "확률을 높였습니다"가 남아 있음 (프롬프트 수정 전 생성, 다음 회차부터 새 프롬프트). 빌드 경고 "홈 폴더의 package-lock.json 무시"는 저장소 밖 파일이라 무해.

## T-009 통합 검증 · README · FLOW 갱신 · Phase 1 보고

- **작업 목표:** M§9 Definition of Done 전 항목을 실제로 실행해 확인하고, 문서를 실제 코드와 맞춘 뒤 `docs/PHASE1_REPORT.md`로 보고한다.
- **분담:** Codex 샌드박스는 네트워크 · Docker가 없어 실행 검증을 못 하므로 **문서 갱신(정적 대조)은 Codex, 실행 검증 · 보고서는 Claude**. 서로 다른 파일만 수정한다.
- **Codex (write):**
  - **수정 가능 파일:** `docs/FLOW.md`, `README.md`(루트), `lotto-service-backend/README.md`
  - `docs/FLOW.md`: 모든 다이어그램의 이름을 실제 구현과 맞춘다 — 클래스(`CollectService` · `ChaosWorldClient` · `NyOpenDataClient` · `StatsService` · `StrategyService` · `OllamaClient` · `LottoBatchService` · `LottoScheduler` · `PublicLottoService` · 나라별 컨트롤러 · `ChatHandler` · `CollectAlertService` · `SlackWebhookClient` 등, 코드에서 확인), 테이블 · 컬럼, API 경로 키(`lotto.api.path.*`) · 설정 키. 구현에 없는 단계는 지우거나 "Phase 2"로 표시, 구현에 있는데 빠진 흐름(배치 지연 확인 · 알림 전송 시점 · NAME_SEEDED)은 추가. Mermaid 문법 유지.
  - 루트 `README.md`: 한국어 전체 실행 가이드 — 준비물(JDK 17 · Docker · Node · Tailscale), MySQL 컨테이너 실행, env 파일 표(키 목록만, 값 · 비밀값 금지), 백엔드 실행 · 테스트(`-PincludeTags=live` 포함), 프론트 실행 · 스모크, 스케줄러 · AI 켜는 env, 관리자 API 호출 예(토큰은 `.env.secret`에서 읽는다고만), Swagger 주소, `docs/FLOW.md` 링크. 기존 내용은 유지 · 보강.
  - **금지:** 코드 수정, 비밀값 · 실제 토큰 · IP 외 개인 정보 기재, 커밋.
- **Claude:** M§9 항목별 실제 실행 — 백엔드 build + live, 프론트 lint · tsc · build · e2e, 재수집 중복 0, Ollama 정상 · 연결 실패 실호출 각 1회, 하드코딩 grep, 실데이터 화면 → `docs/PHASE1_REPORT.md` + `harness` · `memory` 갱신 → 커밋.
- **완료 조건:** M§9 각 항목이 DONE / PARTIAL / BLOCKED로 근거와 함께 보고서에 있다. 외부 요인(웹훅 없음 등)은 PARTIAL로 적는다.

### T-009 결과 — DONE (2026-12-06)

- Codex: `docs/FLOW.md` 10개 다이어그램을 실제 클래스 · 테이블 · 경로 키로 갱신, README 실행 가이드 보강. 설계와 구현 차이 3건 보고 → `docs/PHASE1_REPORT.md` §3.
- Claude: M§9 14항목 실행 검증 → 13 DONE · 1 PARTIAL(Slack 실전송, 웹훅 없음). 보고서 `docs/PHASE1_REPORT.md`.

## T-010 화면 디자인 — DONE (2026-12-06, Claude)

- Hallmark 2.0 `redesign` full · app scope, 테마 Carnival(cold-snap) 배정 1/3, 글꼴은 시스템 한국어(외부 요청 없음). 시그니처: 번호 쪽지 칩. 기준 문서 `lotto-service-frontend/DESIGN.md`.
- 유지: 링크 4/4 · 핸들러 11/11 · 접근성 레이블 · 테스트 hook. 바뀐 문구 없음 — 구매 고지(A§9)는 가운뎃점 문자열 대신 같은 세 문구의 목록으로 표시(Floor 10).
- 검증: sloplint `--kept --scope app` before 2 FAIL · 2 REFLEX → 0 · 0, tsc · lint · build, Playwright 1/1, 1440 · 390 스크린샷 확인. sloplint 렌더 단계는 puppeteer-core가 없어 Playwright 스크린샷으로 대신, finish review(별도 검토)는 생략.

## T-011 화면 전면 재작업 (U-06) — DONE (2026-12-07, Claude)

- **작업 목표:** U-06 와이어프레임 · 우주 테마 · 나라별 페이지 · 문구 JSON · 게임 로고. 웹 디자인은 Claude 담당(M§2.1-1)이라 Codex 위임 없음.
- **수정 파일:** `lotto-service-frontend/` 의 `src/**`, `public/lotto-icons/`, `tests/lotto.spec.ts`, `DESIGN.md`
- **구조:** `/` 나라 카드 4개(행성 그림 · 게임 로고 · 최신 번호), `/[country]` · `/[country]/[game]` 같은 나라 페이지(게임 전환 탭, 첫 게임 기본), 한국 · 호주는 "준비 중". `/chat`은 같은 `ChatPanel` 재사용.
- **문구:** `src/messages.ts` → `src/messages/ko.json` + `index.ts`(`{key}` 자리 채움). 호출부 `messages.xxx` 그대로.
- **로고:** Powerball(위키미디어 퍼블릭 도메인) · Mega Millions(위키백과 공정 이용) SVG. ロト6 · 7은 공식 사이트가 JS로만 그려 받지 못함 → 글자 엠블럼. `settings.ts` `gameIcons`에 추가하면 바뀜.
- **검증:** tsc · lint · build 통과, Playwright 1/1(새 구조로 갱신), 1440 · 390 스크린샷(메인 · 일본 · 미국 · 한국 · 호주). 3000 · 8080 해제.

## T-012 화면 수정 (U-07) — DONE (2026-12-07, Claude)

- **수정 파일:** `lotto-service-frontend/` 의 `src/**`, `tests/lotto.spec.ts`, `DESIGN.md`
- 나라 페이지 옆 채팅 제거(`ChatPanel` · `/chat` 유지), 순서 = 게임 탭 → 선택 게임 결과 → [번호 만들기 | AI 추천] → 규칙 · 구매.
- AI 세트 한 줄(라벨은 화면에서만 숨김, 추가 번호는 색), 모델 줄 제거(기본 전략일 때만 표시).
- 등수: `drawStatsLimit` 10 → 5, 최근 5회 × 1~5등 표 (총 번호 수 · 6등 이하 · 회차 열 제거).
- 행성 그림(`world-art`) → `number-sky`: 1~max 별 격자 + 최신 당첨 번호 별자리. 메인 카드 · 나라 히어로.
- **검증:** tsc · lint · build, Playwright 1/1, 1440 · 390 스크린샷. 360px에서는 AI 세트가 가로 스크롤.

## T-013 우주 그림 제거 · 메인 추첨기 (U-08) — DONE (2026-12-07, Claude)

- **수정 파일:** `lotto-service-frontend/` 의 `src/**`, `DESIGN.md`
- 별 배경 · `number-sky` 제거, 나라 히어로 · 메인 카드는 나라 색 그라데이션. 나라 색을 `--color-korea` 등 토큰으로 분리.
- 메인 · 나라 페이지 상단 가운데: 추첨기 `draw-machine.tsx`(SVG, 호버 · 누름 시 CSS 애니메이션, reduced-motion이면 정지) + 서비스 이름. 나라 페이지는 그 아래 나라 이름(나라 색) · 게임 이름.
- **검증:** tsc · lint · build, Playwright 1/1, 호버 시 공 transform 변화 확인, 1440 · 390 스크린샷.

## T-014 한국 수집기: 로또 6/45 (Phase 2)

- **작업 목표:** 한국 로또 6/45를 1회부터 최신 회차까지 DB에 넣고, 이후 매주 새 회차만 받는다. 공개 API(`/api/korea/lotto645/...`)로 일본 · 미국과 똑같이 보인다.
- **담당:** Codex (write) → Claude 빌드 · 실제 수집 · 프론트 연결(계약 맞추기, `Country`에 korea 추가 · 출처 문구) · 리뷰
- **참조:** A§3(게임 표 한국 행) · §4-2 · §8-1, `harness/data-raw/T-014_dhlottery_api.md`(요청 · 응답 실측), `harness/data-raw/T-014_dhlottery_sample.json`, T-005 블록(수집 구조 · 검증 · 테스트 방식), `AGENTS.md` §4 · §5
- **수정 가능 파일:** `lotto-service-backend/src/main/java/com/lotto/`(`common/` · 새 `korea/` 패키지), `src/main/resources/`(`application.yml` · `messages.properties` · `META-INF/jpa-named-queries.properties`), `src/test/`
- **작업 범위:**
  1. **게임 설정** `lotto.games.lotto645`: country `korea`, name `로또 6/45`, timezone `Asia/Seoul`, draw-days `[SATURDAY]`, draw-time `"20:35"`, rules `valid-from: 2002-12-07` · main 1~45 × 6 · extra 1~45 × 1 `SAME` · divisions `[[6,0],[5,1],[5,0],[4,0],[3,0]]`, buy-links `{ label: 동행복권, url: "https://www.dhlottery.co.kr/" }`.
  2. **수집 설정** `lotto.collector.korea`: base-url `https://www.dhlottery.co.kr/`, path `lt645/selectPstLt645InfoNew.do`, 파라미터 이름(`srchDir` · `srchLtEpsd` · `srchCursorLtEpsd`)과 값(`center` · `latest`), 첫 페이지 기준 회차 `1`, **페이지 사이 간격**(예: `1s`), 한 번 실행의 최대 페이지 수(예: `200`), 게임 목록(`lotto645`). 기존 `CollectorProperties` 레코드에 `Korea` 추가.
  3. **`korea/collector/DhLotteryClient`** (`DrawCollector`, 새 `Source.DH_LOTTERY`): DB의 그 게임 최대 회차 M을 읽는다 (파생 메서드). 없으면 `center&srchLtEpsd=1`(1~10회) 한 번, 있으면 커서 = M. 그 뒤 `latest&srchCursorLtEpsd=현재 최대`를 빈 목록이 올 때까지(또는 최대 페이지 수) 반복. 응답은 내림차순이므로 회차 오름차순으로 정리하고 M 이하는 버린다. 매핑: `ltEpsd`→drawNo, `ltRflYmd`(`yyyyMMdd`)→drawDate, `tm1WnNo`~`tm6WnNo`→main, `bnsWnNo`→extra. 기존 `CollectorHttpClient`(타임아웃 · 최대 크기) 재사용. `latest&srchCursorLtEpsd=1`은 실측에서 응답이 없었으므로 쓰지 않는다.
  4. **검증 (`CollectService.validateBatch`):** 한국은 회차가 **(DB 최대 회차 + 1)부터 빠짐없이 1씩** 이어져야 한다 (일본은 지금처럼 1부터). 그 밖(개수 · 범위 · 중복 · 날짜 중복 · 하나라도 틀리면 전체 버림 · 기존 회차 덮어쓰기 거부)은 T-005 그대로. 출처별 분기가 늘면 `Source`에 성질(회차 있음 · 전체/증분)을 두는 식으로 정리해도 된다 — 단 일본 · 미국 동작은 바꾸지 않는다.
  5. **`korea/controller/KoreaLottoController`** (일본 · 미국과 같은 모양) + `lotto.api.path.korea: '/api/{country:korea}/{game}'`.
  6. **로그 (U-04):** 기존 `[COLLECT]` 블록 그대로. 페이지별 요청은 `debug` 한 줄(커서 · 받은 건수).
- **완료 조건:** `./gradlew build` 통과. 테스트: ① 파서/매핑 — 샘플 JSON(테스트 리소스로 앞 2회차만), 필드 빠짐 · 날짜 형식 틀림 → 실패 ② 클라이언트 — JDK `HttpServer`로: 빈 DB → center 1 → latest 커서 반복 → 빈 목록에서 멈춤, DB 최대 M → M 이하 버림, 최대 페이지 수에서 멈춤, HTTP 403 · 타임아웃 ③ 통합(Testcontainers) — 같은 수집 2회 → 행 수 그대로, 회차가 이어지지 않으면 저장 0건 · 실패 수 증가 ④ `GET /api/games`에 `lotto645` 포함, `/api/korea/lotto645/draws/latest` 200, `/api/japan/lotto645/...` 404.
- **필수 테스트:** 샌드박스에서 Gradle이 안 되면 한 번만 시도하고 보고만 한다. Claude가 `./gradlew build`와 **실제 수집(로컬 `lotto-mysql`, 1회부터 최신까지) · 2회 실행 중복 확인**을 한다.
- **금지:** 프론트엔드 수정(Claude 담당), 호주(다음 Task), User-Agent 위장 · 차단 우회, 페이지 간격 없이 연속 요청, 응답 전체 · 당첨금 필드 저장, 하드코딩, Java 안 `@Query` 문자열, 커밋.
- **보고:** M§7 형식.

### T-014 결과 — PARTIAL (2026-12-07)

- Codex: `korea/collector/DhLotteryClient`(빈 DB → center 1 → latest 커서 반복, DB 최대 회차 이하 버림, 페이지 간격 · 최대 페이지 설정) · `KoreaLottoController` · `Source.DH_LOTTERY`(`hasDrawNumbers`) · 검증(한국은 DB 최대 + 1부터 연속) · yml 게임 · 수집 설정 · 테스트. 샌드박스 Gradle 불가 → PARTIAL 보고.
- Claude: `./gradlew build` **77/77 통과**. 리뷰 지적 없음 (일본 · 미국 동작 그대로, 하드코딩 없음 — 응답 필드 이름은 파서 계약).
- **Claude 직접 수정:** ① 프론트 계약(`Country` · `GameKey`에 korea · lotto645, 출처 "동행복권", 회차 번호는 `drawNo`가 있으면 표시) ② `page-interval` 1s → 3s.
- **실제 수집 BLOCKED:** 1 · 2회 모두 첫 요청 15초 타임아웃(`FAILED`, 저장 0건). curl로도 사이트 전체(결과 페이지 포함) TCP 연결 실패, 다른 사이트 · DNS는 정상 → 앞서 API 확인 요청 몇십 번 뒤 이 PC가 일시 차단된 것으로 추정 (원인 미확인). 우회하지 않음. **연결이 돌아오면 Claude가 실제 수집 · 2회 중복 확인 후 DONE.**
- **2026-12-07 실제 수집 → DONE:** 연결 복구 후 1차 `SUCCESS` 1253건(386초, 3s 간격), 2차 `NO_NEW` 0건. DB: 1~1253회 1253행, 회차 · 날짜 중복 0. 1회 2002-12-07 `10,23,29,33,37,40`+16, 1253회 2026-12-05 `6,12,16,20,32,41`+18. `/api/korea/lotto645/draws/latest` 정상, `/korea` 화면 확인, Playwright 1/1.

## T-015 호주 수집기: Saturday Lotto · Oz Lotto · Powerball · Set for Life · Weekday Windfall (Phase 2, U-09)

- **작업 목표:** 호주 전국 로또 5게임을 Lotterywest 공개 JSON에서 받아 쌓는다 (과거 백필 불가 — 처음 실행 때 게임별 최근 10회, 이후 새 회차만). 공개 API(`/api/australia/{game}/...`)로 다른 나라와 똑같이 보인다.
- **담당:** Codex (write) → Claude 빌드 · 실제 수집 · 프론트 연결(계약 · 출처 문구) · 리뷰
- **참조:** A§3(호주 행) · §4-2 · §8-1, **`harness/data-raw/T-015_lotterywest_api.md`**(구조 · 게임 ID · 규칙 실측), `harness/data-raw/T-015_lotterywest_games.json`(원본), T-014 블록(구조 · 검증 · 테스트 방식 — 그대로 따라 한다), `AGENTS.md` §4 · §5
- **수정 가능 파일:** `lotto-service-backend/src/main/java/com/lotto/`(`common/` · 새 `australia/` 패키지), `src/main/resources/`(`application.yml` · `messages.properties` · `META-INF/jpa-named-queries.properties`), `src/test/`
- **작업 범위:**
  1. **게임 설정** (`lotto.games.*`, country `australia`, timezone `Australia/Sydney`, rules `valid-from: 2026-09-01` — 실측 자료 시작 전, 더 이전 규칙은 미확인이라 넣지 않음, buy-links `{ label: The Lott, url: "https://www.thelott.com/" }` · `{ label: Lotterywest, url: "https://www.lotterywest.wa.gov.au/" }`). draw-time은 공식 원문 미확인 → 모두 `"20:30"` + 주석 `# 미확인`.
     | key | name | draw-days | main | extra | divisions |
     |---|---|---|---|---|---|
     | `saturdaylotto` | Saturday Lotto | SATURDAY | 1~45 × 6 | 1~45 × 2 SAME | data-raw 표 그대로 |
     | `ozlotto` | Oz Lotto | TUESDAY | 1~47 × 7 | 1~47 × 3 SAME | 〃 |
     | `powerballau` | Powerball | THURSDAY | 1~35 × 7 | 1~20 × 1 SEPARATE | 〃 |
     | `setforlife` | Set for Life | 7요일 전부 | 1~44 × 7 | 1~44 × 2 SAME | 〃 |
     | `weekdaywindfall` | Weekday Windfall | MONDAY · WEDNESDAY · FRIDAY | 1~45 × 6 | 1~45 × 2 SAME | 〃 (Millionaire Medley 행) |
  2. **수집 설정** `lotto.collector.australia`: base-url `https://www.lotterywest.wa.gov.au/`, path `api/games`, **게임 key → Lotterywest ID** 맵(`saturdaylotto: 5127`, `ozlotto: 5130`, `powerballau: 5132`, `setforlife: 5237`, `weekdaywindfall: 5303`). `CollectorProperties`에 `Australia` 레코드.
  3. **`australia/collector/LotterywestClient`** (`DrawCollector`, 새 `Source.LOTTERYWEST`): `/api/games` 한 번 받아 `data.{ID}.results`를 매핑. 한 번의 수집 실행에서 5게임이 같은 응답을 쓰도록 **요청은 실행당 1번**이 바람직하나, 기존 `DrawCollector.fetch(game)` 구조를 크게 바꿔야 하면 게임당 1번(하루 5번)도 허용 — 어느 쪽인지 보고. 매핑: `draw_num`→drawNo, `draw_date`→drawDate, `winning_numbers`(키 "1","2",… 숫자 순서로, 값 문자열 → int)→main, `supplementary_numbers`→extra. DB 최대 회차 이하는 버리고 오름차순 정리. 당첨금(`divisions`) · 표시 문자열은 저장하지 않는다.
  4. **검증 (`CollectService.validateBatch`):** 받은 행끼리 회차가 **1씩 이어져야** 한다. 시작 회차: DB가 비어 있으면 받은 첫 회차, 있으면 **DB 최대 + 1**. 단 수집이 오래 멈춰 10회 넘게 밀리면(예: Set for Life 11일) 영원히 막히므로 — 첫 새 회차가 DB 최대 + 1보다 크면 **저장하되 `[COLLECT]` 경고 로그에 빠진 회차 범위를 남긴다** (관리자 직접 입력으로 채울 수 있음). 그 밖(개수 · 범위 · 중복 · 하나라도 틀리면 전체 버림 · 덮어쓰기 거부)은 그대로. 일본 · 미국 · 한국 동작은 바꾸지 않는다.
  5. **`australia/controller/AustraliaLottoController`** + `lotto.api.path.australia: '/api/{country:australia}/{game}'`.
  6. **로그 (U-04):** 기존 `[COLLECT]` 블록 그대로.
- **완료 조건:** `./gradlew build` 통과. 테스트: ① 매핑 — 원본에서 줄인 테스트 리소스(5게임 × 2회): 키 순서가 문자열 정렬과 다를 때(`"10"` 이후) 숫자 순서, 값이 숫자 아님 · 필드 빠짐 · 날짜 형식 틀림 → 실패 ② 클라이언트 — JDK `HttpServer`: 정상, 게임 ID 없음 → 실패, HTTP 403 · 타임아웃 ③ 통합(Testcontainers) — 빈 DB 첫 수집 10건, 같은 수집 2회 → 행 수 그대로, 행끼리 회차가 끊기면 저장 0건, DB 최대보다 많이 밀린 경우 저장 + 경고 ④ `GET /api/games`에 5게임, `/api/australia/powerballau/draws/latest` 200, `/api/usa/powerballau/...` 404, 미국 `powerball` 그대로.
- **필수 테스트:** 샌드박스에서 Gradle이 안 되면 한 번만 시도하고 보고만. Claude가 `./gradlew build`와 실제 수집(로컬 `lotto-mysql`) · 2회 실행 중복 확인.
- **금지:** 프론트엔드 수정(Claude 담당), The Lott 접근(403), User-Agent 위장 · 차단 우회, 당첨금 저장, 하드코딩, Java 안 `@Query` 문자열, 커밋.
- **보고:** M§7 형식.

### T-015 결과 — DONE (2026-12-07)

- Codex(PARTIAL, 샌드박스 Gradle 불가): `australia/collector/LotterywestClient`(**실행당 1요청**을 5게임이 공유 — `DrawCollector.startRun()` 기본 메서드 + `Mono.cache`), `AustraliaLottoController`, `Source.LOTTERYWEST`, 검증(행끼리 연속 · DB 최대보다 밀리면 저장 + `[COLLECT]` 누락 회차 경고), yml 5게임 · 수집 설정, 테스트. **발견된 문제:** Saturday Lotto 회차가 2씩 증가(4717, 4719, … 4735) → 연속 검증에서 거부됨.
- **Claude 직접 수정 (리뷰 지적의 작은 수정):** ① 게임별 회차 증가 폭 — `DrawCollector.drawNoStep(game)`(기본 1), `lotto.collector.australia.draw-no-steps.saturdaylotto: 2`, 검증 · 누락 경고가 증가 폭 사용, 통합 테스트를 Saturday 수집 성공으로 수정 ② 프론트 계약(`Country`에 australia, 5게임 `GameKey`, 출처 문구, 네 나라 모두 출처가 생겨 `hasSource` 삭제) ③ 긴 한 단어 게임 이름(Powerball · Windfall) 글자 엠블럼이 잘림 → 7자 넘는 단어가 있으면 칸 너비(cqi)에 맞춰 줄임.
- `./gradlew build` **83/83 통과**. 실제 수집(전체 `collect`): 1차 호주 5게임 각 10건 `SUCCESS`, 2차 전부 `NO_NEW`. DB 회차 범위 ozlotto 1702~1711 · powerballau 1585~1594 · saturdaylotto 4717~4735(2씩) · setforlife 4131~4140 · weekdaywindfall 4782~4791, 중복 0. `/api/australia/powerballau/draws/latest` 정상, `/australia` · 메인 화면 확인, Playwright 1/1.
- 남은 것: 추첨 시각(모두 20:30 시드니, 미확인), Weekday Windfall 6등 `[1,2]` 엔진 한계(data-raw 메모), 번호 자체의 외부 대조(ozlotteries 403).

## T-017 AI L2: 백테스트 + Thompson Sampling (Phase 2)

- **작업 목표:** AI 전략값(cold · hot · window)을 고정 기본값 대신 **과거 재생으로 측정한 후보 중에서 고른다.** Ollama가 없어도 동작해야 한다 (지금 미니 PC 연결 불가).
- **담당:** Codex (write, effort medium) → Claude 빌드 · 실데이터 재생 확인 · 리뷰 · 화면 문구
- **참조:** **A§6-4-0**(L2 설계), §6-4 · §6-3-1, `common/service/StrategyService` · `PickEngine` · `GradeService` · `LottoBatchService`, `AGENTS.md` §4 · §5
- **수정 가능 파일:** `lotto-service-backend/src/main/java/com/lotto/common/`, `src/main/resources/`(`application.yml` · `messages.properties` · `prompts/` · `META-INF/jpa-named-queries.properties` · 새 Flyway `db/migration/V2__bandit.sql`), `src/test/`
- **작업 범위:**
  1. **설정** `lotto.ai.bandit`: `enabled`(기본 true), 격자 `cold-weights` · `hot-weights` · `windows`(예: `[0, 0.25, 0.5, 0.75, 1]` · 같음 · `[5, 10, 20, 30, 50]` → 125후보), 후보당 회차별 세트 수(`sets-per-draw`, 예: 5), 시드(`seed`), AI 조정 폭(`refine-weight-delta` 0.1 · `refine-window-delta` 5), 프롬프트에 넣을 상위 후보 수(`summary-arms` 3). 숫자는 전부 yml.
  2. **저장 (Flyway V2):** `bandit_arm`(game, cold_weight, hot_weight, recent_window, hits, misses, updated_at, UNIQUE(game, cold, hot, window)) + 게임별 진행 상태(`bandit_state`: game PK, rule_valid_from, grid_signature, last_draw_date, updated_at). 엔티티 · 파생 메서드 리포지토리.
  3. **재생 서비스** (`common/service/BanditService` 같은 이름): 게임별로 — 상태가 없거나 규칙 시대(`valid_from`)나 격자 서명이 바뀌었으면 후보를 지우고 처음부터, 아니면 `last_draw_date` 이후 회차만. 각 회차 D에서 **D 이전 기록만** `PastDraw` 목록으로 만들고(미래 데이터 금지), 후보마다 `PickEngine.weighted`로 `sets-per-draw`세트(시드 고정 `RandomGenerator`) → 실제 본번호와 겹친 수를 hits, 나머지를 misses에 더한다 (추가번호는 L2 대상 아님 — 주석). **성능:** 한국 1,253회 × 125후보에서 회차마다 이력 전체를 다시 세면 느리다 → 회차마다 `numberHistory`를 한 번 계산해 같은 window의 후보끼리 재사용하는 등, 한 게임 전체 재생이 로컬에서 수십 초 안에 끝나게. 걸린 시간을 `[AI]` 로그 블록에 남긴다. 외부 호출 없음, DB 쓰기는 짧은 트랜잭션.
  4. **연결:** `LottoBatchService.runOnce()`에서 판정(`gradePending`) 뒤 · 전략 준비 전에 재생 갱신. `StrategyService.request`: Thompson Sampling(베타 표본, 표본용 난수는 `SecureRandom` 그대로)으로 후보 선택 → AI 켜짐이면 프롬프트(`prompts/strategy.txt`에 고른 후보 · 상위 후보 성적 · 랜덤 기대 적중률 자리 추가)로 조정 요청, 조정값이 폭을 넘으면 고른 값 그대로 · AI 꺼짐/실패면 고른 값 + `fallback=true` + `fallback_reason` 그대로 + 이유 문장은 `messages.properties` 템플릿(재생 회차 수 · 후보 적중률 · 랜덤 기대). 후보가 없을 때(`enabled: false` 포함)만 지금의 고정 기본값. L1 피드백(최근 성적)은 유지.
  5. **로그 (U-04):** 재생 시작 · 결과(게임 · 회차 수 · 후보 수 · 소요 · 1위 후보와 적중률)는 `[AI]` 여러 줄 블록, 회차별은 `debug`.
- **완료 조건:** `./gradlew build` 통과. 테스트: ① 재생이 D의 결과를 D 이전 판단에 쓰지 않음(미래 데이터 누설 없음 — 예: 조작된 이력으로 확인) ② 같은 시드 → 같은 hits/misses ③ 이어서 재생 = 처음부터 재생과 같은 결과 ④ 규칙 시대 · 격자 바뀌면 초기화 ⑤ Thompson 선택: 한 후보가 압도적이면 그 후보 ⑥ AI 꺼짐 → 고른 후보 · `fallback=true` · 템플릿 이유, AI 조정 폭 안 → 반영, 폭 밖 → 고른 값 ⑦ 후보 없음 → 기존 기본값 ⑧ 통합(Testcontainers): 배치 한 번에 상태 · 후보 행 생성, 두 번째 배치는 새 회차만.
- **필수 테스트:** 샌드박스 Gradle이 안 되면 한 번만 시도하고 보고. Claude가 빌드와 **로컬 실데이터(9게임) 재생 시간 · 결과**를 확인.
- **금지:** 프론트엔드 수정(Claude 담당), Ollama 실제 호출, "확률을 높인다" 류 문구, 하드코딩, Java 안 `@Query` 문자열, 기존 V1 마이그레이션 수정, 커밋.
- **보고:** M§7 형식.

### T-017 결과 — DONE (2026-12-07)

- Codex(PARTIAL, 샌드박스 Gradle 불가): `BanditService`(재생 · Thompson 선택, 회차별 고정 시드, window별 이력 재사용, 계산은 트랜잭션 밖 · 저장은 체크포인트 확인 후 한 트랜잭션), `BanditArm` · `BanditState` 엔티티 · 리포지토리, `V2__bandit.sql`, `PickEngine.weighted`를 이력 받는 형태로 분리, 배치에 판정 → 재생 → 전략 준비, `StrategyService` 선택 · AI 조정 폭 검사 · 템플릿 이유, yml `lotto.ai.bandit`, 테스트.
- Claude: `./gradlew build` **92/92 통과**. 리뷰 지적 없음 (미래 데이터 누설 없음 — 회차 D는 D보다 오래된 기록만, 시드 고정, 하드코딩 없음).
- **실데이터 배치 1회 (로컬, AI 꺼짐):** 전체 17초, 실패 0. 재생 시간 loto6 2,161회 1.4초 · powerball 1,442회 1.1초 · lotto645 1,253회 0.8초 · 호주 각 10회 0.05초. 후보 1250행(10게임 × 125). 1위 적중률 vs 랜덤 기대: loto6 14.28% / 13.95%, lotto645 13.80% / 13.33%, powerball 7.58% / 7.25%, megamillions 8.28% / 7.14%(174회) — 125개 중 최고값이라 기대보다 조금 높은 것이 정상(잡음). 호주는 10회뿐이라 차이가 큼(잡음).
- 새 전략: 고른 후보 + `fallback=true` + 이유 "과거 1,253회 재생에서 선택한 후보의 본번호 적중률은 13.64%였습니다. 무작위 추첨의 기대 적중률은 13.33%입니다." (`/api/korea/lotto645/recommendations` 확인).
- **Claude 직접 수정:** 화면 문구 `fallback` "기본 전략" → "AI 연결 없이 코드가 고른 전략" (이제 대부분 재생 후보라 "기본"이 틀린 말).
- 남은 것: 실제 AI 조정 경로는 Ollama 연결 후 확인(T-016과 함께).

## T-018 다국어 (ko · ja · en, 페이지마다 한 언어만) (Phase 2, U-10)

- **사용자 결정 (U-10):** `/ko` · `/ja` · `/en` 주소로 나누고, 각 페이지에는 그 언어만 보인다 — **게임 이름까지 번역** (로또6 · ロト6 · Loto 6). 출처 사이트 이름 같은 고유명사만 예외.
- **담당:** 프론트(라우팅 · 사전 · 번역 · 언어 전환) = Claude. 백엔드 = Codex (아래 T-018-B).
- **방식:** Next 16 공식 방식 — `app/[lang]/` 아래로 이동, `proxy.ts`가 언어 없는 주소를 `Accept-Language`(ja → ja, ko → ko, 그 밖 en)로 리다이렉트, 사전 `messages/{ko,ja,en}.json`(같은 키, 타입은 ko 기준). 백엔드 문구를 그대로 띄우던 곳은 바꾼다: 오류는 `code`로 사전 문구, 게임 이름 · 구매 링크 이름은 사전, AI 설명은 숫자로 화면이 만든 문장(ko 페이지만 AI가 쓴 원문도 표시).

### T-018-B 백엔드: 추천 설명용 숫자 내보내기

- **담당:** Codex (write, effort medium) → Claude 빌드 · 리뷰
- **참조:** A§6-4-0, T-017 결과, `common/service/StrategyService` · `BanditService` · `PublicLottoService`, `docs/API_CONTRACT.md`(추천 응답), `AGENTS.md` §4 · §5
- **수정 가능 파일:** `lotto-service-backend/src/main/java/com/lotto/common/`, `src/main/resources/`(새 `db/migration/V3__strategy_replay_stats.sql`), `src/test/`, `docs/API_CONTRACT.md`
- **작업 범위:** `strategy`에 `replay_draws INT NULL` · `arm_hit_rate DECIMAL(7,6) NULL` · `random_hit_rate DECIMAL(7,6) NULL` (V3). 재생 후보로 전략을 만들 때(AI 조정 여부와 무관) 세 값을 저장, 후보가 없으면 null. 추천 응답 `strategy`에 `replayDraws` · `armHitRate` · `randomHitRate`(소수, 예 0.1364) 추가. 기존 필드 · 동작은 그대로. API 계약 문서 갱신.
- **완료 조건:** `./gradlew build` 통과. 테스트: 재생 후보 선택 시 세 값 저장 · 응답 포함, 후보 없음 → null.
- **금지:** 프론트 수정, 기존 V1 · V2 수정, 하드코딩, 커밋. 샌드박스 Gradle 불가면 한 번만 시도하고 보고.
- **보고:** M§7 형식.

### T-018 결과 — DONE (2026-12-07)

- **T-018-B (Codex, PARTIAL — 샌드박스 Gradle 불가):** V3 `strategy.replay_draws` · `arm_hit_rate` · `random_hit_rate`, 재생 후보로 만든 전략에 저장, 추천 응답에 `replayDraws` · `armHitRate` · `randomHitRate`, API 계약 갱신. Claude `./gradlew build` **92/92 통과**.
- **프론트 (Claude):** `app/[lang]/` 아래로 이동(`generateStaticParams` ko · ja · en), `next/root-params`로 서버 컴포넌트가 언어를 읽음(`messages/server.ts`), 클라이언트는 `useParams`(`messages/client.ts`), `proxy.ts`가 언어 없는 주소를 `Accept-Language`로 리다이렉트(`/api` · `_next` · 정적 파일 제외). 사전 `ko` · `ja` · `en.json`(키 일치 확인, ja · en에 한글 0). 게임 이름 · 구매 링크 이름(호스트 기준)은 사전, 오류는 백엔드 한국어 문구 대신 사전 문구(`pickInvalid` · `chatRejected`, 채팅 오류는 사전 키로 보관해 연결 효과가 언어에 의존하지 않게), AI 설명은 ko 페이지만 원문 · 다른 언어는 재생 숫자로 만든 문장(숫자가 없는 옛 전략은 전략값 문장). 헤더에 언어 전환(각 언어 이름은 그 언어로, 현재 언어 밑줄).
- 확인: `tsc` · `lint` · `next build` 통과, Playwright **3/3** (ko 기존 흐름 · ja 브라우저 언어 리다이렉트 + 한글 없음 · en 한글 · 가나 없음 + 언어 전환). `/` · `/usa` → `/ja…`(Accept-Language: ja) 307 확인. 화면 `design-ref/screenshots-2026-12-07/i18n-*.png`.

## T-019 SEO: 메타 태그 · hreflang · 회차별 페이지 · sitemap (Phase 2)

- **작업 목표:** 검색으로 들어올 수 있게 — 페이지별 언어 제목 · 설명, ko · ja · en 같은 페이지 연결(hreflang), **회차별 당첨 번호 페이지**, sitemap.xml · robots.txt.
- **담당:** 프론트(메타 · 회차 페이지 · sitemap · robots) = Claude. 백엔드 = Codex (T-019-B).

### T-019-B 백엔드: 회차 하나 · 회차 날짜 목록 API

- **담당:** Codex (write, effort medium) → Claude 빌드 · 리뷰
- **참조:** `docs/API_CONTRACT.md`(`draws/latest`), `common/controller/CountryLottoController` · `common/service/PublicLottoService` · `DrawRepository`, `AGENTS.md` §4 · §5
- **수정 가능 파일:** `lotto-service-backend/src/main/java/com/lotto/common/`, `src/main/resources/application.yml`(경로) · `messages.properties`, `src/test/`, `docs/API_CONTRACT.md`
- **작업 범위:**
  1. `GET /api/{country}/{game}/draws/{drawDate}` (`yyyy-MM-dd`) → `draws/latest`와 같은 필드 + `prevDrawDate` · `nextDrawDate`(같은 게임의 바로 앞 · 뒤 회차 날짜, 없으면 null). 없는 날짜 · 형식 틀림 → 기존 오류 형식 404 / 400. 나라 · 게임 검사는 `latest`와 같게.
  2. `GET /api/{country}/{game}/draws` → `{ "game": "...", "dates": ["2026-12-05", ...] }` 최신순 전체 날짜 (sitemap용, 게임당 최대 수천 개 — 날짜만이라 한 번에). 
  3. 경로는 yml `lotto.api.path`에 (`draw-by-date` · `draw-dates`). 파생 메서드 쿼리 (앞 · 뒤 회차는 `findFirstBy…DrawDateLessThan…Desc` / `GreaterThan…Asc`, 날짜 목록은 필요한 열만 — 엔티티 전체를 수천 개 읽지 않게 프로젝션이나 named query).
  4. API 계약 문서 갱신.
- **완료 조건:** `./gradlew build` 통과. 테스트: 정상 · 앞뒤 null(첫 · 마지막 회차) · 없는 날짜 404 · 형식 400 · 다른 나라 경로 404 · 날짜 목록 최신순.
- **금지:** 프론트 수정, 기존 응답 변경, 하드코딩, Java 안 `@Query` 문자열, 커밋. 샌드박스 Gradle 불가면 한 번만 시도하고 보고.
- **보고:** M§7 형식.

### T-019 결과 — DONE (2026-12-07)

- **T-019-B (Codex, PARTIAL — 샌드박스 Gradle 불가):** `GET /api/{country}/{game}/draws/{drawDate}`(최신과 같은 필드 + `prevDrawDate` · `nextDrawDate`), `GET /api/{country}/{game}/draws`(날짜만, 최신순, 인터페이스 프로젝션), 날짜 파서는 생일 파서를 `parseDate`로 일반화해 재사용, API 계약 갱신.
- **Claude 직접 수정:** 새 통합 테스트가 1건 실패 — `jsonPath(...).value(List.of(...))`가 배열을 null로 비교(이 Spring 버전) → Hamcrest `contains`로 변경. 실제 API는 처음부터 정상(curl 확인). `./gradlew build` **93/93**.
- **프론트 (Claude):** 레이아웃 `metadataBase`(`NEXT_PUBLIC_SITE_URL`, 기본 localhost) · 제목 템플릿 `%s | 서비스 이름` · OG, 홈 · 나라 · 게임 · 회차 페이지별 제목 · 설명(언어별 사전 `seo*`), `alternates`(canonical + ko · ja · en + x-default, `src/seo.ts`). 회차 페이지 `/[lang]/[country]/[game]/draws/[date]`(경로 · 큰 번호 · 이전/다음 `rel` · 번호 만들기 버튼), 최신 결과 날짜가 회차 페이지로 연결. `sitemap.xml`(언어마다 한 줄 + alternates, 현재 26,346 주소 · 11MB — 한 파일 한도 5만 주소 · 50MB 안, 연 약 3천 주소씩 늘어 수년 뒤 `generateSitemaps`로 나눠야 함) · `robots.txt`(`/api/` 제외).
- 확인: `tsc` · `lint` · `next build` 통과, Playwright **4/4**(회차 페이지 · hreflang · 제목 · 이전 회차 이동 추가). 화면 `design-ref/screenshots-2026-12-07/seo-draw-*.png`.

### T-020 화면 다듬기 (U-12) — DONE (2026-12-07, Claude 직접 — 웹 디자인 담당)

- fallback 문구 제거(사전 `fallback` 키 삭제), 추첨기 `draw-machine.tsx` 클라이언트 컴포넌트화 — 포인터를 떼면 현재 위치(`getComputedStyle` transform)에서 Web Animations로 0.9초 + 공마다 70ms씩 늦게 가라앉음, reduced-motion이면 생략. 메인 카드 버튼을 제목 옆으로, `settings.countryLang`으로 메인 카드 · 나라 탭 링크가 나라 언어로 이동.
- 확인: `tsc` · `lint` · `next build`, Playwright 4/4(한국어 시나리오를 미국 → `/en/usa` → 한국어 전환으로 수정), 가라앉는 중간 화면 캡처로 확인.

## T-021 운영 배포 준비: 컨테이너 · compose · 백업/복원 스크립트 (U-13)

- **작업 목표:** `docs/DEPLOY.md` §9 1~6. 맥 Docker에서 운영 구성(`compose.prod.yml`)을 그대로 띄워 health · 번호 생성 · 채팅(IP 제한) · 백업 → 빈 DB 복원까지 확인한다. 미니 PC 설치 · Cloudflare 설정 · main 병합은 범위 밖 (사용자 승인 후).
- **담당:** Codex (write, effort medium) → Claude 빌드 · 리뷰 · Docker 실행 확인 (Codex 샌드박스는 Docker · 네트워크 불가, T-003).
- **참조:** `docs/DEPLOY.md` §1 · §4 · §5 · §6 · §7 · §9, `AGENTS.md` §4 · §5, `common/chat/ChatHandler.java`(`remoteIp` shortcut), 프론트 `src/settings.ts`(`chatUrl`) · `src/backend-url.ts` · `next.config.ts`.
- **수정 가능 파일:** `lotto-service-backend/src/main/java/com/lotto/common/chat/` · `common/properties/`, `src/main/resources/application.yml`(chat), `src/test/`, `lotto-service-backend/Dockerfile` · `.dockerignore`, `lotto-service-frontend/Dockerfile` · `.dockerignore` · `next.config.ts` · `src/settings.ts` · `src/components/chat-panel.tsx`(주소 사용부만), `deploy/`(새 폴더).
- **작업 범위:**
  1. **채팅 실제 IP:** `lotto.chat.trusted-proxies`(CIDR 목록, 기본 빈 목록 = 헤더 무시, env `CHAT_TRUSTED_PROXIES`). 직접 연결 주소가 목록 안일 때만 `CF-Connecting-IP`(헤더 이름도 설정값)를 쓰고, 헤더가 없거나 IP 형식이 아니면 직접 주소. `shortcut:` 주석 제거. 테스트: 신뢰 프록시 + 헤더 → 헤더 IP로 제한 · 차단, 신뢰 안 하는 주소 + 헤더 → 헤더 무시, 잘못된 헤더 값 → 직접 주소.
  2. **채팅 WebSocket 주소:** `NEXT_PUBLIC_CHAT_WS_URL` 없으면 브라우저 현재 주소(`https:` → `wss:`, 그 외 `ws:`) + 채팅 경로. 서버 렌더링 중에는 계산하지 않는다(브라우저에서만).
  3. `next.config.ts` `output: "standalone"`.
  4. **Dockerfile 2개:** 멀티 스테이지, root 아닌 사용자.
     - 백엔드: Gradle wrapper로 `bootJar`(테스트 제외 — Testcontainers는 빌드 컨테이너에서 못 돈다) → JRE 17. `JAVA_TOOL_OPTIONS=-Xmx768m`. healthcheck용 도구가 필요하면 최소로.
     - 프론트: `next build` → standalone 실행. **빌드 인자** `BACKEND_URL`(rewrites가 빌드 때 고정) · `NEXT_PUBLIC_SITE_URL`.
  5. **`deploy/`:**
     - `compose.prod.yml`: `mysql:8.4`(이름 있는 볼륨, `--innodb-buffer-pool-size=256M`, `TZ=Asia/Seoul`, 앱 계정 = `MYSQL_USER`/`MYSQL_PASSWORD`, root 따로, 포트 열지 않음) · backend · frontend · cloudflared(`TUNNEL_TOKEN`). healthcheck 전부, `restart: unless-stopped`, 로그 `json-file` 10m × 5, 공개 포트는 `127.0.0.1:`만. **`container_name` 쓰지 않음**(맥 개발 `lotto-mysql`과 충돌). 이미지 태그 `${IMAGE_TAG}`. 내부망 서브넷 고정 + **cloudflared 고정 IP** → `CHAT_TRUSTED_PROXIES`는 그 IP 하나(/32). 맥 확인 때는 cloudflared 없이 `up mysql backend frontend`.
     - `.env.prod`: 비밀값 없는 운영 값(§5 표). 도메인 미정 값은 주석으로 표시. 비밀 키 목록은 README에.
     - `deploy.ps1`: `git pull`(main만, 다른 브랜치면 중단) → 커밋 해시 태그로 build → up → health(최대 3분, `docker compose ps` 상태) → 실패 시 직전 태그(`deploy/.last-tag`, Git 제외)로 복귀 + Slack(`SLACK_WEBHOOK_URL`, URL은 출력 · 로그 금지).
     - `backup.ps1`: 컨테이너 안에서 `mysqldump --single-transaction --routines lotto | gzip` → `BACKUP_DIR`로 복사(`lotto-yyyyMMdd-HHmm.sql.gz`), 30일 지난 파일 삭제. 비밀번호는 컨테이너 env로만 (명령줄 · 출력에 노출 금지).
     - `restore.ps1`: 수동. 인자로 파일 지정(없으면 `BACKUP_DIR` 최신). backend 정지 → `lotto` 스키마의 모든 테이블 행 수 확인, **하나라도 행이 있으면 중단** → 복원 → backend 시작 → health.
     - `README.md`(한국어): 준비 · 첫 배포 · 업데이트 · 백업 등록(작업 스케줄러 04:30) · 복원 절차, `.env.secret` 키 목록(`DB_PASSWORD` · `MYSQL_ROOT_PASSWORD` · `ADMIN_TOKEN` · `SLACK_WEBHOOK_URL` · `CLOUDFLARE_TUNNEL_TOKEN`).
     - compose 명령은 `--env-file .env.prod --env-file .env.secret`. 스크립트는 pwsh 7 기준(맥에서도 실행 가능하게 경로는 `Join-Path`).
  6. 운영 프로필(`application-prod.yml`)은 바꾸지 않는다 — compose `env_file`로 동작하는지 Claude가 확인.
- **완료 조건:** `./gradlew build` 통과(IP 테스트 포함). 맥 Docker: 이미지 2개 빌드, `compose.prod.yml`로 mysql · backend · frontend healthy, 번호 생성 · 채팅 · 신뢰 프록시 IP 제한 확인, `backup.ps1` → 빈 DB에 `restore.ps1` 복원(행 수 일치), 데이터 있는 DB에는 복원 거부. pwsh가 없으면 PARTIAL.
- **금지:** `*.example` 파일, 비밀값 · 덤프 커밋, `.env.secret` 수정, 화면 디자인 변경, 하드코딩(경로 · 헤더 이름 · CIDR은 설정값), 커밋. 샌드박스 Gradle · Docker 불가면 한 번만 시도하고 보고.
- **보고:** M§7 형식.

### T-021 결과 — PARTIAL (2026-12-07): 코드 · 파일 완료, 실행 확인은 미니 PC에서

- **Codex 구현:** `ChatClientIp`(신뢰 CIDR `CHAT_TRUSTED_PROXIES`에서 온 연결만 `CF-Connecting-IP`, 헤더 이름 설정값, shortcut 제거, 테스트 4개), `chatUrl(location)`(env 없으면 현재 주소, https → wss) + 로컬 개발용 `/ws/chat` rewrite(운영은 cloudflared가 `/ws`를 백엔드로 직접), `output: "standalone"`, Dockerfile 2개(비root, 백엔드 `-Xmx768m` · 프론트 빌드 인자), `deploy/`(compose · `.env.prod` · `common.ps1` · deploy/backup/restore.ps1 · README).
- **Claude 리뷰 · 수정:** compose 프로젝트 이름 `lotto-prod` 고정. DEPLOY.md 불일치 3건은 문서 커밋에서 정리. `.gitignore`에 `*.sql.gz` · `deploy/.last-tag`.
- **확인한 것:** `./gradlew build` **97/97**, `tsc` · `lint` · `next build`(standalone `server.js` 생성), `docker compose config` 통과, **운영 이미지 2개 Docker 빌드 성공**(확인 뒤 삭제).
- **안 한 것 (사용자 결정 "맥에서는 운영을 띄우지 않아도 괜찮아"):** 맥에서 compose 기동 · health · 번호 생성 · 채팅 IP 제한 · `backup.ps1` → 빈 DB `restore.ps1`. 맥에 pwsh 없음. → **DEPLOY §10 4~5단계에서 미니 PC로 처음 확인**한다 (README 절차대로).

### T-021 결과 — DONE (2026-12-08): 미니 PC 첫 운영 배포

- **배포:** `deploy.ps1` → `d2408cb` 이미지 빌드, mysql · backend · frontend · cloudflared 모두 healthy. `deploy/.last-tag` 기록.
- **복원:** 백엔드가 처음 뜨며 만든 행(Flyway 3 · `ai_status` 1)이 있어 `restore.ps1`이 거부 → 백업과 Flyway V1~V3 체크섬 일치 확인 후 사용자 승인으로 `lotto` DB를 비우고 `restore.ps1` 실행. 결과: loto6 2,161 · loto7 706 · lotto645 1,253 · MM 2,563 · PB 2,034 · 호주 5게임 각 10, pick 147 · strategy 11. 백엔드 Flyway 검증 통과.
- **외부 확인:** `/ko` · `/ja` · `/en` · `robots.txt` · `sitemap.xml` 200, `/api/games` · `/api/korea/lotto645/draws/latest`(1253회) 정상, `/ws/chat`은 프론트로(백엔드 미노출), `/api/actuator` · `/api/v3/api-docs` 404.
- **보안 점검:** 호스트에 열린 앱 포트는 `127.0.0.1:3000` · `127.0.0.1:8080`뿐, MySQL은 호스트 포트 없음, 응답 헤더에 원본 IP 없음(`Server: cloudflare`). 단 **Ollama가 `0.0.0.0:11434`에 떠 있고 Windows 방화벽에 `ollama.exe` 공용 프로필 전체 허용 규칙 2개** → 같은 Wi-Fi에서 인증 없이 접근 가능. 'Ollama - Tailscale only' 규칙만 남길 것.
- **남은 것 (DEPLOY §7-4 · §10):** WAF `/api/admin` 차단(현재 외부에서 401 — 토큰만으로 보호), Rate limiting, Always Use HTTPS(현재 http 200), Ollama 방화벽 정리, 재부팅 시험, 21:00 배치 확인, `BACKUP_DIR`을 Google Drive 경로로.

## T-022 화면 다듬기: 한 줄 표시 · 게임 이름 원어 (U-15) — DONE (2026-12-08, Claude 직접)

- 메인 카드 "나라 페이지로" 버튼은 언어와 관계없이 한 줄 (`white-space: nowrap`).
- 메인 카드 번호: 보너스를 뺀 본번호는 한 줄 (`.country-games .slip-group` nowrap, 간격 4px). 4칸 배치에선 7개가 카드 밖으로 넘쳐서 카드 최소 폭 280 → 400px (데스크톱 2×2).
- 나라 페이지 게임 선택 탭은 화면 언어와 관계없이 그 나라 말(백엔드 `name`)로, `lang` 속성 표시.
- 확인: `tsc` · `lint` 통과. 운영 API로 띄운 dev 서버에서 1280 · 1024 · 390 · 360px × en · ja — 버튼 높이 32px(한 줄), 본번호 그룹 모두 한 줄, 카드 밖으로 넘친 공 · 버튼 없음. `/ko/australia` 탭 영어 표시.

## T-023 AI 설명문 번역 저장 + 관리자 수동 배치 (U-15)

- **번역:** 전략 설명(`reason`, 한국어)을 만든 직후 같은 Ollama(4b)로 ja · en 번역 → `strategy`에 저장(Flyway 새 버전). 실패하면 비워두고 다음 배치에서 다시 시도. 화면은 번역이 있으면 그 언어로, 없으면 지금처럼 숫자로 만든 문장.
- **수동 배치:** `POST /api/admin/batch` (기존 관리자 토큰). 수집 → 집계 → 다음 회차 전략 준비. 이미 있는 다음 회차 전략은 가중치 · 번호는 그대로 두고 **설명문과 번역만 새로 만든다**(사용자 결정). Cloudflare 응답 제한(100초) 때문에 비동기 202, 실행 중이면 409. 21:00 배치와 겹치지 않게 한다.

### T-023 결과 — DONE (2026-12-08)

- **Codex 구현:** V4(`reason_ja` · `reason_en` VARCHAR(600)), `OllamaClient#translate` · `#explain`(JSON 스키마 강제, 실패 시 빈 값), `prompts/translate.txt` · `explain.txt`, `StrategyService#prepareNext(game, refreshExplanation)` — 트랜잭션 밖에서 호출 후 설명 필드만 갱신, `LottoBatchService` 실행 가드(`AtomicBoolean`) 하나로 정기 · 수동 공유, `POST /api/admin/batch` 202 / 409, 추천 API `reasonJa` · `reasonEn`, 화면은 번역 있으면 사용.
- **확인:** `./gradlew build` **102/102**. 로컬 DB V4 적용. 미니 PC 4b로 수동 배치: 토큰 없음 401 · 첫 호출 202 · 중복 409, AI 호출 27번 실패 0, **전체 14분 26초(호출당 약 30초)**. 다음 회차 전략 10개 모두 ja · en 저장, `/ja` · `/en` · `/ko` 화면에 각 언어 설명 표시.
- **남은 점:** 4b 설명이 가끔 사실과 다른 문장을 만든다(예: "추가번호는 최근 10회 패턴으로 선택"), 일본어는 본번호를 `当選番号`로 옮기기도 함 → 프롬프트 다듬기 후보.

## T-024 배치 결과 Slack 알림 (U-16) — DONE (2026-12-08)

- **요구 (사용자):** 매일 도는 배치가 끝나면 Slack으로 알린다. 모든 데이터를 잘 받았는지, 중간에 에러가 났는지.
- **범위:** `LottoBatchService#run` 끝(성공 · 실패 · 중단 모두, `finally`)에 요약 한 통. 기존 `SlackWebhookClient`(`SLACK_WEBHOOK_URL`) 사용, 기존 개별 알림(`notify.failure` · `delay` · `recovery` · `ai-failure`)은 그대로 둔다. 정기 · 수동 배치 모두.
- **내용:** 머리줄(정기/수동 · 완료/중단 · 소요 · 문제 건수) / 수집(게임별 새 회차 · 변화 없음 · 실패와 원인, `CollectService.collect` 결과) / 전략(게임별 다음 회차 · AI 또는 대체와 이유 · 번역 ja·en 유무, `prepareNext` 반환값) / 문제 목록(수집 실패, 배치 중단 예외, replay · prepareNext 실패 — 게임 이름과 한 줄 원인). 문제 없으면 짧게.
- **규칙:** 문구는 `messages.properties`(`notify.batch.*`), 게임 이름은 설정의 `name`. Slack 전송 실패가 배치를 실패시키지 않는다. 웹훅 URL · 토큰은 로그 금지. `[NOTIFY]` 로그 블록. 
- **수정 가능 파일:** `LottoBatchService.java`, `notify/` 패키지, `messages.properties`, `LottoBatchServiceTest.java`(+ 새 테스트). 프론트엔드 금지.
- **완료 조건:** 단위 테스트 — 정상 · 수집 실패 · 전략 대체 · 배치 중단(예외) 때 요약 내용, Slack 실패해도 배치 결과 영향 없음. 빌드는 Claude가 실행.

### T-024 결과 — DONE (2026-12-08)

- **Codex 구현:** `notify/BatchAlertService`(요약 문구 조립 · 전송, 외부 예외는 클래스 이름만), `LottoBatchService`가 `finally`에서 수집 결과 · 전략 · 실패 목록을 넘김, `notify.batch.*` 22개 키, 테스트 6개.
- **Claude 직접 수정 (리뷰 지적의 작은 수정):** 생성자 2개(알림 `null` 허용) → 1개로 합치고 `LottoApplicationTest`에 mock 전달. 소요 시간 ms → 초.
- **확인:** `./gradlew build` **107/107**. 로컬에서 정기 배치를 cron 1회로 실행 → 7.6초 완료, Slack 전송 `SENT`(실제 웹훅).
- **변경 (2026-12-08, U-16 보완):** 사용자 요청으로 Slack 요약에서 "다음 회차 전략" 부분 삭제 — 수집 결과와 문제 목록(수집 실패 · 재생 · 전략 준비 실패 · 배치 중단)만. Claude 직접 수정(구역 삭제뿐인 작은 변경). 107/107.

## T-025 AI 제안이 후보와 멀 때 설명도 AI로 — TODO (보류, 2026-12-08 사용자 결정 "추후 수정")

- 지금은 AI 제안이 고른 후보와 ±0.1 · ±5회를 넘으면 설명이 코드 문장(`ai.strategy.bandit`)이 된다. `explain` 프롬프트로 확정 가중치를 AI가 설명하게 바꾸는 안. 회차 변경 시 전략당 AI 호출 +1(~30초).

## T-026 CI/CD 문서 + 배포 후 이미지 정리 (U-17) — PARTIAL (2026-12-08, Claude 직접)

- `docs/CICD.md`(Jenkins 흐름 · 체크리스트 · Pipeline 예), `deploy/README.md` 링크.
- `deploy.ps1` `Remove-LottoOldImages`: 배포 성공 후 `lotto-backend` · `lotto-frontend`에서 이번 · 직전 태그만 남기고 삭제, 7일 지난 빌드 캐시 삭제, 실패는 경고만. Claude 직접 수정 — 배포 스크립트 15줄, Codex 샌드박스 · 맥 모두 pwsh 실행 불가라 위임 이득 없음.
- 확인: Docker의 PowerShell로 `deploy.ps1` · `backup.ps1` · `common.ps1` 문법 검사 0 오류. **실제 삭제 동작은 미확인**(맥 에뮬레이션에서 pwsh 충돌) → 미니 PC 첫 배포 때 확인.

## T-027 Jenkins 배포 단계를 Groovy로 옮길지 — DONE (2026-12-10 결정 → T-029)

- 선택지: ① 지금처럼 `deploy.ps1` 하나 호출 ② Jenkins 단계로 분리(Pull · Build · Switch · Health · Record, `post failure` 복귀). 장단점은 `docs/CICD.md` §7. 결정 전에는 손대지 않는다.
- **결정 (2026-12-10, U-18):** **Jenkins 파이프라인이 컨테이너까지 직접 만든다**(로컬 스크립트 호출 아님, 사용자 명시). `deploy.ps1` · `Jenkinsfile` 모두 git, `deploy.ps1`은 예비. 복귀 로직은 블루-그린으로 다시 만든다 → T-029.

## T-028 Jenkins 설치 · 폴링 · 운영 매뉴얼 (U-17) — PARTIAL (2026-12-09, Claude 직접)

- `docs/JENKINS.md`: 미니 PC(Windows) 사전 설치(JDK 21 · PowerShell 7 ZIP — 7.7부터 MSI 없음), Jenkins 서비스(`Park Woong` 계정, **8090** — 8080은 backend, `127.0.0.1`만), 점검 작업 `lotto-preflight`, 배포 작업 `lotto-deploy` 최종 Pipeline, 폴링 등록 확인, 실패 대응 · 수동 복귀. `docs/CICD.md`는 최종본을 JENKINS.md로 참조. 문서만이라 Claude 직접 작성.
- 미니 PC에서 확인한 것: 8080 사용 중(backend), `pwsh`는 Store판만, Java 없음, `BACKUP_DIR`은 사용자 환경 변수 `C:\lotto-backup`(비어 있음)이 `.env.prod`보다 우선, **04:30 백업 작업 미등록**. 점검 작업의 `bat` 명령은 같은 계정의 cmd에서 실행해 출력 확인(Jenkins 밖).
- **미확인:** Jenkins 설치 · 서비스 계정에서의 실행 · 폴링 등록 · 다음 실행 시각 — 설치하며 JENKINS.md §8 체크리스트로 확인.

## T-029 블루-그린 무중단 배포 + Caddy proxy + Jenkinsfile (U-18) — PARTIAL (2026-12-10, Claude 직접, 운영 반영됨 · Cloudflare 경로 남음)

- **요구 (사용자):** 배포는 Jenkins로. `deploy.ps1` · `Jenkinsfile`은 git에서 받는다(예비). 기존 컨테이너를 살려 둔 채 새 컨테이너를 띄워 문제가 없으면 기존을 내리고, 문제가 있으면 새 것을 내린다(무중단). Java 코드가 필요한 것(ShedLock · 마이그레이션 규칙 자동화)은 나중에 개발 서버에서 먼저.
- **Claude 직접 수정 이유:** 사용자가 Claude 구현을 요청. 배포 스크립트 · compose · Caddy · Jenkinsfile만이고(애플리케이션 코드 없음), Codex 샌드박스는 Docker · pwsh 실행이 막혀 검증할 수 없다.
- **구현:**
  - `deploy/compose.prod.yml`: `backend-blue/green` · `frontend-blue/green`(profiles), 프론트는 같은 색 백엔드에 직접(`BACKEND_URL`), `proxy`(Caddy, `PROXY_IP`, 127.0.0.1:8080 · 3000, 별칭 `backend` · `frontend`), cloudflared는 proxy healthy 뒤. `CHAT_TRUSTED_PROXIES`에 proxy IP 추가.
  - `deploy/proxy/Caddyfile`: `:80`(Tunnel) `/api/admin` 403 · `/ws` 404 · `/api/*` → 백엔드 · 나머지 → 프론트, `:8080` · `:3000`. 운영 색은 `active.caddy`(git 제외) → `caddy reload`로 전환.
  - `deploy/deploy.ps1`: 쉬는 색 빌드 · 기동 · healthy → proxy 전환 → proxy 경유 확인(실패 시 즉시 되돌림) → 기록 → 기존 색 정지. 전환 전 실패는 새 색 로그 출력 후 삭제(운영 영향 없음) + Slack. `-Rollback`. 배포 금지 시간 `DEPLOY_BLOCKED_WINDOWS`. 이전 구성(backend · frontend) → 블루-그린 자동 전환. 이미지 정리는 운영 · 대기 · 사용 중 태그 유지.
  - `deploy/common.ps1`: 색 · proxy · 시간대 함수, `$compose`에 두 profile. `restore.ps1`: 운영 색 백엔드.
  - `Jenkinsfile` (**배포 본체**, 사용자: 로컬 스크립트 실행이 아니라 파이프라인이 컨테이너까지): `ACTION`(DEPLOY · ROLLBACK · DETECT_ONLY), Sync · Plan · Backup · Build · Start · Switch · Finish · Slack. docker compose를 직접 부르고(`up --wait`), proxy 파일은 `writeFile`, post에서 실패 · 중단 정리(proxy 되돌림 · 새 색 로그 · 삭제) 후 Slack(웹훅은 `.env.secret`). 실행 잠금은 Plan에서 확인 + 금지 시간 `03:50-04:40`(04:30 백업).
  - `deploy.ps1`: 같은 흐름의 예비(Jenkins 고장 시).
  - 문서: CICD(전면) · JENKINS §5 · §7 · §8 · DEPLOY §5 · §6 · §7 · deploy/README.
- **확인 (미니 PC, 별도 프로젝트 `lotto-bgtest`, 운영과 네트워크 · 포트 · DB 분리, Tunnel · Slack 없음):** pwsh 문법 0 오류. 이전 구성 → blue 전환 1.5초 끊김(한 번뿐). blue → green 배포 83회 · 복귀 71회 · 프론트 healthy 실패 353회 요청 모두 실패 0, 실패 때 운영 색 그대로 · 종료 코드 1. `:80` `/api/admin` 403 · `/ws` 404 · `/api/games` 200. 별칭 `backend:8080` · `frontend:3000` 동작. `backup.ps1` 완료 · `restore.ps1` 거부 후 운영 색 재시작. 처음 시험에서 Caddy 지시어 순서 때문에 `/api/admin` 차단이 안 되던 것을 `route`로 고침.
- **확인 2 — 실제 Jenkins (2026-12-10):** 사용자 지적(로컬 스크립트가 아니라 파이프라인이 컨테이너까지)에 따라 `Jenkinsfile`을 docker compose 직접 방식으로 다시 씀. 같은 내용을 테스트 작업 `lotto-bgtest-deploy`(경로 `C:\lotto-bgtest` · 프로젝트만 바꾼 화면 스크립트, 시각 트리거)로 실행: 이전 구성 → blue SUCCESS(약 3초 끊김), blue → green SUCCESS(요청 271회 실패 0), ROLLBACK SUCCESS(192회 실패 0), 프론트 healthy 실패 FAILURE → 새 색 로그 출력 · 삭제, 운영 그대로(355회 실패 0), Slack 전송. Sandbox 승인 요구 없음. 시험 뒤 테스트 작업 · 스택 · 이미지 · 폴더 삭제. 발견: 빌드 중 `build.xml`을 다른 프로세스가 열면 Jenkins가 저장 못 해 빌드 실패(Windows 잠금).
- **운영 반영 (2026-12-10 15:44, 사용자 승인):** dev → main fast-forward(`c5a0078..6b6c516`) → `lotto-deploy`를 SCM(`Jenkinsfile`, main)으로 전환(이전 설정 `config.xml.bak-20261210-inline`) → 빌드 #2 SUCCESS: 이전 구성 → blue(`6b6c516`), Flyway V4 적용, Slack 전송. 0.5초 간격 측정에서 내부 요청 1회(000) · 외부 1회(502)만 실패 — 첫 전환 끊김 약 1초 이내. cloudflared는 다시 만들어지지 않음. 외부 `/api/admin`은 아직 401(Cloudflare 경로가 이전 경로라 proxy `:80` 차단을 안 거침). 이전 이미지 `d2408cb`는 정리로 삭제됨(대기 색 없음 → 다음 배포 전까지 ROLLBACK 불가). 시각 트리거로 첫 빌드를 시작했고 첫 실행에서 `Jenkinsfile` 트리거(폴링)로 교체됨을 확인.
- **남은 것:** Cloudflare 경로 `http://proxy:80` 전환(사용자), Jenkins 작업 SCM 전환(main 병합 때, CICD §5). ShedLock · 마이그레이션 규칙 → Q-06.

## T-030 AdSense 스크립트 + 광고 칸 (U-19) — PARTIAL (2026-12-25, Claude 직접)

- 화면 배치라 디자인 담당(Claude) 직접. 모든 페이지 `<head>`에 스크립트, `public/ads.txt`, 본문 밖 오른쪽 160×600 칸(창 폭 1280px 이상, 스크롤을 따라옴) + 페이지 맨 아래 칸(모든 폭), 모두 `ad-slot.tsx`.
- 설정: `deploy/.env.prod` `NEXT_PUBLIC_ADSENSE_CLIENT` · `NEXT_PUBLIC_ADSENSE_SLOT`(빌드 인자). 비어 있으면 각각 스크립트 · 칸을 넣지 않는다.
- 확인: `tsc` · `lint` · `next build`, `tests/ads.spec.ts` 12/12(ko · ja · en, 네 나라), 기존 테스트 중 읽기만 하는 3/3(운영 API). 슬롯 없는 운영 설정 이미지: 스크립트 · ads.txt 있음, 칸 없음. 번호 생성 테스트는 운영 DB에 쓰므로 실행 안 함. 실제 광고 노출은 미확인.
- **남은 것:** 승인 뒤 오른쪽 칸 켜기(`layout.tsx` 주석 + `ads.spec.ts` `test.skip` 해제), 광고 단위 ID(사용자) → `NEXT_PUBLIC_ADSENSE_SLOT`, 쿠키 동의(CMP) (A§10).

## T-031 개인정보처리방침 페이지 (U-20) — DONE (2026-12-25, Claude 직접)

- `/[lang]/privacy`(ko · ja · en), 푸터 링크, sitemap. 문구는 `messages/*.json` `privacy`.
- 코드로 확인한 사실만 적음: 이름은 계산에만 쓰고 저장 · 로깅 안 함, 번호 21일 보관(`retention.pick-days`) · 백업 30일, 자체 쿠키 없음, 채팅은 운영에서 닫힘(`/ws` 404). **채팅을 다시 열거나 보관 기간 · 분석 도구를 바꾸면 방침도 고친다.**
- 확인: `tests/privacy.spec.ts` 1/1, 광고 · 기존 읽기 테스트 15/15.
- 남은 것: 문의 이메일(사용자), 나라별 법률 검토는 안 함.
