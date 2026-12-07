#requires -Version 7

. (Join-Path $PSScriptRoot 'common.ps1')

$lock = Enter-LottoOperation
$remote = $null
$staging = $null
try {
    $directory = Get-LottoBackupDirectory
    [IO.Directory]::CreateDirectory($directory) | Out-Null
    $target = Join-Path $directory "lotto-$(Get-Date -Format 'yyyyMMdd-HHmm').sql.gz"
    if (Test-Path -LiteralPath $target) {
        throw '같은 시각 이름의 백업이 이미 있습니다.'
    }
    $staging = "$target.$PID.part"
    $remote = New-LottoContainerFile
    $dump = 'export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"; mysqldump --user=root --single-transaction --routines --set-gtid-purged=OFF "$MYSQL_DATABASE" | gzip > "$1"'
    & docker @compose exec -T mysql bash -o pipefail -c $dump backup $remote 2>$null
    if ($LASTEXITCODE -ne 0) { throw 'MySQL 덤프 또는 gzip 압축에 실패했습니다.' }

    & docker @compose cp "mysql:$remote" $staging
    if ($LASTEXITCODE -ne 0) { throw '백업을 호스트로 복사하지 못했습니다.' }
    [IO.File]::Move($staging, $target)

    $cutoff = (Get-Date).AddDays(-30)
    Get-ChildItem -LiteralPath $directory -File -Filter 'lotto-*.sql.gz' |
        Where-Object { $_.Name -match '^lotto-[0-9]{8}-[0-9]{4}\.sql\.gz$' -and $_.LastWriteTime -lt $cutoff } |
        Remove-Item
    Write-Output "백업 완료 ($target)"
} finally {
    try {
        if ($remote) { & docker @compose exec -T mysql rm -f -- $remote 2>$null | Out-Null }
        if ($staging -and (Test-Path -LiteralPath $staging)) { Remove-Item -LiteralPath $staging }
    } finally {
        $lock.Dispose()
    }
}
