# PROGRESS

## T-000 환경 점검 — DONE (2026-12-06, Claude)

| 항목 | 결과 | 확인 방법 |
|---|---|---|
| Java 17 | ✅ OpenJDK 17.0.15 (Homebrew, arm64) | `/usr/libexec/java_home -V` |
| Node | ✅ v25.5.0 · npm 11.8.0 | `node -v` |
| Docker | ✅ 29.6.2 (Docker Desktop, 꺼져 있어서 Claude가 실행) | `docker info` |
| MySQL | ✅ 8.4.10 컨테이너 `lotto-mysql` · `127.0.0.1:3307` · DB `lotto` · 사용자 `lotto` · utf8mb4 / utf8mb4_0900_ai_ci · 볼륨 `lotto-mysql-data` · `--restart unless-stopped`. 접속 정보는 `lotto-service-backend/.env.local` · `.env.secret`(D-02 · U-01). 사용자 요청으로 비밀번호를 지정값으로 바꿔 컨테이너 재생성(빈 DB) | `mysql -h127.0.0.1 -P3307 -ulotto lotto -e "select version()"` |
| Tailscale | ✅ 맥 `100.80.211.57`, 미니 PC `100.94.80.30` 보임 | `tailscale status` |
| Ollama `/api/tags` | ✅ `qwen3.5:4b`(Q4_K_M, capabilities: completion · vision · tools · thinking) 존재, 0.25초 | `curl http://100.94.80.30:11434/api/tags` |
| A§6-3-1 curl 예시 | ✅ HTTP 200 · **23.0초** (total_duration 21.8초 · load 5.1초 · eval 80토큰 / 13.7초 ≈ 5.8토큰/초) | 아래 응답 전문 |
| JSON 스키마 출력 | ✅ 4개 필드 모두 범위 안 (`cold 0.2 · hot 0.3 · window 5`) | |
| `think: false` | ✅ 응답에 thinking 필드 없음 | |
| Codex | ✅ codex-cli 0.173.0 | `codex --version` |
| 포니테일 | ✅ Claude: SessionStart 훅 활성(full) · Codex: `~/.codex/config.toml`에 `ponytail@ponytail` 훅 session_start · user_prompt_submit(· subagent_start) | |
| 디자인 스킬 | ✅ `hallmark:hallmark`, `unslop:unslop` 로드됨 | 스킬 목록 |
| Spring Boot 버전 | 4.2.0 결정 (D-01) | Maven Central metadata |

### Ollama 응답 전문 (원본: `harness/data-raw/T-000_ollama_chat.txt`)
```json
{"model":"qwen3.5:4b","created_at":"2026-12-06T07:19:19.5151522Z","message":{"role":"assistant","content":"{\n  \"cold_weight\": 0.2,\n  \"hot_weight\": 0.3,\n  \"recent_window\": 5,\n  \"reason\": \"최근 5 회 데이터에서 자주 나온 번호를 가중치 높게 반영하고, 차분한 분석을 통해 전략을 수립했습니다.\"\n}"},"done":true,"done_reason":"stop","total_duration":21817484700,"load_duration":5144528800,"prompt_eval_count":51,"prompt_eval_cached_count":0,"prompt_eval_duration":2952983000,"eval_count":80,"eval_duration":13712365000}
```

### 메모
- 기존 `mysql-local`(mysql:8.4, 호스트 3306, 2026-12-03 생성, 중지 상태)은 다른 용도로 보여 건드리지 않았다.
- Homebrew `mysql` 클라이언트는 9.5다. 서버는 컨테이너의 8.4이고, 클라이언트는 접속 확인에만 쓴다.
- 미니 PC Ollama는 PowerShell `ollama serve`를 직접 켜 둔 상태다 (A§6-3-1). 창을 닫으면 끊긴다.

## T-001 하네스 구성 — DONE (2026-12-06, Claude)

- 구조: A§4-1 (`docs/` · `harness/` · `memory/` · `lotto-service-backend/` · `lotto-service-frontend/`), 루트 · 하위 `AGENTS.md`, `CLAUDE.md`, README 골격.
- Git: `main`에 기획 문서 기준선, 이후 `dev`에서 작업. 원격 없음.
- U-01: env를 프로필 이름(`.env.local` · `.env.dev` · `.env.prod`)으로 나누고 비밀값은 `.env.secret`에만. `.env.local` · `.env.secret` · `application-local.yml`은 Git 제외 (`git status`로 확인). 템플릿 파일 없음.
- U-02: public 저장소 예정 → 커밋 전 비밀값 grep 검사 (DB 비밀번호 값 · 웹훅 · `PASSWORD=` 값: 제외 파일 외 0건).
- 문서 변경: A§12 · A§16, M§4 · M§6(T-001 줄) · M§10 (U-01 반영).

## T-002 설계 — DONE (2026-12-06, Claude)

- `docs/DATABASE.md`: `draw` · `strategy` · `pick` · `draw_pick_stats` · `collect_status` · `ai_status`. 보관 규칙 U-03 반영.
- `docs/API_CONTRACT.md`: 공개 · 관리자 API, 오류 형식, 채팅 WebSocket 메시지, 부록 A 게임 규칙 yml 초안 (4게임, 규칙 시대).
- `docs/FLOW.md`: 구성도 · 패키지 · 시퀀스 8개 · 데이터 흐름표. `npx -y @mermaid-js/mermaid-cli -i docs/FLOW.md -o /tmp/flowcheck/flow.md` → 10개 모두 ✅.
- 실데이터 확인: NY Open Data Powerball 2,033회(2010-02-03~2026-12-02) · Mega Millions 2,563회(2002-05-17~2026-12-04), 규칙 시대 5+3개. Mega Ball 1~24는 데이터 + 공식 페이지로 확인. 원본 `harness/data-raw/T-002_*`.
- 미확인(Q-05): Powerball 추첨 시각 · 등수 원문, 일본 등급 조건 원문, 楽天銀行 링크(403). ちゃおすワールド 파일 기본 URL은 A§8-2에 없어 T-005에서 확인.

## T-003 백엔드 골격 — DONE (2026-12-06, Codex 구현 · Claude 검증)

- Spring Boot 4.2.0 · Gradle 9.9.3 · Java 17. starter: webmvc · webclient · data-jpa · validation · flyway · actuator, MySQL 드라이버, Lombok, Testcontainers.
- 설정 바인딩(게임 규칙 · AI · API 경로) + 시작 시 규칙 검증, 공통 예외, Flyway V1(6테이블), 엔티티 6 · 리포지토리 6, 번호 변환기.
- Codex 샌드박스: 네트워크(services.gradle.org DNS)와 Docker 소켓이 막혀 빌드 · 통합 테스트를 못 함 → **이후 Task도 빌드 · 통합 테스트 · bootRun은 Claude가 실행**.
- Claude 실행: `./gradlew build` 성공, 테스트 6/6 (실패 · 건너뜀 0), local bootRun health UP, 8080 종료. 하드코딩 · 금지 패턴 grep 0건.

## T-004 공통 엔진 — DONE (2026-12-06, Codex 구현 · Claude 검증)

- 생성(RANDOM · SEEDED · WEIGHTED), 판정(등수표 첫 일치), 대상 회차(Clock 주입, 현지 시각), 규칙 시대 조회. 게임별 분기 없음.
- Claude 실행: `./gradlew build` 성공, 35/35 (실패 · 건너뜀 0). `ClockConfig` 위치만 직접 수정.

## T-005 수집 — DONE (2026-12-06, Codex 구현 · Claude 검증 · 수정)

- 수집기: `ChaosWorldClient` + `ChaosWorldParser`(Shift_JIS 두 파일 결합) · `NyOpenDataClient`(페이지 단위), 공통 `CollectorHttpClient`(WebClient, 404 = 새 회차 없음), `CollectService`(받기 → 검증 → 짧은 트랜잭션 저장 · 충돌 시 전체 거부), 관리자 API 3개 + 토큰 필터(SHA-256 상수 시간 비교).
- 실제 적재: ロト6 2,160 · ロト7 706 · Mega Millions 2,563 · Powerball 2,034 (최신 2026-12-03 / 12-04 / 12-04 / 12-05). 재실행 중복 0. 로그는 U-04 여러 줄 블록으로 확인.
- 일본 출처 요청: 2026-12-06 2회 (형식 확인 1 + 실제 수집 1).
- 발견 · 수정: 요청 간격 경계 버그, 시각 9시간 밀림(D-06).

## T-006 판정 · 집계 · 보관 · AI 전략 · 스케줄러 — DONE (2026-12-06, Codex 구현 · Claude 검증 · 수정)

- `StatsService`(회차별 트랜잭션 판정 → 집계 다시 쓰기 → AI 성적 → `graded_at`, 21일 정리), `OllamaClient`(`/api/tags` 확인, 연결 · 타임아웃만 재시도, 범위 재검증), `StrategyService`(규칙 시대 요약 + L1 최근 10회 성적 → 프롬프트 → 전략 · AI 5세트, 실패 시 기본값, 트랜잭션 밖 호출), `LottoBatchService` + `LottoScheduler`(기본 꺼짐, 21시 배치 · 04시 정리 KST).
- Claude 실행: `./gradlew build` 56/56, live 1/1 (27.4초), 로컬 배치(`AI_ENABLED=true`) 1회 141초 — 4게임 전략 모두 Ollama 성공(fallback 0) · AI 5세트씩 20개 저장, 2차 실행은 Ollama 호출 없이 재사용. 8080 해제.
- 발견 · 수정: 판정 로그 과다, 게임별 실패 격리, JDBC `serverTimezone` 9시간 밀림(D-06).

## T-007 공개 API · 채팅 · Slack · Swagger + NAME_SEEDED(U-05) — DONE (2026-12-06, Codex 구현 · Claude 검증 · 수정)

- 공개 API 6개(`PublicLottoService` + 나라별 얇은 컨트롤러), `PickEngine.nameSeeded`(정규화 후 기존 시드 추첨 재사용), 채팅(`/ws/chat`, 메모리, 간격 · 길이 · 링크 · 금칙어 · 차단 · Origin), Slack(`SlackWebhookClient` WebClient + 수집 실패 · 지연 · 복구 · AI 연속 실패 1회 알림, 커밋 뒤 전송 · 실패해도 진행), Swagger(prod 꺼짐).
- Claude 실행: `./gradlew build` 70/70. bootRun 실호출: 4게임 games(ready) · stats · latest · recommendations, picks 3방식(" 홍길동 "="홍길동", "ＡＢＣ"="abc"), 400 4종 · 404 2종, Swagger 200, WebSocket 방송 · 간격 제한 · 잘못된 Origin 거부, 로그에 이름 · 생일 · 토큰 0건. 8080 해제.
- Slack 실제 전송은 웹훅 URL이 비어 있어 미확인 (가짜 서버 테스트만).

## T-008 프론트엔드 기능 화면 + 방식 선택(U-05) — DONE (2026-12-06, Codex 구현 · Claude 검증)

- Next.js 16.5 App Router. 메인(게임별 다음 추첨일 · 최신 번호 · 최근 10회 등수 표), 게임 페이지(랜덤 · 내 생일 · 내 이름 + 1~5 드롭다운, 세트 · 전체 복사, AI 5세트 + 설명, 구매 링크, 확률 · 출처 고지), 채팅(WebSocket, 재연결). `/api` rewrites로 CORS 없음.
- Claude 실행: Playwright 1/1, 화면 확인, 브라우저 콘솔 오류 0. 3000 · 8080 해제.
- 같이 고친 것: AI 프롬프트에 "확률을 높인다" 표현 금지 (A§2), 새 프롬프트로 ロト6 전략 재생성 확인.

## T-009 통합 검증 · Phase 1 보고 — DONE (2026-12-06)

- 백엔드 clean build 70/70 + live 1/1, 프론트 lint · tsc · build · Playwright 1/1, 재수집 중복 0, Ollama 연결 불가 실호출 → 기본값 3게임 · AI 알림 1회(웹훅 없어 SKIPPED) → 복구, 실 Ollama 4게임 전략, 하드코딩 grep 0, FLOW mermaid 통과.
- M§9: 13 DONE · 1 PARTIAL (Slack 실제 전송). 상세 `docs/PHASE1_REPORT.md`.

## T-010 화면 디자인 — DONE (2026-12-06, Claude)

- Hallmark Carnival: 메인 게임 패널(최신 번호 칩 + 등수 표), 게임 페이지(번호 만들기 · AI 추천 본문 + 규칙 · 구매 · 출처 옆 칸), 채팅 패널. sloplint 0 FAIL, Playwright 1/1.

## T-011 화면 전면 재작업 — DONE (2026-12-07, Claude)

- U-06: 우주 테마, 나라별 페이지(색 · 행성 그림 다름), 와이어프레임 배치(번호 만들기 · AI 추천 · 로또별 결과 · 따라오는 채팅), 문구 JSON, 미국 게임 로고. tsc · lint · build, Playwright 1/1.

## T-012 화면 수정 — DONE (2026-12-07, Claude)

- U-07: 채팅 옆 칸 제거, 결과 먼저, AI 세트 한 줄 · 모델 제거, 최근 5회 등수, 행성 → 번호 별자리. Playwright 1/1.

## T-013 우주 그림 제거 · 메인 추첨기 — DONE (2026-12-07, Claude)

- U-08: 별 · 별자리 제거, 나라 색 그라데이션, 메인 가운데 이름 + 호버 추첨기. Playwright 1/1.

## T-014 한국 수집기 — DONE (2026-12-07)

- 코드 · 테스트 77/77 · 프론트 계약. 연결 복구 후 실수집 1253건, 재실행 NO_NEW (중복 0).

## T-015 호주 수집기 — DONE (2026-12-07)

- Lotterywest 5게임(Saturday Lotto · Oz Lotto · Powerball · Set for Life · Weekday Windfall), 실행당 1요청. 83/83, 실수집 각 10건 · 재실행 NO_NEW.

## T-017 AI L2 백테스트 + Thompson Sampling — DONE (2026-12-07)

- 125후보 재생 · 선택, AI 없으면 고른 후보 + 수치 이유. 92/92, 실데이터 배치 17초(재생 최대 1.4초).

## T-018 다국어 — DONE (2026-12-07)

- `/ko` · `/ja` · `/en`, 페이지마다 한 언어(게임 이름 포함, U-10). 백엔드 V3 재생 숫자 → 다른 언어 AI 설명. 92/92, Playwright 3/3, next build 통과.

## T-019 SEO — DONE (2026-12-07)

- 페이지별 언어 제목 · 설명 · hreflang, 회차별 페이지, sitemap(2.6만 주소) · robots. 93/93, Playwright 4/4, next build 통과.

## T-021 운영 배포 준비 — PARTIAL (2026-12-07)

- Dockerfile · compose · 배포/백업/복원 스크립트 · 채팅 실제 IP 완료. 97/97, 이미지 빌드 성공.
- 실행 확인(health · 채팅 IP · 백업 → 복원)은 사용자 결정으로 맥에서 생략 → 미니 PC 첫 배포 때 확인.

## T-021 운영 배포 — DONE (2026-12-08)

- 미니 PC `deploy.ps1` 성공(`d2408cb`), 컨테이너 4개 healthy. 백업 복원(사용자 승인, 빈 DB 재생성 후 `restore.ps1`).
- 외부 `https://www.everylottoai.com` 정상. Tunnel `/api` → backend:8080, 나머지 → frontend:3000 (U-14).
- 미완: WAF · Rate limiting · Always Use HTTPS · Ollama 방화벽 정리 · 재부팅 시험 · 배치 확인.

## T-022 ~ T-024 — DONE (2026-12-08)

- T-022 화면(Claude 직접, 디자인 담당), T-023 번역 · 수동 배치(Codex), T-024 Slack 요약(Codex + 리뷰 수정). 백엔드 107/107.
- 운영 미반영: push → 미니 PC `deploy.ps1`(Flyway V4) → 수동 배치. `SLACK_WEBHOOK_URL` 확인.

## T-029 블루-그린 + Jenkinsfile — PARTIAL (2026-12-10)

- U-18. Claude 직접(사용자 요청, 배포 파일만). `Jenkinsfile`이 docker compose로 직접 배포(`deploy.ps1`은 예비). 실제 Jenkins 테스트 작업으로 배포 · 복귀 · 실패 모두 요청 실패 0, 첫 전환만 약 3초. Slack 전송 확인.
- dev push. 운영 미반영: Jenkins SCM 전환 → main 병합 → 수동 DEPLOY → Cloudflare `http://proxy:80` (CICD §5).
- 운영 반영 (2026-12-10): main `6b6c516`, Jenkins SCM 빌드 #2 SUCCESS, 운영 색 blue, Flyway V4. 남은 것: Cloudflare 경로 `http://proxy:80`.

## T-030 AdSense — PARTIAL (2026-12-25)

- 스크립트 · ads.txt · 좌우 칸 구현, `dev` 커밋. 광고 단위 ID 대기, 운영 미반영.

## T-031 개인정보처리방침 — DONE (2026-12-25)

- 세 언어 페이지 · 푸터 링크 · sitemap. `dev` 커밋, 운영 미반영. 왼쪽 광고 칸 삭제.
