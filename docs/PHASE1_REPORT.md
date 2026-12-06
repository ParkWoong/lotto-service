# Phase 1 완료 보고 (T-009, 2026-12-06)

> 기준: M§9 Definition of Done. 모든 항목은 2026-12-06에 **실제로 실행한 결과**다. 명령 · 결과 목록은 [`harness/TEST_PLAN.md`](../harness/TEST_PLAN.md), Task별 경과는 [`harness/PROGRESS.md`](../harness/PROGRESS.md).

## 1. 판정 요약

| # | M§9 항목 | 상태 | 근거 |
|---|---|---|---|
| 1 | 백엔드 · 프론트엔드 독립 빌드 · 테스트 | DONE | 백엔드 `./gradlew clean build` 70/70, 프론트 `lint` · `tsc --noEmit` · `build` 통과, Playwright 1/1 |
| 2 | Java 17 · Spring MVC(servlet) · 외부 HTTP는 WebClient | DONE | Java 17 toolchain, `spring-boot-starter-webmvc`, 수집 · Ollama · Slack 모두 WebClient |
| 3 | MySQL + Flyway · `ddl-auto: validate` | DONE | Testcontainers `mysql:8.4` + 로컬 `lotto-mysql`에 V1 적용 · validate 기동 |
| 4 | 일본 2 · 미국 2 실제 과거 당첨 번호 | DONE | 아래 §2 |
| 5 | 같은 수집 2회 → 중복 없음 | DONE | 재수집 후 행 수 동일 (미국 skipped 2,563 · 2,034, inserted 0), 통합 테스트 |
| 6 | 1~5세트(RANDOM · SEEDED, + NAME_SEEDED U-05) · AI 5세트 · 같은 풀 / 별도 풀 | DONE | 단위 · 통합 테스트, 실호출(공백 · 전각 · 대소문자 동일, 400 사례), 4게임 AI 5세트씩 20개 |
| 7 | 판정 → 집계 → 21일 보관 정리 | DONE | Testcontainers에서 `Clock` 22일 뒤: RANDOM · SEEDED 삭제, WEIGHTED_AI · 판정 전 번호 유지, 집계 행 유지 |
| 8 | Ollama 있으면 실제 전략, 없거나 틀리면 기본값 | DONE | 실호출 4게임 fallback 0 / 연결 불가 주소로 3게임 `fallback=CONNECTION` · 연속 실패 3 · 알림 1회 → 복구 시 0. 범위 밖 · 깨진 JSON · 타임아웃은 가짜 서버 테스트 |
| 9 | 수집 실패 3회 · 지연 · 복구 Slack 알림 | **PARTIAL** | 가짜 서버(JDK HttpServer) 테스트 통과. **실제 웹훅 전송은 미실행** — `SLACK_WEBHOOK_URL` 비어 있음 (실행 로그 `result: SKIPPED`) |
| 10 | 채팅 제한 테스트 | DONE | 실제 WebSocket 테스트: 간격 · 길이 · 링크 · 금칙어 · 차단 · 관리자 삭제 방송, 12시간 만료 · Origin 거부 |
| 11 | 하드코딩 없음 (grep) | DONE | Java 안 URL · 매핑 경로 · cron · SQL 문자열 0건 (`@Query(name=…)`은 named query 참조만), 프론트 0건 |
| 12 | 한국어 사이트에서 실데이터로 메인 표 · 생성 · AI 추천 · 구매 · 채팅 | DONE | 로컬 DB + `next start`에서 화면 확인 · 스모크. 디자인은 T-010 |
| 13 | README 실행 방법 · FLOW가 코드와 일치 | DONE | README 전체 실행 가이드, `docs/FLOW.md` 10개 다이어그램 실제 이름으로 갱신 · mermaid-cli 통과 |
| 14 | Task마다 커밋 · Memory 최신 | DONE | `dev`에 Task별 커밋 (아래 §4), `memory/CONTEXT.md` · `SESSION_LOG.md` 갱신 |

**결론:** 14개 중 13개 DONE, 1개 PARTIAL(Slack 실제 전송, 외부 요인). Phase 1 기능은 모두 동작한다.

## 2. 적재 데이터 (로컬 `lotto-mysql`)

| 게임 | 회차 수 | 최신 회차 | 출처 |
|---|---|---|---|
| ロト6 | 2,160 | 2026-12-03 (第2160回) | ちゃおすワールド |
| ロト7 | 706 | 2026-12-04 (第706回) | ちゃおすワールド |
| Mega Millions | 2,563 | 2026-12-04 | NY Open Data |
| Powerball | 2,034 | 2026-12-05 | NY Open Data |

ちゃおすワールド 요청은 하루 1회 제한(20시간 간격, DB 기준)으로 지켰다.

## 3. 알려진 한계 · 다음에 볼 것

| 항목 | 내용 | 제안 |
|---|---|---|
| Slack 알림 유실 | 상태(`alert_state` · `alerted_at`)를 먼저 저장하고 한 번만 보낸다. 웹훅 장애 때 보낸 알림은 다시 가지 않는다 | 운영 전 "전송 성공 시에만 상태 저장" 여부 결정 |
| AI 설명 품질 | 4B 모델이라 설명이 어색할 때가 있다 ("최근 데이터 부재 …"). "확률을 높인다" 표현은 프롬프트로 금지했지만 보장은 아님 | 서버에서 금지 표현 검사 후 기본 문구로 대체 (선택) |
| 설계 문서와 구현 차이 | ① A§7 그림은 새 회차가 판정 · 정리를 바로 시작하지만, 구현은 배치가 미판정 회차를 처리하고 정리는 별도 cron ② A§6-3-1은 `/api/tags` 실패 시 바로 기본값이지만, 구현은 연결 오류 · 타임아웃이면 재시도 후 기본값 | 동작은 의도와 같아 A§ 문구만 다음 문서 정리 때 맞춘다 (FLOW.md는 구현 기준) |
| 채팅 IP | 접속 원격 주소만 쓴다. 프록시 뒤 배포 시 모두 같은 IP | 배포 Task에서 신뢰 프록시 헤더 처리 |
| 로컬 테스트 데이터 | 확인용으로 만든 `pick`(NAME_SEEDED 등)이 로컬 DB에 남아 있다 | 21일 보관 정리로 자동 삭제 |
| 미결 질문 | Q-01(호주 평일 게임) · Q-03(Ollama 자동 시작) · Q-04(저장소 이름 · 공개 시점) · Q-05(Powerball 추첨 시각 · 등수, 일본 등수 조건, 楽天 링크) | `memory/OPEN_QUESTIONS.md` |

## 4. 커밋 (`dev`, main 이후)

`3cbc278` T-000 → `fc8b55a` T-001 → `24ced58` T-002 → `ea1f968` T-003 → `d665ea8` U-04 → `f0abbe7` T-004 → `17a89fe` · `1482607` T-005 → `262123f` · `cc996b2` T-006 → `85a25aa` U-05 → `7674852` · `953f87d` T-007 → `5bdbc0b` · `3548623` T-008 → `d5ddf41` · (이 커밋) T-009

## 5. 사용자 결정이 필요한 것

1. **Slack 웹훅 URL** — `.env.secret`에 넣으면 실제 전송 1회로 #9를 DONE으로 바꾼다.
2. **`main` 병합** — Phase 1 완료 기준을 받아들이면 `dev` → `main` 병합 (M§5, 승인 필요).
3. **원격 저장소 생성 · Push** — public 저장소 이름과 시점 (Q-04, 승인 필요).
4. **다음 단계** — T-010 화면 디자인(Claude, Hallmark · unslop) 또는 Phase 2.
