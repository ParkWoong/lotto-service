# 로또 서비스 운영 배포

구성과 운영 정책은 [배포 가이드](../docs/DEPLOY.md) §3–§7을 따른다. Docker Desktop과 Compose v2, Git, PowerShell 7을 준비한다.

## 준비

- 승인된 운영 코드를 미니 PC의 `main` 브랜치에 받는다. `.env.prod`의 `NEXT_PUBLIC_SITE_URL`과 `CHAT_ALLOWED_ORIGINS`에 운영 HTTPS 주소를, `BACKUP_DIR`에 Google Drive 동기화 폴더 안의 백업 폴더를 지정한다. 예를 들어 `BACKUP_DIR='G:/My Drive/Lotto Backups'`처럼 공백이 있는 경로는 작은따옴표로 감쌀 수 있다. 상대 경로는 `deploy/` 기준이다.
- 내부망 주소가 다른 Docker 네트워크와 겹치면 `LOTTO_SUBNET`, `LOTTO_IP_RANGE`, `CLOUDFLARED_IP`를 함께 조정한다. cloudflared 고정 IP는 서브넷 안에서 동적 할당 범위 밖에 둔다. Compose는 이 IP 하나만 `CHAT_TRUSTED_PROXIES`에 등록한다. 접속자 IP 헤더의 기본 이름은 `CF-Connecting-IP`이며, 필요한 경우 `.env.prod`의 `CHAT_CLIENT_IP_HEADER`로 지정한다.
- `deploy/.env.secret`은 본인 계정만 읽도록 설정한다. 아래 키를 한 줄에 하나씩 `KEY=값` 형식으로 작성한다. Compose 변수 확장을 피해야 하는 값은 작은따옴표로 감싼다. 백업은 DB 데이터만 보관하며 이 파일은 별도로 관리한다.

| 키 | 용도 |
|---|---|
| `DB_PASSWORD` | 운영 MySQL 앱 계정 비밀번호 |
| `MYSQL_ROOT_PASSWORD` | 앱 계정과 별개인 MySQL root 비밀번호 |
| `ADMIN_TOKEN` | 관리자 API 토큰 |
| `SLACK_WEBHOOK_URL` | 배치·배포 실패 알림 웹훅 |
| `CLOUDFLARE_TUNNEL_TOKEN` | 미니 PC에서 사용할 Tunnel 토큰 |

## 첫 배포와 업데이트

> 자동 배포(main 병합 → Jenkins → `backup.ps1` → `deploy.ps1`)는 [CI/CD](../docs/CICD.md)를 따른다.

저장소 루트에서 `pwsh -File ./deploy/deploy.ps1`을 실행한다. 스크립트는 `main`을 fast-forward로 갱신하고 커밋 해시로 앱 이미지 두 개를 빌드한다. 네 서비스의 상태가 모두 `healthy`이면 해시를 `deploy/.last-tag`에 저장하고, 앱 이미지는 이번 · 직전 태그만 남기고 지우며 7일 지난 빌드 캐시를 정리한다. 컨테이너 갱신 후 실패하면 직전 정상 해시의 이미지로 복귀를 시도하고 Slack에 알린다. 첫 배포나 같은 커밋을 다시 빌드한 경우 복귀할 별도 태그가 없다. 이미지 복귀 후에도 Flyway가 적용한 스키마 변경은 남는다.

Cloudflare Tunnel에서 `/api/*` 경로만 `http://backend:8080`으로, 나머지를 `http://frontend:3000`으로 연결한다. `/ws/`는 열지 않는다(채팅 비활성, U-14). 관리자 API 차단과 외부 접속 확인은 배포 가이드 §7을 따른다. 운영 도메인과 프론트의 백엔드 주소가 바뀌면 프론트 이미지를 다시 빌드한다.

## 백업 등록

Windows 작업 스케줄러에서 매일 **04:30**에 실행할 작업을 만든다.

- 프로그램은 `pwsh.exe`를 선택한다.
- 인수는 `-NoProfile -File "<저장소 절대 경로>/deploy/backup.ps1"`로 지정한다.
- Docker Desktop과 Google Drive에 접근할 수 있는 계정으로 실행한다. 처음에는 작업을 수동으로 실행해 `BACKUP_DIR`의 `lotto-yyyyMMdd-HHmm.sql.gz`가 동기화되는지 확인한다.

수동 실행은 `pwsh -File ./deploy/backup.ps1`이다. 성공적으로 복사한 뒤 해당 이름 형식의 백업 중 30일이 지난 파일을 정리한다.

## 복원

1. 서비스에 연결된 기존 볼륨을 보존한다. 빈 볼륨이 연결된 대상 Compose 프로젝트에서 `deploy/`로 이동하고 `docker compose --env-file .env.prod --env-file .env.secret -f compose.prod.yml up -d --wait mysql`을 실행한다. Flyway가 기본 행을 추가하기 전에 복원할 수 있도록 backend 시작은 복원 스크립트에 맡긴다. 대상에 backend 컨테이너가 없다면 사용할 `IMAGE_TAG`의 백엔드 이미지를 미리 빌드하거나 준비한다.
2. `pwsh -File ./restore.ps1 -BackupFile '<백업 파일 경로>'`를 실행한다. `-BackupFile`을 생략하면 `BACKUP_DIR`의 최신 백업을 사용한다. 스크립트는 복원 전 backend를 정지하고 테이블마다 실제 행 수를 조회한다. 데이터가 하나라도 있으면 복원을 거부하고 이전에 실행 중이던 backend를 다시 시작한다.
3. 복원이 끝나면 backend가 `healthy`인지 확인하고 백업 원본과 주요 테이블의 행 수를 비교한다. SQL 가져오기가 중간에 실패하면 backend를 정지 상태로 두므로 새 빈 볼륨을 준비해 다시 복원한다. 첫 배포와 이후 분기별 복원 시험은 운영 데이터와 분리한 볼륨에서 진행한다.

## 맥에서 확인

`deploy/`에서 테스트 전용 Compose 프로젝트와 운영과 별개의 비밀번호를 사용한다. 로컬 포트 3000과 8080을 비운 다음 PowerShell에서 아래 명령을 실행한다.

```powershell
$env:COMPOSE_PROJECT_NAME = 'lotto-t021-check'
$env:AI_ENABLED = 'false'
$env:SCHEDULER_ENABLED = 'false'
$compose = @('compose', '--env-file', '.env.prod', '--env-file', '.env.secret', '-f', 'compose.prod.yml')

docker @compose build backend frontend
docker @compose up -d --wait mysql backend frontend
docker @compose ps
```

`http://localhost:3000`에서 번호 생성과 채팅을 확인한다. 백업을 만든 뒤 같은 DB에 복원을 요청해 거부를 확인한다. 원본 프로젝트는 `docker @compose down`으로 내리고, 다른 테스트 프로젝트 이름으로 빈 볼륨에 복원해 행 수를 비교한다. 검증을 마치면 테스트 스택을 내린다.
