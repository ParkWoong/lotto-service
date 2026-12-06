# USER_REQUIREMENTS

> 사용자가 확정한 사항. AI가 임의로 바꾸지 않는다. 바뀌면 `~~취소선~~ → U-yy로 대체`로 남긴다.
> 상세는 원문 섹션을 따른다 (M§n = `docs/MASTER_PROMPT.md`, A§n = `docs/ARCHITECTURE.md`).

## 기획 시 확정 (M · A 원문, 2026-12-06)

| 항목 | 내용 | 원문 |
|---|---|---|
| 범위 | Phase 1 = 일본(ロト6 · ロト7) + 미국(Powerball · Mega Millions) 백엔드 + 간단한 한국어 사이트 | A§15, M§1 |
| 스택 | Java 17 · Spring MVC · WebClient · JPA · MySQL 8.4 · Flyway · Next.js · 모노레포 · 나라별 패키지 | M§4, A§4 |
| AI | Ollama `qwen3.5:4b`를 미니 PC(Tailscale `100.94.80.30:11434`)에서 호출. AI는 전략 · 설명만, 추첨은 코드 | A§2, A§6-3-1 |
| 일본 출처 | ちゃおすワールド (みずほ銀行 403, 우회하지 않음) | A§8-2 |
| 보관 | 만든 번호는 21일 후 삭제, **AI 추천 · 전략은 영구 보존** | A§6-4, A§7 |
| 하드코딩 금지 | URL · 경로 · cron · 제한값 · 쿼리 · 프롬프트 · 메시지는 설정 파일 | A§12 |
| 코드 스타일 | workspace_dev 스타일 · 어노테이션 (코드 · 값 · 이름은 복사 금지) | M§4, AGENTS.md §4 |
| 디자인 | 웹 디자인은 Claude 담당, Phase 1은 기능 위주 화면 | M§2.1-1 |
| Git | `main` · `dev`, Task당 커밋 1개, 한국어 Conventional Commits. Push · 원격 생성은 승인 후 | M§5 |
| 참고 코드 | Java 8 프로토타입은 쓰지 않는다 | M§4 |

## U-01 설정 · env 파일 이름과 비밀값 분리 (2026-12-06)
- workspace_dev처럼 프로필 이름을 붙인다: `application.yml` + `application-local.yml` · `-dev.yml` · `-prod.yml`, env는 `.env.local` · `.env.dev` · `.env.prod`.
- **비밀값(비밀번호 · API 키 · 토큰)은 환경과 상관없이 `.env.secret` 하나에만** 두고 Git에 올리지 않는다.
- Git 제외: `-local` 파일과 `.env.secret`. `.env.dev` · `.env.prod`는 비밀값 없이 커밋한다.
- `*.example` 같은 템플릿 파일은 만들지 않는다. 필요한 키는 README에 적는다.
- 로컬 DB 비밀번호는 사용자가 지정한 값을 `.env.secret`에만 둔다.

## U-02 저장소 공개 범위 (2026-12-06)
- GitHub **public** 저장소로 올린다 (생성 · Push 시점은 사용자 승인 후). 그래서 커밋되는 모든 파일에 비밀값이 없어야 한다.

## U-03 당첨 번호 보관 (2026-12-06, A§14-2 · Q-02 해결)
- 1~2등에 당첨된 번호 세트도 **예외 없이** 21일 보관 정리 대상이다 (AI 추천만 예외, A§6-4).
- 대신 **회차별 1~5등 당첨 개수는 영구 보존**한다 (`draw_pick_stats`, 회차 · 알고리즘 · 등수 · 개수). 회차의 공식 당첨 번호(`draw`)도 영구.

## U-04 수집 · 저장 · AI 호출 로깅 (2026-12-06)
- 스케줄러로 데이터를 가져와 DB · 메모리에 저장하는 과정과 AI 호출 과정을 SLF4J로 로깅한다.
- **개행을 써서 가독성 좋게** 남긴다 (형식은 `AGENTS.md` §4.1, 대상 Task T-005 · T-006 · T-007).
