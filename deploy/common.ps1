#requires -Version 7

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
# 두 색(blue · green) profile을 항상 켠다 → ps · stop · start가 두 색 컨테이너를 모두 본다.
# 색 서비스는 이름을 지정해서만 올린다 (서비스 이름 없는 `up`은 두 색을 모두 띄우므로 쓰지 않는다).
$compose = @(
    'compose', '--project-directory', $PSScriptRoot,
    '--env-file', (Join-Path $PSScriptRoot '.env.prod'),
    '--env-file', (Join-Path $PSScriptRoot '.env.secret'),
    '-f', (Join-Path $PSScriptRoot 'compose.prod.yml'),
    '--profile', 'blue', '--profile', 'green'
)
$lottoColors = @('blue', 'green')
$activeColorFile = Join-Path $PSScriptRoot '.active-color'
$proxyTargetFile = Join-Path $PSScriptRoot 'proxy/active.caddy'

function Enter-LottoOperation {
    try {
        [IO.File]::Open((Join-Path $PSScriptRoot '.operation.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
    } catch [IO.IOException] {
        throw '다른 배포, 백업 또는 복원 작업이 진행 중이거나 잠금 파일을 열 수 없습니다.'
    }
}

function Get-LottoSetting([string]$Name, [string]$File) {
    $value = [Environment]::GetEnvironmentVariable($Name)
    if ($null -ne $value) {
        return $value
    }
    $path = Join-Path $PSScriptRoot $File
    if (Test-Path -LiteralPath $path -PathType Leaf) {
        foreach ($line in [IO.File]::ReadLines($path)) {
            if ($line.StartsWith("$Name=")) {
                $value = $line.Substring($Name.Length + 1).Trim()
                if ($value.StartsWith("'") -and $value.EndsWith("'") -and $value.Length -ge 2) {
                    return $value.Substring(1, $value.Length - 2)
                }
                return $value
            }
        }
    }
}

function Get-LottoBackupDirectory {
    $directory = Get-LottoSetting 'BACKUP_DIR' '.env.prod'
    if ([string]::IsNullOrWhiteSpace($directory)) {
        throw 'BACKUP_DIR를 설정하세요.'
    }
    [IO.Path]::GetFullPath($directory, $PSScriptRoot)
}

function Wait-LottoHealth([string[]]$Services) {
    $timer = [Diagnostics.Stopwatch]::StartNew()
    while ($timer.Elapsed.TotalSeconds -lt 180) {
        $rows = & docker @compose ps --all --format json @Services
        if ($LASTEXITCODE -ne 0) {
            throw '컨테이너 상태를 조회하지 못했습니다.'
        }
        $healthy = @(
            foreach ($row in $rows) {
                ConvertFrom-Json -InputObject $row | Where-Object {
                    $_.State -eq 'running' -and $_.Health -eq 'healthy'
                } | ForEach-Object Service
            }
        )
        if (@($Services | Where-Object { $_ -notin $healthy }).Count -eq 0) {
            return
        }
        Start-Sleep -Seconds 2
    }
    throw "3분 내 healthy 상태에 도달하지 못했습니다. ($($Services -join ', '))"
}

function New-LottoContainerFile {
    $path = & docker @compose exec -T mysql mktemp
    if ($LASTEXITCODE -ne 0) {
        throw 'MySQL 컨테이너에 임시 파일을 만들 수 없습니다.'
    }
    $path
}

# ── 블루-그린 (T-029) ───────────────────────────────────────────────

# 파일을 임시 이름으로 쓴 뒤 바꿔치기한다 (중간에 끊겨도 반쯤 쓴 파일이 남지 않게).
function Set-LottoFile([string]$Path, [string]$Value) {
    $pending = "$Path.tmp"
    [IO.File]::WriteAllText($pending, $Value, [Text.UTF8Encoding]::new($false))
    [IO.File]::Move($pending, $Path, $true)
}

# 운영 중인 색. 블루-그린 전환 전(첫 배포)이면 $null.
function Get-LottoActiveColor {
    if (-not (Test-Path -LiteralPath $activeColorFile -PathType Leaf)) {
        return $null
    }
    $color = (Get-Content -LiteralPath $activeColorFile -Raw).Trim()
    if ($color -cnotin $lottoColors) {
        throw "deploy/.active-color 값이 올바르지 않습니다 ($color)."
    }
    $color
}

function Get-LottoOtherColor([string]$Color) {
    if ($Color -eq 'blue') { 'green' } else { 'blue' }
}

function Get-LottoColorServices([string]$Color) {
    @("backend-$Color", "frontend-$Color")
}

# 그 색 백엔드 컨테이너가 쓰는 이미지 태그(커밋 해시). 컨테이너가 없으면 $null.
function Get-LottoColorTag([string]$Color) {
    $rows = & docker @compose ps --all --format json "backend-$Color"
    if ($LASTEXITCODE -ne 0) { throw '컨테이너 상태를 조회하지 못했습니다.' }
    foreach ($row in $rows) {
        $image = (ConvertFrom-Json -InputObject $row).Image
        if ($image -match '^lotto-backend:([0-9a-f]{40})$') {
            return $Matches[1]
        }
    }
    $null
}

# proxy가 연결할 색을 파일로 쓴다. proxy가 떠 있으면 Switch-LottoProxy로 반영한다.
function Write-LottoProxyTarget([string]$Color) {
    if ($Color -cnotin $lottoColors) { throw "알 수 없는 색: $Color" }
    $lines = @(
        "# deploy.ps1이 만든다. 직접 고치지 않는다 (T-029). 운영 색: $Color",
        '(backend_upstream) {',
        "`treverse_proxy backend-${Color}:8080",
        '}',
        '(frontend_upstream) {',
        "`treverse_proxy frontend-${Color}:3000",
        '}',
        ''
    )
    Set-LottoFile $proxyTargetFile ($lines -join "`n")
}

# 연결 대상을 바꾸고 Caddy를 다시 읽힌다. 컨테이너를 다시 만들지 않아 기존 연결이 끊기지 않는다.
function Switch-LottoProxy([string]$Color) {
    Write-LottoProxyTarget $Color
    & docker @compose exec -T proxy caddy reload --config /etc/caddy/Caddyfile --adapter caddyfile
    if ($LASTEXITCODE -ne 0) { throw "proxy를 $Color 쪽으로 전환하지 못했습니다." }
}

# proxy를 거쳐 백엔드 · 프론트가 실제로 응답하는지 본다 (전환 직후 확인용).
function Test-LottoThroughProxy {
    # :8080 = 백엔드, :3000 · :80 = 프론트 (:80은 Cloudflare Tunnel 입구)
    foreach ($url in 'http://127.0.0.1:8080/actuator/health', 'http://127.0.0.1:3000/', 'http://127.0.0.1:80/') {
        $ok = $false
        foreach ($attempt in 1..5) {
            & docker @compose exec -T proxy wget -q -O /dev/null $url 2>$null
            if ($LASTEXITCODE -eq 0) { $ok = $true; break }
            Start-Sleep -Seconds 2
        }
        if (-not $ok) { throw "proxy를 거친 확인 실패: $url" }
    }
}

# DEPLOY_BLOCKED_WINDOWS(예: 20:50-21:20,03:50-04:40, 이 PC 시간 기준) 안이면 배포 · 복귀를 거부한다.
function Assert-LottoDeployWindow {
    $windows = Get-LottoSetting 'DEPLOY_BLOCKED_WINDOWS' '.env.prod'
    if ([string]::IsNullOrWhiteSpace($windows)) { return }
    $now = (Get-Date).TimeOfDay
    foreach ($window in $windows.Split(',', [StringSplitOptions]::RemoveEmptyEntries)) {
        $parts = $window.Trim().Split('-')
        if ($parts.Count -ne 2) { throw "DEPLOY_BLOCKED_WINDOWS 형식이 올바르지 않습니다 ($window)." }
        $from = [TimeSpan]::Parse($parts[0])
        $to = [TimeSpan]::Parse($parts[1])
        $inside = if ($from -le $to) { $now -ge $from -and $now -lt $to } else { $now -ge $from -or $now -lt $to }
        if ($inside) {
            throw "배포 금지 시간입니다 ($($window.Trim()), 정기 배치 · 정리). 시간이 지난 뒤 다시 실행하세요."
        }
    }
}

# 백엔드를 멈췄다 켜야 하는 작업(복원)이 다룰 서비스: 운영 색 백엔드. 기록이 없으면(빈 환경) blue.
function Get-LottoBackendService {
    $color = Get-LottoActiveColor
    if (-not $color) { $color = 'blue' }
    "backend-$color"
}
