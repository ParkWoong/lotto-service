# TASKS

상태: TODO | IN_PROGRESS | DONE | PARTIAL | BLOCKED | FAILED
지시 · 보고 형식: M§7. T-003 이후 블록은 선행 Task 결과를 보고 Claude가 쓴다 (확인 전 확정 금지).

| ID | 제목 | 담당 | 상태 | 선행 |
|---|---|---|---|---|
| T-000 | 환경 점검 (STEP 0) | Claude | DONE | - |
| T-001 | 하네스 구성 (STEP 1) | Claude | DONE | T-000 |
| T-002 | DB · API 계약 · 게임 규칙 · FLOW 설계 (STEP 2) | Claude | DONE | T-001 |
| T-003 | 백엔드 골격 (STEP 3) | Codex | TODO | T-002 |
| T-004 | 공통 엔진: 생성 · 판정 · 대상 회차 (STEP 4) | Codex | TODO | T-003 |
| T-005 | 수집: 일본 · 미국 + 백필 + 관리자 API (STEP 5) | Codex | TODO | T-004 |
| T-006 | 집계 · 보관 · AI 전략 · L1 · 스케줄러 (STEP 6) | Codex | TODO | T-005 |
| T-007 | Slack 알림 · 채팅 · 나라별 API · Swagger (STEP 7) | Codex | TODO | T-006 |
| T-008 | 프론트엔드 기능 위주 기본 화면 (STEP 8) | Codex | TODO | T-007 |
| T-009 | 통합 검증 · README · FLOW 갱신 · Phase 1 보고 (STEP 9) | Codex 검증 · Claude 보고 | TODO | 전체 |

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
