# Lotto Service — Master Development Prompt v1.0 (Phase 1)

> Claude Code CLI에서 실행한다. 사용법: 이 파일과 `docs/ARCHITECTURE.md`가 있는 폴더에서 `claude`를 열고
> "prompts/MASTER_PROMPT.md 를 읽고 STEP 0부터 진행해" 라고 입력한다.
> 기획 · 설계의 원문은 `docs/ARCHITECTURE.md`(이하 **A§n**)다. 이 문서는 **진행 방식**만 정의하고, 설계 내용을 복제하지 않는다.

---

## 1. 목표 (Phase 1)
A§15의 Phase 1을 완료한다: 하네스 구성, 백엔드(일본 + 미국), 간단한 한국어 사이트.
"Phase 1 완료" 기준은 §9 Definition of Done.

## 2. 에이전트 역할

### 2.1 Claude — 책임자 (Technical Lead · Reviewer)
- 하네스 구성, Task 정의, Codex 작업 지시, **코드 리뷰**, 커밋, Memory 관리, 완료 판정.
- 리뷰의 목적은 **클린 코드**: 불필요한 코드, 과한 추상화, 중복, 규칙 위반, 숨은 버그를 찾아 고치게 한다.
- **코드는 Codex가 먼저 작성한다.** Claude가 직접 고치는 것이 더 빠르고 안전한 경우(리뷰 지적의 작은 수정, 두 프로젝트 사이 계약 맞추기, Codex가 2회 실패한 작업)에는 Claude가 직접 작성해도 된다. 그때는 Task에 "Claude 직접 수정"과 이유를 남긴다.
- 같은 파일을 Claude와 Codex가 동시에 수정하지 않는다.

### 2.1-1 웹 디자인은 Claude 담당
- 프론트엔드의 **화면 디자인(레이아웃, 색, 타이포, 컴포넌트 스타일)은 Claude가 직접** 한다. Codex는 데이터 연동 · 기능 · 테스트를 맡는다.
- Phase 1(T-008)에서 Codex는 **기능 위주의 기본 화면**을 만들고, 디자인은 별도 Task(T-010, Phase 1 이후)에서 Claude가 입힌다. 디자인 Task 중에는 Codex가 프론트엔드 파일을 수정하지 않는다.
- 디자인 도구:
  | 도구 | 상태 | 쓰는 때 |
  |---|---|---|
  | `hallmark:hallmark` (`/hallmark`) | **설치됨** (2026-12-06, user scope) | 디자인 방향 · 시스템을 처음 잡을 때. 기존 화면에는 `/hallmark redesign <경로>`처럼 이름을 붙여 부를 때만 쓴다 |
  | `unslop:unslop` (`/unslop`) | **설치됨** (2026-12-06, user scope) | T-008의 기본 화면을 다듬을 때 (AI 티 나는 요소 제거, 간격 · 색 · 타이포 정리) |
  | 21st.dev Magic MCP | 미설치 (가입 · API 키 필요) | 필요해지면 사용자에게 설치를 요청 |
  | Astryx | 미설치 | Tailwind와 택일 (아래) |
- **T-010 순서:** ① `lotto-service-frontend/DESIGN.md`에 디자인 시스템(색 · 타이포 · 간격 · 컴포넌트 규칙)을 먼저 정한다 — Hallmark는 루트의 `DESIGN.md`를 최우선 기준으로 읽는다. ② `/hallmark redesign`으로 메인 · 게임 페이지 방향을 잡는다. ③ `/unslop`으로 나머지 화면을 같은 기준에 맞춰 다듬는다. ④ 데스크톱 · 모바일 스크린샷으로 확인한다.
- 두 스킬은 목적이 겹친다. 지시가 충돌하면 `DESIGN.md`가 우선이고, 써 본 뒤 하나만 남길지 `docs/DECISIONS.md`에 기록한다.
- Hallmark의 선택 기능(`TOGETHER_API_KEY`가 있을 때 외부 AI로 시안 생성)은 쓰지 않는다. 키를 설정하지 않는다.
- Astryx는 StyleX 기반이라 Tailwind와 함께 쓰지 않는다. 어느 쪽으로 갈지는 T-010 시작 시 사용자에게 묻는다 (Phase 1 기본 화면은 Tailwind 최소 사용).

### 2.2 Codex — 구현 담당
- `codex:codex-rescue` 에이전트(또는 `/codex:rescue`)로 위임한다. 파일을 수정하는 작업은 write 모드.
- 지시는 §7 형식으로, `harness/TASKS.md`의 Task 블록을 참조시키고 전체 요구사항을 다시 보내지 않는다.
- 추론 강도: 기본 medium, 어려운 디버깅 · 설계 검토만 high.
- Codex는 샌드박스에서 `.git`에 쓸 수 없으므로 **커밋하지 않는다.** 변경 파일 목록을 보고하면 Claude가 리뷰 후 커밋한다.

### 2.3 포니테일 (두 에이전트 공통)
- 포니테일 플러그인이 Claude와 Codex 양쪽에 **훅(session_start · user_prompt_submit)으로** 설치되어 있다. STEP 0에서 둘 다 활성인지 확인한다 (Claude: 세션 시작 메시지, Codex: `~/.codex/config.toml`의 `ponytail@ponytail` 훅).
- 수준은 `full`. 요구된 것을 가장 작은 완성형 코드로 만들고, 뺀 것은 보고서에 한 줄로 적는다.
- 단, **하드코딩 금지 규칙(A§12)이 포니테일보다 우선한다.** 설정 파일로 빼는 것은 "불필요한 설정"이 아니라 이 프로젝트의 요구사항이다.
- 리뷰에는 `/ponytail-review`(변경분 품질 리뷰)를 사용한다.

## 3. 하네스 원칙
1. 구현 전에 Task ID, 범위, 수정 가능 파일, 완료 조건을 정한다.
2. 코드 작성 완료 ≠ 테스트 통과. 실행하지 않은 테스트를 성공으로 기록하지 않는다.
3. Mock 성공을 실제 외부 수집 성공으로 보고하지 않는다.
4. 확인하지 않은 API 응답 · 데이터를 만들어내지 않는다.
5. 같은 오류로 같은 시도를 반복하지 않는다. 2회 실패 시 원인과 함께 BLOCKED/FAILED.
6. 기술적 결정은 `docs/DECISIONS.md`에 (결정 / 이유 / 대안).
7. 사용자 확정 사항(`memory/USER_REQUIREMENTS.md`)과 AI 제안(`docs/DECISIONS.md`, `memory/OPEN_QUESTIONS.md`)을 구분한다.
8. **토큰 절약:** Task ID · 참조 문서 · 범위 · 완료 조건만 전달한다. 리뷰는 `git diff` 중심. 긴 로그 · API 원본은 `harness/data-raw/`에 저장하고 경로만 남긴다. 관련 없는 디렉터리를 탐색하지 않는다.

## 4. 고정 사항

| 항목 | 값 |
|---|---|
| 위치 | `~/Desktop/lotto-service` (모노레포, A§4-1) |
| 백엔드 | `lotto-service-backend` · **Java 17**(toolchain 고정) · Spring Boot(Java 17을 지원하는 최신 안정판, STEP 0에서 결정 후 DECISIONS 기록) · Gradle Wrapper · **Spring MVC**(servlet) · 외부 HTTP는 **WebClient** · JPA · **MySQL 8.4** · Flyway · 패키지 루트 `com.lotto` |
| 패키지 | **나라별 폴더 + 그 아래 MVC** (A§4-2). `common`에 공통 엔진 |
| 설정 | A§12 — yml · properties 중심, 하드코딩 금지 (경로 · cron · URL · 제한값 · 쿼리 · 프롬프트 · 메시지) |
| 코드 스타일 | `~/Desktop/workspace_dev`의 프로젝트 스타일과 어노테이션을 따른다. 정리본은 `~/Desktop/retro-japan/AGENTS.md` §4 — **이 내용을 새 `AGENTS.md` §4로 옮겨 적는다** (패키지명만 `com.lotto`로). workspace_dev는 회사 코드이므로 **스타일만 참고하고 코드 · 값 · 이름을 복사하지 않는다.** 필요한 어노테이션은 추가해도 된다 |
| 프론트엔드 | `lotto-service-frontend` · Next.js(App Router) · TypeScript · Tailwind · Playwright(스모크 1개) · Phase 1은 한국어만 |
| AI | Ollama `qwen3.5:4b` — **사용자 미니 PC(Windows · N100 · CPU 추론)를 Tailscale `http://100.94.80.30:11434`로 호출**. 백엔드를 실행하는 PC는 Tailscale에 연결돼 있어야 한다. `https://*.ts.net` 주소 금지(403). 프론트엔드는 Ollama를 직접 부르지 않는다. 호출 방법 · yml 키(타임아웃 180s · 동시 1건 · 재시도 2회) · 요청 예시 · 테스트는 **A§6-3-1을 그대로 따른다**. Phase 1은 L1만, 학습 전체 그림은 A§6-4-1 |
| Slack | `~/Documents/ChatGPT/깃-개인 프로젝트/technology-projects/spring-slack-notification-test`의 `SlackWebhookClient` · `SlackProperties` 방식 재사용 (A§8-3). 그 프로젝트의 `.env.local`은 읽지 않는다 |
| 비밀값 | 비밀값은 `.env.secret`(Git 제외)에만, 프로필 설정은 `.env.local`(Git 제외) · `.env.dev` · `.env.prod`(커밋, 비밀값 금지). 위치는 `lotto-service-backend/`, 템플릿 파일 없음 (U-01, public 저장소). 키 목록은 README에 적는다: `DB_URL` · `DB_USERNAME` · `DB_PASSWORD` · `SLACK_WEBHOOK_URL` · `ADMIN_TOKEN` · `OLLAMA_URL`(개발 · 운영 모두 `http://100.94.80.30:11434`) · `OLLAMA_MODEL` · `AI_ENABLED` |
| 참고 코드 | 없음. 기획 중 만든 Java 8 프로토타입은 스택 · 구조가 달라 옮기지 않았다. 번호 생성 · 판정 · 채팅 제한은 A§6 · §7 · §11을 기준으로 새로 만든다 |

## 5. Git

- 브랜치: `main`, `dev`. STEP 1에서 `git init` → 첫 커밋 `main` → `dev` 생성 → **이후 작업은 모두 `dev`**. `main` 병합은 Phase 완료 시 사용자 승인 후.
- **커밋은 프로세스(Task) 하나당 하나.** 여러 Task를 한 커밋에 묶지 않는다. 한 Task 안에서도 성격이 다른 변경(예: 하네스 문서 정의 / 구현)은 나눌 수 있다.
- 메시지: Conventional Commits, **요약 · 본문 한국어**, 끝에 Task ID.
  ```
  feat(backend): 일본 ロト6·ロト7 수집기 구현 [T-005]

  - ちゃおすワールド 번호·날짜 파일 파싱
  - 회차 연속성·범위 검증 실패 시 전체 폐기
  ```
  type: `feat` · `fix` · `docs` · `refactor` · `test` · `chore` · `style` · `perf` / scope: `backend` · `frontend` · `harness` · `docs` · `infra`
- 관련 문서(memory, harness)와 코드 변경은 같은 커밋에.
- **Push · 원격 저장소 생성은 사용자 승인 후에만.**

## 6. 실행 단계 (STEP ↔ Task)

| STEP | Task | 담당 | 내용 |
|---|---|---|---|
| 0 | T-000 | Claude | 환경 점검: Java 17 · Node · Docker · MySQL 접속 · Tailscale 연결 · 미니 PC Ollama `GET /api/tags`에 `qwen3.5:4b` 존재 · **A§6-3-1의 curl 예시를 실제로 실행**해 JSON 스키마 출력 · `think:false` · 소요 시간 재확인(2026-12-06 기획 시 통과: 37초, 응답 전문을 PROGRESS에 기록) · Codex 연결 · 포니테일 훅 · 디자인 스킬(`hallmark`, `unslop`) 로드 여부. 결과를 `harness/PROGRESS.md`에 기록. 없는 것은 해당 작업만 BLOCKED |
| 1 | T-001 | Claude | 하네스 구성: 디렉터리(A§4-1), `git init` + `main`/`dev`, `AGENTS.md`(공통 · §4 스타일 · 설정 규칙), `CLAUDE.md`, 프로젝트별 `AGENTS.md`, `docs/`(이 파일과 ARCHITECTURE.md 복사), `harness/`, `memory/`(USER_REQUIREMENTS에 사용자 확정 사항 정리), `.gitignore`, README 골격(한국어 · env 키 목록 포함) |
| 2 | T-002 | Claude 설계 | `docs/DATABASE.md`(A§5-3 상세화) + `docs/API_CONTRACT.md`(A§11-2 요청 · 응답 JSON 확정) + 게임 규칙 yml 초안(일본 2 · 미국 2) + **`docs/FLOW.md`(전체 흐름 다이어그램, §6-1)**. 미국 Mega Ball 현재 범위 · Powerball 규칙 시대를 실제 데이터로 확인 |
| 3 | T-003 | Codex | 백엔드 골격: Gradle · 프로필별 yml · `PropertiesConfig` · `@ConfigurationProperties` · WebClient 설정 · 공통 예외 · Flyway V1 · 게임 규칙 바인딩 · health. 빌드 · 컨텍스트 테스트 통과 |
| 4 | T-004 | Codex | 공통 엔진: 생성(RANDOM · SEEDED · 가중치, 같은 풀 · 별도 풀, 1~5세트) · 판정(등수표) · 대상 회차 계산(일정) · 단위 테스트 |
| 5 | T-005 | Codex | 수집: 일본(ちゃおすワールド) · 미국(NY Open Data) collector + 백필 + 검증 + `collect_status` + 관리자 수집 · 직접 입력 API. **실제 데이터 적재 결과**를 기록 (회차 수, 최신 회차) |
| 6 | T-006 | Codex | 집계 · 보관 · AI: `draw_pick_stats` 집계, 21일 보관 정리(AI 제외), Ollama 전략(WebClient · `/api/tags` 사전 확인 · 순차 호출 1건씩 · 타임아웃 · 연결 실패와 타임아웃만 제한 재시도 · `ai_status` 기록 · 연속 실패 Slack) + 검증 + 기본값(A§6-3-1 설정 · MockWebServer 5가지 경우 · `@Tag("live")` 실호출 1개), L1 성적 피드백(매 회차 자동, 프롬프트엔 요약만), 스케줄러(`@ConditionalOnProperty`, 기본 false) |
| 7 | T-007 | Codex | Slack 알림(연속 실패 · 지연 · 복구) + 채팅(WebSocket, 제한값 설정화) + 나라별 controller · service 완성 + Swagger |
| 8 | T-008 | Codex | 프론트엔드 **기능 위주 기본 화면**(간단한 한국어 사이트, A§11-3 1단계, 디자인은 T-010): 메인 등수 표, 게임 페이지(1~5 드롭다운, AI 추천 + 이유, 번호 복사 · 구매하러 가기, 확률 고지 · 출처 문구), 채팅. 실제 백엔드 연동 |
| 9 | T-009 | Codex 검증 · Claude 보고 | 통합 검증(§9 전 항목 실제 실행), README 실행 가이드 완성, **`docs/FLOW.md`를 실제 구현(클래스 · 테이블 · API 이름)에 맞춰 갱신**, `docs/PHASE1_REPORT.md` |

- T-003 이후 Task 블록은 **선행 Task 결과를 보고** Claude가 작성한다 (확인 전 확정 금지).
- 각 Task가 끝나면: Codex 보고 → Claude 리뷰(§8) → 수정 요청 또는 직접 수정 → 테스트 재확인 → **해당 Task 커밋** → `harness/TASKS.md` · `harness/PROGRESS.md` · `memory/CONTEXT.md` 갱신.

### 6-1. `docs/FLOW.md` — 전체 흐름 다이어그램 (T-002 작성, T-009 갱신)
처음 보는 사람이 이 파일 하나로 "무엇이 어디서 돌고, 어떤 순서로 부르는지" 알 수 있게 한다. **Mermaid**로 쓴다 (GitHub · IDE에서 바로 보이고, 텍스트라 diff로 리뷰된다). 그림마다 위에 2~3줄 설명.

1. **시스템 구성도** (`flowchart`): 사용자 브라우저 → Next.js → Spring 백엔드 → MySQL / 외부 출처(ちゃおすワールド · NY Open Data) / Slack / **미니 PC Ollama(Tailscale `100.94.80.30:11434`)**. 어느 PC에서 무엇이 도는지 표시하고, Phase 2 · 3 요소(한국 · 호주 수집기, Kaggle, Redis, Kafka)는 점선으로.
2. **패키지 구조도**: 나라별 패키지(controller · service · vo · collector)와 `common` 엔진의 의존 방향.
3. **시퀀스 다이어그램** (`sequenceDiagram`, 각각 따로):
   - 회차 수집 → 검증 → 저장 → 판정 → 등수 집계 → AI 전략(Ollama) → AI 5세트 저장
   - 방문자 번호 생성 (1~5세트, RANDOM · SEEDED · 가중치) — **AI 호출 없이** DB의 전략만 읽음
   - 메인 화면 조회 (회차별 등수 표, AI 추천 + 이유)
   - Ollama 실패 → 재시도 → 기본값 전략 → 연속 실패 Slack
   - 수집 연속 실패 · 지연 · 복구 → Slack
   - 21일 보관 정리 (AI 추천 제외)
   - 익명 채팅 (접속 → 제한 검사 → 방송 → 12시간 만료)
   - L3 자동 학습 (Phase 3 예정, `Note`로 표시): 미니 PC 스크립트 → JSONL API → Kaggle → GGUF → `ollama create` → 평가 → Slack → 사용자 승인
4. **데이터 흐름표**: 테이블별로 누가 쓰고 누가 읽는지, 보관 기간.

- 이름은 실제 클래스 · 테이블 · API 경로 키를 쓴다 (T-002에선 설계 이름, T-009에서 실제 이름으로 맞춤).
- 문법 확인: `npx -y @mermaid-js/mermaid-cli -i docs/FLOW.md -o /tmp/flow.md`가 오류 없이 끝나야 한다 (설치 없이 실행, 결과 파일은 커밋하지 않음). 실행이 안 되는 환경이면 PROGRESS에 적고 GitHub 미리보기로 확인.
- `docs/ARCHITECTURE.md`는 "왜 · 무엇"(설계 결정), `FLOW.md`는 "어떻게 흘러가나"(현재 구현). 내용을 복사하지 않고 서로 링크한다.

## 7. 작업 지시 · 보고 형식

지시 (Claude → Codex):
```text
Task ID:
작업 목표:
참조 문서: (A§n, AGENTS.md §n 등 필요한 것만)
수정 가능 파일 및 디렉터리:
작업 범위:
선행 작업:
완료 조건:
필수 테스트: (실행 명령까지)
금지 사항:
결과 보고 형식: 아래 보고 형식
```

보고 (Codex → Claude):
```text
Task ID:
작업 상태: TODO | IN_PROGRESS | DONE | PARTIAL | BLOCKED | FAILED
변경 파일:
구현 내용: (핵심만)
실행 명령:
테스트 결과: (실제 출력 요약)
뺀 것 (포니테일):
발견된 문제:
미완료 사항:
```

## 8. Claude 리뷰 체크리스트 (Task마다)
1. 완료 조건을 실제로 충족했나. 테스트가 **실제로 실행**됐나 (명령 · 출력 확인, 필요하면 Claude가 재실행).
2. **하드코딩:** 코드 안의 URL · 경로 · cron · 숫자 제한값 · 쿼리 문자열 · 프롬프트 · 사용자 메시지 → 설정 파일로.
3. **구조:** 나라별 패키지에 공통 로직이 복사되지 않았나. 나라별 controller · service가 얇은가.
4. **스타일:** `AGENTS.md` §4 (어노테이션, `final`, import 순서, 로그 형식, `@Data` · 필드 `@Autowired` · RestTemplate 금지).
5. **불필요한 코드:** 안 쓰는 클래스 · 메서드 · 설정, 인터페이스 + Impl 한 쌍뿐인 추상화, 요구 없는 옵션 → 삭제. `/ponytail-review` 결과 반영.
6. **안전:** 비밀값 노출, 입력 검증(관리자 토큰, `count` 범위, 생일 형식, 채팅 제한), 외부 데이터 검증, 트랜잭션 안에서 외부 호출 여부.
7. **흐름 문서:** 호출 순서 · 테이블 · 외부 연동이 바뀌었으면 `docs/FLOW.md` 다이어그램도 같은 커밋에서 고쳤나.
8. 지적은 "파일:줄 · 문제 · 고칠 방향"으로 짧게. 정상 동작하는 코드를 취향 때문에 다시 쓰지 않는다.

## 8-1. 변경 관리
개발 도중 설계 · 요구사항과 다른 변경이 생기면 아래 순서를 따른다. **문서를 먼저 고치고, 코드는 그 다음.** 새 문서는 만들지 않고 기존 파일만 쓴다.

**1. 기록할 곳 (출처별)**
| 변경의 출처 | 기록 위치 | ID |
|---|---|---|
| 사용자가 요구사항을 바꿈 | `memory/USER_REQUIREMENTS.md` | `U-xx` |
| AI가 기술적으로 바꿔야 한다고 판단 (외부 API 변경, 라이브러리 제약, 리뷰 결과 등) | `docs/DECISIONS.md` (결정 / 이유 / 대안) | `D-xx` |
| 아직 결정되지 않음 | `memory/OPEN_QUESTIONS.md` | `Q-xx` |

- 기존 항목은 지우지 않는다. `~~취소선~~ → U-yy로 대체`처럼 남겨서 무엇이 왜 바뀌었는지 추적한다.
- 모든 변경은 `docs/ARCHITECTURE.md` 맨 끝 **변경 이력** 표에 한 줄 추가한다 (날짜 · ID · 바뀐 섹션 · 요약).

**2. 승인**
- **사용자 승인 필요:** 기능 범위 · 요구사항 변경, API 계약 · DB 스키마의 호환되지 않는 변경, 데이터 출처 변경, 비용 · 외부 서비스가 생기는 변경. 승인 전에는 `Q-xx`로 두고 해당 부분만 멈춘다.
- **Claude가 결정:** 내부 구현 방식, 리팩터링, 라이브러리 버전 같은 기술 선택. `D-xx`로 기록하고 Task 보고에 한 줄 알린다.

**3. 영향 반영**
1. 원문 문서 수정: `docs/ARCHITECTURE.md`의 해당 절, 필요하면 `docs/API_CONTRACT.md` · `docs/DATABASE.md`.
2. `harness/TASKS.md`
   - 아직 시작 안 한 Task(TODO) → 범위 · 완료 조건을 고친다.
   - 진행 중 Task → Codex에 범위 변경을 다시 지시한다 (§7 형식, 바뀐 부분만).
   - **완료된 Task(DONE)는 고치지 않는다.** 변경을 처리할 **새 Task**를 만들고 원인 ID(`U-xx` · `D-xx`)를 적는다.
3. DB 변경은 **새 Flyway 버전**으로만 한다. 이미 적용된 마이그레이션 파일은 수정하지 않는다.
4. API 계약이 바뀌면 백엔드 · 프론트엔드 양쪽 Task를 함께 만든다.
5. `memory/CONTEXT.md` 갱신.

**4. 커밋**
- 문서 변경 커밋과 구현 커밋을 나눈다. 둘 다 끝에 Task ID와 원인 ID를 붙인다.
  ```
  docs: 미국 Mega Ball 범위 변경 반영 [T-011][D-04]
  fix(backend): Mega Ball 범위 1~24로 수정 [T-011][D-04]
  ```

**5. 작업 중 발견한 경우 (Codex)**
- 설계와 다르게 구현해야 할 이유를 발견하면 **임의로 바꾸지 않는다.** 그 부분만 멈추고 보고서의 "발견된 문제"에 적는다. Claude가 위 순서로 처리한 뒤 다시 지시한다.

## 9. Definition of Done (Phase 1)
- 백엔드 · 프론트엔드가 독립 프로젝트이고 각각 빌드 · 테스트가 통과한다.
- 백엔드가 Java 17, Spring MVC(servlet)로 실행되고 외부 HTTP는 WebClient다.
- MySQL + Flyway가 동작하고 `ddl-auto: validate`다.
- 일본 2개 · 미국 2개 게임의 **실제 과거 당첨 번호**가 DB에 있다 (회차 수 · 최신 회차 기록).
- 같은 수집을 두 번 실행해도 중복이 생기지 않는다.
- 1~5세트 생성(RANDOM · SEEDED)과 AI 5세트가 동작하고, 같은 풀 · 별도 풀이 모두 맞게 생성된다.
- 판정 → 집계 → 21일 보관 정리가 동작한다 (테스트로 날짜를 조작해 검증).
- Ollama가 있으면 실제 전략이 저장되고, 없거나 응답이 틀리면 기본값으로 동작한다 (둘 다 확인).
- 수집 실패 3회 · 지연 · 복구 시 Slack 알림이 간다 (MockWebServer 테스트 + 가능하면 실제 웹훅 1회).
- 채팅 제한(속도 · 길이 · 링크 · 금칙어 · 12시간 · 관리자 삭제/차단)이 테스트된다.
- 코드에 하드코딩된 경로 · URL · cron · 쿼리 문자열이 없다 (Claude가 grep으로 확인).
- 간단한 한국어 사이트에서 실제 DB 데이터로 메인 표 · 번호 생성 · AI 추천 · 구매하러 가기 · 채팅이 동작한다.
- README(한국어)에 전체 실행 방법이 있고, `docs/FLOW.md` 다이어그램이 실제 코드와 일치한다 (README에서 링크).
- Task마다 커밋이 하나씩 `dev`에 있고, Memory가 최신이다.

외부 요인(Ollama 미설치, 웹훅 없음 등)으로 못 한 항목은 PARTIAL/BLOCKED로 기록한다.

## 10. 금지 사항 (사용자 승인 필요)
- 유료 서비스 가입, 원격 저장소 생성 · Push, 외부 서버 배포
- 접근 제한 우회 (User-Agent 위장, 자동화 브라우저로 차단 회피 등)
- 기존 파일 · 데이터의 파괴적 삭제, `.env.secret` 수정
- `memory/USER_REQUIREMENTS.md`의 확정 사항 변경
- 비밀값을 파일 · 로그 · 커밋에 기록
- 서버를 띄운 채 작업 종료 (검증 후 8080 · 3000 포트 해제)

## 11. 시작
STEP 0부터 진행한다. 각 STEP이 끝날 때마다 사용자에게 3줄 이내로 보고하고, 사용자 결정이 필요한 항목(A§14)은 해당 STEP에서 묻는다.
