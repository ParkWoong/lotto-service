# TEST_PLAN

필수 검증 목록: M§9 Definition of Done. Task가 끝날 때 **실제로 실행한** 명령과 결과를 아래에 쌓는다.

| 항목 (M§9) | Task | 종류 (unit/mock/live/e2e) | 명령 | 결과 | 일자 |
|---|---|---|---|---|---|
| Ollama JSON 스키마 · `think:false` | T-000 | live | A§6-3-1 curl 예시 | 성공. HTTP 200 · 23.0초 · 4필드 범위 안 (`harness/data-raw/T-000_ollama_chat.txt`) | 2026-12-06 |
| MySQL 8.4 접속 | T-000 | live | `mysql -h127.0.0.1 -P3307 -ulotto lotto -e "select version()"` | 성공. 8.4.10 | 2026-12-06 |
| FLOW.md Mermaid 문법 | T-002 | 정적 검사 | `npx -y @mermaid-js/mermaid-cli -i docs/FLOW.md -o /tmp/flowcheck/flow.md` | 성공. 10개 그림 모두 ✅ | 2026-12-06 |
| NY Open Data 실데이터 규칙 확인 | T-002 | live | `curl data.ny.gov/resource/{d6yy-54nr,5xaw-6ayf}.json` + 시대별 범위 계산 | 성공. 형식 오류 · 날짜 중복 0 (`harness/data-raw/T-002_rules_check.md`) | 2026-12-06 |
| MySQL + Flyway + `ddl-auto: validate` | T-003 | e2e | `GRADLE_USER_HOME="$PWD/.gradle-home" ./gradlew build` | 성공. 6/6 통과. Testcontainers `mysql:8.4`에 V1 적용 + validate, 규칙 바인딩 정상 · 잘못된 범위 기동 실패, 오류 응답 형식 2건, 번호 변환 | 2026-12-06 |
| local 기동 · health | T-003 | live | `./gradlew bootRun --args='--spring.profiles.active=local'` + `curl /actuator/health` | 성공. `{"status":"UP"}`, `lotto-mysql`에 V1 적용, 이후 8080 해제 확인 | 2026-12-06 |
| 1~5세트 생성 · 같은 풀 / 별도 풀 · SEEDED 결정성 · 판정 · 대상 회차 | T-004 | unit | `GRADLE_USER_HOME="$PWD/.gradle-home" ./gradlew build` | 성공. 신규 29개 포함 35/35. 4게임 개수 · 범위 · 정렬, ロト7 6등(3+1 · 3+2), Powerball 9등 · 1+0 낙첨, 서머타임 주간 대상 회차 | 2026-12-06 |
| 실제 과거 당첨 번호 적재 · 재수집 중복 없음 | T-005 | live | `bootRun`(local) + `POST /api/admin/collect` 2회 + 행 수 · 날짜 중복 SQL | 성공. 4게임 2,160 / 706 / 2,563 / 2,034회, 2차 `NO_NEW` · 행 수 동일 (일본 2차는 요청 간격으로 미요청) | 2026-12-06 |
| 수집 검증 · 충돌 · 관리자 API · 시각 저장 | T-005 | unit/e2e | `./gradlew build` | 성공. 48/48. 파서 · 클라이언트(JDK HttpServer: 정상 · 403 · 타임아웃), Testcontainers: 2회 수집 동일 · 충돌 거부 · 검증 실패 0건 · 간격 · 401/201/200/409/400, UTC 저장 회귀 | 2026-12-06 |
| Ollama 정상 · 범위 밖 · 깨진 JSON · 타임아웃 · 연결 거부 / 판정 · 집계 · 21일 정리 / 재호출 방지 / 스케줄러 기본 꺼짐 | T-006 | mock/e2e | `./gradlew build` | 성공. 56/56 (JDK HttpServer 5종, Testcontainers 집계 · 정리) | 2026-12-06 |
| Ollama 실호출 (미니 PC) | T-006 | live | `OLLAMA_URL=http://100.94.80.30:11434 ./gradlew test -PincludeTags=live` | 성공. 1/1, 27.4초 | 2026-12-06 |
| 로컬 배치 1회 (수집 → 판정 → 전략 · AI 5세트) | T-006 | live | `bootRun`(local, `SCHEDULER_ENABLED=true` · 매분 cron · `AI_ENABLED=true`) | 성공. 4게임 fallback 0, 전략 4 · AI 번호 20, 미판정 0, 2차 실행 Ollama 호출 0 · 시각 UTC 정상 | 2026-12-06 |
| NAME_SEEDED 정규화 · 결정성 · 400 / 공개 API / Slack 규칙 / 채팅 WebSocket / Swagger · prod 꺼짐 | T-007 | unit/mock/e2e | `./gradlew build` | 성공. 70/70 | 2026-12-06 |
| 공개 API · 채팅 실호출 | T-007 | live | `bootRun`(local) + curl · Node WebSocket | 성공. 3방식 생성 · 400/404 · 방송 · 간격 제한 · Origin 거부, 로그에 개인정보 0건 | 2026-12-06 |
| Slack 실제 채널 전송 | T-009 | live | 웹훅 직접 POST + 배치(`OLLAMA_URL` 연결 불가)로 AI 연속 실패 알림 | 성공. 직접 `ok`, 앱 `[NOTIFY] result: SENT`, 로그에 URL 0건 | 2026-12-06 |
| 프론트 lint · 타입 · 빌드 | T-008 | 정적 | `npm run lint` · `npx tsc --noEmit` · `npm run build` | 성공 (Codex 샌드박스 + Claude 빌드) | 2026-12-06 |
| 화면 스모크 (메인 표 · 이름 방식 결정성 · AI 설명 · 고지) | T-008 | e2e | 백엔드 bootRun(local) + `npm run start` + `npm run test:e2e` | 성공. 1/1 | 2026-12-06 |
| AI 설명 확률 표현 금지 | T-008 | live | 로컬 배치로 ロト6 전략 재생성 | 성공. fallback 0, 확률 표현 없음 | 2026-12-06 |
| M§9 통합 재검증 (빌드 · live · 프론트 · e2e) | T-009 | 전체 | `./gradlew clean build` · `-PincludeTags=live` · `npm run lint/build` · `npm run test:e2e` | 성공. 70/70 · 1/1 · 통과 · 1/1 | 2026-12-06 |
| Ollama 없음 실호출 → 기본값 · AI 알림 | T-009 | live | 배치 `OLLAMA_URL=http://127.0.0.1:1` | 성공. 3게임 `fallback=CONNECTION`, 연속 3 → 알림 1회(SKIPPED), 실 Ollama 재실행 시 0 | 2026-12-06 |
| 하드코딩 grep | T-009 | 정적 | URL · 매핑 경로 · cron · SQL 문자열 grep | 0건 | 2026-12-06 |
