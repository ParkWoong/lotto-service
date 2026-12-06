# SESSION_LOG

## 2026-12-06 — 착수, 환경 점검, 하네스 구성

- **주제:** STEP 0 · STEP 1
- **사용자 결정:** 프로토타입 없이 진행, DB 비밀번호 지정, env 프로필 이름(U-01) · 비밀값 `.env.secret` 분리, 템플릿 파일 없음, public 저장소(U-02)
- **결정:** D-01 Spring Boot 4.2.0, D-02 전용 MySQL 컨테이너 `lotto-mysql`(3307)
- **Task:** T-000 DONE, T-001 DONE
- **테스트:** Ollama A§6-3-1 curl 성공(23.0초), MySQL 접속 성공
- **미해결:** Q-01~Q-04
- **다음:** T-002 설계 (Q-02 질문 포함)

## 2026-12-06 (계속) — T-002 설계

- **사용자 결정:** U-03 당첨 번호 보존 예외 없음(등수 개수만 영구), 커밋 이메일 공개 OK (Q-04 일부)
- **결정:** D-03 · D-04 · D-05
- **Task:** T-002 DONE, T-003 블록 작성
- **테스트:** mermaid-cli 10개 통과, NY Open Data 실데이터 확인
- **다음:** T-003 Codex 위임

## 2026-12-06 (계속) — T-003 백엔드 골격

- **Task:** T-003 DONE (Codex 구현 → BLOCKED 보고 → Claude가 빌드 · 통합 테스트 · bootRun 실행, 리뷰 수정 4건 직접)
- **테스트:** build 6/6, health UP
- **다음:** T-004 Codex 위임
