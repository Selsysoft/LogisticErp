<#
.SYNOPSIS
    Blackrose veritabanı ve yüklenen dosya yedeği (Windows VDS, PostgreSQL 15).

.DESCRIPTION
    1. pg_dump -Fc ile veritabanının tamamı (admin + tüm tenant_* şemaları) tek dosyaya alınır.
    2. Yedek pg_restore --list ile okunarak doğrulanır; SHA-256 özeti yanına yazılır.
    3. Yüklenen dosya klasörü (app.files.root, FILES_ROOT) zip'lenir.
    4. Sunucu dışı kopya hedefi verildiyse (UNC/ağ sürücüsü) dosyalar oraya kopyalanır.
    5. Saklama süresini aşan eski yedekler silinir (yalnız bu çalışma başarılıysa).

    Şifre parametre olarak alınmaz: PGPASSFILE (-PgPassFile ile verilebilir) ya da PGPASSWORD
    ortam değişkeni kullanılır. Depoda sır tutulmaz.

    Başarısızlıkta çıkış kodu 1 olur ve Windows Uygulama olay günlüğüne (kaynak: BlackroseBackup)
    Hata kaydı (olay 1001) yazılır; başarıda Bilgi kaydı (olay 1000). -OffsiteDir verilmezse
    yedek yalnız sunucuda kalır: WARN yazılır ve Uyarı kaydı (olay 1002) düşülür. Olay kaynağı
    yoksa ve oluşturulamıyorsa (yönetici değil) yalnız günlük dosyasına yazılır. Son 26 saatte
    başarılı yedek olayı olup olmadığını check-backup.ps1 denetler (olay 1003).

.EXAMPLE
    .\backup.ps1 -BackupDir D:\yedek -FilesRoot D:\blackrose\data\files `
        -OffsiteDir \\nas\yedek\blackrose -PgPassFile C:\blackrose\secrets\pgpass.conf

.EXAMPLE
    .\backup.ps1 -WhatIf
#>
[CmdletBinding(SupportsShouldProcess = $true)]
param(
    [string] $DbHost = $(if ($env:PGHOST) { $env:PGHOST } else { 'localhost' }),
    [int]    $DbPort = $(if ($env:PGPORT) { [int]$env:PGPORT } else { 5432 }),
    [string] $DbName = $(if ($env:PGDATABASE) { $env:PGDATABASE } else { 'blackrose' }),
    [string] $DbUser = $(if ($env:PGUSER) { $env:PGUSER } else { 'blackrose' }),
    [string] $PgPassFile,
    [string] $PgBinDir = 'C:\Program Files\PostgreSQL\15\bin',
    [string] $BackupDir = 'D:\blackrose-yedek',
    [string] $FilesRoot,
    [string] $OffsiteDir,
    [ValidateRange(1, 3650)] [int] $RetentionDays = 14,
    [ValidateRange(1, 3650)] [int] $OffsiteRetentionDays = 30,
    [ValidateRange(1, 1000)] [int] $MinKeep = 3,
    [string] $EventSource = 'BlackroseBackup'
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

$stamp = Get-Date -Format 'yyyyMMdd_HHmmss'
$script:LogFile = $null

function Write-BackupLog {
    param([string] $Message, [ValidateSet('INFO', 'WARN', 'ERROR')] [string] $Level = 'INFO')
    $line = '{0} [{1}] {2}' -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $Level, $Message
    Write-Host $line
    if ($script:LogFile) {
        try { Add-Content -LiteralPath $script:LogFile -Value $line -Encoding UTF8 } catch { Write-Host "Günlük dosyasına yazılamadı: $($_.Exception.Message)" }
    }
}

function Write-BackupEvent {
    param([string] $Message, [ValidateSet('Information', 'Warning', 'Error')] [string] $EntryType, [int] $EventId)
    try {
        if (-not [System.Diagnostics.EventLog]::SourceExists($EventSource)) {
            New-EventLog -LogName Application -Source $EventSource
        }
        Write-EventLog -LogName Application -Source $EventSource -EntryType $EntryType -EventId $EventId -Message $Message
    } catch {
        Write-BackupLog "Olay günlüğüne yazılamadı (kaynak '$EventSource' yönetici olarak bir kez oluşturulmalı): $($_.Exception.Message)" 'WARN'
    }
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
    if ($code -ne 0) {
        throw "$What başarısız (çıkış kodu $code): $($output -join ' | ')"
    }
    return $output
}

function Remove-OldBackups {
    param([string] $Dir, [int] $Days, [int] $Keep)
    $cutoff = (Get-Date).AddDays(-$Days)
    foreach ($pattern in @("blackrose_${DbName}_*.dump", 'blackrose_files_*.zip', 'blackrose_*.log')) {
        $all = @(Get-ChildItem -LiteralPath $Dir -Filter $pattern -File -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending)
        $old = @($all | Select-Object -Skip $Keep | Where-Object { $_.LastWriteTime -lt $cutoff })
        foreach ($f in $old) {
            if ($PSCmdlet.ShouldProcess($f.FullName, 'Eski yedeği sil')) {
                Remove-Item -LiteralPath $f.FullName -Force
                $sha = "$($f.FullName).sha256"
                if (Test-Path -LiteralPath $sha) { Remove-Item -LiteralPath $sha -Force }
                Write-BackupLog "Saklama süresi doldu, silindi: $($f.Name)"
            }
        }
    }
}

function Write-Checksum {
    param([string] $Path)
    $hash = (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToLowerInvariant()
    Set-Content -LiteralPath "$Path.sha256" -Value ('{0}  {1}' -f $hash, (Split-Path -Leaf $Path)) -Encoding ASCII
    return $hash
}

$dumpFile = Join-Path $BackupDir "blackrose_${DbName}_$stamp.dump"
$zipFile = Join-Path $BackupDir "blackrose_files_$stamp.zip"
$pgDump = Join-Path $PgBinDir 'pg_dump.exe'
$pgRestore = Join-Path $PgBinDir 'pg_restore.exe'

if ($WhatIfPreference) {
    Write-Host "WhatIf: $DbUser@${DbHost}:$DbPort/$DbName -> $dumpFile (pg_dump -Fc, $pgDump)"
    if ($FilesRoot) { Write-Host "WhatIf: $FilesRoot -> $zipFile" } else { Write-Host 'WhatIf: -FilesRoot verilmedi, dosya klasörü yedeklenmeyecek' }
    if ($OffsiteDir) { Write-Host "WhatIf: sunucu dışı kopya -> $OffsiteDir (saklama $OffsiteRetentionDays gün)" } else { Write-Warning 'WhatIf: -OffsiteDir verilmedi; yedek yalnız sunucuda kalacak (olay 1002)' }
    Write-Host "WhatIf: yerel saklama $RetentionDays gün, en az $MinKeep yedek tutulur"
    if (-not (Test-Path -LiteralPath $pgDump)) { Write-Warning "pg_dump bulunamadı: $pgDump" }
    return
}

$exitCode = 0
# Hangi adımın yarım bıraktığı dosyalar silinecek: doğrulanmış yedek, sonraki adım (sunucu dışı kopya,
# saklama) hata verse de silinmez.
$pendingCleanup = @()
$dumpVerified = $false
try {
    if (-not (Test-Path -LiteralPath $BackupDir)) { New-Item -ItemType Directory -Path $BackupDir -Force | Out-Null }
    $script:LogFile = Join-Path $BackupDir "blackrose_$stamp.log"
    Write-BackupLog "Yedek başladı: $DbUser@${DbHost}:$DbPort/$DbName"

    if ($PgPassFile) {
        if (-not (Test-Path -LiteralPath $PgPassFile)) { throw "PGPASSFILE bulunamadı: $PgPassFile" }
        $env:PGPASSFILE = $PgPassFile
    }
    if (-not $env:PGPASSFILE -and -not $env:PGPASSWORD) {
        Write-BackupLog 'PGPASSFILE/PGPASSWORD tanımlı değil; varsayılan %APPDATA%\postgresql\pgpass.conf denenecek.' 'WARN'
    }
    foreach ($exe in @($pgDump, $pgRestore)) {
        if (-not (Test-Path -LiteralPath $exe)) { throw "PostgreSQL aracı bulunamadı: $exe (-PgBinDir)" }
    }

    # 1. Veritabanı
    $pendingCleanup = @($dumpFile, "$dumpFile.sha256")
    $dumpArgs = @('--host', $DbHost, '--port', "$DbPort", '--username', $DbUser, '--dbname', $DbName,
        '--format=custom', '--compress=6', '--no-password', '--file', $dumpFile)
    Invoke-Native -Exe $pgDump -Arguments $dumpArgs -What 'pg_dump' | Out-Null
    $toc = Invoke-Native -Exe $pgRestore -Arguments @('--list', $dumpFile) -What 'pg_restore --list (yedek doğrulama)'
    $tableEntries = @($toc | Where-Object { $_ -match ' TABLE ' -and $_ -notmatch 'TABLE DATA' }).Count
    if ($tableEntries -eq 0) { throw "Yedekte tablo yok, yedek geçersiz: $dumpFile" }
    $dumpHash = Write-Checksum $dumpFile
    $dumpMb = [math]::Round((Get-Item -LiteralPath $dumpFile).Length / 1MB, 2)
    Write-BackupLog "Veritabanı yedeği: $dumpFile ($dumpMb MB, $tableEntries tablo, sha256 $dumpHash)"
    $pendingCleanup = @()
    $dumpVerified = $true

    # 2. Yüklenen dosyalar
    $produced = @($dumpFile, "$dumpFile.sha256")
    if ($FilesRoot) {
        if (-not (Test-Path -LiteralPath $FilesRoot -PathType Container)) { throw "Dosya klasörü bulunamadı: $FilesRoot" }
        $pendingCleanup = @($zipFile, "$zipFile.sha256")
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        [System.IO.Compression.ZipFile]::CreateFromDirectory((Resolve-Path -LiteralPath $FilesRoot).ProviderPath, $zipFile,
            [System.IO.Compression.CompressionLevel]::Optimal, $false)
        $zipHash = Write-Checksum $zipFile
        $zipMb = [math]::Round((Get-Item -LiteralPath $zipFile).Length / 1MB, 2)
        Write-BackupLog "Dosya yedeği: $zipFile ($zipMb MB, sha256 $zipHash)"
        $produced += @($zipFile, "$zipFile.sha256")
        $pendingCleanup = @()
    } else {
        Write-BackupLog '-FilesRoot verilmedi; yüklenen dosya klasörü yedeklenmedi (S3 kullanılıyorsa beklenen durum).' 'WARN'
    }

    # 3. Sunucu dışı kopya
    if ($OffsiteDir) {
        if (-not (Test-Path -LiteralPath $OffsiteDir)) { New-Item -ItemType Directory -Path $OffsiteDir -Force | Out-Null }
        foreach ($p in $produced) {
            $dest = Join-Path $OffsiteDir (Split-Path -Leaf $p)
            Copy-Item -LiteralPath $p -Destination $dest -Force
            if ($p -notlike '*.sha256') {
                $srcHash = (Get-FileHash -LiteralPath $p -Algorithm SHA256).Hash
                $dstHash = (Get-FileHash -LiteralPath $dest -Algorithm SHA256).Hash
                if ($srcHash -ne $dstHash) { throw "Sunucu dışı kopya özeti tutmuyor: $dest" }
            }
        }
        Write-BackupLog "Sunucu dışı kopya tamam: $OffsiteDir"
    } else {
        $offsiteMsg = 'Blackrose yedeği: -OffsiteDir verilmedi; yedek yalnız bu sunucuda. Sunucu kaybında yedek de kaybolur.'
        Write-BackupLog $offsiteMsg 'WARN'
        Write-BackupEvent -Message $offsiteMsg -EntryType Warning -EventId 1002
    }

    # 4. Saklama (yalnız başarılı çalışmadan sonra)
    Remove-OldBackups -Dir $BackupDir -Days $RetentionDays -Keep $MinKeep
    if ($OffsiteDir) { Remove-OldBackups -Dir $OffsiteDir -Days $OffsiteRetentionDays -Keep $MinKeep }

    $msg = "Blackrose yedeği tamam: $dumpFile ($dumpMb MB)"
    Write-BackupLog $msg
    Write-BackupEvent -Message $msg -EntryType Information -EventId 1000
} catch {
    $exitCode = 1
    $msg = "Blackrose yedeği BAŞARISIZ: $($_.Exception.Message)"
    Write-BackupLog $msg 'ERROR'
    Write-BackupEvent -Message $msg -EntryType Error -EventId 1001
    if ($dumpVerified) {
        Write-BackupLog 'Doğrulanmış yerel yedek dosyaları korundu; yalnız başarısız adım tekrar edilmeli.' 'WARN'
    }
    foreach ($partial in $pendingCleanup) {
        if ($partial -and (Test-Path -LiteralPath $partial)) {
            Remove-Item -LiteralPath $partial -Force -ErrorAction SilentlyContinue
            Write-BackupLog "Yarım dosya silindi: $partial" 'WARN'
        }
    }
}
exit $exitCode
