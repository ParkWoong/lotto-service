# Lotto Service

일본 · 미국(이후 한국 · 호주) 복권의 당첨 번호를 모으고, 여러 알고리즘으로 번호를 1~5세트 만들어 주는 서비스입니다.
가중치 전략은 로컬 AI(Ollama `qwen3.5:4b`)가 정하고, 실제 번호는 코드가 뽑습니다. **어떤 방식도 당첨 확률을 바꾸지 않습니다.**

- 설계: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)
- 전체 흐름: `docs/FLOW.md` (T-002에서 작성)
- 개발 진행 방식: [`docs/MASTER_PROMPT.md`](docs/MASTER_PROMPT.md)

## 구성

| 폴더 | 내용 |
|---|---|
| `lotto-service-backend/` | Java 17 · Spring Boot 4.2 (MVC) · JPA · MySQL 8.4 · Flyway |
| `lotto-service-frontend/` | Next.js · TypeScript |
| `docs/` · `harness/` · `memory/` | 설계 · 작업 관리 · 진행 기록 |

## 환경 변수 (`lotto-service-backend/`)

| 파일 | 내용 | Git |
|---|---|---|
| `.env.local` | 로컬 프로필 설정 | 제외 — 직접 만든다 |
| `.env.dev` · `.env.prod` | 프로필 설정 (비밀값 없음) | 포함 |
| `.env.secret` | 비밀값만 | 제외 — 직접 만든다 |

| 키 | 파일 | 설명 |
|---|---|---|
| `DB_URL` | `.env.{profile}` | 예: `jdbc:mysql://localhost:3307/lotto?characterEncoding=UTF-8` (`serverTimezone` 넣지 않음, D-06) |
| `DB_USERNAME` | `.env.{profile}` | DB 사용자 |
| `OLLAMA_URL` | `.env.{profile}` | Ollama 주소 (Tailscale 연결 필요) |
| `OLLAMA_MODEL` | `.env.{profile}` | 예: `qwen3.5:4b` |
| `AI_ENABLED` | `.env.{profile}` | `false`면 AI 없이 기본 전략 |
| `DB_PASSWORD` | `.env.secret` | DB 비밀번호 |
| `SLACK_WEBHOOK_URL` | `.env.secret` | 수집 실패 알림 웹훅 |
| `ADMIN_TOKEN` | `.env.secret` | 관리자 API 토큰 |

## 실행

> 작성 예정 (T-009). 로컬 DB는 Docker `mysql:8.4`를 `127.0.0.1:3307`에 띄워 씁니다.
