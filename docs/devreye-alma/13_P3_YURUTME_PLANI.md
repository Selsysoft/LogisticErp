# 13 — P3 Yürütme Planı (ilk tur: Paket 14–18)

Kaynak: Fable danışmanlığı, 2026-12-01; kullanıcı kararları `yurutme/GUNLUK.md` "P3 planı" bölümünde.
P3 sırası: canlı ortam güvencesi → performans (hafif) → finans/muhasebe/personel → araç takip → PWA → Uyumsoft e-belge, Fabrika–TMS–Hal, SaaS.
Göç: son tenant V90, admin V14. Aşağıdaki V numaraları beklenen sıradır; gerçek numara yazıldığı anda sıradaki boş numara alınır.
Kapı: her paket sonunda orta kapı (ilgili IT'ler + ön yüz lint/test/build) ve commit; paralel ağır doğrulama yok; tam `verify` Paket 18 sonunda.

## Paket 14 — Canlı ortam kodu ve Fabrika güvenliği

- **K1 — 0.21 / 0.20 / 0.13 kod kısmı (sonnet, göç yok)**
  - 0.21 formül enjeksiyonu: sunucuda `TableExporter.safe` var. Kalan yerler:
    - istemci ExcelJS çıktısı (`frontend/src/zto/export/excel.ts`)
    - `FleetImportService` hata çalışma kitabı
    - `TenantDataExporter` CSV'si
  - 0.20 hız sınırı: `FixedWindowLimiter`, `AuthRateLimitFilter` ve `RateLimitProperties` üzerine kullanıcı anahtarlı "rapor/dışa aktarım" grubu. Aşımda 429 ve `Retry-After` döner.
  - 0.13 / 0.18: `ops/iis/web.config` ile `frontend/nginx/security-headers.conf` başlık kümelerinin eşitlik testi.
  - Kabul: `= + - @` ile başlayan hücreler için testler; 429 için IT; başlık eşitlik testi.
- **K2 — 12.16 ZTO Fabrika (opus)**
  - Uyumsoft şifreleme anahtarı:
    - Gömülü varsayılan kaldırılır; anahtar yapılandırmadan / ortam değişkeninden (`Uyumsoft__CryptoKey`) okunur.
    - `CryptoKeyPrevious` ile çözülüp yeni anahtarla yeniden şifrelenir.
  - Google Maps anahtarı: yaklaşık 43 dosyada gömülü; yapılandırmadan okuyan tek bir kısmi görünüme taşınır.
  - Commit ve push yapılmaz; Fabrika deposunda kullanıcı onayıyla.
  - Sunucuda yapılacaklar:
    - Ortam değişkenleri tanımlanır.
    - Maps anahtarı Google'da yenilenir ve alan adı + API ile kısıtlanır; anahtar git geçmişinde olduğu için yenileme şart.
  - `messenger_keys.txt` git'te izleniyor; kullanıcıya bildirilecek.

## Paket 15 — Uyarı merkezi ve dorse

- **K3 — Filo veri tamamlama (opus, V91)**
  - `vehicle` tablosuna yeni alanlar:
    - `registered_company_id`, `authority_company_id` (L2), ikisi de şirkete FK.
    - Soğutucu ünite: marka, model, yıl, seri.
  - `fleet_settings`: `required_trailer_documents` (dorsenin zorunlu belge kümesi ayrı).
  - CMR sigortası: `DocumentType.CMR_INSURANCE` ve `PolicyType.CMR_INSURANCE`; `vehicle_policy_type_ck` genişler.
  - İçe aktarma: yeni sütunlar, şirket adı eşleme, müşteri Excel başlıkları.
  - Kabul (IT):
    - Egzoz zorunluyken dorse eksik sayılmaz.
    - CMR poliçesi belgeyi yeniler.
    - Müşterinin Excel başlıklarıyla içe aktarma geçer.
- **K4 — Uyarı arka ucu (opus, göç yok)**
  - Yeni `alert` paketi: `AlertProvider`, `AlertService`, `AlertController`.
  - Uçlar:
    - `GET /api/v1/alerts` + facet ucu.
    - `GET /api/v1/alerts/summary`: yalnız gecikmiş + kritik sayar.
  - Sağlayıcılar: uyum belgesi (süre ve eksik zorunlu), personel belgesi, bakım (tarih/km), poliçe, süreli zimmet.
  - Seviyeler: MISSING, OVERDUE, CRITICAL, UPCOMING.
  - Durum türetilmiş; tablo ve okundu bilgisi yok.
  - `FleetDigestSection` ve `/fleet/reminders` aynı servisi okur.
  - Araç ve sürücü listelerinde `sort=issue`:
    - Sıralama en kötü seviye → en erken tarih → plaka; sayfa sonra dilimlenir.
    - Satır yanıtına `worstLevel` ve `alertCount` eklenir.
  - Kabul (IT):
    - 3. sayfadaki sorunlu kayıt `sort=issue` ile 1. sayfanın başına gelir.
    - İş yeri kapsamı korunur.
    - Sorgu sayısı sabit kalır.
- **K5 — Uyarı ön yüzü (sonnet)**
  - Üst çubukta sayaçlı zil.
  - "Yaklaşanlar" çekmecesi ve sayfası: varlık bazlı gruplu, `FacetFilterBar` ile.
  - Araç ve sürücü listelerinde tek rozet ve "Sorunluları öne getir" düğmesi; seçim adreste saklanır.
  - Renkler sarı/kırmızı.

## Paket 16 — Teslim ve cari denetimi

- **K6 — 1.33 eksik/hasarlı teslim, web (sonnet, V92)**
  - `proof_of_delivery` yeni sütunlar: teslim edilen miktar, eksik miktar, teslim ağırlığı, hasar notu.
  - Belge türü olarak `DAMAGE_PHOTO`.
  - `PodSection`; sefer listesinde "Eksik/Hasarlı" rozeti ve süzgeci.
  - Sürücü ucu değişmez; PWA ayrı yapılacak.
- **K7 — 11.7 + 11.33 risk limiti (opus, V93 gerekebilir)**
  - Şirketler toplamı bakiye ile denetim.
  - Sefer açılışında ve fatura kesiminde uyarı + yönetici onayı; işlem engellenmez.
- **K8 — 11.11 mutabakat formu (sonnet, V94)**
  - Şirket bazlı bakiye PDF'i ve e-posta.
  - "Mutabık / değil" işareti; elden parça hariç.

## Paket 17 — Personel ve nakit akışı

- **K9 — 9.10 puantaj, 9.9 sürekli kesinti bilgisi, 9.19 taksitli avans (opus, V95)**
  - 9.11 izin hakkı/bakiyesi yapılmaz (kullanıcı cevabı).
- **K10 — 11.4 nakit akışı eksik kalemleri (ZTO ekranı) ve 9.6 öz filo kârlılığı (opus, V96)**
  - 9.6 kapsamı: sürücü ücreti, bakım payı, amortisman; varsayılan alış bedeli ÷ 5 yıl.

- **Değişiklik (2026-12-02):** 9.6 (öz filo kârlılığına sürücü ücreti, bakım payı, amortisman) K10'dan K12'ye taşındı. Sabit gider tanımı (yıl/ay/tur) ile aynı yapı; çift yapı olmasın diye. K10 = 11.4 nakit akışı eksikleri + kredi/ödeme planlama kapalı bayrakları (K11'den öne alındı).
- **K12 — Sefer Hesabı tur kartı (opus; yeni göç)**
  - Kaynak: müşterinin elle tuttuğu tablo. Tasarım `14_SEFER_HESABI_KARSILASTIRMA.md` §5.8'de.
  - Tur kaydı: gidiş ve dönüş yükleri, şoför hak edişi ve kesintileri, mazot kartı, depo farkı, yakıt mutabakatı, sabit gider tanımları, USD görünüm, Excel/PDF.
  - Bu karttan önce Paket 16b gelir: kârlılık düzeltmeleri, AdBlue, km oranlı yakıt.
- **K9'a eklenenler:**
  - haciz/icra kesintisi (şirketin şoför adına ödediği tutar şoför carisine borç);
  - hesabına atılan asgari ücretin tur hak edişinden düşülmesi.

## Paket 18 — Dış bağımlı işlerin iskeleti

- **K11 (sonnet, V97)**
  - 11.21: TCMB satış kuru; değerlemede kullanımı ayarla kapalı.
  - 13.4: nötr ödeme talimat listesi.
  - 13.1 / 13.10: hareket türü → hesap kodu eşleme ve nötr yevmiye Excel'i.
  - R.86: zamanlanmış rapor e-postası.

## Bu turun dışında

- **Dış bağımlılık bekleyenler:**
  - bankaya özel talimat biçimi
  - müşavir programı ve hesap planı
  - satış kurunun değerlemede kullanımı (13.7)
- **Karar bekleyenler:** kredi, leasing, mevduat (11.6, 11.9, 11.16–11.18).
- **Yapılmayanlar:**
  - R.83 (X)
  - 13.6 U-ETDS (ertelendi)
  - R.84 (performans paketine ait)
  - R.85 (sona)
- **Sunucu erişimi gerektirenler:**
  - 0.2–0.8
  - 0.13 dış ölçüm
  - 0.18'in IIS'e uygulanması
  - Fabrika sunucusunda ortam değişkenleri
  - Maps anahtarının yenilenmesi

## Kullanıcıya sorulanlar (2026-12-01)

1. "Seyir" sütunu nedir? (Seyir Mobil takip cihazı mı?)
2. Soğutucu ünite dorseler arasında yer değiştiriyor mu?
3. Dorsede zorunlu belgeler hangileri? (Öneri: muayene, kasko, CMR.) Trafik sigortası dorsede ayrı mı? Kritik eşik kaç gün? (Öneri: 7.)
4. Kredi, leasing ve vadeli mevduat kullanılacak mı?
5. Maps anahtarını Google'da kim yenileyecek; Fabrika deposunda commit'i kim yapacak?

**Yanıtlar (kullanıcı, 2026-12-01):**
1. Seyir bilgi sütunudur; serbest metin alanı olarak eklenir.
2. Soğutucu ünite dorseler arasında yer değiştirmez; dorse kartında marka, model, yıl ve seri alanları yeterli.
3. Öneri kabul edildi: dorsede zorunlu belgeler muayene, kasko ve CMR; kritik eşik 7 gün.
4. Kredi, leasing ve mevduat şimdilik kullanılmıyor. İleride teslimat sonrası ZTO Fabrika'daki gibi ödeme planlama ve kredi seçenekleri açılacak.
   - Şimdi yalnız kiracı ayarına bayrak konur: `credit_features_enabled` ve `payment_planning_enabled`, ikisi de varsayılan olarak kapalı.
   - Menü ve uçlar bu bayraklara bağlanır; bayrak K11 kartında konur.
5. Maps ve Uyumsoft anahtarlarını kullanıcı yenileyecek. Fabrika sürümü yayına alınırken kullanıcıya hatırlatılacak.

## Plan değişikliği (kullanıcı, 2026-12-02)

- Paket 18'den sonraki P3 işleri **P4'e** ertelendi:
  - canlı ortam güvencesinin sunucu kısmı;
  - performans;
  - Uyumsoft e-belge;
  - Fabrika–TMS–Hal entegrasyonu;
  - ticari SaaS.
- **İstisna, araç takip ilk planlamaya alındı.** Paket 18'den hemen sonra gelir. Kapsam:
  - takip sağlayıcısı ekleme ekranı;
  - Arvento bağlantısı;
  - harita;
  - tahmini varış ve gecikme uyarısı;
  - Seyir/takip tüketiminin tur kartına otomatik gelmesi.
- **Sürücü uygulaması (PWA) P4'te.** Önce tüm denemeler ve testler bitmiş olmalı.
- **K12b (tur kartı uyarlaması):**
  - yakıt açığı elle girilir: litre, birim fiyat ve para birimi; takip tüketimi ve hesaplanan açık yanında öneri olarak durur;
  - T1 etiketi "Sınır geçiş ücreti";
  - tur listesinde net kâr sütunu;
  - ana menüde "Sefer Hesabı" kısayolu;
  - km oranlı yakıt paylaştırma ayar ekranı.
