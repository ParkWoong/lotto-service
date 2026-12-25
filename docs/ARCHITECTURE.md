# 로또 번호 생성 서비스 — 기획 · 아키텍처

> 하네스(Claude CLI + Codex)가 작업할 때 기준으로 삼는 문서. 바뀌면 이 문서부터 고친다.
> 최종 정리: 2026-12-06 · 데이터 출처는 이 날짜에 직접 요청해서 확인함 (§13)

## 1. 한 줄 요약
일본 · 한국 · 미국 · 호주 복권의 당첨 번호를 수집하고, 여러 알고리즘으로 번호를 1~5세트 만들어 준다.
가중치 알고리즘의 **전략은 로컬 AI(Ollama `qwen3.5:4b`)가 이전 회차와 자신의 과거 성적을 보고 정하고, 실제 번호는 코드가 뽑는다.**
서비스가 만든 번호는 추첨 후 등수별 개수로 집계해 메인 화면에 보여주고, 원본 번호는 3주 뒤 정리한다.

## 2. 원칙
1. **AI는 전략과 설명만, 추첨은 코드.** AI 출력은 검증하고, 실패하면 기본값으로 대체한다. AI가 없어도 서비스는 돈다.
2. **확률은 바뀌지 않는다.** 모든 화면에 고지한다. "당첨 확률 UP" 같은 문구는 쓰지 않는다. AI 성적도 랜덤과 나란히 정직하게 보여준다.
3. **게임은 데이터로 정의한다.** 새 복권 = 규칙 설정 + 수집기 1개. 생성 · 판정 · 집계 엔진 코드는 건드리지 않는다.
4. **개인정보는 저장하지 않는다.** 생일 · 이름 같은 입력은 시드로만 쓰고 버린다 (DB · 로그 모두).
5. **공개 출처만, 정상 요청만.** 접근 제한을 우회하지 않는다. 막히면 그 게임은 "준비 중"으로 두고 Slack으로 알린다.
6. **하드코딩 금지.** URL · 경로 · cron · 제한값 · 쿼리 · AI 프롬프트 · 메시지는 yml / properties / 리소스 파일에 둔다 (§12).

## 3. 대상 복권

추가 번호가 뽑히는 방식은 두 가지예요.
- **같은 풀:** 본번호를 뽑고 남은 공에서 보너스/보조 번호를 뽑음. 사용자는 본번호만 고름.
- **별도 풀:** 추가 번호를 다른 범위에서 따로 뽑음. 사용자가 본번호와 추가 번호를 **둘 다** 고름 (Powerball 계열).

| 국가 | 게임 | 본번호 | 추가 번호 | 추첨 (현지) | 등수 | 데이터 출처 | 단계 |
|---|---|---|---|---|---|---|---|
| 일본 | ロト6 | 1~43 중 6 | 보너스 1 · 같은 풀 | 월 · 목 | 5 | ちゃおすワールド | 1 |
| 일본 | ロト7 | 1~37 중 7 | 보너스 2 · 같은 풀 | 금 | 6 | ちゃおすワールド | 1 |
| 미국 | Powerball | 1~69 중 5 | Powerball 1~26 · 별도 풀 | 월 · 수 · 토 | 9 | NY Open Data | 1 |
| 미국 | Mega Millions | 1~70 중 5 | Mega Ball 1~24 · 별도 풀 | 화 · 금 | 9 | NY Open Data | 1 |
| 한국 | 로또 6/45 | 1~45 중 6 | 보너스 1 · 같은 풀 | 토 | 5 | 동행복권 JSON | 2 |
| 호주 | Saturday Lotto | 1~45 중 6 | 보조 2 · 같은 풀 | 토 | 6 | Lotterywest | 2 |
| 호주 | Oz Lotto | 1~47 중 7 | 보조 3 · 같은 풀 | 화 | 7 | Lotterywest | 2 |
| 호주 | Powerball (AU) | 1~35 중 7 | Powerball 1~20 · 별도 풀 | 목 | 9 | Lotterywest | 2 |
| 호주 | Set for Life | 1~44 중 7 | 보너스 2 · 같은 풀 | 매일 | 8 | Lotterywest | 2 |
| 호주 | Weekday Windfall (U-09) | 1~45 중 6 | 보조 2 · 같은 풀 | 월 · 수 · 금 | 6 | Lotterywest (WA 이름 Millionaire Medley, T-015) | 2 |

- 1단계는 **일본(같은 풀)과 미국(별도 풀 · 날짜 기준 회차)**으로 두 가지 번호 구조를 모두 검증해요. 한국 · 호주는 같은 엔진에 수집기만 붙이는 2단계 작업입니다.
- 범위는 **현재 규칙 기준**이에요. Mega Ball 1~24(2025-04-08~)는 NY Open Data와 공식 페이지로 확인했어요 (T-002, `harness/data-raw/T-002_rules_check.md`).
- Monday & Wednesday Lotto는 2024년 5월 이후 결과가 없어요 (Weekday Windfall로 바뀐 것으로 보임). 서호주(WA)에는 Millionaire Medley가 있어요.
- Super66, Cash 3, Lotto Strike처럼 숫자 자리를 맞히는 게임은 형태가 달라서 제외합니다.

## 4. 시스템 구성

```mermaid
flowchart LR
    B[브라우저] --> W["frontend (Next.js SSR)"]
    W -- 서버 렌더링 --> API
    B -- /api 프록시 --> API
    B -- ws --> API
    B -. 구매하러 가기 .-> SHOP[공식 판매 사이트]
    B -. 광고 .-> ADS[Google AdSense]

    subgraph API["backend (Java 17 · Spring Boot · MVC)"]
        CTRY["japan / usa / korea / australia<br/>controller · service · vo · collector"]
        ENG["common<br/>번호 생성 · 판정 · 집계 · AI · 알림 · 채팅"]
        CTRY --> ENG
    end

    CTRY --> SRC1[ちゃおすワールド] & SRC2[NY Open Data] & SRC3[동행복권] & SRC4[Lotterywest]
    ENG -- 통계 + 과거 성적 --> O[Ollama qwen3.5:4b]
    O -- 전략 JSON --> ENG
    ENG -- 연속 실패 · 지연 --> SL[Slack]
    ENG --> DB[(MySQL 8.4)]
```

### 4-1. 저장소 구조 (모노레포, 독립 프로젝트 2개)
```
lotto-service/
├─ AGENTS.md · CLAUDE.md · README.md (한국어)
├─ docs/      ARCHITECTURE.md(이 문서) · MASTER_PROMPT.md · API_CONTRACT.md · DATABASE.md · DECISIONS.md
├─ harness/   PLAN.md · TASKS.md · PROGRESS.md · TEST_PLAN.md · data-raw/
├─ memory/    CONTEXT.md · SESSION_LOG.md · USER_REQUIREMENTS.md · OPEN_QUESTIONS.md
├─ lotto-service-backend/    (Gradle · Java 17)
└─ lotto-service-frontend/   (Next.js)
```
- 브랜치: `main`(안정), `dev`(작업). 작업은 `dev`에서, Phase가 끝나면 사용자 승인 후 `main`에 병합.

### 4-2. 백엔드 패키지 (나라별 폴더 + 그 아래 MVC)
```
com.lotto
├─ LottoApplication
├─ common/                       ← 나라와 무관한 엔진 · 공통 기반
│  ├─ config/        PropertiesConfig(@ConfigurationPropertiesScan) · WebClientConfig · WebSocketConfig · SchedulingConfig
│  ├─ properties/    @ConfigurationProperties 클래스 (게임 규칙 · 수집 · AI · 알림 · 채팅 · 보관 · 광고)
│  ├─ entity/        Draw · Pick · Strategy · DrawPickStats · CollectStatus
│  ├─ repository/    Spring Data JPA (쿼리는 jpa-named-queries.properties)
│  ├─ service/       PickEngine(생성) · GradeService(판정) · StatsService(집계 · 보관) · StrategyService(AI) · CollectService(수집 흐름)
│  ├─ ai/            OllamaClient
│  ├─ notify/        SlackWebhookClient · CollectAlertService
│  ├─ chat/          ChatRoom · ChatHandler
│  ├─ controller/    공통 API (게임 목록 · 메인 통계 · 관리자)
│  ├─ vo/            공통 요청 · 응답 VO
│  └─ exception/     ErrorCode · ErrorResponse · GlobalExceptionHandler(@ControllerAdvice)
├─ japan/
│  ├─ controller/    JapanLottoController      (경로는 yml)
│  ├─ service/       JapanLottoService          (common 엔진 호출)
│  ├─ collector/     ChaosWorldClient · ChaosWorldParser
│  └─ vo/            일본 출처 파싱 VO · 일본 전용 응답이 있으면 여기
├─ usa/        (같은 구조, collector: NyOpenDataClient)
├─ korea/      (2단계, collector: DhLotteryClient)
└─ australia/  (2단계, collector: LotterywestClient)
```
- **나라별 패키지가 하는 일:** 출처 수집(collector), 나라별 API 입구(controller), 나라 단위 조립(service), 나라별 VO.
- **공통 엔진이 하는 일:** 번호 생성, 판정, 집계, AI, 알림. 나라별 controller · service는 얇게 유지하고 엔진을 호출만 한다. 같은 로직을 나라마다 복사하지 않는다.

## 5. 도메인 모델

### 5-1. 게임 규칙 (설정 파일로 정의)
```yaml
lotto:
  games:
    loto6:
      country: japan
      timezone: Asia/Tokyo
      draw-days: [MONDAY, THURSDAY]
      draw-time: "18:45"
      rules:
        - valid-from: 2000-10-05
          main:  { min: 1, max: 43, count: 6 }
          extra: { min: 1, max: 43, count: 1, pool: SAME }
          divisions: [[6,0],[5,1],[5,0],[4,0],[3,0]]
      buy-links: [...]
```
- 등수표 `divisions`는 `[본번호 일치 수(정확히), 추가 번호 일치 수(이상)]`의 목록이고, 1등부터 순서대로 처음 맞는 것이 등수예요. 과거 규칙 시대는 검증용 범위만 둡니다 (D-04). 전체 초안: `docs/API_CONTRACT.md` 부록 A.
- **규칙 시대:** 판정은 그 회차 날짜의 규칙으로 하고, 통계와 AI는 **현재 규칙 시대의 회차만** 씁니다.

### 5-2. 회차 식별
- 미국 데이터에는 회차 번호가 없고 날짜만 있어요. 그래서 모든 게임에서 회차는 **(게임, 추첨일)**로 식별하고, 회차 번호는 있으면 표시용으로 저장합니다.
- **번호를 만들 때의 대상 회차는 추첨 일정으로 계산합니다** (지금 시각 이후 가장 가까운 추첨일).

### 5-3. 테이블 (Flyway로만 변경)
| 테이블 | 주요 컬럼 | 보관 |
|---|---|---|
| `draw` | game, draw_date, draw_no(선택), main, extra, source | 영구 |
| `pick` | game, draw_date(대상), main, extra, algorithm, strategy_id, prize_rank, matched_main, matched_extra, created_at | **3주** (AI 추천은 영구, §6-4) |
| `strategy` | game, draw_date, cold_w, hot_w, window, reason, model, fallback, score(사후) | 영구 |
| `draw_pick_stats` | game, draw_date, algorithm, prize_rank, pick_count, matched_main_sum, matched_extra_sum (D-03) | 영구 |
| `collect_status` | game, consecutive_failures, last_success_at, last_error, alert_state, alerted_at | 게임당 1행 |
| `ai_status` | consecutive_failures, last_success_at, last_error, alerted_at | 1행 |

상세: [`DATABASE.md`](DATABASE.md)

## 6. 번호 생성과 AI

### 6-1. 알고리즘
| 알고리즘 | 입력 | 방식 | 같은 회차에 다시 요청하면 |
|---|---|---|---|
| `RANDOM` | 없음 | 보안 난수로 균등 추첨 | 매번 다름 |
| `SEEDED` | 생일 | SHA-256(게임:추첨일:생일:세트번호)을 시드로 추첨 | 항상 같음 |
| `NAME_SEEDED` | 이름 (U-05) | SHA-256(게임:추첨일:정규화한 이름:세트번호)을 시드로 추첨. 정규화 = 앞뒤 공백 제거 → NFKC → 소문자, 정규화 후 1~20자(yml) | 항상 같음 |
| `WEIGHTED_AI` | AI 전략 | 번호별 가중치로 비복원 추첨 | 배치에서 회차당 5세트 고정 |

- `SEEDED` · `NAME_SEEDED`는 같은 시드 → 추첨 코드(`PickEngine.seededRandom`)를 쓰고 입력만 다르다.
- 별도 풀 게임은 본번호와 추가 번호를 각자의 범위에서 따로 뽑습니다.
- **개수 선택:** 화면의 **드롭다운 1~5** (기본 1) → API `count`(1~5, 범위 밖이면 400). AI 추천은 항상 5세트.

### 6-2. 가중치 (코드)
```
w[n] = 1 + hot_w × (최근 window회 출현 수 / 최대값) + cold_w × (미출현 회차 수 / 최대값)
```

### 6-3. AI 호출 계약 (Ollama `qwen3.5:4b`)
- `POST {ollama.url}/api/chat`, `stream: false`, `format`에 **JSON 스키마**를 넣어 구조화 출력을 강제
- 사고 과정(thinking)을 끄는 옵션(`think: false`)으로 응답 시간을 줄인다. 모델이 지원하는지 STEP 0에서 확인
- 낮은 temperature(설정값), 타임아웃(설정값). 프롬프트 템플릿은 `resources/prompts/strategy.txt`
- 입력: 게임 규칙, 현재 규칙 시대의 회차 수, 자주 나온 번호, 오래 안 나온 번호, **최근 N회 자신의 전략과 성적** (§6-4)
- 출력: `{ cold_weight: 0~1, hot_weight: 0~1, recent_window: 5~50, reason: "200자 이내" }`
- 검증 실패 · 응답 없음 · 타임아웃이면 기본값 `(0.5, 0.5, 10)`, `strategy.fallback = true`

#### 6-3-1. Ollama 서버와 호출 방법 (실측 2026-12-06)
**서버:** 사용자 미니 PC (Windows 11 · Intel N100 · RAM 16GB · GPU 없음, CPU 추론)
- Ollama 0.40.19, 모델 `qwen3.5:4b`(Q4_K_M) · `translategemma:4b`(이 서비스는 안 씀)
- **Tailscale 주소로만 연다:** `http://100.94.80.30:11434`. Ollama가 Tailscale IP에만 묶여 있어 미니 PC 안에서도 `localhost`가 아니라 이 주소를 쓴다.
- **백엔드가 도는 PC는 같은 Tailscale 네트워크에 있어야 한다.** 맥(개발) · 미니 PC(운영 후보) 둘 다 해당.
- **Tailscale Serve의 `https://*.ts.net` 주소는 쓰지 않는다** (Ollama Host 검사로 403).
- **프론트엔드는 Ollama를 부르지 않는다.** 백엔드 스케줄러만 부르고, 화면은 DB에 저장된 전략 · 이유를 읽는다 (방문자마다 AI 호출 없음 — 이미 §7 구조).
- 서버 유지: 지금은 PowerShell에서 `ollama serve`를 직접 켜 둔다 → 창을 닫으면 끊긴다. 상시 운영 전에 Windows 시작 시 자동 실행으로 바꾼다 (Q-xx로 기록).

**실측 (맥 → 미니 PC, 아래 요청 그대로)**
| 항목 | 값 |
|---|---|
| JSON 스키마 출력 | ✅ 4개 필드 모두 범위 안 |
| `think: false` | ✅ 지원 (thinking 없이 바로 답) |
| 전체 시간 | **37.2초** (모델 로딩 15.6초 포함 · 이미 떠 있으면 약 21초) |
| 출력 속도 | 94토큰 / 16초 ≈ **6 토큰/초** |
| 주의 | `reason`이 입력과 다른 말을 했다 (hot이 나빴는데 "cold가 좋았다") → 이유 문장의 근거 숫자는 코드가 프롬프트에 넣고, 화면에는 "AI 설명"으로 표시한다 |

**설정 (하드코딩 금지, 값은 `.env`)**
```yaml
# application.yml
lotto:
  ai:
    enabled: ${AI_ENABLED:false}       # 끄면 바로 기본값 전략
    url: ${OLLAMA_URL:http://localhost:11434}   # .env: OLLAMA_URL=http://100.94.80.30:11434
    model: ${OLLAMA_MODEL:qwen3.5:4b}  # L3 승격 시 이 값만 바뀐다 (§6-4-1)
    path: /api/chat
    health-path: /api/tags
    temperature: 0.2
    think: false
    connect-timeout: 5s
    read-timeout: 180s                 # N100: 로딩 + 생성 최악 ~60초, 여유 3배
    keep-alive: 30m                    # 게임마다 다시 로딩하지 않게 배치 동안 유지
    concurrency: 1                     # CPU 추론, 동시에 1건만
    retry: { max-attempts: 2, backoff: 30s }  # 연결 실패 · 타임아웃만 재시도, 4xx · JSON 오류는 재시도 안 함
    prompt: classpath:prompts/strategy.txt
```
- **동시성:** 전략 호출은 회차당 게임별 1번(일본 2 + 미국 2 = 4번)뿐이다. 스케줄러에서 **순서대로** 부른다(`concurrency: 1`, 별도 스레드 풀 없이). 4번 × 최악 60초 = 4분, 결과 수집 직후 배치라 충분하다.
- **호출 전 확인:** `GET /api/tags`로 살아 있는지와 모델 존재를 본다. 실패하면 바로 기본값 전략 + `fallback=true`, `collect_status`처럼 `ai_status`(마지막 성공 시각 · 연속 실패 수)를 남기고 연속 3회 실패 시 Slack 알림(§8-3 재사용).
- **긴 입력:** 프롬프트는 요약만 넣어 500토큰 이하로 유지한다 (§6-4-1 L1). 길면 CPU에서 입력 처리 시간이 크게 는다.

**요청 예시 (STEP 0에서 실행한 것과 같음)**
```bash
curl -s http://100.94.80.30:11434/api/chat -H 'Content-Type: application/json' -d '{
  "model": "qwen3.5:4b", "stream": false, "think": false, "keep_alive": "30m",
  "options": { "temperature": 0.2 },
  "format": { "type": "object",
    "properties": {
      "cold_weight":   { "type": "number", "minimum": 0, "maximum": 1 },
      "hot_weight":    { "type": "number", "minimum": 0, "maximum": 1 },
      "recent_window": { "type": "integer", "minimum": 5, "maximum": 50 },
      "reason":        { "type": "string", "maxLength": 200 } },
    "required": ["cold_weight","hot_weight","recent_window","reason"] },
  "messages": [ { "role": "user", "content": "ロト6(1~43에서 6개). 최근 자주 나온 번호 ... 지난 5회 내 전략과 성적 ... JSON으로 답하고 reason은 한국어 한두 문장." } ]
}'
```
- 응답의 `message.content`가 JSON **문자열**이다 → 파싱 후 범위를 코드에서 다시 검증한다 (스키마를 줘도 어길 수 있다).
- 응답 DTO는 필요한 필드만: `message.content`, `done`, `total_duration`, `load_duration`, `eval_count` (소요 시간은 `strategy`에 같이 저장해 느려지면 보이게).

**테스트**
- 단위 · 통합 테스트는 **MockWebServer**(okhttp)로 흉내 낸다: 정상 JSON / 범위 밖 값 / 깨진 JSON / 타임아웃 / 연결 거부 → 마지막 넷은 기본값 + `fallback=true`, 재시도 횟수 확인.
- 실제 호출 테스트는 `@Tag("live")`로 분리해 기본 빌드에서 제외한다 (`./gradlew test -PincludeTags=live`, Tailscale 연결 필요).

#### 6-3-2. 모델 크기 비교 (4B vs 9B, Phase 2)
코드는 그대로 두고 `OLLAMA_MODEL`만 바꿔 비교한다.
| 항목 | 4B (실측) | 9B (추정, 측정으로 확인) |
|---|---|---|
| 크기 (Q4) | 약 3GB | 약 6GB |
| 출력 속도 (N100) | 약 6토큰/초 | 약 2~3토큰/초 |
| 1회 호출 | 20~40초 | 약 1~1.5분 |
- **방법:** 미니 PC에 `qwen3.5:9b`를 받고(이름은 받을 때 확인), 같은 프롬프트 10개를 두 모델에 보낸다. 지표: 형식 준수율, 기본값 비율, **이유가 입력 숫자와 맞는 비율**, 평균 · 최대 소요 시간, 메모리 사용량.
- **미니 PC 자원:** Ollama는 로또 서비스 전용이다 (번역 프로젝트 종료, U-14). 9B(약 6GB)도 메모리 예산 안 — 선택 기준은 형식(JSON) 실패율 · 응답 시간 · 설명 문장 품질 (T-016).
- **결과:** `docs/ai/MODEL_COMPARE.md`에 기록하고 선택을 `D-xx`로 남긴다. 당첨 확률은 어느 쪽도 랜덤과 같다 — 비교 대상은 설명의 정확도와 속도다.
- L3 학습의 기본 모델은 여기서 고른 모델을 따른다.

### 6-4. AI 학습 (3단계)

> 정직한 전제: 추첨은 매번 독립된 무작위라서 **어떤 학습도 당첨 확률을 올리지 못한다.** 여기서 "학습"은 AI가 자기 결과를 보고 전략을 바꾸는 과정을 만들고, 그 결과를 랜덤과 비교해 공개하는 것이다. 서비스의 재미와 AI 공부가 목적이다.

| 단계 | 방식 | 누가 배우나 | 시기 |
|---|---|---|---|
| **L1. 성적 피드백** | 매 회차 AI 5세트의 성적(평균 일치 수, 등수)을 `strategy.score`에 기록 → 다음 프롬프트에 "최근 10회 내 전략과 성적, 같은 회차 랜덤의 성적"을 넣는다 | 모델 (프롬프트 안에서) | 1단계 |
| **L2. 백테스트 + 밴딧** | 과거 2,000여 회를 시간 순서대로 재생(미래 데이터 사용 금지)하며 전략 후보(cold · hot · window 격자)를 평가. 운영 중에는 Thompson Sampling으로 후보를 고르고, AI는 고른 후보를 다듬고 설명한다 | 코드 (수치로 측정) | 2단계 |
| **L3. 파인튜닝 실험** | 쌓인 (통계, 전략, 성적) 데이터로 `qwen3.5:4b`에 LoRA 학습 | 모델 가중치 | 3단계 · 선택 |

- **L3은 실험으로만 둔다.** 정답 신호가 무작위라서 성능 향상은 기대하기 어렵다. 대신 "파인튜닝 전 · 후 모델이 JSON 형식을 더 잘 지키는지, 설명이 더 일관적인지"처럼 측정 가능한 목표로 한다.
- **성적 공개:** 화면에 "AI 전략 vs 랜덤" 누적 비교 (평균 일치 수, 등수별 개수)를 그대로 보여준다.
- 이를 위해 **AI 추천 번호와 전략은 3주 보관 정책의 예외로 영구 보존**한다 (회차당 5줄).

#### 6-4-0. L2 상세 (T-017, 2026-12-07)
- **후보(arm):** `cold × hot × window` 격자 (설정값). 각 후보의 성적 = 베타 분포 `Beta(1 + 맞은 본번호 수, 1 + 틀린 본번호 수)`.
- **재생(백테스트):** 현재 규칙 시대의 회차를 오래된 것부터 하나씩, **그 회차 직전까지의 기록만으로** 후보마다 AI와 같은 엔진(`PickEngine.weighted`)으로 세트를 만들고 실제 결과와 비교해 성적을 더한다. 난수는 고정 시드(재현 가능).
- **운영:** 실제 결과는 모든 후보에 대해 계산할 수 있으므로(반사실 평가) 새 회차가 판정될 때마다 **마지막으로 반영한 회차 이후만** 같은 방식으로 이어서 재생한다. 처음 · 규칙 시대 변경 · 격자 변경 때는 처음부터 다시.
- **선택:** Thompson Sampling — 후보마다 베타 분포에서 하나씩 뽑아 가장 큰 후보.
- **AI 역할:** 프롬프트에 고른 후보와 상위 후보 성적 요약을 넣고, AI는 고른 값을 **정해진 폭 안에서만** 조정하고 이유를 쓴다. 폭을 넘으면 고른 값 그대로.
- **AI가 꺼져 있거나 실패:** 고른 후보를 그대로 쓰고 `fallback=true`, 이유는 코드가 성적 수치로 만든 문장(`messages.properties`). 지금의 고정 기본값(0.5/0.5/10)은 후보 성적이 없을 때만 쓴다.
- **기대치:** 후보 간 차이는 무작위 잡음 수준이 정상이다. 화면 · 보고서에 랜덤 기대값(뽑는 개수 ÷ 범위)과 나란히 보여준다.

#### 6-4-1. 자동 학습 파이프라인
"JSON을 주고 읽어"는 **L1(프롬프트 안 학습)** 이다. 모델은 그대로이고, 매번 요약을 읽고 그 자리에서만 참고한다. 모델 자체를 바꾸는 것은 **L3(파인튜닝)** 이고, 이건 Ollama가 못 한다 — 바깥(Python)에서 학습한 결과를 Ollama에 넣는다.

| 단계 | 언제 | 자동 여부 | 하는 일 |
|---|---|---|---|
| L1 | 매 회차 결과 수집 직후 | 자동 (스케줄러) | 성적 계산 → `strategy.score` 저장 → 다음 프롬프트에 **요약**(최근 10회 전략 · 성적 · 랜덤 대비)만 넣는다. 2,000회 원본을 통째로 넣지 않는다 (4B 모델은 길면 못 따라온다) |
| L2 | 매 회차 결과 수집 직후 | 자동 (스케줄러) | 밴딧의 후보별 성적(베타 분포) 갱신. 백테스트는 규칙 시대가 바뀌거나 후보 격자를 바꿀 때만 다시 돌린다 |
| L3 | 월 1회 (설정값) | 자동 (미니 PC 스크립트 + Kaggle CLI), **모델 교체만 사용자 승인** | 아래 6단계 |

**L3 배치 (Python, 백엔드와 분리된 `lotto-service-trainer/`, 미니 PC의 Windows 작업 스케줄러가 월 1회 실행)**

```
미니 PC 스크립트 ─1→ 백엔드 JSONL 내보내기 API
              ─2·3→ kaggle datasets version / kaggle kernels push (GPU 노트북 학습)
              ─4→ kaggle kernels status 확인 → kaggle kernels output (GGUF 받기) → ollama create
              ─5→ 백엔드 평가 API → docs/ai/EVAL_YYYYMM.md
              ─6→ Slack "승격 후보" → 사용자가 OLLAMA_MODEL 변경
```
1. **내보내기:** 백엔드 관리자 API가 학습 데이터를 JSONL로 낸다. 한 줄 = 한 회차.
   ```json
   {"messages":[
     {"role":"system","content":"너는 로또 가중치 전략가다. JSON으로만 답한다."},
     {"role":"user","content":"<그 회차 직전까지의 통계 요약 + 최근 성적, 실제 프롬프트와 같은 형식>"},
     {"role":"assistant","content":"{\"cold_weight\":0.3,\"hot_weight\":0.6,\"recent_window\":15,\"reason\":\"...\"}"}]}
   ```
   assistant 정답 = **그 회차에서 백테스트상 가장 성적이 좋았던 후보**(L2 결과) + 규칙으로 만든 이유 문장. 미래 데이터가 user 쪽에 섞이지 않게 회차 순서로 자른다.
2. **나누기:** 시간 순서로 앞 80% 학습 / 뒤 20% 평가 (섞지 않는다).
3. **학습:** LoRA(QLoRA 4bit). **Kaggle GPU 노트북에서 Unsloth로** 돌린다. 스크립트가 JSONL을 **비공개** Kaggle 데이터셋으로 올리고(`kaggle datasets version`), 노트북을 실행한다(`kaggle kernels push`, `kernel-metadata.json`에 `enable_gpu: true` · `enable_internet: true` · `dataset_sources`). 학습 대상은 Hugging Face의 Qwen 원본 가중치(Ollama 파일이 아님). 기본 모델은 운영 중인 모델(4B 또는 9B, §6-3-2)을 따른다. JSONL에는 개인정보 없이 통계 · 전략 데이터만 들어간다. Kaggle이 막히면 Google Colab에서 같은 노트북을 손으로 실행한다(예비).
4. **변환 · 등록:** 노트북 안에서 LoRA를 원본에 합치고 GGUF(Q4_K_M)로 저장(Unsloth 내장 기능) → 스크립트가 `kaggle kernels status`로 끝날 때까지 기다린 뒤 `kaggle kernels output`으로 받음(4B 약 3GB, 9B 약 6GB) → 크기 · 해시 확인 → `Modelfile`(`FROM ./lotto-qwen.gguf` + 원본과 같은 템플릿) → 미니 PC에서 `ollama create lotto-qwen:YYYYMM`. (Unsloth가 `qwen3.5`를 지원하는지는 실행 시점에 확인)
5. **평가:** 평가 구간에서 기존 모델과 비교 — JSON 형식 준수율, 범위 위반 수, 기본값(fallback) 비율, 백테스트 평균 일치 수, 랜덤 대비. 결과를 `docs/ai/EVAL_YYYYMM.md`로 남긴다.
6. **승격:** 기준을 넘으면 Slack으로 "승격 후보" 알림 → **사용자 승인 후** `OLLAMA_MODEL` 값만 바꾼다. 이전 모델은 지우지 않고 남겨 바로 되돌릴 수 있게 한다.

- **하드웨어:** 미니 PC(N100, GPU 없음)와 맥(M3 8GB)으로는 4B 학습이 사실상 안 된다 (CPU는 수십 배 느리고, 8GB는 메모리 부족). 그래서 **학습만 무료 클라우드 GPU, 실행은 미니 PC**로 나눈다.
- **자동화 범위:** 1~6 전부 미니 PC 스크립트가 순서대로 한다. 사람이 하는 일은 **승격 승인(`OLLAMA_MODEL` 변경) 하나**다. 어느 단계든 실패하면 거기서 멈추고 Slack으로 알리며, 운영 모델은 그대로 둔다.
- **비밀값:** `KAGGLE_USERNAME` · `KAGGLE_KEY`는 미니 PC 환경 변수(또는 `%USERPROFILE%\.kaggle\kaggle.json`)에만 둔다. 저장소 · 로그 · 커밋 금지. 백엔드 API는 `ADMIN_TOKEN`으로 부른다.
- **시작 전 확인 (Phase 3 첫 Task):** Kaggle 무료 GPU 주간 한도 · 노트북 최대 실행 시간 · API로 GPU 노트북을 실행하는 것이 현재 약관상 허용되는지 · Unsloth의 `qwen3.5` 지원 여부. 하나라도 안 되면 그 단계만 수동(Colab)으로 돌린다.
- **기대치:** 번호 적중은 좋아지지 않는다. 좋아질 수 있는 건 형식 준수 · 응답 속도(짧은 프롬프트) · 설명 일관성이다. 평가 보고서도 이 기준으로 쓴다.

## 7. 판정 · 집계 · 보관

```mermaid
sequenceDiagram
    participant C as 나라별 collector
    participant G as GradeService
    participant S as StatsService
    participant A as StrategyService
    participant O as Ollama
    C->>G: 새 회차 (게임, 추첨일)
    G->>G: 그 회차 대상 번호 전부 판정
    G->>S: 판정 끝
    S->>S: 알고리즘 × 등수별 개수 → draw_pick_stats
    S->>A: AI 전략 성적 기록 (strategy.score)
    S->>S: 판정 끝 · 21일 지난 pick 삭제 (AI 제외)
    A->>O: 다음 회차 전략 요청 (통계 + 최근 성적)
    O-->>A: 전략 (실패 시 기본값)
    A->>A: 다음 회차 AI 5세트 생성
```

- **메인 화면 표:** 게임별 최근 회차 행, 1~5등 개수 열. 등수가 5개보다 많은 게임은 "6등 이하" 한 열로 합친다.

  | 회차 | 만든 번호 | 1등 | 2등 | 3등 | 4등 | 5등 | 6등 이하 |
  |---|---|---|---|---|---|---|---|
  | 第2160回 (12/3) | 1,204 | 0 | 0 | 1 | 9 | 31 | – |

- **보관:** 집계 후 원본 번호는 만든 지 21일(설정값)이 지나면 매일 1회 삭제. AI 추천은 예외.
- 집계는 같은 회차를 다시 계산해도 결과가 같다 (재실행 안전).

## 8. 수집과 Slack 알림

### 8-1. 출처별 수집기
| 나라 | 출처 | 방식 | 백필 |
|---|---|---|---|
| 일본 | ちゃおすワールド | JS 데이터 파일 2개(번호 · 날짜/당첨금)를 하루 1회 통째로 받음 | 가능 (1회부터) |
| 미국 | NY Open Data | `data.ny.gov/resource/{id}.json`, 날짜 기준 | 가능 (PB 2010~, MM 2002~) |
| 한국 | 동행복권 | `/lt645/selectPstLt645InfoNew.do` JSON, 한 번에 10회, 회차 커서(`srchDir` · `srchLtEpsd` · `srchCursorLtEpsd`, `harness/data-raw/T-014_dhlottery_api.md`) | 가능 (1회부터) |
| 호주 | Lotterywest | `/api/games` JSON 한 번에 5게임(실행당 1요청), 게임별 최근 10회, 게임 ID · 회차 증가 폭은 설정 (`harness/data-raw/T-015_lotterywest_api.md`) | 불가 (2026-12-07부터 쌓음, 10회 넘게 밀리면 빠진 회차 경고) |
| 공통 | 관리자 직접 입력 | 관리자 API로 회차 · 날짜 · 번호 입력 | 예비 수단 |

- 외부 HTTP는 **WebClient**(Spring MVC 앱 안에서 사용, 배치 경계에서만 timeout과 함께 block).
- 외부 호출 중에는 DB 트랜잭션을 열지 않는다 (호출 → 검증 → 짧은 트랜잭션으로 저장).

### 8-2. 일본 출처 상세 (ちゃおすワールド)
みずほ銀行은 CSV와 HTML 모두 프로그램 요청에 403을 줘서(우회하지 않음), 개인 사이트를 씁니다. 사용자 결정으로 진행 (2026-12-06).

- **기본 주소 (yml `lotto.collector.japan.base-url`):** `https://www.ne.jp/asahi/chaosworld/loto6/` — 아래 파일 이름을 이 뒤에 붙인다 (예: `…/loto6/data7_basic.js`). ロト7 파일도 같은 `loto6/` 경로에 있다. 2026-12-06 네 파일 모두 HTTP 200 확인.

| 게임 | 번호 파일 | 날짜 · 당첨금 파일 | 확인 결과 |
|---|---|---|---|
| ロト6 | `data_basic.js` | `data_prize.js` | 1~2160회, 빠짐 없음 |
| ロト7 | `data7_basic.js` | `data7_prize.js` | 1~706회, 빠짐 없음 |

- 형식: Shift_JIS JavaScript 배열.
  - 번호 파일: `회차, 본번호…, 보너스…` 반복 (ロト6 8칸, ロト7 10칸).
  - 날짜 파일: `"dummy"` 다음 `"2000/10/5", 등수별 금액…` 반복 (ロト6 6칸, ロト7 7칸). n번째 묶음이 n회차.
- 공식 데이터와 대조한 4개 회차가 모두 일치했어요.
- **안전장치:** 회차 연속성 · 범위 · 개수 검사에 하나라도 실패하면 파일 전체를 버리고 수집 실패로 처리. 이미 저장된 회차가 달라져 있으면 덮어쓰지 않고 Slack 알림.
- 화면 문구: "출처: 비공식 집계 사이트, 공식 결과는 みずほ銀行에서 확인".
- 요청은 하루 1회로 제한한다.

### 8-3. 실패와 알림
- **실패 아님:** 새 회차 없음 (404, 빈 결과)
- **실패:** HTTP 오류(403 등), 타임아웃, 파싱 오류, 규칙 위반 데이터
- **지연:** 예정 추첨일 + 여유 시간(설정값)이 지났는데 새 회차 없음
- 게임별 **연속 3회 실패**(설정값) 또는 **지연** 시 Slack 1회. 같은 사고로 반복 알림 없음. 복구 시 1회.
- 메시지 예: `[lotto] ロト6 수집 3회 연속 실패 · 마지막 성공 12/3 · 원인: HTTP 403`
- **구현 재사용:** `spring-slack-notification-test`의 `SlackWebhookClient`(웹훅 URL 검증, 응답 `ok` 확인), `SlackProperties`(`SLACK_WEBHOOK_URL`). 그 프로젝트의 Controller는 가져오지 않는다. 이 프로젝트 규칙에 맞게 HTTP 호출은 WebClient로 바꾼다.
- 웹훅 URL은 로그 · 응답에 남기지 않는다. 알림 실패가 수집을 멈추게 하지 않는다.

## 9. 구매하러 가기

| 국가 | 링크 (공식 · 정식 판매처만) | 조건 |
|---|---|---|
| 일본 | 宝くじ公式サイト, 楽天銀行 | 일본 계좌 등 필요 |
| 한국 | 동행복권 온라인 구매 | 회원가입, 주간 구매 한도 |
| 미국 | Powerball · Mega Millions 공식 사이트 판매 안내 | 일부 주에서만, 그 주 안에 있어야 함 |
| 호주 | The Lott (WA 외), Lotterywest (WA) | 호주 거주, 18세 이상 |

- 번호를 미리 채워 넘기는 공개 링크 형식은 찾지 못했다 → **"번호 복사" + "구매하러 가기"**.
- 새 탭(`rel="noopener"`), "외부 사이트 · 거주자만 구매 가능 · 연령 제한" 문구. 제휴 링크 없음.
- 링크는 게임 설정(`buy-links`)에 둔다.

## 10. 광고 (Google AdSense, 2단계)
- **위치:** 데스크톱은 **오른쪽 사이드바** 하나(160×600, 창 폭 1280px 이상, 본문을 창에 맞춰 줄여 자리를 만듦, 스크롤을 따라옴 — AdSense는 따라오는 광고를 한 화면에 하나만 허용), 모든 폭에서 페이지 맨 아래(푸터 위) 한 곳, 데스크톱 728×90 · 모바일 320×100. 채팅 페이지는 제외.
- **두지 않는 곳:** 번호 생성 버튼, 구매하러 가기 버튼, 채팅 입력창 바로 옆 (실수 클릭 유도 금지 정책).
- **구현:** 프론트 `AdSlot` 컴포넌트. 클라이언트 ID(`NEXT_PUBLIC_ADSENSE_CLIENT`), 슬롯 ID(`NEXT_PUBLIC_ADSENSE_SLOT`)는 환경변수. 클라이언트 ID가 비어 있으면 스크립트를, 슬롯 ID가 비어 있으면 칸을 넣지 않음. 광고 자리는 미리 크기를 잡아 레이아웃 흔들림(CLS) 방지.
- **함께 필요한 것:** `ads.txt`, 개인정보처리방침 페이지, 쿠키 동의(CMP, 유럽 · 영국 방문자 대상), 채팅 모니터링(사용자 작성 콘텐츠도 광고 정책 대상).
- **확인 필요:** 복권 관련 콘텐츠는 AdSense에서 제한 카테고리로 분류될 수 있어 광고가 적게 붙거나 승인이 늦을 수 있음. 신청 전 정책 확인.

## 11. 채팅 · API · 화면

### 11-1. 채팅
- WebSocket, 로그인 없이 닉네임만. IP당 5초 1개, 200자, 닉네임 12자, 링크 · 금칙어 차단, 12시간 후 삭제, 관리자 삭제 · IP 차단 (모든 수치는 설정값).
- 메모리 저장. 서버를 여러 대로 늘릴 때 Redis로 옮긴다.

### 11-2. API (경로는 yml)
| 메서드 | 경로 (기본값) | 설명 |
|---|---|---|
| GET | `/api/games` | 게임 목록, 현재 규칙, 다음 추첨일, 구매 링크 |
| GET | `/api/stats/draws?game=&limit=` | 회차별 등수 개수 (메인 표) |
| GET | `/api/stats/ai?game=` | AI vs 랜덤 누적 성적 |
| GET | `/api/{country}/{game}/draws/latest` | 최신 당첨 번호 |
| POST | `/api/{country}/{game}/picks` | `{algorithm, count(1~5), birthday?, name?}` → 번호 세트 목록 |
| GET | `/api/{country}/{game}/recommendations` | 다음 회차 AI 5세트 + 전략 이유 |
| POST | `/api/admin/collect` · `/api/admin/draws` | 수집 즉시 실행 · 직접 입력 |
| GET | `/api/admin/collect/status` | 게임별 수집 상태 |
| DELETE · POST | `/api/admin/chat/...` | 메시지 삭제, IP 차단 |

### 11-3. 화면 (Next.js)
- **디자인은 Claude 담당**, 기능 · 연동은 Codex. 디자인 기준은 `lotto-service-frontend/DESIGN.md`. 도구: Hallmark · unslop (**설치됨**), 21st.dev Magic MCP · Astryx (미설치, Astryx는 StyleX 기반이라 Tailwind와 택일).
- **1단계 (간단한 사이트):** 한국어. 메인(게임별 최신 번호 + 회차별 등수 표), 게임 페이지(번호 만들기: 방식 선택 랜덤 · 내 생일 · 내 이름 + 입력칸 + 1~5 드롭다운, AI 추천 + 이유, 번호 복사 · 구매하러 가기), 채팅.
- **2단계:** 다국어(ja · ko · en, URL로 구분), SEO(메타 태그 · sitemap · 회차별 페이지), 광고, AI 성적 페이지.

## 12. 설정 · 코드 규칙 (요약, 상세는 AGENTS.md)
- **yml · env (U-01):** `application.yml`(공통) + `application-local.yml` · `-dev.yml` · `-prod.yml` (· `-test.yml`), 환경 변수 파일도 `lotto-service-backend/.env.local` · `.env.dev` · `.env.prod`로 같은 프로필 이름을 쓴다 (workspace_dev 방식). **비밀값(DB 비밀번호 · 웹훅 · 토큰)은 환경과 상관없이 `.env.secret` 하나에만** 둔다. Git 제외는 `-local` 파일과 `.env.secret`, `.env.dev` · `.env.prod`는 비밀값 없이 커밋한다 (public 저장소). 템플릿 파일은 두지 않고 키 목록은 README에 적는다.
- **바인딩:** `@ConfigurationProperties` 클래스(`common/properties`) + `PropertiesConfig`의 `@ConfigurationPropertiesScan`. 흩어진 `@Value` 대신 이걸 쓴다.
- **API 경로:** `@GetMapping("${lotto.api.path.xxx}")` 처럼 yml에서 읽는다.
- **쿼리:** 파생 메서드(`findBy…`) 우선. 직접 쓰는 JPQL은 `META-INF/jpa-named-queries.properties`에 둔다. Java 코드 안 `@Query` 문자열 금지.
- **문구:** 오류 메시지는 `messages.properties`, AI 프롬프트는 `resources/prompts/`.
- **로그 (U-04):** 수집 · 저장 · 판정 · AI 호출 · 알림은 SLF4J 여러 줄 블록으로 남긴다. 형식은 `AGENTS.md` §4.1.
- **스키마:** Flyway `V{n}__{설명}.sql`, `ddl-auto: validate`.
- **스타일:** retro-japan `AGENTS.md` §4와 같은 규칙 (Lombok `@Getter`/`@Builder`/`@RequiredArgsConstructor`/`@Slf4j`, `final` 지역 변수, `@ControllerAdvice` + `ErrorResponse`, `@Data` 금지 등).

## 13. 확인 결과 (2026-12-06, 개발 PC에서 일반 HTTP 요청)

| 항목 | 결과 |
|---|---|
| 일본 (みずほ銀行) | ❌ CSV · HTML 모두 프로그램 요청에 403. 우회하지 않음 |
| 일본 (ちゃおすワールド) | ✅ 1회부터 최신까지 전부, 날짜 · 당첨금 포함. **사용** |
| 미국 (NY Open Data) | ✅ 토큰 없이 JSON. 회차 번호 없음(날짜 키). Powerball은 `winning_numbers` 마지막 숫자, Mega Millions는 `mega_ball` 필드 |
| 한국 (동행복권) | ✅ 예전 API(`common.do?method=getLottoNumber`)는 폐지. 새 내부 JSON API는 동작 (문서 없음, 바뀔 수 있음) |
| 호주 (The Lott) | ❌ 403 |
| 호주 (Lotterywest) | ✅ `/api/games` JSON, 등수표 포함. 게임별 최근 10회만 |
| Ollama `qwen3.5:4b` | ✅ 미니 PC(N100) · Tailscale `100.94.80.30:11434`. JSON 스키마 출력 · `think:false` 동작, 37초(로딩 15.6초 포함). §6-3-1 |
| 광고 · 표시 규제 | ⏸ 법률 판단이라 확인 못 함. 상용화 전 국가별 확인 |

## 14. 결정이 필요한 것
(없음)

해결됨: 호주 평일 게임 = Weekday Windfall(전국, U-09) · 1~2등 당첨 번호도 3주 뒤 정리, 회차별 등수 개수만 영구 (U-03) · AI 추천 영구 보존 (§6-4 학습에 필요) · 일본 출처 ちゃおすワールド (사용자 결정) · 호주는 최근 10회부터 쌓기.

## 15. 단계

| Phase | 내용 |
|---|---|
| **1** | 하네스 구성 · 백엔드 골격 · 게임 규칙 엔진 · 일본 + 미국 수집 · 생성(1~5세트) · 판정 · 집계 · 3주 보관 · AI 전략 + L1 성적 피드백 · Slack 알림 · 채팅 · 관리자 API · **간단한 한국어 사이트** |
| 2 | Claude 디자인 작업(T-010) · 한국 · 호주 수집기 · AI L2(백테스트 + 밴딧) · **AI 모델 4B vs 9B 비교(§6-3-2)** · 다국어 · SEO · AdSense · AI 성적 페이지 |
| 3 | LINE 로그인 · 알림 · **AI L3 자동 학습(§6-4-1: JSONL 내보내기 · 평가 API, 미니 PC 스크립트 `lotto-service-trainer/` + Kaggle CLI, 승인 후 승격)** · Redis(채팅 · 제한 · 캐시) · Kafka("새 회차" 이벤트) |

## 16. 변경 이력
> 설계가 바뀌면 여기에 한 줄 추가한다. 절차는 `docs/MASTER_PROMPT.md` §8-1.

| 날짜 | ID | 바뀐 섹션 | 요약 |
|---|---|---|---|
| 2026-12-06 | – | 전체 | 개발 착수 전 기준선 (Java 17 · 나라별 패키지 · 일본 + 미국 Phase 1 · AI 학습 L1~L3 · AdSense · Claude 디자인 담당) |
| 2026-12-06 | – | §6-3-1 · §6-4-1 · §15 | 개발 환경 Ollama 호출 방법 추가, L1~L3 자동 학습 파이프라인 확정 (L3는 실험이 아닌 Phase 3 정식 작업, 모델 교체는 사용자 승인) |
| 2026-12-06 | – | §6-3-1 · §6-4-1 · §13 | Ollama 서버를 사용자 미니 PC(N100, Tailscale)로 확정하고 실측 반영. L3 학습은 무료 클라우드 GPU(Kaggle/Colab)에서 하고 미니 PC는 실행만 |
| 2026-12-06 | – | §6-3-2 · §6-4-1 · §15 | 4B vs 9B 비교를 Phase 2에 추가. L3를 Kaggle CLI로 자동화(미니 PC 스크립트), 사람은 승격 승인만. `docs/FLOW.md`(전체 흐름 다이어그램) 작성을 T-002에 추가 |
| 2026-12-06 | U-01 | §12 | 설정 · env 파일을 local · dev · prod 프로필 이름으로 나누고, 비밀값은 `.env.secret`으로 분리. local · secret만 Git 제외 |
| 2026-12-06 | U-03 | §14 | 1~2등 당첨 번호 보존 예외 없음. 회차별 1~5등 개수(`draw_pick_stats`)만 영구 |
| 2026-12-06 | D-03 · D-04 · D-05 | §3 · §5-1 · §5-3 | Mega Ball 1~24 확인, 등수표 의미 확정 · 과거 시대는 범위만, `draw_pick_stats`에 일치 수 합계, `ai_status` 테이블 추가 (T-002) |
| 2026-12-06 | U-04 | §12 | 수집 · 저장 · AI 호출 과정을 SLF4J 여러 줄 블록으로 로깅 (`AGENTS.md` §4.1) |
| 2026-12-06 | D-06 | §5-3 | JDBC URL에 `serverTimezone` 쓰지 않음 (UTC 시각 9시간 밀림, T-006에서 발견) |
| 2026-12-06 | U-05 | §2 · §6-1 · §11-3 | 번호 생성 `NAME_SEEDED`(내 이름 + 추첨일) 추가, 이름은 저장 · 로깅 안 함 |
| 2026-12-06 | – | §8-2 | ちゃおすワールド 기본 주소 `https://www.ne.jp/asahi/chaosworld/loto6/` 추가 (yml `lotto.collector.japan.base-url`, 사용자 제공) |
| 2026-12-07 | U-06 | §2 | 화면 전면 재작업: 우주 테마 · 나라별 페이지(`/[country]`) · 문구 JSON · 게임 로고 (T-011) |
| 2026-12-07 | U-07 | §2 | 채팅 옆 칸 제거(기능 유지), 결과 → 번호 만들기 · AI 순서, AI 세트 한 줄 · 모델 표시 제거, 최근 5회 등수, 행성 → 번호 별자리 (T-012) |
| 2026-12-07 | U-08 | §2 | 우주는 색감만(별 배경 · 별자리 제거, 나라 색 그라데이션), 메인 가운데 이름 + 호버 추첨기 (T-013) |
| 2026-12-07 | U-09 | §3 · §14 | 호주 평일 게임 Weekday Windfall(전국) 확정, Q-01 해결 |
| 2026-12-07 | – | §8-1 | 동행복권 API 요청 방식 확인 (회차 커서, T-014) |
| 2026-12-07 | T-015 | §3 · §8-1 | 호주 5게임 수집 (Lotterywest). Weekday Windfall = WA Millionaire Medley(같은 회차 · 요일 · 1등 전국 당첨자 일치), Saturday Lotto 회차는 2씩 증가 |
| 2026-12-07 | T-017 | §6-4-0 | L2 상세: 후보 격자 · 반사실 재생 · Thompson Sampling, AI 없으면 고른 후보 그대로 |
| 2026-12-07 | U-10 · T-018 | §11 · API | 다국어 `/ko` · `/ja` · `/en`, 페이지마다 한 언어(게임 이름 포함). 추천 응답에 재생 숫자(`replayDraws` · `armHitRate` · `randomHitRate`, V3) |
| 2026-12-07 | T-019 | §11 · API | SEO: 회차별 페이지 · sitemap · hreflang. API `draws/{drawDate}` · `draws`(날짜 목록) 추가 |
| 2026-12-07 | U-11 | §11 | AI 성적 페이지 제외 (API는 유지) |
| 2026-12-07 | U-12 · T-020 | §11 | 나라 → 그 나라 언어로 이동, fallback 문구 제거, 추첨기 가라앉기 |
| 2026-12-07 | U-13 | §15 · DEPLOY | 미니 PC 운영 배포 확정: Cloudflare 도메인 + Tunnel, MySQL Docker, Google Drive 백업, 수동 복원 (`docs/DEPLOY.md`) |
| 2026-12-07 | T-021 | §15 · DEPLOY §9 | 채팅 신뢰 프록시 IP(`CF-Connecting-IP`), 채팅 주소 현재 호스트 기준, Docker · compose · 배포/백업/복원 스크립트 |
| 2026-12-07 | U-14 | §6-3 · DEPLOY §1 · §2 | 번역 프로젝트 종료 → 미니 PC Ollama는 로또 전용, 9B도 메모리 예산 안 |
| 2026-12-08 | U-14 · T-021 | §15 · DEPLOY §7 | 미니 PC 첫 운영 배포(`www.everylottoai.com`). 모델 `qwen3.5:4b` 확정, 백업 복원으로 DB 시작, Tunnel은 `/api`만(`/ws` 닫음) |
| 2026-12-08 | U-15 · T-022 · T-023 | §11 · §6-3 · API_CONTRACT | 메인 한 줄 표시 · 게임 탭 원어, `strategy.reason_ja/en`(V4) · 추천 API `reasonJa/En`, `POST /api/admin/batch`(202/409, 설명만 재생성) |
| 2026-12-08 | U-16 · T-024 | §9 알림 | 배치 끝 Slack 요약(수집 · 전략 · 문제) |
| 2026-12-08 | U-16 | §9 알림 | Slack 배치 요약에서 다음 회차 전략 제외(수집 · 문제만). main 대비 dev 차이 문서 `docs/DEV_CHANGES.md` |
| 2026-12-08 | U-17 · T-026 | §15 · DEPLOY | main 병합 → Jenkins → backup · deploy 자동 배포(`docs/CICD.md`), 배포 성공 후 이미지 정리(이번 · 직전 태그만) |
| 2026-12-09 | T-028 · U-17 | §15 · JENKINS | 미니 PC Jenkins 설치 · 폴링 · 운영 매뉴얼과 최종 Pipeline(`docs/JENKINS.md`), Jenkins 포트 8090 · localhost 전용 |
| 2026-12-10 | U-18 · T-029 · T-027 · D-07 | §15 · DEPLOY §6 · §7 · CICD · JENKINS | 블루-그린 무중단 배포(backend · frontend blue/green + Caddy proxy, `caddy reload` 전환, `-Rollback`), 배포는 저장소 `Jenkinsfile` 파이프라인이 docker compose로 직접(Sync · Plan · Backup · Build · Start · Switch · Finish · Slack, `deploy.ps1`은 예비), Tunnel 경로는 `http://proxy:80` 하나, 배포 금지 시간 |
| 2026-12-25 | U-19 · T-030 | §10 | AdSense 스크립트 · `ads.txt` · 좌우 칸(1650px 이상). `NEXT_PUBLIC_ADS_ENABLED` 대신 클라이언트 · 슬롯 ID가 비어 있으면 꺼짐 |
| 2026-12-25 | U-19 · T-030 | §10 | 광고 칸을 1280px부터 보이게(본문 폭 유동), 오른쪽 칸은 스크롤을 따라옴 |
| 2026-12-25 | U-19 · T-030 | §10 | 페이지 맨 아래 광고 칸 추가. 세 칸이 광고 단위 ID 하나(`NEXT_PUBLIC_ADSENSE_SLOT`)를 같이 쓴다 |
| 2026-12-25 | U-19 · U-20 · T-031 | §10 · §11 | 왼쪽 광고 칸 삭제, 개인정보처리방침 `/{ko·ja·en}/privacy`(푸터 링크 · sitemap) |
| 2026-12-25 | U-19 · T-030 | §10 | 오른쪽 광고 칸은 AdSense 승인 전까지 주석 처리 |
