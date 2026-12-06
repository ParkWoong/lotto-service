# TEST_PLAN

필수 검증 목록: M§9 Definition of Done. Task가 끝날 때 **실제로 실행한** 명령과 결과를 아래에 쌓는다.

| 항목 (M§9) | Task | 종류 (unit/mock/live/e2e) | 명령 | 결과 | 일자 |
|---|---|---|---|---|---|
| Ollama JSON 스키마 · `think:false` | T-000 | live | A§6-3-1 curl 예시 | 성공. HTTP 200 · 23.0초 · 4필드 범위 안 (`harness/data-raw/T-000_ollama_chat.txt`) | 2026-12-06 |
| MySQL 8.4 접속 | T-000 | live | `mysql -h127.0.0.1 -P3307 -ulotto lotto -e "select version()"` | 성공. 8.4.10 | 2026-12-06 |
