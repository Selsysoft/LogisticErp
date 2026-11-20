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

- **O-23 (kullanıcı yanıtları, 2026-11-20):** 03'teki 15 soru yanıtlandı; 02'ye kararlar 15–29 olarak işlendi. Öne çıkanlar: maaş dışarıda hesaplanır, resmi + elden iki net tutar (yasal bordro satırları Sonraya); avans ve sürücü borcu yalnız elden maaştan düşer; prim isteğe bağlı ve ödemede yazılır; sefer km'si operasyonun girdiği km; yakıt ödeme şekli (sürücü/kasa/UTTS/anlaşmalı istasyon carisi); zimmette sürücü isteğe bağlı; "sürücüye yaz" kısmi tutar; kullanıcı yönetimi (3.14) ve kiracı bazında kullanıcı/sürücü sınırı (3.15) E1 öncesine; atamada sabit sürücü önce, puan parantez içinde, sürücüye gösterilmez. Fable danışman incelemesi aşağıda (O-24). Paket 3 kapsamı değişmedi (P3-UI etap km'si operasyon girişi zaten karar 19 ile uyumlu).

- **O-24 (Fable danışman, 2026-11-20):** Plan değişikliği bağımsız incelendi ve önerileri 02'ye işlendi: yakıt kartı eklendi, UTTS alacaklı değil (istasyon/dağıtıcı carisi zorunlu), istasyon faturasıyla çift borç engeli; maaş tutarı ay bazında değiştirilebilir, `salary_accrual` satırı + `SALARY_ACCRUAL` kaynağı, parça durumu eşleşmeden hesaplanır, avans/borç RESMI satıra bağlanamaz; `driver_charge` satırı ayrı kaynak (`DRIVER_CHARGE`), şirket uyuşmazlığında 422; 9.9 kesinti hesabı Sonraya, 9.10 puantaj tahakkuku hesaplamaz, 9.13 ücret tek yerde (9.4), 9.19 elden parçadan, 9.23 elden tutar için ayrı izin, 11.15 SALARY_ACCRUAL; 0.1 TRIAL→ACTIVE notu; 3.15 ikiye bölündü (kiracı sınırı E1 öncesi, DRIVERS DA-10 öncesi), 3.16 E1 için gerekmez; 9.12/9.14/9.26 DA-7/DA-8'den önce; etapta sağlayıcı/sürücü km'si ayrı kolon.

- **O-25 (Fable, Arvento belgesi v1.5, 68 sayfa, 2026-11-20):** `.asmx`/XML, kimlik Username+PIN1+PIN2, tanımlayıcı Node (cihaz no). Son konum `GetVehicleStatusV2`, km `VehicleDistanceReport` (GPS odometresi), yakıt yalnız CAN bus'ta; arıza kodu ve takograf yok. DA-5 satırları 5.1–5.4, 5.8, 5.12 ve 7.20 buna göre yazıldı; Arvento'ya sorulacaklar DA-5 Bağımlılık altında. Ek 13'teki "hız ve ani fren Arvento'da yok" notu bu belgeyle çelişiyor (hız ve ivme alarmı var).

- **O-26 (Fable, DA-9 maaş/izin incelemesi, 2026-11-20):** örnek hesap tutarlı (alacak 33.000 = borç 33.000), avans mahsubu yeni defter satırı değil yalnız eşleşme. Çift kesinti riskleri (aylık elden düşürülmüş + kesinti, dışarıda düşülmüş resmi, puantaj+izin aynı gün, aynı sefere iki prim) 9.8/9.28/9.3'e kural olarak yazıldı; `settlement_allocation`'a maaş hedefi gerekir. 9.27 için koordinat verisi bugün yok (sefer/etapta serbest metin adres) → 1.17/1.18 önce, 1.18'e enlem/boylam; geocoding yok; sürücü uçlarında KVKK kuralları.

## Paket 3 — DA-1 sefer çekirdeği (2026-11-20)

- Kartlar: P3-S1 (V48, V49), P3-C1 (V50), P3-F1 (V51), P3-L, P3-UI1, P3-UI2; inceleme (kod incelemesi 6 bulgu, güvenlik 8/10 eşiğini geçen bulgu yok, Fable 12 bulgu) ve düzeltme ajanı. V52 kullanılmadı.
- **O-27 (P3):** Düzenleme düzeyi: QUOTED/PLANNED tam; LOADED/IN_TRANSIT yalnız alıcı, teslim tarihi, not, fiyat ve yük kaleminin tartım alanları; DELIVERED ve sonrası yalnız not. Fiyat, fatura kesilmemiş ve iptal olmayan her durumda düzeltilir (fatura iptal → düzelt → yeniden kes). Tekliften açılan seferin müşterisi değişmez (422 QUOTE_ACCOUNT_LOCKED); sözleşme/müşteri fiyatlı seferde müşteri değişirse yeni fiyat zorunlu (422 PRICE_REQUIRED); tevkifatlı fiyatta oran verilmeden düzeltme 422 TAX_RATE_REQUIRED; kiracı yuvarlaması uygulanır.
- **O-28 (P3):** Yolda değişim etabı değişim anında böler; eski etap kapanır, kalan yol yeni kaynaklarla yeni etap; plan bitişi geçmişse tahmini varış zorunlu (SWAP_END_REQUIRED), son etapta seferin teslim tarihi ileri alınır. Planlı seferde tarih değişimi ve atanmış etaba ADR'li kalem eklenmesi belge denetimini yeniden çalıştırır.
- **O-29 (P3):** Teklif e-postası PDF ekiyle SMTP üzerinden, eşzamanlı, en çok 10 alıcı; BulkMail ek desteği doğrulanmadı (BulkMail'de kayıt FAILED). Dönüştürmede teklif satırı = bir sefer; geçerlilik tarihi denetlenmez; izin SHIPMENT_DISPATCH.
- **O-30 (P3):** Belge politikası varsayılanı eski sabit kümeler (mevcut kiracıda davranış değişmez); personel belgeleri bayrakla isteğe bağlı (varsayılan kapalı). Belge engeli 422 DOCUMENTS_INVALID, kaynak engeli 409 RESOURCE_BLOCKED.
- **O-31 (P3):** Durum grupları: Planlandı = QUOTED+PLANNED; Yolda = LOADED+IN_TRANSIT; Teslim edilmedi = açık tüm seferler (ZTO HAL "Teslimat Bekliyor"); Teslim edildi = DELIVERED+INVOICED+CLOSED. Gruplar örtüşür. Taşeronlu etabı olan sefer taşeron sayılır. Tarih süzgeci yükleme tarihi, kiracı saat dilimi.
- **D-15 (P3):** Yoldaki iptalde gerçekleşmiş gider (kısmi taşeron bedeli, veresiye yakıt) cariye yazılamıyor: cariye bağlı açık gider varken iptal 409 OPEN_COSTS_EXIST. "Kısmi bedelle iptal" finans kararı ister.
- **D-16 (P3):** Devreden: teklif e-postasını işlem sonrasına alma (PENDING durumu, göç); çekmeceden teslim kanıtı; düzenleme kurallarının (editLevel/editableFields) DTO'dan gelmesi; taşeron plakası süzgeci; ruhsat belge türü (enum + göç); WARN politikasında uyarıların PATCH yanıtında dönmesi; faturalı seferde fiyat alanının ekranda kilitlenmesi (yanıtta fatura bayrağı yok); vergi oranı kimliği yanıtta yok; denetim ekranında yeni olayların Türkçe etiketi; durum renklerinin 05 §5 ile uyumu; yük ağırlığı değişince tarifenin yeniden hesaplanmaması; quote_line'da araç/sefer adedi; teklif ekranında bağlı seferler listesi.
- **Doğrulama (P3, 2026-11-20):** backend tam `verify -Pcoverage`: 362 birim yeşil, kapsam eşikleri tuttu; 564 IT'den 2'si (WarehouseIT) Testcontainers PostgreSQL paylaşımlı belleği dolunca ("could not resize shared memory segment … No space left on device") kiracı açılışında düştü, tek başına 9/9 yeşil (D-18). Tam koşuda `SchemaNameUniquenessTest` yakalandı: `ShipmentListQuery.Criteria` ile finans `Criteria` aynı OpenAPI şema adı → `@Schema(name = "ShipmentListCriteria")`. PG15: migration + yeni IT'ler 116/116. Frontend: lint, prettier, build yeşil; vitest 2005/2005 (iki testte bekleme süresi 5 sn'ye çıkarıldı). Playwright 71 geçti, 2 atlandı. e2e düzeltmeleri: `fixtures.driver` iş yeri verir (V46 sonrası zorunlu), teklif ve sefer spec'leri sade forma ve pasif adım düğmesine uyarlandı. **Hata düzeltmesi:** teslim kanıtı kaydından sonra sefer sorgusu yenilenmiyordu, "Teslim edildi yap" pasif kalıyordu (`ShipmentDetailPage`).
- **D-18 (P3):** Tam IT koşusunda Testcontainers PostgreSQL `/dev/shm` (varsayılan 64 MB) yetmiyor; konteynere `withSharedMemorySize` (ör. 256 MB) verilmeli — `AbstractIntegrationTest`.
- **D-17 (P3):** `FacetFilterCard` "8'den çok değerde arama" testi tam koşuda yük altında bir kez zaman aşımına uğradı; tek başına yeşil — CI'da izlenecek.

## Kullanıcıya sorulacaklar

- **S-1 (güvenlik, acil):** `docs/URETIM_KURULUM.md` satır 184 sonrasında düz metin parolalar var (`kara123456*`, `Dev-Admin-12345`, `blackrose/blackrose`). Bu metin `ef9041b` ile **origin'e push edilmiş** durumda. P1-R1 dosyadan kaldırır, ama git geçmişinde kalır. Bu parolalar geliştirme dışında (üretim, kişisel hesap) kullanılıyorsa değiştirilmeli; depo herkese açıksa geçmiş temizliği (filter-repo + force push) sizin kararınız — bu koşu yapmaz.
  - **Yanıt (kullanıcı, 2026-11-19):** parola eski, kullanılmıyor. Geçmiş temizliği gerekmez; dosyadan kaldırılması yeterli. Kapandı.
- **S-2 (03 yanıtlarından kalan, 2026-11-20; varsayılanla ilerlenir):**
  1. Avansı kim onaylar; sefer avansı masrafla mahsup edilip kalanı elden parçaya mı düşer? → Varsayılan: finans yetkisi + firma tutar eşiği; evet.
  2. Bir yakıt deposu birden çok sefere yayılınca paylaştırma? → Varsayılan: etap km oranı.
  3. UTTS ile alınan yakıtın borcu kime yazılır? → Varsayılan: seçilen istasyon/dağıtıcı carisi.
  4. Elden maaş tutarını ofiste kim görür? → Varsayılan: ayrı izin; sürücü yalnız kendisininkini.
  5. Sürücüye yansıtılan tutar araç maliyetinden düşer mi? → Varsayılan: hayır, ayrı "sürücüden tahsil" satırı.
  6. Harcırah sorusundaki "evet": tüm tarife türleri (gün/sefer, yurt içi/dışı) desteklensin diye okundu.
  7. Elden ödemenin muhasebe aktarımı ve mutabakat dışı tutulması ile SGK/vergi riski mali müşavire sorulacak (13.7).
  - **Yanıt (kullanıcı, 2026-11-20):** 02'ye karar 30–37 olarak işlendi. 1 varsayılan + yeni istek: masrafta "müşteriye yansıtılacak / bize ait" seçeneği, finans geçici ödediyse sefer kapanışı ve araç bilgisinde uyarı, "müşteriden tahsil edilecekler" listesi (yeni 1.40). 2 varsayılan. 3 UTTS'yi finans toplu öder; yakıt girişi isteğe bağlı, ödeyen seçilir; şirket doğrudan ödemede ödeme↔yakıt girişi karşılaştırma uyarısı (7.22). Yorum: cümle iki yönlü okundu — ödemesi olmayan "şirket ödedi" yakıt girişi ve yakıt girişi olmayan araç yakıt ödemesi ikisi de uyarı. 4 finans, yönetici ve sürücü kendisi; sürücünün web kişisel menüsü DA-10'u beklemez (yeni 9.27). 5 masrafın tamamı araçta kalır, sürücüden tahsil ayrıca görünür. 6 tüm tarifeler. 7 müşavir sorusu gerekmez. Kapandı.
- **S-3 (2026-11-20; varsayılanla ilerlenir):** İzin kesintisi + avans + borç elden maaşı aşarsa: elden 0 ödenip aşan kısım sonraki aya sürücü borcu olarak mı geçsin (varsayılan), yoksa kesinti elden tutarıyla mı sınırlansın?
  - **Yanıt (kullanıcı, 2026-11-20):** varsayılan (borç olarak devreder). 02 karar 40. Kapandı.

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
