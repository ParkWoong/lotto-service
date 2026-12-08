# main 대비 dev 변경 사항

> 기준: `main` = `c5a0078` (첫 운영 배포, 미니 PC에서 돌고 있는 버전) · `dev` = 2026-12-08 작업분 (T-022 ~ T-024, U-15 · U-16).
> main 병합과 운영 배포 전에 이 문서로 무엇이 바뀌는지 확인한다. 병합 후에는 다음 차이를 위해 내용을 비운다.

## 1. 사용자에게 보이는 변화

| 구분 | main (운영 중) | dev | Task |
|---|---|---|---|
| 메인 카드 배치 | 데스크톱 4칸, 카드가 좁아 버튼 · 번호가 넘침 | 데스크톱 2×2 (카드 최소 폭 400px) | T-022 |
| "나라 페이지로" 버튼 | 영어 · 일본어에서 두 줄로 꺾임 | 언어와 관계없이 한 줄 | T-022 |
| 메인 카드 당첨 번호 | 본번호 6개 이상이면 줄바꿈 | 보너스를 뺀 본번호는 항상 한 줄 (360px 화면까지 확인) | T-022 |
| 나라 페이지 게임 탭 | 화면 언어로 번역 (예: 한국어 화면에서 "파워볼") | 그 나라 말 그대로 (예: "Powerball", "ロト6") | T-022 |
| 영어 서비스 이름 | AI Lotto Generator | **AI Lottery Generator** (한국어 · 일본어는 그대로) | U-15 |
| AI 설명 (일본어 · 영어 화면) | 숫자로 만든 정해진 문장 | AI(4b)가 번역한 설명. 번역이 없으면 예전 문장 | T-023 |

## 2. 운영 · 관리 기능

| 구분 | main | dev | Task |
|---|---|---|---|
| 수동 배치 | 없음 (21:00 정기 배치만) | `POST /api/admin/batch` (관리자 토큰). 바로 `202`, 실행 중이면 `409` | T-023 |
| 수동 배치 동작 | — | 수집 → 집계 → 재생 → 다음 회차 준비. **이미 있는 회차는 가중치 · 번호 유지, 설명 · 번역만 새로 생성** | T-023 |
| 배치 동시 실행 | `synchronized` | 정기 · 수동이 실행 가드 하나를 공유 (겹치면 정기는 건너뜀, 수동은 409) | T-023 |
| AI 설명 번역 | 없음 | 전략을 만든 직후 ja · en 번역 저장. 실패하면 다음 정기 배치에서 다시 시도 | T-023 |
| Slack | 수집 연속 실패 · 지연 · 복구 · AI 연속 실패 개별 알림 | 위 알림 유지 + **배치가 끝날 때마다 요약 한 통** (수집 결과 · 문제 목록, 전략 정보는 보내지 않음) | T-024 |

Slack 요약 예:

```
[lotto] 정기 배치 완료 · 8초 · 문제 0건
수집
• ロト6 · 새 회차 1건 (최신 2026-12-10)
• Powerball · 변화 없음
```

## 3. API

| API | 변화 |
|---|---|
| `GET /api/{country}/{game}/recommendations` | `strategy.reasonJa` · `strategy.reasonEn` 추가 (nullable). 기존 필드는 그대로 |
| `POST /api/admin/batch` | 새로 추가. 본문 없음, `202` / `409` / 토큰 없으면 `401` |

## 4. DB · 설정

- **Flyway V4** `V4__strategy_reason_translations.sql`: `strategy.reason_ja`, `strategy.reason_en` (VARCHAR(600), NULL). 칸 추가만, 기존 데이터 변경 없음. 배포 시 자동 적용.
- **새 설정 키** (`application.yml`, 기본값 있음 — env 추가 불필요): `lotto.api.path.admin-batch`, `lotto.ai.translate-prompt`, `lotto.ai.explain-prompt`, `lotto.ai.bounds.max-translation-chars`(600), `lotto.ai.bounds.max-explanation-chars`(300).
- **새 프롬프트:** `prompts/translate.txt`, `prompts/explain.txt`.
- **비밀값:** 새로 필요한 것 없음. Slack 요약은 기존 `SLACK_WEBHOOK_URL`을 쓴다 (없으면 조용히 건너뜀).

## 5. 성능 · 동작 차이

- Ollama(4b) 호출은 한 번에 약 30초.
- 정기 배치: 회차가 바뀐 게임마다 AI 호출이 1번 → 3번(전략 + ja + en)으로 늘어난다. 회차가 안 바뀐 게임은 AI를 부르지 않는다.
- 수동 배치: 10개 게임 설명 · 번역을 다시 만들어 **약 15분**.

## 6. 운영 반영 순서

1. `backup.ps1`로 백업
2. 미니 PC에서 `git pull` → `deploy.ps1` (Flyway V4 자동 적용)
3. (선택) AI가 꺼진 상태에서 만든 다음 회차 전략 정리. 지운 회차는 4번 배치가 AI로 다시 만든다. **이미 지난 회차는 지우지 않는다** (호주는 시차로 오늘 날짜 회차가 이미 끝났을 수 있어 내일부터).
   ```sql
   DELETE p FROM pick p JOIN strategy s ON s.id = p.strategy_id
    WHERE s.fallback = 1 AND s.fallback_reason = 'DISABLED'
      AND s.draw_date >= CURDATE() + INTERVAL 1 DAY AND p.algorithm = 'WEIGHTED_AI';
   DELETE FROM strategy
    WHERE fallback = 1 AND fallback_reason = 'DISABLED' AND draw_date >= CURDATE() + INTERVAL 1 DAY;
   ```
4. `POST /api/admin/batch` 호출 → 약 15분 뒤 Slack 요약 확인

## 7. 알려진 한계 (이번에 고치지 않음)

- AI 제안 가중치가 고른 후보와 ±0.1 · ±5회를 넘게 다르면 후보 값을 쓰고, 설명은 코드 문장(`ai.strategy.bandit`)이 된다. AI로 설명을 다시 쓰는 개선(T-025)은 **사용자 결정으로 보류**.
- 4b 설명 품질: 가끔 사실과 다른 문장을 만들고, 일본어에서 본번호를 `当選番号`로 옮기기도 한다.
