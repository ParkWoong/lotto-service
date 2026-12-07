#requires -Version 7

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$compose = @(
    'compose', '--project-directory', $PSScriptRoot,
    '--env-file', (Join-Path $PSScriptRoot '.env.prod'),
    '--env-file', (Join-Path $PSScriptRoot '.env.secret'),
    '-f', (Join-Path $PSScriptRoot 'compose.prod.yml')
)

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
