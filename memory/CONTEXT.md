# CONTEXT — 현재 프로젝트 상태

> 새 세션은 이 파일부터 읽는다. 최종 갱신: 2026-12-06 (T-001 완료)

- **목적:** 일본 · 미국(→ 한국 · 호주) 복권 당첨 번호 수집 + 번호 1~5세트 생성 + AI(Ollama) 가중치 전략 + 등수 집계 공개. 상세: `docs/ARCHITECTURE.md`
- **현재 단계:** Phase 1. T-000 · T-001 DONE → **다음 T-002 설계** (Claude)
- **환경:** Java 17.0.15 · Node 25.5 · Docker 29.6 · MySQL 8.4.10 컨테이너 `lotto-mysql`(127.0.0.1:3307) · Ollama 미니 PC 정상 (23초) · Codex 0.173 · 포니테일 · hallmark · unslop (`harness/PROGRESS.md`)
- **결정:** D-01 Spring Boot 4.2.0, D-02 전용 MySQL 컨테이너 (`docs/DECISIONS.md`)
- **사용자 확정:** U-01 env 프로필 이름 + 비밀값 `.env.secret` 분리, U-02 public 저장소 (`memory/USER_REQUIREMENTS.md`)
- **미결:** Q-02(1~2등 보존 예외, T-002에서 질문), Q-04(원격 저장소) — `memory/OPEN_QUESTIONS.md`
- **Git:** `main`(기획 문서 기준선) · `dev`(작업). 원격 없음
- **문서:** 규칙 `AGENTS.md` · Task `harness/TASKS.md` · 진행 `harness/PROGRESS.md` · 결정 `docs/DECISIONS.md`
