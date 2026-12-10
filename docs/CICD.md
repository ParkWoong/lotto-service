# CI/CD — main 병합 → Jenkins 파이프라인 → 미니 PC 블루-그린 배포

> 결정 (2026-12-08, U-17): **main에 병합되면** 미니 PC의 Jenkins가 폴링으로 감지 → 운영 배포. 테스트 단계는 두지 않는다.
> 변경 (2026-12-10, U-18 · T-029): **배포는 Jenkins 파이프라인(저장소 `Jenkinsfile`)이 docker compose로 직접 한다** — 빌드 · 컨테이너 생성 · proxy 전환 · 복귀까지. 블루-그린(무중단) + Caddy proxy. `deploy/deploy.ps1`은 Jenkins가 고장 났을 때 쓰는 예비 수단(같은 흐름)이고 Jenkins는 부르지 않는다.
> 미니 PC에서 작업하는 Claude는 이 문서와 `deploy/README.md` · `docs/DEPLOY.md`를 함께 읽는다.
> **Jenkins 설치 · 폴링 등록 · 운영 매뉴얼은 [JENKINS.md](JENKINS.md)** (T-028). 이 PC는 8080을 proxy(이전에는 backend)가 쓰므로 Jenkins는 **8090**.

## 1. 전체 흐름

```
GitHub main 병합
  └─ 폴링(매일 08시대) ─▶ Jenkins lotto-deploy (파이프라인 = main의 Jenkinsfile)
        Sync    git pull (운영 폴더 C:\lotto-service) — compose · Caddyfile이 이번 커밋 기준
        Plan    배포 금지 시간 · 진행 중 작업 확인, 운영 색 → 새 색 · 커밋 결정
        Backup  backup.ps1 (DB 덤프, 실패하면 아래 단계 안 함)
        Build   docker compose build backend-<새 색> frontend-<새 색>          ← 운영 그대로
        Start   docker compose up --wait backend-<새 색> → frontend-<새 색>    ← 운영 그대로
        Switch  active.caddy 쓰기 → caddy reload → proxy 경유 확인
        Finish  .active-color · .last-tag 기록 → 기존 색 정지(복귀용) → 이미지 정리
        post    실패 · 중단이면 proxy 되돌림 + 새 색 로그 출력 후 삭제 → Slack 알림
```

```
               Cloudflare Tunnel
                      │
                 cloudflared
                      │  http://proxy:80
                ┌─────▼─────┐   /api/admin → 403, /ws → 404
                │   proxy   │   /api/*    → backend-<운영 색>:8080
                │  (Caddy)  │   나머지     → frontend-<운영 색>:3000
                └──┬─────┬──┘   127.0.0.1:8080 · 3000 (미니 PC 안)
         운영 색   │     │  대기 색 (멈춰 둠 → 복귀용)
   backend-blue ◀──┘     └──▶ backend-green
   frontend-blue              frontend-green
                      │
                    mysql (하나를 같이 쓴다)
```

## 2. `Jenkinsfile` 단계

| 단계 | `ACTION` | 하는 일 |
|---|---|---|
| Sync | DEPLOY · ROLLBACK | 운영 폴더가 `main`인지 확인 → `git pull --ff-only origin main` |
| Plan | DEPLOY · ROLLBACK | `DEPLOY_BLOCKED_WINDOWS` 안이면 멈춤. `.operation.lock`이 잡혀 있으면(백업 · 복원 중) 멈춤. `.active-color`로 운영 색, 새 색 = 다른 색(첫 전환은 blue). DEPLOY는 커밋 해시, ROLLBACK은 멈춰 둔 색의 이미지 태그 |
| Backup | DEPLOY | `backup.ps1` → `BACKUP_DIR`. Flyway가 스키마를 바꾸기 전 되돌릴 지점 |
| Build | DEPLOY | `IMAGE_TAG_<색>=<커밋>`으로 새 색 이미지 빌드 |
| Start | DEPLOY · ROLLBACK | `up -d --no-deps --wait --wait-timeout 180` 백엔드 → 프론트. DEPLOY는 `--force-recreate`(새로 만든다), ROLLBACK은 멈춰 둔 컨테이너를 같은 태그로 다시 켠다 |
| Switch | DEPLOY · ROLLBACK | `deploy/proxy/active.caddy`를 새 색으로 → `caddy reload` → proxy를 거쳐 `:8080/actuator/health` · `:3000/` · `:80/` 확인(각 5번) |
| Finish | DEPLOY · ROLLBACK | `.active-color` · `.last-tag` 기록 → 기존 색 `stop`(지우지 않음) → (DEPLOY) 이미지 정리 |
| post | 전부 | 성공 못 한 채 새 색까지 띄웠으면: proxy를 기존 색으로 되돌림 → 새 색 마지막 로그 80줄 출력 → 새 색 삭제(ROLLBACK은 다시 정지). 그다음 Slack |

- `ACTION` 기본값은 `DEPLOY` → 폴링 빌드는 배포. `DETECT_ONLY`는 main 커밋만 기록(폴링 기준점).
- 실패한 새 색을 대기 색으로 남기지 않는 이유: ROLLBACK이 고장 난 버전으로 되돌리게 된다. 대신 대기 색이 없어지므로 다음 성공 배포 전까지 ROLLBACK은 할 수 없다.
- Jenkins 작업 정의는 "Pipeline script from SCM"(main · `Jenkinsfile`) → 파이프라인 변경도 git 기록이 남는다. 설정은 [JENKINS.md §5](JENKINS.md).
- 비밀값은 Jenkins 자격 증명에 넣지 않는다. Slack 웹훅도 `deploy/.env.secret`에서 pwsh가 읽는다.
- **실행 잠금:** `backup.ps1` · `restore.ps1` · `deploy.ps1`은 `.operation.lock`을 잡는다. 파이프라인은 여러 단계에 걸쳐 한 프로세스로 잠금을 쥘 수 없어서, Plan에서 비어 있는지만 확인하고 04:30 백업 시간을 금지 시간(`03:50-04:40`)에 넣었다. 복원은 사람이 하는 작업이라 Jenkins 배포와 동시에 하지 않는다.

## 3. 블루-그린 규칙

운영 색은 `deploy/.active-color`(`blue` · `green`), 운영 커밋은 `deploy/.last-tag`, proxy 연결 대상은 `deploy/proxy/active.caddy` — 셋 다 파이프라인(또는 `deploy.ps1`)이 만들고 git에는 올리지 않는다.

- **Start까지 실패 = 서비스 영향 없음.** 운영 색은 그대로, post가 새 색을 지운다.
- **Switch 확인 실패 = 곧바로 기존 색으로.** post가 proxy를 되돌리고 새 색을 지운다.
- **복귀(`ACTION=ROLLBACK`):** 멈춰 둔 색을 켜고 proxy를 되돌린다. 빌드 없음, 약 1분, 무중단. 한 단계 전까지만 (대기 색은 하나).
- `timeout(90분)`으로 중단돼도 post가 같은 정리를 한다.

**미니 PC 시험 (2026-12-10, 별도 프로젝트 `lotto-bgtest`, 0.5초마다 프론트 · 백엔드 요청):**

| 상황 | Jenkins 파이프라인 (실제 Jenkins 빌드) | `deploy.ps1` (예비) |
|---|---|---|
| 이전 구성 → 첫 블루-그린 | 성공, **약 3초 끊김** (한 번뿐, §5) | 약 1.5초 |
| blue → green 배포 | 성공, 요청 271회 실패 0 | 83회 실패 0 |
| green → blue 복귀 | 성공, 192회 실패 0, blue는 같은 태그로 다시 켜짐 | 71회 실패 0 |
| 새 색 프론트 healthy 실패 | FAILURE, 새 색 로그 출력 후 삭제, 운영 색 그대로 · 355회 실패 0, Slack 전송 | 353회 실패 0 |
| `:80/api/admin/...` · `/ws/...` · `/api/games` | — | 403 · 404 · 200 |
| `backup.ps1` · `restore.ps1`(데이터 있는 DB) | Backup 단계 통과 | 백업 완료 · 복원 거부 후 운영 색 백엔드 재시작 |

- 시험 중 발견: Caddy는 `handle`을 `respond`보다 먼저 실행 → `route`로 순서 고정(`/api/admin` 차단). 빌드 진행 중 `builds\N\build.xml`을 다른 프로세스가 열고 있으면 Jenkins가 저장하지 못해 빌드가 실패한다(Windows 파일 잠금) — 빌드를 지켜볼 때는 화면이나 `log` 파일만 본다.

**같이 떠 있는 몇 분 동안 주의할 점 (Java 쪽 대응은 개발 서버에서 먼저, Q-06):**
- 두 색 모두 `SCHEDULER_ENABLED=true` → 배포 중 21:00 · 04:00이 겹치면 배치가 두 번 돈다. 그래서 그 시간대는 배포 금지. 수동 배치(`POST /api/admin/batch`, 약 15분) 중에도 배포하지 않는다.
- DB는 하나. 새 색의 Flyway가 바꾼 스키마로 기존 색도 몇 분 돌아야 하고, 복귀해도 스키마는 되돌아가지 않는다 → **칸 추가는 괜찮고, 칸 삭제 · 이름 변경은 두 번에 나눠 배포**한다(추가 → 다음 배포에서 삭제).

## 4. 버전 관리 = 이미지 태그

- 버전은 **이미지 태그 = git 커밋 해시** 하나로 관리한다 (손으로 올리는 버전 번호는 두지 않는다). 운영 커밋은 `deploy/.last-tag`.
- 서버가 한 대라 레지스트리는 쓰지 않는다. 이미지는 미니 PC 로컬에만 있다.
- **정리 (Finish, DEPLOY 성공 후):** `lotto-backend` · `lotto-frontend` 중 **이번 태그 · 대기 색 태그 · 컨테이너가 쓰는 태그**만 남기고 삭제. `docker builder prune --filter until=168h`(7일 지난 빌드 캐시). 정리 실패는 경고만.

## 5. 처음 한 번 — 이전 구성에서 블루-그린으로

지금 운영(`d2408cb`)은 서비스 이름 `backend` · `frontend`의 이전 구성이다. 이 변경이 main에 병합된 뒤 첫 배포가 자동으로 옮긴다.

1. 새 색(blue)을 띄워 healthy 확인 (이전 구성은 계속 서비스).
2. 이전 `backend` · `frontend` 컨테이너 삭제 → proxy healthy · cloudflared 시작 (**약 3초 끊김**).
3. proxy는 네트워크 별칭 `backend` · `frontend`도 가진다 → **Cloudflare 경로를 바꾸기 전에도** 기존 Tunnel 경로(`backend:8080` · `frontend:3000`)가 그대로 동작한다. `backend` 별칭은 프론트 이미지의 Next.js rewrites(빌드 때 `http://backend:8080` 고정)도 쓰므로 계속 둔다.
4. 그다음 사용자가 Cloudflare Tunnel 경로를 **`http://proxy:80` 하나**로 바꾼다 (DEPLOY §7). 그래야 `/api/admin` 차단(403)이 proxy에서 걸린다.

**순서 (main 병합 때):**
1. Jenkins `lotto-deploy`를 "Pipeline script from SCM"으로 바꾼다 (JENKINS §5). 지금 작업 설정(화면 스크립트)은 예전 `deploy.ps1`을 부르므로 **새 compose로 빌드하려다 실패**한다(운영은 그대로지만 배포 안 됨, 같은 커밋이라 다음 폴링도 다시 안 함).
2. main 병합 · push.
3. 08시 폴링을 기다리지 말고 `ACTION=DEPLOY`로 수동 빌드 (금지 시간 제외) → Slack · `docker compose -p lotto-prod ps --all` 확인.
4. Cloudflare 경로 변경 → LTE로 외부 확인 · `/api/admin` 403.

## 6. Jenkins 설정 체크리스트 (미니 PC)

- [x] Jenkins 서비스를 **Docker Desktop을 쓰는 Windows 사용자 계정**(`Park Woong`)으로 실행 (JENKINS §2).
- [x] PowerShell 7 ZIP판 전체 경로 사용 (Backup 단계 · Slack 알림).
- [x] 트리거: **SCM 폴링** 매일 08시대. Jenkins를 외부에 열지 않는다 — 웹훅 · Tunnel 경로 추가 금지.
- [ ] 작업 정의를 "Pipeline script from SCM"(main · `Jenkinsfile`)으로 전환 — main 병합 때 (§5).
- [x] Slack 알림 — `post` 단계 (2026-12-10 화면 스크립트에 먼저 적용, `Jenkinsfile`에서 실제 전송 확인).
- [x] 수동 빌드 금지 시간 — 파이프라인 Plan 단계가 막는다(`DEPLOY_BLOCKED_WINDOWS`).

## 7. 폴링

- **하루 한 번 08:00대**에 main 최신 커밋 해시만 확인(`git ls-remote`), **직전 빌드가 받은 커밋과 다를 때만** 빌드. 미니 PC에 들어오는 포트가 필요 없다.
- 직전 빌드가 실패해도 그 빌드가 받은 커밋이 기준이다 → **실패한 배포는 자동으로 다시 시도하지 않는다.** 원인을 고친 뒤 수동 빌드하거나 새 커밋을 병합한다.
- `Jenkinsfile`의 `pollSCM` 일정은 cron(`분 시 일 월 요일`, `H(0-15)` = 0~15분 중 하나로 고정, `TZ=Asia/Seoul`).
- self-hosted runner(즉시 반영)는 public 저장소라 남의 코드가 미니 PC에서 실행될 위험이 있어 쓰지 않는다. 같은 이유로 **main에 병합할 수 있는 사람 = 미니 PC에서 실행될 파이프라인을 정하는 사람**이다.

## 8. 아직 확인하지 않은 것

- 운영(`lotto-prod`)에서의 첫 블루-그린 전환 (§5) — 시험은 별도 프로젝트에서만.
- `lotto-deploy`를 SCM(`Jenkinsfile`)으로 읽는 실제 빌드. 시험은 같은 내용을 화면 스크립트(경로 · 프로젝트만 테스트용으로 바꿈)로 돌렸다 — Sandbox 승인 요구는 없었다.
- Cloudflare 경로 `http://proxy:80` 전환 후 외부 확인.
