# AGENTS.md — lotto-service-frontend

공통 규칙 `../AGENTS.md`를 먼저 따른다. 이 파일은 프론트엔드에만 해당하는 것만 적는다.

## 스택 (M§4)

Next.js(App Router) · TypeScript · Tailwind(Phase 1은 최소 사용) · Playwright 스모크 1개. Phase 1은 한국어만.

## 역할 (M§2.1-1)

- Codex: 데이터 연동 · 기능 · 테스트. Phase 1(T-008)은 **기능 위주 기본 화면**.
- Claude: 화면 디자인(T-010, Phase 2). 디자인 기준은 이 폴더의 `DESIGN.md` (T-010에서 작성). 디자인 Task 중 Codex는 이 폴더를 수정하지 않는다.

## 규칙

- Ollama를 직접 부르지 않는다. 백엔드 API만 쓴다 (A§6-3-1).
- 확률 고지 · 출처 문구를 모든 게임 화면에 둔다 (A§2, A§8-2). "당첨 확률 UP" 같은 문구 금지.
- 외부 링크는 새 탭 `rel="noopener"` (A§9).
- 환경 변수는 Next.js 규칙(`.env.local` 등, Git 제외)을 따르고, 브라우저에 노출되는 `NEXT_PUBLIC_*`에 비밀값을 넣지 않는다.
