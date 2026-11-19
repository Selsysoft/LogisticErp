<#
.SYNOPSIS
    Blackrose yedeğini BOŞ bir veritabanına geri yükler ve Flyway sürümünü denetler.

.DESCRIPTION
    1. Yedeğin SHA-256 özeti (.sha256 dosyası varsa) doğrulanır.
    2. Hedef veritabanı yoksa (-CreateDatabase ile) oluşturulur; varsa boş olmalıdır
       (kullanıcı şemalarında tablo varsa betik durur, mevcut veri asla ezilmez).
    3. pg_restore --no-owner --exit-on-error ile yüklenir.
    4. Flyway denetimi: admin ve her tenant_* şemasının flyway_schema_history tablosunda
       başarısız kayıt olmamalı; -MigrationRoot verildiyse son sürüm depodaki son V dosyası
       ile eşleşmeli; -CompareDb verildiyse kaynak veritabanıyla şema/tablo sayısı ve
       şema başına son Flyway sürümü karşılaştırılır.
    5. -FilesZip verildiyse dosya yedeği -FilesTarget klasörüne (boş olmalı) açılır.

    Şifre parametre olarak alınmaz: PGPASSFILE (-PgPassFile) ya da PGPASSWORD.

.EXAMPLE
    .\restore.ps1 -BackupFile D:\blackrose-yedek\blackrose_blackrose_20261119_023000.dump `
        -TargetDb blackrose_restore_test -CreateDatabase `
        -MigrationRoot C:\blackrose\src\backend\src\main\resources\db\migration
#>
[CmdletBinding(SupportsShouldProcess = $true)]
param(
    [string] $BackupFile,
    [string] $TargetDb = 'blackrose_restore_test',
    [string] $DbHost = $(if ($env:PGHOST) { $env:PGHOST } else { 'localhost' }),
    [int]    $DbPort = $(if ($env:PGPORT) { [int]$env:PGPORT } else { 5432 }),
    [string] $DbUser = $(if ($env:PGUSER) { $env:PGUSER } else { 'blackrose' }),
    [string] $PgPassFile,
    [string] $PgBinDir = 'C:\Program Files\PostgreSQL\15\bin',
    [switch] $CreateDatabase,
    [string] $MigrationRoot,
    [string] $CompareDb,
    [string] $FilesZip,
    [string] $FilesTarget,
    [ValidateRange(1, 64)] [int] $Jobs = 2
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

function Write-RestoreLog {
    param([string] $Message, [ValidateSet('INFO', 'WARN', 'ERROR')] [string] $Level = 'INFO')
    Write-Host ('{0} [{1}] {2}' -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $Level, $Message)
}

function Invoke-Native {
    param([string] $Exe, [string[]] $Arguments, [string] $What)
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $output = & $Exe @Arguments 2>&1 | ForEach-Object { "$_" }
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
    }
    if ($code -ne 0) { throw "$What başarısız (çıkış kodu $code): $($output -join ' | ')" }
    return $output
}

function Invoke-Sql {
    param([string] $Db, [string] $Sql)
    $psqlArgs = @('-X', '-A', '-t', '-q', '-v', 'ON_ERROR_STOP=1', '--no-password',
        '-h', $DbHost, '-p', "$DbPort", '-U', $DbUser, '-d', $Db, '-c', $Sql)
    return @(Invoke-Native -Exe $script:Psql -Arguments $psqlArgs -What "psql ($Db)" | Where-Object { $_ -ne '' })
}

# Kullanıcı şemaları ve tablo sayıları: "şema|tablo_sayısı"
$SchemaSql = @"
SELECT n.nspname || '|' || count(c.oid)
FROM pg_namespace n LEFT JOIN pg_class c ON c.relnamespace = n.oid AND c.relkind IN ('r','p')
WHERE n.nspname NOT LIKE 'pg\_%' AND n.nspname <> 'information_schema'
GROUP BY n.nspname ORDER BY n.nspname
"@

function Get-FlywayState {
    param([string] $Db)
    $schemas = @(Invoke-Sql $Db "SELECT table_schema FROM information_schema.tables WHERE table_name = 'flyway_schema_history' ORDER BY 1")
    $result = @{}
    foreach ($s in $schemas) {
        if ($s -cnotmatch '^[a-z_][a-z0-9_]*$') { throw "Beklenmeyen şema adı: $s" }
        $row = @(Invoke-Sql $Db ("SELECT coalesce((SELECT version FROM $s.flyway_schema_history WHERE success AND version IS NOT NULL " +
            "ORDER BY installed_rank DESC LIMIT 1), '-') || '|' || count(*) || '|' || count(*) FILTER (WHERE NOT success) " +
            "FROM $s.flyway_schema_history"))
        $parts = $row[0].Split('|')
        $result[$s] = [pscustomobject]@{ Schema = $s; Version = $parts[0]; Rows = [int]$parts[1]; Failed = [int]$parts[2] }
    }
    return $result
}

function Get-LatestMigration {
    param([string] $Dir)
    $versions = @(Get-ChildItem -LiteralPath $Dir -Filter 'V*__*.sql' -File |
        ForEach-Object { if ($_.Name -match '^V(\d+)__') { [int]$Matches[1] } } | Sort-Object)
    if ($versions.Count -eq 0) { throw "Migration dosyası yok: $Dir" }
    return "$($versions[-1])"
}

$pgRestore = Join-Path $PgBinDir 'pg_restore.exe'
$script:Psql = Join-Path $PgBinDir 'psql.exe'

if ($WhatIfPreference) {
    Write-Host "WhatIf: $BackupFile -> $DbUser@${DbHost}:$DbPort/$TargetDb (boş olmalı; CreateDatabase=$CreateDatabase)"
    if ($MigrationRoot) { Write-Host "WhatIf: Flyway sürümü $MigrationRoot ile karşılaştırılacak" }
    if ($CompareDb) { Write-Host "WhatIf: şema/tablo sayısı $CompareDb ile karşılaştırılacak" }
    if ($FilesZip) { Write-Host "WhatIf: $FilesZip -> $FilesTarget" }
    return
}

$exitCode = 0
try {
    if (-not $BackupFile) { throw '-BackupFile zorunlu.' }
    if ($TargetDb -cnotmatch '^[a-z_][a-z0-9_]*$') { throw "Geçersiz veritabanı adı: $TargetDb" }
    if ($CompareDb -and $CompareDb -cnotmatch '^[a-z_][a-z0-9_]*$') { throw "Geçersiz karşılaştırma veritabanı adı: $CompareDb" }
    if ($CompareDb -and $CompareDb -eq $TargetDb) { throw '-CompareDb hedefle aynı olamaz.' }
    if ($PgPassFile) {
        if (-not (Test-Path -LiteralPath $PgPassFile)) { throw "PGPASSFILE bulunamadı: $PgPassFile" }
        $env:PGPASSFILE = $PgPassFile
    }
    foreach ($exe in @($pgRestore, $script:Psql)) {
        if (-not (Test-Path -LiteralPath $exe)) { throw "PostgreSQL aracı bulunamadı: $exe (-PgBinDir)" }
    }
    if (-not (Test-Path -LiteralPath $BackupFile)) { throw "Yedek dosyası yok: $BackupFile" }

    # 1. Özet
    $shaFile = "$BackupFile.sha256"
    if (Test-Path -LiteralPath $shaFile) {
        $expected = ((Get-Content -LiteralPath $shaFile -TotalCount 1) -split '\s+')[0].ToLowerInvariant()
        $actual = (Get-FileHash -LiteralPath $BackupFile -Algorithm SHA256).Hash.ToLowerInvariant()
        if ($expected -ne $actual) { throw "SHA-256 tutmuyor: beklenen $expected, bulunan $actual" }
        Write-RestoreLog 'SHA-256 özeti doğrulandı.'
    } else {
        Write-RestoreLog "Özet dosyası yok ($shaFile); bütünlük denetimi atlandı." 'WARN'
    }

    # 2. Hedef boş mu
    $exists = @(Invoke-Sql 'postgres' "SELECT 1 FROM pg_database WHERE datname = '$TargetDb'")
    if ($exists.Count -eq 0) {
        if (-not $CreateDatabase) { throw "Hedef veritabanı yok: $TargetDb (-CreateDatabase ile oluşturulabilir)" }
        if ($PSCmdlet.ShouldProcess($TargetDb, 'CREATE DATABASE')) {
            Invoke-Sql 'postgres' "CREATE DATABASE $TargetDb TEMPLATE template0 ENCODING 'UTF8'" | Out-Null
            Write-RestoreLog "Veritabanı oluşturuldu: $TargetDb"
        }
    } else {
        $tables = @(Invoke-Sql $TargetDb ("SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace " +
            "WHERE c.relkind IN ('r','p') AND n.nspname NOT LIKE 'pg\_%' AND n.nspname <> 'information_schema'"))
        if ([int]$tables[0] -gt 0) { throw "Hedef veritabanı boş değil ($($tables[0]) tablo): $TargetDb. Geri yükleme yalnız boş veritabanına yapılır." }
    }

    # 3. Geri yükleme
    $restoreArgs = @('--host', $DbHost, '--port', "$DbPort", '--username', $DbUser, '--dbname', $TargetDb,
        '--no-owner', '--no-privileges', '--exit-on-error', '--no-password', "--jobs=$Jobs", $BackupFile)
    $started = Get-Date
    Invoke-Native -Exe $pgRestore -Arguments $restoreArgs -What 'pg_restore' | Out-Null
    Write-RestoreLog ("pg_restore tamam ({0:N1} sn)." -f ((Get-Date) - $started).TotalSeconds)

    # 4. Denetim
    $problems = New-Object System.Collections.Generic.List[string]
    $target = @(Invoke-Sql $TargetDb $SchemaSql)
    Write-RestoreLog "Şema|tablo: $($target -join ', ')"
    $fw = Get-FlywayState $TargetDb
    if ($fw.Count -eq 0) { $problems.Add('flyway_schema_history hiçbir şemada yok') }
    foreach ($k in ($fw.Keys | Sort-Object)) {
        $f = $fw[$k]
        Write-RestoreLog "Flyway $($f.Schema): son sürüm V$($f.Version), $($f.Rows) kayıt, $($f.Failed) başarısız"
        if ($f.Failed -gt 0) { $problems.Add("$($f.Schema): $($f.Failed) başarısız migration") }
    }
    if ($MigrationRoot) {
        $adminLatest = Get-LatestMigration (Join-Path $MigrationRoot 'admin')
        $tenantLatest = Get-LatestMigration (Join-Path $MigrationRoot 'tenant')
        foreach ($k in $fw.Keys) {
            $want = if ($k -eq 'admin') { $adminLatest } elseif ($k -like 'tenant_*') { $tenantLatest } else { $null }
            if ($want -and $fw[$k].Version -ne $want) { $problems.Add("$k Flyway V$($fw[$k].Version), depo V$want") }
        }
        Write-RestoreLog "Depo son migration: admin V$adminLatest, tenant V$tenantLatest"
    }
    if ($CompareDb) {
        $source = @(Invoke-Sql $CompareDb $SchemaSql)
        if (($source -join ';') -ne ($target -join ';')) { $problems.Add("Şema/tablo sayısı farklı. Kaynak: $($source -join ', ')") }
        $sfw = Get-FlywayState $CompareDb
        foreach ($k in $sfw.Keys) {
            if (-not $fw.ContainsKey($k)) { $problems.Add("$k Flyway geçmişi geri yüklenmemiş") }
            elseif ($sfw[$k].Version -ne $fw[$k].Version -or $sfw[$k].Rows -ne $fw[$k].Rows) {
                $problems.Add("$k Flyway farklı: kaynak V$($sfw[$k].Version)/$($sfw[$k].Rows), hedef V$($fw[$k].Version)/$($fw[$k].Rows)")
            }
        }
        if ($problems.Count -eq 0) { Write-RestoreLog "Kaynak ($CompareDb) ile şema/tablo sayısı ve Flyway geçmişi eşleşti." }
    }

    # 5. Dosyalar
    if ($FilesZip) {
        if (-not $FilesTarget) { throw '-FilesZip için -FilesTarget gerekli.' }
        if ((Test-Path -LiteralPath $FilesTarget) -and @(Get-ChildItem -LiteralPath $FilesTarget -Force).Count -gt 0) {
            throw "Dosya hedefi boş değil: $FilesTarget"
        }
        $zipSha = "$FilesZip.sha256"
        if (Test-Path -LiteralPath $zipSha) {
            $expected = ((Get-Content -LiteralPath $zipSha -TotalCount 1) -split '\s+')[0].ToLowerInvariant()
            if ($expected -ne (Get-FileHash -LiteralPath $FilesZip -Algorithm SHA256).Hash.ToLowerInvariant()) { throw "Zip SHA-256 tutmuyor: $FilesZip" }
        }
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        [System.IO.Compression.ZipFile]::ExtractToDirectory($FilesZip, $FilesTarget)
        $count = @(Get-ChildItem -LiteralPath $FilesTarget -Recurse -File).Count
        Write-RestoreLog "Dosyalar açıldı: $FilesTarget ($count dosya)"
    }

    if ($problems.Count -gt 0) {
        foreach ($p in $problems) { Write-RestoreLog $p 'ERROR' }
        throw "Geri yükleme denetimi başarısız ($($problems.Count) sorun)."
    }
    Write-RestoreLog "Geri yükleme ve Flyway denetimi BAŞARILI: $TargetDb"
} catch {
    $exitCode = 1
    Write-RestoreLog "Geri yükleme BAŞARISIZ: $($_.Exception.Message)" 'ERROR'
}
exit $exitCode
