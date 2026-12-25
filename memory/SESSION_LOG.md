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

## 2026-12-06 (계속) — U-04 · T-004

- **사용자 결정:** U-04 수집 · 저장 · AI 호출 로그를 여러 줄 블록으로
- **Task:** T-004 DONE (Codex 구현, Claude 빌드 35/35, ClockConfig 이동)
- **다음:** T-005 블록 작성 (ちゃおすワールド 주소 확인) → Codex

## 2026-12-06 (계속) — T-005 수집

- **사용자 제공:** ちゃおすワールド 기본 주소 (A§8-2)
- **Task:** T-005 DONE (Codex 구현, Claude 빌드 48/48 · 실제 수집 4게임 · 재실행 중복 0, 수정 5건)
- **결정:** D-06
- **다음:** T-006 블록 작성 → Codex

## 2026-12-06 (계속) — 관리자 토큰 · T-006 착수

- **사용자 결정:** 관리자 토큰을 만든다 → Claude 추천대로 32자 무작위 값을 `.env.secret` `ADMIN_TOKEN`에 넣음 (사용자 승인, 값은 기록하지 않음). 4자리 숫자 · 해시 전송은 추측 공격에 약해서 쓰지 않음
- **Task:** T-006 블록 작성 → Codex
- **T-006 DONE:** 56/56 + live 1/1. 로컬 배치로 4게임 AI 전략(전부 Ollama 성공) · AI 5세트 저장. JDBC `serverTimezone` 9시간 밀림 발견 → `.env.local` URL 수정 · 행 보정 · D-06 추가

- **U-05 (2026-12-06):** 사용자 요구 추가 → 문서 반영 (A§2 · §6-1 · §11-3 · §16, API_CONTRACT, FLOW §3-2, DATABASE). T-007 · T-008 범위에 넣음
- **T-007:** 블록 작성 → Codex (U-05 엔진 · API 포함)
- **T-007 DONE:** 70/70 + 실호출. 채팅 기록 상한 · 링크 정규식 오탐 직접 수정. Slack 실전송은 웹훅 URL 대기
- **T-008:** Next.js 16.5 골격 · 의존성 · Playwright 설치(Claude) → 블록 작성 → Codex. AI 프롬프트에 "확률을 높인다" 표현 금지 추가 (A§2 위반 발견)
- **T-008 DONE:** Playwright 1/1 + 화면 확인. 프롬프트 수정 후 ロト6 전략 재생성(확률 표현 없음)
- **T-009 DONE · Phase 1 보고:** M§9 13 DONE · 1 PARTIAL(Slack 실전송). FLOW · README 갱신(Codex). 로컬 전략 4게임 새 프롬프트로 재생성
- **사용자 승인:** Slack 웹훅을 `.env.secret`에 등록(값 기록 안 함) → 직접 전송 `ok` · 앱 알림 SENT. T-010 디자인 · Push · main 병합 진행 승인
- **T-010 DONE:** Hallmark redesign(Carnival, 시스템 글꼴), DESIGN.md 작성
- **Push · 병합 (사용자 승인):** 전체 이력 비밀값 검사 0건 → GitHub `ParkWoong/lotto-service` public 생성, dev · main push, `dev` → `main` --no-ff 병합(`5d9dd10`), 기본 브랜치 main
- **세션 종료 (2026-12-06):** 로컬 확인 후 사용자 결정 — 디자인 · UI를 전면 재작업한다 (다음 세션). 번호 생성이 백엔드 `PickEngine`에 있는 이유 설명. 서버 8080 · 3000 해제, 미커밋 없음

## 2026-12-07
- **U-06:** 사용자 와이어프레임 PDF(`design-ref/`) + 우주 테마 · 나라별 페이지 · 문구 JSON · 로고 요청 → 문서 반영
- **T-011 DONE (Claude):** 화면 전면 재작업. 로고는 미국 2개만 확보(일본은 공식 사이트가 JS 렌더링, みずほ는 접근 거부 → 우회하지 않음). Docker Desktop 재시작 1회(종료 직후 재실행으로 멈춤)
- **U-07 · T-012 DONE (Claude):** 사용자 수정 요청 6건 반영(이름은 후보만 제안). AI 모델이 9b로 바뀜(사용자, 느리면 4b 호출 허용) — 이번 작업은 AI 호출 없음
- **U-08 · T-013 DONE (Claude):** "우주"는 색감만이라는 사용자 정정 → 별 · 별자리 제거, 메인 추첨기(호버 시 공 움직임). 이름 후보 2차 제안, 결정 대기
- **사용자 결정:** 서비스 이름 `AI 로또 생성기`. 나라 페이지 추첨기는 이름 오른쪽에 크게 (T-013)
- **Phase 2 시작:** dev push(비밀값 검사 0건). U-09 호주 전국(Weekday Windfall), Q-01 해결. 동행복권 API 실측(`harness/data-raw/T-014_dhlottery_api.md`) → T-014 블록 → Codex
- **T-014 PARTIAL:** 빌드 77/77, 실수집은 동행복권 TCP 연결 불가로 대기 (확인 요청 뒤 일시 차단 추정, 우회 안 함). 페이지 간격 3s
- **T-014 DONE:** 연결 복구 후 1253건 수집(386초), 재실행 NO_NEW. 다음 4B vs 9B 비교 (T-015, 미니 PC Ollama 재시작 대기)
- **T-015 DONE:** 호주 5게임 Lotterywest 수집(실행당 1요청). Weekday Windfall = WA Millionaire Medley. Saturday 회차 2씩 → draw-no-steps 설정. 엠블럼 긴 단어 축소. T-016(4B vs 9B)은 Ollama 연결 대기
- **T-017 DONE:** L2 재생 · Thompson. 실데이터 배치 17초, 1위 적중률은 랜덤 기대와 비슷(정상). 화면 문구 '기본 전략' → 'AI 연결 없이 코드가 고른 전략'. 다음: 다국어
- **T-018 DONE:** 다국어 /ko · /ja · /en (U-10, 게임 이름까지 번역). next/root-params · proxy.ts. 다음: SEO
- **T-019 DONE:** SEO (메타 · hreflang · 회차별 페이지 · sitemap 2.6만 주소). 사용자 질문 '이걸로 끝?' → 남은 것: AI 성적 페이지 · AI 연결 · 배포(미설계) · AdSense · 채팅은 나중
- U-11: AI 성적 페이지 안 만듦(사용자). 사용자 확인용으로 로컬 서버 띄워 둠(백엔드 8080 · 프론트 3000 next start)
- T-020 DONE (U-12): fallback 문구 제거 · 추첨기 가라앉기 · 카드 버튼 위치 · 나라 언어로 이동. 사용자 질문: 회차별 AI 전략 저장? → strategy 테이블에 게임 × 회차로 이미 저장(모델 · fallback 여부 포함)
- U-13 · T-021: 배포 파일 완성(PARTIAL). 사용자: 맥에서 운영 띄우기 불필요 → 미니 PC 첫 배포 때 확인. 다음: main 병합 승인 → 미니 PC §3 설정 · 도메인 구매
- main 병합 (사용자 승인): 2c8ef9e "chore: Phase 2 배포 준비 — dev 병합" (T-014~T-021). 다음: DEPLOY §10 2단계(미니 PC 기본 설정 · Ollama 상시 실행) · 도메인 구매
- **세션 종료 (2026-12-07):** 오늘 T-014~T-021 · U-11~U-14. main 병합 `2c8ef9e`. dev의 `1a06136`(U-14 문서) · 이 기록은 **push 안 함**(사용자 승인 전). 서버 꺼짐. 다음: 미니 PC 배포(DEPLOY §10 2단계~) → Ollama 상시 실행 후 T-016 4B vs 9B 비교로 모델 결정.
- **2026-12-08 첫 운영 배포 (T-021 DONE, U-14):** 미니 PC에서 `deploy.ps1` 성공(`d2408cb`). 모델 4b 확정. 백엔드가 만든 행 때문에 복원 거부 → 스키마 일치 확인 후 사용자 승인으로 DB 비우고 `restore.ps1`. Tunnel `/api`만(채팅 `/ws` 닫음). 외부 접속 확인. 보안 점검: Ollama 0.0.0.0 + 공용 방화벽 허용 발견, WAF 미설정(관리자 API 외부 401). 다음: WAF · Rate limit · Always HTTPS · Ollama 방화벽 · 재부팅 시험 · 21:00 배치
- **2026-12-08 오후 (T-022~T-024, U-15 · U-16):** 맥 → 미니 PC 개발 DB 덤프 전달(Taildrop), Ollama 방화벽(ollama.exe Private Block 규칙) 정리 후 맥에서 4b 호출 확인. origin/main 병합(문서 충돌 3개 양쪽 유지). T-022 화면 한 줄 · 게임 탭 원어, T-023 설명 번역 · 수동 배치(14분, 호출당 ~30초), T-024 배치 Slack 요약(실제 전송 SENT). 로컬 DB: AI 꺼짐 때 만든 다음 회차 5개 삭제 후 AI로 재생성. 발견: AI 제안이 후보와 멀면 코드 문구(`ai.strategy.bandit`)로 설명이 바뀜 — 다음 회차 10개 중 3개.
- **세션 종료 (2026-12-08 밤):** 오늘 T-022~T-026 · U-15~U-17. dev push `a562038`까지 (main 미병합 — 운영은 아직 `c5a0078`). 영어 이름 AI Lottery Generator. CI/CD: Jenkins 폴링 매일 08시대 → backup → deploy(`docs/CICD.md`), 이미지 정리는 미니 PC에서 첫 확인 필요. 대기: T-025(코드 문장 대신 AI 설명), T-027(Groovy로 옮길지). 서버 꺼짐, 맥 `lotto-mysql` 정지. 다음: main 병합 → 미니 PC 배포 · Jenkins 설정 · 수동 배치.
- **2026-12-09 (T-028, 미니 PC):** Jenkins Windows 설치 · 폴링 · 운영 매뉴얼 `docs/JENKINS.md` 작성(설치는 아직). 발견: 8080은 backend라 Jenkins 8090, Store판 pwsh → ZIP판 필요(7.7부터 MSI 없음, winget은 Store판과 겹쳐 설치 안 됨), `BACKUP_DIR` 사용자 환경 변수 `C:\lotto-backup` 우선(비어 있음), 04:30 백업 작업 미등록. 작업은 운영 폴더가 아닌 dev worktree `C:\lotto-service-dev`에서.
- **2026-12-10 (T-029 · U-18, 미니 PC):** 서비스 다운 원인 = Docker Desktop 꺼짐(재부팅 추정) → 켜서 복구, 08:10 첫 폴링 배포(#1)도 같은 이유로 Backup 실패. Jenkins 화면 스크립트에 Slack `post` 알림 적용(설정 백업 `config.xml.bak-20261210`). 사용자 결정: Jenkins로 배포 · 블루-그린 무중단 · `Jenkinsfile` 저장소 · Java 쪽은 개발 서버 먼저. 구현(Claude 직접): compose 두 색 + Caddy proxy, `deploy.ps1` 블루-그린 · `-Rollback` · 금지 시간, `Jenkinsfile`. 처음엔 Jenkins가 `deploy.ps1`을 부르게 했으나 사용자 지적(파이프라인이 컨테이너까지 직접) → `Jenkinsfile`을 docker compose 직접 방식으로 다시 쓰고 `deploy.ps1`은 예비로. 실제 Jenkins 테스트 작업(`C:\lotto-bgtest`)에서 배포 · 복귀 · 실패 요청 실패 0, 첫 전환 약 3초, Slack 전송. 발견: Caddy는 `handle`을 `respond`보다 먼저 실행 → `route`로 차단 순서 고정. 프론트 rewrites가 빌드 때 `http://backend:8080` 고정 → proxy 별칭 `backend` 유지. dev push(로컬에 있던 T-028 커밋 3개 포함). 다음: 사용자 Cloudflare 경로 · main 병합 승인 → CICD §5 순서.
- **2026-12-10 운영 반영 (사용자 승인):** dev → main ff(`6b6c516`), `lotto-deploy` SCM 전환(시각 트리거로 첫 빌드, 첫 실행에서 폴링 트리거로 교체), #2 SUCCESS 이전 구성 → blue · V4 · Slack. 첫 전환 측정 끊김 내부 · 외부 각 1회. 다음: 사용자 Cloudflare `http://proxy:80` → 외부 `/api/admin` 403 확인, DEV_CHANGES §6 3 · 4단계(선택).
- **2026-12-25 (T-030 · U-19):** AdSense 스크립트 · `ads.txt` · 좌우 광고 칸. 슬롯 ID가 없어 칸은 꺼 둔 상태. 맥 `dev`의 미push 기록 커밋을 원격 `dev` 위로 rebase. 다음: 광고 단위 ID, 개인정보처리방침, main 병합.
