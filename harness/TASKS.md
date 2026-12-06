# TASKS

상태: TODO | IN_PROGRESS | DONE | PARTIAL | BLOCKED | FAILED
지시 · 보고 형식: M§7. T-003 이후 블록은 선행 Task 결과를 보고 Claude가 쓴다 (확인 전 확정 금지).

| ID | 제목 | 담당 | 상태 | 선행 |
|---|---|---|---|---|
| T-000 | 환경 점검 (STEP 0) | Claude | DONE | - |
| T-001 | 하네스 구성 (STEP 1) | Claude | DONE | T-000 |
| T-002 | DB · API 계약 · 게임 규칙 · FLOW 설계 (STEP 2) | Claude | TODO | T-001 |
| T-003 | 백엔드 골격 (STEP 3) | Codex | TODO | T-002 |
| T-004 | 공통 엔진: 생성 · 판정 · 대상 회차 (STEP 4) | Codex | TODO | T-003 |
| T-005 | 수집: 일본 · 미국 + 백필 + 관리자 API (STEP 5) | Codex | TODO | T-004 |
| T-006 | 집계 · 보관 · AI 전략 · L1 · 스케줄러 (STEP 6) | Codex | TODO | T-005 |
| T-007 | Slack 알림 · 채팅 · 나라별 API · Swagger (STEP 7) | Codex | TODO | T-006 |
| T-008 | 프론트엔드 기능 위주 기본 화면 (STEP 8) | Codex | TODO | T-007 |
| T-009 | 통합 검증 · README · FLOW 갱신 · Phase 1 보고 (STEP 9) | Codex 검증 · Claude 보고 | TODO | 전체 |

---

## T-001 하네스 구성

- **작업 목표:** M§6 STEP 1. 저장소 구조(A§4-1)와 에이전트 규칙 · 하네스 · 메모리 문서를 만든다.
- **담당:** Claude
- **수정 가능 파일:** 저장소 루트 문서, `docs/` · `harness/` · `memory/`, 하위 프로젝트 `AGENTS.md`, `.gitignore`, `README.md`
- **완료 조건:** `git init` → `main` 첫 커밋 → `dev` 생성 · 이후 작업은 `dev`. `AGENTS.md` §4 스타일 · §5 설정 규칙. `.env.local` · `.env.secret`가 Git에 올라가지 않음 (`git status`로 확인).
- **결과:** DONE. U-01(env · 비밀값 분리) 반영. 템플릿(`*.example`) 파일은 만들지 않음 (사용자 요청).

## T-002 설계 (DB · API 계약 · 게임 규칙 · FLOW)

- **작업 목표:** 구현 전에 데이터 구조 · API · 게임 규칙 · 전체 흐름을 확정한다.
- **담당:** Claude
- **참조:** A§3 · §5 · §6 · §7 · §8 · §11-2, M§6-1
- **수정 가능 파일:** `docs/DATABASE.md` · `docs/API_CONTRACT.md` · `docs/FLOW.md` · `docs/DECISIONS.md`, `harness/data-raw/`, 게임 규칙 yml 초안(`docs/` 안 코드 블록 또는 `harness/data-raw/`, T-003에서 `application.yml`로 옮김)
- **작업 범위:**
  1. `DATABASE.md`: A§5-3 테이블 상세화 (컬럼 타입 · 키 · 인덱스 · 유니크(게임, 추첨일) · 보관) + `ai_status`(A§6-3-1).
  2. `API_CONTRACT.md`: A§11-2 요청 · 응답 JSON, 오류 형식, 관리자 토큰 헤더.
  3. 게임 규칙 yml 초안: ロト6 · ロト7 · Powerball · Mega Millions (규칙 시대 · 등수표 · 추첨 일정 · 구매 링크).
  4. **Mega Ball 현재 범위 · Powerball 규칙 시대를 NY Open Data 실제 데이터로 확인** (원본은 `harness/data-raw/`).
  5. `FLOW.md`: M§6-1 다이어그램 전부 + Mermaid 문법 확인.
- **완료 조건:** 위 4개 문서 작성, 실데이터 확인 결과와 출처 기록, `npx -y @mermaid-js/mermaid-cli -i docs/FLOW.md -o /tmp/flow.md` 오류 없음.
- **사용자 결정 필요:** A§14-2 (1~2등 번호 3주 보관 예외, Q-02) — 테이블 설계에 영향.
