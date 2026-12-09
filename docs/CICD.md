# CI/CD — main 병합 → Jenkins → 미니 PC 배포

> 결정 (2026-12-08, U-17): **main에 병합되면** 미니 PC의 Jenkins가 폴링으로 감지 → 운영 배포. 테스트 단계는 두지 않는다.
> 미니 PC에서 작업하는 Claude는 이 문서와 `deploy/README.md` · `docs/DEPLOY.md`를 함께 읽는다.
> **Jenkins 설치 · 폴링 등록 · 운영 매뉴얼과 최종 Pipeline 스크립트는 [JENKINS.md](JENKINS.md)** (T-028). 이 PC는 8080을 backend가 쓰므로 Jenkins는 **8090**.

## 1. 전체 흐름

```
GitHub main 병합
  └─ 폴링(매일 08시대) ─▶ Jenkins (미니 PC)
              ├─ 1) pwsh deploy/backup.ps1   DB 백업 (Google Drive 동기화 폴더)
              └─ 2) pwsh deploy/deploy.ps1   pull → 이미지 빌드 → 컨테이너 교체 → health → 태그 기록 → 오래된 이미지 정리
                                             실패 시 직전 태그로 복귀 + Slack 알림
```

## 2. Jenkins가 하는 일 — 스크립트 두 개 호출뿐

| 순서 | 명령 | 하는 일 |
|---|---|---|
| 1 | `pwsh -NoProfile -File C:\lotto-service\deploy\backup.ps1` | `mysqldump` → gzip → `BACKUP_DIR`. Flyway가 스키마를 바꾸기 전에 되돌릴 지점을 만든다 |
| 2 | `pwsh -NoProfile -File C:\lotto-service\deploy\deploy.ps1` | 아래 §3 |

- **1이 실패하면 2를 실행하지 않는다** (백업 없이 배포 금지).
- **배포에 쓰는 git pull은 Jenkins가 아니라 `deploy.ps1`이 한다.** 운영 저장소 폴더(`C:\lotto-service`)에서 `git pull --ff-only origin main`. Jenkins 작업 공간에 받는 체크아웃은 **변경 감지(폴링)용**일 뿐 배포에 쓰지 않는다.
  - 이유: `deploy/.env.secret` · `deploy/.last-tag` · `.env.prod`가 운영 저장소 폴더에만 있다. Jenkins 작업 공간(`workspace/…`)에 따로 받은 소스로는 배포할 수 없다.
- **실행되는 스크립트는 미니 PC 로컬 파일**이다 (`C:\lotto-service\deploy\*.ps1`). 단 PowerShell은 시작할 때 파일을 읽으므로, 이번 커밋에서 `deploy.ps1` 자체가 바뀌었다면 **바뀐 내용은 다음 배포부터** 적용된다.
- 저장소 경로가 다르면 위 경로만 바꾼다.

## 3. `deploy.ps1` 안에서 일어나는 일

1. 실행 잠금(`Enter-LottoOperation`) — 백업 · 복원 · 배포가 겹치지 않게 한다.
2. 현재 브랜치가 `main`인지 확인, `deploy/.last-tag`(직전 정상 커밋 해시) 읽기.
3. `git pull --ff-only origin main` → 새 커밋 해시 = **이미지 태그**.
4. `docker compose build backend frontend` — **빌드는 미니 PC 호스트가 아니라 Docker 빌드 단계 안에서** 한다 (멀티 스테이지 Dockerfile). 호스트에 JDK · Node가 없어도 된다.

   | 이미지 | 빌드 단계 결과물 | 실행 단계 |
   |---|---|---|
   | `lotto-backend:<커밋>` | `gradlew bootJar -x test` → `build/libs/*.jar` 하나 | JRE 17 + `app.jar`, `java -jar app.jar` |
   | `lotto-frontend:<커밋>` | `npm run build` (`output: "standalone"`) → **폴더**: `.next/standalone/`(`server.js` + 필요한 `node_modules`만) + `.next/static` + `public` | Node 24 + 위 폴더, `node server.js` |

5. `docker compose up -d --no-build` — 이미지가 바뀐 서비스만 내리고 새로 올린다. **백엔드가 뜨는 수십 초 동안 서비스가 끊긴다** (Compose는 무중단 교체를 하지 않는다). 백엔드 시작 시 Flyway 마이그레이션 자동 적용.
6. 네 서비스(mysql · backend · frontend · cloudflared)가 모두 `healthy`가 될 때까지 대기.
7. 성공 → 커밋 해시를 `deploy/.last-tag`에 기록 → **오래된 이미지 정리** (§4).
8. 실패 → 컨테이너를 바꾼 뒤였다면 `.last-tag`의 직전 이미지로 복귀, Slack에 배포 실패 알림. 이미지는 되돌려도 **Flyway가 바꾼 스키마는 남는다** → 그래서 1단계 백업이 필요하다.

## 4. 버전 관리 = 이미지 태그

- 쿠버네티스가 아니므로 pod는 없다. **컨테이너는 버전을 관리하지 않는다** (매번 지우고 새로 만드는 일회용, 데이터는 MySQL 볼륨에 남는다).
- 버전은 **이미지 태그 = git 커밋 해시** 하나로 관리한다. 어느 커밋이 운영 중인지는 `deploy/.last-tag`.
- 서버가 한 대라 레지스트리(Docker Hub 등)는 쓰지 않는다. 이미지는 미니 PC 로컬에만 있다.
- **정리 (`Remove-LottoOldImages`, 배포 성공 후 자동):**
  - `lotto-backend` · `lotto-frontend` 이미지 중 **이번 태그와 직전 태그(복귀용)만 남기고** 삭제.
  - `docker builder prune -f --filter until=168h` — 7일 지난 빌드 캐시 삭제 (미니 PC 전체 빌드 캐시 대상).
  - 정리 실패는 경고만 남기고 배포는 성공으로 둔다.
- 수동 복귀: `$env:IMAGE_TAG='<남아 있는 태그>'; docker compose -p lotto-prod ... up -d --no-build` — 정리 때문에 **직전 버전 하나까지만** 되돌릴 수 있다.

## 5. Jenkins 설정 체크리스트 (미니 PC)

- [ ] Jenkins 서비스를 **Docker Desktop을 쓰는 Windows 사용자 계정으로 실행**. 기본값(Local System)은 Docker Desktop 엔진 · Google Drive 폴더에 접근하지 못할 수 있다.
- [ ] PowerShell 7(`pwsh`)이 그 계정의 PATH에 있는지.
- [ ] 트리거: **SCM 폴링**(§6 일정). Jenkins를 외부에 열지 않는다 — 웹훅 · Tunnel 경로 추가 금지.
- [ ] 폴링 대상 브랜치는 `main`만 (§6 `Detect` 단계).
- [ ] 비밀값(`deploy/.env.secret`)은 Jenkins 자격 증명이나 git에 넣지 않는다. 미니 PC 파일만 쓴다.
- [ ] **수동 "지금 빌드"는 21:00 ~ 21:20 배치 시간대에 하지 않는다** — 배포 중 백엔드가 재시작되면 그날 배치가 끊긴다 (자동 배포는 08시대라 겹치지 않는다).
- [ ] 처음 한 번은 Jenkins 없이 같은 계정으로 `backup.ps1` → `deploy.ps1`을 직접 실행해 확인한 뒤 Jenkins에 건다.

## 6. Jenkins 작업 예 (Pipeline)

> 아래는 구조 설명용이다. **실제로 붙여넣는 최종본은 [JENKINS.md §5](JENKINS.md)** (`pwsh` 전체 경로 · timeout · 한글 출력 포함).

```groovy
pipeline {
    agent any
    options { disableConcurrentBuilds() }
    // 하루 한 번, 한국 시간 08:00~08:15 사이에 main 변경 확인 → 바뀌었으면 배포
    triggers { pollSCM('''TZ=Asia/Seoul
H(0-15) 8 * * *''') }
    stages {
        // 변경 감지용 체크아웃 (작업 공간). 배포는 C:\lotto-service에서 deploy.ps1이 한다.
        stage('Detect') { steps { git branch: 'main', url: 'https://github.com/ParkWoong/lotto-service.git' } }
        stage('Backup') { steps { bat 'pwsh -NoProfile -File C:\\lotto-service\\deploy\\backup.ps1' } }
        stage('Deploy') { steps { bat 'pwsh -NoProfile -File C:\\lotto-service\\deploy\\deploy.ps1' } }
    }
}
```

- 작업 종류는 **Pipeline**, 정의는 **"Pipeline script"**(위 내용을 그대로 붙여넣기). 저장소에 Jenkinsfile을 두지 않는다.
- 폴링 · 웹훅 모두 작업이 `git` 단계로 받은 저장소를 기준으로 변경을 감지한다. 그래서 `Detect` 단계를 빼거나 `skipDefaultCheckout()`만 두면 감지할 대상이 없어 배포가 시작되지 않는다. 작업 공간에 받은 소스는 감지용일 뿐이다.
- **폴링 등록은 첫 실행 후부터** 동작한다 → 처음 한 번은 "지금 빌드"로 수동 실행한다 (이때 실제 배포가 된다).
- 폴링: **하루 한 번 08:00대**에 main 최신 커밋 해시만 확인(`git ls-remote`), 바뀌었을 때만 실행. 미니 PC에 들어오는 포트를 열 필요가 없다(웹훅은 GitHub → 미니 PC로 들어오는 입구가 필요해 쓰지 않는다). **낮 · 밤에 병합한 것은 다음 날 아침 08시대에 배포**된다. 급하면 Jenkins "지금 빌드"로 바로 실행한다.
- 일정은 cron(`분 시 일 월 요일`, `H(0-15)` = 0~15분 중 하나로 고정). 08시는 21:00 배치 · 04:00 정리 · 04:30 백업과 겹치지 않고, 접속이 적은 시간이다. **설정 화면의 "다음 실행 시각" 표시로 확인한다** (미확인).
- self-hosted runner(즉시 반영)는 public 저장소라 남의 코드가 미니 PC에서 실행될 위험이 있어 쓰지 않는다.
- `bat`으로 `pwsh`를 부르므로 PowerShell 플러그인이 필요 없다. 스크립트가 실패하면 `pwsh`가 0이 아닌 코드로 끝나 다음 단계가 실행되지 않는다.

## 7. 보류 중인 결정

- Jenkins 배포 단계를 지금처럼 `deploy.ps1` 하나로 부를지, Groovy 단계(Pull · Build · Switch · Health · Record, 실패 시 복귀)로 옮길지 — **사용자 검토 중 (T-027 대기)**. 옮기면 Jenkins 없이 배포 불가, 복귀 로직 재작성, 백업 · 복원과의 실행 잠금 상실, Jenkins 화면 스크립트는 git 기록 없음(Jenkinsfile로 두면 해결)을 감수해야 한다.

## 8. 아직 확인하지 않은 것

- `Remove-LottoOldImages`는 맥에서 PowerShell 문법 검사만 통과했다. **미니 PC에서 첫 배포 때 실제 삭제 동작을 확인한다** (`docker image ls lotto-backend`로 태그 2개만 남는지).
- Jenkins 설치 · 계정 · 트리거 설정은 미니 PC에서 진행한다 (이 문서는 저장소 스크립트 기준).
