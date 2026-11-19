<#
.SYNOPSIS
    Son N saatte (varsayılan 26) başarılı Blackrose yedeği olup olmadığını denetler.

.DESCRIPTION
    backup.ps1 başarıda Uygulama olay günlüğüne kaynak BlackroseBackup, olay 1000 yazar. Bu betik
    o olayı arar; bulamazsa (yedek hiç çalışmadı, görev silindi, sunucu kapalıydı ya da her
    çalışma başarısız oldu) Uyarı olay 1003 yazar ve çıkış kodu 1 döner. E-posta göndermez:
    izleme olay 1001/1002/1003 için uyarı kuralıyla yapılır.

    register-task.ps1 bu betiği her gün ayrı bir görev olarak kaydeder. Windows PowerShell 5.1.

.EXAMPLE
    .\check-backup.ps1

.EXAMPLE
    .\check-backup.ps1 -Hours 50 -WhatIf
#>
[CmdletBinding(SupportsShouldProcess = $true)]
param(
    [string] $EventSource = 'BlackroseBackup',
    [ValidateRange(1, 720)] [int] $Hours = 26,
    [int] $SuccessEventId = 1000,
    [int] $AlertEventId = 1003
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

$since = (Get-Date).AddHours(-$Hours)

if ($WhatIfPreference) {
    Write-Host "WhatIf: Application günlüğünde $EventSource/$SuccessEventId kaydı $since sonrası aranacak; yoksa olay $AlertEventId yazılacak"
    return
}

$last = $null
try {
    $last = Get-EventLog -LogName Application -Source $EventSource -InstanceId $SuccessEventId -After $since -Newest 1 -ErrorAction Stop |
        Select-Object -First 1
} catch {
    # Kaynak yoksa ya da kayıt bulunamadıysa Get-EventLog hata verir: başarılı yedek yok sayılır.
    $last = $null
}

if ($last) {
    Write-Host ("Son başarılı yedek: {0:yyyy-MM-dd HH:mm} — {1}" -f $last.TimeGenerated, $last.Message)
    exit 0
}

$msg = "Blackrose: son $Hours saatte başarılı yedek kaydı yok ($EventSource/$SuccessEventId). Görev Zamanlayıcı'da 'Blackrose Gunluk Yedek' görevini ve yedek günlüklerini denetleyin."
Write-Warning $msg
try {
    if (-not [System.Diagnostics.EventLog]::SourceExists($EventSource)) {
        New-EventLog -LogName Application -Source $EventSource
    }
    Write-EventLog -LogName Application -Source $EventSource -EntryType Warning -EventId $AlertEventId -Message $msg
} catch {
    Write-Warning "Olay günlüğüne yazılamadı (kaynak '$EventSource' yönetici olarak bir kez oluşturulmalı): $($_.Exception.Message)"
}
exit 1
