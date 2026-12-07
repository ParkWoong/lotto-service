#requires -Version 7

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

$repo = Split-Path -Parent $PSScriptRoot
$tagFile = Join-Path $PSScriptRoot '.last-tag'
$pendingTagFile = "$tagFile.tmp"
$services = @('mysql', 'backend', 'frontend', 'cloudflared')
$lock = Enter-LottoOperation
$originalTag = $env:IMAGE_TAG
$startedUpdate = $false
$revision = $null
$previous = $null

try {
    $branch = & git -C $repo branch --show-current
    if ($LASTEXITCODE -ne 0 -or $branch -cne 'main') {
        throw '운영 배포는 main 브랜치에서만 실행할 수 있습니다.'
    }
    if (Test-Path -LiteralPath $tagFile -PathType Leaf) {
        $previous = (Get-Content -LiteralPath $tagFile -Raw).Trim()
        if ($previous -cnotmatch '^[0-9a-f]{40}$') {
            throw 'deploy/.last-tag의 커밋 해시가 올바르지 않습니다.'
        }
    }

    & git -C $repo pull --ff-only origin main
    if ($LASTEXITCODE -ne 0) { throw 'git pull에 실패했습니다.' }
    $revision = & git -C $repo rev-parse HEAD
    if ($LASTEXITCODE -ne 0 -or $revision -cnotmatch '^[0-9a-f]{40}$') {
        throw '배포할 커밋 해시를 확인하지 못했습니다.'
    }

    $env:IMAGE_TAG = $revision
    & docker @compose build backend frontend
    if ($LASTEXITCODE -ne 0) { throw '이미지 빌드에 실패했습니다.' }

    $startedUpdate = $true
    & docker @compose up -d --no-build
    if ($LASTEXITCODE -ne 0) { throw '운영 컨테이너 시작에 실패했습니다.' }
    Wait-LottoHealth $services
    Set-Content -LiteralPath $pendingTagFile -Value $revision
    [IO.File]::Move($pendingTagFile, $tagFile, $true)
    Write-Output "배포 완료 ($revision)"
} catch {
    $failure = $_
    $rollback = '운영 컨테이너 갱신 전 실패'
    if ($startedUpdate -and $previous -and $previous -ne $revision) {
        try {
            $env:IMAGE_TAG = $previous
            & docker @compose up -d --no-build --pull never
            if ($LASTEXITCODE -ne 0) { throw '이전 이미지 시작 실패' }
            Wait-LottoHealth $services
            $rollback = "직전 정상 이미지로 복귀 완료 ($previous)"
        } catch {
            $rollback = "직전 정상 이미지로 복귀 실패 ($previous)"
        }
    } elseif ($startedUpdate) {
        $rollback = '복귀할 별도 이미지 태그가 없습니다.'
    }
    Send-LottoDeployFailure "로또 서비스 배포 실패 ($revision). $rollback"
    throw "배포 실패. $($failure.Exception.Message) $rollback"
} finally {
    $env:IMAGE_TAG = $originalTag
    $lock.Dispose()
}
