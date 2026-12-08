# Lotto Service
해당 서비스는 AI로 개발한 프로젝트입니다.


일본 · 미국(이후 한국 · 호주) 복권의 당첨 번호를 모으고, 여러 알고리즘으로 번호를 1~5세트 만들어 주는 서비스입니다.
가중치 전략은 로컬 AI(Ollama `qwen3.5:4b`)가 정하고, 실제 번호는 코드가 뽑습니다. **어떤 방식도 당첨 확률을 바꾸지 않습니다.**

- 설계: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)
- 전체 흐름: [docs/FLOW.md](docs/FLOW.md)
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
| `.env.dev` · `.env.prod` | dev · prod 실행 시 만드는 프로필 설정 (비밀값 없음) | 포함 대상 |
| `.env.secret` | 비밀값만 | 제외 — 직접 만든다 |

| 키 | 파일 | 설명 |
|---|---|---|
| `DB_URL` | `.env.{profile}` | MySQL JDBC 주소 (`serverTimezone` 생략, D-06) |
| `DB_USERNAME` | `.env.{profile}` | DB 사용자 |
| `OLLAMA_URL` | `.env.{profile}` | Ollama 주소 (Tailscale 연결 필요) |
| `OLLAMA_MODEL` | `.env.{profile}` | Ollama에 설치된 모델 이름 |
| `AI_ENABLED` | `.env.{profile}` | Ollama 전략 요청 여부 |
| `SCHEDULER_ENABLED` | `.env.{profile}` | 수집 · 판정 · 추천 배치와 보관 정리 실행 여부 |
| `SCHEDULER_ZONE` | `.env.{profile}` | 스케줄러 시간대 |
| `SCHEDULER_BATCH_CRON` | `.env.{profile}` | 수집 · 판정 · 추천 배치 cron |
| `SCHEDULER_CLEANUP_CRON` | `.env.{profile}` | 보관 정리 배치 cron |
| `CHAT_ALLOWED_ORIGINS` | `.env.{profile}` | WebSocket 접속을 허용할 프론트 Origin 목록 |
| `DB_PASSWORD` | `.env.secret` | DB 비밀번호 |
| `SLACK_WEBHOOK_URL` | `.env.secret` | 수집 · AI 알림 웹훅 |
| `ADMIN_TOKEN` | `.env.secret` | 관리자 API 토큰 |

## 로컬 실행

### 1. 준비물과 MySQL

JDK 17, Docker, Node.js와 npm을 준비합니다. 개발 환경에서는 Node.js 25.5를 사용합니다. 미니 PC의 Ollama를 사용하거나 실호출 테스트를 실행하려면 백엔드 PC를 같은 Tailscale 네트워크에 연결합니다.

처음 실행할 때 다음을 실행합니다. 비밀번호 입력 프롬프트에는 `.env.secret`에 설정할 `DB_PASSWORD`와 같은 값을 입력합니다. 기존 `lotto-mysql` 컨테이너가 중지된 상태라면 `docker start lotto-mysql`을 실행합니다.

```sh
(
    printf 'MySQL 앱 사용자 비밀번호: '
    IFS= read -rs MYSQL_PASSWORD || exit 1
    printf '\n'
    export MYSQL_PASSWORD
    docker run -d --name lotto-mysql \
      -p 127.0.0.1:3307:3306 \
      -v lotto-mysql-data:/var/lib/mysql \
      -e MYSQL_DATABASE=lotto -e MYSQL_USER=lotto \
      -e MYSQL_RANDOM_ROOT_PASSWORD=yes -e MYSQL_PASSWORD \
      mysql:8.4
)
```

### 2. 백엔드 실행과 테스트

백엔드 디렉터리에 위 표의 로컬 env 파일을 준비하고, 새 체크아웃이라면 로컬 프로필 yml도 추가합니다. 기본 로컬 설정은 방금 만든 MySQL 컨테이너에 연결하고, 첫 기동 시 Flyway가 스키마를 적용합니다. [백엔드 로컬 프로필 설정](lotto-service-backend/README.md#로컬-프로필)

```sh
cd lotto-service-backend
GRADLE_USER_HOME="$PWD/.gradle-home" ./gradlew build
GRADLE_USER_HOME="$PWD/.gradle-home" ./gradlew bootRun --args='--spring.profiles.active=local'
```

기본 빌드는 Docker로 MySQL 통합 테스트를 실행합니다. 백엔드가 뜨면 [헬스 체크](http://localhost:8080/actuator/health)와 [Swagger UI](http://localhost:8080/swagger-ui/index.html)를 열 수 있습니다. OpenAPI JSON은 `/v3/api-docs`에서 제공하며, `prod`에서는 Swagger UI와 OpenAPI JSON이 비활성화됩니다.

Ollama 실호출만 테스트하려면 백엔드 디렉터리에서 다음을 실행합니다. 원격 Ollama를 쓸 때는 실행 셸에 `OLLAMA_URL`과 `OLLAMA_MODEL`을 내보냅니다. 테스트는 앱의 `local` 프로필로 기동하는 과정과 별개입니다.

```sh
GRADLE_USER_HOME="$PWD/.gradle-home" ./gradlew test -PincludeTags=live
```

### 3. 수집 · 추천 배치와 관리자 API

- `.env.local`의 `SCHEDULER_ENABLED`를 `true`로 설정하고 백엔드를 재시작하면 배치가 기본 한국 시간 21:00, 보관 정리가 04:00에 실행됩니다. 바로 확인하려면 `SCHEDULER_BATCH_CRON`을 가까운 시각으로 지정해 재시작합니다. 수집 직후 판정 · 집계와 다음 회차 추천이 이어집니다.
- Ollama를 사용하려면 `AI_ENABLED`를 `true`로 설정하고 `OLLAMA_URL`에는 미니 PC의 Tailscale 접속 주소, `OLLAMA_MODEL`에는 설치된 모델 이름을 지정합니다. AI를 꺼도 배치는 기본 전략으로 추천을 준비합니다. 이미 세트가 모두 저장된 회차의 추천은 다음 배치에서도 재사용합니다.
- 관리자 API의 `X-Admin-Token`에는 백엔드 `.env.secret`의 `ADMIN_TOKEN`을 사용합니다. 다음 예에서는 `<ADMIN_TOKEN>`을 해당 토큰으로 바꿉니다. 수집 요청 본문을 생략하면 전체 게임을 수집합니다.

```sh
curl -fsS -X POST http://localhost:8080/api/admin/collect \
  -H 'X-Admin-Token: <ADMIN_TOKEN>' \
  -H 'Content-Type: application/json' \
  --data '{"game":"loto6"}'

curl -fsS http://localhost:8080/api/admin/collect/status \
  -H 'X-Admin-Token: <ADMIN_TOKEN>'
```

관리자 수집 API는 수집까지만 실행합니다. 새 DB에서 프론트 스모크를 실행하려면 배치가 전체 게임 수집, 판정 · 집계와 추천을 마칠 때까지 기다립니다.

### 4. 프론트 실행과 스모크

백엔드가 실행 중인 상태에서 새 터미널을 열고 저장소 루트에서 실행합니다.

```sh
cd lotto-service-frontend
npm ci
npm run dev
```

[로컬 프론트엔드](http://localhost:3000)에서 최신 번호와 등수 표를 열고, 게임 페이지에서 번호 생성 · AI 추천과 설명 · 구매 링크를 확인합니다. 채팅은 `/chat`에서 확인합니다. 기본 주소와 포트를 바꿀 경우 프론트의 HTTP 대상은 `BACKEND_URL`, 브라우저의 WebSocket 대상은 `NEXT_PUBLIC_CHAT_WS_URL`, 백엔드가 허용할 프론트 Origin은 `CHAT_ALLOWED_ORIGINS`로 설정합니다.

프론트 디렉터리의 별도 터미널에서 정적 검사 · 빌드와 Playwright 스모크를 실행합니다.

```sh
npm run lint
npx tsc --noEmit
npm run build
npx playwright install chromium
npm run test:e2e
```

스모크는 실행 중인 프론트에 접속해 4개 게임의 등수 표, Powerball 이름 번호 생성과 재현성, AI 설명 표시를 확인합니다. 다른 프론트 주소에서 실행하려면 `PLAYWRIGHT_BASE_URL`을 지정합니다. 검증 후 두 서버를 실행한 터미널에서 `Ctrl+C`로 종료합니다.
