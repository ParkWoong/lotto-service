# FLOW — 전체 흐름

> "무엇이 어디서 돌고, 어떤 순서로 부르는지"를 그림으로 보여주는 문서다. 설계 이유는 [`ARCHITECTURE.md`](ARCHITECTURE.md), 테이블은 [`DATABASE.md`](DATABASE.md), API는 [`API_CONTRACT.md`](API_CONTRACT.md).
> **현재 이름은 T-002 설계 기준이다.** T-009에서 실제 클래스 · 테이블 · API 이름으로 맞춘다.

## 1. 시스템 구성도

방문자는 Next.js만 보고, Next.js는 Spring 백엔드의 API와 WebSocket만 부른다. AI(Ollama)는 미니 PC에서 돌고 **백엔드 스케줄러만** Tailscale로 부른다.
점선은 Phase 2 · 3에 붙는 요소다.

```mermaid
flowchart LR
    U[사용자 브라우저]

    subgraph DEV["백엔드 PC (개발: 맥 · 운영 후보: 미니 PC)"]
        FE["lotto-service-frontend<br/>Next.js :3000"]
        BE["lotto-service-backend<br/>Spring Boot MVC :8080"]
        DB[("MySQL 8.4<br/>Docker lotto-mysql")]
    end

    subgraph MINI["미니 PC (Windows · N100) — Tailscale 100.94.80.30"]
        OL["Ollama :11434<br/>qwen3.5:4b"]
    end

    U -- 페이지 --> FE
    U -- "/api 프록시 · ws" --> BE
    FE -- 서버 렌더링 API --> BE
    BE --> DB
    BE -- "전략 요청 (스케줄러만)" --> OL
    BE -- 하루 1회 --> CW["ちゃおすワールド<br/>JS 데이터 파일"]
    BE -- 날짜 기준 JSON --> NY["NY Open Data<br/>data.ny.gov"]
    BE -- 연속 실패 · 지연 · 복구 --> SL[Slack Webhook]
    U -. 구매하러 가기 .-> SHOP[공식 판매 사이트]

    BE -.-> KR["Phase 2: 동행복권 · Lotterywest 수집기"]
    BE -.-> RD["Phase 3: Redis · Kafka"]
    OL -.-> KG["Phase 3: Kaggle 학습 → GGUF"]
```

## 2. 패키지 구조도

나라별 패키지는 출처 수집과 얇은 API 입구만 갖고, 생성 · 판정 · 집계 · AI · 알림 · 채팅은 모두 `common`에 있다. 의존은 나라 → common 한 방향이다.

```mermaid
flowchart TB
    subgraph JP["com.lotto.japan"]
        JC[JapanLottoController] --> JS[JapanLottoService]
        JCL["collector<br/>ChaosWorldClient · ChaosWorldParser"]
    end
    subgraph US["com.lotto.usa"]
        UC[UsaLottoController] --> USV[UsaLottoService]
        UCL["collector<br/>NyOpenDataClient"]
    end
    subgraph CM["com.lotto.common"]
        SVC["service<br/>PickEngine · GradeService · StatsService<br/>StrategyService · CollectService"]
        AI["ai<br/>OllamaClient"]
        NT["notify<br/>SlackWebhookClient · CollectAlertService"]
        CH["chat<br/>ChatRoom · ChatHandler"]
        CC["controller<br/>게임 목록 · 통계 · 관리자"]
        REPO["repository · entity"]
        PR["properties · config"]
    end

    JS --> SVC
    USV --> SVC
    JCL --> SVC
    UCL --> SVC
    CC --> SVC
    SVC --> AI
    SVC --> NT
    SVC --> REPO
    SVC --> PR
```

## 3. 시퀀스

### 3-1. 회차 수집 → 판정 → 집계 → AI 전략 → AI 5세트

스케줄러가 게임마다 수집하고, 새 회차가 있으면 같은 흐름으로 다음 회차 추천까지 만든다. 외부 호출(출처 · Ollama) 중에는 DB 트랜잭션을 열지 않는다.

```mermaid
sequenceDiagram
    participant SC as LottoScheduler
    participant CS as CollectService
    participant CL as 나라별 collector
    participant DB as MySQL
    participant G as GradeService
    participant S as StatsService
    participant A as StrategyService
    participant O as Ollama
    participant P as PickEngine

    SC->>CS: collect(game)
    CS->>CL: 원본 받기 (WebClient, 타임아웃)
    CL-->>CS: 회차 목록
    CS->>CS: 검증 (연속성 · 범위 · 개수 · 기존 회차 불일치)
    alt 검증 실패
        CS->>DB: collect_status 실패 +1 (저장 안 함)
    else 통과
        CS->>DB: 새 회차만 draw 저장 · collect_status 성공
    end
    loop graded_at이 NULL인 회차
        CS->>G: grade(game, drawDate)
        G->>DB: 그 회차 pick 판정 (prize_rank · matched_*)
        G->>S: aggregate(game, drawDate)
        S->>DB: draw_pick_stats 다시 쓰기
        S->>DB: strategy 성적 (score_*) · draw.graded_at
    end
    CS->>A: prepareNext(game)
    A->>DB: 현재 규칙 시대 통계 + 최근 10회 전략 · 성적 (요약)
    A->>O: POST /api/chat (전략, 순서대로 1건씩)
    O-->>A: 전략 JSON (실패 시 기본값)
    A->>DB: strategy 저장
    A->>P: WEIGHTED_AI 5세트
    P->>DB: pick 저장 (strategy_id)
```

### 3-2. 방문자 번호 생성 (1~5세트)

방문자 요청은 **AI를 부르지 않는다.** RANDOM은 보안 난수, SEEDED(생일) · NAME_SEEDED(이름, U-05)는 SHA-256 시드로 뽑고, 만든 번호는 집계용으로 저장한다.

```mermaid
sequenceDiagram
    participant B as 브라우저
    participant C as 나라별 Controller
    participant S as 나라별 Service
    participant P as PickEngine
    participant DB as MySQL

    B->>C: POST /api/{country}/{game}/picks {algorithm, count, birthday?, name?}
    C->>C: 검증 (count 1~5 · algorithm · SEEDED면 생일 형식 · NAME_SEEDED면 이름 정규화 후 1~20자)
    C->>S: picks(...)
    S->>P: 대상 회차 계산 (추첨 일정, 현지 시각)
    P->>P: 현재 규칙으로 생성 (같은 풀: 본번호만 · 별도 풀: 본 + 추가)
    P->>DB: pick 저장 (algorithm과 번호만, 생일 · 이름은 저장 · 로깅 안 함)
    P-->>B: {drawDate, sets}
```

### 3-3. 메인 화면 조회

메인 표와 추천은 DB에 이미 있는 값만 읽는다.

```mermaid
sequenceDiagram
    participant B as 브라우저
    participant FE as Next.js (SSR)
    participant BE as 백엔드
    participant DB as MySQL

    B->>FE: GET /
    FE->>BE: GET /api/games
    FE->>BE: GET /api/stats/draws?game=
    FE->>BE: GET /api/{country}/{game}/draws/latest
    BE->>DB: draw · draw_pick_stats 조회
    BE-->>FE: JSON
    FE-->>B: 게임별 최신 번호 + 회차별 등수 표
    B->>BE: GET /api/{country}/{game}/recommendations (게임 페이지)
    BE->>DB: strategy + WEIGHTED_AI pick
    BE-->>B: AI 5세트 + AI 설명 (없으면 404 → 준비 중)
```

### 3-4. Ollama 실패 → 재시도 → 기본값 → 연속 실패 Slack

연결 실패와 타임아웃만 재시도한다. 4xx · JSON 오류는 재시도하지 않는다. 어떤 경우든 전략은 저장되고 서비스는 계속 돈다.

```mermaid
sequenceDiagram
    participant A as StrategyService
    participant O as OllamaClient
    participant DB as MySQL
    participant N as CollectAlertService
    participant SL as Slack

    alt lotto.ai.enabled = false
        A->>DB: 기본값 전략 (fallback_reason DISABLED)
    else enabled
        A->>O: GET /api/tags (살아 있나 · 모델 있나)
        alt 없음
            A->>DB: 기본값 전략 (UNAVAILABLE) · ai_status 실패 +1
        else 있음
            loop 최대 max-attempts (연결 실패 · 타임아웃만)
                A->>O: POST /api/chat
            end
            alt 응답 JSON이 범위 안
                A->>DB: AI 전략 · ai_status 성공 (실패 수 0)
            else 실패 · 범위 밖
                A->>DB: 기본값 전략 (TIMEOUT · CONNECTION · INVALID_RESPONSE) · ai_status 실패 +1
            end
        end
    end
    opt 연속 실패 3회 이상 · 아직 알림 안 함
        A->>N: notifyAiFailure
        N->>SL: 웹훅 (실패해도 수집 · 전략은 계속)
    end
```

### 3-5. 수집 연속 실패 · 지연 · 복구 → Slack

같은 사고로는 한 번만 알리고, 복구되면 한 번 알린다. 새 회차가 없는 것(404 · 빈 결과)은 실패가 아니다.

```mermaid
sequenceDiagram
    participant CS as CollectService
    participant DB as collect_status
    participant N as CollectAlertService
    participant SL as Slack

    alt 실패 (HTTP 오류 · 타임아웃 · 파싱 · 규칙 위반)
        CS->>DB: consecutive_failures +1
        opt 실패 수 ≥ 3 and alert_state ≠ FAILURE
            CS->>N: 실패 알림
            N->>SL: "[lotto] ロト6 수집 3회 연속 실패 · 마지막 성공 … · 원인 …"
            CS->>DB: alert_state = FAILURE
        end
    else 새 회차 없음 + 예정일 + 여유 시간 지남
        opt alert_state = NONE
            CS->>N: 지연 알림
            N->>SL: 지연
            CS->>DB: alert_state = DELAY
        end
    else 성공
        opt alert_state ≠ NONE
            CS->>N: 복구 알림
            N->>SL: 복구
        end
        CS->>DB: 실패 수 0 · alert_state = NONE
    end
```

### 3-6. 21일 보관 정리

매일 한 번, 판정이 끝났고 21일이 지난 번호를 지운다. AI 추천과 집계 결과는 남는다 (U-03).

```mermaid
sequenceDiagram
    participant SC as LottoScheduler
    participant S as StatsService
    participant DB as MySQL

    SC->>S: cleanup() (cron · 일수는 설정값)
    S->>DB: DELETE pick WHERE algorithm ≠ WEIGHTED_AI AND prize_rank IS NOT NULL AND created_at < 지금 - 21일
    Note over DB: draw · strategy · draw_pick_stats · AI pick은 영구
```

### 3-7. 익명 채팅

닉네임만으로 접속하고, 메시지는 메모리에만 12시간 보관한다. 모든 제한값은 설정값이다.

```mermaid
sequenceDiagram
    participant B as 브라우저
    participant H as ChatHandler
    participant R as ChatRoom (메모리)
    participant O as 다른 접속자

    B->>H: 접속 /ws/chat
    H->>R: 12시간 이내 메시지
    H-->>B: HISTORY
    B->>H: SEND {nickname, text}
    H->>H: 검사 (차단 IP · 5초 1개 · 200자 · 닉네임 12자 · 링크 · 금칙어)
    alt 위반
        H-->>B: ERROR {code}
    else 통과
        H->>R: 저장
        H-->>B: MESSAGE
        H-->>O: MESSAGE
    end
    Note over R: 12시간 지난 메시지는 주기적으로 삭제. 관리자 삭제 시 DELETED 방송
```

### 3-8. L3 자동 학습 (Phase 3 예정)

```mermaid
sequenceDiagram
    participant M as 미니 PC 스크립트
    participant BE as 백엔드
    participant K as Kaggle
    participant OL as Ollama
    participant SL as Slack
    participant U as 사용자

    Note over M,U: Phase 3 예정 — 지금은 구현하지 않음 (A§6-4-1)
    M->>BE: JSONL 내보내기 API
    M->>K: datasets version · kernels push (GPU 학습)
    K-->>M: kernels output (GGUF)
    M->>OL: ollama create lotto-qwen:YYYYMM
    M->>BE: 평가 API
    M->>SL: 승격 후보 알림
    U->>BE: 승인 후 OLLAMA_MODEL 변경
```

## 4. 데이터 흐름표

| 테이블 | 쓰는 곳 | 읽는 곳 | 보관 |
|---|---|---|---|
| `draw` | CollectService (수집 · 관리자 입력), GradeService(`graded_at`) | GradeService, StrategyService(통계), 메인 · 최신 번호 API | 영구 |
| `pick` | PickEngine (방문자 · AI 5세트), GradeService(판정) | GradeService, StatsService, 추천 API | 21일 (AI는 영구) |
| `strategy` | StrategyService, StatsService(성적) | PickEngine(가중치), StrategyService(L1 요약), 추천 API | 영구 |
| `draw_pick_stats` | StatsService | 메인 표 API, AI vs 랜덤 API, StrategyService(랜덤 성적) | 영구 |
| `collect_status` | CollectService | CollectAlertService, 관리자 상태 API | 게임당 1행 |
| `ai_status` | StrategyService | 알림, 관리자 상태 API | 1행 |
| 채팅 (메모리) | ChatHandler | ChatHandler | 12시간 |
