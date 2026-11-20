# Devreye Alma Yürütme Günlüğü

Koşu: `06_YURUTME_PROMPTU.md` — Paket 0–3 (E1 kod tarafı). Başlangıç: 2026-11-19. Dal: `zto-finans-eklemeleri`.

## Paket özeti

### Paket 0 — Hazırlık
- Planlama belgeleri commit edildi: `87718f5 DA: devreye alma planlama belgeleri`.
- Taban ölçüm yeşil: `mvn -q -DskipTests package` çıkış 0; frontend vitest 192 dosya / 1908 test geçti.
- `05_UYGULAMA_STANDARTLARI.md` ve `yurutme/PLAN.md` yazıldı; migration numaraları ayrıldı (admin V9, tenant V42–V51, yedek V52 / admin V10).


### Paket 1 — notlar
- İlk workflow koşusunda (wf_a4a778ca-d83) API'ye ağ erişimi kesildi (ENOTFOUND): 17 ajandan 16'sı düştü. Yalnız P1-F3 (1.30) bitti: vitest 366/366 yeşil, `toPageRequest` en çok 200, "Tümü" kesilince `role="status"` uyarısı. P1-B1 ve P1-F0'ın yarım değişiklikleri çalışma ağacında kaldı; koşu aynı betikle sürdürüldü, ajanlara mevcut işi tamamlamaları söylendi.
- İkinci koşuda (sürdürme) P1-B1, B3, R1, F1, F2, F3 bitti; B2 ve F0 yine ağ kesintisine takıldı, ayrı ajanlarla tamamlanıyor. İnceleme (code-review + security-review) 9 bulgu verdi, 8'i düzeltildi:
  - SaaS yöneticisi şifre/2FA sıfırlaması eski JWT'leri geçersiz kılmıyordu → `saas_admin.token_version` (admin **V9**), token'da `tv` iddiası.
  - Kiracı kurtarma sahipsiz kiracıyı ACTIVE yapabiliyordu → sahip yoksa FAILED + 400 `TENANT_OWNER_REQUIRED`; plan/deneme süresi kiracıda saklanır (admin **V10**); `claimProvisioning` ile atomik koşullu UPDATE (eşzamanlı ikinci çağrı 409).
  - Yedek betiği hata anında doğrulanmış yedeği de siliyordu → yalnız başarısız adımın dosyası silinir.
  - `toPageRequest` çağıranın büyük sınırını eziyordu → `maxPageSize` parametresi (FundStatement 500).
  - Tema: uyarı rengi beyaz zeminde 1,6:1 → `warning.dark #856404`; üst çubukta odak halkası beyaz; ana sayfada eksik `zto-finans` modül metni.
- **Fable danışmanı** (kullanıcı isteği, O-1) 15 madde verdi; engelleyici yok. Uygulananlar: retry-provisioning'de mevcut sahipken yeni PATRON açılmaz (409), sıfırlama/giriş yarışına hedefli UPDATE + `@DynamicUpdate`, kurtarma değişkenine son kullanma tarihi + tüm yöneticilere bildirim, SaaS yöneticisi kendi şifresini değiştirme ucu, bootstrap denetim olayı, açılışta `PROVISIONING → FAILED` süpürmesi, kiracı 2FA sıfırlamada kullanıcıya bildirim, yedek belgesinde anahtar saklama ve göç provası, `check-backup.ps1`, KILIT_ACMA PowerShell örnekleri; frontend: sürücü kökünde yerel tema (medium, 48 px), açık zeminde birincil metin `#0062cc`, "Tümü" uyarı metni, `VITE_APP_VERSION`, ProcessChain gradyanı. Plana: migration numara kuralı ve paket başı PG15 koşusu; V46 iş yerisiz kiracı durumu.
- **Sıra sapması:** P1-F0 düştüğü halde zincir P1-F1/F2'ye geçti; "önce" görüntüleri son commit'ten (HEAD) ayrı worktree'de üretildi (18 + 18 görüntü, `gorseller/once`, `gorseller/sonra`).
- **Tam doğrulama (backend, yalıtılmış kopya):** birim 346/346, IT 487 — 6 kırmızının açıklaması: `OpenApiContractIT` ve `MigrationSamplesIT` kopyada `docs/` olmadığı için (kopyaya eklenince yeşil); OpenAPI sözleşmesi 6 yeni uçla güncellendi (`docs/api/openapi.json`); `SettlementReverseIT` 2 test gece yarısı yarışı (`AccountTestSupport.TODAY` sınıf yüklenirken hesaplanıyor; koşu 00:00'ı geçti) — önceden var, yeniden koşuda 11/11 yeşil. JaCoCo eşikleri karşılandı.
- **Frontend:** lint, prettier (`--end-of-line auto`), vitest 194 dosya / 1936 test, build yeşil.
- **Playwright:** ilk koşu 66/73. Gerçek kök neden: kabuktaki "Menüyü d**ara**lt" düğmesi `getByLabel('Ara')` alt dizgi eşleşmesine takılıyordu → "Menüyü küçült". ZTO stil sızıntısı testi gerçek sızıntı değil, SPA geçişi bitmeden ölçüm yarışıydı (önceden var) → `e2e/support.ts` geçiş ve istek bekleme. Diğerleri yük kaynaklı (paralel mvn) ya da ilk TCMB çekimi.
- **Playwright (son, Fable incelemesi):** 4 işçide 67–71/73 arası değişken kırmızılar HEAD'de de üretildi (soğuk ZTO açılışı 10 sn'yi aşıyor, iş yeri select2 yükleme yarışı, `#cdConfirmModal` takılması). Paket 1 kaynaklı tek etki `support.ts` beklemelerinin `zto-bills:149` süresini tüketmesiydi → sızma kontrolüne 120 sn taban. Yerel `workers: 2` + `zto-accounts` select2 etkinlik beklemesi. Sonuç: 2 işçide **71 geçti / 2 atlandı / 0 düştü**.

### Paket 2 — DA-2 filo temel verisi (2026-11-20)

- Kartlar P2-M, P2-A, P2-B, P2-UI1, P2-UI2, P2-I bitti, takılan kart yok. Migration tenant V42–V47 (PG16 ve PG15'te göç IT'leri yeşil).
- İnceleme: kod (medium) + güvenlik + Fable danışman → tek düzeltme ajanı. Kabul edilen bulgular: etap km tarihi, km yeniden hesabı, km/eşleme iptal uçları, içe aktarma önizleme uyarısı, taşeron değişiminde eski araç bilgisinin temizlenmesi, `useFleetDefaults=false`, kapsam dışı kaydın plaka/adının iletide ve geçmişte gizlenmesi.
- 02 işaretleri: ✅ 2.1, 2.3, 2.4, 2.5, 2.7, 2.8, 2.9; 🟦 2.2, 2.6, 2.10, 2.11, 2.12 (nedenler 02 Uygulama Notu'nda).

## Otonom kararlar

- **O-1 (P0):** Kullanıcının "hata/öneri/gelişme olursa /advisor fable" isteği: `/advisor` bir CLI komutudur, oturum içinden çağrılamaz. Karşılığı olarak takılan kart, kırmızı doğrulama ya da önemli tasarım/öneri anında `model: 'fable'` ile tek danışman ajanı çağrılır; sonucu buraya yazılır.

- **O-2 (P0):** Backend kartları tek zincirde sırayla yürür; aynı Maven modülünde eşzamanlı `mvn verify` hedef klasörü (`target/`) çakıştırır. Frontend kartları paralel.
- **O-3 (P0):** 1.30 düzeltmesi sunucu sınırını (200) yükseltmez; istemci 200'e sınırlanır ve kesilmede uyarı gösterilir (güvenli seçenek; ağır sorgu açılmaz).
- **O-4 (P0):** Tek SaaS yöneticisinin kilitlenmesi için kurtarma yolu: sunucu ortam değişkeniyle tek seferlik 2FA sıfırlama (yalnız sunucuya erişimi olan yapabilir), denetime yazılır.

- **O-5 (P1):** Yeni SaaS yöneticisinin geçici şifresini işlemi yapan yönetici belirler, posta dışından iletir; e-postaya yalnız bildirim gider (davet akışı kurulmadı). Kurtarma değişkeni `BLACKROSE_SAAS_RECOVERY_EMAIL` (`KILIT_ACMA.md`).
- **O-6 (P1):** Kiracı kullanıcısının 2FA sıfırlaması `tokenVersion`'ı artırır; açık oturumlar düşer.
- **O-7 (P1):** Admin V10 (plan "yedek" olarak ayrılmıştı) kiracı kurtarma düzeltmesinde kullanıldı. Admin yedek numarası artık V11.
- **O-8 (P1):** Üst çubukta ve dolu düğmede `#007bff` üzerinde beyaz yazı (3,98:1) korunur; bu WCAG AA'nın (4,5:1) altında **bilinen marka sapmasıdır** (04 kararı 6), uyumlu sayılmaz. Telafi: 600 kalınlık, kısa etiket, açık zeminde metin olarak `#0062cc`.
- **O-9 (P1):** Tema, kutu üst çizgisini `Paper`'a küresel uygulamaz (her menü/popover'a çizgi eklerdi); token olarak durur, T3'te bölüm bileşeniyle kullanılır. Giriş alanları küresel `size="small"` (≈36 px).
- **O-10 (P1):** Yeni yedek betikleri PowerShell 5.1 + Windows Görev Zamanlayıcı (üretim Windows VDS, PG15). Prova bu makinede PG15 kapsayıcısıyla yapıldı (yerel PG15 araçları compose PG16 dökümünü okumuyor).

- **O-11 (P1):** Bu Windows makinesinde `npm run format:check` ~187 dosyada uyarı verir (`core.autocrlf=true` → CRLF, prettier LF bekler); önceden de böyleydi, CI (Linux) etkilenmez. Yerel doğrulamada `npx prettier --check --end-of-line auto src e2e playwright.config.ts` kullanılır. Kalıcı çözüm (frontend için `.gitattributes eol=lf` ya da prettier `endOfLine: auto`) "Devreden işler"de.
- **O-12 (P1):** "Tümü" uyarısından "dışa aktarın" önerisi kaldırıldı: sunucu taraflı kipte dışa aktarım yalnız yüklü sayfayı verir.

- **O-13 (P1):** `TENANT_PROVISIONING_RETRIED` denetim ayrıntısına davet edilen sahibin e-postası yazılır. 05 §1.10 "düz kişisel veri yok" kuralının istisnası: SaaS yöneticisinin müşteri kiracısına sahip açması güvenlik açısından kimin davet edildiğinin izlenmesini gerektirir; mevcut denetim kaydı da aktör e-postasını tutar.
- **O-14 (P1):** Giriş yolları `@Transactional(noRollbackFor = BusinessException.class)` oldu (varlık yönetilir, `@DynamicUpdate` ile yalnız değişen kolon yazılır); şifre/2FA sıfırlama ve `tokenVersion` artışı hedefli UPDATE. `LoginResetRaceIT` ile kanıtlandı.

- **O-15 (P1):** VS Code Java eklentisi (redhat.java) `backend/target/` dizinini kilitliyor ve koşu sırasında yeniden yazıyor; bu, yarıda kalan derlemeler, `mvn clean` hatası ve sahte IT kırmızılarına yol açtı. Paket sonu tam doğrulama artık backend'in scratchpad'e kopyasında (`target` hariç) koşulur. Tam doğrulamada bir gerçek hata bulundu ve düzeltildi: kurtarma tarihinde saat dilimsiz `LocalDate.now()` (`TimeZoneUsageTest`) → `Europe/Istanbul`.

- **O-16 (P1):** 1.30 için `FundStatementTab`/`TransfersTab` dosyalarına yalnız `maxPageSize` prop'u geçildi (sunucu sayfa sınırı 200). Görünüm ve akış değişmedi; "ZTO ekran içeriği değişmez" kuralının ihlali sayılmadı.

- **O-17 (P2):** V46: iş yerisiz sürücüler en eski etkin iş yerine (yoksa en eski pasif, hiç yoksa yeni "Merkez" iş yeri) atanır, sonra `branch_id` NOT NULL. **LIMITED etkisi:** önceden iş yerisiz sürücüler herkese görünüyordu; artık yalnız atandıkları iş yerine kapsamı olan LIMITED ve ALL kullanıcılar görür. Yanlış iş yerine düşen sürücü ALL kullanıcı tarafından düzeltilir.
- **O-18 (P2):** Eşleme kuralları: değişimde önceki kayıt yeni başlangıçtan bir gün önce kapanır; aynı gün değişim önceki kaydı siler (`FLEET_ASSIGNMENT_REPLACED` denetimi); kesişen aralık 422 `ASSIGNMENT_OVERLAP`; `validFrom` en çok 31 gün ileri; km geriye gitme tarih sırasına göre.
- **O-19 (P2):** Düz T.C. no/adres yalnız `/fleet/drivers/{id}/personal-data` ucunda (`FLEET_EDIT`, her okuma denetime yazılır); listede maskeli. Kimlik no 11 haneli T.C./YKN algoritmasıyla; yabancı pasaport no desteklenmiyor.
- **O-20 (P2):** İçe aktarma yalnız yeni kayıt açar (mevcut plaka/kod satır hatası); dosya saklanmaz, yalnız .xlsx, 5 MB, ClamAV taraması, sayfa başına 2000 satır; mevcut poi-ooxml. LIMITED kullanıcıda araç satırında iş yeri zorunlu.
- **O-21 (P2):** Kapsam dışı kayda erişimde mevcut 403 `BRANCH_OUT_OF_SCOPE` korundu (05 §1.6 404 öneriyor; standarda not).

- **O-22 (kullanıcı isteği, 2026-11-20):** Liste ekranları ZtoFabrikaHAL `SalesProductLogistic/Index` kalıbına benzer: durum çipleri sayaç+süzgeç, her listede dinamik süzgeç kartı (çok değerde kart içi arama, ör. plaka), işler az ekranda (tek çekmece, sekmeler). Paket 3'e P3-L (sunucu süzgeç + `facets`) kartı eklendi, P3-UI bu kalıpla yazılır; diğer listelere yayılması ve araç kartının tek ekranda toplanması Paket 4'e.

## Kullanıcıya sorulacaklar

- **S-1 (güvenlik, acil):** `docs/URETIM_KURULUM.md` satır 184 sonrasında düz metin parolalar var (`kara123456*`, `Dev-Admin-12345`, `blackrose/blackrose`). Bu metin `ef9041b` ile **origin'e push edilmiş** durumda. P1-R1 dosyadan kaldırır, ama git geçmişinde kalır. Bu parolalar geliştirme dışında (üretim, kişisel hesap) kullanılıyorsa değiştirilmeli; depo herkese açıksa geçmiş temizliği (filter-repo + force push) sizin kararınız — bu koşu yapmaz.
  - **Yanıt (kullanıcı, 2026-11-19):** parola eski, kullanılmıyor. Geçmiş temizliği gerekmez; dosyadan kaldırılması yeterli. Kapandı.

## Ertelenen kontroller

- **E-1 (P1-B2):** Tam IT takımının PostgreSQL 15'te koşusu yapılmadı. Yerelde 5 temsilî IT (AuthenticationIT, ShipmentIT, AccountLedgerQueryIT, FundTransferIT, TenantIsolationIT) 48/48 yeşil. Tam koşu `.github/workflows/pg15.yml` (elle + haftalık) ile; ilk push sonrası elle tetiklenmeli.

## Devreden işler

- **D-1:** Yerel `format:check` CRLF sorunu (O-11) — frontend için `eol=lf` kararı.
- **D-2:** Oturum dışı mobil sayfalar (TrackingPage, LoginPage) için dokunmatik tema (sürücü temasına benzer) — DA-T T4.
- **D-3:** `CenteredCard.tsx` ızgara deseni `linear-gradient` (dolgu değil desen) — DA-T T4'te gözden geçirilir.
- **D-5 (görsel, P1-F0):** `zto-cari-listesi-dar` kart görünümünde sütunlar taşıyor/çakışıyor (önce görüntüsünde de var; ZTO ekranı, içerik değişmez kuralı → ayrı karar). ZTO banka/kasa ve ödemelerde ZTO'nun kendi mavi kenar şeridi yeni koyu menünün yanında ikinci gezinti şeridi gibi duruyor (önce de vardı) — DA-T T3/T4'te değerlendirilir. Dar ekranda menü uzadı, son öğe kaydırmayla görünüyor (beklenen).
- **D-6:** Üretim WinSW XML'ine `-Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8` (Windows'ta log Türkçe karakterleri bozuk). `TenantService` hata yolunda `markFailed + save` tüm varlığı yazar; eşzamanlı askıya almayla yarışabilir (hedefli UPDATE'e çevrilmeli).
- **D-7:** `AccountTestSupport.TODAY` sınıf yüklenirken hesaplanıyor; gece yarısını geçen koşuda `SettlementReverseIT` düşer — yöntem içinde `tenantToday()` çağrılmalı. ZTO modal geçişi (`#cdConfirmModal` `show` sınıfı olmadan açık kalıyor) yük altında `zto-account-transactions` e2e'sini düşürüyor; yeniden üretilemedi, `src/zto/**` kapsamı. İlk TCMB kur çekimi 38 sn (nginx 499) — `exchange-rates/refresh` zaman aşımı/arka plan işi.
- **D-4:** Docker ile derlemede `--build-arg VITE_APP_VERSION=…` notu `docs/URETIM_KURULUM.md`'ye.
- **D-8:** ZTO finans CSS paketi 1,2 MB; 4 işçili e2e'de tarayıcıda 6–7 sn ayrıştırma → soğuk açılış 10 sn'yi aşıyor. Yerelde `workers: 2` ile çözüldü; kalıcı çözüm CSS'i bölmek/küçültmek (performans işi).
- **D-9:** `#cdConfirmModal` takılması kök nedeni (Fable, kod okumasından): `TransactionDialogs.tsx` `settle()` aynı çizimde modalı kapatıp düğme sınıfını değiştiriyor; kabarcıklanan `transitionend` react-bootstrap'ın yedek zamanlayıcısını iptal ediyor. Öneri: kapanırken içerik `onExited`'a kadar korunmalı ya da `ZtoModal` çocuk `transitionend`'lerini durdurmalı. `src/zto/**` → kullanıcı kararı.
- **D-10 (P2):** Etap km girişi, taşeron plaka/şoför girişi ve `useFleetDefaults=false` seçeneği için ekran yok (`LegsSection`) → P3-UI. `LegResponse` km alanlarını taşımıyor.
- **D-11 (P2):** Gider km'si `vehicle_odometer_reading`'e EXPENSE kaynağıyla yazılmıyor (yeniden hesap gider km'sini zaten sayar); aynı gün iki etabın km sırası çözülmedi.
- **D-12 (P2):** İçe aktarma önizlemesinde plan sınırı yalnız uyarı; kayıtta 409. Müşteri kiracısının planı 75 aracın (+dorseler) üzerinde olmalı (0.1). Sürücü belge tipleri ve takip cihazı içe aktarmada yok.
- **D-13 (P2):** Canlıya çıkmadan (DA-0/DA-14): kiracı başına iş yerisiz sürücü ve LIMITED kullanıcı sayımı; T.C. no araması URL'de gidiyor → IIS günlüğünde maskeleme ya da POST ucu.
- **D-14 (P2):** `VehicleResponse` listede de piyasa şoförü telefonunu taşıyor (liste DTO'su ayrılmalı). Araç/sürücü süzgeci 200 kayıtla sınırlı (sunucu araması P3-UI). 2.10 Z39 paylaşım izni, 2.11 avans/maaş şirket türetmesi yapılmadı.
