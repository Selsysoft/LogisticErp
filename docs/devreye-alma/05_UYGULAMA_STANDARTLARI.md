# 05 — Uygulama Standartları (Devreye Alma koşusu)

Bu belge DA koşusundaki her iş kartının **tek ölçütüdür**. Güvenlik ve tasarım burada bir kez kararlaştırıldı; kartlar yalnız kendi değişikliğini bu belgeye göre denetler. Değişiklik önerisi kart raporunda yazılır, belgeyi yalnız orkestratör günceller. `S` = `backend/src/main/java/org/ece/blackrose`, `FE` = `frontend/src`.

## 1. Güvenlik

1. **Yetki.** Her yeni uç `@PreAuthorize` taşır; denetleyicide sabit kalıbı: `private static final String EDIT = "hasAuthority('FLEET_EDIT')";`. İzin `S/identity/domain/Permission.java` enum'undan seçilir. Okuma `*_VIEW`, yazma `*_EDIT`/`*_MANAGE`/`SHIPMENT_DISPATCH`. Yeni izin gerekiyorsa enum'a eklenir ve ayrılmış migration'da `INSERT INTO role_permission` ile yönetici rolüne verilir (V11/V12 örnek). Yeni izin açmak yerine mevcut izin tercih edilir.
2. **SaaS konsolu** uçları `/api/v1/admin/**` altında, SaaS yöneticisi kimliğiyle; erişim `saas/web/AdminAccessAudit` deseniyle denetlenir. Kiracı kullanıcısı bu uçlara ulaşamaz (IT ile kanıtlanır).
3. **Şube/iş yeri kapsamı.** Kayıt listeleyen uçlar `BranchScopeService.allowedOrNull()` ile süzer; tek kayıt okuma/yazmada `requireVisible(branchId)`, yeni kayıtta `requireNew(branchId)`, güncellemede `requireForUpdate(new, old)`. LIMITED kullanıcı için en az bir IT: başka iş yerinin kaydı 404/403.
4. **Kiracı yalıtımı.** Şema-başına-kiracı; `TenantContext` dışında şema adı elle kurulmaz, SQL'de şema adı birleştirilmez. Kiracılar arası erişim gerektiren tek yer SaaS konsoludur.
5. **Girdi doğrulama.** İstek DTO'ları `record` + Bean Validation (`@NotNull`, `@Size`, `@Pattern`, `@PositiveOrZero`); denetleyicide `@Valid`. İş kuralı ihlali `BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "UPPER_SNAKE_KOD", "Türkçe mesaj")`. Tarih aralıkları (`validFrom <= validTo`), km'nin geriye gitmemesi gibi kurallar serviste.
6. **Hata gövdesi.** Yalnız `GlobalExceptionHandler` → `ApiError(code, message, details, traceId)`. Yığın izi, SQL, iç sınıf adı yanıtta yok. 404 için kayıt bulunamadı, kapsam dışı da 404 (varlık sızdırılmaz).
7. **SQL.** Spring Data / JPQL / `NamedParameterJdbcTemplate` ile parametreli. Dinamik sıralama alanı beyaz listeden. Dizgi birleştirmeyle SQL yok.
8. **Dosya yükleme.** Yalnız `S/files/FileService` üzerinden (uzantı beyaz listesi `ALLOWED_TYPES`, ad temizleme, ClamAV, boş dosya reddi, 20 MB). Yeni sahip türü `FileOwnerPolicy` ile kaydedilir (`fleet/service/FleetFilePolicies.java` örnek). İçe aktarma şablonu (.xlsx) da bu yoldan.
9. **Gizli/kişisel alanlar.** Şifre/API anahtarı: `CryptoConfig` içindeki ayrı `TextEncryptor` bean'i, `CompanyEDocumentSettingsService` deseni (boş şifre kayıtlıyı korur, yanıtta yalnız "şifre var" bayrağı). Kişisel veri (T.C. no, adres): `PersonalDataProtector` → `*_enc` + `*_hash` (arama/tekillik için) + `*_masked` (listede gösterilen). Düz metin kolon yok; yanıtta varsayılan maskeli, düz değer yalnız ayrı izinli detay ucunda.
10. **Denetim olayı.** Yetki/güvenlik işlemleri (2FA sıfırlama, şifre sıfırlama, yönetici ekleme, kiracı kurtarma), silme/iptal, ayar değişikliği ve kişisel veri düz okuma `AuditService.record(AuditEvent.X, "HEDEF:"+id, ayrıntı)` yazar. Yeni olay `S/identity/domain/AuditEvent.java` enum'una eklenir. Ayrıntıda şifre, token, düz kişisel veri yok.
11. **Alan düzeyinde değişiklik günlüğü** (DA-1 1.1'den itibaren) iş tablosunun kendi değişiklik tablosuna yazılır; `AuditLog` yerine geçmez.
12. **Yanıtta gereksiz kişisel veri yok.** Liste DTO'su yalnız ekranın gösterdiği alanları taşır; e-posta/telefon/kimlik alanları gerekmedikçe eklenmez.
13. **Hız sınırı.** Kimlik doğrulamasız ya da kilit açma uçlarında (sıfırlama, kurtarma) mevcut sınırlayıcı kullanılır; hiçbir yeni uç kimlik doğrulamasız açılmaz.
14. **Finans.** Cari hareketi yalnız `LedgerService`, banka/kasa yalnız `FundLedgerService`; `source_type/source_id` tekrar önleme; silme yerine ters kayıt; para/yasal belge tablolarında `company_id` + bileşik FK.

## 2. Veri ve migration

- Numaralar `yurutme/PLAN.md` "Migration tablosu"ndan; başka numara kullanılmaz, migration'lar paralel yazılmaz.
- Tenant: `backend/src/main/resources/db/migration/tenant/V<n>__<ad>.sql`; admin: `.../admin/`.
- Yeni tablo: `id uuid PK`, denetim kolonları (`created_at/by`, `updated_at/by`, `deleted`) — varlık `AuditableEntity`'den türer. Para tablolarında `company_id`.
- Geçerlilik tarihli eşleme: `valid_from date NOT NULL`, `valid_to date NULL` (açık uç = güncel); aynı kaynakta çakışan aralık serviste reddedilir, etkin kayıt için kısmi tekil dizin (`WHERE valid_to IS NULL AND NOT deleted`).
- Mevcut veriyi bozan değişiklikte (NOT NULL eklemek) önce veri düzeltme adımı, sonra kısıt; dolu şemada çalışan IT ile sınanır.
- Silme yok: `deleted = true` + denetim olayı.

## 3. Kod düzeni (backend)

- Modül yapısı: `S/<modül>/{domain,repository,service,web}`. Depolar modül başına tek dosyada (`FleetRepositories.java`), enum'lar `FleetTypes.java` / `ShipmentTypes.java` içinde.
- Denetleyici, `XxxDtos.java` (iç içe `record`'lar) ve MapStruct `XxxMapper.java` `web/` altında. Varlık yanıtta dönmez.
- İş kuralı serviste, `@Transactional` serviste. Denetleyici ince.
- Biçim: Spotless (googleJavaFormat) `verify` içinde koşar; kart sonunda `mvn -B -f backend/pom.xml spotless:apply` çalıştırılır.
- Yeni bağımlılık eklenmez (gerekirse kart raporunda öner).

## 4. Test (backend)

- **TDD zorunlu** servis ve uçlarda (`superpowers:test-driven-development`): önce kırmızı test.
- Birim test: `backend/src/test/java/...` aynı paket, `XxxTest.java`. Entegrasyon: `XxxIT.java`, `AbstractIntegrationTest`'ten türer (`createTenant`, `acceptInviteAndLogin`, `login`, `bearer`, `tenant(code)`, `createBranch`, `RecordingMailerConfig.SENT_NOTICES`).
- Her uç için IT: başarılı yol, yetkisiz (403), doğrulama hatası (400/422), kapsam (LIMITED) varsa.
- Hedefli koşu: `mvn -B -f backend/pom.xml -Dtest=XxxTest -Dit.test=XxxIT -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false verify` (Docker gerekli).
- JaCoCo eşiği (`-Pcoverage`): satır %93, dal %76 — yeni kod kendi kapsamını taşır; dallar (hata yolları) test edilir.

## 5. Tasarım (frontend)

Kaynak: `04_TASARIM_PLANI.md`, `ek/09_adminlte_uyarlama.md`. Tokenlar yalnız `FE/theme.ts` içinde tanımlanır; sayfalarda sabit renk/ölçü yazılmaz (`theme.palette.*`, `theme.spacing`).

| Token | Değer |
|---|---|
| primary | `#007bff`, hover `#0069d9`, koyu `#0062cc` |
| success / warning / error / info | `#218838` / `#ffc107` (koyu yazı) / `#dc3545` / `#117a8b` |
| üst çubuk | `#007bff`, beyaz yazı 600, 56 px |
| logo kutusu | `#0062cc`, menü genişliğinde |
| yan menü | zemin `#1e293b`, bölüm başlığı zemin `#0f172a` yazı `#94a3b8`, bağlantı `#cbd5e1`, etkin: beyaz + sol 3 px `#007bff`; genişlik 240 px, ray 56 px |
| içerik zemini | `#ecf0f5`, dolgu 16 px |
| kutu | `#fff`, katmanlı gölge (`TOKENS.box.shadow`: 1 px kenar + yakın + yumuşak alt gölge), üst çizgi 3 px (varsayılan `#cbd5e1`, birincil/başarı/uyarı/tehlike/bilgi = `#007bff`/`#28a745`/`#ffc107`/`#dc3545`/`#17a2b8`) |
| ayırıcı | `#e2e8f0`; tablo başlığı zemin `#eef2f7`, yazı `#334155` 700 12 px büyük harf, alt kenar 2 px `#cbd5e1`; satırdaki bağlantı (plaka, sefer no, cari) 600 |
| yazı | Open Sans 400/600/700, temel 14 px; sayfa başlığı 20 px 700, kutu başlığı 15–16 px 700; etiket (dt, pencere alan etiketi, grup başlığı) 12 px 700 `#475569`, değer (dd) 600 koyu; gösterge rakamı 24–28 px `font-variant-numeric: tabular-nums` |
| köşe | 4 px; giriş, düğme (tüm boylar) ve geçiş düğmesi 34 px, yatay iç boşluk 14 (küçük 12) px; tablo satırı 34 px (sıkı 30 px) |
| derinlik (2026-12-05) | `TOKENS.depth`: dolu düğme üst iç ışık + alt iç kenar + dış gölge, basılınca iç gölge ve 1 px aşağı; çerçeveli düğme/geçiş düğmesi beyaz zemin + alt iç kenar; sayfa başlığı ve liste başlık çubuğu beyaz şerit, sol 4 px birincil kenar, `depth.header` gölgesi |
| pencere/form (2026-12-05) | alanlar 2 sütunlu ızgara (`FormDialog` otomatik, özel pencerede `FieldGrid`); onay kutusu, çok satırlı metin, radyo grubu ve satır grupları tam satır; pencere bant dolgusu 11/14/10 px × 20 px |
| durum etiketi | 22 px, pastel zemin + koyu yazı, metinli |

- **Gradyan yok.** Derinlik yalnız gölge katmanlarıyla verilir. Tam dolgulu renkli kutu yok (özet kutusu beyaz + renkli ikon/çizgi).
- **Kaynak (2026-12-05):** kullanıcının arayüz denetimi isteği — etiket/değer ayrımı, eş yükseklikli araç çubuğu, yan yana form alanları, sıkı yerleşim, dokunsal derinlik.
- **ZTO finans ekranlarının içeriği değişmez.** `FE/zto/**` altında yalnız kabuğa bağlanan stil eki (`zto-overrides.css`) ve kabuk ölçüsüne bağlı testler değişebilir.
- **Ürün adı metni değişmez** (karar bekliyor).
- **Yeni ekran kalıbı:** sayfa başlığı (h1, 20 px) + gerekirse alt başlık → süzgeç kutusu → tablo kutusu (`Paper` + üst çizgi). Detay: solda özet, sağda sekmeler. Kırıntıdaki modül adı **düz metin** (bağlantı değil; gezinme testleri bozulmasın).
- **Durum sözlüğü:** durum → renk eşlemesi tek yerden (sefer: PLANNED=bilgi, LOADED/IN_TRANSIT=birincil, DELIVERED=başarı, INVOICED/CLOSED=varsayılan, CANCELLED=tehlike, QUOTED=uyarı; belge: geçerli=başarı, yaklaşıyor=uyarı, dolmuş/eksik=tehlike). Etiket her zaman metin taşır.
- **Ortak bileşenler:** `FE/components/` (`AppShell`, `EmptyState`, `ErrorState`, `lazyPage`), modül yerleşimleri `FE/pages/<modül>/<Modül>Layout.tsx`. Yeni ortak bileşen T3'e kadar açılmaz; gerekiyorsa sayfa içinde kalır.
- **Tablo sütunları** kararlı `id` taşır (ileride DA-R ızgarası için).

## 6. Frontend web rehberi (modern-web-guidance, bir kez sorgulandı)

Kaynak rehberler: `color`, `accessibility`, `responsive-table`, `sortable-table`, `forms`, `accessible-error-announcement`. Ajanlar yeniden sorgulamaz.

**Renk/kontrast.** Durum yalnız renkle verilmez (etiket metni ya da ikon). Normal metin ≥ 4,5:1 (14 px'te neredeyse her metin normal); `text.secondary`, placeholder buna göre. Kenar, ikon, odak halkası ≥ 3:1 — `MuiOutlinedInput` kenarı `#767676` ya da koyusu. `#007bff` üzerinde beyaz yazı yalnız 600 kalınlıkta ve kısa etiket. Koyu menüde seçili öğe yalnız tonla değil sol şeritle de belirtilir. Forced-colors'da gölge kaybolur: kutu ayrımı için `@media (forced-colors: active)` içinde `border` yedeği.

**Tablo.** Sıralanabilir başlık: `TableCell sortDirection={order|false}` + içinde `TableSortLabel` (metin yalnız kolon adı; `aria-sort`u MUI üretir). Sunucu sıralaması: ilk tık artan, tekrar yön değişir. Sıralama/sayfa değişince tek gizli `role="status"` öğesine özet ("Tarih'e göre azalan, 25 kayıt"); tabloya `aria-live` yok. Her `Table` erişilebilir ad alır (`aria-labelledby` sayfa/kutu başlığı). Kaydırılan `TableContainer`: `role="region"` + `aria-labelledby` + `tabIndex={0}`. Uzun tabloda `stickyHeader`. Tutar/tarih ham değere göre sıralanır; istemcide `Intl.Collator('tr', {numeric:true})`. Uzun hücre `noWrap` + `Tooltip`.

**Form.** Her alanda görünür `label` + `id`; `placeholder` etiket değildir. İpucu kalıcı `helperText`. Hata `error` + `helperText` (MUI `aria-invalid` atar); dokunulmamış alan kırmızı başlamaz; doğrulama `onBlur`'da, `onChange` yalnız düzelen hatayı temizler; gönderimde odak ilk hatalı alana. Gönder düğmesi doğrulama için pasifleştirilmez; gönderim sürerken `loading`/`disabled` (çift kayıt). Diyalog formu `<form onSubmit>`: birincil `type="submit"`, diğerleri `type="button"`. 2–5 seçenek `RadioGroup`, 6+ `Select`, uzun/dinamik liste `Autocomplete`. Kimlik/kod alanlarında (T.C., VKN, IBAN, plaka, seri no) `type="number"` yok: `inputMode="numeric"` + `pattern`, `spellCheck={false}`. Kayıt sonucu Snackbar `role="status"`, kritik hata `role="alert"`.

**Odak ve klavye.** MUI `Dialog`'da `disableRestoreFocus`/`disableEnforceFocus` kullanılmaz; `aria-labelledby` = `DialogTitle` id. Kabuk: `AppBar component="header"`, menü `<nav aria-label="Ana menü">`, tek `<main id="icerik">`; header'dan önce odakta görünen "İçeriğe atla" bağlantısı. Daraltılmış rayda her öğe `aria-label` (görünür metinle aynı) + `Tooltip placement="right"`, ikon `aria-hidden`. Daralt düğmesi `aria-label` + `aria-expanded` + `aria-controls`; etkin bağlantı `aria-current="page"`. Gizli menü içeriği tab sırasında kalmaz (`inert`/`hidden`). Menü öğeleri gerçek bağlantı (`component={Link}`), `div onClick` yok, pozitif `tabIndex` yok. Satır başına çoklu ikon düğmede ayrışık ad (`aria-label={\`${plaka} düzenle\`}`). Odak `:focus-visible` ile 3:1 `outline`; `outline: none` karşılıksız bırakılmaz. Hedef ≥ 24×24 px.

## 7. Frontend kod ve test

- Klasörler: `FE/api/` (`apiRequest<T>()`, `ApiError`), `FE/pages/<modül>/`, `FE/components/`, `FE/zto/`, metinler `FE/locales/` (i18n). Yeni metin i18n anahtarıyla.
- Veri: TanStack Query v5 (`useQuery` + `keepPreviousData`, yazmada `useMutation` + `invalidateQueries`). axios yok.
- Test: vitest + Testing Library, dosya kaynağın yanında `*.test.tsx`; rol/etiketle sorgula (`getByRole('button', {name})`). Hedefli koşu: `cd frontend && npx vitest run <dosyalar>`.
- Kart sonunda: `cd frontend && npx eslint <değişen dosyalar> && npx prettier --check <değişen dosyalar>`.
- Uçtan uca: `frontend/e2e/*.spec.ts` (Playwright; yalnız orkestratör koşar). Menü seçicilerini bozacak metin değişikliği raporda yazılır.

## 8. Kart sonu kontrol listesi (rapora madde madde kopyalanır: ✅ / ➖ uygulanmaz / ❌ + neden)

1. Yeni/değişen her uçta `@PreAuthorize` ve doğru izin var; yetkisiz çağrı IT'de 403.
2. Liste ve tek kayıt uçlarında iş yeri kapsamı uygulandı (gerekiyorsa LIMITED IT'si).
3. İstek DTO'sunda Bean Validation + `@Valid`; iş kuralı `BusinessException` (UPPER_SNAKE kod, Türkçe mesaj).
4. SQL parametreli; dinamik sıralama beyaz listeden.
5. Gizli alan şifreli, kişisel veri `PersonalDataProtector` ile; yanıtta maskeli; gereksiz kişisel veri yok.
6. Güvenlik/silme/ayar işlemlerinde `AuditEvent` yazıldı; ayrıntıda gizli veri yok.
7. Finans yazımı yalnız `LedgerService`/`FundLedgerService`; silme yok, ters kayıt.
8. Migration yalnız ayrılmış numarada; dolu şemada çalışır; silme yerine `deleted`.
9. TDD: önce kırmızı test görüldü; hedefli test komutu ve **yeşil çıktı özeti** raporda.
10. Spotless / eslint / prettier değişen dosyalarda temiz.
11. Tasarım tokenları `theme.ts`'den; sabit renk/ölçü yok; gradyan yok; durum etiketi metinli.
12. Erişilebilirlik: etiketli alanlar, ikon düğmede ayrışık `aria-label`, diyalog odağı, klavyeyle kullanılabilir.
13. ZTO finans ekranlarının içeriği ve ürün adı metni değişmedi.
14. Kartın dosya sahipliği dışında dosyaya dokunulmadı (dokunulduysa liste + neden).
15. Açık noktalar ve standarda ekleme önerisi raporda.
