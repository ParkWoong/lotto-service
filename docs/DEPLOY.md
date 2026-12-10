# 미니 PC 운영 배포 가이드

> 2026-12-07 작성 · 갱신 (프로젝트 상태: T-020까지 `dev`에 push, `main`은 Phase 1 병합 시점. Spring Boot 4.2 · Java 17 · Next.js 16).
> 결정: 외부 접속은 **Cloudflare에서 산 도메인 + Cloudflare Tunnel**, MySQL은 미니 PC Docker + **Google Drive 동기화 폴더로 백업**.
> 이 문서는 **배포 방법의 기준**이다. 실제 파일(Dockerfile · compose · 스크립트)은 배포 Task에서 만든다 (§9).

## 1. 목표 구성

```mermaid
flowchart LR
    U[방문자 브라우저] -->|https| CF[Cloudflare<br/>DNS · TLS · WAF]
    CF -->|Tunnel, 들어오는 포트 없음| CFD

    subgraph PC[미니 PC · Windows 11 · N100 · 16GB]
        subgraph D[Docker Desktop · WSL2]
            CFD[cloudflared] -->|/api| BE[backend :8080]
            CFD -->|그 외| FE[frontend :3000]
            FE -->|서버 렌더링| BE
            BE --> DB[(mysql 8.4)]
        end
        OL[Ollama · Windows 앱<br/>:11434]
        BE -->|host.docker.internal:11434| OL
    end

    MAC[맥 · 개발] -. Tailscale .-> OL
    MAC -. Tailscale 원격 접속 .-> PC
```

| 구성 요소 | 실행 방식 | 이유 |
|---|---|---|
| Ollama | **Windows 앱 그대로** (Docker 아님) | 이미 동작 중. 미니 PC의 Ollama는 로또 서비스 전용 (번역 프로젝트는 종료 · 삭제 예정, U-14) |
| MySQL 8.4 | Docker 컨테이너 | 맥 개발 환경과 같은 버전 · 같은 방식, 설치 흔적이 없다 |
| backend · frontend | Docker 컨테이너 (미니 PC에서 빌드) | 맥(ARM)과 미니 PC(x86) CPU가 달라 이미지를 그 자리에서 만든다 |
| cloudflared | Docker 컨테이너 | 공유기 포트 개방 없이 외부 접속, 집 IP가 노출되지 않는다 |

**외부에 열리는 것은 Cloudflare Tunnel 하나뿐이다.** MySQL · Ollama · 백엔드 포트는 인터넷에 열지 않는다.

**Tailscale의 역할:** 운영 요청 경로에는 없다 (방문자 → Cloudflare, 백엔드 → 같은 PC의 Ollama). 사용자 전용 통로로만 쓴다 — 맥 개발 환경의 Ollama 호출, 맥에서 미니 PC 원격 관리(원격 데스크톱 · 관리자 API · 로그), 비밀값 파일 전달(Taildrop).

## 2. 메모리 예산 (16GB)

| 항목 | 예상 |
|---|---|
| Windows 11 자체 | 3~4GB |
| Ollama `qwen3.5:4b` 로딩 | 약 4GB (9B면 약 6GB) |
| WSL2(Docker) 상한 | **5GB로 제한** (`.wslconfig`) |
| └ MySQL | 0.5~1GB (`innodb_buffer_pool_size=256M`) |
| └ backend | 0.8~1GB (`-Xmx768m`) |
| └ frontend · cloudflared | 0.3~0.4GB |
| 여유 | 1~3GB |

- 9B 모델(§6-3-2 비교)을 써도 약 6GB라 예산 안에 들어간다 (번역 모델이 없어졌으므로).
- `%USERPROFILE%\.wslconfig`:
  ```ini
  [wsl2]
  memory=5GB
  processors=3
  ```
  (N100은 4코어. 1코어는 Ollama · Windows 몫으로 남긴다.)

## 3. 미니 PC 기본 설정 (한 번만)

| # | 할 일 | 왜 |
|---|---|---|
| 1 | 전원 옵션: 절전 · 디스크 끄기 **사용 안 함** | 서버가 잠들지 않게 |
| 2 | BIOS: **Restore on AC Power Loss = Power On** | 정전 후 자동 부팅 |
| 3 | Windows 자동 로그인 (`netplwiz`) | Docker Desktop · Ollama 앱은 로그인해야 뜬다. 대신 PC 자체 보관에 주의 |
| 4 | Windows Update 다시 시작 시간: 배치(21:00) · 정리(04:00) · 백업(04:30)과 겹치지 않게 **05:30** 등으로 | 배치 중 재부팅 방지 |
| 5 | Tailscale: **Run unattended** 켜기 | 로그인 전에도 Tailscale이 붙는다 |
| 6 | Docker Desktop 설치 (WSL2 백엔드) → Settings: **Start Docker Desktop when you sign in** | 재부팅 후 컨테이너 자동 시작 |
| 7 | Git 설치 · 저장소 clone (§6) | 배포 코드 받기 |

### 3-1. Ollama 상시 실행으로 바꾸기
지금은 PowerShell 창의 `ollama serve`라서 **창을 닫거나 재부팅하면 AI가 끊긴다.**

1. PowerShell 창 종료.
2. 시스템 환경 변수 `OLLAMA_HOST=0.0.0.0:11434` 설정.
   - 지금처럼 `100.94.80.30`에만 묶으면, 부팅 때 Tailscale보다 Ollama가 먼저 뜨면 실패하고 Docker 컨테이너에서도 접근하기 어렵다.
3. Windows 방화벽 인바운드 규칙: TCP 11434를 **Tailscale 대역 `100.64.0.0/10`과 WSL 대역만 허용**, 나머지는 막는다. (공유기 포트 포워딩은 절대 하지 않는다.)
4. Ollama 앱을 시작 프로그램으로 실행 (설치 시 기본값). 트레이 아이콘 확인.
5. 확인:
   - 맥: `curl http://100.94.80.30:11434/api/tags`
   - 컨테이너: `docker run --rm curlimages/curl -s http://host.docker.internal:11434/api/tags`

## 4. MySQL

- 이미지 `mysql:8.4`, 데이터는 **이름 있는 볼륨**(`lotto-mysql-data`). 컨테이너를 지워도 데이터는 남는다.
- 포트는 **열지 않거나 `127.0.0.1:3306`으로만** (관리용). `0.0.0.0` 금지.
- root 비밀번호와 앱 계정(`lotto` DB 전용 권한)을 따로 만든다. 앱은 root를 쓰지 않는다.
- 스키마는 백엔드가 시작할 때 Flyway가 만든다 (`ddl-auto: validate` 유지).
- 옵션: `--innodb-buffer-pool-size=256M`, 컨테이너 `TZ=Asia/Seoul`.
- **처음 데이터:** 맥의 개발 DB는 옮기지 않는다 (테스트 번호 · 실험 전략이 섞여 AI vs 랜덤 비교가 왜곡된다). 운영 DB는 비어서 시작하고 관리자 수집 API로 일본 · 미국 · 한국 과거 회차를 받는다. 한국은 10회씩 나눠 받으므로 요청 간격을 둔다.
- **예외 — 호주:** 출처가 최근 10회만 준다. 맥 DB의 호주 `draw`가 그보다 많으면 **호주 `draw` 행만** 덤프해 운영 DB에 넣는다 (`--where`로 게임 한정, 넣은 뒤 개수 확인).

### 4-1. 백업 (필수)
| 항목 | 값 |
|---|---|
| 방법 | `docker compose exec mysql`에서 `mysqldump --single-transaction --routines lotto` → gzip (컨테이너 이름을 고정하지 않는다 — 맥 개발용 `lotto-mysql`과 겹침) |
| 주기 | 매일 04:30 (Windows 작업 스케줄러, `deploy/backup.ps1`) |
| 보관 | **Google Drive 데스크톱 앱의 동기화 폴더**(경로는 `.env.prod`의 `BACKUP_DIR`)에 저장 → 자동으로 클라우드에 올라간다. 30일 지난 파일은 스크립트가 지운다. 압축 덤프는 수 MB라 무료 15GB로 충분 |
| 복원 | `deploy/restore.ps1` — **수동 실행만.** 백업 폴더의 최신(또는 지정한) 파일을 **비어 있는** MySQL에 넣고 backend를 켠다. DB에 데이터가 있으면 멈춘다 (덮어쓰기 금지) |
| 확인 | 처음 한 번, 그리고 분기마다 **빈 DB에 복원해 본다** |

AI 추천 · 전략(`strategy`, AI `pick`)은 영구 보관 데이터라 다시 만들 수 없다. 백업이 꼭 필요한 이유다.

| 상황 | 할 일 |
|---|---|
| 정전 · 재부팅 | **없음.** 데이터는 Docker 볼륨에 남고 컨테이너가 자동으로 다시 뜬다 |
| 디스크 고장 · PC 교체 · 데이터 손상 | 새 PC에 §3 · §5 준비 → `restore.ps1` → `deploy.ps1` |

## 5. 백엔드 · 프론트엔드 컨테이너

| 항목 | backend | frontend |
|---|---|---|
| 빌드 | 멀티 스테이지: Gradle로 `bootJar` → JRE 17 이미지 | 멀티 스테이지: `next build`(`output: "standalone"`) → Node 런타임 |
| 실행 | `SPRING_PROFILES_ACTIVE=prod`, `JAVA_TOOL_OPTIONS=-Xmx768m` | **빌드 인자** `BACKEND_URL=http://backend:8080` · `NEXT_PUBLIC_SITE_URL=https://<도메인>` (Next.js가 rewrites · `NEXT_PUBLIC_*`를 빌드 때 고정하므로 실행 환경 변수로는 안 바뀐다) |
| 상태 확인 | `/actuator/health` (healthcheck) | `/` 응답 |
| 재시작 | `restart: unless-stopped` | 같음 |
| 로그 | stdout → Docker `json-file` (`max-size: 10m`, `max-file: 5`) | 같음 |

**운영 환경 변수** — U-01 규칙 그대로: 비밀값 없는 `.env.prod`는 **커밋**, 비밀값은 `.env.secret`(Git 제외)에만. `*.example` 템플릿은 만들지 않고 키 목록은 `deploy/README.md`에 적는다. compose는 두 파일을 `env_file`로 읽는다.

| 키 | 운영 값 |
|---|---|
| `DB_URL` · `DB_USERNAME` (`.env.prod`) | `jdbc:mysql://mysql:3306/lotto…` · 앱 계정 |
| `DB_PASSWORD` · `MYSQL_ROOT_PASSWORD` (`.env.secret`) | **운영용으로 새로 만든다** (개발 값 재사용 금지) |
| `BACKUP_DIR` (`.env.prod`) | Google Drive 동기화 폴더 안의 백업 경로 |
| `OLLAMA_URL` | `http://host.docker.internal:11434` |
| `AI_ENABLED` · `SCHEDULER_ENABLED` | `true` · `true` (운영에서만 켠다) |
| `SCHEDULER_ZONE` | `Asia/Seoul` |
| `CHAT_ALLOWED_ORIGINS` | `https://<도메인>` |
| `SLACK_WEBHOOK_URL` (`.env.secret`) | 개발 값 그대로 써도 됨 (운영 전용 채널 웹훅이면 더 좋음) |
| `ADMIN_TOKEN` (`.env.secret`) | **운영용으로 새로 만든다** |
| `CLOUDFLARE_TUNNEL_TOKEN` (`.env.secret`) | 미니 PC에서만 발급 · 보관 (§7) |
| `PROXY_IP` (`.env.prod`) | proxy(Caddy) 고정 IP `172.28.10.11` — 서브넷 안, 동적 범위 밖 (T-029) |
| `DEPLOY_BLOCKED_WINDOWS` (`.env.prod`) | 배포 · 복귀 거부 시간 `20:50-21:20,03:50-04:40` (T-029) |

**비밀값 전달:** 맥 → 미니 PC는 Tailscale Taildrop(`tailscale file cp .env.secret <미니PC>:`)만 쓴다. Git(저장소가 PUBLIC) · 메신저 · 메일 · Google Drive 금지. 받은 파일은 `deploy/.env.secret`에 두고 본인 계정만 읽게 권한을 줄인다. 원본은 비밀번호 관리자에 보관 (백업 폴더에 넣지 않는다).

- **맥 개발 환경은 `AI_ENABLED=false`를 기본으로 둔다.** 맥과 운영이 같은 N100 Ollama를 동시에 부르면 둘 다 느려진다. 맥에서는 AI를 시험할 때만 켠다.

## 6. 배포 흐름

```
맥 (dev 작업) → 사용자 승인 → main 병합 → GitHub(PUBLIC) push
   → 미니 PC Jenkins lotto-deploy (폴링 매일 08시대, 파이프라인 = Jenkinsfile)   ← T-029, U-18
        1. Sync: git pull (main만)
        2. Backup: backup.ps1
        3. Build · Start · Switch · Finish: 파이프라인이 docker compose로 직접 — 블루-그린
             쉬는 색(blue/green) 빌드 · 기동 · healthy (운영 그대로)
             → proxy(Caddy) 전환 → 확인 → 기존 색 정지(복귀용으로 남김)
             실패하면 새 색만 지움 = 운영 영향 없음 + Slack
        4. Slack 알림 (Jenkins post)
```

상세: [CI/CD §3](CICD.md). 이미지 태그 = 커밋 해시. 복귀는 Jenkins `ACTION=ROLLBACK`. Jenkins가 고장 났을 때의 예비는 `deploy.ps1`(같은 흐름).

- `main` 병합과 push는 **사용자 승인 후** (MASTER_PROMPT §10). 첫 배포 전에 `dev`(T-011~T-020 + 배포 Task)를 `main`에 병합한다.
- 저장소가 PUBLIC이므로 커밋 전 `.env.secret` · 덤프 파일 · 토큰이 들어가지 않았는지 확인한다.
- 미니 PC에서는 코드 수정 · 커밋을 하지 않는다. 받기만 한다.
- DB 스키마 변경은 Flyway 새 버전으로만 (되돌리기는 코드 롤백으로 안 되므로, 파괴적 변경 전에는 백업부터).

## 7. Cloudflare (외부 접속)

1. 도메인은 **Cloudflare Registrar에서 산다** (.com 약 $11.17/년, 2026-11 기준). Cloudflare 계정은 2단계 인증을 켠다.
2. Zero Trust → Networks → **Tunnels → Create (cloudflared)** → 토큰을 `deploy/.env.secret`의 `CLOUDFLARE_TUNNEL_TOKEN`에 (비밀값, §5).
3. Public Hostname (위에서부터 매칭):
   | 호스트 | 경로 | 서비스 |
   |---|---|---|
   | `<도메인>` | (전부) | `http://proxy:80` |

   **2026-12-10 변경 (T-029):** 블루-그린 뒤에는 경로를 나누지 않고 전부 proxy(Caddy)로 보낸다. `/api/*` → 운영 색 backend, 나머지 → 운영 색 frontend는 `deploy/proxy/Caddyfile`이 나눈다. 이전 경로(`/api/*` → `http://backend:8080`, 나머지 → `http://frontend:3000`)도 proxy의 네트워크 별칭으로 계속 동작하지만, **`/api/admin` 차단(403)은 `proxy:80`으로 들어와야 걸린다.**
   **`/ws`는 열지 않는다 (U-14).** proxy가 `/ws/*`에 404를 돌려준다. 채팅은 화면에서 빠져 있어 백엔드 채팅 엔드포인트를 외부에 노출하지 않는다. `/ws/*`는 나머지 규칙을 타고 프론트로 가 404. 채팅을 되살릴 때만 `/ws/*` → `http://backend:8080`을 `/api/*` 바로 아래에 추가한다(Tunnel은 WebSocket을 그대로 지원).
   운영 도메인은 `www.everylottoai.com` (2026-12-08 연결).
4. 보안 규칙 (무료 플랜 범위):
   - **WAF 사용자 규칙:** 경로가 `/api/admin`으로 시작하면 **차단**. (proxy `:80`도 403으로 막는다 — T-029. WAF는 앞단 이중 차단) 관리자 API는 미니 PC 안(`localhost`) 또는 Tailscale 원격 접속으로만 쓴다 (백엔드 `ADMIN_TOKEN` 검사는 그대로 유지).
   - **Rate limiting 규칙 1개:** 번호 생성 API에 IP당 10초 30회 등.
   - SSL/TLS 모드 **Full**, Always Use HTTPS, Bot Fight Mode 켬.
5. 확인: 휴대폰 **LTE(와이파이 끔)**로 접속 → 메인 · 번호 생성 · 채팅 · `/api/admin/...` 차단(403).

## 8. 운영 점검

| 무엇 | 어떻게 |
|---|---|
| 수집 실패 · 지연 · AI 연속 실패 | 이미 있는 Slack 알림 |
| 사이트 다운 | 무료 외부 감시(UptimeRobot 등)로 `https://<도메인>/` 5분마다 → 알림 (선택) |
| 디스크 | 월 1회 `docker system df`, 오래된 이미지 정리 (`docker image prune`, 직전 태그는 남김) |
| 백업 | §4-1, 분기마다 복원 시험 |
| 업데이트 | Docker Desktop · Ollama · Windows는 한 번에 하나씩, 배치 없는 낮 시간에 |

## 9. 코드에서 먼저 바꿔야 할 것 (배포 Task 범위)

현재 코드 기준으로 운영 전에 필요한 변경이다. 변경 관리 절차(U-xx)로 진행한다.

| # | 무엇 | 현재 | 바꿀 것 |
|---|---|---|---|
| 1 | **채팅 실제 IP** | `ChatHandler.remoteIp()`가 직접 연결 주소만 씀 (`shortcut:` 주석 있음) | Tunnel 뒤에서는 모든 방문자가 cloudflared IP 하나로 보여 **제한 · 차단이 전체에 걸린다.** 신뢰 프록시(설정값, Docker 내부망)에서 온 연결만 `CF-Connecting-IP`를 쓰고, 나머지는 무시 |
| 2 | **채팅 WebSocket 주소** | `NEXT_PUBLIC_CHAT_WS_URL` 기본값 `ws://localhost:8080/ws/chat` (빌드 시 고정됨) | 값이 없으면 브라우저의 현재 주소로 만든다 (`https`면 `wss://<현재 호스트>/ws/chat`). 이미지 하나로 어느 도메인에서도 동작 |
| 3 | Next.js 독립 실행 빌드 | 없음 | `next.config.ts`에 `output: "standalone"` |
| 4 | Dockerfile 2개 | 없음 | `lotto-service-backend/Dockerfile`, `lotto-service-frontend/Dockerfile` (멀티 스테이지, root가 아닌 사용자로 실행) |
| 5 | 운영 compose · 스크립트 | 없음 | `deploy/compose.prod.yml`, `deploy/.env.prod`(비밀값 없음, 커밋), `deploy/deploy.ps1`, `deploy/backup.ps1`, `deploy/restore.ps1`, `deploy/README.md`(한국어 절차 · 필요한 키 목록). `*.example` 금지(U-01) |
| 6 | 운영 프로필 | `application-prod.yml`이 작업 폴더의 `.env.prod` · `.env.secret` 파일을 읽음 | 컨테이너에서는 compose `env_file`로 넣으므로 그대로 둬도 동작 — 실제로 확인만 |

## 10. 작업 순서 (체크리스트)

1. [x] §9 코드 변경 (T-021). 맥에서는 이미지 빌드까지만 확인 — 실행 확인은 2026-12-08 미니 PC에서 완료
2. [ ] 미니 PC 기본 설정 §3, Ollama 상시 실행 §3-1
3. [x] `dev` → `main` 병합 · push (사용자 승인, 2026-12-07 `2c8ef9e`) → 미니 PC에서 clone (`main`)
4. [x] `deploy/.env.secret` 준비 (Taildrop으로 받은 파일에 운영용 `DB_PASSWORD` · `MYSQL_ROOT_PASSWORD` · `ADMIN_TOKEN`을 새로 채움) → `docker compose up -d mysql` → `backup.ps1` 작업 스케줄러 등록 → Google Drive에 올라갔는지 확인 → `restore.ps1`로 복원 시험
5. [x] backend · frontend 올리기 → 미니 PC에서 `http://localhost:3000` 확인 → 관리자 수집으로 과거 회차 적재
6. [ ] Cloudflare Tunnel · WAF §7 — Tunnel(`/api` · 나머지) 연결 · 외부 접속 확인 완료(2026-12-08). **WAF(`/api/admin` 차단) · Rate limiting · Always Use HTTPS는 미설정** → LTE로 외부 확인
7. [ ] 재부팅 시험: 미니 PC를 껐다 켜서 **손대지 않고** 모든 것이 다시 뜨는지 (Ollama · Docker · 사이트 · 채팅)
8. [ ] 다음 회차 배치(21:00)가 실제로 돌고 AI 추천이 저장되는지 확인
