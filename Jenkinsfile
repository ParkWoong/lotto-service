// lotto-deploy — 미니 PC Jenkins 블루-그린 배포 (T-029, U-18). 문서: docs/CICD.md · docs/JENKINS.md
// Jenkins 작업은 "Pipeline script from SCM"(main, 이 파일)로 읽는다 → 파이프라인도 git 기록이 남는다.
// 배포(빌드 · 컨테이너 생성 · proxy 전환 · 복귀)는 이 파이프라인이 docker compose로 직접 한다.
// deploy/deploy.ps1은 Jenkins가 고장 났을 때 쓰는 예비 수단이다 (같은 흐름, Jenkins는 부르지 않는다).

// ── 도우미 ──────────────────────────────────────────────────────────
def dc(String args) {
    bat "@${env.DC} ${args}"
}
def dcStatus(String args) {
    bat(returnStatus: true, script: "@${env.DC} ${args}")
}
def dcOut(String args) {
    bat(returnStdout: true, script: "@${env.DC} ${args}").trim()
}
def otherColor(String c) { c == 'blue' ? 'green' : 'blue' }
def colorServices(String c) { "backend-${c} frontend-${c}" }

// 그 색 백엔드 컨테이너의 이미지 태그(커밋 해시). 없으면 ''.
def colorTag(String c) {
    def image = dcOut("ps --all --format \"{{.Image}}\" backend-${c}")
    image.startsWith('lotto-backend:') && image.length() == 'lotto-backend:'.length() + 40 ? image.substring('lotto-backend:'.length()) : ''
}

// proxy 연결 대상 파일을 쓰고 Caddy를 다시 읽힌다 (컨테이너를 다시 만들지 않아 연결이 끊기지 않는다).
def writeProxyTarget(String c) {
    writeFile file: "${env.DEPLOY}\\proxy\\active.caddy", encoding: 'UTF-8',
              text: "# Jenkins lotto-deploy가 만든다. 직접 고치지 않는다 (T-029). 운영 색: ${c}\n" +
                    "(backend_upstream) {\n\treverse_proxy backend-${c}:8080\n}\n" +
                    "(frontend_upstream) {\n\treverse_proxy frontend-${c}:3000\n}\n"
}
def switchProxy(String c) {
    writeProxyTarget(c)
    dc('exec -T proxy caddy reload --config /etc/caddy/Caddyfile --adapter caddyfile')
    echo "proxy → ${c}"
}

// proxy를 거쳐 백엔드(:8080) · 프론트(:3000) · Tunnel 입구(:80)가 응답하는지 (각 최대 5번).
def verifyThroughProxy() {
    for (url in ['http://127.0.0.1:8080/actuator/health', 'http://127.0.0.1:3000/', 'http://127.0.0.1:80/']) {
        def ok = false
        for (int i = 0; i < 5 && !ok; i++) {
            ok = dcStatus("exec -T proxy wget -q -O /dev/null ${url}") == 0
            if (!ok) { sleep(time: 2, unit: 'SECONDS') }
        }
        if (!ok) { error("proxy를 거친 확인 실패: ${url}") }
    }
}

// 한 서비스를 새로 만들고 healthy까지 기다린다 (최대 3분). --no-deps: mysql을 다시 만들지 않게.
def startHealthy(String service, boolean recreate) {
    dc("up -d --no-build --no-deps ${recreate ? '--force-recreate ' : ''}--wait --wait-timeout 180 ${service}")
}

// 입구: mysql · proxy는 healthy까지 기다린다. cloudflared는 배포와 상관없이 떠 있기만 하면 된다 (Tunnel 연결은 Cloudflare 쪽 상태).
def startEntry() {
    dc('up -d --no-build --wait mysql proxy')
    dc('up -d --no-build cloudflared')
}

def readState(String name) {
    def path = "${env.DEPLOY}\\${name}"
    fileExists(path) ? readFile(file: path, encoding: 'UTF-8').trim() : ''
}
def writeState(String color, String tag) {
    writeFile file: "${env.DEPLOY}\\.active-color", text: color, encoding: 'UTF-8'
    writeFile file: "${env.DEPLOY}\\.last-tag", text: tag, encoding: 'UTF-8'
}

def toMinutes(String t) {
    def p = t.trim().split(':')
    Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1])
}

// .env.prod의 DEPLOY_BLOCKED_WINDOWS(예: 20:50-21:20,03:50-04:40) 안이면 멈춘다.
def assertDeployWindow() {
    def line = ''
    for (l in readFile(file: "${env.DEPLOY}\\.env.prod", encoding: 'UTF-8').split('\r?\n')) {
        if (l.startsWith('DEPLOY_BLOCKED_WINDOWS=')) { line = l }
    }
    if (!line) { return }
    def n = toMinutes(bat(returnStdout: true, script: '@powershell -NoProfile -Command "Get-Date -Format HH:mm"').trim())
    for (w in line.substring('DEPLOY_BLOCKED_WINDOWS='.length()).trim().split(',')) {
        def p = w.trim().split('-')
        def from = toMinutes(p[0]); def to = toMinutes(p[1])
        def inside = from <= to ? (n >= from && n < to) : (n >= from || n < to)
        if (inside) { error("배포 금지 시간입니다 (${w.trim()}, 정기 배치 · 정리 · 백업). 시간이 지난 뒤 다시 실행하세요.") }
    }
}

// backup.ps1 · restore.ps1 · deploy.ps1이 잡는 실행 잠금이 비어 있는지 (진행 중이면 멈춘다).
def assertNoOperation() {
    def status = bat(returnStatus: true, script: '@"%PWSH%" -NoProfile -Command "try { [IO.File]::Open((Join-Path $env:DEPLOY \'.operation.lock\'), \'OpenOrCreate\', \'ReadWrite\', \'None\').Dispose() } catch { exit 1 }"')
    if (status != 0) { error('다른 백업 · 복원 · 배포 작업이 진행 중입니다.') }
}

// 이번 · 대기 색 태그와 컨테이너가 쓰는 태그만 남기고 앱 이미지 삭제, 7일 지난 빌드 캐시 삭제. 실패는 경고만.
def removeOldImages(List keep) {
    def used = bat(returnStdout: true, script: '@docker ps --all --format "{{.Image}}"').trim().split('\r?\n') as List
    for (name in ['lotto-backend', 'lotto-frontend']) {
        def tags = bat(returnStdout: true, script: "@docker image ls ${name} --format \"{{.Tag}}\"").trim().split('\r?\n')
        for (t in tags) {
            def tag = t.trim()
            if (tag && tag != '<none>' && !keep.contains(tag) && !used.contains("${name}:${tag}".toString())) {
                if (bat(returnStatus: true, script: "@docker image rm ${name}:${tag}") != 0) { echo "경고: ${name}:${tag} 삭제 실패" }
            }
        }
    }
    if (bat(returnStatus: true, script: '@docker builder prune -f --filter "until=168h"') != 0) { echo '경고: 빌드 캐시 정리 실패' }
}

pipeline {
    agent any
    options {
        disableConcurrentBuilds()                       // 배포 두 개가 겹치지 않게
        buildDiscarder(logRotator(numToKeepStr: '60'))  // 빌드 기록 60개만
        timeout(time: 90, unit: 'MINUTES')              // 멈춘 빌드 방지. 넘기면 post가 전환 전 상태로 되돌린다
        timestamps()
    }
    parameters {
        // 폴링이 시작한 빌드는 첫 값(DEPLOY)으로 돈다.
        choice(name: 'ACTION', choices: ['DEPLOY', 'ROLLBACK', 'DETECT_ONLY'],
               description: 'DEPLOY: 백업 → 블루-그린 배포 / ROLLBACK: 멈춰 둔 직전 색으로 복귀(빌드 없음) / DETECT_ONLY: main 커밋만 기록(폴링 기준점)')
    }
    // 하루 한 번, 한국 시간 08:00~08:15 중 고정된 한 시각에 main 변경 확인 → 바뀌었으면 실행
    triggers {
        pollSCM('''TZ=Asia/Seoul
H(0-15) 8 * * *''')
    }
    environment {
        PWSH = 'C:\\Program Files\\PowerShell\\7\\pwsh.exe'
        REPO = 'C:\\lotto-service'
        DEPLOY = 'C:\\lotto-service\\deploy'
        PROJECT = 'lotto-prod'
        // 두 색 profile을 항상 켠다. 색 서비스는 항상 이름을 지정해 다룬다.
        DC = 'docker compose --project-directory C:\\lotto-service\\deploy --env-file C:\\lotto-service\\deploy\\.env.prod --env-file C:\\lotto-service\\deploy\\.env.secret -f C:\\lotto-service\\deploy\\compose.prod.yml --profile blue --profile green'
    }
    stages {
        // 운영 폴더를 main 최신으로 (compose · Caddyfile · backup.ps1이 이번 커밋 기준이 된다).
        stage('Sync') {
            when { expression { params.ACTION != 'DETECT_ONLY' } }
            steps {
                script {
                    env.LAST_STAGE = env.STAGE_NAME
                    if (bat(returnStdout: true, script: '@git -C "%REPO%" branch --show-current').trim() != 'main') {
                        error('운영 폴더(C:\\lotto-service)가 main 브랜치가 아닙니다.')
                    }
                }
                bat '''chcp 65001 >nul
git -C "%REPO%" pull --ff-only origin main'''
            }
        }
        // 배포 금지 시간 · 진행 중인 작업 확인, 운영 색 · 새 색 · 커밋 결정.
        stage('Plan') {
            when { expression { params.ACTION != 'DETECT_ONLY' } }
            steps {
                script {
                    env.LAST_STAGE = env.STAGE_NAME
                    assertDeployWindow()
                    assertNoOperation()
                    env.ACTIVE = readState('.active-color')          // '' = 블루-그린 전 구성(backend · frontend)
                    if (params.ACTION == 'ROLLBACK') {
                        if (!env.ACTIVE) { error('블루-그린 배포 기록(deploy/.active-color)이 없어 복귀할 색이 없습니다.') }
                        env.TARGET = otherColor(env.ACTIVE)
                        env.REVISION = colorTag(env.TARGET)
                        if (!env.REVISION) { error("복귀할 ${env.TARGET} 컨테이너가 없습니다.") }
                    } else {
                        env.TARGET = otherColor(env.ACTIVE ?: 'green')   // 첫 전환은 blue
                        env.REVISION = bat(returnStdout: true, script: '@git -C "%REPO%" rev-parse HEAD').trim()
                    }
                    env.SUMMARY = "${env.ACTIVE ?: '이전 구성'} → ${env.TARGET} (${env.REVISION.substring(0, 7)})"
                    echo "${params.ACTION}: ${env.SUMMARY}"
                }
            }
        }
        // 실패하면 아래 단계는 실행되지 않는다 (백업 없이 배포 금지).
        stage('Backup') {
            when { expression { params.ACTION == 'DEPLOY' } }
            steps {
                script { env.LAST_STAGE = env.STAGE_NAME }
                bat '''chcp 65001 >nul
"%PWSH%" -NoProfile -File "%DEPLOY%\\backup.ps1"'''
            }
        }
        // 쉬는 색 이미지 빌드 — 운영은 그대로.
        stage('Build') {
            when { expression { params.ACTION == 'DEPLOY' } }
            steps {
                script {
                    env.LAST_STAGE = env.STAGE_NAME
                    withEnv(["IMAGE_TAG_${env.TARGET.toUpperCase()}=${env.REVISION}"]) {
                        dc("build ${colorServices(env.TARGET)}")
                    }
                }
            }
        }
        // 쉬는 색 컨테이너 생성 → backend healthy → frontend healthy (각 최대 3분) — 운영은 그대로.
        // 백엔드가 뜨면서 Flyway가 스키마를 바꾼다 (Backup 단계가 먼저 백업).
        // ROLLBACK은 멈춰 둔 컨테이너를 같은 태그로 다시 켠다 (다시 만들지 않음).
        stage('Start') {
            when { expression { params.ACTION in ['DEPLOY', 'ROLLBACK'] } }
            steps {
                script {
                    env.LAST_STAGE = env.STAGE_NAME
                    dc('up -d --no-build --wait mysql')
                    env.TARGET_STARTED = 'true'
                    withEnv(["IMAGE_TAG_${env.TARGET.toUpperCase()}=${env.REVISION}"]) {
                        def recreate = params.ACTION == 'DEPLOY'
                        startHealthy("backend-${env.TARGET}", recreate)
                        startHealthy("frontend-${env.TARGET}", recreate)
                    }
                }
            }
        }
        // proxy를 새 색으로 → proxy를 거쳐 확인. 확인 실패면 post가 기존 색으로 되돌린다.
        stage('Switch') {
            when { expression { params.ACTION in ['DEPLOY', 'ROLLBACK'] } }
            steps {
                script {
                    env.LAST_STAGE = env.STAGE_NAME
                    if (env.ACTIVE) {
                        startEntry()   // 입구가 떠 있는지 (설정이 바뀌었으면 다시 만든다)
                        env.SWITCHED = 'true'
                        switchProxy(env.TARGET)
                    } else {
                        // 첫 블루-그린: 이전 구성(backend · frontend)이 127.0.0.1:8080 · 3000을 잡고 있어 proxy보다 먼저 지운다 (약 1.5초 끊김, 한 번뿐).
                        writeProxyTarget(env.TARGET)
                        def project = env.COMPOSE_PROJECT_NAME ?: env.PROJECT
                        def legacy = []
                        for (svc in ['backend', 'frontend']) {
                            for (id in bat(returnStdout: true, script: "@docker ps --all --quiet --filter label=com.docker.compose.project=${project} --filter label=com.docker.compose.service=${svc}").trim().split('\r?\n')) {
                                if (id.trim()) { legacy.add(id.trim()) }
                            }
                        }
                        env.SWITCHED = 'true'
                        env.LEGACY_REMOVED = legacy ? 'true' : ''
                        if (legacy) { bat "@docker rm --force ${legacy.join(' ')}" }
                        startEntry()
                    }
                    verifyThroughProxy()
                }
            }
        }
        // 기록 → 기존 색은 지우지 않고 멈춰 둔다(복귀용) → 오래된 이미지 정리.
        stage('Finish') {
            when { expression { params.ACTION in ['DEPLOY', 'ROLLBACK'] } }
            steps {
                script {
                    env.LAST_STAGE = env.STAGE_NAME
                    writeState(env.TARGET, env.REVISION)
                    env.FINISHED = 'true'
                    if (env.ACTIVE && dcStatus("stop ${colorServices(env.ACTIVE)}") != 0) {
                        echo "경고: ${env.ACTIVE} 정지 실패 (운영은 ${env.TARGET})"
                    }
                    if (params.ACTION == 'DEPLOY') {
                        removeOldImages([env.REVISION, env.ACTIVE ? colorTag(env.ACTIVE) : ''])
                    }
                    echo "완료: ${env.SUMMARY}"
                }
            }
        }
    }
    post {
        always {
            script {
                def result = currentBuild.currentResult
                def state = ''
                // 실패 · 중단(timeout): 새 색으로 끝까지 가지 못했으면 운영을 기존 색으로 돌려놓는다.
                if (result != 'SUCCESS' && env.TARGET_STARTED && !env.FINISHED) {
                    if (env.SWITCHED && env.ACTIVE) {
                        try { switchProxy(env.ACTIVE) } catch (e) { echo "proxy 되돌리기 실패: ${e}" }
                    }
                    if (env.LEGACY_REMOVED) {
                        state = '첫 블루-그린 전환 중 실패 — 이전 구성을 지운 뒤라 서비스가 끊겼을 수 있음. 수동 확인 (JENKINS §7-3)'
                    } else if (params.ACTION == 'DEPLOY') {
                        echo "── ${env.TARGET} 마지막 로그 (삭제 전) ──"
                        dcStatus("logs --no-color --tail 80 ${colorServices(env.TARGET)}")
                        // 대기 색으로 남기지 않는다: ROLLBACK이 고장 난 버전으로 되돌리게 된다.
                        dcStatus("rm --stop --force ${colorServices(env.TARGET)}")
                        state = "운영은 기존 버전 그대로 (${env.ACTIVE ?: '이전 구성'})"
                    } else {
                        dcStatus("stop ${colorServices(env.TARGET)}")
                        state = "운영 색 그대로 (${env.ACTIVE})"
                    }
                }

                // Slack 알림. 웹훅은 deploy/.env.secret의 SLACK_WEBHOOK_URL (Jenkins에 비밀값을 두지 않는다). 전송 실패는 결과를 바꾸지 않는다.
                def icon = result == 'SUCCESS' ? ':white_check_mark:' : (result == 'ABORTED' ? ':warning:' : ':x:')
                def cause = currentBuild.getBuildCauses('hudson.triggers.SCMTrigger$SCMTriggerCause') ? '폴링' : '수동'
                def text = "${icon} [lotto] Jenkins ${env.JOB_NAME} #${env.BUILD_NUMBER} ${result}\n" +
                           "• ${params.ACTION} · ${cause} · ${env.SUMMARY ?: 'main ' + (env.GIT_COMMIT ? env.GIT_COMMIT.substring(0, 7) : '-')} · ${currentBuild.durationString.replace(' and counting', '')}"
                if (result != 'SUCCESS') {
                    text += "\n• 멈춘 단계: ${env.LAST_STAGE ?: '-'} (로그: ${env.BUILD_URL}console)"
                    if (state) { text += "\n• ${state}" }
                }
                withEnv(["SLACK_TEXT=${text}"]) {
                    def status = bat(returnStatus: true, script: '''@chcp 65001 >nul
@"%PWSH%" -NoProfile -Command ". (Join-Path $env:DEPLOY 'common.ps1'); $u = Get-LottoSetting 'SLACK_WEBHOOK_URL' '.env.secret'; if (-not $u) { Write-Output 'SLACK_WEBHOOK_URL 없음, 알림 건너뜀'; exit 0 }; $ProgressPreference = 'SilentlyContinue'; Invoke-RestMethod -Uri $u -Method Post -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes((@{ text = $env:SLACK_TEXT } | ConvertTo-Json -Compress))) -TimeoutSec 10 -MaximumRedirection 0 | Out-Null; Write-Output 'Slack 알림 전송'"''')
                    if (status != 0) { echo 'Slack 알림 전송 실패 (빌드 결과에는 영향 없음)' }
                }
            }
        }
    }
}
