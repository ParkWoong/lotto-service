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
