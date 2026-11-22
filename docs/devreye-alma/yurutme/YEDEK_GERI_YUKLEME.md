# Yedek ve geri yükleme (DA-0 0.2, 0.3)

Üretim: Windows VDS, PostgreSQL 15, IIS + Java. Betikler `ops/backup/` altında, Windows PowerShell 5.1 uyumlu (UTF-8 BOM, CRLF).

| Betik | İş |
|---|---|
| `backup.ps1` | `pg_dump -Fc` (tüm veritabanı: `admin` + her `tenant_*`), `pg_restore --list` ile okunabilirlik denetimi, `.sha256`, yüklenen dosya klasörü zip, sunucu dışı kopya (özet karşılaştırmalı), saklama temizliği. Başarısızlıkta çıkış kodu 1, yarım dosya silinir, Uygulama olay günlüğüne Hata (kaynak `BlackroseBackup`, olay 1001); başarıda Bilgi (olay 1000). `-OffsiteDir` verilmezse WARN + Uyarı (olay 1002): yedek yalnız sunucuda kalır. Her çalışmanın günlüğü `blackrose_<zaman>.log`. |
| `restore.ps1` | Özet doğrulama → hedef yoksa `-CreateDatabase` ile oluşturma, varsa **boş olma** şartı (tablo varsa durur) → `pg_restore --no-owner --no-privileges --exit-on-error` → Flyway denetimi: her şemada başarısız kayıt yok; `-MigrationRoot` ile son sürüm depodaki son `V` dosyasıyla eşleşir; `-CompareDb` ile kaynakla şema/tablo sayısı ve şema başına Flyway sürümü/kayıt sayısı eşleşir. `-FilesZip`/`-FilesTarget` ile dosyalar boş klasöre açılır. Sorun varsa çıkış kodu 1. |
| `check-backup.ps1` | Son 26 saatte (`-Hours`) `BlackroseBackup`/1000 (başarılı yedek) olayı yoksa Uyarı olay 1003 yazar, çıkış kodu 1. Hiç çalışmayan, silinen ya da hep düşen yedek görevi de böylece görünür. E-posta göndermez. |
| `register-task.ps1` | Yönetici oturumunda bir kez: olay günlüğü kaynağını oluşturur, `backup.ps1`'i Görev Zamanlayıcı'ya günlük 02:30 (SYSTEM, oturumsuz, en çok 4 saat, üst üste binmez) ve `check-backup.ps1`'i günlük 08:00 (`-CheckAt`, görev `Blackrose Yedek Denetimi`) kaydeder. |

Hepsi `-WhatIf` destekler (yalnız planı yazar).

## Sırlar

- Betikler şifre parametresi almaz. `-PgPassFile <yol>` → `PGPASSFILE`; yoksa `PGPASSWORD` ya da `%APPDATA%\postgresql\pgpass.conf`.
- `pgpass.conf` satırı: `localhost:5432:*:blackrose:<parola>`. Dosya depo dışında (ör. `C:\blackrose\secrets\pgpass.conf`), ACL yalnız SYSTEM + Yöneticiler: `icacls C:\blackrose\secrets\pgpass.conf /inheritance:r /grant:r SYSTEM:R Administrators:F`.
- Görev tanımına yalnız dosya **yolu** yazılır.

## Şifreleme anahtarı — yedeğin parçasıdır (ZORUNLU)

Veritabanı yedeği tek başına **yeterli değildir**. `TOTP_ENCRYPTION_KEY` (`app.security.totp-key`) tek anahtardır ve şunları şifreler (ayrı tuzlarla, `CryptoConfig`, `PersonalDataProtector`):

- kullanıcı ve SaaS yöneticisi 2FA gizli anahtarları (`totp_secret`),
- şirket e-belge entegratörü şifreleri,
- kişisel veriler (`*_enc`: T.C. kimlik no vb.) ve arama/tekillik özetleri (`*_hash`, HMAC aynı anahtarla).

Anahtarsız (ya da farklı anahtarla) geri yüklenen veritabanında bu alanlar **çözülemez**: 2FA'lı herkes kilitlenir (her hesap tek tek sıfırlanmak zorunda), e-belge gönderimi durur, kişisel veri okunamaz ve özetler tutmadığı için T.C. no ile arama/tekillik bozulur. Kayıp anahtar geri getirilemez.

**Paket 5 (P5-B3) sonrası:** kişisel veriler (`*_enc`) artık ayrı `PII_ENCRYPTION_KEY` ile şifrelenir; arama/tekillik özetleri (`*_hash`) hâlâ `TOTP_ENCRYPTION_KEY`'e bağlıdır. İki anahtar da (döndürme sürüyorsa `PII_ENCRYPTION_KEY_PREVIOUS` de) kasada ayrı ayrı saklanır. `PII_ENCRYPTION_KEY` döndürülebilir (yordam: `docs/URETIM_KURULUM.md` "Kişisel veri anahtarı"); `TOTP_ENCRYPTION_KEY` döndürülemez.

Bu yüzden:

1. Servisin **WinSW XML'i** (`C:\blackrose\app\blackrose.xml`: `TOTP_ENCRYPTION_KEY`, `JWT_SECRET`, `DB_PASSWORD`, posta/S3/e-belge sağlayıcı anahtarları) ve `pgpass.conf` **sunucu dışında** ayrıca saklanır: parola yöneticisi (kasa) ya da şifreli arşiv; erişim en az iki kişide. Yedek sunucusuyla aynı yerde düz metin tutulmaz.
2. XML her değiştiğinde (anahtar dönüşü, yeni değişken) kasadaki kopya güncellenir ve tarihi yazılır. `TOTP_ENCRYPTION_KEY` **değiştirilmez**; değişirse eski veriler çözülemez (anahtar dönüşü için ayrı göç gerekir, şu an yok).
3. `JWT_SECRET` kaybı veri kaybettirmez (yalnız oturumlar düşer) ama yine kasada tutulur.

## Canlı öncesi: dışarıdan geri yükleme provası (bir kez, ZORUNLU)

Canlıya geçmeden önce felaket senaryosu **sunucu dışındaki kopyalarla** denenir:

1. Yalnız sunucu dışı yedek klasöründeki son `.dump` + `.sha256` + dosya `.zip`'i ve kasadaki XML kopyasını kullanın (sunucudaki yerel yedeklere dokunmayın).
2. Başka bir makinede (ya da aynı sunucuda ayrı veritabanında) `restore.ps1 ... -TargetDb blackrose_prova -CreateDatabase -MigrationRoot ...` ile geri yükleyin.
3. Uygulamayı kasadaki XML'in değerleriyle (`DB_URL` prova veritabanını göstersin, ayrı port) başlatın; bir kiracı kullanıcısı **2FA koduyla** giriş yapar (anahtar doğru mu), T.C. no'lu bir cari açılır (kişisel veri çözülüyor mu), dosya eki indirilir.
4. Sonuç bu belgenin sonuna tarih + kişi + süreyle yazılır; prova veritabanı silinir.

## Her dağıtım öncesi: göç provası

Yeni jar üretime konmadan önce, yeni göçlerin gerçek veriyle çalıştığı denenir (hatalı göç tüm kiracıları `FAILED`'a düşürebilir; kurtarma: KILIT_ACMA 4.1):

```powershell
# 1. Son yedeği boş veritabanına aç
.\restore.ps1 -BackupFile D:\blackrose-yedek\<son>.dump -TargetDb blackrose_goc_prova -CreateDatabase `
    -PgPassFile C:\blackrose\secrets\pgpass.conf
# 2. Yeni jar'ı prova veritabanına karşı ayrı portta aç (üretim servisine dokunmadan)
$env:DB_URL = 'jdbc:postgresql://localhost:5432/blackrose_goc_prova'; $env:SERVER_PORT = '18080'
java -jar C:\blackrose\yeni\blackrose-backend.jar --spring.profiles.active=prod
# 3. Günlükte: "Tenant migration başarısız" ve "Açılışta yarım kalan kurulum" OLMAMALI; admin ve her tenant şemasında
#    flyway_schema_history'de success = false kayıt olmamalı. Sonra Ctrl+C.
# 4. Temizlik
& 'C:\Program Files\PostgreSQL\15\bin\psql.exe' -U blackrose -d postgres -c 'DROP DATABASE blackrose_goc_prova;'
```

- Prova oturumu üretimle aynı `TOTP_ENCRYPTION_KEY`'i kullanır (XML'deki değerler oturuma ortam değişkeni olarak verilir) ama dışarıya iş yapmasın diye SMTP/BulkMail değişkenleri verilmez, ödeme ve e-belge sağlayıcısı `mock` yapılır (`APP_SAAS_PAYMENT_PROVIDER=mock`, `APP_INTEGRATION_EDOCUMENT_PROVIDER=mock`). Uygulamada zamanlanmış işler (faturalama, e-belge durum sorgusu, günlük özet) vardır: prova yalnız açılış ve göçler bitene kadar sürer, "Started" satırı görülünce kapatılır.
- Prova başarısızsa dağıtım yapılmaz.

## Üretim kurulumu

```powershell
# Yönetici PowerShell
cd C:\blackrose\ops\backup
.\register-task.ps1 -BackupDir D:\blackrose-yedek -FilesRoot D:\blackrose\data\files `
    -OffsiteDir \\<yedek-sunucusu>\blackrose -PgPassFile C:\blackrose\secrets\pgpass.conf `
    -RetentionDays 14 -OffsiteRetentionDays 30
Start-ScheduledTask -TaskName 'Blackrose Gunluk Yedek'   # ilk deneme
Get-EventLog -LogName Application -Source BlackroseBackup -Newest 5
```

- `-FilesRoot` = uygulamanın `FILES_ROOT` (`app.files.root`) değeri. `FILE_STORAGE=s3` ise dosyalar kovadadır; o zaman `-FilesRoot` verilmez (betik uyarı yazar) ve kova sürümleme/yaşam döngüsü ile korunur.
- Sunucu dışı hedef: SYSTEM hesabı ağ paylaşımına **bilgisayar hesabı** (`ALANADI\VDS$`) ile erişir; paylaşımda o hesaba yazma izni verilir. Alan yoksa `-RunAsUser` ile yerel bir yedek kullanıcısı kullanılır — ancak S4U oturumu ağ kaynaklarına erişemez; bu durumda sunucu dışı kopya için görevi parola kayıtlı kullanıcıyla (Görev Zamanlayıcı arayüzünden "Kullanıcı oturum açmış olsun ya da olmasın çalıştır") yeniden kaydetmek ya da yedek klasörünü ayrı bir eşitleme aracıyla dışarı taşımak gerekir.
- Saklama: yerelde 14, dışarıda 30 gün; her durumda en yeni `-MinKeep` (3) yedek silinmez. Temizlik yalnız başarılı çalışmadan sonra yapılır.
- İzleme: Uygulama günlüğünde `BlackroseBackup` olay 1001 (başarısız), 1002 (sunucu dışı kopya yok) ve 1003 (26 saattir başarılı yedek yok) için uyarı kuralı kurulur; 1003'ü `check-backup.ps1` her sabah üretir. Elle denetim: `.\check-backup.ps1` (çıkış 0 = son 26 saatte başarılı yedek var).

## Geri yükleme (olay anı ya da aylık prova)

```powershell
.\restore.ps1 -BackupFile D:\blackrose-yedek\blackrose_blackrose_<zaman>.dump `
    -TargetDb blackrose_restore_test -CreateDatabase -PgPassFile C:\blackrose\secrets\pgpass.conf `
    -MigrationRoot C:\blackrose\src\backend\src\main\resources\db\migration -CompareDb blackrose `
    -FilesZip D:\blackrose-yedek\blackrose_files_<zaman>.zip -FilesTarget D:\restore-files
```

Gerçek felakette: uygulama havuzu (IIS/Java servisi) durdurulur → yeni boş veritabanına geri yüklenir (`-CompareDb` verilmez, `-MigrationRoot` çalışan sürümün deposu) → bağlantı dizesi yeni veritabanına çevrilir ya da eski veritabanı yeniden adlandırılıp yenisi `blackrose` yapılır → dosyalar `FILES_ROOT`'a açılır → uygulama başlatılır. `--no-owner` ile nesnelerin sahibi geri yüklemeyi yapan kullanıcı olur; uygulama aynı kullanıcıyla bağlanmalıdır. Prova veritabanı iş bitince silinir: `DROP DATABASE blackrose_restore_test;`.

## Prova (2026-11-19, yerel)

Kaynak: `docker compose` PostgreSQL 16 (`blackrose`: `admin` + `tenant_acme` + `tenant_kara`). Bu makinedeki istemci araçları PostgreSQL 15 (üretimle aynı) ve `pg_dump` 15 sürüm uyuşmazlığı nedeniyle 16 sunucusunu yedeklemeyi reddeder. Bu yüzden compose veritabanı geçici bir `postgres:15-alpine` kapsayıcısına (`127.0.0.1:55432`) düz SQL olarak aktarıldı ve betikler **üretimle aynı sürüm** (sunucu 15.20, araçlar 15.18) üzerinde koşuldu. Kapsayıcı prova sonunda silindi (`blackrose_restore_test` onunla birlikte gitti).

```text
> .\backup.ps1 -DbPort 55432 -PgPassFile <prova>\pgpass.conf -BackupDir <prova>\yedek -FilesRoot <prova>\files -OffsiteDir <prova>\offsite
[INFO] Yedek başladı: blackrose@localhost:55432/blackrose
[INFO] Veritabanı yedeği: ...\blackrose_blackrose_20261119_213732.dump (1.15 MB, 231 tablo, sha256 7c794cf8…506348c)
[INFO] Dosya yedeği: ...\blackrose_files_20261119_213732.zip (0 MB, sha256 1c342b24…eddf8c)
[INFO] Sunucu dışı kopya tamam: <prova>\offsite
[INFO] Blackrose yedeği tamam: ...\blackrose_blackrose_20261119_213732.dump (1.15 MB)
[WARN] Olay günlüğüne yazılamadı (kaynak 'BlackroseBackup' yönetici olarak bir kez oluşturulmalı) ...
exit=0

> .\restore.ps1 -BackupFile ...\blackrose_blackrose_20261119_213732.dump -TargetDb blackrose_restore_test -CreateDatabase `
    -DbPort 55432 -PgPassFile <prova>\pgpass.conf -CompareDb blackrose -MigrationRoot backend\src\main\resources\db\migration `
    -FilesZip ...\blackrose_files_20261119_213732.zip -FilesTarget <prova>\files-geri
[INFO] SHA-256 özeti doğrulandı.
[INFO] Veritabanı oluşturuldu: blackrose_restore_test
[INFO] pg_restore tamam (75,6 sn).
[INFO] Şema|tablo: admin|13, public|0, tenant_acme|109, tenant_kara|109
[INFO] Flyway admin: son sürüm V8, 9 kayıt, 0 başarısız
[INFO] Flyway tenant_acme: son sürüm V41, 42 kayıt, 0 başarısız
[INFO] Flyway tenant_kara: son sürüm V41, 42 kayıt, 0 başarısız
[INFO] Depo son migration: admin V8, tenant V41
[INFO] Kaynak (blackrose) ile şema/tablo sayısı ve Flyway geçmişi eşleşti.
[INFO] Dosyalar açıldı: <prova>\files-geri (2 dosya)
[INFO] Geri yükleme ve Flyway denetimi BAŞARILI: blackrose_restore_test
exit=0
```

Olumsuz yollar:

| Durum | Sonuç |
|---|---|
| Dolu hedefe ikinci geri yükleme | `Hedef veritabanı boş değil (231 tablo)` · exit=1 |
| `.sha256` bozuk | `SHA-256 tutmuyor` · exit=1, veritabanı oluşturulmadı |
| `backup.ps1` erişilemeyen port | `pg_dump başarısız (çıkış kodu 1): Connection refused` · yarım `.dump` silindi · exit=1 |
| 40 günlük eski yedek, `-RetentionDays 14 -MinKeep 1` | `Saklama süresi doldu, silindi` (+ `.sha256`) |

Olay günlüğü uyarısı beklenen: prova yönetici olmayan oturumda koştu; üretimde kaynak `register-task.ps1` ile oluşturulur. `pg_restore` süresi (75 sn / 1 MB) Docker Desktop ağ katmanından; yerel sunucuda belirgin kısalır.

Sözdizimi denetimi (PSScriptAnalyzer kurulu değil): betikler `[Parser]::ParseFile` ile 0 hata; `powershell -NoProfile -Command "& { . ./backup.ps1 -WhatIf }"` (ve `restore.ps1 -BackupFile x.dump -WhatIf`, `register-task.ps1 -WhatIf`) exit=0, yalnız plan yazdı.

2026-11-19 ek (danışman düzeltmeleri): `backup.ps1` (olay 1002), `register-task.ps1` (denetim görevi) ve yeni `check-backup.ps1` için dört betik `[Parser]::ParseFile` ile 0 hata; `backup.ps1 -WhatIf` `-OffsiteDir` yokken uyarı yazdı; `register-task.ps1 -WhatIf` iki görevi planladı; `check-backup.ps1 -WhatIf` exit=0; `check-backup.ps1 -EventSource BlackroseYokTest -Hours 1` (olayı olmayan kaynak) uyarı yazdı, exit=1 (yönetici olmayan oturumda olay kaynağı oluşturulamadığı için olay günlüğüne yazamadığını da bildirdi).
