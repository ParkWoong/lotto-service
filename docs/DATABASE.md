# DATABASE — MySQL 8.4 스키마 (T-002 설계)

> A§5-3을 상세화한 문서. 스키마는 **Flyway로만** 바꾸고 (`V{n}__{설명}.sql`), 적용된 파일은 고치지 않는다. JPA는 `ddl-auto: validate`.
> 흐름(누가 쓰고 읽는지)은 [`FLOW.md`](FLOW.md) §4, 설계 이유는 [`ARCHITECTURE.md`](ARCHITECTURE.md) §5 · §7.

## 0. 공통 규칙

- 문자셋 `utf8mb4` / `utf8mb4_0900_ai_ci`, 엔진 InnoDB.
- 시각(`*_at`)은 `DATETIME(3)`, **UTC**로 저장. 코드가 `LocalDateTime.now(ZoneOffset.UTC)`처럼 UTC 값을 만들고 JDBC는 변환하지 않는다 (`hibernate.jdbc.time_zone`과 JDBC URL의 `serverTimezone`을 쓰지 않음 — 쓰면 UTC 값을 한 번 더 변환해 9시간 어긋난다, T-005 · T-006에서 발견).
- 추첨일(`draw_date`)은 `DATE`, **게임 현지 날짜** (ロト6 = 일본 날짜, Powerball = 미국 동부 날짜). 회차는 (game, draw_date)로 식별한다 (A§5-2).
- `game`은 yml의 게임 키: `loto6` · `loto7` · `powerball` · `megamillions` (`VARCHAR(20)`).
- 번호는 **오름차순 쉼표 구분 문자열** (`"3,11,19,25,38,42"`). `pick`의 같은 풀 게임처럼 추가 번호가 없으면 `NULL` (`draw.extra_numbers`는 항상 있음). 변환은 엔티티 한 곳에서만 한다.
- 게임 목록은 yml이 원본이다. SQL에 게임 키를 넣지 않는다 (`collect_status` 행은 처음 수집할 때 만든다).

## 1. `draw` — 공식 당첨 번호 (영구)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `id` | BIGINT PK AUTO_INCREMENT | |
| `game` | VARCHAR(20) NOT NULL | |
| `draw_date` | DATE NOT NULL | 현지 추첨일 |
| `draw_no` | INT NULL | 회차 번호 (일본만, 미국은 NULL). 표시용 |
| `main_numbers` | VARCHAR(40) NOT NULL | 본번호 |
| `extra_numbers` | VARCHAR(20) NOT NULL | 보너스(같은 풀) · Powerball/Mega Ball(별도 풀) |
| `source` | VARCHAR(20) NOT NULL | `CHAOS_WORLD` · `NY_OPEN_DATA` · `ADMIN` |
| `graded_at` | DATETIME(3) NULL | 판정 · 집계 · AI 성적 기록까지 끝난 시각. NULL이면 처리 대상 |
| `created_at` | DATETIME(3) NOT NULL | |

- `UNIQUE uk_draw_game_date (game, draw_date)` — 같은 수집을 두 번 해도 중복 없음 (M§9).
- `UNIQUE uk_draw_game_no (game, draw_no)` — NULL은 중복 허용(미국).
- 이미 있는 회차의 번호가 다르게 들어오면 **덮어쓰지 않고** 수집 실패 + Slack (A§8-2).

## 2. `strategy` — AI 전략 (영구)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `id` | BIGINT PK AUTO_INCREMENT | |
| `game` | VARCHAR(20) NOT NULL | |
| `draw_date` | DATE NOT NULL | 대상 회차 |
| `cold_weight` · `hot_weight` | DECIMAL(4,3) NOT NULL | 0~1 |
| `recent_window` | SMALLINT NOT NULL | 5~50 |
| `reason` | VARCHAR(300) NULL | AI 설명 (200자 이내 검증, 기본값이면 설정 문구) |
| `model` | VARCHAR(60) NOT NULL | 예: `qwen3.5:4b`, 기본값이면 `fallback` |
| `fallback` | BOOLEAN NOT NULL | 기본값 `(0.5, 0.5, 10)` 사용 여부 |
| `fallback_reason` | VARCHAR(30) NULL | `DISABLED` · `UNAVAILABLE` · `TIMEOUT` · `CONNECTION` · `INVALID_RESPONSE` |
| `total_duration_ms` · `load_duration_ms` | INT NULL | Ollama 응답의 소요 시간 (ns → ms) |
| `eval_count` | INT NULL | 출력 토큰 수 |
| `score_avg_main` · `score_avg_extra` | DECIMAL(5,3) NULL | 사후 성적: 5세트 평균 일치 수 (L1, A§6-4) |
| `score_best_rank` | TINYINT NULL | 5세트 중 최고 등수, 0 = 모두 낙첨 |
| `scored_at` | DATETIME(3) NULL | 성적 기록 시각 |
| `created_at` | DATETIME(3) NOT NULL | |

- `UNIQUE uk_strategy_game_date (game, draw_date)` — 회차당 게임별 1개.

## 3. `pick` — 서비스가 만든 번호 (21일 보관, AI 추천은 영구)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `id` | BIGINT PK AUTO_INCREMENT | |
| `game` | VARCHAR(20) NOT NULL | |
| `draw_date` | DATE NOT NULL | 대상 회차 (추첨 일정으로 계산, A§5-2) |
| `main_numbers` | VARCHAR(40) NOT NULL | |
| `extra_numbers` | VARCHAR(20) NULL | 별도 풀 게임만. 같은 풀 게임은 NULL (사용자는 본번호만 고름) |
| `algorithm` | VARCHAR(20) NOT NULL | `RANDOM` · `SEEDED` · `NAME_SEEDED` · `WEIGHTED_AI` |
| `strategy_id` | BIGINT NULL FK → `strategy.id` | `WEIGHTED_AI`만 |
| `prize_rank` | TINYINT NULL | 판정 전 NULL, 낙첨 0, 당첨 1~n |
| `matched_main` · `matched_extra` | TINYINT NULL | 판정 전 NULL |
| `created_at` | DATETIME(3) NOT NULL | |

- `INDEX idx_pick_game_date (game, draw_date)` — 판정 · 추천 조회
- `INDEX idx_pick_created (created_at)` — 보관 정리
- 생일 · 이름 등 입력값은 저장하지 않는다 (A§2-4, U-05).
- **보관 정리 (매일, U-03):** `algorithm <> 'WEIGHTED_AI' AND prize_rank IS NOT NULL AND created_at < 지금 - 21일(설정값)`. 당첨 번호도 예외 없음. 판정 전 번호(회차 수집 실패 등)는 지우지 않는다.

## 4. `draw_pick_stats` — 회차 × 알고리즘 × 등수 개수 (영구, U-03)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `id` | BIGINT PK AUTO_INCREMENT | |
| `game` · `draw_date` | VARCHAR(20) · DATE NOT NULL | |
| `algorithm` | VARCHAR(20) NOT NULL | |
| `prize_rank` | TINYINT NOT NULL | 0 = 낙첨, 1~n |
| `pick_count` | INT NOT NULL | 그 등수가 된 번호 세트 수 |
| `matched_main_sum` · `matched_extra_sum` | INT NOT NULL | 일치 수 합계 → 평균 일치 수 계산용 (AI vs 랜덤, A§6-4) |
| `created_at` | DATETIME(3) NOT NULL | |

- `UNIQUE uk_stats (game, draw_date, algorithm, prize_rank)`
- 총 개수는 `SUM(pick_count)`로 계산한다 (A§5-3의 `total_picks` 컬럼 대신, D-03).
- **집계는 `draw.graded_at IS NULL`인 회차만** 한다. 원본 `pick`이 21일 뒤 지워지므로, 집계가 끝난 회차를 다시 계산하면 안 된다. 같은 회차를 집계 중 다시 실행하면 그 회차 행을 지우고 다시 넣는다 (한 트랜잭션).

## 5. `collect_status` — 게임별 수집 상태 (게임당 1행)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `game` | VARCHAR(20) PK | |
| `consecutive_failures` | INT NOT NULL DEFAULT 0 | |
| `last_success_at` · `last_failure_at` | DATETIME(3) NULL | |
| `last_error` | VARCHAR(500) NULL | 비밀값 · 웹훅 URL 금지 |
| `alert_state` | VARCHAR(10) NOT NULL DEFAULT 'NONE' | `NONE` · `FAILURE` · `DELAY` — 같은 사고 반복 알림 방지, 복구 시 `NONE`으로 + 복구 알림 1회 |
| `alerted_at` | DATETIME(3) NULL | |
| `updated_at` | DATETIME(3) NOT NULL | |

## 6. `ai_status` — Ollama 호출 상태 (1행, A§6-3-1)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `id` | TINYINT PK | 항상 1 (V1에서 넣음) |
| `consecutive_failures` | INT NOT NULL DEFAULT 0 | |
| `last_success_at` · `last_failure_at` | DATETIME(3) NULL | |
| `last_error` | VARCHAR(500) NULL | |
| `alerted_at` | DATETIME(3) NULL | 연속 3회(설정값) 실패 알림 1회, 성공 시 NULL로 |
| `updated_at` | DATETIME(3) NOT NULL | |

- Ollama는 미니 PC 1대라 게임별이 아니라 전체 1행이다.

## 7. 저장하지 않는 것

- 채팅 메시지 · 차단 IP: 메모리 (A§11-1, 12시간 만료). 서버 재시작 시 사라진다.
- 생일 · 이름 등 SEEDED · NAME_SEEDED 입력값.
- 공식 당첨금 (Phase 1 화면에 쓰지 않음).

## 8. Flyway 계획

| 버전 | 내용 | Task |
|---|---|---|
| `V1__init.sql` | 위 6개 테이블 + `ai_status` 1행 | T-003 |
