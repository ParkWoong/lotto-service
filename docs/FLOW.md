# FLOW — 전체 흐름

> Phase 1 구현을 기준으로 호출 순서와 데이터 흐름을 보여준다. 설계 이유는 [ARCHITECTURE.md](ARCHITECTURE.md), 스키마 설계는 [DATABASE.md](DATABASE.md), API 계약은 [API_CONTRACT.md](API_CONTRACT.md)에서 확인한다.

## 1. 시스템 구성도

Next.js는 서버 렌더링에 백엔드 조회 API를 사용하고 브라우저의 번호 생성 요청을 프록시한다. 브라우저는 채팅 WebSocket에 직접 접속한다. Ollama는 배치의 전략 생성에 사용한다. 점선은 Phase 2 · 3 예정 기능이다.

```mermaid
flowchart LR
    U[사용자 브라우저]

    subgraph APP["서비스 실행 환경"]
        FE["lotto-service-frontend<br/>Next.js :3000"]
        BE["lotto-service-backend<br/>Spring Boot MVC :8080"]
        DB[("MySQL 8.4<br/>Docker lotto-mysql")]
    end

    OL["미니 PC · Ollama :11434<br/>OLLAMA_URL · OLLAMA_MODEL"]

    U -->|"페이지 · POST /api 프록시"| FE
    U -->|"WebSocket · lotto.chat.path"| BE
    FE -->|"서버 조회 · /api 프록시 · BACKEND_URL"| BE
    BE --> DB
    BE -->|"배치 AI 요청 · Tailscale"| OL
    BE -->|"ChaosWorldClient · JS 파일 2종"| CW["ちゃおすワールド"]
    BE -->|"NyOpenDataClient · 날짜순 JSON 페이지"| NY["NY Open Data"]
    BE -->|"SlackWebhookClient · 실패 · 지연 · 복구"| SL["Slack"]
    U -->|"구매 링크"| SHOP["공식 복권 사이트"]

    BE -.-> KR["Phase 2 · 한국 · 호주 수집기"]
    BE -.-> RK["Phase 3 · Redis · Kafka"]
    OL -.-> KG["Phase 3 · Kaggle 학습 · GGUF"]
```

## 2. 패키지 구조도

나라별 컨트롤러는 `CountryLottoController`의 공통 API 메서드를 공유한다. `CollectService`는 `DrawCollector` 인터페이스로 나라별 수집기를 호출한다.

```mermaid
flowchart TB
    subgraph JP["com.lotto.japan"]
        JC[JapanLottoController]
        JCL[ChaosWorldClient] --> JCP[ChaosWorldParser]
    end
    subgraph US["com.lotto.usa"]
        UC[UsaLottoController]
        UCL[NyOpenDataClient]
    end
    subgraph CM["com.lotto.common"]
        CC[CountryLottoController] --> PS[PublicLottoService]
        PC[PublicLottoController] --> PS
        AC[AdminController] --> CS[CollectService]
        AC --> CH[ChatHandler]
        WS[WebSocketConfig] --> CH
        SC[LottoScheduler] --> BS[LottoBatchService]
        SC --> ST[StatsService]
        BS --> CS
        BS --> ST
        BS --> AS[StrategyService]
        PS --> PE[PickEngine]
        ST --> GS[GradeService]
        AS --> PE
        AS --> OL[OllamaClient]
        AS --> NT[CollectAlertService]
        CS --> NT
        NT --> SL[SlackWebhookClient]
        CS --> DC[DrawCollector]
        HC[CollectorHttpClient]
    end

    JC --> CC
    UC --> CC
    JCL -->|구현| DC
    UCL -->|구현| DC
    JCL --> HC
    UCL --> HC
```

## 3. 시퀀스

### 3-1. 배치 수집 → 지연 확인 → 판정 · 집계 → 다음 회차 추천

`lotto.scheduler.enabled`로 배치를 켜면 `LottoScheduler`가 `lotto.scheduler.batch-cron`과 `lotto.scheduler.zone`에 따라 실행한다. 관리자가 `lotto.api.path.admin-collect`로 호출하면 수집 단계만 실행한다.

```mermaid
sequenceDiagram
    participant SC as LottoScheduler
    participant B as LottoBatchService
    participant CS as CollectService
    participant CL as ChaosWorldClient / NyOpenDataClient
    participant DB as MySQL
    participant ST as StatsService
    participant G as GradeService
    participant A as StrategyService

    SC->>B: runOnce()
    B->>CS: collect(null)
    loop 게임별 수집
        alt 일본 게임의 최근 시도 후 minimum-request-interval 미경과
            CS->>DB: 마지막 성공 · 실패 시각과 최신 회차 조회
        else 수집 시도
            CS->>CL: fetch(game) · CollectorHttpClient로 원본 요청
            CL-->>CS: DrawInput 목록 또는 빈 결과
            CS->>CS: 게임 · 날짜 중복 · 일본 회차 연속성 · 번호 규칙 검사
            alt 원본 검증 및 기존 회차 대조 통과
                CS->>DB: 새 draw와 collect_status 저장
            else 요청 · 검증 · 저장 실패
                CS->>DB: collect_status에 실패 기록
            end
            Note over CS,DB: 수집 알림은 3-5 참고
        end
    end
    B->>CS: checkDelays()
    Note over CS,DB: 유예 시간을 넘긴 회차 도착 여부 확인 · 3-5 참고
    B->>ST: gradePending()
    ST->>DB: draw.graded_at이 NULL인 회차 조회
    loop 아직 판정되지 않은 회차별 트랜잭션
        ST->>DB: 대상 pick 조회
        opt 대상 pick이 있는 회차
            ST->>G: grade(rule, pick, draw)
            G-->>ST: prizeRank, matchedMain, matchedExtra
            ST->>DB: pick의 prize_rank · matched_main · matched_extra 기록
            ST->>DB: draw_pick_stats 교체 · 해당 AI strategy 성적 갱신
        end
        ST->>DB: draw.graded_at 기록
    end
    loop 게임별 다음 회차 준비
        B->>A: prepareNext(game)
        Note over A,DB: 추천이 충분하면 재사용. 전략 생성과 저장은 3-4 참고
    end
```

일본 수집 간격은 `lotto.collector.japan.minimum-request-interval`, 출처 요청 타임아웃은 `lotto.collector.timeout`으로 제어한다. 출처 요청과 Ollama 호출은 DB 저장 트랜잭션 밖에서 실행한다. 다음 회차 추천 준비는 새 회차 추가 여부와 관계없이 실행한다. 관리자 수동 입력(`lotto.api.path.admin-draws`)은 `AdminController`에서 `CollectService.enter()`로 위임하며, 이후 배치에서 판정된다.

### 3-2. 방문자 번호 생성

`JapanLottoController`와 `UsaLottoController`의 기본 경로는 각각 `lotto.api.path.japan`과 `lotto.api.path.usa`에 있고, 번호 생성 경로에는 `lotto.api.path.picks`를 붙인다. `lotto.pick.max-count` 기본값은 5다.

```mermaid
sequenceDiagram
    participant B as 브라우저
    participant FE as Next.js
    participant C as JapanLottoController / UsaLottoController
    participant S as PublicLottoService
    participant D as DrawScheduleService
    participant P as PickEngine
    participant DB as MySQL

    B->>FE: POST /api/{country}/{game}/picks · algorithm, count, birthday?, name?
    FE->>C: /api 프록시
    C->>S: CountryLottoController.picks()에서 위임
    S->>S: 나라 · 게임, 알고리즘 입력 · 정수 count 확인
    S->>D: nextDrawDate(game)
    D-->>S: 게임 현지 시각 기준의 다음 추첨일
    alt RANDOM
        S->>P: random() · SecureRandom
    else SEEDED
        S->>P: seeded() · YYYY-MM-DD 생일의 미래 날짜 검사
    else NAME_SEEDED
        S->>P: nameSeeded() · 공백 제거 → NFKC → 소문자 → 길이 검사
    end
    P-->>S: 같은 풀은 본번호 · 별도 풀은 본번호와 추가 번호
    S->>DB: pick 저장 · game, draw_date, algorithm, main_numbers, extra_numbers, created_at
    S-->>C: game, drawDate, algorithm, sets
    C-->>FE: 번호 응답
    FE-->>B: 번호 표시
```

`SEEDED`와 `NAME_SEEDED`는 SHA-256에 게임 · 추첨일 · 생일 또는 정규화한 이름 · 세트 번호를 넣는다. 이름 길이는 정규화 후 1자부터 `lotto.pick.name-max-length` 기본값 20자까지다. 생일과 이름은 저장하거나 로그에 남기지 않는다.

### 3-3. 메인 · 게임 화면 조회

`PublicLottoController`는 `lotto.api.path.games`, `lotto.api.path.draw-stats`, `lotto.api.path.ai-stats`를 제공한다. 최신 회차와 추천은 나라별 기본 경로에 `lotto.api.path.latest-draw`와 `lotto.api.path.recommendations`를 각각 붙인다.

```mermaid
sequenceDiagram
    participant B as 브라우저
    participant FE as Next.js 서버
    participant PC as PublicLottoController
    participant CC as JapanLottoController / UsaLottoController
    participant S as PublicLottoService
    participant DB as MySQL

    B->>FE: GET / 또는 /{country}/{game}
    FE->>PC: GET /api/games
    PC->>S: games()
    S->>DB: draw 존재 여부 · collect_status.alert_state 확인
    S-->>FE: 게임 설정 · 다음 추첨일 · 구매 링크 · ready
    alt 메인 페이지
        loop ready인 게임
            par 회차별 등수
                FE->>PC: GET /api/stats/draws?game=…&limit=10
                PC->>S: drawStats()
                S->>DB: 판정된 draw · draw_pick_stats 조회
                S-->>FE: 회차별 등수 개수
            and 최신 번호
                FE->>CC: GET /api/{country}/{game}/draws/latest
                CC->>S: latest()
                S->>DB: 최신 draw 조회
                S-->>FE: 최신 당첨 번호
            end
        end
        FE-->>B: 게임별 최신 번호 · 회차별 등수 표
    else 게임 페이지
        FE->>CC: GET /api/{country}/{game}/recommendations
        CC->>S: recommendations()
        S->>DB: 다음 추첨일의 strategy · WEIGHTED_AI pick 조회
        S-->>FE: 추천 번호 · 전략 또는 404
        FE-->>B: 번호 생성 폼 · 추천과 설명 또는 준비 중 · 구매 링크
    end
```

`GET /api/stats/ai?game=…`는 판정된 전략 회차의 `WEIGHTED_AI`와 `RANDOM` 통계를 제공한다. Phase 2에 AI 성적 화면을 추가할 예정이다.

### 3-4. 전략 생성 · Ollama 재시도 · 기본값 · Slack

`lotto.ai.health-path` 기본값은 `/api/tags`, `lotto.ai.path` 기본값은 `/api/chat`이다. 두 요청 모두 연결 계열 오류와 타임아웃에 한해 `lotto.ai.retry.max-attempts`와 `lotto.ai.retry.backoff`를 적용한다. HTTP 오류와 응답 검증 실패는 재시도 없이 처리한다.

```mermaid
sequenceDiagram
    participant A as StrategyService
    participant DB as MySQL
    participant O as OllamaClient
    participant OL as Ollama
    participant P as PickEngine
    participant N as CollectAlertService
    participant SL as SlackWebhookClient

    A->>DB: 다음 회차 strategy · WEIGHTED_AI 개수 조회
    alt 목표 세트 수 충족
        Note over A,DB: 기존 전략과 번호 재사용
    else 세트 부족
        A->>DB: 대상 회차 규칙 시대의 과거 draw 조회
        alt 기존 strategy 보유
            Note over A: 기존 가중치 사용
        else 새 전략 · lotto.ai.enabled 꺼짐
            Note over A: 기본 전략 · fallback_reason DISABLED
        else 새 전략 · lotto.ai.enabled 켜짐
            A->>DB: 최근 판정 회차의 strategy 성적 · RANDOM draw_pick_stats 조회
            A->>O: recommend(game, drawDate, prompt)
            O->>OL: GET /api/tags · 모델 확인
            opt 모델 확인 성공
                O->>OL: POST /api/chat · 전략 JSON 요청
                OL-->>O: 전략 응답
                O->>O: 가중치 · 기간 · 설명 검증
            end
            O-->>A: 검증된 전략 또는 실패 사유
        end
        rect rgb(240, 240, 240)
            Note over A,DB: 저장 트랜잭션
            A->>DB: ai_status 잠금 · 새 strategy 저장 시 ai_status 갱신
            opt AI 연속 실패가 임계치 이상이고 alerted_at이 NULL
                A->>N: aiFailure() · alerted_at 기록 및 알림 준비
            end
            A->>P: weighted() · 부족한 세트 생성
            A->>DB: WEIGHTED_AI pick 저장 · strategy_id 연결 및 커밋
        end
        opt 알림이 있으면 커밋 후 전송
            A->>N: send(notice)
            N->>SL: send()
        end
    end
```

AI 호출이 실패하면 `lotto.ai.defaults`의 가중치와 기간을 저장한다. `strategy.fallback_reason`에는 `UNAVAILABLE`, `CONNECTION`, `TIMEOUT`, `INVALID_RESPONSE` 같은 실패 사유가 기록된다. `ai_status`는 게임 전체가 공유하는 한 행이며, 정상 전략 저장 시 실패 횟수와 `alerted_at`을 초기화한다. `DISABLED`는 AI 실패 횟수에 포함되지 않는다.

### 3-5. 수집 연속 실패 · 지연 · 복구 → Slack

임계치는 `lotto.notify.failure-threshold` 기본 3회, 추첨 유예 시간은 `lotto.notify.delay-grace` 기본 2시간이다. 404나 빈 결과는 실패에 포함하지 않는다. 알림 상태는 DB 트랜잭션에서 먼저 저장하고, Slack은 커밋 후 호출한다.

```mermaid
sequenceDiagram
    participant B as LottoBatchService
    participant CS as CollectService
    participant D as DrawScheduleService
    participant DB as MySQL
    participant N as CollectAlertService
    participant W as SlackWebhookClient
    participant SL as Slack

    alt 수집 실패
        CS->>DB: collect_status.consecutive_failures 증가 · last_error 등 기록
        CS->>N: failure() · 임계치 이상이고 기존 FAILURE가 아니면 FAILURE
        CS->>DB: collect_status 저장 · 커밋
    else 수집 성공 또는 빈 결과
        CS->>DB: 새 draw 저장 · collect_status 실패 횟수 초기화
        CS->>N: recovery() · FAILURE 또는 해소된 DELAY를 NONE으로 전환
        CS->>DB: collect_status 저장 · 커밋
    else 배치 지연 확인
        B->>CS: checkDelays()
        CS->>D: latestDueDrawAt(game, 현재 시각 - 유예 시간)
        CS->>DB: 예정일 draw 존재 여부 · collect_status 조회
        alt 예정 회차 없음 · 기존 상태 NONE
            CS->>N: delay() · DELAY 알림 준비
        else 예정 회차 도착 · 기존 상태 DELAY
            CS->>N: recovery() · NONE으로 전환
        end
        opt 상태 변경 발생
            CS->>DB: collect_status 저장 · 커밋
        end
    end
    opt 알림 생성됨
        CS->>N: send(notice)
        N->>W: send()
        opt lotto.notify.slack.webhook-url이 유효함
            W->>SL: 웹훅 POST
        end
    end
```

`DELAY` 상태는 예정 회차가 들어올 때까지 유지된다. 웹훅 누락이나 전송 실패 시에도 이미 저장한 `alert_state`는 유지된다.

### 3-6. 21일 보관 정리

`LottoScheduler`의 `lotto.scheduler.cleanup-cron`에 따라 판정이 끝난 방문자 번호를 만든 시각 기준으로 정리한다. `lotto.retention.pick-days` 기본값은 21일이다.

```mermaid
sequenceDiagram
    participant SC as LottoScheduler
    participant S as StatsService
    participant DB as MySQL

    SC->>S: cleanup()
    S->>DB: pick 삭제 · algorithm != WEIGHTED_AI, prize_rank IS NOT NULL, created_at이 보관 기준보다 이전
    Note over DB: draw · strategy · draw_pick_stats · WEIGHTED_AI pick 보관
```

### 3-7. 익명 채팅

`WebSocketConfig`는 `lotto.chat.path`와 `lotto.chat.allowed-origins`로 접속을 설정한다. `ChatHandler`는 같은 IP에서 기본 5초에 한 메시지를 허용하고, 닉네임 12자 · 본문 200자를 제한한다. 제한과 보관은 `lotto.chat.*`에서 설정한다.

```mermaid
sequenceDiagram
    participant B as 브라우저
    participant H as ChatHandler
    participant O as 다른 접속자
    participant A as AdminController

    B->>H: WebSocket /ws/chat
    H->>H: 만료 메시지 · 차단 기록 정리, 접속 IP 확인
    alt 차단된 IP
        H-->>B: ERROR BANNED · 접속 종료
    else 허용
        H-->>B: HISTORY · 기본 12시간 이내 최대 100개
        B->>H: SEND · nickname, text
        H->>H: 만료 정리 · 차단 · 전송 간격 · 길이 · 링크 · 금칙어 확인
        alt 위반
            H-->>B: ERROR · code, message
        else 통과
            H->>H: 메모리에 저장 · 보관 개수 초과분 제거
            H-->>B: MESSAGE
            H-->>O: MESSAGE
        end
    end
    opt 관리자 메시지 삭제
        A->>H: delete(id) · lotto.api.path.admin-chat-message
        H-->>B: DELETED · id
        H-->>O: DELETED · id
    end
    opt 관리자 IP 차단
        A->>H: ban(ip) · lotto.api.path.admin-chat-bans
        H->>H: 메모리에 차단 만료 시각 저장 · 기본 24시간
    end
```

메시지와 차단 기록은 접속 · 메시지 처리 · 관리자 조작 시 만료된 항목을 정리한다.

### 3-8. L3 자동 학습 (Phase 3 예정)

```mermaid
sequenceDiagram
    participant M as 미니 PC 스크립트
    participant BE as 백엔드
    participant K as Kaggle
    participant OL as Ollama
    participant SL as Slack
    participant U as 사용자

    Note over M,U: Phase 3 예정 · A§6-4-1
    M->>BE: JSONL 내보내기 API
    M->>K: datasets version · kernels push
    K-->>M: kernels output · GGUF
    M->>OL: ollama create lotto-qwen:YYYYMM
    M->>BE: 평가 API
    M->>SL: 승격 후보 알림
    U->>BE: 승인 후 OLLAMA_MODEL 변경
```

## 4. 데이터 흐름표

| 테이블 | 쓰는 곳 | 읽는 곳 | 보관 |
|---|---|---|---|
| `draw` | CollectService(외부 수집 · 수동 입력), StatsService(`graded_at`) | CollectService, StatsService, StrategyService, PublicLottoService | 영구 |
| `pick` | PublicLottoService(방문자), StrategyService(AI · `strategy_id`), StatsService(`prize_rank` · `matched_main` · `matched_extra`) | StatsService, StrategyService, PublicLottoService | 판정된 방문자 번호는 기본 21일, AI 추천은 영구 |
| `strategy` | StrategyService, StatsService(`score_avg_main` · `score_avg_extra` · `score_best_rank` · `scored_at`) | StatsService, StrategyService, PublicLottoService | 영구 |
| `draw_pick_stats` | StatsService(`pick_count` · `matched_main_sum` · `matched_extra_sum`) | PublicLottoService, StrategyService | 영구 |
| `collect_status` | CollectService(CollectAlertService에서 알림 상태 변경) | CollectService, PublicLottoService, AdminController(`lotto.api.path.admin-collect-status`) | 게임당 1행 |
| `ai_status` | StrategyService(CollectAlertService에서 `alerted_at` 변경) | StrategyService, AdminController | 전체 1행 |
| 채팅 메모리 | ChatHandler | ChatHandler | 기본 12시간 · 최대 100개 |
