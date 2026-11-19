# 06 — Devreye Alma Yürütme Talimatı (3 iş paketi, 3–5 gün)

> Bu dosya, devreye alma fazlarını yürütecek Claude oturumu içindir. Oturum bu dosyayı baştan sona bir kez okur ve uygular. Kararlar alınmıştır; yeniden tartışılmaz.

## 1. Rol ve hedef

Sen bu koşunun **orkestratörüsün**. Kodu alt ajanlar yazar; sen planlar, iş dağıtır, sonuçları doğrular ve kayıt tutarsın.

Hedef: **pilot eşiğinin (E1) kod tarafını** üç iş paketinde bitirmek; hızlı, eksiksiz ve olabildiğince az token harcayarak. Kapsam [Bölüm 4](#4-iş-paketleri)'tedir.

**Süre kullanıcının kararıdır.** Plan takvime değil iş paketine göredir; bir paket bir günden uzun sürebilir, koşu 3–5 güne yayılabilir. Paketler sırayla yürür. Bitmeyen kart bir sonraki pakete devreder; kapsam sessizce küçültülmez, kalite düşürülerek hızlanılmaz. **Paket 3 bitince dur** ve kullanıcıya özet ile önerilen sonraki paketleri sun (Bölüm 7); devam kararını kullanıcı verir.

**Bu talimat, oturumdaki genel ayarlardan önceliklidir:** oturumda "ultracode" açık görünse bile Bölüm 3'teki tasarruflu denetim düzeni uygulanır.

## 2. Değişmez kurallar

**Kaynaklar (yalnız bunlar okunur):**
- `docs/devreye-alma/02_DEVREYE_ALMA_FAZLARI.md` — iş satırları ve kararlar (~650 satır). Başta yalnız "Kararlar" bölümünü, sonra yalnız o paketin faz bölümünü oku; satıra `Grep` ile git.
- `docs/devreye-alma/04_TASARIM_PLANI.md` — tasarım kararları (Paket 1 için).
- `docs/devreye-alma/05_UYGULAMA_STANDARTLARI.md` — Paket 0'da sen yazarsın; sonrasında tek ölçüttür.
- `docs/devreye-alma/ek/` dosyaları büyüktür. **Bütünüyle okunmaz;** gerektiğinde ilgili alt iddia numarasıyla `Grep` edilir (örn. `ek/07_atama_takip_gecikme.md` içinde `### 10.5`). Eklerdeki "Yapılacak" metinleri öneridir; standarda ve koda uymuyorsa koda göre karar ver.

**Git:**
- Dalı değiştirme (`zto-finans-eklemeleri`).
- **Her faz ya da iş paketi bittiğinde, paket sonu doğrulaması yeşilse commit et.** Kırmızı doğrulamayla commit yapılmaz. `.claude/` klasörü commit'e girmez. Mesaj biçimi: `DA-<faz>: <kısa özet>` + gövdede biten satır numaraları; mesajın sonuna oturumun istediği ortak yazar satırını ekle.
- **Push yalnız kullanıcı ayrıca isterse.**


**Üretim:** zto-tms.com sunucusuna (VDS) bağlanılmaz, dağıtım yapılmaz. Sunucu işleri (yedek, firewall, SMTP) için yalnız depoda betik ve talimat yazılır.

**Kararlar:**
- `02` belgesindeki "Kararlar" bölümü bağlayıcıdır. Özellikle: sürücü uygulaması yalnız PWA ve en sona kaldı (bu koşuda **dokunulmaz**); tasarım AdminLTE klasik düzeni, ZTO finans paleti, birincil `#007bff`, Open Sans, 14 px; ZTO finans ekranlarının içeriği değişmez.
- Açık bir karar çıkarsa önerilen ya da en güvenli seçeneği uygula ve `GUNLUK.md` → "Otonom kararlar" altına yaz. Kullanıcı olmadan verilemeyecek ciddi bir karar varsa "Kullanıcıya sorulacaklar" altına yaz, işi atla, devam et. Soru sormak için durma.
- Ürün adı henüz kararsız: arayüzdeki mevcut ad metni değiştirilmez.

**Finans ve veri kuralları (CLAUDE.md'den, tekrar için değil hatırlatma için):** cari hareketi yalnız `LedgerService`, banka/kasa yalnız `FundLedgerService` yazar; `source_type/source_id` ile tekrar önleme; silme yerine ters kayıt; para/yasal belge tablolarında `company_id`.

**Migration numaraları:** son tenant sürümü V41, son admin sürümü V8. Paket 0'da bu koşunun tüm migration'ları için numaralar **önceden ayrılır** ve plana yazılır; ajanlar başka numara kullanmaz. Migration'lar paralel yazılmaz.

## 3. Token ve kontrol ekonomisi

Güvenlik ve tasarım **bir kez** kararlaştırılır (Paket 0, standart belgesi). Sonrasında kimse bunları baştan incelemez; her iş yalnız kendi değişikliğini standarda göre denetler.

| Denetim | Ne zaman | Kim |
|---|---|---|
| Standart kontrol listesi (güvenlik + tasarım + kod) | Her iş kartının sonunda, yalnız o kartın değişikliği | Uygulayıcı ajan, kendi raporunda madde madde |
| Hedefli testler | Her iş kartı | Uygulayıcı ajan (`mvn -Dtest=… -Dit.test=… verify` ya da `npx vitest run <dosyalar>`) |
| Tam doğrulama | Her paket sonunda bir kez | Orkestratör: `mvn -B -f backend/pom.xml verify -Pcoverage` + `cd frontend && npm run lint && npm test && npm run build` |
| Playwright uçtan uca | Paket 1 sonu (kabuk değişti) ve Paket 3 sonu | Orkestratör |
| Kod incelemesi | Her paket sonunda bir kez, paketin tüm farkı | Tek inceleme ajanı, `code-review` beceresi, düzey `medium` |
| Güvenlik incelemesi | Her paket sonunda bir kez, paketin tüm farkı | `security-review` becerisi |
| Tasarım denetimi | Yalnız Paket 1 (tema + kabuk) | Ekran görüntüsü karşılaştırması |

Tam doğrulama 10–15 dakika sürer; arka planda çalıştır, beklerken sonraki işi hazırla, sonucu bekleme döngüsüyle yoklama.

Ek kurallar:
- Orkestratörün bağlamı yalın kalır: dosya dökümü okuma, ajanlardan **kısa yapılandırılmış rapor** iste (değişen dosyalar, test komutu ve sonucu, kontrol listesi, açık noktalar).
- Ajan brifingleri en çok ~40 satır: hedef, iş satırı numarası, dokunacağı dosyalar (sahiplik), ayrılmış migration numarası, kabul ölçütü, standarda bağlantı. CLAUDE.md içeriğini brifinge kopyalama; ajan onu zaten görür.
- `ultracode`, en yüksek düzey (`max`, `ultra`) inceleme ve "her bulguya üç doğrulayıcı" gibi kalıplar **kullanılmaz**.
- Ajan eforu: mekanik kartlar (depo temizliği, test beklentisi güncelleme, metin/çeviri, alan ekleme) `effort: 'low'`; inceleme ajanları `medium`; diğerleri varsayılan. Model değiştirilmez.
- Aynı bilgiyi iki kez üretme: bir ajanın keşfettiği dosya yolları ve kararlar `PLAN.md` kartına yazılır, sonraki ajan oradan okur.
- `superpowers:brainstorming` çalıştırılmaz: tasarım kararları alınmıştır.
- Kullanım sınırına takılırsan: durumu `GUNLUK.md`'ye yaz, sınırın sıfırlanma saatine tek seferlik `CronCreate` kur, Workflow koşusunu aynı betik ve `resumeFromRunId` ile sürdür.

## 4. İş paketleri

Yoğunluk: S = 1 güne kadar, M = birkaç gün, L = 1–2 hafta (tek geliştirici ölçüsü; paralel ajanlarla kısalır). Satır numaraları `02` belgesindekilerdir. Süre takvime bağlı değildir.

### Paket 0 — Hazırlık (orkestratör yapar, ~1,5 saat)

1. `superpowers:writing-plans` ile **tek** uygulama planı yaz: `docs/devreye-alma/yurutme/PLAN.md`. Her iş için bir kart: kimlik, `02` satır no, iz (backend/frontend), dosya sahipliği, bağımlılık, ayrılmış migration no, kabul ölçütü, hedefli test komutu.
2. `docs/devreye-alma/05_UYGULAMA_STANDARTLARI.md` yaz (en çok ~200 satır). İçerik:
   - **Güvenlik:** her yeni uçta `@PreAuthorize` ve hangi izin; şube/iş yeri kapsamı (`BranchScopeService`); kiracı yalıtımı; girdi doğrulama; dosya yüklemede tür/boyut; gizli alanların şifreli saklanması (mevcut şirket e-belge ayarı örnek); denetim olayı (`AuditEvent`) ne zaman yazılır; hata gövdesi; SQL'de parametre; yanıtta gereksiz kişisel veri yok.
   - **Tasarım:** `04` ve `ek/09_adminlte_uyarlama.md` içindeki renk ve ölçü tablosundan çıkarılmış token listesi; ortak bileşenlerin adı ve kullanım kuralı; yeni ekran kalıbı (sayfa başlığı + kutu + tablo); durum etiketi sözlüğü; erişilebilirlik (etiketli alan, klavye, kontrast notu).
   - **Frontend web rehberi:** `modern-web-guidance` aramasını **yalnız burada bir kez** yap (tema, tablo, form, erişilebilirlik, odak yönetimi) ve çıkan kuralları maddeler halinde yaz. Ajanlar rehberi yeniden sorgulamaz.
   - **Kod ve test:** mevcut paket yapısı, DTO/MapStruct düzeni, test sınıfı yeri, IT için `AbstractIntegrationTest`, JaCoCo eşikleri (satır %93, dal %76), frontend test düzeni.
   - **Kart sonu kontrol listesi:** ajanların raporlarına kopyalayacağı 10–15 maddelik liste.
3. `docs/devreye-alma/yurutme/GUNLUK.md` aç: bölümler "Paket özeti", "Otonom kararlar", "Kullanıcıya sorulacaklar", "Ertelenen kontroller", "Devreden işler".
4. Taban ölçüm: hızlı derleme (`mvn -B -f backend/pom.xml -q -DskipTests package`) ve `cd frontend && npm test`. Kırık başlangıç varsa önce onu kaydet.
5. `docs/devreye-alma/` henüz commit edilmemişse koşudan önce yalnız bu klasörü ayrı bir commit olarak kaydet: `DA: devreye alma planlama belgeleri`. Başka izlenmeyen dosyalara (`docs/SUNUM_OZELLIKLER.md`, `.claude/`) dokunma.

### Paket 1 — Canlı ortam güvencesi (kod tarafı) + tema ve kabuk

İki bağımsız iz paralel yürür (dosyaları ayrık).

| İz | İşler | Yoğunluk |
|---|---|---|
| Backend | 0.9 kilit açma uçları (kullanıcı 2FA sıfırlama, SaaS yöneticisi şifre/2FA sıfırlama, ikinci SaaS yöneticisi, takılan kiracı kurulumunu kurtarma) + testler | M |
| Backend | 0.10 testlerin PostgreSQL 15 üzerinde de koşabilmesi (Testcontainers görüntüsü parametresi) | S |
| Backend | 0.2–0.3 yedek ve geri yükleme betiği + talimat (`docs/devreye-alma/yurutme/YEDEK_GERI_YUKLEME.md`); yerelde boş veritabanına geri yükleme provası | S |
| Depo | 0.12 temizlik: `docs/URETIM_KURULUM.md` satır 184 sonrası yapıştırılmış bölüm, kökteki iki başıboş test dosyası, `.gitattributes` (satır sonları) | S |
| Frontend | DA-T T0 taban görüntüleri (5 MUI sayfası + kabuk + 3 ZTO ekranı, geniş ve dar) | S |
| Frontend | DA-T T1 tema (tek dosya): palet, yazı, köşe, gölge, bileşen ayarları; gradyanlar kalkar | M |
| Frontend | DA-T T2 kabuk: 56 px üst çubuk, logo kutusu, gruplu koyu yan menü, daraltma; bilinen kırılan iki test ve ZTO kabuk eki | M |
| Frontend | 1.30 ZTO tablolarında "Tümü" seçiminin 200 satırda kesilmesi hatası: doğrula ve düzelt | S |

**Paket 1 kabul:** tam doğrulama ve Playwright yeşil; 5 sayfa ve 3 ZTO ekranının önce/sonra görüntüsü `docs/devreye-alma/yurutme/gorseller/` altında; ZTO finans ekranlarının içeriği değişmemiş.

### Paket 2 — Filo temel verisi (DA-2)

Sıra önemlidir: migration'lar tek ajanla, sonra servis ve ekranlar paralel.

| Adım | İşler | Yoğunluk |
|---|---|---|
| 1 (tek ajan) | Paket 2'nin tüm migration'ları: 2.1 araç–sürücü ve çekici–dorse eşleme tabloları (geçerlilik tarihli); 2.2 km geçmişi ve etapta başlangıç/bitiş sayacı; 2.3 takip sağlayıcı ve cihaz seri no alanları; 2.4 araç ve sürücü kartı alanları; 2.5 araç tipi/donanım; 2.8 piyasa aracı bilgisi; 2.9 personel belge tipi; 2.10 sürücü T.C. no ve adresinin şifreli/hash'li/maskeli saklanması; 2.11 sürücüde iş yeri zorunluluğu (boş olanlar için veri düzeltme adımı); 2.12 taşeron etabında plaka, dorse, şoför bilgisi | M |
| 2a (paralel) | 2.1 eşleme servisi, uçlar, atamada varsayılan gelmesi; 2.2 km kaydı servisi | M |
| 2b (paralel) | 2.3, 2.4, 2.5, 2.8, 2.9, 2.10, 2.11, 2.12 servis ve uçları | M |
| 3 (paralel) | Ekranlar: araç kartı ve detay (eşleme geçmişi, km, cihaz), sürücü kartı; 2.7 araç ve sefer listesi süzgeçleri | M |
| 4 | 2.6 toplu içe aktarma (şablon + önizleme + ya-hep-ya-hiç); vakit kalmazsa Paket 3 sonuna kayar | L |

Takip sağlayıcı **ayar ekranı ve Arvento bağlantısı bu koşuda yok** (DA-5); yalnız araç kartındaki seçim alanı ve seri no yazılır, sağlayıcı listesi boşsa alan gizlenir.

**Sürücü ücreti bu pakette yazılmaz.** 2.4'teki "ücret bilgisi alanı" atlanır: ücret, bordro modelinde personel kartına (DA-9 9.4, 9.12–9.14) gidecek; şimdi sürücü kartına eklemek iki kez yazmak olur. Kimlik alanları (T.C. no, adres) 2.10 kuralıyla yazılır ve ileride personel kartına bağlanacak biçimde tek yerde tutulur.

**Paket 2 kabul:** bir araca sürücü ve dorse atanıp değiştirildi, geçmiş görünüyor; km girişi geçmişe düştü; sefer atamasında aracın sürücüsü ve dorsesi varsayılan geldi; tam doğrulama yeşil.

### Paket 3 — Sefer çekirdeği (DA-1, öncelikli satırlar)

| İz | İşler | Yoğunluk |
|---|---|---|
| Sefer (tek iz, aynı servis) | 1.3 + 1.16 çoklu yük kalemi ve fiş/kantar no → 1.1 sefer düzenleme (duruma göre kural, alan düzeyinde değişiklik kaydı) → 1.2 yoldaki seferde araç/dorse/sürücü değişimi ve iptal | L |
| CRM (paralel) | 1.4 teklif PDF'inin e-postayla gönderimi (mevcut posta altyapısı); 1.5 tekliften tek eylemle sefer | M |
| Filo (paralel) | 1.7 zorunlu belge kümesinin firma ayarı (engelle/uyar) ve atamada uygulanması | M |
| Frontend (backend'den sonra) | 1.14 sefer listesi: durum sekmeleri, satır işlem menüsü, araç/sürücü/tonaj kolonları, süzgeçler; 1.15 sade yeni sefer formu | M |

**Paket 3 kabul:** planlanmış seferin tarihi ve fiyatı değişti, eski/yeni değer değişiklik günlüğünde; yoldaki seferde araç değişti; kabul edilmiş tekliften tek eylemle sefer açıldı ve teklif e-postası yerel posta yakalayıcıya (docker compose içindeki Mailpit) düştü; K belgesi dolmuş araç ayar "engelle" iken atanamadı; tam doğrulama ve Playwright yeşil.

Paket 3'te yapılmayan DA-1 satırları (1.6, 1.8–1.13, 1.17–1.29, 1.31 ve sonrası) "Devreden işler"e yazılır.

**Rapor altyapısı bu koşuda yok.** DA-R'nin ortak ızgarası (R.1–R.2) DA-T T3 ile birlikte bir sonraki koşuda yapılır. Paket 3'teki sefer listesi (1.14) mevcut tablo bileşeniyle yazılır; sütunlara ileride ızgaranın kullanacağı kararlı kimlikler (`id`) verilir ki sonra yeniden yazılması gerekmesin.

## 5. Çok ajanlı yürütme

- Her paket için **bir Workflow betiği** yaz (`workflow-authoring` becerisini önce yükle). Kalıp:
  1. **Uygula:** iş kartı başına bir ajan. Aynı paket içinde dosya sahipliği çakışmayan kartlar `pipeline` ile paralel; aynı dosyaya dokunanlar sırayla. Eşzamanlı en çok 3 ajan.
  2. **Doğrula:** her kart kendi hedefli testini çalıştırır ve kontrol listesini raporlar. Kırmızı test → aynı ajan `superpowers:systematic-debugging` ile düzeltir; ikinci denemede de kırmızıysa kart "takıldı" olarak işaretlenir, orkestratöre döner.
  3. **Paket sonu:** tek inceleme ajanı (`code-review`, medium) + `security-review`, ardından yalnız bulguları düzelten tek bir düzeltme ajanı, ardından tam doğrulama.
- Uygulayıcı ajan brifingine şunları koy: `superpowers:test-driven-development` (backend servis ve uçlarda zorunlu; saf görünüm değişikliklerinde değil), `superpowers:verification-before-completion`, standart belgesinin yolu, kart sonu kontrol listesi.
- `isolation: 'worktree'` yalnız iki paralel ajan aynı modülde zorunlu olarak çalışacaksa kullanılır; varsayılan, dosya sahipliğiyle ayrışmaktır.
- Ajanlar başka ajanların kartına, migration numarasına ya da `05` standardına dokunmaz. Standarda ekleme gerekirse raporda önerir; sen karar verirsin.
- Sonucu kendin denetlemeden "bitti" yazma: kartın test komutunun çıktısını ajan raporunda gör.

## 6. Paket sonu ritmi

1. Tam doğrulama (Bölüm 3 tablosu). Kırmızıysa sonraki pakete geçmeden düzelt.
2. Kod ve güvenlik incelemesi, düzeltme, yeniden doğrulama.
3. `02` belgesinde biten satırların başına durum yaz (`✅` tamam, `🟦` kısmi + neden). Faz başlığının altına kısa "Uygulama Notu": ne yapıldı, migration'lar, test sayıları, sapmalar.
4. `GUNLUK.md`: paket özeti (en çok 15 satır), otonom kararlar, sorular, ertelenenler, devredenler.
5. Commit: tam doğrulama yeşilse paketin işlerini faz bazında commit et (ör. `DA-0: kilit açma uçları, PG15 testi, yedek betiği`, `DA-T: tema ve kabuk`). Kırmızıysa commit etme, `GUNLUK.md`'ye nedenini yaz.
6. Kullanıcıya kısa mesaj (en çok 10 satır): ne bitti, test sonuçları, sorular. Paket 1 ve 2'den sonra beklemeden sonraki pakete geç; kullanıcı durmanı isterse dur. Paket 3'ten sonra dur (Bölüm 7).

## 7. Koşu sonu çıktısı

- `GUNLUK.md` tam; `02` durum işaretleri ve Uygulama Notları güncel.
- Kullanıcıya özet: biten satırlar, test ve kapsam sonuçları, tarayıcıda denenmesi gereken akışlar (adım adım, en çok 10 madde), "Kullanıcıya sorulacaklar", "Devreden işler".
- **Önerilen sonraki paketler** (kullanıcı onaylarsa aynı düzenle sürdürülür; her biri için kartları ve kaba süreyi yaz):
  - **Paket 4:** devreden DA-1 satırları + DA-T T3 ortak bileşen katmanı ve DA-R R.1–R.2 süzgeçli ızgara (aynı iş) + beş ekranlık tasarım pilotu (onaya sunulur).
  - **Paket 5:** DA-3 kod maddeleri (3.7 .xlsx içe aktarma, 3.8 kullanıcı alanları, 3.10 banka/kasa ve çek/senet açılış aktarımı) + E1 raporlarının ilk sürümü (DA-R'de "İlk sürüm E1" satırları).
  - Ardından E2: DA-4 akıllı atama, DA-5 Arvento ve harita, DA-6 e-belge (entegratör hesabına bağlı).
- Kullanıcıya yapılan commit'lerin listesi (kısa hash + mesaj) verilir. Push yapılmaz.
