# PLAN — Phase 1

순서: STEP 0~9 (M§6) ↔ Task T-000~T-009 (`harness/TASKS.md`). 완료 기준은 M§9.

1. 설계 먼저: T-002(DB · API 계약 · 게임 규칙 · FLOW)를 확정한 뒤 구현한다. 미국 Mega Ball 범위와 Powerball 규칙 시대는 실제 데이터로 확인.
2. 백엔드는 골격(T-003) → 엔진(T-004) → 수집(T-005) → 집계 · AI(T-006) → 알림 · 채팅 · API(T-007) 순서. 각 Task는 선행 결과를 보고 Claude가 블록을 쓴다.
3. 프론트(T-008)는 API 계약과 실제 백엔드가 있을 때 시작한다.
4. T-009에서 M§9 전 항목을 실제로 실행해 검증하고, FLOW.md를 실제 이름으로 맞춘다.
5. Task마다 Codex 보고 → Claude 리뷰(M§8) → 커밋(`dev`). Push는 사용자 승인 시.
