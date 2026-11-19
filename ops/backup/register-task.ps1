<#
.SYNOPSIS
    backup.ps1'i Windows Görev Zamanlayıcı'ya günlük 02:30 görevi olarak kaydeder.

.DESCRIPTION
    Yönetici PowerShell'inde bir kez çalıştırılır. Görev varsayılan olarak SYSTEM hesabıyla,
    oturum açılmamışken de çalışır. Şifre görev tanımına yazılmaz: backup.ps1'e yalnız
    PGPASSFILE dosyasının YOLU verilir (dosyanın ACL'i yalnız SYSTEM + Yöneticiler olmalı).
    Olay günlüğü kaynağı (BlackroseBackup) burada oluşturulur; böylece yedek başarısız olursa
    Uygulama günlüğünde Hata (Olay 1001) görünür. Ayrıca check-backup.ps1 her gün $CheckAt'te
    ikinci görev olarak kaydedilir: son 26 saatte başarılı yedek olayı (1000) yoksa Uyarı
    (Olay 1003) yazar; böylece hiç çalışmayan yedek de fark edilir.

.EXAMPLE
    .\register-task.ps1 -BackupDir D:\blackrose-yedek -FilesRoot D:\blackrose\data\files `
        -OffsiteDir \\nas\yedek\blackrose -PgPassFile C:\blackrose\secrets\pgpass.conf

.EXAMPLE
    .\register-task.ps1 -WhatIf
#>
[CmdletBinding(SupportsShouldProcess = $true)]
param(
    [string] $TaskName = 'Blackrose Gunluk Yedek',
    [string] $At = '02:30',
    [string] $ScriptPath,
    [string] $BackupDir = 'D:\blackrose-yedek',
    [string] $FilesRoot,
    [string] $OffsiteDir,
    [string] $PgPassFile,
    [string] $DbHost = 'localhost',
    [int]    $DbPort = 5432,
    [string] $DbName = 'blackrose',
    [string] $DbUser = 'blackrose',
    [string] $PgBinDir = 'C:\Program Files\PostgreSQL\15\bin',
    [int]    $RetentionDays = 14,
    [int]    $OffsiteRetentionDays = 30,
    [string] $RunAsUser = 'SYSTEM',
    [string] $EventSource = 'BlackroseBackup',
    [string] $CheckTaskName = 'Blackrose Yedek Denetimi',
    [string] $CheckAt = '08:00',
    [ValidateRange(1, 720)] [int] $CheckHours = 26
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

if (-not $ScriptPath) { $ScriptPath = Join-Path (Split-Path -Parent $MyInvocation.MyCommand.Path) 'backup.ps1' }
$checkScript = Join-Path (Split-Path -Parent $ScriptPath) 'check-backup.ps1'

function ConvertTo-Arg([string] $Value) { return '"' + $Value + '"' }

$argList = @('-NoProfile', '-NonInteractive', '-ExecutionPolicy', 'Bypass', '-File', (ConvertTo-Arg $ScriptPath),
    '-DbHost', $DbHost, '-DbPort', "$DbPort", '-DbName', $DbName, '-DbUser', $DbUser,
    '-PgBinDir', (ConvertTo-Arg $PgBinDir), '-BackupDir', (ConvertTo-Arg $BackupDir),
    '-RetentionDays', "$RetentionDays", '-OffsiteRetentionDays', "$OffsiteRetentionDays")
if ($FilesRoot) { $argList += @('-FilesRoot', (ConvertTo-Arg $FilesRoot)) }
if ($OffsiteDir) { $argList += @('-OffsiteDir', (ConvertTo-Arg $OffsiteDir)) }
if ($PgPassFile) { $argList += @('-PgPassFile', (ConvertTo-Arg $PgPassFile)) }
$arguments = $argList -join ' '
$time = [datetime]::ParseExact($At, 'HH:mm', [Globalization.CultureInfo]::InvariantCulture)
$checkTime = [datetime]::ParseExact($CheckAt, 'HH:mm', [Globalization.CultureInfo]::InvariantCulture)
$checkArguments = (@('-NoProfile', '-NonInteractive', '-ExecutionPolicy', 'Bypass', '-File', (ConvertTo-Arg $checkScript),
    '-EventSource', $EventSource, '-Hours', "$CheckHours")) -join ' '

if ($WhatIfPreference) {
    Write-Host "WhatIf: görev '$TaskName' her gün $At, kullanıcı $RunAsUser"
    Write-Host "WhatIf: powershell.exe $arguments"
    Write-Host "WhatIf: görev '$CheckTaskName' her gün $CheckAt, son $CheckHours saatte başarılı yedek yoksa olay 1003"
    Write-Host "WhatIf: powershell.exe $checkArguments"
    return
}

if (-not (Test-Path -LiteralPath $ScriptPath)) { throw "backup.ps1 bulunamadı: $ScriptPath" }
if (-not (Test-Path -LiteralPath $checkScript)) { throw "check-backup.ps1 bulunamadı: $checkScript" }
$admin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole(
    [Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $admin) { throw 'Bu betik yönetici PowerShell oturumunda çalıştırılmalı.' }

if (-not [System.Diagnostics.EventLog]::SourceExists($EventSource)) {
    New-EventLog -LogName Application -Source $EventSource
    Write-Host "Olay günlüğü kaynağı oluşturuldu: $EventSource"
}

$action = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument $arguments -WorkingDirectory (Split-Path -Parent $ScriptPath)
$trigger = New-ScheduledTaskTrigger -Daily -At $time
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -DontStopIfGoingOnBatteries -AllowStartIfOnBatteries `
    -ExecutionTimeLimit (New-TimeSpan -Hours 4) -MultipleInstances IgnoreNew
if ($RunAsUser -eq 'SYSTEM') {
    $principal = New-ScheduledTaskPrincipal -UserId 'SYSTEM' -LogonType ServiceAccount -RunLevel Highest
} else {
    # Etkileşimsiz parola istemez: hesabın "toplu iş olarak oturum aç" hakkı olmalı (S4U).
    $principal = New-ScheduledTaskPrincipal -UserId $RunAsUser -LogonType S4U -RunLevel Highest
}

if ($PSCmdlet.ShouldProcess($TaskName, 'Register-ScheduledTask')) {
    Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger -Settings $settings -Principal $principal `
        -Description 'Blackrose pg_dump + dosya yedeği (ops/backup/backup.ps1). Başarısızlık: Uygulama günlüğü, kaynak BlackroseBackup, olay 1001.' -Force | Out-Null
    Write-Host "Görev kaydedildi: '$TaskName' her gün $At ($RunAsUser)."
    Write-Host "Hemen denemek için: Start-ScheduledTask -TaskName '$TaskName'"
}

$checkAction = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument $checkArguments -WorkingDirectory (Split-Path -Parent $checkScript)
$checkTrigger = New-ScheduledTaskTrigger -Daily -At $checkTime
$checkSettings = New-ScheduledTaskSettingsSet -StartWhenAvailable -DontStopIfGoingOnBatteries -AllowStartIfOnBatteries `
    -ExecutionTimeLimit (New-TimeSpan -Minutes 10) -MultipleInstances IgnoreNew
# Olay günlüğünü okuyup yazmak için ağ erişimi gerekmez; SYSTEM yeterli.
$checkPrincipal = New-ScheduledTaskPrincipal -UserId 'SYSTEM' -LogonType ServiceAccount -RunLevel Highest
if ($PSCmdlet.ShouldProcess($CheckTaskName, 'Register-ScheduledTask')) {
    Register-ScheduledTask -TaskName $CheckTaskName -Action $checkAction -Trigger $checkTrigger -Settings $checkSettings `
        -Principal $checkPrincipal -Force `
        -Description "Son $CheckHours saatte başarılı Blackrose yedeği (BlackroseBackup/1000) yoksa Uyarı olay 1003 (ops/backup/check-backup.ps1)." | Out-Null
    Write-Host "Görev kaydedildi: '$CheckTaskName' her gün $CheckAt (SYSTEM)."
}
