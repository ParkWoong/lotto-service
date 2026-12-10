# 로또 서비스 운영 배포

구성과 운영 정책은 [배포 가이드](../docs/DEPLOY.md) §3–§7을 따른다. Docker Desktop과 Compose v2, Git, PowerShell 7을 준비한다.

## 준비

- 승인된 운영 코드를 미니 PC의 `main` 브랜치에 받는다. `.env.prod`의 `NEXT_PUBLIC_SITE_URL`과 `CHAT_ALLOWED_ORIGINS`에 운영 HTTPS 주소를, `BACKUP_DIR`에 Google Drive 동기화 폴더 안의 백업 폴더를 지정한다. 예를 들어 `BACKUP_DIR='G:/My Drive/Lotto Backups'`처럼 공백이 있는 경로는 작은따옴표로 감쌀 수 있다. 상대 경로는 `deploy/` 기준이다.
- 내부망 주소가 다른 Docker 네트워크와 겹치면 `LOTTO_SUBNET`, `LOTTO_IP_RANGE`, `CLOUDFLARED_IP`, `PROXY_IP`를 함께 조정한다. cloudflared · proxy 고정 IP(`CLOUDFLARED_IP` · `PROXY_IP`)는 서브넷 안에서 동적 할당 범위 밖에 둔다. Compose는 이 두 IP만 `CHAT_TRUSTED_PROXIES`에 등록한다. 접속자 IP 헤더의 기본 이름은 `CF-Connecting-IP`이며, 필요한 경우 `.env.prod`의 `CHAT_CLIENT_IP_HEADER`로 지정한다.
- `deploy/.env.secret`은 본인 계정만 읽도록 설정한다. 아래 키를 한 줄에 하나씩 `KEY=값` 형식으로 작성한다. Compose 변수 확장을 피해야 하는 값은 작은따옴표로 감싼다. 백업은 DB 데이터만 보관하며 이 파일은 별도로 관리한다.

| 키 | 용도 |
|---|---|
| `DB_PASSWORD` | 운영 MySQL 앱 계정 비밀번호 |
| `MYSQL_ROOT_PASSWORD` | 앱 계정과 별개인 MySQL root 비밀번호 |
| `ADMIN_TOKEN` | 관리자 API 토큰 |
| `SLACK_WEBHOOK_URL` | 배치·배포 실패 알림 웹훅 |
| `CLOUDFLARE_TUNNEL_TOKEN` | 미니 PC에서 사용할 Tunnel 토큰 |

## 첫 배포와 업데이트 — 블루-그린 (T-029, U-18)

> 배포는 Jenkins `lotto-deploy`(저장소 `Jenkinsfile`) 파이프라인이 docker compose로 직접 한다: main 병합 → 폴링 → Sync · Plan · Backup(`backup.ps1`) · Build · Start · Switch · Finish → Slack. 아래 `deploy.ps1`은 Jenkins가 고장 났을 때의 예비(같은 흐름). 흐름 · 결정은 [CI/CD](../docs/CICD.md), Jenkins 화면 · 실패 대응은 [JENKINS](../docs/JENKINS.md) §5 · §7.

`backend` · `frontend`는 **blue · green 두 벌**이고, 앞단 `proxy`(Caddy)가 운영 색으로 연결한다. 평소에는 한 색만 돌고 다른 색은 복귀용으로 멈춰 둔다.

| 파일 (git 제외, 스크립트가 만든다) | 내용 |
|---|---|
| `.active-color` | 운영 색 `blue` · `green` |
| `.last-tag` | 운영 커밋 해시 = 이미지 태그 |
| `proxy/active.caddy` | proxy가 연결할 색 (`proxy/Caddyfile`이 읽는다) |

Jenkins 없이 직접 실행할 때(예비): 저장소 루트에서

- 배포 `pwsh -File ./deploy/deploy.ps1` — `main`을 fast-forward로 갱신 → 쉬는 색 이미지 빌드 · 기동 → backend · frontend `healthy` → proxy 전환(`caddy reload`) → proxy를 거쳐 확인 → `.active-color` · `.last-tag` 기록 → 기존 색 정지 → 이미지 정리(운영 · 대기 색 태그와 컨테이너가 쓰는 태그만 남김, 7일 지난 빌드 캐시 삭제). **전환 전 실패는 새 색만 지우고 운영은 그대로**, Slack에 알린다.
- 복귀 `pwsh -File ./deploy/deploy.ps1 -Rollback` — 멈춰 둔 색을 그대로 켜고 proxy를 되돌린다. 빌드 없음, 약 1분, 무중단.
- 둘 다 `DEPLOY_BLOCKED_WINDOWS`(`.env.prod`, 기본 `20:50-21:20,03:50-04:40`) 안이면 거부한다 — 두 색이 겹치는 동안 정기 배치가 두 번 돌지 않게.
- 복귀해도 Flyway가 바꾼 스키마는 남는다 → 칸 삭제 · 이름 변경은 두 번에 나눠 배포한다 (CICD §3).
- 색 서비스는 항상 이름을 지정해 다룬다. 두 색 profile을 켠 채 서비스 이름 없이 `up -d`를 하면 두 색이 모두 뜬다. profile 없이 `docker compose up -d`만 하면 `mysql` · `proxy` · `cloudflared`만 뜬다.

Cloudflare Tunnel은 경로 하나 `http://proxy:80`으로 연결한다 (`/api/*` · 나머지는 `proxy/Caddyfile`이 나눈다). proxy는 `/api/admin`을 403, `/ws`를 404로 막는다(채팅 비활성, U-14). proxy는 네트워크 별칭 `backend` · `frontend`도 가지므로 이전 경로(`http://backend:8080` · `http://frontend:3000`)도 동작한다 — 프론트 이미지의 Next.js rewrites가 `http://backend:8080`으로 고정돼 있어 `backend` 별칭은 지우지 않는다. 미니 PC 안의 `127.0.0.1:8080` · `3000`도 proxy가 운영 색으로 연결한다. 외부 접속 확인은 배포 가이드 §7. 운영 도메인과 프론트의 백엔드 주소가 바뀌면 프론트 이미지를 다시 빌드한다.
## 백업 등록

Windows 작업 스케줄러에서 매일 **04:30**에 실행할 작업을 만든다.

- 프로그램은 `pwsh.exe`를 선택한다.
- 인수는 `-NoProfile -File "<저장소 절대 경로>/deploy/backup.ps1"`로 지정한다.
- Docker Desktop과 Google Drive에 접근할 수 있는 계정으로 실행한다. 처음에는 작업을 수동으로 실행해 `BACKUP_DIR`의 `lotto-yyyyMMdd-HHmm.sql.gz`가 동기화되는지 확인한다.

수동 실행은 `pwsh -File ./deploy/backup.ps1`이다. 성공적으로 복사한 뒤 해당 이름 형식의 백업 중 30일이 지난 파일을 정리한다.

## 복원

1. 서비스에 연결된 기존 볼륨을 보존한다. 빈 볼륨이 연결된 대상 Compose 프로젝트에서 `deploy/`로 이동하고 `docker compose --env-file .env.prod --env-file .env.secret -f compose.prod.yml up -d --wait mysql`을 실행한다. Flyway가 기본 행을 추가하기 전에 복원할 수 있도록 backend 시작은 복원 스크립트에 맡긴다. 복원 스크립트는 운영 색 backend(`.active-color`, 없으면 `backend-blue`)를 다룬다. 대상에 그 컨테이너가 없으면 `.last-tag` 커밋의 백엔드 이미지로 만들므로 그 이미지를 미리 빌드하거나 준비한다.
2. `pwsh -File ./restore.ps1 -BackupFile '<백업 파일 경로>'`를 실행한다. `-BackupFile`을 생략하면 `BACKUP_DIR`의 최신 백업을 사용한다. 스크립트는 복원 전 운영 색 backend를 정지하고(**복원하는 동안은 서비스가 끊긴다**) 테이블마다 실제 행 수를 조회한다. 데이터가 하나라도 있으면 복원을 거부하고 이전에 실행 중이던 backend를 다시 시작한다.
3. 복원이 끝나면 backend가 `healthy`인지 확인하고 백업 원본과 주요 테이블의 행 수를 비교한다. SQL 가져오기가 중간에 실패하면 backend를 정지 상태로 두므로 새 빈 볼륨을 준비해 다시 복원한다. 첫 배포와 이후 분기별 복원 시험은 운영 데이터와 분리한 볼륨에서 진행한다.

## 시험 (운영과 분리)

테스트 전용 Compose 프로젝트 · 네트워크 · 포트 · 비밀번호를 쓴다. **테스트용 `.env.secret`에는 `CLOUDFLARE_TUNNEL_TOKEN` · `SLACK_WEBHOOK_URL`을 넣지 않는다** (운영 Tunnel에 테스트 스택이 붙는다). 셸 환경 변수가 `.env.prod`보다 우선한다.

```powershell
$env:COMPOSE_PROJECT_NAME = 'lotto-bgtest'
$env:LOTTO_SUBNET = '172.28.20.0/24'; $env:LOTTO_IP_RANGE = '172.28.20.128/25'
$env:CLOUDFLARED_IP = '172.28.20.10'; $env:PROXY_IP = '172.28.20.11'
$env:LOCAL_BACKEND_PORT = '18080'; $env:LOCAL_FRONTEND_PORT = '13000'   # 운영 8080 · 3000과 겹치지 않게
$env:AI_ENABLED = 'false'; $env:SCHEDULER_ENABLED = 'false'
pwsh -File ./deploy/deploy.ps1            # main 브랜치 사본(clone)에서
pwsh -File ./deploy/deploy.ps1 -Rollback
```

`http://127.0.0.1:13000`(프론트) · `http://127.0.0.1:18080/actuator/health`(백엔드)를 0.5초마다 요청하며 배포 · 복귀가 끊기지 않는지 본다. 백업을 만든 뒤 같은 DB에 복원을 요청해 거부를 확인한다. 마치면 `docker compose ... --profile blue --profile green down -v`로 내리고 테스트 태그 이미지를 지운다. 2026-12-10 결과는 CICD §3.