# API_CONTRACT — 백엔드 ↔ 프론트엔드 계약 (T-002 설계)

> A§11-2를 확정한 문서. 경로는 yml(`lotto.api.path.*`)에서 읽고 아래는 기본값이다. 바꾸면 백엔드 · 프론트 Task를 함께 만든다 (M§8-1).

## 0. 공통

- JSON, UTF-8. 필드는 camelCase.
- 날짜 `"2026-12-07"`(게임 현지 날짜), 시각 ISO-8601 오프셋 포함 (`"2026-12-07T18:45:00+09:00"` 현지, 기록 시각은 `"...Z"` UTC).
- 번호는 **오름차순 정수 배열**. 추가 번호가 없으면 빈 배열 `[]`.
- 게임 키: `loto6` · `loto7` (country `japan`), `powerball` · `megamillions` (country `usa`). 경로의 country와 game이 맞지 않으면 404.
- 관리자 API는 헤더 `X-Admin-Token`(이름은 yml) = `ADMIN_TOKEN`. 없거나 틀리면 401. 상수 시간 비교.

### 오류 응답 (모든 4xx · 5xx)
```json
{ "code": "INVALID_REQUEST", "message": "count는 1~5 사이여야 합니다." }
```
| HTTP | code | 언제 |
|---|---|---|
| 400 | `INVALID_REQUEST` | 검증 실패 (`count` 범위, 생일 형식, 이름 길이, 알 수 없는 algorithm, 번호 범위 등) |
| 401 | `UNAUTHORIZED` | 관리자 토큰 |
| 404 | `NOT_FOUND` | 게임 · 회차 · 추천 없음 |
| 409 | `CONFLICT` | 이미 있는 회차를 다른 번호로 직접 입력하거나 수동 배치 요청 시 배치 실행 중 |
| 500 | `INTERNAL_ERROR` | 그 밖의 오류 (내부 메시지는 응답에 넣지 않음) |

`message`는 `messages.properties`의 한국어 문구.

## 1. 공개 API

### GET `/api/games`
```json
[
  {
    "game": "loto6",
    "country": "japan",
    "name": "ロト6",
    "timezone": "Asia/Tokyo",
    "nextDrawDate": "2026-12-07",
    "nextDrawAt": "2026-12-07T18:45:00+09:00",
    "rule": {
      "main":  { "min": 1, "max": 43, "count": 6 },
      "extra": { "min": 1, "max": 43, "count": 1, "pool": "SAME" },
      "divisionCount": 5
    },
    "buyLinks": [ { "label": "宝くじ公式サイト", "url": "https://www.takarakuji-official.jp/brand/loto/loto6/" } ],
    "ready": true
  }
]
```
- `rule`은 현재 규칙 시대. `pool`: `SAME`(사용자는 본번호만 고름) · `SEPARATE`(본번호 + 추가 번호 둘 다 고름).
- `ready=false`: 데이터가 아직 없거나 수집이 막힌 게임 ("준비 중", A§2-5).

### GET `/api/stats/draws?game=loto6&limit=10`
메인 화면 표 (A§7). `limit` 기본 10, 최대 50 (설정값, 넘으면 50으로 자름). 최신 회차부터, **판정이 끝난 회차만**.
```json
{
  "game": "loto6",
  "rows": [
    { "drawDate": "2026-12-03", "drawNo": 2160, "totalPicks": 1204,
      "ranks": [0, 0, 1, 9, 31], "rank6Plus": null }
  ]
}
```
- `ranks`: 1~5등 개수 (모든 알고리즘 합계). `rank6Plus`: 등수가 5개보다 많은 게임의 6등 이하 합계, 아니면 `null`.

### GET `/api/stats/ai?game=loto6`
AI vs 랜덤 누적 성적 (A§6-4). 화면은 Phase 2, API는 Phase 1.
```json
{
  "game": "loto6",
  "drawCount": 12,
  "algorithms": [
    { "algorithm": "WEIGHTED_AI", "picks": 60,   "avgMatchedMain": 0.85, "avgMatchedExtra": 0.12, "ranks": [0, 0, 0, 1, 3] },
    { "algorithm": "RANDOM",      "picks": 9500, "avgMatchedMain": 0.84, "avgMatchedExtra": 0.13, "ranks": [0, 0, 2, 40, 200] }
  ]
}
```
- `drawCount`: AI 전략이 있고 판정이 끝난 회차 수. 두 알고리즘 모두 **같은 회차들만** 비교한다.

### GET `/api/{country}/{game}/draws/latest`
```json
{ "game": "loto6", "drawDate": "2026-12-03", "drawNo": 2160,
  "main": [3, 11, 19, 25, 38, 42], "extra": [7], "source": "CHAOS_WORLD" }
```

### GET `/api/{country}/{game}/draws/{drawDate}`

`drawDate`는 게임 현지 날짜이며 `yyyy-MM-dd` 형식이다. 날짜 형식이 틀리거나 달력에 없는 날짜면 400, 해당 날짜의 회차가 없거나 나라와 게임이 맞지 않으면 404다.

```json
{ "game": "loto6", "drawDate": "2026-12-03", "drawNo": 2160,
  "main": [3, 11, 19, 25, 38, 42], "extra": [7], "source": "CHAOS_WORLD",
  "prevDrawDate": "2026-11-30", "nextDrawDate": null }
```

`draws/latest` 응답 필드에 `prevDrawDate`와 `nextDrawDate`를 추가한다. 각각 같은 게임에 저장된 바로 앞 회차와 바로 뒤 회차 날짜이며, 해당 방향에 회차가 없으면 `null`이다.

### GET `/api/{country}/{game}/draws`

```json
{ "game": "loto6", "dates": ["2026-12-03", "2026-11-30"] }
```

게임에 저장된 전체 회차 날짜를 최신순으로 반환한다. 회차가 없으면 `dates`는 빈 배열이다. 나라와 게임이 맞지 않으면 404다.

### POST `/api/{country}/{game}/picks`
요청:
```json
{ "algorithm": "SEEDED", "count": 3, "birthday": "1990-05-17" }
{ "algorithm": "NAME_SEEDED", "count": 2, "name": "홍길동" }
```
| 필드 | 규칙 |
|---|---|
| `algorithm` | `RANDOM` · `SEEDED` · `NAME_SEEDED` (`WEIGHTED_AI`는 배치 전용, 요청하면 400) |
| `count` | 1~5 정수 (범위는 설정값), 없으면 400 |
| `birthday` | `SEEDED`면 필수, `yyyy-MM-dd`, 실제 날짜 · 미래 아님. 다른 방식이면 무시. 저장하지 않음 |
| `name` | `NAME_SEEDED`면 필수. 앞뒤 공백 제거 → NFKC → 소문자로 정규화한 뒤 1~20자(`lotto.pick.name-max-length`). 다른 방식이면 무시. DB · 로그에 남기지 않음 (U-05) |

400 예: `NAME_SEEDED`인데 `name` 없음 · 빈 문자열 · 공백만(`"   "`) · 정규화 후 21자 이상.

응답 200:
```json
{
  "game": "powerball",
  "drawDate": "2026-12-07",
  "algorithm": "SEEDED",
  "sets": [ { "main": [4, 18, 33, 51, 62], "extra": [9] } ]
}
```
- `drawDate`는 추첨 일정으로 계산한 대상 회차 (A§5-2). 만든 번호는 `pick`에 저장된다.
- 같은 풀 게임은 `extra: []` (사용자는 본번호만 고름).
- `SEEDED`는 (게임, 대상 회차, 생일, 세트 번호), `NAME_SEEDED`는 (게임, 대상 회차, 정규화한 이름, 세트 번호)가 같으면 항상 같은 번호 (A§6-1). `" 홍길동 "` = `"홍길동"`, `"ABC"` = `"abc"` = `"ＡＢＣ"`.

### GET `/api/{country}/{game}/recommendations`
다음 회차 AI 5세트 + 전략. 아직 없으면 404 (`NOT_FOUND`, 화면은 "준비 중").
```json
{
  "game": "loto6",
  "drawDate": "2026-12-07",
  "strategy": {
    "coldWeight": 0.2, "hotWeight": 0.3, "recentWindow": 5,
    "reason": "최근 5회 데이터에서 자주 나온 번호를 높게 반영했습니다.",
    "reasonJa": "直近5回でよく出た番号に高い重みを付けました。",
    "reasonEn": "Numbers that appeared often in the last five draws received higher weights.",
    "model": "qwen3.5:4b", "fallback": false, "createdAt": "2026-12-04T10:05:12.000Z",
    "replayDraws": 2160, "armHitRate": 0.1364, "randomHitRate": 0.139535
  },
  "sets": [ { "main": [2, 9, 15, 27, 33, 41], "extra": [] } ]
}
```
- `fallback=true`면 추천을 만들 때 AI 연결 없이 선택한 후보 또는 기본값을 사용했다.
- `reason`은 한국어 설명이다. `reasonJa`와 `reasonEn`은 각각 일본어와 영어 번역이며, 아직 저장된 번역이 없으면 `null`이다. 일본어와 영어 화면은 해당 번역이 없으면 기존 수치 기반 문장을 표시한다.
- `replayDraws`는 선택한 후보의 재생 회차 수다. `armHitRate`는 그 후보의 본번호 적중률, `randomHitRate`는 무작위 추첨의 본번호 기대 적중률이다. 적중률은 0~1 사이의 소수로 제공한다.
- AI가 가중치를 조정해도 재생 통계는 선택한 후보를 기준으로 한다. 후보가 없거나 이 통계를 저장하기 전에 만든 전략이면 세 필드 모두 `null`이다.

## 2. 관리자 API (`X-Admin-Token` 필수)

### POST `/api/admin/collect`
요청 `{ "game": "loto6" }` (생략하면 전체). 동기 실행.
```json
[ { "game": "loto6", "result": "SUCCESS", "inserted": 1, "latestDrawDate": "2026-12-03", "error": null } ]
```
`result`: `SUCCESS`(새 회차 있음) · `NO_NEW`(실패 아님, A§8-3) · `FAILED`.

### POST `/api/admin/batch`

요청 본문 없이 호출한다. `202 Accepted`는 배치를 백그라운드에 등록했다는 뜻이며 응답 본문은 비어 있다. 정기 또는 수동 배치가 이미 실행 중이면 `409 CONFLICT`를 반환한다.

전체 게임의 수집 → 지연 확인 → 판정 · 집계 → 후보 재생 → 다음 회차 추천 준비를 실행한다. 다음 회차 전략이 이미 있으면 가중치, 최근 회차 기준, 추천 번호를 유지하며 AI가 활성화된 경우 설명과 번역을 갱신한다. 새 설명을 만들지 못하면 기존 설명을 유지한다. 정기 배치는 기존 설명의 누락된 번역만 다시 시도한다.

### POST `/api/admin/draws` — 직접 입력 (예비 수단)
```json
{ "game": "loto6", "drawDate": "2026-12-03", "drawNo": 2160, "main": [3, 11, 19, 25, 38, 42], "extra": [7] }
```
- 그 날짜의 규칙 시대로 범위 · 개수 · 중복 검증 → 400. 같은 회차가 같은 번호로 있으면 200(변화 없음), 다른 번호면 409.
- 201 응답 본문은 `draws/latest`와 같은 형식, `source: "ADMIN"`.

### GET `/api/admin/collect/status`
```json
{
  "games": [ { "game": "loto6", "consecutiveFailures": 0, "lastSuccessAt": "2026-12-04T01:00:03.120Z",
               "lastFailureAt": null, "lastError": null, "alertState": "NONE", "latestDrawDate": "2026-12-03" } ],
  "ai": { "consecutiveFailures": 0, "lastSuccessAt": "2026-12-04T10:05:12.000Z", "lastError": null }
}
```

### DELETE `/api/admin/chat/messages/{id}` → 204 (없으면 404). 접속 중인 모두에게 `DELETED` 방송.
### POST `/api/admin/chat/bans` → 204
```json
{ "ip": "203.0.113.5" }
```
차단 시간은 설정값. 메모리에만 저장.

## 3. 채팅 WebSocket — `/ws/chat`

로그인 없음, 일반 WebSocket (STOMP 미사용). IP는 서버가 판단하며 다른 사용자에게 보내지 않는다.

| 방향 | 메시지 |
|---|---|
| 접속 직후 서버 → 나 | `{ "type": "HISTORY", "messages": [ { "id": "…", "nickname": "…", "text": "…", "sentAt": "…Z" } ] }` (12시간 이내) |
| 나 → 서버 | `{ "type": "SEND", "nickname": "럭키", "text": "안녕하세요" }` |
| 서버 → 모두 | `{ "type": "MESSAGE", "id": "…", "nickname": "럭키", "text": "안녕하세요", "sentAt": "…Z" }` |
| 서버 → 모두 | `{ "type": "DELETED", "id": "…" }` |
| 서버 → 나 | `{ "type": "ERROR", "code": "RATE_LIMITED", "message": "…" }` |

`ERROR.code`: `RATE_LIMITED`(IP당 5초 1개) · `TOO_LONG`(200자) · `INVALID_MESSAGE`(닉네임 1~12자 · 빈 본문 · 형식 오류) · `LINK_NOT_ALLOWED` · `BLOCKED_WORD` · `BANNED`. 접속은 허용 Origin(`CHAT_ALLOWED_ORIGINS`)만. 기록은 최근 100개(설정값). 수치 · 금칙어 목록은 설정값 (A§11-1).

---

## 부록 A. 게임 규칙 yml 초안 (T-003에서 `application.yml`로 옮김)

**등수표 의미:** `divisions`는 1등부터 순서대로 `[본번호 일치 수(정확히), 추가 번호 일치 수(이상)]`. 위에서부터 처음 맞는 것이 등수, 없으면 낙첨(0). 같은 풀 게임의 추가 번호 일치는 "사용자 본번호 중 보너스 번호와 같은 수"다.
**규칙 시대:** 과거 시대는 수집 데이터 검증용으로 범위만 둔다. 판정할 번호는 항상 미래 회차라 등수표는 현재 시대에만 있다 (D-04). 범위 근거: `harness/data-raw/T-002_rules_check.md`.

```yaml
lotto:
  games:
    loto6:
      country: japan
      name: ロト6
      timezone: Asia/Tokyo
      draw-days: [MONDAY, THURSDAY]
      draw-time: "18:45"
      rules:
        - valid-from: 2000-10-05
          main:  { min: 1, max: 43, count: 6 }
          extra: { min: 1, max: 43, count: 1, pool: SAME }
          divisions: [[6,0],[5,1],[5,0],[4,0],[3,0]]
      buy-links:
        - { label: 宝くじ公式サイト, url: "https://www.takarakuji-official.jp/brand/loto/loto6/" }
    loto7:
      country: japan
      name: ロト7
      timezone: Asia/Tokyo
      draw-days: [FRIDAY]
      draw-time: "18:45"
      rules:
        - valid-from: 2013-04-05
          main:  { min: 1, max: 37, count: 7 }
          extra: { min: 1, max: 37, count: 2, pool: SAME }
          divisions: [[7,0],[6,1],[6,0],[5,0],[4,0],[3,1]]
      buy-links:
        - { label: 宝くじ公式サイト, url: "https://www.takarakuji-official.jp/brand/loto/loto7/" }
    powerball:
      country: usa
      name: Powerball
      timezone: America/New_York
      draw-days: [MONDAY, WEDNESDAY, SATURDAY]
      draw-time: "22:59"            # Q-05: 공식 원문 미확인
      rules:
        - valid-from: 2010-01-01    # 데이터 첫 회차 2010-02-03
          main:  { min: 1, max: 59, count: 5 }
          extra: { min: 1, max: 39, count: 1, pool: SEPARATE }
        - valid-from: 2012-01-15
          main:  { min: 1, max: 59, count: 5 }
          extra: { min: 1, max: 35, count: 1, pool: SEPARATE }
        - valid-from: 2015-10-07
          main:  { min: 1, max: 69, count: 5 }
          extra: { min: 1, max: 26, count: 1, pool: SEPARATE }
          divisions: [[5,1],[5,0],[4,1],[4,0],[3,1],[3,0],[2,1],[1,1],[0,1]]   # Q-05: 공식 원문 미확인
      buy-links:
        - { label: Powerball 공식 사이트, url: "https://www.powerball.com/" }
    megamillions:
      country: usa
      name: Mega Millions
      timezone: America/New_York
      draw-days: [TUESDAY, FRIDAY]
      draw-time: "23:00"            # 공식: "Next Drawing @ 11 p.m. ET"
      rules:
        - valid-from: 2002-05-15
          main:  { min: 1, max: 52, count: 5 }
          extra: { min: 1, max: 52, count: 1, pool: SEPARATE }
        - valid-from: 2005-06-22
          main:  { min: 1, max: 56, count: 5 }
          extra: { min: 1, max: 46, count: 1, pool: SEPARATE }
        - valid-from: 2013-10-22
          main:  { min: 1, max: 75, count: 5 }
          extra: { min: 1, max: 15, count: 1, pool: SEPARATE }
        - valid-from: 2017-10-31
          main:  { min: 1, max: 70, count: 5 }
          extra: { min: 1, max: 25, count: 1, pool: SEPARATE }
        - valid-from: 2025-04-08
          main:  { min: 1, max: 70, count: 5 }
          extra: { min: 1, max: 24, count: 1, pool: SEPARATE }
          divisions: [[5,1],[5,0],[4,1],[4,0],[3,1],[3,0],[2,1],[1,1],[0,1]]
      buy-links:
        - { label: Mega Millions 공식 사이트, url: "https://www.megamillions.com/" }
```

- 楽天銀行 링크는 프로그램 요청에 403이라 주소를 확인하지 못해 넣지 않았다 (Q-05).
- 미국 판매는 일부 주에서만, 그 주 안에 있어야 한다는 안내 문구는 `messages.properties` (A§9).
