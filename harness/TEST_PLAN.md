# TEST_PLAN

필수 검증 목록: M§9 Definition of Done. Task가 끝날 때 **실제로 실행한** 명령과 결과를 아래에 쌓는다.

| 항목 (M§9) | Task | 종류 (unit/mock/live/e2e) | 명령 | 결과 | 일자 |
|---|---|---|---|---|---|
| Ollama JSON 스키마 · `think:false` | T-000 | live | A§6-3-1 curl 예시 | 성공. HTTP 200 · 23.0초 · 4필드 범위 안 (`harness/data-raw/T-000_ollama_chat.txt`) | 2026-12-06 |
| MySQL 8.4 접속 | T-000 | live | `mysql -h127.0.0.1 -P3307 -ulotto lotto -e "select version()"` | 성공. 8.4.10 | 2026-12-06 |
| FLOW.md Mermaid 문법 | T-002 | 정적 검사 | `npx -y @mermaid-js/mermaid-cli -i docs/FLOW.md -o /tmp/flowcheck/flow.md` | 성공. 10개 그림 모두 ✅ | 2026-12-06 |
| NY Open Data 실데이터 규칙 확인 | T-002 | live | `curl data.ny.gov/resource/{d6yy-54nr,5xaw-6ayf}.json` + 시대별 범위 계산 | 성공. 형식 오류 · 날짜 중복 0 (`harness/data-raw/T-002_rules_check.md`) | 2026-12-06 |
