# Jenkins — 미니 PC(Windows) 설치 · 폴링 · 운영 매뉴얼

> 2026-12-09 작성 (T-028, U-17). 흐름과 결정은 [CI/CD](CICD.md), 스크립트 동작은 [deploy/README](../deploy/README.md)를 따른다.
> 이 문서는 **미니 PC에 Jenkins를 처음 설치하고, 폴링 배포 작업을 만들고, 평소 운영하는 절차**다.
> 아래 Pipeline 스크립트가 원본이다. Jenkins 화면에서 고치면 이 문서도 같이 고친다 (Jenkins 화면에는 git 기록이 없다).

## 0. 미니 PC 현재 상태 (2026-12-09 확인)

| 항목 | 상태 | 이 문서에서 할 일 |
|---|---|---|
| 계정 | 로컬 계정 `Park Woong`, `docker-users` · `Administrators` 그룹 | Jenkins 서비스를 이 계정으로 실행 (§2) |
| 포트 8080 | **운영 backend가 `127.0.0.1:8080` 사용 중** | Jenkins는 **8090** (§2) |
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

## 5. 배포 작업 (Pipeline)

New Item → 이름 **`lotto-deploy`** → **Pipeline** → 설정:

- General: Description `main 병합 → 매일 08시대 폴링 → backup.ps1 → deploy.ps1 (docs/JENKINS.md)`
- Build Triggers: 스크립트의 `triggers`는 **첫 실행 뒤에야** 등록된다. 화면에서 **Poll SCM**을 체크하고 같은 일정(`TZ=Asia/Seoul` 줄 + `H(0-15) 8 * * *`)을 넣어 두면 바로 등록된다 (미니 PC는 작업 설정 파일에 미리 넣어 만들었다, 2026-12-09).
- Pipeline → Definition **Pipeline script** → 아래를 그대로 붙여넣기. **Use Groovy Sandbox**는 켠 채로 둔다.

```groovy
// 원본: docs/JENKINS.md §5 — 바꾸면 문서도 같이 고친다.
pipeline {
    agent any
    options {
        disableConcurrentBuilds()                       // 배포 두 개가 겹치지 않게
        buildDiscarder(logRotator(numToKeepStr: '60'))  // 빌드 기록 60개만
        timeout(time: 90, unit: 'MINUTES')              // 멈춘 빌드 방지 (정상 배포는 이보다 훨씬 짧다)
        timestamps()
    }
    // 체크하면 main 커밋만 기록하고 백업 · 배포는 건너뛴다 (폴링 기준점 만들기용). 폴링 실행은 기본값(false).
    parameters {
        booleanParam(name: 'DETECT_ONLY', defaultValue: false, description: '체크: main 커밋만 기록, 백업 · 배포 안 함')
    }
    // 하루 한 번, 한국 시간 08:00~08:15 중 고정된 한 시각에 main 변경 확인 → 바뀌었으면 실행
    triggers {
        pollSCM('''TZ=Asia/Seoul
H(0-15) 8 * * *''')
    }
    environment {
        PWSH = 'C:\\Program Files\\PowerShell\\7\\pwsh.exe'
        REPO = 'C:\\lotto-service'
    }
    stages {
        // 변경 감지용 체크아웃 (Jenkins 작업 공간). 배포는 운영 폴더에서 deploy.ps1이 한다.
        stage('Detect') {
            steps {
                git branch: 'main', url: 'https://github.com/ParkWoong/lotto-service.git'
            }
        }
        // 실패하면 Deploy는 실행되지 않는다 (백업 없이 배포 금지).
        stage('Backup') {
            when { expression { !params.DETECT_ONLY } }
            steps {
                bat '''chcp 65001 >nul
"%PWSH%" -NoProfile -File "%REPO%\\deploy\\backup.ps1"'''
            }
        }
        // pull → 빌드 → 교체 → health → .last-tag → 오래된 이미지 정리. 실패 시 직전 태그 복귀 + Slack.
        stage('Deploy') {
            when { expression { !params.DETECT_ONLY } }
            steps {
                bat '''chcp 65001 >nul
"%PWSH%" -NoProfile -File "%REPO%\\deploy\\deploy.ps1"'''
            }
        }
    }
}
```

**저장 → 첫 빌드는 "Build with Parameters"에서 `DETECT_ONLY` 체크** → main 커밋만 기록되고 서비스는 그대로다.

- 왜 첫 빌드가 필요한가: 폴링은 **직전 빌드가 받은 main 커밋**과 비교한다. 빌드 기록이 없으면 첫 폴링(다음 날 08시대)이 무조건 빌드 = 실제 배포를 한다. `DETECT_ONLY` 빌드로 기준점을 만들어 두면 그 뒤로는 main이 바뀌었을 때만 배포된다.
- 폴링이 시작한 빌드는 매개변수 기본값(`DETECT_ONLY=false`)으로 돈다 → 정상 배포.

| 줄 | 뜻 |
|---|---|
| `DETECT_ONLY` | 체크하면 `Detect`만 실행, `Backup` · `Deploy`는 `when`으로 건너뜀(화면에 회색). 첫 기준점, 또는 폴링 기준만 최신으로 맞추고 싶을 때 |
| `disableConcurrentBuilds()` | 실행 중에 또 시작되면 기다린다. 스크립트 잠금(`.operation.lock`)과 이중 안전장치 |
| `timeout(90분)` | 시간을 넘기면 Jenkins가 `pwsh`를 강제로 끝낸다 → **복귀 로직도 실행되지 않는다.** 그래서 넉넉히 둔다. 강제 종료가 났으면 §6-2 수동 확인 |
| `git branch: 'main'` | 이 단계가 있어야 폴링이 "무엇을 볼지" 안다. 빼면 폴링이 동작하지 않는다 (CICD §6) |
| `bat` + `chcp 65001` | PowerShell 플러그인 없이 `pwsh`를 부르고, 출력 한글을 UTF-8로 |
| 백슬래시 `\\` | Groovy 문자열 안이라 두 번 쓴다 → 실제 명령은 `\` 하나 |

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
| 다음 날 08:00~08:15 | 폴링 → 변경 있으면 Backup → Deploy (백엔드 재시작 중 수십 초 끊김) | — |
| 배포 실패 | `deploy.ps1`이 Slack 알림 (복귀 결과 포함) | §7-3 |
| **백업 실패** | Deploy 안 함. **Slack 알림 없음** (Jenkins 빌드만 빨간색) | 아침에 Jenkins를 한 번 본다 |

배포 결과 확인:

```powershell
Get-Content C:\lotto-service\deploy\.last-tag     # 운영 중인 커밋
git -C C:\lotto-service log -1 --oneline
docker compose -p lotto-prod ps                    # 네 서비스 healthy
```

### 7-2. 지금 바로 배포 (수동)

`lotto-deploy` → **지금 빌드**. main 변경이 없어도 실행된다 (같은 커밋 재빌드 → 이 경우 복귀할 별도 태그가 없다).

**하면 안 되는 시간:**

| 시간 | 이유 |
|---|---|
| 21:00 ~ 21:20 | 정기 배치 중 백엔드가 재시작되면 그날 배치가 끊긴다 |
| 04:30 전후 | 백업 작업과 잠금이 겹치면 Backup이 "다른 작업 진행 중"으로 실패한다 (배포는 안 됨, 다시 실행하면 된다) |
| 관리자 수동 배치(`POST /api/admin/batch`) 실행 중 | 약 15분 걸린다. 끝난 뒤에 |

### 7-3. 실패했을 때

Console Output 마지막 줄 메시지로 찾는다.

| 메시지 | 상태 | 할 일 |
|---|---|---|
| `다른 배포, 백업 또는 복원 작업이 진행 중…` | 아무것도 안 바뀜 | 다른 작업이 끝난 뒤 다시 빌드 |
| `BACKUP_DIR를 설정하세요` · 덤프 · 복사 실패 | 백업 실패, 배포 안 함 | mysql 컨테이너 상태 · 백업 폴더 확인 |
| `운영 배포는 main 브랜치에서만…` | 배포 안 함 | `C:\lotto-service`가 main인지 (`git -C C:\lotto-service switch main`) |
| `git pull에 실패했습니다` | 배포 안 함 | 운영 폴더에 변경 · 새 파일이 있는지 `git status`. **운영 폴더에서는 수정 · 커밋하지 않는다** (DEPLOY §6) |
| `이미지 빌드에 실패했습니다` | 운영은 그대로 (교체 전) | Console의 Docker 빌드 오류 확인, 고친 커밋을 main에 병합 |
| `… 직전 정상 이미지로 복귀 완료` | 직전 버전으로 운영 중 | 원인 확인. **Flyway 스키마는 바뀐 채**일 수 있다 → 필요하면 Backup 단계 파일로 복원 (deploy/README "복원") |
| `… 복귀 실패` · `복귀할 별도 이미지 태그가 없습니다` | 서비스 장애 가능 | 아래 수동 복귀 |
| Jenkins `Timeout has been exceeded` | 중간에 끊김, 복귀 안 함 | `docker compose -p lotto-prod ps`로 상태 확인 → 필요하면 수동 복귀 |

수동 복귀 (남아 있는 태그는 이번 · 직전 두 개뿐, CICD §4):

```powershell
docker image ls lotto-backend                       # 남은 태그 확인
cd C:\lotto-service\deploy
$env:IMAGE_TAG = '<돌아갈 커밋 해시>'
docker compose --env-file .env.prod --env-file .env.secret -f compose.prod.yml up -d --no-build
Set-Content .last-tag $env:IMAGE_TAG               # 다음 배포의 복귀 기준을 맞춘다
Remove-Item Env:IMAGE_TAG
```

### 7-4. 한글이 깨질 때

1. Pipeline의 `chcp 65001 >nul` 줄이 있는지.
2. 그래도 깨지면 `C:\Program Files\Jenkins\jenkins.xml`의 `<arguments>`에서 `-jar` 앞(java 옵션 자리)에 `-Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8` 추가 → `Restart-Service jenkins`.

### 7-5. Jenkins 자체 관리

- **업데이트**(Jenkins · 플러그인): 08시 · 21시를 피한 낮에, 한 번에 하나씩. 업데이트 후 `lotto-preflight` 한 번.
- **재부팅 후:** Jenkins 서비스는 자동 시작. 단 Docker Desktop은 Windows 자동 로그인 뒤에 뜬다 (DEPLOY §3). 08시 전에 재부팅됐다면 Docker가 떠 있는지 확인.
- **Jenkins 설정 백업:** 작업 설정은 `JENKINS_HOME\jobs\lotto-deploy\config.xml`에만 있다. 잃어버려도 이 문서 §5로 다시 만들 수 있다.
- **디스크:** 작업 공간(`JENKINS_HOME\workspace\lotto-deploy`)은 저장소 사본 하나(수 MB). 빌드 기록은 60개로 제한.
- **비밀값:** Jenkins 자격 증명에 아무것도 넣지 않는다. 비밀값은 `deploy/.env.secret` 파일만 (CICD §5).

## 8. 확인 상태

- [x] §1 JDK 21 · PowerShell 7 ZIP 설치 (2026-12-09, Temurin 21.0.13 · pwsh 7.7.1)
- [x] §2 Jenkins 설치(8090, `Park Woong` 계정) · localhost 묶기 (2026-12-09, LTS 2.580.3, JENKINS_HOME `%LocalAppData%\Jenkins\.jenkins` 확인)
- [x] §3 `lotto-preflight` 통과 (2026-12-09 #1 SUCCESS, 모든 항목 기대값)
- [ ] §4 직접 실행 — 생략(점검 작업으로 같은 계정 · 경로 확인). 이미지 태그 2개 확인(T-026)은 `Remove-LottoOldImages`가 main에 병합된 뒤 첫 배포에서
- [ ] §5 `lotto-deploy` 생성(2026-12-09, 폴링 일정 · `DETECT_ONLY` 포함) · 첫 `DETECT_ONLY` 빌드
- [ ] §6-1 다음 실행 시각 08시대 확인, 다음 날 Git Polling Log 확인

이 문서의 Jenkins 화면 이름 · 기본 경로는 설치 전 기준으로 적었고 **미니 PC에서 아직 실행하지 않았다.** 설치하면서 다른 점은 이 문서를 고친다.
