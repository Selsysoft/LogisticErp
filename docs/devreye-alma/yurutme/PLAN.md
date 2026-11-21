# Devreye Alma Koşusu — Uygulama Planı (Paket 1–4)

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

## İnceleme odağı (testle bağlanacak)

1. Kilit açma uçları kendi hesabına ve kiracılar arası çağrıya kapalı (P1-B1 IT).
2. Geçerlilik tarihli eşlemede çakışan/aynı gün değişim (P2-A IT).
3. LIMITED kullanıcının başka iş yerinin aracını/seferini görememesi yeni uçlarda (her kart).
4. Dolu şemada V46 NOT NULL göçü — iş yerisiz sürücü (P2-M IT).
5. Sefer düzenlemede finans kaydı olan seferin fiyat değişimi: fatura kesilmişse reddedilir, değilse günlüğe (P3-S1 IT).
