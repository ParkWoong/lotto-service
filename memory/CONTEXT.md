# CONTEXT — 현재 프로젝트 상태

> 새 세션은 이 파일부터 읽는다. 최종 갱신: 2026-12-25 (T-030 AdSense, dev 커밋)

- **목적:** 일본 · 미국(→ 한국 · 호주) 복권 당첨 번호 수집 + 번호 1~5세트 생성 + AI(Ollama) 가중치 전략 + 등수 집계 공개. 상세: `docs/ARCHITECTURE.md`
- **현재 단계:** Phase 1. T-000 ~ T-009 DONE → **Phase 1 완료 보고** (`docs/PHASE1_REPORT.md`, 14 DONE). T-010 디자인 DONE · **Phase 1 완료, main 병합(`5d9dd10`)**. 원격 `https://github.com/ParkWoong/lotto-service` (public, 기본 브랜치 main). **T-011 ~ T-013 화면 재작업 DONE (U-06 ~ U-08, 우주 색감 · 나라 색 그라데이션 · 메인 호버 추첨기 · 문구 JSON, 채팅은 화면에서 뺌, `dev`에만 커밋 · 미push)**. 서비스 이름 `AI 로또 생성기`(사용자 결정). 남은 것: ロト6 · 7 로고(사용자 제공 대기). Ollama 모델은 `qwen3.5:4b` 사용 확정(2026-12-08 사용자 결정, 운영은 application.yml 기본값). `dev` push 완료(main 병합은 Phase 2 중 나중에). **Phase 2 시작:** 순서 한국 수집기(T-014 DONE — 1~1253회 수집) → 호주(T-015 DONE — Lotterywest 5게임, 2026-12-07부터 쌓음) → AI L2(T-017 DONE — 125후보 재생 · Thompson, AI 없으면 고른 후보) → 다국어(T-018 DONE — /ko · /ja · /en, 페이지마다 한 언어, U-10) → SEO(T-019 DONE) → **main 병합 2c8ef9e** → 배포 준비(T-021 PARTIAL — 파일 완료, 미니 PC에서 실행 확인 남음, U-13 · `docs/DEPLOY.md`). 남은 것: AI 연결(T-016) · **배포 설계**(아직 없음) · main 병합 → 4B vs 9B(T-016, 미니 PC Ollama 연결 대기 — Mac에서 11434 무응답, `harness/ai-compare/compare_models.py` 준비됨) → L2 → 다국어 → SEO · AdSense
- **운영 (2026-12-08~):** 미니 PC(이 Windows PC) Docker `lotto-prod`, `https://www.everylottoai.com`. Tunnel `/api` → backend:8080, 나머지 → frontend:3000, `/ws` 닫음(U-14). Ollama는 같은 PC `host.docker.internal:11434`, `qwen3.5:4b`. **남은 것:** WAF `/api/admin` 차단 · Rate limiting · Always Use HTTPS · Ollama 방화벽(공용 허용 규칙 제거) · 재부팅 시험 · 21:00 배치 확인 · `BACKUP_DIR` Google Drive 경로
- **2026-12-08 오후:** T-022 메인 한 줄 · 게임 탭 원어, T-023 AI 설명 ja · en 번역(V4) + `POST /api/admin/batch`, T-024 배치 Slack 요약 (U-15 · U-16). 백엔드 107/107. **운영 미반영** — 미니 PC 배포 후 수동 배치 필요, AI 꺼짐 때 만든 다음 회차 전략은 백업 후 삭제 · 재생성(SESSION_LOG). 다음 후보: AI 제안이 후보와 멀 때 코드 문구 대신 `explain`으로 설명, 4b 프롬프트 품질.
- **CI/CD (U-17 · U-18):** main 병합 → **Jenkins 폴링(매일 08시대)** → `Jenkinsfile` 파이프라인이 docker compose로 직접 **블루-그린**(Sync · Plan · Backup · Build · Start · Switch · Finish · Slack, `deploy.ps1`은 예비)(backend/frontend blue · green + Caddy proxy, 쉬는 색 검증 뒤 `caddy reload` 전환, 실패 시 운영 그대로, `ACTION=ROLLBACK`). 이미지 태그 = 커밋 해시. 배포 금지 20:50-21:20 · 03:50-04:40. 테스트 단계 없음. **T-029 운영 반영 (2026-12-10, main `6b6c516`, 운영 색 blue). 남은 것: Cloudflare 경로 `http://proxy:80`(사용자), DEV_CHANGES §6의 AI 꺼짐 전략 정리 · 수동 배치(선택).** Java 쪽(ShedLock 등)은 개발 서버에서 먼저(Q-06). **미니 PC Claude는 `docs/CICD.md`부터.**
- **AdSense (U-19 · T-030, 2026-12-25):** 스크립트 · `ads.txt` · 맨 아래 칸(오른쪽 칸은 승인 전까지 주석 처리), 개인정보처리방침(T-031) 구현, 운영 미반영. 광고 단위 ID를 `deploy/.env.prod` `NEXT_PUBLIC_ADSENSE_SLOT`에 넣으면 칸이 나온다. 남은 것: main 병합 · CMP · 방침 문의 이메일.
- **데이터:** 운영 DB는 백업 복원 — ロト6 2,161 · ロト7 706 · 한국 1,253 · MM 2,563 · PB 2,034 · 호주 5게임 각 10회
- **주의:** Codex 샌드박스는 네트워크 · Docker가 막혀 Gradle 빌드를 못 한다 → 빌드 · 통합 테스트 · bootRun은 Claude가 실행
- **설계:** `docs/DATABASE.md` · `docs/API_CONTRACT.md`(+ 게임 규칙 yml 부록 A) · `docs/FLOW.md`
- **환경:** Java 17.0.15 · Node 25.5 · Docker 29.6 · MySQL 8.4.10 컨테이너 `lotto-mysql`(127.0.0.1:3307) · Ollama 미니 PC `100.94.80.30:11434` 맥에서 접속 가능(Tailscale 규칙), 호출당 ~30초 · Codex 0.173 · 포니테일 · hallmark · unslop (`harness/PROGRESS.md`)
- **결정:** D-01 Spring Boot 4.2.0, D-02 전용 MySQL 컨테이너, D-03 통계 일치 수 합계, D-04 과거 시대는 범위만, D-05 번호 문자열 저장, D-06 UTC 시각 변환 없이 저장 (`docs/DECISIONS.md`)
- **사용자 확정:** U-01 env 프로필 이름 + 비밀값 `.env.secret` 분리, U-02 public 저장소, U-03 당첨 번호 보존 예외 없음(등수 개수만 영구), U-04 수집 · 저장 · AI 로그 여러 줄 블록 (`memory/USER_REQUIREMENTS.md`)
- **미결:** Q-04(원격 저장소 이름 · 생성 시점, 커밋 이메일은 공개 OK) , Q-05(공식 원문 미확인 규칙 · 楽天銀行 링크) — `memory/OPEN_QUESTIONS.md`
- **Git:** `main`(기획 문서 기준선) · `dev`(작업). 원격 없음
- **문서:** 규칙 `AGENTS.md` · Task `harness/TASKS.md` · 진행 `harness/PROGRESS.md` · 결정 `docs/DECISIONS.md`
