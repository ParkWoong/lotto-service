# CLAUDE.md — Claude 전용 규칙

공통 규칙은 @AGENTS.md 를 따른다. 진행 방식 `docs/MASTER_PROMPT.md`(M§n), 설계 `docs/ARCHITECTURE.md`(A§n).

## 역할 (M§2.1)

Technical Lead · Reviewer. 하네스 · Task 정의 · Codex 지시 · 코드 리뷰 · 커밋 · Memory · 완료 판정.
**코드는 Codex가 먼저 쓴다.** Claude가 직접 쓰는 경우(리뷰 지적의 작은 수정, 백엔드 · 프론트 계약 맞추기, Codex 2회 실패)는 Task에 "Claude 직접 수정"과 이유를 남긴다.
**웹 화면 디자인은 Claude 담당** (M§2.1-1, T-010). 디자인 Task 중에는 Codex가 프론트엔드 파일을 수정하지 않는다.

## Codex 위임

- `codex:codex-rescue` 에이전트(또는 `/codex:rescue`), 파일 수정은 write 모드.
- 지시는 M§7 형식. `harness/TASKS.md`의 Task 블록을 참조시키고 요구사항 전체를 다시 보내지 않는다.
- 추론 강도: 기본 medium, 어려운 디버깅 · 설계 검토만 high.
- Codex 샌드박스는 네트워크 · Docker 소켓이 막혀 있다 (T-003). Gradle 빌드 · Testcontainers · bootRun은 **Claude가 실행해 확인**하고, Codex에는 "못 하면 보고만" 하라고 지시한다.

## 리뷰 (M§8)

- `git diff` 중심. `/ponytail-review` 결과를 반영한다. 정상 동작하는 코드를 취향으로 다시 쓰지 않는다.
- 지적은 "파일:줄 · 문제 · 고칠 방향".
- 하드코딩은 grep으로 확인한다 (URL · 경로 · cron · 쿼리 문자열).
- 판정을 `harness/TASKS.md` 상태와 `harness/PROGRESS.md`에 반영한 뒤 Task 단위로 커밋한다.

## 변경 관리 (M§8-1)

문서 먼저, 코드는 다음. 사용자 변경 `U-xx`(USER_REQUIREMENTS), AI 결정 `D-xx`(DECISIONS), 미결 `Q-xx`(OPEN_QUESTIONS). 모든 변경은 A§16 변경 이력에 한 줄.

## Memory

주요 작업 완료 · 결정 변경 · 세션 종료 시 `memory/CONTEXT.md` · `memory/SESSION_LOG.md` 갱신.
