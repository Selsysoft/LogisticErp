# Kilit açma — yönetici talimatı (DA 0.9)

Bu belge, kullanıcının ya da SaaS yöneticisinin hesabına erişemediği durumlarda izlenecek adımları anlatır. Tüm işlemler denetim günlüğüne yazılır; hiçbir sıfırlama kendi hesabınıza uygulanamaz (`422 SELF_RESET_NOT_ALLOWED`) — kendi şifrenizi 2.1'deki uçla değiştirirsiniz.

Örnekler Windows PowerShell 5.1 (`Invoke-RestMethod`) içindir ve yerel ortamda denenmiştir (bkz. 7). Şifreler komut satırına yazılmaz, `Read-Secret` ile sorulur.

## 0. PowerShell ortak yardımcılar

Her oturumda bir kez yapıştırın:

```powershell
$base = 'https://zto-tms.com'          # yerel prova: http://localhost:8080

function Read-Secret([string] $Prompt) {
    $s = Read-Host -Prompt $Prompt -AsSecureString
    $p = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($s)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($p) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($p) }
}

# Türkçe karakterli gövde için UTF-8 bayt gönderilir; hata gövdesi (code/message) görünür kalır.
function Invoke-Api([string] $Method, [string] $Path, $Body = $null, [hashtable] $Headers = @{}) {
    $req = @{ Method = $Method; Uri = "$base$Path"; Headers = $Headers; ContentType = 'application/json; charset=utf-8' }
    if ($null -ne $Body) { $req.Body = [Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 5)) }
    # Sonuç değişkene alınıp yazılır: PS 5.1'de Invoke-RestMethod diziyi tek nesne olarak boruya verir.
    try { $res = Invoke-RestMethod @req; $res }
    catch {
        # PS 5.1: hata gövdesi (code/message) ErrorDetails'te değil yanıt akışındadır.
        $status = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 }
        $msg = $_.ErrorDetails.Message
        if (-not $msg -and $_.Exception.Response) {
            $msg = (New-Object IO.StreamReader($_.Exception.Response.GetResponseStream(), [Text.Encoding]::UTF8)).ReadToEnd()
        }
        Write-Warning "$Method $Path -> $status $msg"
        throw "$Method $Path -> $status $msg"
    }
}

# SaaS girişi: 2FA açıksa 6 haneli kod sorulur. Dönen başlık sonraki çağrılarda kullanılır.
function Connect-Saas([string] $Email) {
    $body = @{ email = $Email; password = (Read-Secret 'Şifre') }
    $code = Read-Host '2FA kodu (yoksa boş bırakın)'
    if ($code) { $body.totpCode = $code }
    $token = (Invoke-Api POST '/api/v1/admin/auth/login' $body).accessToken
    @{ Authorization = "Bearer $token" }
}
```

`TWO_FACTOR_SETUP_REQUIRED` (403) dönerse 2FA önce kurulur:

```powershell
$email = 'yonetici@ornek.com'; $pw = Read-Secret 'Şifre'
$setup = Invoke-Api POST '/api/v1/admin/auth/2fa/setup' @{ email = $email; password = $pw }
$setup.otpauthUri    # doğrulayıcı uygulamaya ekleyin (ya da $setup.secret)
$saas = @{ Authorization = 'Bearer ' + (Invoke-Api POST '/api/v1/admin/auth/2fa/enable' @{ email = $email; password = $pw; code = (Read-Host 'Kod') }).accessToken }
```

## 1. Kiracı kullanıcısı 2FA cihazını kaybetti

Kiracı içinde `USER_MANAGE` yetkili bir yönetici:

```
POST /api/v1/identity/users/{kullaniciId}/two-factor/reset
```

```powershell
$login = Invoke-Api POST '/api/v1/auth/login' @{ email = 'patron@firma.com'; password = (Read-Secret 'Şifre'); totpCode = (Read-Host '2FA kodu') } @{ 'X-Tenant-Code' = 'firma' }
$t = @{ Authorization = "Bearer $($login.accessToken)" }
$u = (Invoke-Api GET '/api/v1/identity/users?size=200' -Headers $t).content | Where-Object email -eq 'kullanici@firma.com'
Invoke-Api POST "/api/v1/identity/users/$($u.id)/two-factor/reset" -Headers $t
```

- Kullanıcının iki adımlı doğrulaması kapanır, giriş kilidi açılır.
- Kullanıcının tüm oturumları (erişim ve yenileme token'ları) iptal edilir.
- Kullanıcıya "İki adımlı doğrulamanız sıfırlandı" bilgi e-postası gider.
- Kullanıcı yalnız şifresiyle girer ve 2FA'yı yeniden kurar.
- Denetim olayı: `USER_TWO_FACTOR_RESET`, hedef `USER:<id>`.
- Şifresini unutan kullanıcı mevcut "şifremi unuttum" bağlantısını kullanır.

İş yerine sınırlı (LIMITED) yönetici yalnız kapsamındaki kullanıcılara, kendisinden yetkili olmayan kullanıcılara uygulayabilir.

## 2. SaaS yöneticisi hesabını kullanamıyor (başka yönetici varsa)

En az iki SaaS yöneticisi tutun. İkinci yönetici SaaS konsolundan eklenir:

```
GET  /api/v1/admin/saas-admins
POST /api/v1/admin/saas-admins                     {"email": "...", "password": "<geçici şifre>"}
POST /api/v1/admin/saas-admins/{id}/password-reset {"newPassword": "<yeni şifre>"}
POST /api/v1/admin/saas-admins/{id}/two-factor/reset
```

```powershell
$saas = Connect-Saas 'yonetici@ornek.com'
Invoke-Api GET '/api/v1/admin/saas-admins' -Headers $saas | Format-Table email, active, twoFactorEnabled, locked
$yeni = Invoke-Api POST '/api/v1/admin/saas-admins' @{ email = 'ikinci@ornek.com'; password = (Read-Secret 'Geçici şifre') } $saas
Invoke-Api POST "/api/v1/admin/saas-admins/$($yeni.id)/password-reset" @{ newPassword = (Read-Secret 'Yeni şifre') } $saas
Invoke-Api POST "/api/v1/admin/saas-admins/$($yeni.id)/two-factor/reset" -Headers $saas
```

- Geçici/yeni şifreyi işlemi yapan yönetici belirler ve kişiye **e-posta dışında** (telefon, yüz yüze) iletir. Hesaba yalnız bilgi e-postası gider, şifre e-postada yer almaz.
- Şifre sıfırlama giriş kilidini de açar ve açık oturumları kapatır. 2FA sıfırlamada kişi sonraki girişte 2FA'yı yeniden kurar.
- Sıfırlama, aynı anda süren bir giriş denemesiyle yarışsa da kalıcıdır (hedefli UPDATE; giriş yalnız kilit/son TOTP adımı kolonlarını yazar).
- Denetim olayları: `SAAS_ADMIN_CREATED`, `SAAS_ADMIN_PASSWORD_RESET`, `SAAS_ADMIN_TWO_FACTOR_RESET` (hedef `SAAS_ADMIN:<id>`).

### 2.1 Kendi şifresini değiştirme

```
POST /api/v1/admin/auth/change-password   {"currentPassword": "...", "newPassword": "...", "totpCode": "123456"}
```

```powershell
$saas = Connect-Saas 'ikinci@ornek.com'
$body = @{ currentPassword = (Read-Secret 'Mevcut şifre'); newPassword = (Read-Secret 'Yeni şifre') }
$code = Read-Host '2FA kodu (2FA açıksa zorunlu)'; if ($code) { $body.totpCode = $code }
Invoke-Api POST '/api/v1/admin/auth/change-password' $body $saas      # 204; tüm oturumlar kapanır
$saas = Connect-Saas 'ikinci@ornek.com'                                 # yeni şifreyle yeniden giriş
```

- Mevcut şifre yanlışsa `400 PASSWORD_INCORRECT`; 2FA açıkken kod yoksa `400 TOTP_REQUIRED`, yanlışsa `400 TOTP_INVALID`; zayıf şifre `400 PASSWORD_POLICY`.
- İstek sınırı giriş uçlarıyla aynı gruptadır (`RATE_LIMIT_LOGIN`, IP başına dakikada).
- Kişiye bilgi e-postası gider. Denetim olayı: `SAAS_ADMIN_PASSWORD_CHANGED`.

## 3. Tek SaaS yöneticisi kilitlendi (2FA kayıp ya da giriş kilidi)

Sunucuda **tek seferlik, süreli** kurtarma ortam değişkeni kullanılır. Değer `eposta;YYYY-MM-DD` biçimindedir; tarih son geçerlilik günüdür (o gün dahil). Tarihsiz, okunamayan ya da tarihi geçmiş değer açılışta uyarıyla **yok sayılır** — unutulan değişken ileride kendiliğinden işe yaramaz.

1. Servisin WinSW XML'ine (ör. `C:\blackrose\app\blackrose.xml`) `<service>` içine ekleyin, tarih bugün ya da yarın olsun:

   ```xml
   <env name="BLACKROSE_SAAS_RECOVERY_EMAIL" value="yonetici@ornek.com;2026-11-20"/>
   ```

2. Servisi yeniden başlatın:

   ```powershell
   Restart-Service blackrose      # ya da: C:\blackrose\app\blackrose.exe restart
   ```

   Açılışta o yöneticinin 2FA'sı ve giriş kilidi sıfırlanır, açık oturumları kapanır. Günlükte `Kurtarma: SaaS yöneticisinin 2FA'sı ve kilidi sıfırlandı` uyarısı, denetimde `SAAS_ADMIN_RECOVERED` olayı görülür ve **tüm etkin SaaS yöneticilerine** "ortam değişkeniyle kurtarıldı" bilgi e-postası gider (habersiz kurtarma fark edilsin).
3. Yönetici şifresiyle girer, 2FA'yı yeniden kurar (`SAAS_2FA_REQUIRED=true` ise 0. bölümdeki kurulum).
4. **Değişkeni hemen silin ve servisi yeniden başlatın:**

   ```powershell
   $xml = 'C:\blackrose\app\blackrose.xml'
   (Get-Content $xml -Encoding UTF8) | Where-Object { $_ -notmatch 'BLACKROSE_SAAS_RECOVERY_EMAIL' } | Set-Content $xml -Encoding UTF8
   Select-String -Path $xml -Pattern 'RECOVERY'      # çıktı boş olmalı
   Restart-Service blackrose
   ```

   Değişken tanımlı ve tarihi geçmemiş kaldıkça her açılışta uyarı yazılır; hesap kilitliyse ya da 2FA kuruluysa yeniden sıfırlanır.

Şifre de unutulduysa: değişken yalnız 2FA ve kilidi sıfırlar. `ADMIN_BOOTSTRAP_EMAIL`/`ADMIN_BOOTSTRAP_PASSWORD` yalnız **olmayan** yöneticiyi oluşturur (denetim: `SAAS_ADMIN_BOOTSTRAPPED`); bu yolla yeni bir yönetici açıp 2. bölümdeki uçla eski hesabın şifresini sıfırlayın, sonra bootstrap değişkenlerini XML'den silip servisi yeniden başlatın.

## 4. Kiracı kurulumu takıldı

```
POST /api/v1/admin/tenants/{kod}/retry-provisioning   (gövde isteğe bağlı)
{"ownerEmail": "...", "ownerFullName": "..."}
```

```powershell
$saas = Connect-Saas 'yonetici@ornek.com'
Invoke-Api POST '/api/v1/admin/tenants/firma/retry-provisioning' -Headers $saas                       # sahip zaten varsa
Invoke-Api POST '/api/v1/admin/tenants/firma/retry-provisioning' @{ ownerEmail = 'patron@firma.com'; ownerFullName = 'Ad Soyad' } $saas   # sahip yoksa
```

- Yalnız durum `FAILED` ya da 15 dakikadan eski `PROVISIONING` ise şema göçlerini yeniden koşar; `ACTIVE`, `SUSPENDED`, `CLOSED` kiracıya dokunulmaz, durum değişmez: `409 TENANT_NOT_RECOVERABLE`.
- Uygulama tek örnek çalıştığı için **açılışta** `PROVISIONING` kalan her kiracı (15 dakikadan yeni olsa da) `FAILED`'a çekilir; günlükte `Açılışta yarım kalan kurulum FAILED durumuna alındı`, denetimde `TENANT_PROVISIONING_INTERRUPTED`. Yeniden başlatmadan sonra beklemeden yeniden denenebilir.
- Sahip:
  - Kiracıda kullanılabilir patron (etkin ya da daveti bekleyen) **varsa** gövdesiz deneyin. Gövdede sahip verilirse yeni patron açılmaz: `409 TENANT_OWNER_EXISTS`, kiracı `FAILED` kalır.
  - Patron **yoksa** (göç sahip davetinden önce düştü) `ownerEmail` + `ownerFullName` zorunlu; verilmezse `400 TENANT_OWNER_REQUIRED`, kiracı `FAILED` kalır.
- Abonelik yoksa oluşturmada seçilen planla deneme aboneliği açılır.
- Başarıda yalnız hâlâ `PROVISIONING` olan kiracı `ACTIVE`'e geçer; yine hata olursa `FAILED` kalır ve `500 TENANT_PROVISIONING_FAILED` döner (ayrıntı sunucu günlüğünde).
- Denetim olayı: `TENANT_PROVISIONING_RETRIED` (hedef kiracı kodu; ayrıntı `önceki=<durum>; sonuç=<ACTIVE|FAILED/kod>` ve davet edildiyse `davet edilen sahip=<e-posta>`).

### 4.1 Runbook: göç düştü → düzeltilmiş jar → retry-provisioning

1. Belirti: kiracı oluşturma `500 TENANT_PROVISIONING_FAILED`, SaaS konsolunda kiracı `FAILED`. Günlükte `Tenant sağlama başarısız: <kod>` ve altında Flyway hatası (hangi `V__` dosyası, hangi SQL).
2. Hatalı göç **zaten etkin kiracılarda** koştuysa onlar da açılışta `FAILED`'a düşer (`Tenant migration başarısız`). Önce kapsamı görün:

   ```powershell
   Invoke-Api GET '/api/v1/admin/tenants' -Headers $saas | Where-Object status -ne 'ACTIVE' | Format-Table code, status
   ```

3. Düzeltme depoda yapılır: yayımlanmış `V__` dosyası **değiştirilmez**; hata yeni bir düzeltme göçüyle ya da henüz hiçbir yerde uygulanmamış dosyanın düzeltilmesiyle giderilir. CI'dan yeni jar alınır.
4. Göç provası (YEDEK_GERI_YUKLEME "Dağıtım öncesi göç provası"): son yedek boş veritabanına geri yüklenir, yeni jar ona karşı açılır, günlükte göç hatası olmadığı görülür.
5. Üretimde: `Stop-Service blackrose` → jar'ı değiştirin (eskisini `blackrose-<tarih>.jar.bak` olarak saklayın) → `Start-Service blackrose`. Açılışta etkin/askıdaki kiracılar yeni göçlerle güncellenir; yarım kalan kurulumlar `FAILED` olur.
6. Her `FAILED` kiracı için 4. bölümdeki çağrı: önce gövdesiz; `400 TENANT_OWNER_REQUIRED` gelirse sahip bilgisiyle. Sonuç `ACTIVE` olmalı:

   ```powershell
   foreach ($k in (Invoke-Api GET '/api/v1/admin/tenants' -Headers $saas | Where-Object status -eq 'FAILED')) {
       try { (Invoke-Api POST "/api/v1/admin/tenants/$($k.code)/retry-provisioning" -Headers $saas).status } catch { }
   }
   ```

7. Denetimde `TENANT_PROVISIONING_RETRIED` ayrıntısında `sonuç=ACTIVE` görülür. Hâlâ `FAILED` olan kiracı için günlükteki hata ayrıca incelenir; jar geri alınacaksa `.bak` jar'a dönülür (geri alınan sürümün göç geçmişi yeni göçlerden eskiyse Flyway açılışta "uygulanmış ama bilinmeyen göç" doğrulamasında durabilir — bu durumda geri almak yerine ileri düzeltme yapılır).

## 5. Canlı öncesi kontrol listesi

- [ ] İkinci SaaS yöneticisi açıldı (2. bölüm), **o hesapla giriş denendi** ve 2FA kuruldu.
- [ ] Her iki yönetici kendi geçici şifresini 2.1'deki uçla değiştirdi.
- [ ] `ADMIN_BOOTSTRAP_EMAIL` ve `ADMIN_BOOTSTRAP_PASSWORD` WinSW XML'inden **silindi**, servis yeniden başlatıldı (`Select-String -Path C:\blackrose\app\blackrose.xml -Pattern 'BOOTSTRAP|RECOVERY'` boş).
- [ ] `BLACKROSE_SAAS_RECOVERY_EMAIL` XML'de yok.
- [ ] `SAAS_2FA_REQUIRED` tanımsız ya da `true`.
- [ ] Bir kiracı kullanıcısında 1. bölüm denendi; kullanıcıya bilgi e-postası ulaştı.

## 6. Denetimden izleme

SaaS konsolu denetim günlüğünde şu olaylar beklenmedik görülürse araştırılır: `SAAS_ADMIN_RECOVERED`, `SAAS_ADMIN_BOOTSTRAPPED`, `SAAS_ADMIN_PASSWORD_RESET`, `SAAS_ADMIN_TWO_FACTOR_RESET`, `SAAS_ADMIN_PASSWORD_CHANGED`, `TENANT_PROVISIONING_INTERRUPTED`.

## 7. Deneme kaydı

2026-11-19, yerel: bu sürümün jar'ı (`--spring.profiles.active=dev`, `SAAS_2FA_REQUIRED=true`, port 18099) boş prova veritabanına (`blackrose_kilit_prova`, compose PostgreSQL 16) karşı açıldı; örnekler Windows PowerShell 5.1'de, 0. bölümdeki yardımcılarla ve aynı komutlarla koşuldu (şifre/kod soruları betikte hazır yanıtla, TOTP kodu betikte RFC 6238 ile hesaplandı).

| Bölüm | Sonuç |
|---|---|
| 0 | İlk girişte `403 TWO_FACTOR_SETUP_REQUIRED` → `2fa/setup` + `2fa/enable` → token |
| 2 | Girişle yönetici listesi; ikinci yönetici eklendi, şifresi ve 2FA'sı sıfırlandı (204) |
| 2.1 | 2FA açık yöneticide kodsuz `400 TOTP_REQUIRED`; kodla 204; eski token `401 UNAUTHENTICATED`; yeni şifre + kodla giriş |
| 3 | Değer `admin@blackrose.local;2026-11-18` (geçmiş): açılışta `süresi geçmiş; yok sayıldı` uyarısı, 2FA korunur. Değer `...;2026-11-19`: `Kurtarma: ... sıfırlandı`, iki etkin yöneticiye bildirim (dev günlüğü); ardından şifreyle giriş `403 TWO_FACTOR_SETUP_REQUIRED` (2FA sıfırlanmış) |
| 4 | Etkin kiracıda `409 TENANT_NOT_RECOVERABLE`; kiracı SQL ile `FAILED` yapıldı → gövdeli denemede `409 TENANT_OWNER_EXISTS`, 4.1/6 döngüsüyle `ACTIVE`; denetim ayrıntısı `önceki=FAILED; sonuç=FAILED/TENANT_OWNER_EXISTS`, `önceki=FAILED; sonuç=ACTIVE` |

Denenmeyenler: 1. bölüm (kiracı kullanıcısı; aynı uç IT ile sınandı: `UserTwoFactorResetIT`), WinSW XML'i ve `Restart-Service` (değişken süreç ortamıyla verildi), gerçek göç hatasıyla 4.1 (göç hatası IT'de taklit edildi: `TenantRecoveryIT`). PS 5.1 notları: hata gövdesi `ErrorDetails`'te gelmez, yanıt akışından okunur; `Invoke-RestMethod` diziyi tek nesne olarak boruya verir — yardımcı ikisini de düzeltir.
