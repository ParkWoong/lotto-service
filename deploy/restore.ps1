#requires -Version 7

param([string]$BackupFile)

. (Join-Path $PSScriptRoot 'common.ps1')

$lock = Enter-LottoOperation
# 블루-그린(T-029)이면 운영 색 백엔드(backend-blue · backend-green), 전이면 backend
$backend = Get-LottoBackendService
$remote = $null
$resumeBackend = $false
try {
    if (-not $BackupFile) {
        $latest = Get-ChildItem -LiteralPath (Get-LottoBackupDirectory) -File -Filter 'lotto-*.sql.gz' |
            Where-Object Name -Match '^lotto-[0-9]{8}-[0-9]{4}\.sql\.gz$' |
            Sort-Object Name -Descending | Select-Object -First 1
        if (-not $latest) { throw '복원할 백업이 없습니다.' }
        $BackupFile = $latest.FullName
    }
    $archive = Get-Item -LiteralPath $BackupFile
    if ($archive.PSIsContainer) { throw 'gzip 백업 파일을 지정하세요.' }

    $remote = New-LottoContainerFile
    & docker @compose cp $archive.FullName "mysql:$remote"
    if ($LASTEXITCODE -ne 0) { throw '복원 파일 복사에 실패했습니다.' }
    & docker @compose exec -T mysql gzip -t -- $remote
    if ($LASTEXITCODE -ne 0) { throw 'gzip 백업 검증에 실패했습니다.' }

    $running = & docker @compose ps --status running --services $backend
    if ($LASTEXITCODE -ne 0) { throw '백엔드 상태를 확인하지 못했습니다.' }
    & docker @compose stop $backend
    if ($LASTEXITCODE -ne 0) { throw '백엔드 정지에 실패했습니다.' }
    $resumeBackend = $backend -in $running

    $queries = @'
SELECT CONCAT('SELECT COUNT(*) FROM ', CHAR(96), REPLACE(TABLE_NAME, CHAR(96), CONCAT(CHAR(96), CHAR(96))), CHAR(96), ';')
FROM information_schema.TABLES
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE';
'@
    $countRows = 'export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"; mysql --user=root --batch --raw --skip-column-names "$MYSQL_DATABASE" | mysql --user=root --batch --skip-column-names "$MYSQL_DATABASE"'
    $counts = $queries | & docker @compose exec -T mysql bash -o pipefail -c $countRows 2>$null
    if ($LASTEXITCODE -ne 0) { throw '테이블 행 수를 확인하지 못했습니다.' }
    if ($null -ne $counts -and @($counts | Where-Object { $_ -ne '0' }).Count -gt 0) {
        throw '데이터가 있는 DB에는 복원할 수 없습니다.'
    }

    $resumeBackend = $false
    $import = 'export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"; gzip -dc -- "$1" | mysql --binary-mode --user=root "$MYSQL_DATABASE"'
    & docker @compose exec -T mysql bash -o pipefail -c $import restore $remote 2>$null
    if ($LASTEXITCODE -ne 0) {
        throw 'SQL 복원에 실패했습니다. 백엔드는 정지 상태로 두었습니다.'
    }

    # compose start는 새 태그를 사용해 기존 백엔드를 재생성하지 않는다.
    $existing = & docker @compose ps --all --services $backend
    if ($LASTEXITCODE -ne 0) { throw '백엔드 컨테이너를 확인하지 못했습니다.' }
    if ($backend -in $existing) {
        & docker @compose start $backend
    } else {
        # 컨테이너가 없으면 deploy/.last-tag(운영 커밋)의 이미지로 만든다.
        $tag = (Get-Content -LiteralPath (Join-Path $PSScriptRoot '.last-tag') -Raw).Trim()
        Set-Item "Env:IMAGE_TAG_$($backend.Split('-')[1].ToUpper())" $tag
        & docker @compose up -d --no-build --no-deps $backend
    }
    if ($LASTEXITCODE -ne 0) { throw '복원 후 백엔드 시작에 실패했습니다.' }
    Wait-LottoHealth @($backend)
    Write-Output "복원 완료 ($($archive.FullName))"
} finally {
    try {
        if ($resumeBackend) {
            & docker @compose start $backend
            if ($LASTEXITCODE -ne 0) { Write-Warning '기존 백엔드를 다시 시작하지 못했습니다.' }
        }
        if ($remote) { & docker @compose exec -T mysql rm -f -- $remote 2>$null | Out-Null }
    } finally {
        $lock.Dispose()
    }
}
