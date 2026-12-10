# Jenkins — 미니 PC(Windows) 설치 · 폴링 · 운영 매뉴얼

> 2026-12-09 작성 (T-028, U-17). 흐름과 결정은 [CI/CD](CICD.md), 스크립트 동작은 [deploy/README](../deploy/README.md)를 따른다.
> 이 문서는 **미니 PC에 Jenkins를 처음 설치하고, 폴링 배포 작업을 만들고, 평소 운영하는 절차**다.
> 파이프라인 원본은 저장소 루트 `Jenkinsfile`이다 (2026-12-10, T-029 — 이전에는 이 문서 §5의 화면 스크립트). 배포 방식(블루-그린)은 [CI/CD §3](CICD.md).

## 0. 미니 PC 현재 상태 (2026-12-09 확인)

| 항목 | 상태 | 이 문서에서 할 일 |
|---|---|---|
| 계정 | 로컬 계정 `Park Woong`, `docker-users` · `Administrators` 그룹 | Jenkins 서비스를 이 계정으로 실행 (§2) |
| 포트 8080 | **운영 backend가 `127.0.0.1:8080` 사용 중** (블루-그린 뒤에는 proxy가 같은 포트로 백엔드를 연결, T-029) | Jenkins는 **8090** (§2) |
| PowerShell 7 | Microsoft Store판(`WindowsApps\…\pwsh.exe`)만 있음 | **ZIP판을 `C:\Program Files\PowerShell\7`에 설치** — Store판은 서비스에서 실행되지 않을 수 있다 (§1) |
| Java | 없음 | JDK 21 설치 (§1) |
| Git · Docker Desktop | 설치됨 | — |
| `BACKUP_DIR` | `.env.prod`는 `./backups`지만 **사용자 환경 변수 `BACKUP_DIR=C:\lotto-backup`이 우선**한다 (`Get-LottoSetting`은 환경 변수를 먼저 본다). 폴더는 비어 있음 | §3 점검에서 Jenkins 서비스도 같은 경로를 보는지 확인. Google Drive로 바꿀 때 §6-3 |
| 04:30 백업 작업 | 2026-12-09 등록: 작업 스케줄러 `lotto-backup`, ZIP판 pwsh, **S4U**(로그인 없이 · 비밀번호 저장 없이), 놓치면 켜질 때 실행. 첫 실행 `lotto-20261209-1129.sql.gz` 확인 | S4U는 네트워크 · Google Drive 가상 드라이브에 못 닿는다 → Google Drive로 바꿀 때 §6-3 |

## 1. 사전 설치

1. **JDK 21** (Jenkins 실행 전용 — 백엔드 빌드는 Docker 안에서 하므로 프로젝트의 Java 17과 맞출 필요 없음). 관리자 PowerShell:
   ```powershell
   winget install --id EclipseAdoptium.Temurin.21.JDK -e --source winget `
     --override "/quiet ADDLOCAL=FeatureMain,FeatureEnvironment,FeatureJarFileRunWith,FeatureJavaHome"
   ```
   - Jenkins가 지원하는 Java 버전은 설치 전에 jenkins.io의 "Java Support Policy"에서 확인한다 (21은 지원 대상).
2. **PowerShell 7 ZIP** — 7.7부터 MSI가 없고(zip · msixbundle만), `winget install Microsoft.PowerShell`은 Store판을 같은 패키지로 보고 "업그레이드 없음"으로 끝난다 (2026-12-09 확인). 그래서 zip을 고정 경로에 푼다. 관리자 PowerShell:
   ```powershell
   $ver = '7.7.1'
   $zip = "$env:TEMP\PowerShell-$ver-win-x64.zip"
   Invoke-WebRequest "https://github.com/PowerShell/PowerShell/releases/download/v$ver/PowerShell-$ver-win-x64.zip" -OutFile $zip
   # 해시는 GitHub 릴리스 API의 asset digest (버전을 바꾸면 같이 바꾼다)
   $expected = '8F4C3878C8DA9A5A599C23294FD585AB3C4269A4EC140CF18B7904CDCA132A48'
   if ((Get-FileHash $zip -Algorithm SHA256).Hash -ne $expected) { throw '해시 불일치' }
   Expand-Archive $zip -DestinationPath 'C:\Program Files\PowerShell\7' -Force
   ```
   - Store판은 그대로 둬도 된다. Pipeline은 ZIP판 **전체 경로**를 쓴다 (PATH 추가 불필요).
   - 자동 업데이트가 없다. 올릴 때는 버전 · 해시만 바꿔 같은 명령으로 덮어쓴다 (빌드 중이 아닐 때).
3. 확인 (새 PowerShell 창):
   ```powershell
   java -version                                   # 21.x
   & 'C:\Program Files\PowerShell\7\pwsh.exe' -v   # PowerShell 7.x
   git --version; docker version --format '{{.Server.Version}}'
   ```

## 2. Jenkins 설치 (Windows 서비스)

`jenkins.io/download` → **LTS** → Windows(`jenkins.msi`).

| 설치 화면 | 선택 |
|---|---|
| Service Logon Credentials | **Run service as local or domain user** → 계정 `.\Park Woong`, Windows 로그인 비밀번호 → **Test Credentials** |
| Port Selection | **8090** → **Test Port** (8080은 backend가 쓴다) |
| Select Java home directory | JDK 21 경로 (예: `C:\Program Files\Eclipse Adoptium\jdk-21…`) |
| Custom Setup | `Start Service` 켬. **`Firewall Exception`이 보이면 설치하지 않음** (외부에 열지 않는다) |

- **왜 LocalSystem이 아닌가:** Docker Desktop 엔진(`docker-users` 그룹), `C:\lotto-service`의 git 소유자, Google Drive 폴더가 모두 이 사용자 기준이다. LocalSystem이면 `docker` 권한 오류 · git `dubious ownership` 오류가 난다.
- Test Credentials가 "서비스로 로그온 권한 없음"으로 실패하면: `secpol.msc` → 로컬 정책 → 사용자 권한 할당 → **서비스로 로그온** → `Park Woong` 추가 후 다시 시도.
- Windows 비밀번호를 바꾸면 `services.msc` → Jenkins → 로그온 탭에서도 바꿔야 서비스가 뜬다.

### 2-1. localhost에만 열기

설치 직후 Jenkins는 모든 주소(`0.0.0.0:8090`)에서 받는다. 미니 PC 안에서만 쓰도록 묶는다.

1. 관리자 PowerShell에서 `notepad 'C:\Program Files\Jenkins\jenkins.xml'`
2. `<arguments>` 줄 끝에 `--httpListenAddress=127.0.0.1` 추가 (`--httpPort=8090`이 있는지도 확인).
3. `Restart-Service jenkins` → 확인:
   ```powershell
   Get-NetTCPConnection -State Listen -LocalPort 8090 | Select-Object LocalAddress   # 127.0.0.1 만
   ```
- 맥에서는 Tailscale 원격 데스크톱으로 미니 PC에 들어가 `http://localhost:8090`을 연다. Jenkins 포트를 Tailscale · Tunnel · 공유기에 열지 않는다 (CICD §5).

### 2-2. 첫 화면

1. `http://localhost:8090` → **Unlock Jenkins**: 화면에 나온 경로의 `initialAdminPassword` 내용을 붙여넣는다.
   - 사용자 계정 서비스면 보통 `C:\Users\Park Woong\AppData\Local\Jenkins\.jenkins\secrets\initialAdminPassword` (화면 경로가 우선).
2. **Install suggested plugins** — Pipeline · Git · Timestamper가 포함된다. 추가 플러그인은 필요 없다 (PowerShell 플러그인 불필요, `bat`으로 `pwsh`를 부른다).
3. 관리자 계정 생성 → Jenkins URL `http://localhost:8090/`.
4. Manage Jenkins → **Security**: "Anyone can do anything"이 아닌지 확인 (기본값 "Logged-in users can do anything" 유지).
5. Manage Jenkins → **Tools → Git installations**: 이름 `Default`, 경로 `git` 그대로 (PATH의 `C:\Program Files\Git\cmd\git.exe`). 오류가 나면 전체 경로를 넣는다.

## 3. 점검 작업 — 배포 전에 권한부터 확인

실제 배포 작업을 만들기 전에, 배포 없이 **서비스 계정으로 필요한 것에 다 닿는지**만 본다.

New Item → 이름 `lotto-preflight` → **Pipeline** → Pipeline script:

```groovy
pipeline {
    agent any
    environment {
        PWSH = 'C:\\Program Files\\PowerShell\\7\\pwsh.exe'
        REPO = 'C:\\lotto-service'
    }
    stages {
        stage('Preflight') {
            steps {
                bat '''chcp 65001 >nul
whoami
"%PWSH%" -NoProfile -Command "$PSVersionTable.PSVersion.ToString(); docker version --format 'docker {{.Server.Version}}'; git -C $env:REPO status --short --branch; Test-Path (Join-Path $env:REPO 'deploy\\.env.secret'); . (Join-Path $env:REPO 'deploy\\common.ps1'); $d = Get-LottoBackupDirectory; Write-Output ('BACKUP_DIR ' + $d + ' exists=' + (Test-Path $d))"
'''
            }
        }
    }
}
```

"지금 빌드" → Console Output에서 확인:

| 줄 | 기대값 | 다르면 |
|---|---|---|
| `whoami` | `win-beq89vq2qeo\park woong` | §2 서비스 계정 |
| PowerShell 버전 | `7.x` | §1-2 ZIP 설치 |
| `docker …` | 서버 버전 출력 | Docker Desktop 실행 중인지, 계정이 `docker-users`인지 |
| git 상태 | `## main...origin/main`, **그 아래 다른 줄 없음** | 운영 폴더에 변경 · 새 파일이 있으면 `git pull --ff-only`가 실패할 수 있다. 정리한다 |
| `True` | `.env.secret`을 읽을 수 있음 | 파일 권한 |
| `BACKUP_DIR … exists=True` | 백업 폴더가 보임 | §6-3 |

- 한글이 깨지면 §7 참고. 점검이 끝나면 이 작업은 지워도 된다 (남겨 두면 계정 · 경로가 바뀔 때 다시 쓸 수 있다).

## 4. 처음 한 번은 Jenkins 없이 직접 실행

CICD §5 체크리스트대로, Jenkins에 걸기 전에 **같은 계정의 PowerShell 7**에서 직접 돌려 본다. 실제 배포가 되므로 21:00 ~ 21:20 배치 · 04:30 백업 시간은 피한다.

```powershell
& 'C:\Program Files\PowerShell\7\pwsh.exe' -NoProfile -File C:\lotto-service\deploy\backup.ps1
& 'C:\Program Files\PowerShell\7\pwsh.exe' -NoProfile -File C:\lotto-service\deploy\deploy.ps1
docker image ls lotto-backend      # 이번 · 직전 태그 2개만 남았는지 (T-026 미확인 항목)
docker image ls lotto-frontend
```

## 5. 배포 작업 (Pipeline) — 저장소 `Jenkinsfile`

> 2026-12-10 변경 (T-029, U-18): 파이프라인 원본은 **저장소 루트 `Jenkinsfile`**이다. Jenkins 화면에 스크립트를 붙여넣지 않는다. 아래는 작업 설정과 각 줄의 뜻.

New Item → 이름 **`lotto-deploy`** → **Pipeline** (이미 있으면 Configure) → 설정:

- General: Description `main 병합 → 매일 08시대 폴링 → Sync · Plan · Backup · Build · Start · Switch · Finish · Slack (Jenkinsfile, docs/JENKINS.md)`
- Build Triggers: **Poll SCM** 체크, 일정 `TZ=Asia/Seoul` 줄 + `H(0-15) 8 * * *` (Jenkinsfile의 `triggers`와 같은 값 — 첫 실행 전에도 등록되게 화면에도 넣는다).
- Pipeline → Definition **Pipeline script from SCM**
  - SCM **Git**, Repository URL `https://github.com/ParkWoong/lotto-service.git` (public이라 자격 증명 없음)
  - Branch Specifier `*/main`
  - Script Path `Jenkinsfile`
  - **Lightweight checkout** 끄기 — 폴링이 작업 공간 체크아웃을 기준으로 변경을 본다.
- 저장 → **Build with Parameters**에서 `ACTION=DETECT_ONLY`로 한 번 → 매개변수 화면이 `Jenkinsfile` 기준으로 바뀐다(`ACTION` 선택). Groovy Sandbox가 승인을 요구하면 Manage Jenkins → In-process Script Approval에서 내용을 보고 승인한다.

**`Jenkinsfile` 요약** (전체는 저장소 파일):

| 부분 | 뜻 |
|---|---|
| `ACTION` (DEPLOY · ROLLBACK · DETECT_ONLY) | 폴링 빌드는 첫 값 DEPLOY. ROLLBACK은 멈춰 둔 직전 색으로 복귀(빌드 없음). DETECT_ONLY는 main 커밋만 기록(폴링 기준점) |
| `Sync` | `git -C C:\lotto-service pull --ff-only origin main` → 아래 단계가 **이번 커밋의 스크립트**로 돈다 |
| `Backup` | `backup.ps1`. 실패하면 Deploy를 안 한다 |
| `Plan` | 금지 시간 · 진행 중 작업(`.operation.lock`) 확인, 운영 색 → 새 색 · 커밋 |
| `Build` · `Start` · `Switch` · `Finish` | docker compose로 직접: 새 색 빌드 → `up --wait` → `caddy reload` 전환 · 확인 → 기록 · 기존 색 정지 · 이미지 정리 (CICD §2). ROLLBACK은 Build 없이 멈춰 둔 색을 다시 켠다 |
| `post { always }` | Slack 알림. 웹훅은 `deploy/.env.secret`의 `SLACK_WEBHOOK_URL`을 pwsh가 읽는다 — Jenkins 설정 · 로그에 주소가 남지 않는다. 전송 실패는 빌드 결과를 바꾸지 않는다 |
| `disableConcurrentBuilds()` | 실행 중에 또 시작되면 기다린다. 스크립트 잠금(`.operation.lock`)과 이중 안전장치 |
| `timeout(90분)` | 시간을 넘기면 Jenkins가 `pwsh`를 강제로 끝낸다. 블루-그린이라 전환 전이면 운영 색은 그대로다. 강제 종료가 났으면 §7-3 |
| `bat` + `chcp 65001` | `bat`은 cmd.exe로 실행(리눅스의 `sh`에 해당). PowerShell 플러그인 없이 `pwsh`를 부르고, 출력 한글을 UTF-8로 |
| 백슬래시 `\\` | Groovy 문자열 안이라 두 번 쓴다 → 실제 명령은 `\` 하나 |

Slack 알림 예:

```
✅ [lotto] Jenkins lotto-deploy #2 SUCCESS
• DEPLOY · 폴링 · main ab12cd3 · 6 min 12 sec

❌ [lotto] Jenkins lotto-deploy #3 FAILURE
• DEPLOY · 수동 · main ab12cd3 · 3.1 sec
• 멈춘 단계: Backup (로그: http://127.0.0.1:8090/job/lotto-deploy/3/console)
```

실패면 멈춘 단계와 운영 상태(`운영은 기존 버전 그대로` 등)가 같이 간다.

## 6. 폴링

### 6-1. 등록 확인

작업을 만든 뒤 (일정을 화면 · 설정 파일에 넣었다면 첫 실행 전에도 보인다):

1. `lotto-deploy` → **Configure** → Build Triggers에 **Poll SCM**이 체크되고 일정이 들어가 있다.
2. 일정 칸 아래 안내 문구 `Would last have run at … ; would next run at …`이 **한국 시간 08:00~08:15**인지 확인 (CICD §6의 "미확인" 항목). 이 화면에서 저장하지 않고 나간다.
3. 다음 날 아침 이후 `lotto-deploy` → 왼쪽 **Git Polling Log**:
   - `No changes` → main이 그대로라 실행 안 함 (정상).
   - `Changes found` → 빌드가 시작됨.

### 6-2. 동작 방식 요약

- 폴링은 GitHub에 **나가는 요청**(`git ls-remote`)만 한다. 미니 PC에 들어오는 포트가 필요 없다.
- 기준은 **직전 빌드가 받은 main 커밋**이다. 바뀌었을 때만 빌드한다.
- 일정을 바꾸려면 스크립트의 `pollSCM` 값을 고치고 저장 → **다음 실행부터** 바뀐다 (변경 즉시 한 번 "지금 빌드"를 해야 바로 반영된다). 고친 값은 이 문서와 CICD §6에도 적는다.
- cron 형식: `분 시 일 월 요일`, `H(0-15)`는 작업 이름으로 정해지는 0~15분 중 한 값(매일 같음). 첫 줄 `TZ=Asia/Seoul`이 시간대.

### 6-3. `BACKUP_DIR`을 Google Drive로 바꿀 때

Google Drive 데스크톱의 `G:` 같은 **가상 드라이브 문자는 서비스에서 안 보일 수 있다** (드라이브 문자는 로그인 세션마다 따로 붙는다). 바꾼 뒤 반드시 §3 점검 작업을 다시 돌려 `exists=True`를 확인한다. `False`면:

- Google Drive 설정에서 **내 드라이브 → 파일 미러링**으로 바꾸고, 실제 폴더 경로(예: `C:/Users/Park Woong/My Drive/Lotto Backups`)를 `BACKUP_DIR`에 쓴다.
- 04:30 작업 스케줄러 백업도 같은 문제가 있으니 함께 확인한다.

## 7. 운영 매뉴얼

### 7-1. 평소

| 언제 | 무엇이 일어나나 | 사람이 할 일 |
|---|---|---|
| main 병합 | 아무 일 없음 | — |
| 다음 날 08:00~08:15 | 폴링 → 변경 있으면 Sync · Plan · Backup · Build · Start · Switch · Finish · Slack (**끊김 없음**) → Slack | Slack 확인 |
| 배포 실패 | 전환 전 실패면 운영 색 그대로. Slack 한 통(멈춘 단계 · 운영 상태) | §7-3 |
| 백업 실패 | Deploy 안 함. Slack(Jenkins) | §7-3 |

배포 결과 확인:

```powershell
Get-Content C:\lotto-service\deploy\.active-color   # 운영 색 (blue · green)
Get-Content C:\lotto-service\deploy\.last-tag       # 운영 커밋
docker compose -p lotto-prod ps --all               # 운영 색 healthy, 대기 색 Exited(멈춰 둠)
```

### 7-2. 지금 바로 배포 · 복귀 (수동)

- 배포: `lotto-deploy` → **Build with Parameters** → `ACTION=DEPLOY`. main 변경이 없어도 실행된다 (같은 커밋을 쉬는 색에 다시 띄운다).
- 복귀: `ACTION=ROLLBACK`. 멈춰 둔 직전 색을 켜고 proxy를 되돌린다. 빌드 없음, 약 1분, 무중단. **한 단계 전까지만** (대기 색은 하나).
- Jenkins가 고장 났을 때(예비): 같은 계정의 PowerShell 7에서
  ```powershell
  & 'C:\Program Files\PowerShell\7\pwsh.exe' -NoProfile -File C:\lotto-service\deploy\backup.ps1
  & 'C:\Program Files\PowerShell\7\pwsh.exe' -NoProfile -File C:\lotto-service\deploy\deploy.ps1            # 배포
  & 'C:\Program Files\PowerShell\7\pwsh.exe' -NoProfile -File C:\lotto-service\deploy\deploy.ps1 -Rollback  # 복귀
  ```

**하면 안 되는 시간:**

| 시간 | 이유 |
|---|---|
| 20:50 ~ 21:20 · 03:50 ~ 04:40 | 정기 배치 · 정리가 두 색에서 두 번 돌 수 있고, 04:30 백업과 겹친다. **Plan 단계가 거부한다** (`DEPLOY_BLOCKED_WINDOWS`) |
| 04:30 전후 | 백업 작업과 잠금이 겹치면 "다른 작업 진행 중"으로 실패한다 (운영 영향 없음, 다시 실행) |
| 관리자 수동 배치(`POST /api/admin/batch`) 실행 중 | 약 15분. 끝난 뒤에 |

### 7-3. 실패했을 때

Console Output 마지막 줄 메시지로 찾는다.

| 메시지 | 상태 | 할 일 |
|---|---|---|
| `배포 금지 시간입니다` | 아무것도 안 바뀜 | 시간이 지난 뒤 다시 빌드 |
| `다른 배포, 백업 또는 복원 작업이 진행 중…` | 아무것도 안 바뀜 | 다른 작업이 끝난 뒤 다시 빌드 |
| `BACKUP_DIR를 설정하세요` · 덤프 · 복사 실패 | 백업 실패, 배포 안 함 | mysql 컨테이너 상태 · 백업 폴더 확인 |
| `운영 배포는 main 브랜치에서만…` | 배포 안 함 | `C:\lotto-service`가 main인지 (`git -C C:\lotto-service switch main`) |
| Sync · `git pull에 실패했습니다` | 배포 안 함 | 운영 폴더에 변경 · 새 파일이 있는지 `git status`. **운영 폴더에서는 수정 · 커밋하지 않는다** (DEPLOY §6) |
| `이미지 빌드에 실패했습니다` | 운영 그대로 | Console의 Docker 빌드 오류 확인, 고친 커밋을 main에 병합 |
| Start 단계 `container … is unhealthy` · `dependency failed` + Slack `운영은 기존 버전 그대로` | 운영 그대로, 새 색 삭제됨 (대기 색이 없어져 고칠 때까지 ROLLBACK 불가) | Console의 `── <색> 마지막 로그 (삭제 전) ──` 아래에서 원인 확인. **Flyway가 스키마를 바꿨을 수 있다** → 운영 버전이 정상인지 확인 |
| `proxy를 거친 확인 실패` | 기존 색으로 되돌림, 새 색 삭제 | proxy 로그 `docker compose -p lotto-prod logs proxy` |
| `첫 블루-그린 전환 중 실패 — 이전 구성 컨테이너를 지운 뒤…` | **서비스 끊김 가능** | 아래 수동 확인 |
| Jenkins `Timeout has been exceeded` | 중간에 끊김 | `docker compose -p lotto-prod ps --all`, `.active-color`와 실제 proxy 대상(`deploy/proxy/active.caddy`)이 같은지 확인 |

수동 확인 · 복구:

```powershell
cd C:\lotto-service\deploy
$c = @('compose','--env-file','.env.prod','--env-file','.env.secret','-f','compose.prod.yml','--profile','blue','--profile','green')
docker @c ps --all                                  # 색별 상태 · 이미지 태그
Get-Content .active-color, proxy\active.caddy       # 운영 색 · proxy 대상
docker @c start backend-blue frontend-blue          # 예: 멈춰 둔 blue를 켠다 (다시 만들지 않음)
docker @c up -d --no-build mysql proxy cloudflared  # 입구가 없으면
& 'C:\Program Files\PowerShell\7\pwsh.exe' -NoProfile -File .\deploy.ps1 -Rollback   # 기록이 맞으면 이게 가장 쉽다
```

- 서비스 이름 없는 `docker compose up -d`에 두 색 profile을 켜면 **두 색이 모두 뜬다**. 색 서비스는 항상 이름을 지정한다.

### 7-4. 한글이 깨질 때

1. `Jenkinsfile`의 `chcp 65001 >nul` 줄이 있는지.
2. 그래도 깨지면 `C:\Program Files\Jenkins\jenkins.xml`의 `<arguments>`에서 `-jar` 앞(java 옵션 자리)에 `-Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8` 추가 → `Restart-Service jenkins`.

### 7-5. Jenkins 자체 관리

- **업데이트**(Jenkins · 플러그인): 08시 · 21시를 피한 낮에, 한 번에 하나씩. 업데이트 후 `lotto-preflight` 한 번.
- **재부팅 후:** Jenkins 서비스는 자동 시작. 단 Docker Desktop은 Windows 자동 로그인 뒤에 뜬다 (DEPLOY §3). 2026-12-10에는 Docker Desktop이 꺼져 있어 서비스가 내려갔고, 08:10 폴링 배포도 Backup 단계에서 실패했다 → Docker Desktop "로그인 시 시작"을 켠다.
- **Jenkins 설정 백업:** 파이프라인은 `Jenkinsfile`(git). 작업 설정(SCM · 폴링)은 `JENKINS_HOME\jobs\lotto-deploy\config.xml` — 잃어버려도 §5로 다시 만든다.
- **디스크:** 작업 공간(`JENKINS_HOME\workspace\lotto-deploy`)은 저장소 사본 하나(수 MB). 빌드 기록은 60개로 제한.
- **비밀값:** Jenkins 자격 증명에 아무것도 넣지 않는다. 비밀값은 `deploy/.env.secret` 파일만 (CICD §2).

## 8. 확인 상태

- [x] §1 JDK 21 · PowerShell 7 ZIP 설치 (2026-12-09, Temurin 21.0.13 · pwsh 7.7.1)
- [x] §2 Jenkins 설치(8090, `Park Woong` 계정) · localhost 묶기 (2026-12-09, LTS 2.580.3, JENKINS_HOME `%LocalAppData%\Jenkins\.jenkins` 확인)
- [x] §3 `lotto-preflight` 통과 (2026-12-09 #1 SUCCESS, 모든 항목 기대값)
- [ ] §4 직접 실행 — 생략(점검 작업으로 같은 계정 · 경로 확인). 이미지 정리(T-026 · T-029)는 블루-그린이 main에 병합된 뒤 첫 배포에서 `docker image ls lotto-backend`로 확인
- [x] §5 `lotto-deploy` 생성(2026-12-09, 폴링 일정 · `DETECT_ONLY` 포함). 첫 기준점 빌드 없이 2026-12-10 08:10 첫 폴링이 실제 배포를 시도 → Docker Desktop이 꺼져 Backup 실패(#1)
- [x] Slack `post` 알림 — 2026-12-10 화면 스크립트에 적용(설정 백업 `config.xml.bak-20261210`), 실제 빌드로는 미확인
- [x] §5 `Jenkinsfile`(SCM)로 전환 — 2026-12-10 작업 설정 직접 수정(백업 `config.xml.bak-20261210-inline`), 빌드 #2(DEPLOY) SUCCESS · Slack 전송. 이후 매개변수 `ACTION` · 폴링 트리거는 `Jenkinsfile` 기준
- [ ] §6-1 다음 실행 시각 08시대 확인, 다음 날 Git Polling Log 확인

이 문서의 Jenkins 화면 이름 · 기본 경로는 설치 전 기준으로 적었고 **미니 PC에서 아직 실행하지 않았다.** 설치하면서 다른 점은 이 문서를 고친다.
