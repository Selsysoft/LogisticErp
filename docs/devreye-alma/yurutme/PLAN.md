# Devreye Alma Koşusu — Uygulama Planı (Paket 1–4b)

> **Ajanlar için:** yalnız kendi kartını uygula. Ölçüt: [05_UYGULAMA_STANDARTLARI.md](../05_UYGULAMA_STANDARTLARI.md) (kart sonu kontrol listesi §8). Backend servis/uçlarda `superpowers:test-driven-development`, bitirmeden önce `superpowers:verification-before-completion`. Keşfettiğin yol/karar kartın "Notlar" satırına yazılır (orkestratör işler).

**Hedef:** pilot eşiğinin (E1) kod tarafı — DA-0 geliştirme satırları, DA-T T0–T2, DA-2, DA-1 öncelikli satırlar.
**Kaynak:** [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md) (satır no), [04_TASARIM_PLANI.md](../04_TASARIM_PLANI.md), [06_YURUTME_PROMPTU.md](../06_YURUTME_PROMPTU.md).
**Yığın:** Spring Boot 3.5 / Java 21, PostgreSQL 16 (+15 uyumu), Flyway; React 18 + MUI + TanStack Query v5 + vitest; Playwright.

## Genel kısıtlar

- Dal `zto-finans-eklemeleri`; commit yalnız orkestratör, paket sonunda. Push yok. Üretim sunucusuna bağlantı yok.
- Sürücü uygulamasına (PWA, `FE/pages/driver*`) dokunulmaz. ZTO finans ekran içeriği ve ürün adı metni değişmez.
- Sürücü ücreti alanı yazılmaz (DA-9). Takip sağlayıcı ayar ekranı/Arvento yok (DA-5).
- Migration yalnız aşağıdaki tablodaki numarayla. Aynı anda iki ajan `mvn` koşmaz (backend kartları tek zincirde sırayla).
- Kartın "Dosyalar" listesi sahipliktir; dışına çıkmak gerekirse rapora yaz.

## Migration tablosu (ayrıldı, 2026-11-19)

Taban: tenant V41, admin V8.

**Kural (danışman, P1):** Flyway `outOfOrder` kapalı. Numaralar yalnız artan sırayla kullanılır; ayrılıp kullanılmayan numara **iptal sayılır**, sonradan doldurulmaz. Pilot (ilk canlı) dağıtımından sonra yalnız "en yüksek + 1" kuralı geçerli. Canlıda uygulanmış göç dosyası yerinde düzeltilmez; düzeltme yeni numarayla. Her paket sonunda göç IT'leri ve paketin yeni IT'leri `-Dit.postgres.image=postgres:15-alpine` ile de koşulur.

| No | Şema | Kart | İçerik |
|---|---|---|---|
| admin V9 | admin | P1-B1 | SaaS yöneticisi kilit açma için gerekirse (ör. `must_change_password`, `totp` sıfırlama alanı). Gerekmezse boş kalır, numara kullanılmaz. |
| tenant V42 | tenant | P2-M | 2.1 `vehicle_driver_assignment`, `tractor_trailer_assignment` (geçerlilik tarihli) |
| tenant V43 | tenant | P2-M | 2.2 `vehicle_odometer_reading`; `shipment_leg.start_odometer/end_odometer/actual_km` |
| tenant V44 | tenant | P2-M | 2.3–2.5, 2.8 araç alanları (takip sağlayıcı, cihaz seri, şasi/motor/ruhsat, kasa tipi, soğutma, kapasite, açıklama, piyasa aracı carisi/şoför) + `tracking_provider` asgari tablosu (yalnız ad/etkin; ayar ekranı DA-5) |
| tenant V45 | tenant | P2-M | 2.9 `personnel_document_type` + sürücü belge bağlantısı |
| tenant V46 | tenant | P2-M | 2.4/2.10/2.11 sürücü: işe giriş, uyruk, `national_id_enc/hash/masked`, `address_enc`; `branch_id` veri düzeltme + NOT NULL |
| tenant V47 | tenant | P2-M | 2.12 `shipment_leg` taşeron plaka/dorse/şoför adı/telefon |
| tenant V48 | tenant | P3-S1 | 1.3/1.16 yük kalemi fiş/kantar no, ağırlık; tonaj hesaplama için alanlar |
| tenant V49 | tenant | P3-S1 | 1.1 `shipment_change_log` (alan düzeyi) |
| tenant V50 | tenant | P3-C1 | 1.5 `shipment.quote_id` (+ `quote_line` bağlantısı) |
| tenant V51 | tenant | P3-F1 | 1.7 `fleet_settings` zorunlu belge kümesi + politika (BLOCK/WARN) |
| tenant V52 | tenant | P4-B1 | D-15 kısmi bedelle iptal (iptal bedeli/iptal gideri izi gerekirse); Paket 3'te kullanılmadı, Paket 4'e devredildi |
| tenant V53 | tenant | P4-B2 | 1.17 sefer durakları, 1.18 yükleme/teslim noktası kartı (enlem/boylam) |
| tenant V54 | tenant | P4-B2 | 1.40 masrafın sahibi (müşteriye yansıtılacak/bize ait, yansıtılacak müşteri, fatura bağı) |
| tenant V55 | tenant | P4-B3 | 3.14 kullanıcı yönetimi (ör. `must_change_password`, gerekirse) |
| admin V10 | admin | P1 düzeltme | **Kullanıldı:** kiracı kurulum planı/deneme süresi (`V10__tenant_provisioning_plan.sql`). V9 da kullanıldı: `V9__add_saas_admin_token_version.sql`. |
| admin V11 | admin | P4-B3 | 3.15 (ilk yarı) kiracıya özel plan sınırları |

---

## Paket 1 — Canlı ortam güvencesi + tema ve kabuk

Zincirler (eşzamanlı en çok 3): **A** P1-B1 → P1-B2 → P1-B3 → P1-R1 · **B** P1-F0 → P1-F1 → P1-F2 · **C** P1-F3.

### P1-B1 — Kilit açma uçları (02: 0.9) · backend · M
- **Dosyalar:** `S/identity/web/IdentityAdminController.java`, `S/identity/service/` (yeni `UserSecurityAdminService` ya da `AuthService` eki), `S/identity/domain/UserAccount.java`, `S/identity/domain/AuditEvent.java`, `S/identity/service/SaasAuthService.java`, `S/identity/domain/SaasAdmin.java`, yeni `S/saas/web/AdminSaasAdminsController.java` + servis, `S/tenant/service/TenantService.java`, `S/tenant/web/AdminTenantController.java`, ilgili DTO'lar; admin V9 (gerekirse). Testler `backend/src/test/.../identity`, `.../saas`, `.../tenant`.
- **İşler:**
  1. Kiracı kullanıcısı 2FA sıfırlama: `POST /api/v1/identity/users/{id}/two-factor/reset` (`USER_MANAGE`) → TOTP kapatılır, kullanıcının oturumları (refresh token) iptal, `AuditEvent.USER_TWO_FACTOR_RESET`.
  2. SaaS yöneticisi listesi/ekleme: `GET/POST /api/v1/admin/saas-admins` (ikinci yönetici; e-posta + geçici şifre ya da davet, mevcut posta altyapısı).
  3. SaaS yöneticisi şifre ve 2FA sıfırlama: `POST /api/v1/admin/saas-admins/{id}/password-reset`, `/{id}/two-factor/reset`; **kendi hesabına uygulanamaz** (422 `SELF_RESET_NOT_ALLOWED`); son etkin yönetici silinemez/kilitlenemez.
  4. Tek yönetici kilitlenirse: sunucu ortam değişkeniyle tek seferlik kurtarma (ör. `BLACKROSE_SAAS_RECOVERY_EMAIL` açılışta o yöneticinin 2FA'sını sıfırlar ve olayı denetime yazar) — `SaasAuthService.run()` bootstrap'ı örnek; `docs/URETIM_KURULUM.md`'ye değil `docs/devreye-alma/yurutme/KILIT_ACMA.md`'ye talimat.
  5. Takılan kiracı kurulumu: `POST /api/v1/admin/tenants/{code}/retry-provisioning` — durum `FAILED` ya da 15 dk'dan eski `PROVISIONING` ise göçü yeniden koşar; aksi 409 `TENANT_NOT_RECOVERABLE`. Denetim olayı.
- **Kabul:** her uç için IT (başarılı, 403, kendi hesabına 422, kiracı kullanıcısı admin ucuna 401/403); kurtarma değişkeni birim testi; `KILIT_ACMA.md` yazıldı.
- **Test:** `-Dit.test='*TwoFactorReset*IT,*SaasAdmin*IT,*TenantRecovery*IT'` (ajan adlandırır).

### P1-B2 — PostgreSQL 15 test uyumu (02: 0.10) · backend · S
- **Dosyalar:** `backend/src/test/java/org/ece/blackrose/AbstractIntegrationTest.java` (satır 41), `backend/pom.xml` (özellik), `.github/workflows/` (elle tetiklenen ya da haftalık PG15 işi), `docs/YEREL_CALISTIRMA.md` (bir paragraf).
- **İş:** görüntü `System.getProperty("it.postgres.image", "postgres:16-alpine")`; pom'da `it.postgres.image` özelliği failsafe'e geçer. PG15 ile seçili IT kümesi koşulur (`-Dit.postgres.image=postgres:15-alpine`); uyumsuzluk varsa düzelt ya da raporla.
- **Kabul:** `mvn ... -Dit.postgres.image=postgres:15-alpine -Dit.test='AuthIT,ShipmentIT,LedgerServiceIT' verify` yeşil (ad yoksa benzerleri). Tam PG15 koşusu orkestratörün paket sonu işi değildir; "Ertelenen kontroller"e yazılır.

### P1-B3 — Yedek ve geri yükleme (02: 0.2, 0.3) · depo · S
- **Dosyalar:** `ops/backup/` (yeni): `backup.ps1` (pg_dump `-Fc` tüm veritabanı, yüklenen dosya klasörü zip, saklama günü, sunucu dışı kopya hedefi parametre, başarısızlıkta çıkış kodu ≠ 0 ve olay günlüğü), `restore.ps1` (boş veritabanına `pg_restore`, ardından Flyway sürüm denetimi), `register-task.ps1` (Windows Görev Zamanlayıcı, günlük 02:30); `docs/devreye-alma/yurutme/YEDEK_GERI_YUKLEME.md`.
- **İş:** üretim Windows VDS + PostgreSQL 15 (IIS + Java). Betikler PowerShell 5.1 uyumlu, şifre `PGPASSFILE`/ortam değişkeninden, depoda sır yok. **Prova:** yerelde docker compose PG'den yedek al → yeni boş veritabanına (ör. `blackrose_restore_test`) geri yükle → şema/tablo sayısı ve `flyway_schema_history` eşleşmesi; çıktı belgeye yazılır.
- **Kabul:** prova çıktısı belgede; betikler `PSScriptAnalyzer` yoksa en az `powershell -NoProfile -Command "& { . ./backup.ps1 -WhatIf }"` sözdizimi denetimi.

### P1-R1 — Depo temizliği (02: 0.12) · depo · S · effort low
- **Dosyalar:** `docs/URETIM_KURULUM.md`, kök `FundTransactionQueryIT.java`, kök `IntercompanyTransferIT.java`, yeni `.gitattributes`.
- **İş:** `URETIM_KURULUM.md` satır 184 sonrası yapıştırılmış sohbet metni kaldırılır; içindeki işe yarar Windows Server/PostgreSQL 15 kurulum adımları **parolasız** olarak düzgün bir bölüme dönüştürülür (parolalar `<...>` yer tutucu). Kök IT dosyaları `backend/src/test/.../finance/` altındakilerle farklı: farkı incele; kökte olup backend'de olmayan test varsa backend dosyasına taşı (o zaman hedefli testi koş), sonra kök dosyaları sil. `.gitattributes`: `* text=auto`, `*.sh text eol=lf`, `*.ps1 text eol=crlf`, `*.cmd text eol=crlf`, ikili türler `binary`. **`git add --renormalize` çalıştırılmaz.**
- **Kabul:** belge parolasız ve tutarlı; kök IT dosyaları yok; `.gitattributes` var.

### P1-F0 — Tasarım taban görüntüleri (DA-T T0) · frontend · S
- **Dosyalar:** yeni `frontend/e2e/visual-baseline.spec.ts` (yalnız `VISUAL_SNAPSHOT_DIR` tanımlıyken koşar, aksi `test.skip`), `docs/devreye-alma/yurutme/gorseller/once/`.
- **İş:** e2e yığını (`docker compose -f docker-compose.e2e.yml up -d --build`, `frontend/playwright.config.ts`, `tenant.setup.ts`) üzerinde 5 MUI sayfası (ana sayfa, sefer listesi, sefer detayı, araç listesi, teklif listesi) + kabuk + 3 ZTO ekranı (cari listesi, banka/kasa, ödemeler) → geniş (1440×900) ve dar (390×844) PNG. Ad: `<ekran>-<geniş|dar>.png`.
- **Kabul:** `once/` altında 18 görüntü; spec CI'da atlanır. Bu kart P1-F1'den **önce** biter.

### P1-F1 — Tema (DA-T T1) · frontend · M
- **Dosyalar:** `frontend/src/theme.ts` (+ yanında `theme.test.ts`), Open Sans içe aktarımı (`main.tsx` ya da `index.css` — paket kurulu).
- **İş:** 05 §5 tokenları; bileşen ayarları (Button 36 px/600/köşe 4/gradyan yok, Paper/Card gölge, TableCell başlık zemini ve 37 px satır, Tabs, Chip 22 px pastel, Alert, Dialog, OutlinedInput kenarı `#767676`+, `:focus-visible` çerçevesi, `forced-colors` kenar yedeği). Sayfalara dokunulmaz.
- **Kabul:** `theme.test.ts` tokenları doğrular; `npx vitest run` tümü yeşil (görsel kaynaklı kırılan test varsa güncellenir, liste raporda).

### P1-F2 — Kabuk (DA-T T2) · frontend · M
- **Dosyalar:** `frontend/src/components/AppShell.tsx`, `AppShell.test.tsx`, `BrandLogo.tsx`, menü tanımı (AppShell içinde ya da yanında), `frontend/src/zto/styles/zto-overrides.css` (yalnız kabuk ölçüsü), ZTO kabuk yüksekliği bekleyen e2e/vitest dosyaları, `frontend/src/locales/*` (menü bölüm başlıkları).
- **İş:** 56 px dolu üst çubuk + logo kutusu + kullanıcı menüsü (sürüm bilgisi burada); 240 px koyu gruplu yan menü (bölüm başlıkları), etkin öğe sol şerit; 56 px ikon rayına daraltma (tercih `localStorage`, ray öğelerinde `aria-label` + `Tooltip`); "İçeriğe atla"; içerik dolgusu 16 px. Menü bağlantı metinleri ve hedefleri değişmez (e2e seçicileri). Bilinen kırılan iki test: `AppShell.test.tsx` dolgu 24 px beklentisi; ZTO finans e2e üst çubuk 64 px beklentisi.
- **Kabul:** vitest yeşil; e2e beklentileri güncellendi; daraltılmış rayda erişilebilir ad testi.

### P1-F3 — "Tümü" 200 satır kesilmesi (02: 1.30) · frontend · S
- **Dosyalar:** `frontend/src/zto/components/dataTableLogic.ts` (`toPageRequest`, satır 419) + testi; "Tümü" uyarısını gösteren ZTO tablo bileşeni (yalnız uyarı satırı); `backend/src/main/resources/application.yml:38` **değişmez**.
- **İş:** sunucu sınırı 200. "Tümü" seçiminde istemci sayfa boyutunu 200'e sınırla; `totalElements > 200` ise tablonun üstünde uyarı ("İlk 200 kayıt gösteriliyor; süzgeçle daraltın ya da dışa aktarın") — `role="status"`. ZTO ekran düzeni başka türlü değişmez.
- **Kabul:** birim test: maxSize 200, uyarı koşulu; `npx vitest run src/zto/components`.

---

## Paket 2 — Filo temel verisi (DA-2)

Sıra: **P2-M** (tek ajan, V42–V47) → paralel **P2-A** ve **P2-B** (backend; ikisi aynı modül, `mvn` çakışmasın diye **P2-B worktree** ya da sırayla — orkestratör karar verir) → **P2-UI1**, **P2-UI2** (frontend paralel) → **P2-I** (2.6 içe aktarma, L; kalmazsa Paket 3 sonuna).

| Kart | 02 satırları | Dosyalar (sahiplik) | Kabul |
|---|---|---|---|
| P2-M | 2.1–2.5, 2.8–2.12 migration | `db/migration/tenant/V42`–`V47`, ilgili `domain` varlıkları + `FleetRepositories` | boş ve dolu şemada göç IT'si; `driver.branch_id` boş kayıtlar ilk iş yerine atanır (otonom karar: en eski etkin iş yeri). **Hiç iş yeri olmayan kiracıda V46 düşmemeli** (sürücü yoksa kısıt koyulur; sürücü var iş yeri yoksa varsayılan iş yeri oluşturulur ya da kısıt ertelenir — testle). Atamanın LIMITED kullanıcıların sürücü görünürlüğünü değiştirdiği GUNLUK'a yazılır. |
| P2-A | 2.1, 2.2 | yeni `fleet/service/AssignmentService`, `OdometerService`; `FleetController` eşleme/km uçları; `DispatchService.assign` varsayılan doldurma; `FleetDtos` | atama ve değişim geçmişi; çakışan aralık 422; km geriye 422; yeni etapta araç seçilince sürücü/dorse varsayılan gelir (IT) |
| P2-B | 2.3, 2.4, 2.5, 2.8, 2.9, 2.10, 2.11, 2.12 | `FleetRegistryService`, `FleetDtos`, `FleetMapper`, yeni `PersonnelDocumentTypeService`; `DispatchService` taşeron alanları (2.12, P2-A'dan sonra) | T.C. no şifreli/hash/maskeli, yanıt maskeli; sürücü iş yerisiz kaydedilemez; taşeron etabı plaka/şoför saklar; belge tipi CRUD |
| P2-UI1 | 2.1–2.5, 2.8 | `FE/pages/fleet/VehiclesPage.tsx` ve yeni `VehicleDetailPage.tsx` (özet + sekmeler: eşleme geçmişi, km, cihaz/belgeler) | araca sürücü/dorse ata-değiştir, geçmiş görünür; km gir; sağlayıcı listesi boşsa alan gizli |
| P2-UI2 | 2.4, 2.9, 2.10, 2.7 | `FE/pages/fleet/DriversPage.tsx` (+ detay), belge tipi ekranı, araç listesi tür/durum süzgeci, `FE/pages/operations/ShipmentsPage.tsx` araç/sürücü kolonu+süzgeç | süzgeçler çalışır; eksik belge rozeti |
| P2-I | 2.6 | yeni `fleet/service/FleetImportService` (.xlsx şablon, önizleme, ya-hep-ya-hiç), uç + ekran | 75 satırlık örnek dosya önizleme + tek işlemde kayıt; hatalı satırda hiçbiri yazılmaz |

**Paket 2 kabul:** 06 §4 Paket 2.

---

## Paket 3 — Sefer çekirdeği (DA-1 öncelikli)

| Kart | 02 satırları | Dosyalar (sahiplik) | Kabul |
|---|---|---|---|
| P3-S1 | 1.3 + 1.16 → 1.1 → 1.2 (tek iz, sırayla) | `shipment/service/ShipmentService`, `ShipmentCargo`, yeni `ShipmentChangeLogService`, `DispatchService` (değişim/iptal), `ShipmentDtos`; V48, V49 | çoklu yük kalemi + tonaj kalemlerden; duruma göre düzenleme kuralı (PLANNED tam, LOADED/IN_TRANSIT kısıtlı, DELIVERED+ yalnız not); eski/yeni değer günlükte; yoldaki seferde araç değişimi etap geçmişiyle; yoldaki sefer iptali |
| P3-C1 | 1.4, 1.5 | `crm/service/QuoteService` (e-posta gönderimi `AccountMailer.sendNotice` + PDF eki ya da süreli bağlantı), yeni `QuoteToShipmentService`; V50 | teklif e-postası Mailpit'e düşer (IT'de `RecordingMailerConfig`); kabul edilmiş tekliften tek eylemle sefer, aynı teklif ikinci kez sefere dönmez (409) |
| P3-F1 | 1.7 | `fleet/domain/FleetSettings`, ayar ucu, `DispatchService.assign` belge denetimi (P3-S1'den sonra), ayar ekranı; V51 | K belgesi dolmuş araç "engelle"de 422, "uyar"da uyarıyla atanır |
| P3-L | 1.14 (sunucu) | `shipment/repository` liste sorgusu, `ShipmentController` liste + yeni `GET /shipments/facets`, `ShipmentDtos`; migration yok | sunucu taraflı süzgeç (durum grubu, müşteri, araç/plaka, dorse, sürücü, iş yeri, tarih aralığı, taşeron/özmal) çoklu değerli; `facets` her süzgeç alanı için değer+adet döndürür ve **diğer süzgeçler uygulanmış** (kaskad) sayar; değer araması `?facet=plate&q=34`; LIMITED kapsamı; IT |
| P3-UI | 1.14, 1.15 + D-10 | `FE/pages/operations/ShipmentsPage.tsx`, yeni ortak `FE/components/filters/FacetFilterBar.tsx` (+ `FacetFilterCard`), yeni `ShipmentDrawer.tsx`, yeni sefer formu, `ShipmentDetailPage` yük kalemleri/düzenleme/değişim, `LegsSection` | **Liste kalıbı (kullanıcı, 2026-11-20; örnek ZtoFabrikaHAL `SalesProductLogistic/Index`):** üstte durum grubu çipleri = sayaç + süzgeç (Yolda / Teslim edilmedi / Teslim edildi / Planlandı / İptal; adetler `facets`'ten); altında dinamik süzgeç kartları (müşteri, plaka, sürücü, iş yeri, tarih) — çoklu seçim, değer çoksa kart içi arama (plaka), etkin süzgeç özeti + "Temizle", süzgeç URL'de; tablo bir sefer = bir satır, açılınca etaplar/yük kalemleri; satırda yalnız sıradaki durum adımı düğmesi + işlem menüsü; izin verilmeyen geçiş pasif ve nedeni yazılı. **Az ekran:** düzenleme, araç/sürücü/dorse değişimi, etap km'si ve taşeron plaka/şoför girişi (D-10), belge ekleri, değişiklik günlüğü tek sağ çekmecede sekmelerle; ayrı sayfa açılmaz. Kolonlarda kararlı `id`; sade yeni sefer formu (gelişmiş alanlar katlanır). |

Sıra: P3-S1 → (P3-C1, P3-F1 paralel değil; backend tek zincir) → P3-L → P3-UI. `FacetFilterBar` ortak bileşendir; Paket 4'te (DA-T T3 + DA-R R.1–R.2) tüm listelere (araç, sürücü, cari, fatura…) yayılır ve araç kartında bilgi + belge + eşleme + km aynı çekmece/sayfada toplanır (P2'deki `VehicleDetailPage` bu ilkeye göre gözden geçirilir).

**Paket 4'e eklenecek kartlar (02 kararları 24, 26; 2026-11-20):** P4-U1 = 3.14 kullanıcı yönetimi (yöneticinin şifre tanımlaması/sıfırlaması, ilk girişte değiştir, devre dışı/etkin, oturum düşürme, denetim; tenant migration gerekirse sıradaki boş V). P4-U2 = 3.15 ilk yarı: kiracıya özel plan sınırı (admin migration V11, SaaS konsol formu, `PlanLimitService` önce kiracı değerini okur). 3.15 ikinci yarı (`DRIVERS`) ve 3.16 Paket 4'e girmez. 1.40 (masrafın sahibi, müşteriden tahsil edilecekler, kapanış uyarısı) Paket 4'teki devreden DA-1 satırlarıyla birlikte yazılır; 1.11 toplu faturaya ek kalem bağı orada kurulur.

**Paket 3 kabul:** 06 §4 Paket 3 + liste kalıbı: durum çipleri sayaç ve süzgeç, plaka kartında arama, süzgeç URL'de, çekmeceden araç değişimi. Yapılmayan DA-1 satırları "Devreden işler"e.

---

## Paket 4 — Pilot öncesi tamamlayıcılar (2026-11-20, kullanıcı: "Paket 4'e devam et")

Kaynak kararlar: 02 karar 15–43, GUNLUK D-9, D-15, D-16. **Bu pakette yok:** DA-T T3 beş ekranlık tasarım pilotu ve DA-R R.1–R.2 ortak ızgara (kullanıcı onaylı tasarım turu ister → Paket 5), 1.11 toplu fatura, 1.39 uluslararası tamamlayıcılar, DA-9 sürücü finansı (ayrı paket).

Zincir: backend **P4-B1 → P4-B2 → P4-B3** (tek `mvn`, sırayla). Frontend: **P4-UI1** baştan paralel (backend gerektirmez); **P4-UI2** B1+B2'den sonra; **P4-UI3** B3'ten sonra. Eşzamanlı en çok 3 ajan.

| Kart | Kapsam | Dosyalar (sahiplik) | Kabul |
|---|---|---|---|
| P4-B1 | **D-15 kısmi bedelle iptal** (karar 41): yoldaki ya da yüklenmiş seferin iptalinde açık ve cariye bağlı giderler listelenir, kullanıcı gerçekleşen tutarı onaylar/düzeltir; onaylananlar `close()` ile aynı yazım yolundan (LedgerService, mevcut `source_type/source_id`) tedarikçi carisine işlenir, onaylanmayan açık gider iptal edilir; isteğe bağlı **müşteri iptal bedeli** navlun faturası olarak kesilir (mevcut fatura servisi); sefer CANCELLED, kârlılıkta "iptal zararı" işareti. Tek işlem, idempotent. **Ruhsat** (karar 43): `DocumentType.REGISTRATION` + zorunlu belge kümesinde seçilebilir. **1.14 sunucu kalanı:** açan kullanıcı süzgeci, fatura/irsaliye no araması, gelir/gider/marj alt toplamı (mali veri izni varsa), araç tipi kolonu; taşeron plakası süzgeci (D-16). | `shipment/service/*` (ShipmentService, ShipmentTransitions, TripFinanceService, SubcontractCostService, ShipmentListService/Query), fatura servisi (yalnız çağrı), `fleet/domain/FleetTypes`, DTO'lar; V52 (gerekirse) | IT: iki açık gider + iptal bedeli → tedarikçi carisine yalnız onaylanan, müşteriye fatura, sefer CANCELLED, tekrar çağrı çift kayıt üretmez; onaylanmayan gider iptal; faturalı sefer iptali reddedilir; LIMITED; ruhsatı dolmuş araç BLOCK'ta 422; liste alt toplam ve yeni süzgeçler |
| P4-B2 | **1.17 sefer durakları** (sıra, alım/teslim, gönderen/alıcı cari, il/ilçe, adres, enlem/boylam, planlanan tarih, yük, durum; rota özeti) ve **1.18 yükleme/teslim noktası kartı** (ad, adres, il/ilçe, enlem/boylam isteğe bağlı, bağlı cari, irtibat; seferde seçilir; listede süzgeç). Durak yoksa mevcut çıkış/varış alanları geçerli (geri uyum). **1.40 masrafın sahibi** (karar 31): sefer gideri ve araç masrafında `müşteriye yansıtılacak / bize ait`, yansıtılacak müşteri (varsayılan seferin müşterisi); faturalanmamış yansıtılacak giderler ucu ("müşteriden tahsil edilecekler"); navlun faturasına ek kalem olarak eklenir (kaynak gider id, bir gider tek fatura); sefer kapanışında ve araç özetinde uyarı. | yeni `shipment/domain/ShipmentStop`, `LocationPoint` (+ servis, uç), `TripFinanceService`/gider DTO'ları, `fleet/service/VehicleExpenseService` (alan), fatura oluşturma (ek kalem); V53, V54 | IT: duraklı sefer oluşturma/düzenleme ve sıralama; nokta kartı CRUD + LIMITED; yansıtılacak gider faturaya eklenince listeden düşer, ikinci faturaya eklenemez; kapanışta uyarı; cariye çift yazım yok |
| P4-B3 | **3.14 kullanıcı yönetimi** (karar 24): yönetici her kullanıcıya şifre tanımlar/sıfırlar, isteğe bağlı "ilk girişte değiştir", devre dışı/yeniden etkin (refresh token iptali), kendi hesabını devre dışı bırakamaz, son sahip korunur; denetim olayı. **3.15 ilk yarı:** SaaS konsolunda kiracıya özel sınır (kullanıcı, araç, şirket, şube, aylık sefer) planı ezer. | `identity/*` (IdentityAdminController, servisler, UserAccount, AuditEvent), `saas/*`, DTO'lar; tenant V55 (gerekirse), admin V11 | IT: şifre tanımlanan kullanıcı girer; ilk girişte değiştir zorunlu; devre dışı kullanıcı giremez ve refresh token reddedilir; kendi hesabına 422; kiracı sınırı planı ezer, kaldırılınca plana döner; yetkisiz 403 |
| P4-UI1 | **Liste kalıbının yayılması** (O-22): `FacetFilterBar`'a istemci modu (≤ 200 kayıtlık listelerde faset ve adetler istemcide; değer çoksa kart içi arama) — araç, sürücü, teklif, MUI fatura ve masraf listeleri; süzgeç URL'de. **Araç kartı tek ekran:** araç listesinde satır → sağ çekmece (genel bilgi, eşleme ata/değiştir, km gir, belgeler: tür seç + dosya yükle + bitiş tarihi, takip cihazı); `VehicleDetailPage` aynı bileşeni kullanır; sürücüde aynı kalıp. ZTO finans ekranlarına dokunulmaz. | `components/filters/*`, `pages/fleet/*`, `pages/crm/QuotesPage`, MUI finans fatura/masraf liste sayfaları, locales | vitest: istemci faset adetleri, kart içi arama, URL; araç çekmecesinde belge yükleme ve eşleme; eslint/prettier/tsc |
| P4-UI2 | B1+B2 ekranları: iptal diyaloğu (açık giderler, tutar düzeltme, iptal bedeli, neden, "zarar: x TL" özeti); ruhsat; sefer listesinde yeni süzgeç/arama ve alt toplam satırı; çekmecede **Duraklar** sekmesi (sıra, nokta kartından seçim, koordinat ve harita bağlantısı) ve teslim kanıtı girişi (D-16); **Noktalar** tanım ekranı (liste + süzgeç + çekmece); gider formlarında "müşteriye yansıtılacak"; **Müşteriden tahsil edilecekler** listesi ve fatura diyaloğunda ek kalem seçimi; kapanış ve araç çekmecesinde uyarı. | `pages/operations/*`, yeni `LocationPointsPage`, gider/fatura diyalogları, menü, locales | vitest + eslint/prettier/tsc; sefer e2e seçicileri güncel |
| P4-UI3 | **D-9** (onay 2026-11-20): `#cdConfirmModal` takılması — `TransactionDialogs.tsx` `settle()` içeriği `onExited`'a kadar korur ya da `ZtoModal` çocuk `transitionend`'lerini durdurur; ZTO içerik/görünüm değişmez. **3.14/3.15 ekranları:** Kullanıcılar sayfasında şifre tanımla/sıfırla ("ilk girişte değiştir"), devre dışı/etkin; ilk girişte şifre değiştirme akışı; SaaS konsolunda kiracı sınırları formu. | `src/zto/**` (yalnız D-9), `pages/identity/UsersPage`, giriş akışı, `pages/saas/*`, locales | D-9: zto-account-transactions e2e üst üste 3 koşuda yeşil (orkestratör); vitest + eslint/prettier/tsc |

### Paket 4 — geçerli kart bölümü (Fable incelemesi O-32, 2026-11-20; yukarıdaki tabloyu bu kurallarla birlikte oku)

Backend zinciri (tek `mvn`, sırayla): **B1a → B1b → B2a → B2b → B3**. Ön yüz: **Z** (D-9) ve **UI1a** baştan; **UI1b** UI1a'dan sonra; **UI2a** B1a+B1b'den sonra; **UI2b** B2a+B2b ve UI1b'den sonra; **UI3** B3'ten sonra. `locales/*` ve menüde her kart yalnız kendi anahtar bloğunu ekler (düzenlemeden önce dosyayı yeniden oku).

- **P4-B1a (D-15):** `changeStatus` korumaları (NO_POSTED_COST, NO_COST_ON_ROAD) kalır; yeni uç `POST /shipments/{id}/cancel-with-costs` + yeni `StepAction`. `close()` döngüsü ortak `postOpenCost(...)`'a çıkarılır; kaynak `TRIP_COST`/`trip_cost.id`. Düzeltilen tutar: OPEN satır yazımdan önce `TripCost.adjustAmount` ile güncellenir, `tlAmount` yeniden hesaplanır. Onaylanmayan OPEN gider `markDeleted()` + denetim (yeni durum yok). POSTED taşeron gideri dokunulmaz, zarara sayılır (düzeltme mevcut ters kayıt + yeni satır). `vehicle_expense` bağlı satırlar ve POSTED `expense` salt okunur, zarara dahil. Dövizde kur yoksa tüm işlem geri alınır (422, gider adıyla). İstekte `date`, `dueDate`. Aynı akış PLANNED/LOADED iptaline de uygulanır. **V52 zorunlu:** `freight_invoice.kind` (FREIGHT | CANCELLATION_FEE); açık tutarlı kurucu; kaynak `FREIGHT_INVOICE`/`invoice.id`; iptal bedeli faturası iptal edilince sefer CANCELLED kalır; KDV oranını kullanıcı girer. Idempotency: sefer kilidi, CANCELLED ise erken dönüş, `freight_invoice_active_uq`. **Kârlılık:** `reporting/service/ReportService` ve sefer kâr hesabı CANCELLED seferi "iptal zararı" olarak alır (gelir 0 ya da yalnız iptal bedeli; `estimateRevenue` CANCELLED'da 0); `average_freight` vb. `kind='FREIGHT'` süzer. İptalde etap/araç atamalarının serbest kaldığı doğrulanır.
- **P4-B1b:** ruhsat `DocumentType.REGISTRATION` (göç yok); 1.14 sunucu kalanı (açan kullanıcı, fatura/irsaliye no araması, gelir/gider/marj alt toplamı, araç tipi kolonu, taşeron plakası süzgeci).
- **P4-B2a (V53):** 1.17/1.18. Durak varsa çıkış/varış yalnız durak servisinden `changeRoute` ile türetilir, doğrudan düzenleme 422; durak etaptan bağımsız; tamamlanan durak değişmez; DELIVERED koşulu tek POD olarak kalır; durak yükü `shipment_cargo` bağıyla. `location_point`'e `branch_id` (isteğe bağlı; boşsa tüm iş yerleri) — LIMITED kuralı buna göre.
- **P4-B2b (V54):** 1.40. `freight_invoice_line` (kaynak gider id'sinde kısmi tekil dizin; fatura iptalinde kalem silinir, gider listeye döner); başlık toplamları kalemleri içerir; cariye **tek** `FREIGHT_INVOICE` kaydı, kalem başına yazım yok. Faturası kesilmiş seferin geç gelen gideri eklenemez (1.11'e not). `vehicle_expense` bağlı `trip_cost` listede bir kez. 12.8 `expense` kapsam dışı. UBL ve PDF kalem dökümü basar.
- **P4-B3 (V55 zorunlu, admin V11):** yönetici şifre ucu; `must_change_password` + şifre değişene kadar diğer uçları 403 ile kapatan sunucu denetimi; INVITED → ACTIVE geçişi; sahip rolündeki kullanıcının şifresini yalnız sahip tanımlar; kendi hesabını devre dışı bırakma koruması doğrulanır (`UserScopeGuard`). 3.15: tek `effectiveLimit(tenant, plan, kaynak)` (`SaasConsoleService`, `SubscriptionService`, `MySubscriptionController` buna geçer); boş değer plana döner; plansız kiracıda da geçerli; kullanımın altına inen sınır yalnız yeni kaydı engeller.
- **P4-Z (D-9):** ayrı küçük kart, baştan.
- **P4-UI1a:** `FacetFilterBar` istemci modu + teklif, MUI fatura, masraf ve **cari** (`CustomersPage`, `AccountsPage`) listeleri.
- **P4-UI1b:** araç ve sürücü listeleri + çekmeceler (araç kartı tek ekran).
- **P4-UI2a:** B1a/B1b ekranları (iptal diyaloğu, ruhsat, liste süzgeçleri ve alt toplam).
- **P4-UI2b:** B2a/B2b ekranları (Duraklar sekmesi, teslim kanıtı çekmecede, **Noktalar** ve **Müşteriden tahsil edilecekler** listeleri `FacetFilterBar` ile, gider formunda masraf sahibi, fatura diyaloğunda ek kalem, kapanış/araç uyarısı).
- **P4-UI3:** kullanıcı yönetimi ekranları (Kullanıcılar listesi de `FacetFilterBar` ile), ilk girişte şifre değiştirme akışı, SaaS konsolunda kiracı sınırları.

**Paket 4 kabul:** yoldaki sefer iki gerçekleşen giderle kısmi bedelle iptal edildi, tedarikçi carisi ve "iptal zararı" doğru; ruhsatı dolmuş araç engellendi; duraklı sefer ve nokta kartı çekmeceden yönetildi; müşteriye yansıtılacak gider faturaya eklendi; yönetici bir sürücüye şifre tanımladı, sürücü girdi; kiracı sınırı konsoldan değişti; araç, sürücü, teklif, fatura ve masraf listelerinde aramalı süzgeç kartları; araç kartı tek ekranda; D-9 düzeldi. Tam doğrulama + PG15 + Playwright yeşil.


---

## Paket 4b — Ekran/UX denetimi, sürücü yönetimi, avans/izin talebi, masraf paylaştırma (2026-11-21)

Kaynak: ekran denetimi (`e2e/ui-audit.spec.ts`, 86 sayfa × 2 genişlik), 7 denetim ajanı, Fable kart planı (aşağıda olduğu gibi) ve kullanıcı kararları (GUNLUK "Kararlar … Paket 4b", 1–10 ve aşağıdakiler).

### Geçerli değişiklikler (Fable planının ÜSTÜNDE geçerlidir)

- **K-1 ZTO (kullanıcı):** yalnız taşma düzeltilir (kabuk eki `zto-overrides.css`, dar ekran) ve TOPLAM satırı port düzeltmesi; "Faz 12.x" düğmeleri kalır; ZTO sayfa CSS'ine sarma kuralı eklenmez.
- **K-2 İptal bedeli (kullanıcı):** bedelsiz iptal edilmiş sefere de sonradan kesilebilir.
- **K-3 Basit ödeme (kullanıcı):** maaş/prim/harcırah ödemesiyle aynı tutarda tahakkuk (alacak) belgesi yazılır; avansta yazılmaz.
- **K-4 İzin talebi (kullanıcı listede simge istedi):** asgari `driver_leave_request` bu pakette (Fable "Hesabım" danışmanlığı, aşağıda).
- **K-5 Sürücü web girişi (kullanıcı: "sürücü yalnız kendi bilgilerini gördüğü ve şifre değiştirdiği sayfa; web girişi"):** F3 ikiye bölünür: **F3a** ofis avans/izin ekranları; **F3b** `/hesabim` yalın kabuk (`SelfServiceLayout`, `ShellSwitch`, `LandingRedirect` standalone istisnası; DRIVER rolü `landing_path='/hesabim'`). `pages/driver/**` değişmez. Ayrıntı: aşağıdaki "Fable — Hesabım danışmanlığı".
- **K-6 B2 bölünür:** **B2a** (V56) avans talebi + sürücüye ödeme (tahakkuklu) + sürücü liste verisi (`activity`, güncel araç, bekleyen avans/masraf/izin sayıları, `drivingDays`) + `MeResponse.linkedDriverId`; **B2b** (V57) izin talebi + `CurrentDriver` çıkarımı + `GET /driver/me`, `/driver/trips/list`, `/driver/trips/{id}/detail` + DRIVER `landing_path`. Sonrakiler: **B3 → V58**, **B4 → V59**. (Numara yazıldığı anda sıradaki boş numaradır.)
- **K-7 Puan:** DA-4; 4b'de puan kolonu yok.
- Zincir: backend **B1 → B2a → B2b → B3 → B4**. Frontend: **F0** baştan; F1, F5, F6 F0'dan sonra; F2 F0+B2a+B3'ten sonra; F3a F2+B2b'den sonra; F3b F0+B2b'den sonra; F4 F0+B1+B3+B4'ten sonra.

### Fable kart planı (2026-11-21)

PAKET 4b — DOĞRULANMIŞ BULGULAR VE KART PLANI
Depo kökü: f:/visual studio zto/LogisticErp (aşağıdaki yollar buna göredir; `BE` = backend/src/main/java/org/ece/blackrose, `FE` = frontend/src). Yalnız kod okundu; dosya değişmedi, test/mvn/docker koşulmadı.

## (a) Doğrulanmış bulgu özeti (ciddiyet sırasıyla)

Koda bakarak doğrulananlar "D" ile işaretli; diğerleri denetçi raporundan alındı, kodla yeniden doğrulanmadı.

YÜKSEK
1. D — /operations yatay taşma (1378 px / 1109 px): `FE/pages/operations/ShipmentsPage.tsx:63-70` yerel `visuallyHidden` `sx` ile `width: 1, height: 1` (= %100); taşıran öğe :211 gizli neden metni, konumlu atası yok. Aynı kalıp `FE/components/AppShell.tsx:187-197` (bugün görünmüyor).
2. D — Menüde "Sürücü" sürücü PWA'sına gidiyor (`AppShell.tsx:127-133`); sürücü listesi yalnız Filo sekmesinde. `isActive` (:235) önek eşleşmesi iki öğeyi birden seçer.
3. D — Sürücü kartında yalnız genel/belgeler/eşleme (`FE/pages/fleet/fleetDrawerParams.ts:15`); sefer, masraf, avans, ekstre yok; satır tıklanmıyor.
4. D — Avans ödemesi yalnız FLEET_EDIT ile korunuyor (`BE/fleet/web/FleetController.java:279-288`); `DriverAdvanceService.java:40-73` `SettlementService.create` kullanıyor (`createByUser` kapısı atlanıyor), fon `findById`, iş yeri sürücüyle karşılaştırılmıyor, açıklama sabit "Sürücü avansı". Talep/onay tablosu yok.
5. D — İptal bedeli faturası arayüzden iptal edilemiyor ve yeniden kesilemiyor: düğme yalnız INVOICED'da (`FE/pages/operations/FinanceSections.tsx:58`); `TripFinanceService.issueCancellationFee` (:741) private ve yalnız iptal anında çağrılıyor; `invoiceOf` (:371) yalnız ISSUED döndürüyor.
6. D — Paylaştırma yalnız satırın tamamı için CUSTOMER/OURS (V54:9-17); tutar/yüzde, sürücü ve taşeron payı yok. `freight_invoice_line.trip_cost_id NOT NULL` (V54:27): sefersiz "müşteriye yansıtılacak" araç masrafı faturalanamıyor.
7. D — Araç masraf formunda 4 tür var (`FleetTypes.java:108`, `ExpenseDialog.tsx:11`); sürücü, sefer, "sürücü ödedi", fiş no yok. `driver_expense.shipment_id NOT NULL` (V13:33): sefersiz sürücü masrafı girilemiyor.
8. D — Sürücü masrafı onayı sürücü carisine ancak sefer kapanışında yazıyor (`DriverExpenseReviewService.java:64-85`); kapalı/iptal seferde onay 409 ile PENDING'de takılıyor.
9. Aynı fişin PWA + /fleet/expenses + 12.8 masrafından girilmesi çift sayım; fiş no alanı ve mükerrer denetimi yok.
10. D — Onaysız yıkıcı eylemler: `customs/CrossingsPage.tsx:82`, `TransitsPage.tsx:106`, `warehouse/BillingPage.tsx:289`, `finance/InvoicesPage.tsx:199`, `integrations/DistancesPage.tsx:64`, `GpsPage.tsx:96`, `fleet/ExpensesPage.tsx:145` (ters kayıt bugünün tarihiyle). `useConfirm` hazır (`finance/common.tsx:518`).
11. D — ZTO alanında dar ekranda sayfa taşması: `.zto-finans-content` taşma kuralı yok (`FE/zto/styles/pages/zt-sidebar.css:280-283`).
12. D — ZTO Sevk Nakliye TOPLAM satırı okunmuyor: satır içi stil `!important` taşımıyor (`SubcontractCostsPage.tsx:40,279` ↔ `sales-truck-expenses.css:118`). Port hatası; düzeltmek ZTO görünümünü geri getirir.
13. D — /audit'te süzgeç yok; uç yalnız Pageable alıyor (`IdentityAdminController.java:207-212`).

ORTA
14. D — Boş durum: `DataTable` yalnız "Kayıt yok." (`finance/common.tsx:591-593`); `EmptyState` eylem almıyor. Çek/Senet, sürücü masrafları, depo hareketleri, içe aktarmalar düğmesiz boş görünüyor.
15. D — FacetFilterBar yalnız 11 sayfada. Eksikler: operations board/profit/driver-expenses, crm opportunities/contracts/tariffs, finance settlements/funds/instruments/plans, warehouse/*, customs/*, integrations e-belge/banka/GPS/mesafe/içe aktarma, audit.
16. D — FacetFilterBar dar ekranda katlanmıyor (:231-238), değersiz kartlar çiziliyor, kökte kimlik yok (denetim sayacı `filterBars=0`; `e2e/ui-audit.spec.ts:149`).
17. D — Tarih alanları yerel `type="date"` (16 dosya + FormDialog `common.tsx:415`); biçimi tarayıcı dili belirliyor.
18. D — 8 modül düzeninde `scrollButtons="auto"`, `allowScrollButtonsMobile` yok: dar ekranda sekmeler gizli.
19. D — Durum grubu "Planlandı" teklifleri de sayıyor (`ShipmentTypes.java:142`); yalnız etiket sorunu.
20. D — Sefer gider formu yardım metni yanlış (`FinanceSections.tsx:268`): sunucu listesi CARRIER/SUPPLIER/EMPLOYEE (`ShipmentController.java:700`).
21. Araç maliyeti raporu sefer giderlerini ve sürücü masraflarını saymıyor; vehicle_expense brüt, 12.8 net toplanıyor (`FleetInsightService.java:431-470`).
22. Filo Özet eksik zorunlu belgeleri göstermiyor; /fleet/expenses'ta birincil düğme yok; rol matrisi ve /users dar ekranda kullanışsız; banka mutabakatı hesap seçilmeden boş; MUI "Şube" ↔ ZTO "İş Yeri" terim çakışması.

DÜŞÜK
23. Sefer tablosunda başlık/düğme kırılması, pano "Atanmadı" yanlış sütunda, "Faz 8" ve ham `MANUAL` metinleri, ana sayfa kutucukları tıklanamıyor, arama etiketleri tutarsız, araç kartında "Kasa tipi" boş, boş bakiye hücresi, abonelik boşluğu, rapor dışa aktarma eksikleri.

DENETÇİ BULGULARINDA DÜZELTİLENLER
- "`finance/common.tsx:248` HIDDEN_REGION aynı hata" YANLIŞ: düz `style` ile kullanılıyor (:277), 1 px doğru. Elendi.
- "`.zto-finans-content { overflow-x: auto }`" olduğu gibi uygulanamaz: ZTO CSS'inde 16 `position: sticky` kuralı var (8 dosya; cari kartlar, cari hareketler, transfer merkezi dahil). Kaydırma kabı yapışkan başlıkları bozar. Kural yalnız dar ekranda (`max-width: 899.95px`) uygulanmalı; geniş ekrandaki transfer merkezi taşması sayfa kuralı gerektirir (bkz. e-1).
- "@mui/x-date-pickers kullanın": paket ve dayjs/date-fns `package.json`'da yok. Yeni bağımlılık yerine bağımlılıksız `DateField` öneriyorum (kart F0).
- Taşeron yansıtma faturası için yeni `share_invoice` tablosu gereksiz: `AccountDocumentService` (V28; RECEIVABLE → BORÇ, belge no/vade/KDV, iptal = ters kayıt, LedgerService kaynağı ACCOUNT_DOCUMENT) bunu karşılıyor. Yeni belge türü satırı yeterli.
- İptal bedeli ucunda "aynı istek → 200" kuralı çıkarıldı: geçerli fatura varsa her zaman 409; çift tıklamayı `freight_invoice_active_uq` (V7:148) keser.
- "Karar 32" atfı yanlış: sürücüye yaz = karar 23 / 9.26; karar 32 yakıt paylaştırması; karar 35 = yansıtma araç maliyetini düşürmez.
- ZTO ölü düğmelerini gizlemek ve ZTO sayfa CSS'ine sarma kuralı eklemek ZTO içerik/görünüm kuralına girer (GUNLUK D-5 "ayrı karar"): karta alınmadı.

## (b) Kart listesi (11 kart: 4 backend sıralı, 7 frontend)

Ortak kurallar: TDD; her kart kendi testleriyle. Çeviri anahtarları yalnız kartın kendi `locales/tr/*` dosyasına. Kartlar arası bağ dosya paylaşımıyla değil adres sözleşmesiyle kurulur. ZTO (`FE/zto/**`) ve `FE/pages/driver/**` yalnız açıkça yazılan yerde değişir. Göç numarası yazıldığı anda sıradaki boş numaradır; aşağıdakiler B1→B4 sırasına göredir.

### P4b-B1 — İptal bedeli faturasını yeniden kesme + denetim günlüğü süzgeci
Göç: yok. Bağımlılık: yok.
Kapsam:
- `POST /api/v1/shipment/shipments/{id}/cancellation-fee` (201, SHIPMENT_INVOICE), gövde mevcut `CancellationFee` (`ShipmentDtos.java:644`).
- `TripFinanceService.reissueCancellationFee`: `shipmentService.lock` → sefer CANCELLED değilse 409 `CANCELLATION_FEE_NOT_ALLOWED` → ISSUED fatura varsa 409 `INVOICE_ALREADY_ISSUED` → vade < tarih 400 → `requireRate` 422 → mevcut `issueCancellationFee` (FreightInvoice döndürecek biçimde) → denetim olayı. Sefer CANCELLED kalır. `DataIntegrityViolation` 409'a çevrilir.
- Bedelsiz iptal edilmiş sefere de kesilebilir (bkz. e-3; varsayılan evet).
- `GET /shipments/{id}/invoices` (iptal edilenler dahil geçmiş).
- `/identity/audit-logs`: `eventType` (çoklu), `actor`, `from`, `to`, `search` + facet ucu.
Dosyalar: `BE/shipment/web/ShipmentController.java`, `ShipmentDtos.java`, `BE/shipment/service/TripFinanceService.java` (yalnız iptal bedeli/fatura okuma), fatura deposu; `BE/identity/web/IdentityAdminController.java`, denetim deposu; testler `ShipmentCancelWithCostsIT`, yeni `AuditLogFilterIT`.
Kabul: iptal → yeniden kes 201, yeni numara, bakiye = yeni toplam, ISSUED sayısı 1; ikinci istek 409 ve cari hareket sayısı değişmez; CANCELLED olmayan sefer 409; kur yok 422 ve hiçbir şey yazılmaz; izinsiz/başka iş yeri LIMITED 403; yeniden kesilen fatura iptal edilince bakiye 0; kârlılık yeni bedeli gösterir; denetim süzgeci tür+tarih+arama ile doğru sayfa döner.

### P4b-B2 — Sürücü avans talebi, sürücüye ödeme, sürücü liste verisi
Göç: V56 `driver_advance_request`, `driver_advance_request_event`, `company_setting(driver_advance_auto_limit, currency)`. Bağımlılık: B1 (mvn zinciri).
Kapsam:
- Tablo: `request_no`, `driver_id`, `company_id`+`branch_id` (bileşik FK, MX5), `kind` (TRIP|SALARY), `shipment_id` (isteğe bağlı), `amount`, `currency`, `reason`, `status` (SUBMITTED, SENT_TO_FINANCE, APPROVED, PAID, REJECTED, CANCELLED), `reject_reason` (REJECTED'da zorunlu), `channel` (DRIVER_WEB|DRIVER_PWA|OFFICE|PHONE; karar 9), talep eden/yönlendiren/karar veren/ödeyen kullanıcı ve zaman, `settlement_id` UNIQUE, `version`. Saklı bakiye yok.
- Sürücü uçları (DRIVER_APP, oturumdaki sürücüye kilitli, kimlik parametresi yok): `GET/POST /driver/advance-requests`, `POST …/{id}/cancel`, `GET /driver/account-summary` (açık avans, talepler).
- Yönetici (FLEET_EDIT): `GET /fleet/advance-requests` (durum, sürücü, iş yeri, tarih + facet), `GET/POST /fleet/drivers/{id}/advance-requests`, `…/forward`, `…/reject`.
- Finans: `…/approve`, `…/reject` (FINANCE_APPROVE); `…/pay {fundAccountId, date, note}` (FINANCE_PAYMENT_CREATE). Doğrudan ödeme: eşik altında onay atlanır; üstünde ayrıca FINANCE_APPROVE, yoksa 403 `ADVANCE_APPROVAL_REQUIRED`.
- Ödeme `SettlementService` üzerinden, anahtar `"dar:"+talep.id`; fon `findVisible` + `requireActive` + kilit; iş yeri sürücüden türetilir (farklıysa 422 `DRIVER_BRANCH_MISMATCH`); açıklama sunucuda: "Sürücü avansı #no · sürücü · sefer · ödeyen: <UserAccount.fullName>". Ters kayıtta talep APPROVED'a döner.
- Mevcut `POST /fleet/drivers/{id}/advances` aynı servise bağlanır (OFFICE kanallı talep açıp PAID yapar), izin FINANCE_PAYMENT_CREATE.
- Sürücüye ödeme (karar 8): `POST /fleet/drivers/{id}/payments {kind: SALARY_OFFICIAL|SALARY_CASH|BONUS|PER_DIEM, amount, fundAccountId, date, note}`; tahakkuk kuralı e-4'e göre.
- Liste verisi (karar 6-7): `GET /fleet/drivers` yanıtına `activity` (ON_TRIP|AVAILABLE|ON_LEAVE), güncel araç (D-19, N+1'siz), bekleyen avans talebi ve masraf onayı sayıları, `drivingDays` (`month` parametresi; etapların yükleme–teslim takvim günleri, çakışan gün bir kez).
- `MeResponse.linkedDriverId`; `NotificationTopic.DRIVER_ADVANCE`.
Dosyalar: V56; yeni `BE/fleet/domain/DriverAdvanceRequest*.java`, `BE/fleet/service/DriverAdvanceRequestService.java`, `BE/fleet/web/DriverAdvanceController.java`; `DriverAdvanceService.java`, `FleetController.java` (sürücü listesi + advances), `FleetDtos.java`, `FleetRegistryService`; `BE/driverapp/web/DriverAppController.java` (yalnız sürücü uçları); `BE/identity/web/IdentityDtos.java`, `AuthController.java`; `NotificationTopic.java`; testler `DriverAdvanceRequestIT`, `DriverPaymentIT`, `DriverListIT`, göç IT.
Kabul: sürücü talebi → ilet → onay → öde zinciri; her adımda yanlış izin 403; talep eden sürücü başkasının talebini göremez; çift ödeme tek settlement; eşik altı doğrudan ödeme, üstü onaysız 403; açıklamada ödeyen adı; pasif fon 409; başka şirket fonu/iş yeri 422; ters kayıt sonrası durum APPROVED ve bakiye eski; `drivingDays` çakışan günü bir kez sayar.

### P4b-B3 — Masraf girişi: araç + sürücü + sefer tek kayıtta
Göç: V57 (`vehicle_expense`: `driver_id`, `receipt_no`, `paid_by` SUPPLIER|FUND|DRIVER, `vat_rate`, `net_amount`; `driver_expense`: `shipment_id` NULL olabilir, `vehicle_id`, `channel`, `receipt_no`). Bağımlılık: B2.
Kapsam:
- `ExpenseKind`'e TOLL, FINE, WASH, PARKING, OTHER; gider kalemi eşlemesi.
- Araç masrafında isteğe bağlı sürücü (o tarihteki eşleme önerilir) ve sefer; sefer verilirse aynı işlemde `trip_cost` bağı (mevcut `linkExpense`, tekil dizin korunur).
- `paid_by=DRIVER`: sürücü EMPLOYEE carisine ALACAK, LedgerService kaynağı VEHICLE_EXPENSE/id; sürücü şirketi farklıysa 422.
- Ofisten sürücü masrafı: `POST /shipment/driver-expenses` (sürücü zorunlu, sefer/araç isteğe bağlı, kanal OFFICE|PHONE).
- Onay sürücü carisine hemen yazar (sefere bağlıysa kaynak TRIP_COST/id korunur, kapanış yeniden yazmaz; sefersizse DRIVER_EXPENSE/id). Kapalı/iptal seferde "sefersiz onayla" yolu.
- İnceleme listesi: `driverId`, `shipmentId`, `kind`, `from/to`, `search`, çoklu durum + facet.
- Mükerrer fiş: (şirket, fiş no, tarih, tedarikçi/istasyon) vehicle_expense + driver_expense üzerinde 409 `DUPLICATE_RECEIPT`; `allowDuplicate=true` ile aşılır.
Dosyalar: V57; `BE/fleet/service/VehicleExpenseService.java`, `VehicleExpense`, `FleetTypes.java`, `FleetController.java`/`FleetDtos.java` (yalnız gider uçları); `BE/driverapp/service/DriverExpenseReviewService.java`, `DriverAppService.java` (yalnız fiş no), `DriverAppController.java` (ofis uçları), `DriverAppRepositories.java`, `DriverExpense`; `TripFinanceService.java` (yalnız addCost/anında yazım); testler `VehicleExpenseEntryIT`, `DriverExpenseOfficeIT`, `RebillCostIT` güncellemesi.
Kabul: araç+sürücü+sefer tek istekte kayıt ve tek `trip_cost` bağı; sürücü ödedi → sürücü carisi ALACAK, kasa hareketi yok; onay anında cari yazılır, sefer kapanışında ikinci kayıt oluşmaz; kapalı seferde sefersiz onay; aynı fiş ikinci kaynaktan 409; iptal ters kayıt; eski 4 tür ve mevcut uçlar geriye uyumlu.

### P4b-B4 — Masraf paylaştırma (cost_share), yansıtma faturası, toplamlar
Göç: V58 (`cost_share`; `freight_invoice_line.cost_share_id` NULL olabilir + kısmi tekil dizin; `account_document_type` için `YANSITMA_FATURASI` satırı, `selectable=false`; V54 `rebill=CUSTOMER` satırlarının cost_share'e veri göçü). Bağımlılık: B3.
Kapsam:
- `cost_share`: `company_id`, `source_type` (VEHICLE_EXPENSE|TRIP_COST|EXPENSE|DRIVER_EXPENSE) + `source_id`, `party` (CUSTOMER|SUBCONTRACTOR|DRIVER|OURS), `account_id` (OURS'ta boş, CHECK), `basis` (AMOUNT|PERCENT) + `percent`, `amount`, `currency`, `tl_amount`, `carrier_mode` (DEDUCT|SEPARATE; yalnız SUBCONTRACTOR), `status` (OPEN|POSTED|INVOICED|REVERSED), `account_document_id`, `offset_cost_id`, `replaced_by_id`.
- Kurallar: paylar tam takım kaydedilir, Σ pay = masraf (yüzde sunucuda tutara çevrilir, yuvarlama farkı OURS/son paya); değişiklik = eski satırlar REVERSED + yenileri; masrafın tedarikçi yazımı değişmez; vehicle_expense'ten bağlanan trip_cost payları kaynaktan devralır.
- DRIVER payı: sürücü carisine hemen BORÇ, LedgerService kaynağı COST_SHARE/id (9.26 `driver_charge` yerine); şirket farklıysa 422.
- CUSTOMER payı: sefere bağlıysa navlun faturasına pay tutarıyla kalem (`cost_share_id`); sefersizse `AccountDocumentService` ile yansıtma faturası (müşteri carisine BORÇ).
- SUBCONTRACTOR payı: her iki kipte `AccountDocumentService` ile yansıtma faturası (taşeron carisine BORÇ). DEDUCT: pay taşeron `trip_cost`'una bağlanır, ödeme planı "ödenecek − pay" açılır. SEPARATE: plan değişmez, ekstrede ayrı açık kalem. `trip_cost.deduction_amount` kullanılmaz (çift düşme).
- Uçlar: `GET/PUT /costs/shares?sourceType&sourceId`, yansıtma faturası kes/iptal; "tahsil edilecekler" listesi (`RebillQuery`) paylardan okur.
- Toplamlar: araç maliyetine etap aracı üzerinden trip_cost (SUBCONTRACTOR ve vehicle_expense'e bağlı olanlar hariç) ve onaylı sürücü masrafları; her yerde net TL (`net_amount` varsa); "müşteriden / taşerondan / sürücüden geri kazanılan" ayrı sütun, brüt maliyet düşmez (karar 35); sefer kârlılığında CUSTOMER payı gelir.
Dosyalar: V58; yeni `BE/costshare/**`; `TripFinanceService.java` (rebillLines, close/plan), `RebillQuery.java`, `SubcontractCostService` (yalnız plan tutarı), `AccountDocumentService.java` (iç komut), `FleetInsightService.java`, `ReportService`; testler `CostShareIT`, `CostShareCarrierIT`, `VehicleCostReportIT`, `RebillCostIT`, göç IT.
Kabul: 1000 TL masraf %40 müşteri / 200 TL sürücü / kalan bize → üç satır, toplam 1000; Σ ≠ masraf 422; sürücü carisi +200 BORÇ tek kayıt; taşeron DEDUCT'ta belge kesilir, plan = navlun − pay, taşeron bakiyesi bir kez düşer; SEPARATE'te plan değişmez; pay değişikliği ters kayıt + yeni; V54 verisi göç sonrası aynı faturalanabilir tutarı verir; sefersiz müşteri payı faturalanabilir; araç maliyeti raporunda çift sayım yok.

### P4b-F0 — Ortak temel: kabuk, menü, taşma, liste bileşenleri (ilk koşar)
Bağımlılık: yok (B1 ile paralel).
Kapsam:
- Yeni `FE/components/a11y.ts` (`@mui/utils` `visuallyHidden`); ShipmentsPage ve AppShell yerel nesneleri kaldırılır.
- Menü: Lojistik = Operasyon · Araçlar (`/fleet/vehicles`) · Sürücüler (`/fleet/drivers`) · Filo · Satış/CRM · Depo · Gümrük; `/driver` MODULE_ITEMS'tan çıkar, kullanıcı menüsüne "Sürücü uygulaması" (DRIVER_APP); `isActive` en uzun eşleşme; HomePage modül kartları uyumlu.
- `EmptyState`: `action`, `dense`. `DataTable`: `empty {title, description, action}`, `onRowClick`, `selectedKey`.
- FacetFilterBar: kökte `data-testid="facet-filter-bar"` + `id`; değeri ve seçimi olmayan kart çizilmez; `sm` altında "Süzgeçler (n)" ile açılan Collapse (çipler ve etkin süzgeçler görünür).
- Yeni `FE/components/DateField.tsx` (bağımlılıksız: GG.AA.YYYY metin alanı + takvim düğmesi gizli yerel seçiciyi `showPicker()` ile açar; değer ISO). FacetFilterBar tarih aralığı, FormDialog `date` ve `reports/components.tsx` PeriodFilter bunu kullanır.
- 8 modül düzenine `allowScrollButtonsMobile` (ortak `ModuleTabs`).
- ZTO kabuk eki (yalnız `zto-overrides.css`): dar ekranda `.zto-finans-content { overflow-x: auto }`, içerik zemini `min-height`; TOPLAM satırı port düzeltmesi (`sales-truck-expenses.css` Blackrose eki).
- `e2e/ui-audit.spec.ts` seçicileri (`facet-filter-bar`, `main a`) + kalıcı taşma testi; yeni boş çeviri dosyaları `locales/tr/costs.ts`, `driverSelf.ts` kaydedilir.
Dosyalar: `components/{a11y.ts,AppShell.tsx,EmptyState.tsx,DateField.tsx,ModuleTabs.tsx}`, `components/filters/*`, `pages/finance/common.tsx`, `pages/HomePage.tsx`, `pages/*/…Layout.tsx` (8), `pages/reports/components.tsx`, `pages/operations/ShipmentsPage.tsx` (yalnız visuallyHidden), `locales/tr/{nav,common}.ts` + dizin, `zto/styles/zto-overrides.css`, `zto/styles/pages/scoped/sales-truck-expenses.css` (yalnız ek), `e2e/{ui-audit,navigation}.spec.ts`.
Kabul: /operations 1440 ve 390'da `scrollWidth <= innerWidth`; menüde Araçlar/Sürücüler var, /fleet/drivers'ta yalnız "Sürücüler" seçili; ofis menüsünde /driver yok; DateField "22.11.2026" gösterir, ISO yazar, geçersiz girişi reddeder; 390'da süzgeçler kapalı açılır ve tablo ilk ekranda; boş DataTable açıklama + eylem çizer; ZTO 1440'ta yapışkan başlıklar çalışır, ZTO görsel taban görüntüleri (geniş) değişmez; TOPLAM satırı #667eea zeminde beyaz.

### P4b-F1 — Operasyon ve CRM listeleri
Bağımlılık: F0.
Kapsam: Pano, Kârlılık (alt toplam, "zarar edenler"), Fırsatlar, Sözleşmeler, Tarifelere `UrlSearchField` + FacetFilterBar (`useHybridList`), tarih aralığı adreste; boş durum metinleri ve birincil eylemler; sefer tablosu `nowrap`, kısa başlıklar; "Planlandı" grubu etiketi; panoda "Atanmadı" Araç sütununda + "Ata" (çekmece etaplar sekmesi); "Faz 8" metinleri ve `MANUAL` çevirisi; arama etiketleri; ana sayfa `StatTile` bağlantıları ve hızlı işlemler.
Dosyalar: `pages/operations/{BoardPage,ProfitPage,ShipmentsPage,LocationPointsPage,RebillablesPage}.tsx` (FinanceSections ve DriverExpenseReviewPage HARİÇ), `pages/crm/**`, `pages/reports/DashboardWidgets.tsx`, `pages/HomePage.tsx` (F0'dan sonra), `locales/tr/{operations,crm}.ts`.
Kabul: her sayfada arama + süzgeç adrese yazılır ve yenilemede korunur; boş listede eylem düğmesi; kârlılık alt toplamı süzgece uyar; vitest + ilgili e2e yeşil.

### P4b-F2 — Sürücüler/Araçlar listesi ve sürücü işlem sayfası
Bağımlılık: F0, B2, B3 (masraf süzgeci).
Kapsam:
- Sürücü listesi (karar 6-8): çipler yolda/müsait/izinde/belge eksik/bekleyen talep; kartlar iş yeri, eşlenmiş araç, ehliyet; "Ad soyad" kartı kalkar; ay seçimi + "sürüş günü" sütunu; talep simgeleri (avans, masraf onayı, belge uyarısı); satır tıklaması çekmeceyi açar; ⋮ menüsü: avans öde / avans talebi kaydet, masraf gir (`/fleet/expenses?yeni=1&surucu=<id>`), ödeme (maaş/prim/harcırah), belge yükle, izinde işaretle, cari ekstre, araç eşlemesi.
- `DRIVER_TABS` += seferler (`/shipment/shipments?driverId=` + "/operations?surucu=" bağlantısı), masraflar, ekstre (`driver.accountId`; FINANCE_EMPLOYEE_VIEW yoksa gizli). Genel sekmesine özet: telefon, ehliyet, iş yeri, güncel araç, cari bakiye, açık avans.
- Araçlar: satır tıklaması, "Plaka" kartı kalkar, Sürücüler ile aynı FleetBox düzeni, kasa tipi '—', güncel sürücü bağlantısı, detay sayfalarına geri bağlantı.
- Filo Özet: eksik belgeli araç/sürücü kartları (süzgeçli listeye gider); Uygunluk: ad bağlantısı + durum çipleri; Belge tipleri dar ekran.
Dosyalar: `pages/fleet/**` (ExpensesPage, ExpenseDialog HARİÇ), `locales/tr/fleet.ts`.
Kabul: menüden Sürücüler → liste → satır → çekmece; her çip doğru süzer; ⋮ eylemleri izne göre görünür; seferler/masraflar/ekstre sekmeleri doğru sürücüyle dolar; 390'da tablo ilk ekranda.

### P4b-F3 — Avans talebi ekranları ve sürücü "Hesabım"
Bağımlılık: F2, B2.
Kapsam:
- Sürücü çekmecesine "Avanslar" sekmesi: talepler (durum, ret nedeni, kanal), ödenenler; eylemler ilet / reddet / onayla / öde / doğrudan öde (izne göre); talep kaydet diyaloğu (tür, sefer, tutar, neden, kanal TELEFON). Avans diyaloğu: yükleme göstergesi, iş yeri sürücüden ve kilitli, başarı bildirimi.
- Operasyon > "Sürücü talepleri" altında "Avans talepleri" listesi (FacetFilterBar: durum, sürücü, iş yeri, tarih).
- Sürücüye ödeme diyaloğu (tür + tutar + banka/kasa).
- Sürücü "Hesabım" (9.27 ilk dilim, mobil düzen): açık avans, talepler, "Avans talep et". Rota `/driver/account`, bileşen `FE/pages/selfservice/` (yeni klasör; `pages/driver/**` değişmez). `/account` başlığı "Hesap ayarları".
Dosyalar: yeni `pages/fleet/advance/**`, `pages/operations/DriverAdvanceRequestsPage.tsx`, `pages/selfservice/**`; `pages/fleet/DriverDrawer.tsx` + `fleetDrawerParams.ts` (F2'den devralır), `pages/operations/OperationsLayout.tsx`, `App.tsx` (rotalar), `locales/tr/{driverSelf,account}.ts`.
Kabul: sürücü 390'da talep girer → ofis listesinde görünür → ilet/onay/öde → sürücü ekranında "Ödendi"; ret nedeni sürücüye görünür; ödeme düğmesi FINANCE_PAYMENT_CREATE olmadan çıkmaz; ekstrede açıklamada ödeyen adı.

### P4b-F4 — Masraf ekleme, paylaştırma ve iptal bedeli arayüzü
Bağımlılık: F0, B1 (iptal bedeli), B3, B4. İptal bedeli dilimi B1'den sonra tek başına bitirilebilir.
Kapsam:
- /fleet/expenses: tek "Gider ekle" (tür menüsü), yeni türler, araç + sürücü + sefer + ödeme şekli + fiş no; mükerrer fiş uyarısı; ters kayıt tarihli onay diyaloğuyla; `?yeni=1&surucu=|arac=` sözleşmesi.
- Ortak `ShareEditor` (tutar/% satırları, kalan göstergesi, taşeronda "bakiyeden düş / ayrı satır"); ExpenseDialog, sefer gider formu, sürücü masrafı onay diyaloğu ve 12.8 masrafı için MUI çekmecesinde kullanılır.
- Sürücü masrafları sayfası: FacetFilterBar (durum, sürücü, tür, sefer, tarih), "Ofisten ekle", boş durum açıklaması.
- Sefer gider formu yardım metni ve cari gruplama.
- InvoiceSection: CANCELLED seferde "İptal bedeli faturası kes" / "…iptal et", fatura geçmişi.
Dosyalar: `pages/fleet/{ExpensesPage,ExpenseDialog}.tsx`, `pages/operations/{FinanceSections,DriverExpenseReviewPage,CancelShipmentDialog,InvoiceDialogs}.tsx`, yeni `components/costs/**`, `locales/tr/costs.ts`.
Kabul: paylar toplamı masrafa eşit değilken kayıt düğmesi pasif; taşeron payında kip sorusu zorunlu; kayıttan sonra carilerde beklenen satırlar; CANCELLED seferde düğme görünürlüğü durum × fatura matrisine uyar; ters kayıt onaysız çalışmaz.

### P4b-F5 — Finans (MUI), raporlar ve yönetim listeleri
Bağımlılık: F0, B1 (denetim süzgeci).
Kapsam: Ödeme/Tahsilat, Banka/Kasa, Çek/Senet, Ödeme Planı'na arama + FacetFilterBar; Çek/Senet'e "Çek/Senet ile ödeme/tahsilat" düğmeleri (`parseNewSettlement` yolu); fatura iptali ve fon pasifleştirme `useConfirm`; boş bakiye '—'; raporlarda iş yeri grup etiketi, varsayılan dönem ay başı–bugün + hazır dönemler; /audit FacetFilterBar + olay/hedef Türkçe etiketleri (D-19 olayları dahil); rol matrisi (yapışkan ilk sütun, modül grupları, arama); /users dar ekran ve süzgeç-boş durumu; abonelik boşluğu.
Dosyalar: `pages/finance/**` (common.tsx HARİÇ), `pages/reports/**` (components.tsx F0'dan sonra), `pages/identity/**`, `pages/saas/SubscriptionPage.tsx`, `locales/tr/{finance,reports,identity,audit}.ts`.
Kabul: dört finans listesinde süzgeç adreste; iptal/pasifleştirme onaysız çalışmaz; denetim günlüğü sunucu süzgeciyle sayfalanır, ham enum/UUID görünmez.

### P4b-F6 — Depo, gümrük ve entegrasyon listeleri
Bağımlılık: F0.
Kapsam: depo hareket/stok/sayım/sözleşme, gümrük dört liste, e-Belge, mesafe, GPS olayları, içe aktarma ayrıntısı: `useHybridList` istemci kipi + FacetFilterBar (uçlar tam dizi döndürdüğü için backend gerekmez); tüm sil/iptal/yok say eylemleri `useConfirm`; boş durum metinleri ve eylemler ("Depo ekle", "Göz ekle", GPS sağlayıcı bağlantısı); banka mutabakatında tek hesap otomatik seçimi, pasif düğme nedeni; Entegrasyonlar yetkisiz ilk sekme yönlendirmesi; "Faz 8" metni.
Dosyalar: `pages/warehouse/**`, `pages/customs/**`, `pages/integrations/**`, `locales/tr/{warehouse,customs,integrations}.ts`.
Kabul: her listede arama + süzgeç; yıkıcı eylem onay ister; boş depoda başlangıç eylemi görünür.

## (c) Bağımlılık sırası

- Backend tek mvn zinciri: B1 → B2 (V56) → B3 (V57) → B4 (V58).
- Frontend: F0 önce (B1 ile paralel). Sonra paralel: F1, F5 (denetim dilimi B1'den sonra), F6.
- F2: F0 + B2 + B3'ten sonra. F3: F2 + B2'den sonra. F4: F0 + B1 (iptal bedeli dilimi), kalanı B3 + B4'ten sonra.
- Dosya devirleri (sıralı, çakışmasız): `ShipmentsPage.tsx` F0 → F1; `HomePage.tsx` F0 → F1; `DriverDrawer.tsx`/`fleetDrawerParams.ts` F2 → F3; `OperationsLayout.tsx` F0 → F3; `reports/components.tsx` F0 → F5; `App.tsx` yalnız F3; `TripFinanceService.java`, `FleetController.java`, `FleetDtos.java`, `DriverAppController.java` B1 → B2 → B3 → B4 sırasıyla.

## (d) Kapsam dışı bırakılanlar ve gerekçe

- ZTO ölü "Faz 12.x ile gelecek" düğmeleri, ZTO sayfa CSS'ine dar ekran sarma kuralları (cari hareketler, bankalar, transfer merkezi başlığı), cari kodu sütunu, ZtoDataTable araç çubuğu: ZTO içerik/görünüm kuralı (bkz. e-1).
- Sürücü PWA'sına (`pages/driver/**`) "Hesabım" bağlantısı ve PWA avans ekranı: DA-10 (bkz. e-2).
- 9.27'nin kalan dilimleri (maaş, izin kesintisi, zimmet, geçmiş seferler), izin talebi/izin kaydı (9.11), puantaj (9.10), bordro tahakkuku: DA-9. Listede "izin talebi" simgesi bu yüzden yok; "izinde" yalnız sürücü durumundan gelir.
- 7.22'nin UTTS / yakıt kartı / anlaşmalı istasyon ödeme şekilleri ve ödeme↔yakıt karşılaştırması: DA-7; B3 yalnız tedarikçi/fon/sürücü ödedi yolunu kapsar.
- 12.8 masraf bağlamının çoklu hale getirilmesi (ZTO formu değişemez) ve ZTO masraf raporlarına filo masraflarının eklenmesi: paylar MUI çekmecesinden yönetilir; birleşik "Tüm masraflar" raporu sonraki pakete.
- V54 `rebill` sütunlarının düşürülmesi: veri cost_share'e göç eder, sütunlar bu pakette kalır (geri dönüş güvenliği).
- Performans puanı kolonu: karar 10 gereği DA-4.
- Gümrük/depo/e-Belge uçlarının sunucu sayfalaması: bugünkü veriyle istemci kipi yeterli; 200 üstü için ayrı iş.
- Rapor dışa aktarma eksikleri (KPI, tahsilat), /fleet/reports ↔ /reports/fleet birleştirme, MUI "Şube/İş Yeri" terim hizalaması, dar ekranda tablo yerine kart görünümü, `width: 1` için ESLint kuralı: düşük öncelik; terim değişikliği ayrıca tüm e2e seçicilerini etkiler.

## (e) Kullanıcıya sorulacak gerçek kararlar

1. ZTO ekranları: (i) çalışmayan "Faz 12.4/12.5/12.6/12.9" düğmeleri gizlensin mi, (ii) ZTO sayfalarına yalnız dar ekran için sarma kuralları ve geniş ekranda transfer merkezi başlığına sarma eklensin mi? Bu, "ZTO içerik/görünüm değişmez" kuralına istisnadır. Varsayılan: dokunulmaz; yalnız kabuk eki ve TOPLAM satırı düzeltilir, geniş ekranda transfer merkezi 110 px taşması kalır.
2. Sürücü "Hesabım" sayfasına giriş: `pages/driver/**` değişmezse sürücü sayfaya yalnız doğrudan adresle (`/driver/account`, yer imi/bağlantı) ulaşır. PWA alt menüsüne tek bir "Hesabım" bağlantısı eklemek için istisna verilsin mi? Varsayılan: verilmez, DA-10'a kalır.
3. Bedel kesilmeden iptal edilmiş sefere sonradan iptal bedeli faturası kesilebilsin mi? Varsayılan: evet.
4. Maaş/prim/harcırah "basit ödeme" (karar 8): tahakkuk olmadan yalnız ödeme yazılırsa sürücü carisi o tutar kadar borçlu görünür. Ödemeyle birlikte aynı tutarda tahakkuk (alacak) belgesi de yazılsın mı? Varsayılan: evet (bakiye sıfırlanır; DA-9 bordrosu geldiğinde tahakkuk oradan gelir, bu yol kapanır). Avans ödemesinde tahakkuk yazılmaz.

### Fable — Hesabım danışmanlığı (2026-11-21)

**1) Bugünkü yönlenme:** `LoginPage.tsx:55-57` her zaman `/` → `App.tsx:498` `LandingRedirect` → `guards.tsx:48-51` `me.landingPath` (en yüksek öncelikli rolün yolu, `UserAccount.java:84-89`) → DRIVER rolünde `/driver` (`V2__create_identity.sql:103`) → `DriverLayout` (AppShell dışında, `App.tsx:420-431`). Delikler: açılış rol verisidir (kopyalanan sürücü rolü `/dashboard`'a düşer); PWA ad düğmesi `/account`'a gider (`DriverApp.tsx:157-165`) ve `/account` AppShell içindedir (`App.tsx:1002`) — sürücü bugün ofis kabuğunu görüyor (`e2e/driver.spec.ts:90-93` buna bağlı); `/dashboard` izinsiz açılıyor (`App.tsx:499`).

**2) Tasarım:**
- Yalın kabuk `SelfServiceLayout`, rota `/hesabim`, AppShell dışında, `RequireAuth` + `DRIVER_APP`, `theme.ts:332` `driverTheme`. Sekmeler: Özet (kişisel bilgi + açık avans + sıradaki sefer) · Seferlerim (gelecek/geçmiş, ayrıntıda duraklar) · Avanslarım · İzinlerim · Ayarlar (`AccountPage` bütün olarak; başlık "Hesap ayarları"). "Maaş" için boş yer (DA-9).
- PWA'ya dokunmadan erişim: AppShell rotası `ShellSwitch` ile sarılır; sürücü-yalnız kullanıcıda (`me.linkedDriverId` dolu ve `DRIVER_APP` dışında izin yok) AppShell yerine `SelfServiceLayout` çizilir. `/account` aynı adreste yalın kabukta açılır (e2e :92 bozulmaz); `/dashboard` ve bilinmeyen yollar `/hesabim`'e döner.
- Geri dönüş: Hesabım başlığında "Sefer uygulaması" (`/driver`), aktif sefer kartında `/driver/trips/{id}`.
- Varsayılan açılış: tarayıcıda Hesabım, kurulu PWA'da `/driver`. V57'de `UPDATE role SET landing_path='/hesabim' WHERE code='DRIVER' AND landing_path='/driver'`; `LandingRedirect`'e istisna: `matchMedia('(display-mode: standalone)')` ve `DRIVER_APP` → `/driver` (manifest `start_url=/driver`). `e2e/driver.spec.ts:38` (`/driver$` bekliyor) güncellenir.
- Karma kullanıcı (ofis izni + bağlı sürücü): AppShell kalır; kullanıcı menüsüne "Sürücü hesabım".

**3) Güvenlik ve uçlar:**
- Kilit deseni `DriverAppService.java:335-345` `currentDriver()` (yoksa 403 `DRIVER_NOT_LINKED`) ve `:347-351` `requireOwnTrip` (başkasının seferi 404) ortak `CurrentDriver` bileşenine çıkarılır. Sınır sunucudadır.
- Olduğu gibi: `POST /auth/password` (`AuthController.java:116-120`), `GET /auth/me` (:99; `linkedDriverId` eklenir), `GET /driver/expenses` (`DriverAppController.java:112-128`), `GET /driver/trips` (:66-70) yalnız aktif sefer kartı için — yanıtı DEĞİŞMEZ (PWA çevrimdışı önbelleği).
- Kullanılamaz: `/fleet/drivers/{id}*` (kimlik parametreli, ofis izinli), `/fleet/drivers/{id}/personal-data` (düz T.C.).
- Yeni (hepsi `DRIVER_APP`, kimlik parametresi yok): `GET /driver/me` (ad, kod, telefon, ehliyet, iş yeri, şirket, durum, `nationalIdMasked`, `hasAddress`, güncel araç plakası, kendi belgeleri tip+bitiş; düz T.C./adres yok); `GET /driver/trips/list?scope=UPCOMING|PAST&page&size` (yeni sorgu; UPCOMING = QUOTED/PLANNED/LOADED/IN_TRANSIT, QUOTED "kesinleşmedi" etiketi; PAST = DELIVERED/INVOICED/CLOSED; CANCELLED hariç); `GET /driver/trips/{id}/detail` (duraklar `ShipmentStopRepository` üzerinden: tür, ad, adres, il/ilçe, enlem/boylam; irtibat adı/telefonu yalnız UPCOMING'de; fiyat ve cari yok); avans `GET/POST /driver/advance-requests`, `…/{id}/cancel`, `GET /driver/account-summary` (B2a); izin `GET/POST /driver/leave-requests`, `…/{id}/cancel` (B2b).
- Hesabım sorguları PWA IndexedDB önbelleğini kullanmaz.

**4) F3b kabul:** sürücü tarayıcıdan girer → `/hesabim`; ofis menüsü hiçbir adreste görünmez (`/dashboard`, `/account`, `/fleet` denenir); standalone'da açılış `/driver`; PWA ad düğmesi → yalın kabukta ayarlar, şifre değişir ve yeniden giriş ister; geçmiş seferler sayfalı; koordinatlı durakta harita bağlantısı (`geo:`/harita), koordinatsızda adres; 390 px'te avans talebi → ofis listesinde görünür → "Ödendi" sürücüde görünür; başka sürücünün sefer/talep kimliği 404; bağlı sürücüsü olmayan `DRIVER_APP` kullanıcısı "hesabınız sürücü kaydına bağlı değil" görür; `/driver` akışı ve mevcut PWA e2e adımları değişmeden geçer. Dosyalar: yeni `FE/pages/selfservice/**`; `FE/App.tsx` (rotalar; F3b → F3a sırası); `FE/auth/guards.tsx` + test; `FE/auth/authStore.ts` (`linkedDriverId`); `FE/components/AppShell.tsx` (yalnız kullanıcı menüsü öğesi); `FE/locales/tr/{driverSelf,account}.ts`; `frontend/e2e/driver.spec.ts` (:38) + yeni `e2e/driver-self.spec.ts`. `FE/pages/driver/**` ve `AccountPage.tsx` değişmez.

**B2 ekleri:** avans POST'unda kanal sunucuda `DRIVER_WEB` (PHONE yalnız ofis ucundan); `shipmentId` verilirse `requireOwnTrip`; isteğe bağlı `clientId` ile çift gönderim koruması; aynı türde açık talep varken ikinci talep 409; sürücü yanıtlarında fon, ödeyen ve finans notu yok, ret nedeni var; `DriverSelfServiceIT` (başka sürücü 404, bağsız kullanıcı 403, fiyat alanı yok).

**İzin talebi (B2b):** `driver_leave_request` (`driver_id`, `company_id`+`branch_id` bileşik FK, `start_date`, `end_date`, `leave_type` PAID|UNPAID, `reason`, `channel`, `status` SUBMITTED|APPROVED|REJECTED|CANCELLED, `reject_reason`, karar veren ve zamanı, `version`); sürücü uçları `GET/POST /driver/leave-requests` + `…/{id}/cancel`; ofis (FLEET_EDIT) `GET /fleet/leave-requests` (+facet), `POST /fleet/drivers/{id}/leave-requests` (kanal PHONE/OFFICE), `…/{id}/approve|reject`. "İzinde" saklanmaz, türetilir: bugünü kapsayan onaylı izin ya da `Driver.status=ON_LEAVE` → `activity=ON_LEAVE`. Etap tarihleri onaylı izinle çakışırsa engel değil uyarı (`DRIVER_ON_LEAVE`). Liste yanıtına `pendingLeaveRequests`. Kesinti (9.28) DA-9'da; `leave_type` şimdiden tutulur.

## İnceleme odağı (testle bağlanacak)

1. Kilit açma uçları kendi hesabına ve kiracılar arası çağrıya kapalı (P1-B1 IT).
2. Geçerlilik tarihli eşlemede çakışan/aynı gün değişim (P2-A IT).
3. LIMITED kullanıcının başka iş yerinin aracını/seferini görememesi yeni uçlarda (her kart).
4. Dolu şemada V46 NOT NULL göçü — iş yerisiz sürücü (P2-M IT).
5. Sefer düzenlemede finans kaydı olan seferin fiyat değişimi: fatura kesilmişse reddedilir, değilse günlüğe (P3-S1 IT).
