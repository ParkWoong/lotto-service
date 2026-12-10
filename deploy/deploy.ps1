#requires -Version 7

# 블루-그린 배포 — 예비 수단 (T-029, U-18). 평소 배포는 Jenkins `lotto-deploy`의 `Jenkinsfile` 파이프라인이 직접 한다.
# Jenkins가 고장 났을 때 같은 흐름을 이 스크립트로 실행한다. 흐름을 바꾸면 `Jenkinsfile`과 함께 고친다.
#   배포: pwsh -File deploy/deploy.ps1            쉬는 색에 main 최신을 띄워 검증 → proxy 전환 → 기존 색 정지
#   복귀: pwsh -File deploy/deploy.ps1 -Rollback  멈춰 둔 직전 색을 다시 켜고 proxy를 되돌린다 (빌드 없음, 약 1분, 무중단)
param([switch]$Rollback)

. (Join-Path $PSScriptRoot 'common.ps1')

function Send-LottoDeployFailure([string]$Message) {
    try {
        $url = Get-LottoSetting 'SLACK_WEBHOOK_URL' '.env.secret'
        if ($url) {
            $ProgressPreference = 'SilentlyContinue'
            Invoke-RestMethod -Uri $url -Method Post -ContentType 'application/json; charset=utf-8' `
                -Body (@{ text = $Message } | ConvertTo-Json -Compress) -TimeoutSec 10 `
                -MaximumRedirection 0 -Verbose:$false -Debug:$false | Out-Null
        }
    } catch {
        Write-Warning 'Slack 배포 실패 알림을 전송하지 못했습니다.'
    }
}

# 운영 색 · 대기 색(복귀용)과 컨테이너가 쓰는 태그만 남기고 앱 이미지를 지운다. 정리 실패는 배포 결과에 영향을 주지 않는다.
function Remove-LottoOldImages([string[]]$Keep) {
    try {
        $used = & docker ps --all --format '{{.Image}}'
        if ($LASTEXITCODE -ne 0) { throw '컨테이너 목록 조회 실패' }
        foreach ($name in 'lotto-backend', 'lotto-frontend') {
            $inUse = @($used | Where-Object { $_ -like "${name}:*" } | ForEach-Object { $_.Split(':', 2)[1] })
            $tags = & docker image ls $name --format '{{.Tag}}'
            if ($LASTEXITCODE -ne 0) { throw "$name 이미지 목록 조회 실패" }
            foreach ($tag in $tags | Where-Object { $_ -ne '<none>' -and $_ -notin $Keep -and $_ -notin $inUse }) {
                & docker image rm "${name}:$tag" | Out-Null
                if ($LASTEXITCODE -ne 0) { Write-Warning "${name}:$tag 삭제 실패 (사용 중일 수 있음)" }
            }
        }
        # 빌드 캐시(gradle · npm 단계)는 7일 지난 것만 지운다.
        & docker builder prune -f --filter 'until=168h' | Out-Null
        if ($LASTEXITCODE -ne 0) { Write-Warning '빌드 캐시 정리 실패' }
    } catch {
        Write-Warning "오래된 이미지 정리 실패: $($_.Exception.Message)"
    }
}

# 실패한 새 색을 지운다. 지우면 로그도 사라지므로 마지막 로그를 먼저 출력한다 (Jenkins Console에 남는다).
# 대기 색으로 남겨 두지 않는 이유: -Rollback이 고장 난 버전으로 되돌리게 된다.
function Remove-LottoColor([string]$Color) {
    Write-Output "── $Color 마지막 로그 (삭제 전) ──"
    & docker @compose logs --no-color --tail 80 @(Get-LottoColorServices $Color) 2>&1 | Out-Host
    & docker @compose rm --stop --force @(Get-LottoColorServices $Color) | Out-Null
    if ($LASTEXITCODE -ne 0) { Write-Warning "$Color 컨테이너 정리 실패" }
}

# proxy · cloudflared는 이번 배포와 상관없이 떠 있어야 한다. 설정이 바뀌었으면 Compose가 다시 만든다.
function Start-LottoEntry {
    & docker @compose up -d --no-build mysql proxy cloudflared
    if ($LASTEXITCODE -ne 0) { throw 'mysql · proxy · cloudflared 시작에 실패했습니다.' }
    $entry = @('mysql', 'proxy')
    if (Get-LottoSetting 'CLOUDFLARE_TUNNEL_TOKEN' '.env.secret') { $entry += 'cloudflared' }
    Wait-LottoHealth $entry
}

# 블루-그린 전 구성(서비스 이름 backend · frontend)의 컨테이너. 첫 블루-그린 배포 때 한 번 지운다.
function Get-LottoLegacyContainers {
    $project = (& docker @compose config --format json | ConvertFrom-Json).name
    if ($LASTEXITCODE -ne 0 -or -not $project) { throw 'Compose 프로젝트 이름을 확인하지 못했습니다.' }
    foreach ($service in 'backend', 'frontend') {
        & docker ps --all --quiet --filter "label=com.docker.compose.project=$project" --filter "label=com.docker.compose.service=$service"
        if ($LASTEXITCODE -ne 0) { throw '이전 구성 컨테이너를 조회하지 못했습니다.' }
    }
}

function Set-LottoRelease([string]$Color, [string]$Tag) {
    Set-LottoFile $activeColorFile $Color
    Set-LottoFile (Join-Path $PSScriptRoot '.last-tag') $Tag
}

function Invoke-LottoRollback {
    $active = Get-LottoActiveColor
    if (-not $active) { throw '블루-그린 배포 기록(deploy/.active-color)이 없어 복귀할 색이 없습니다.' }
    $standby = Get-LottoOtherColor $active
    $tag = Get-LottoColorTag $standby
    if (-not $tag) { throw "복귀할 $standby 컨테이너가 없습니다." }
    Write-Output "복귀: $active → $standby ($tag)"

    # compose start는 컨테이너를 다시 만들지 않는다 → 멈춰 둔 그 버전 그대로 켜진다.
    & docker @compose start @(Get-LottoColorServices $standby)
    if ($LASTEXITCODE -ne 0) { throw "$standby 컨테이너 시작에 실패했습니다." }
    Wait-LottoHealth (Get-LottoColorServices $standby)
    Switch-LottoProxy $standby
    try {
        Test-LottoThroughProxy
    } catch {
        Switch-LottoProxy $active
        throw
    }
    Set-LottoRelease $standby $tag
    & docker @compose stop @(Get-LottoColorServices $active)
    if ($LASTEXITCODE -ne 0) { Write-Warning "$active 컨테이너 정지 실패 (운영은 $standby)" }
    Write-Output "복귀 완료 ($standby, $tag)"
}

function Invoke-LottoDeploy {
    $repo = Split-Path -Parent $PSScriptRoot
    $branch = & git -C $repo branch --show-current
    if ($LASTEXITCODE -ne 0 -or $branch -cne 'main') {
        throw '운영 배포는 main 브랜치에서만 실행할 수 있습니다.'
    }
    & git -C $repo pull --ff-only origin main
    if ($LASTEXITCODE -ne 0) { throw 'git pull에 실패했습니다.' }
    $revision = & git -C $repo rev-parse HEAD
    if ($LASTEXITCODE -ne 0 -or $revision -cnotmatch '^[0-9a-f]{40}$') {
        throw '배포할 커밋 해시를 확인하지 못했습니다.'
    }
    $script:revision = $revision

    $active = Get-LottoActiveColor
    $target = Get-LottoOtherColor $active
    Write-Output "배포: $(if ($active) { $active } else { '이전 구성' }) → $target ($revision)"

    # 1. 빌드 — 운영은 그대로
    Set-Item "Env:IMAGE_TAG_$($target.ToUpper())" $revision
    & docker @compose build @(Get-LottoColorServices $target)
    if ($LASTEXITCODE -ne 0) { throw '이미지 빌드에 실패했습니다.' }

    # 2. 쉬는 색에 새 버전 — 운영은 그대로. 백엔드가 뜨면서 Flyway가 스키마를 바꾼다 (Jenkins Backup 단계가 먼저 백업).
    & docker @compose up -d --no-build mysql
    if ($LASTEXITCODE -ne 0) { throw 'mysql 시작에 실패했습니다.' }
    # --no-deps: --force-recreate가 의존 서비스(mysql)까지 다시 만들지 않게. 백엔드 → 프론트 순서로 직접 기다린다.
    $script:targetStarted = $target
    foreach ($service in Get-LottoColorServices $target) {
        & docker @compose up -d --no-build --no-deps --force-recreate $service
        if ($LASTEXITCODE -ne 0) { throw "$service 컨테이너 시작에 실패했습니다." }
        Wait-LottoHealth @($service)
    }

    # 3. 전환
    if ($active) {
        Start-LottoEntry
        Switch-LottoProxy $target
        try {
            Test-LottoThroughProxy
        } catch {
            Switch-LottoProxy $active
            throw
        }
    } else {
        # 첫 블루-그린 배포: 이전 구성(backend · frontend)이 127.0.0.1:8080 · 3000을 잡고 있어 proxy보다 먼저 지운다.
        # 이 사이 수 초는 끊긴다 (한 번뿐). 새 색은 위에서 healthy를 확인했다.
        Write-LottoProxyTarget $target
        $legacy = @(Get-LottoLegacyContainers)
        $script:legacyRemoved = $legacy.Count -gt 0
        if ($legacy.Count -gt 0) {
            & docker rm --force @legacy | Out-Null
            if ($LASTEXITCODE -ne 0) { throw '이전 구성 컨테이너를 지우지 못했습니다.' }
        }
        Start-LottoEntry
        Test-LottoThroughProxy
    }
    $script:switched = $true
    Set-LottoRelease $target $revision

    # 4. 기존 색은 지우지 않고 멈춰 둔다 → -Rollback으로 바로 되돌릴 수 있다.
    if ($active) {
        & docker @compose stop @(Get-LottoColorServices $active)
        if ($LASTEXITCODE -ne 0) { Write-Warning "$active 컨테이너 정지 실패 (운영은 $target)" }
    }
    Write-Output "배포 완료 ($target, $revision)"
    Remove-LottoOldImages @($revision, $(if ($active) { Get-LottoColorTag $active }))
}

$lock = Enter-LottoOperation
$originalTags = @{ BLUE = $env:IMAGE_TAG_BLUE; GREEN = $env:IMAGE_TAG_GREEN }
$revision = $null
$targetStarted = $null
$switched = $false
$legacyRemoved = $false
try {
    Assert-LottoDeployWindow
    if ($Rollback) {
        try {
            Invoke-LottoRollback
        } catch {
            Send-LottoDeployFailure "로또 서비스 복귀 실패. $($_.Exception.Message) 운영 색은 그대로($(Get-LottoActiveColor))."
            throw
        }
    } else {
        try {
            Invoke-LottoDeploy
        } catch {
            $failure = $_
            $state = '운영은 기존 버전 그대로 (새 버전으로 전환하지 않음)'
            if ($legacyRemoved -and -not $switched) {
                $state = '첫 블루-그린 전환 중 실패 — 이전 구성 컨테이너를 지운 뒤라 서비스가 끊겼을 수 있음. 수동 확인 필요 (docs/JENKINS.md §7-3)'
            } elseif ($targetStarted -and -not $switched) {
                Remove-LottoColor $targetStarted
            }
            Send-LottoDeployFailure "로또 서비스 배포 실패 ($revision). $($failure.Exception.Message) $state"
            throw "배포 실패. $($failure.Exception.Message) $state"
        }
    }
} finally {
    $env:IMAGE_TAG_BLUE = $originalTags.BLUE
    $env:IMAGE_TAG_GREEN = $originalTags.GREEN
    $lock.Dispose()
}
