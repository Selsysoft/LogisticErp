# 07 — Kalan İşler: Öneri ve Soru Listesi

**Tarih:** 2026-11-21 · **Hazırlayan:** ürün danışmanı (Fable) · **Dolduracak:** ürün sahibi
**Dayanak:** [02_DEVREYE_ALMA_FAZLARI.md](02_DEVREYE_ALMA_FAZLARI.md) (satır işaretleri, karar 1–43), [03](03_MUSTERI_TALEPLERI.md), [04](04_TASARIM_PLANI.md), [yurutme/GUNLUK.md](yurutme/GUNLUK.md), [yurutme/PLAN.md](yurutme/PLAN.md) (Paket 1–4b), `ek/` açık soruları.
**Kod durumu:** Paket 1–4 commit edildi (son `b6fba7d`). Paket 4b şu an uygulanıyor; son göç tenant V55, admin V11.

## 1. Nasıl doldurulur

Bu belge, 02'deki plandan **bitmemiş** her işi tek tek sayar. Her birimde iki satır boş bırakıldı:

- `**Cevap:**` — sorulara yanıtınız ya da "önerin uygun" / "şöyle olsun: …".
- `**Öncelik:**` — aşağıdaki ölçekten biri.

| Kod | Anlamı |
|---|---|
| **P1** | Pilot başlamadan şart |
| **P2** | Pilot sürerken yapılır |
| **P3** | Sonra (pilot bittikten sonra, tam kullanıma geçerken) |
| **X** | Yapılmasın |

Kurallar:

- Her birimin "Önerim" satırı benim önerdiğim önceliği parantez içinde taşır: **(P1)**, **(P2)**, **(P3)**, **(X)**. Katılıyorsanız Öncelik satırını boş bırakabilirsiniz; boş kalan yerde önerim geçerli sayılır.
- Soruların her birinde "Varsayılan" var. Cevap boş kalırsa varsayılanla ilerlenir.
- Daha önce verdiğiniz kararlar (02 karar 1–43, GUNLUK'taki 2026-11-20/21 yanıtları) yeniden sorulmadı; önerilerin dayanağı olarak anıldı.
- **"Paket 4b'de yapılıyor"** yazan kısımlar şu an kodlanıyor; onlar için soru yok. Birimde yalnız 4b'den sonra kalacak kısım anlatılır.
- Biten satırlar yazılmadı; her fazın başında tek satırda listelendi.
- Rapor kataloğu (DA-R, 77 rapor) tek tek birim yerine grup tabloları olarak verildi; her raporun yanında boş Öncelik hücresi var.

### Önerdiğim genel sıra

1. **Paket 4b'yi bitir** (sürüyor): iptal bedeli, avans/izin talebi, sürücü "Hesabım", masraf girişi ve paylaştırma, menü ve liste düzeni.
2. **Pilot kapısı (P1):** sunucu işleri (DA-0: plan, yedek ve geri yükleme provası, sırlar, e-posta, alarm, güncelleme prosedürü), veri aktarımı ve eğitim (DA-3), sefer çekirdeğinin birkaç küçük eksiği (1.6 tahmini kârlılık, 1.10 faturasız kapanış, 1.21 elle kur, 1.25 mali veri izni). Gerekçe: pilotta veri kaybı ya da yanlış kâr rakamı güveni bir kez kırar; bunların çoğu kod değil, yapılandırma ve prova.
3. **Bekleme süresi olan başvurular bugün başlasın:** Arvento web servis erişimi (DA-5), e-belge entegratörü test hesabı (DA-6), harita sağlayıcı hesabı. Kod başlamasa da takvim bunlara bağlı.
4. **Pilot sürerken (P2), şu sırayla:**
   a. **Sürücü finansının çekirdeği** (DA-9: personel kartı, maaş tanımı, aylık ödeme, avans mahsubu, harcırah). Gerekçe: 4b'de "basit ödeme" geçici yol olarak açılıyor; asıl yapı geciktikçe düzeltilecek kayıt birikir.
   b. **Araç takip, harita, gecikme uyarısı** (DA-5) ve **akıllı atama** (DA-4). Gerekçe: sunumda söz verilenler (03 "bugün doğru olmayan cümleler").
   c. **Araç ve şoför dökümü, yakıt ödeme şekilleri** (DA-7 çekirdeği) ile **toplu fatura** (1.11).
   d. **Yasal e-belge** (DA-6) — entegratör hesabı geldiği an.
   e. **Ödeme onayı** (11.1–11.3) — sunum sözü.
5. **Sonra (P3):** zimmet (DA-8), finans tamamlayıcıları (DA-11 kalanı), ZTO Fabrika–Hal entegrasyonu (DA-12), muhasebe ve banka aktarımı (DA-13), raporların kalanı (DA-R), tasarım yayılımı (DA-T T4), sürücü PWA'sı (DA-10, karar 8 gereği en son), ticari SaaS (DA-14).

Bu sıra 02'deki eşik sırasından (E1 → E6) tek yerde ayrılır: DA-9'un çekirdeği DA-5/DA-4'ün önüne alındı. Karar sizin; bkz. bölüm 5, G-12.

## 2. Özet tablo

| Faz | Konu | Kalan birim | Önerilen öncelik | Bağımlılık | Öncelik (kullanıcı) |
|---|---|---|---|---|---|
| DA-0 | Canlı ortam güvencesi | 21 | P1: 0.1–0.8, 0.10, 0.11; kalanı P2–P3 | sunucu erişimi, barındırma firması | |
| DA-1 | Sefer çekirdeği | 29 | P1: 1.6, 1.10, 1.21, 1.25, 1.38; çoğu P2; P3: 1.28, 1.29, 1.39 | Paket 4b | |
| DA-2 | Filo temel verisi | 5 | P1: 2.6; kalanı P2 | DA-9 (2.11), DA-12 (2.10) | |
| DA-3 | Veri aktarımı, eğitim, pilot | 15 | P1 (3.8, 3.15, 3.16 hariç) | DA-0, müşteri verisi | |
| DA-4 | Akıllı atama ve puan | 8 | P2 | DA-2 (bitti); 4.3 için DA-5 | |
| DA-5 | Araç takip, harita, uyarı | 12 | P2 | Arvento erişim bilgileri, harita hesabı, 0.15 | |
| DA-6 | Yasal e-belge | 22 | P2 (hesap gelince) | entegratör test hesabı, mali müşavir | |
| DA-7 | Araç ve şoför izlenebilirliği | 23 | P2 çekirdek; kalanı P3 | DA-9 başı (9.12, 9.14) | |
| DA-8 | Zimmet | 8 | P3 | DA-9 başı (8.6 için) | |
| DA-9 | Sürücü finansı | 20 | P2 çekirdek; kalanı P3 | Paket 4b; 0.17 | |
| DA-10 | Sürücü uygulaması (PWA) | 19 | P3 | web sürümü (karar 8); 3.15 ikinci yarı | |
| DA-11 | Ödeme onayı ve finans tamamlayıcıları | 34 | P2: 11.1, 11.3, 11.5; kalanı P3 | DA-9 (11.4, 11.15) | |
| DA-12 | Fabrika – TMS – Hal entegrasyonu | 16 | P3 (12.16 hemen) | DA-1, DA-5; Fabrika ve Hal depoları | |
| DA-13 | Muhasebe ve banka aktarımı | 13 | P3 (13.2, 13.13 P2) | DA-6; müşavir, banka dosyaları | |
| DA-14 | Ticari SaaS hazırlığı | 16 | P3 | ikinci müşteri | |
| DA-R | Raporlar | 23 (11 iş + 12 rapor grubu = 77 rapor) | P1: R.5, R.68; kalanı P2–P3 | DA-T T3; veri fazları | |
| DA-T | Tasarım yenileme | 2 | T3 P2, T4 P3 | Paket 4b (ortak bileşenler) | |
| | **Toplam** | **286** | | | |

---

## 3. Fazlar

## DA-0 — Canlı ortam güvencesi

**Amaç:** canlı sunucuyu veri kaybına, kilitlenmeye ve fark edilmeyen arızaya karşı güvenceye almak. Çoğu iş sunucuda yapılır; kod azdır.
**Durum:** 23 satırdan 2'si bitti, 3'ü kısmi, 18'i yapılmadı. **Biten satırlar:** 0.9, 0.12.

### 0.1 — Müşteri planı ve sınırlar (durum: yapılmadı)
- **Ne:** müşteri kiracısına 75 araç + dorseleri ve tüm kullanıcıları kaldıran sınırların atanması; durumun TRIAL'dan ACTIVE'e alınması.
- **Önerim:** (P1) Kod gerekmez. Paket 4'te gelen "kiracıya özel sınır" ile konsoldan: 200 araç kaydı (çekici + dorse), 120 kullanıcı, 3 şirket, ayda 400 sefer; durum ACTIVE.
- **Sorular:** Soru yok — önerimle ilerlenir (kiracı seçimi bölüm 5, G-2'de).
- **Cevap: önerin ile devam et. **
- **Öncelik:**

### 0.2 — Günlük yedek ve sunucu dışı kopya (durum: kısmi — betikler ve yerel prova var; sunucuda kurulum ve dış kopya hedefi yok)
- **Ne:** veritabanı ve yüklenen dosyaların her gün yedeklenip sunucu dışına kopyalanması.
- **Önerim:** (P1) `ops/backup` betikleri sunucuda Görev Zamanlayıcı'ya kurulur; yedek şifrelenir, başarısızlıkta uyarı gider (`check-backup.ps1`).
- **Sorular:**
  1. Sunucu dışı kopya nereye gitsin? Varsayılan: Türkiye'deki ikinci bir sunucuya ya da depolama hesabına, şifreli, 30 gün saklama.
- **Cevap: iis te çalıştığı ve postgresql yüklü sunucuda C:\backup\backup_upload.bat dosyası yedek alıp zamanlanmış görevler ile günde 2 defa google drive a gönderiyor. **
- **Öncelik:p3**

### 0.3 — Geri yükleme provası (durum: kısmi — yerelde yapıldı; sunucu yedeğiyle yapılmadı)
- **Ne:** gerçek sunucu yedeğinden boş veritabanına geri dönüp uygulamayı açmak.
- **Önerim:** (P1) İlk sunucu yedeği alınır alınmaz bir kez yapılır; süre ölçülüp `yurutme/YEDEK_GERI_YUKLEME.md`'ye yazılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 0.4 — Sırların ayrı yedeği (durum: yapılmadı)
- **Ne:** şifreleme anahtarı (`TOTP_ENCRYPTION_KEY`), veritabanı ve posta şifrelerinin sunucudan ayrı saklanması. Anahtar kaybolursa şifreli alanlar (T.C. no, 2FA) geri gelmez.
- **Önerim:** (P1) İki ayrı yerde kopya; yedek dosyalarıyla aynı yerde durmaz.
- **Sorular:**
  1. İkinci kopya kimde dursun? Varsayılan: ürün sahibinin parola kasası + kapalı zarfta çevrimdışı kopya.
- **Cevap:**
- **Öncelik:p3**

### 0.5 — Giden e-posta (durum: yapılmadı)
- **Ne:** sunucunun giden posta engelinin çözülmesi; davet ve şifre sıfırlama postasının dış adrese ulaştığının denenmesi.
- **Önerim:** (P1) Paket 4'teki "yönetici şifre tanımlar" yolu sayesinde giriş postasız da olur; ama teklif e-postası (1.4), yola çıkış/teslim bildirimi ve günlük özet postaya bağlı. Pilot bunlarsız başlamamalı.
- **Sorular:**
  1. Barındırma firması engeli kaldırmazsa ücretli bir e-posta gönderim servisi kullanılsın mı? Varsayılan: evet, bir hafta içinde çözülmezse.
- **Cevap: bu sorunu devreye alma sonrası çözeceğim.**
- **Öncelik:p3**

### 0.6 — Ters vekil başlıkları (durum: yapılmadı)
- **Ne:** IIS'in gerçek kullanıcı IP'sini uygulamaya iletmesi; yoksa hız sınırı ve denetim kaydı herkesi tek adres görür.
- **Önerim:** (P1) IIS/ARR ayarı + `FORWARD_HEADERS_STRATEGY`; denetim kaydında gerçek IP'nin göründüğü doğrulanır. Yarım saatlik iş.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 0.7 — İzleme ve alarm (durum: yapılmadı)
- **Ne:** site erişilemezse, disk dolarsa ya da yedek alınamazsa haber gelmesi.
- **Önerim:** (P1, basit kurulum) Dışarıdan 5 dakikada bir erişim denetimi; disk ve yedek için sunucuda zamanlanmış denetim; uyarı e-postayla.
- **Sorular:**
  1. Alarm kime gitsin?  sen83mehmet@gmail.com
- **Cevap:**
- **Öncelik:p3**

### 0.8 — Güncelleme prosedürü (durum: yapılmadı)
- **Ne:** yeni sürüm yüklemenin yazılı adımları: yedek → göç → başarısız kiracı denetimi → kısa deneme → geri dönüş yolu.
- **Önerim:** (P1) Tek sayfalık kontrol listesi. Geri dönüşü olmayan göçler var (ör. V51); her güncellemeden önce yedek şart.
- **Sorular:**
  1. Güncellemeler hangi saatte yapılsın? Varsayılan: hafta içi 21:00 sonrası, müşteriye aynı gün haber verilerek.
- **Cevap:**
- **Öncelik:p3**

### 0.10 — Testlerin PostgreSQL 15'te koşulması (durum: kısmi — göç ve seçili testler yeşil; tam takım koşulmadı)
- **Ne:** üretim PostgreSQL 15, geliştirme 16; tüm testlerin 15'te bir kez geçmesi.
- **Önerim:** (P1) CI iş akışı push gerektiriyor; push yapılmadığı için tam takım yerelde PG15 kapsayıcısıyla bir kez koşulur (bkz. G-7).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 0.11 — Dosya taraması kararı (durum: yapılmadı)
- **Ne:** yüklenen dosyaların (teslim fotoğrafı, belge, Excel) virüs taramasından geçip geçmeyeceği.
- **Önerim:** (P1) Sunucuya ClamAV kurulur. Kurulmazsa ve tarama kipi açık kalırsa sürücünün imzalı teslimi kaydedilemez; bu yüzden karar pilot öncesi netleşmeli.
- **Sorular:**
  1. ClamAV sunucuya kurulsun mu? evet; ne kurulacağını yaz. ztofabrika uygulamada aynı sunucuya görsel döküman yüklüyor. bu yüzden daha sonra detaylı konuşmalıyız.
- **Cevap:**
- **Öncelik:p3**

### 0.13 — HTTPS ve güvenlik başlıkları denetimi (durum: yapılmadı)
- **Ne:** sertifika, yönlendirme ve güvenlik başlıklarının dışarıdan bir kez denetlenmesi.
- **Önerim:** (P2) Başlıklar canlıda var; yalnız ölçüm ve eksiklerin 0.18'e yazılması.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 0.14 — Metrik toplama ve alarm (durum: yapılmadı)
- **Ne:** bellek, veritabanı bağlantı havuzu ve hata oranı için ölçüm ve alarm.
- **Önerim:** (P3) 0.7 pilot için yeter; bu, tüm filo sisteme girince (E2) eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 0.15 — Zamanlanmış işlerin güvenceye alınması (durum: yapılmadı)
- **Ne:** arka plan işlerinin (hatırlatma, kur, e-belge durumu) birbirini tıkamaması ve iki kez çalışmaması.
- **Önerim:** (P2) Arvento (DA-5) ve e-belge (DA-6) dış çağrıları başlamadan önce yapılmalı; yoksa yavaş bir dış servis diğer işleri durdurur.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 0.16 — Dosya ve yedek şifreleme, geriye dönük tarama (durum: yapılmadı)
- **Ne:** kişisel veri taşıyan dosyaların (çek görüntüsü, fatura) ve yedeklerin şifreli saklanması; eski dosyaların taranması.
- **Önerim:** (P2) Yedek şifresi 0.2 ile birlikte P1; dosya şifreleme ve eski dosya taraması P2.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 0.17 — Anahtar ayrımı ve döndürme (durum: yapılmadı)
- **Ne:** kişisel veri için 2FA'dan ayrı şifreleme anahtarı ve anahtar değiştirme betiği.
- **Önerim:** (P2) Maaş, IBAN ve T.C. no'nun yoğun girileceği DA-9'dan önce yapılmalı; sonradan değiştirmek daha zahmetli.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 0.18 — İçerik güvenlik başlıklarının IIS'e birebir taşınması (durum: yapılmadı)
- **Ne:** geliştirme ortamındaki CSP ve HSTS kurallarının üretim IIS'inde aynen uygulanması.
- **Önerim:** (P2) Harita (DA-5) eklenirken CSP zaten değişecek; ikisi birlikte yapılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 0.19 — Migration güvencesi (durum: yapılmadı — kural olarak her pakette uygulanıyor)
- **Ne:** her veritabanı değişikliğinin boş ve veri dolu kiracıda sınanması; güncelleme öncesi/sonrası başarısız kiracı denetimi.
- **Önerim:** (P1, sürekli) Paket 1–4'te her göç için test yazıldı; kural aynen sürer, 0.8 prosedürüne bağlanır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 0.20 — Hız sınırı (durum: yapılmadı)
- **Ne:** ağır rapor ve finans uçlarında kullanıcı başı istek sınırı.
- **Önerim:** (P3) Tek müşteri ve bilinen kullanıcılarla risk düşük; ikinci müşteriden önce.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 0.21 — Dışa aktarımda formül enjeksiyonu önlemi (durum: yapılmadı)
- **Ne:** Excel/CSV çıktısında `=`, `+`, `-`, `@` ile başlayan hücrelerin zararsız hale getirilmesi.
- **Önerim:** (P2) Küçük iş; pilotta Excel çıktıları kullanılacağı için erken yapılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 0.22 — Bağımlılık temizliği (durum: yapılmadı)
- **Ne:** kullanılmayan paketlerin kaldırılması, uyarı veren paketlerin güncellenmesi.
- **Önerim:** (P3) Kullanıcıya görünen etkisi yok.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 0.23 — Test süresi (durum: yapılmadı)
- **Ne:** tam doğrulamanın 10 dakikanın altına inmesi (bugün 9–15 dk, göç sayısı arttıkça uzuyor).
- **Önerim:** (P3) Geliştirme hızını etkiler, ürünü değil; uzun bir paket arasında yapılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

---

## DA-1 — Sefer çekirdeği ve satış akışı düzeltmeleri

**Amaç:** sunumda anlatılan teklif → sefer → teslim → fatura akışının eksik halkaları ve günlük operasyonun ihtiyaç duyduğu düzeltmeler.
**Durum:** 40 satırdan 11'i bitti, 3'ü kısmi, 26'sı yapılmadı. **Biten satırlar:** 1.1, 1.2, 1.3, 1.4, 1.5, 1.7, 1.14, 1.15, 1.16, 1.18, 1.30.

### 1.6 — Kırılımlı kârlılıkta tahmini seferler (durum: yapılmadı)
- **Ne:** müşteri, araç ve güzergâh kârlılığında faturası kesilmemiş seferlerin "tahmini" olarak görünmesi; araç kırılımında dorse.
- **Önerim:** (P1) Sunumdaki "her aracın, müşterinin kârı anında görünür" sözünün karşılığı; DA-1 kabul ölçütünde. Faturalı ve tahmini ayrı sütun, toplamda birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 1.8 — Silmelerde denetim kaydı (durum: yapılmadı)
- **Ne:** silinen kayıtların (etap, gider, belge) denetim günlüğüne düşmesi; mesafe satırının kalıcı silinmek yerine pasife alınması.
- **Önerim:** (P2) "Kayıt silinmez, iz kalır" sözünün son boşluğu; küçük iş.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 1.9 — Alan düzeyinde değişiklik günlüğü (durum: kısmi — sefer günlüğü var; denetim ekranı süzgeci Paket 4b'de yapılıyor; araç, sürücü ve tarife günlüğü yok)
- **Ne:** araç kartı, sürücü kartı ve tarifede "kim, neyi, hangi değerden hangi değere" kaydı.
- **Önerim:** (P2) Sefer günlüğüyle aynı yapı; kartların çekmecesine "Günlük" sekmesi. Kişisel alanlarda (T.C. no) değer yazılmaz, yalnız "değişti".
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 1.10 — Faturasız kapanış (durum: yapılmadı)
- **Ne:** sefer giderlerinin müşteri faturası beklenmeden tedarikçi/taşeron carisine düşmesi.
- **Önerim:** (P1) Paket 4b'de sürücü masrafı onay anında cariye yazılacak; aynı kural tüm sefer giderlerine yayılır. Kapanış bir "kontrol" adımı olur, cariye yazımın koşulu olmaz.
- **Sorular:**
  1. Taşeron bedeli dahil tüm sefer giderleri onaylandığı anda cariye düşsün mü? Varsayılan: evet; kapanış yalnız eksik denetimi yapar.
- **Cevap:evet. ancak fatura yüklenmed ise status yazılmalı. uyarı ikonu olmalı. önemli tüm kapanış veya olması gereken doküman veri yüklemerinde mutlaka eksik sokuman statusu olmalı. üzerine gelince tooltip measaj yazsın. kullanıcı sefer yada söför fark etmez status ikonu üzerine gelince eksik döküman veriyi görmeli . dinamik filtrelemede status e göre listele çıkmalı. bu sayede tüm sefer, araç , söför gibi listelerde eksik olan tüm içerikler tek seferde listelenir ve eksikleri giderilir. tüm listeler için planlamaya al , eğer anlaşılmayan veya önerin varsa bana sor. /advisor fable**
- **Öncelik: p1**

### 1.11 — Dönemsel / çok seferli fatura (durum: yapılmadı)
- **Ne:** bir müşterinin birden çok seferinin tek faturada toplanması. Bugün bir sefer = bir fatura.
- **Önerim:** (P2) 1.23 ile tek iş. Paket 4'te gelen fatura kalemi tablosu üzerine kurulur; kısmi faturalanan seferde kalan yansıtma kalemleri (1.40) de buradan kapanır.
- **Sorular:**
  1. Müşteriniz navlun faturasını sefer başına mı, haftalık/aylık toplu mu kesiyor? Varsayılan: ikisi de kullanılıyor; toplu fatura P2. (Yalnız toplu kesiyorsa bu iş P1 olur.)
- **Cevap:toplu kesiyor . eğer toplu keserse ve faturası kesilmemiş (fatura statusu null olan) seferler varsa ztofabrika finans ta olduğu gibi (CustomerAccountPayment/Payments içinde müşteri seçildiği zaman müşteriye yapılan satış araçları listeleniyor.) aynı şekilde müşteri seferleri listelenecek ve hangi seferlerin faturası kesiliyor seçilecek. sefer statuslerine işlenecek .eğer anlaşılmayan veya önerin varsa bana sor. /advisor fable  **
- **Öncelik: p1**

### 1.12 — Web'de teslimde imzalı belge ve fotoğraf ayarı (durum: yapılmadı — teslim kanıtı girişi Paket 4'te çekmeceye geldi; zorunluluk ayarı yok)
- **Ne:** teslim kanıtında fotoğrafın ve ofisten girilen teslimde imzalı belgenin zorunlu olup olmayacağının firma ayarı olması.
- **Önerim:** (P2) Belge politikasındaki "engelle / uyar / kapalı" üçlüsünün aynısı.
- **Sorular:**
  1. Varsayılan ayar ne olsun? Varsayılan: fotoğraf "kapalı" (isteğe bağlı), ofisten teslimde imzalı belge "uyar".
- **Cevap: teslim durumu yapıldığında döküman yüklemek için alan açılır ancak yükleme zorunlu değil . teslim işlemi tamamlanır. 1.10 anlattığım gibi status uyarısı olur ve döküman yüklenmediği için sarı uyarı yanar. **
- **Öncelik:p2**

### 1.13 — Seferi bulunmayan HGS/OGS geçişi (durum: yapılmadı)
- **Ne:** içe aktarılan geçiş bir sefere denk gelmiyorsa (boş dönüş, servise gidiş) satırın askıda kalmak yerine araç gideri olarak kaydı.
- **Önerim:** (P2) 13.5 (sağlayıcı dosya biçimleri) ile birlikte; ondan önce içe aktarma zaten kullanılamaz.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:hgs ogs kayıtları araçlara atanması zor. toplu olarak ödeniyor. şimdilik bir önemi yok. şirket gideri olarak yazılır. takibi yapılması zor ve zahmetli. kullanıcı isterse masraf olarak ekler. **
- **Öncelik:p3**

### 1.17 — Sefer durakları (durum: kısmi — durak sırası, alım/teslim, nokta kartı ve çekmece sekmesi var; yeni sefer formunda durak girişi, durak başına teslim kanıtı ve sürücüden durum güncelleme yok)
- **Ne:** çok duraklı seferin baştan durakla açılması ve her durağın kendi teslim kanıtı.
- **Önerim:** (P2) Yeni sefer formuna "durak ekle" satırları. Durak başına kanıt ve belge (P3) 1.33 ile; sürücünün durak güncellemesi DA-10.16'da.
- **Sorular:**
  1. Seferlerin ne kadarı birden çok yükleme/teslim noktalı? en fazla 3 tane durak olduğunu varsayalım. her durak için müşteriye yazmak için opsiyonel masraf alanı açalım. bekleme durak ücreti -söför masrafı(eğer süpriz bir durak olursa ve şöför ekstra yemek vs. yerse bunu müşteri karşılamak isteyebilir. yada nakliye firması karşılar ancak durak masrafı olarak müşteriye fatura etmek adına sefer carisine işler. ) bu yüzden form girişi P2, durak başına kanıt P3.
- **Cevap:**
- **Öncelik:p2**

### 1.19 — Sefer ekranından gider ve tahsilat (durum: yapılmadı — araç + sürücü + sefer bağlı masraf girişi Paket 4b'de yapılıyor)
- **Ne:** sefer çekmecesinden alış faturası/masraf bağlama, sefer tahsilatı ve sefere bağlı tüm para hareketlerinin tek listesi.
- **Önerim:** (P2) 4b'den sonra kalan: sefer çekmecesine "Hareketler" sekmesi (gider, fatura, tahsilat, avans tek listede) ve oradan tahsilat. Düzeltme ters kayıtla.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 1.20 — Sefer giderinde net/KDV, ceza ve komisyon türleri (durum: yapılmadı — araç masrafında ceza türü ve net/KDV alanı Paket 4b'de yapılıyor)
- **Ne:** sefer giderinde net ve KDV'nin ayrı tutulması, komisyon türü, harcırahta etap sürücüsünün carisinin kendiliğinden gelmesi, kâr kartında gider türü kırılımı.
- **Önerim:** (P2) 1.35 (tek KDV tabanı) ile birlikte; ikisi aynı hesabı değiştirir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 1.21 — Sefer giderinde elle kur (durum: yapılmadı)
- **Ne:** dövizli giderde kurun elle yazılabilmesi (boşsa TCMB); döviz tutar ve TL karşılığının birlikte görünmesi.
- **Önerim:** (P1) Müşteri uluslararası sefer yapıyor ve dövizli gider pilottan itibaren kullanılacak (DA-R karar 4). 1.32 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: giderin eklendiği andaki kur fiyatı dikkate alınarak gider eklenmeli kayıtlara geçmeli.**
- **Öncelik:p1**

### 1.22 — Sefer belge tipleri ve önizleme (durum: yapılmadı)
- **Ne:** sefer dosyalarına tür (kantar fişi, teslim evrakı, arıza, fatura-fiş, diğer), belge no ve açıklama; dosya önizleme.
- **Önerim:** (P2) Filo belge tiplerindeki tanım ekranının benzeri; hazır beş türle başlar, firma ekleyebilir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 1.23 — Toplu fatura ekranının ayrıntısı (durum: yapılmadı)
- **Ne:** müşteri ve tarih aralığıyla sefer seçip toplu fatura; sefer başına kalem ya da tek kalem.
- **Önerim:** (P2) 1.11 ile tek iş. Faturalanmış sefer listede seçilemez; "Müşteriden tahsil edilecekler" kalemleri aynı ekranda eklenir.
- **Sorular:**
  1. Toplu faturada varsayılan döküm ne olsun? Varsayılan: sefer başına bir kalem (plaka ve güzergâh açıklamada).
- **Cevap: 1.10 ve 1.11 deki faturalama mantığı olmalı**
- **Öncelik: p1**

### 1.24 — Müşteri sefer icmali / mutabakat PDF'i (durum: yapılmadı)
- **Ne:** müşteri ve dönem için logolu sefer listesi (tarih, güzergâh, plaka, tutar, faturalı/faturasız).
- **Önerim:** (P2) Toplu faturanın eki olarak da kullanılır; R.53 ile aynı çıktı.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 1.25 — Mali veri görme izni (durum: yapılmadı)
- **Ne:** izni olmayan kullanıcıdan fiyat, maliyet ve kârın sunucuda gizlenmesi (süzgeç ve toplam dahil).
- **Önerim:** (P1) Pilotta farklı roller aynı sefer listesini görecek; sonradan eklemek tüm liste ve raporlara dokunur. İzin mevcut tüm rollerde açık başlar, yönetici istediği rolden kaldırır.
- **Sorular:**
  1. Hangi roller fiyat ve kârı görmesin? Varsayılan: hiçbiri kısıtlanmaz; yalnız izin altyapısı kurulur, kısıtı siz açarsınız.
- **Cevap: şimdilik söför hariç tüm roller görsün. ancak sonra değişme ihitimaline göre bir alan hazır olsun**
- **Öncelik:p1**

### 1.26 — Oluşturan ve son güncelleyen bilgisi (durum: yapılmadı)
- **Ne:** detay ekranlarında "kim oluşturdu, kim en son değiştirdi, ne zaman".
- **Önerim:** (P2) Veri zaten tutuluyor; çekmecelerin altına tek satır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 1.27 — Kârlılıkta tonaj ve nokta kırılımı (durum: yapılmadı)
- **Ne:** kârlılık raporuna tonaj sütunu ve yükleme/teslim noktasına göre kırılım.
- **Önerim:** (P2) 1.6 ile aynı rapor; nokta kartı Paket 4'te geldi.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: karlılıkta tonaj ile birlikte km basında yakıt tüketimi hesaplanmalı.**
- **Öncelik:p2**

### 1.28 — Belge galerisi ve WhatsApp ile gönderme (durum: yapılmadı)
- **Ne:** sefer belgelerinde küçük resimli görünüm; sevk fişi PDF'ini süreli bağlantıyla WhatsApp'tan gönderme düğmesi.
- **Önerim:** (P3) Galeri 1.22 ile gelir. WhatsApp için yalnız "bağlantıyı WhatsApp'ta aç" düğmesi (ücretli WhatsApp servisi yok).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 1.29 — Müşteri fiyat çarpanı (durum: yapılmadı)
- **Ne:** müşteri kartında yüzde çarpan; genel tarife fiyatına otomatik uygulanması.
- **Önerim:** (P3) Sözleşme ve müşteri fiyatı zaten var; çarpan yalnız kolaylık.
- **Sorular:**
  1. Müşteriye özel yüzde indirim/zam bugün kullanılıyor mu? Varsayılan: hayır; P3 kalır.
- **Cevap: Müşteriye özel yüzde indirim/zam kullanılıyor. sabit değerli müşterisine özel iskonto indirim veya zam olacak. **
- **Öncelik:p2**

### 1.31 — Kapanmış seferde düzeltme (durum: yapılmadı — kapalı seferde sürücü masrafının onayı Paket 4b'de yapılıyor)
- **Ne:** sefer yeniden açılmadan ek gider/gelir yazılması; navlun faturasında taslak ve önizleme.
- **Önerim:** (P2) 4b'den sonra kalan: kapanmış sefere ofisten ek gider/gelir (ters kayıt düzeniyle) ve fatura kesmeden önce önizleme.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:faturası kesilmemiş tüm seferler için masraf gider vs ekleme yapılsın.**
- **Öncelik:p2**

### 1.32 — Dövizli giderde tek kur (durum: yapılmadı)
- **Ne:** finans kaydı ile kârlılığın aynı kuru kullanması; fark kalırsa işaretlenmesi.
- **Önerim:** (P1) 1.21 ile tek iş.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: günlük patron ,admin, finans rolü merkez bankası kuru görür ancak kendi yazdığını set ederse tüm günlük kur bu şekilde hesaplanır. değer set etmez ise mb kur fiyatı ile kayıt edilir.**
- **Öncelik:p1**

### 1.33 — Eksik/hasarlı teslim (durum: yapılmadı)
- **Ne:** teslimde eksik adet, hasar notu ve fotoğrafı, teslim edilen miktar ve teslim kantar tonajı.
- **Önerim:** (P2) Teslim sekmesine dört alan; müşteri karnesi ve fire raporlarının girdisi. Durak bazlısı 1.17'nin P3 kısmıyla.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 1.34 — Çok etaplı seferde etap bazlı durum (durum: yapılmadı)
- **Ne:** her etabın kendi durumu; sürücünün yalnız kendi etabını güncelleyebilmesi.
- **Önerim:** (P3) Sürücü tarafı DA-10'a bağlı; yolda değişim (1.2) günlük ihtiyacı şimdilik karşılıyor.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 1.35 — Tek KDV tabanı (durum: yapılmadı)
- **Ne:** sefer ve araç maliyetinde tüm giderlerin aynı tabanla (KDV hariç) toplanması; sefer kartı ile maliyet tablosunun aynı rakamı vermesi.
- **Önerim:** (P2) Paket 4b masraf toplamlarını "net TL"ye çeviriyor; kalan ekranlar aynı kurala bağlanır.
- **Sorular:**
  1. Kârlılıkta tüm giderler KDV hariç mi gösterilsin? Varsayılan: evet.
- **Cevap:**
- **Öncelik:p2**

### 1.36 — İş yeri kapsamı tamamlama (durum: yapılmadı)
- **Ne:** iş yeri kapsamı kısıtlı kullanıcının denetim günlüğü, CRM, mesafe tablosu, geçiş belgesi ve stok kartında yalnız kendi iş yerini görmesi.
- **Önerim:** (P2) Denetim günlüğü ve CRM kapsamlanır; mesafe tablosu, geçiş belgesi ve stok kartı ortak ana veri sayılıp herkese açık kalır (yazılı kabul).
- **Sorular:**
  1. Kısıtlı kullanıcı mesafe tablosunu ve geçiş belgelerini tüm iş yerleri için görebilir mi? Varsayılan: evet.
- **Cevap:**
- **Öncelik:p2**

### 1.37 — Şirket uyuşmazlığı denetimi (durum: yapılmadı)
- **Ne:** bir şirkete bağlı cari kartıyla başka şirketin iş yerinden teklif/sefer açılması.
- **Önerim:** (P2) Engel yerine onaylı uyarı; birden çok şirketiniz aynı müşteriye çalışabildiği için katı engel işi durdurur.
- **Sorular:**
  1. Bu durumda engel mi, onaylı uyarı mı? Varsayılan: onaylı uyarı.
- **Cevap: yeni eklemede eğer aynı gün için ve aynı müşteriye planlama , teklif için aynı başlangıç şehri ve hedef şehir gibi bir seçenek yapılırsa uyarı versin. xxx iş yerinde tanımlama sefer tanımı var . eminmisin? **
- **Öncelik:p2**

### 1.38 — Etap formunda taşıma şekli (durum: yapılmadı)
- **Ne:** etap atama formunda taşıma şekli (karayolu, denizyolu vb.) seçimi; sunucu zaten kabul ediyor.
- **Önerim:** (P1) Tek alan; uluslararası seferde (Ro-Ro, feribot) pilotta gerekir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: https://zto-factory.com/salesproduct/salestruckadd sayfasında araç eklerken girilen bilgileri dikkate al bu bigileri lojistik firmasıda kullıyor olabilir. **
- **Öncelik:p1**

### 1.39 — Uluslararası tamamlayıcılar (durum: yapılmadı)
- **Ne:** CMR resmi alanları, transit teminatının finansa yazımı, GTİP/ülke/gümrük kodu doğrulaması, ADR muafiyeti; BİLGE/NCTS kararı.
- **Önerim:** (P3) CMR alanları ve transit teminatı yapılır; BİLGE/NCTS bağlantısı yapılmaz (gümrük müşavirinin işi).
- **Sorular:**
  1. Gümrük sistemlerine (BİLGE/NCTS) doğrudan bağlantı istiyor musunuz? Varsayılan: hayır (X); yalnız belge alanları ve teminat takibi.
- **Cevap:**
- **Öncelik:p3**

### 1.40 — Masrafın sahibi (durum: kısmi — müşteriye yansıtma ve tahsil listesi var; tutar/yüzde ile çoklu paylaştırma Paket 4b'de yapılıyor)
- **Ne:** bir masrafın müşteri, taşeron, sürücü ve "bize ait" paylarına bölünmesi, her payın kendi carisine işlenmesi.
- **Önerim:** (P2) 4b'den sonra kalan iki uç: kısmi faturalanan seferin kalan yansıtma kalemi (1.11 toplu faturayla kapanır) ve araç çekmecesinde masraf sekmesi (7.5 ile).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

---

## DA-2 — Filo temel verisi

**Amaç:** sonraki fazların dayandığı araç, sürücü, eşleme ve km verisi.
**Durum:** 12 satırdan 7'si bitti, 5'i kısmi. **Biten satırlar:** 2.1, 2.3, 2.4, 2.5, 2.7, 2.8, 2.9.

### 2.2 — Km kaydı (durum: kısmi — araç kartından km, km geçmişi ve etap km girişi var; gider girişindeki km'nin geçmişe yazılması ve aynı gün iki etabın sırası çözülmedi)
- **Ne:** yakıt/gider girerken yazılan km'nin de km geçmişine düşmesi; aynı gün biten iki etapta sayaç sırasının doğru kurulması.
- **Önerim:** (P2) Paket 4b masraf girişine sürücü ve sefer ekliyor; km bağlantısı onun üzerine küçük ek. Günlük kullanımı engellemez.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 2.6 — Toplu içe aktarma (durum: kısmi — araç, dorse, sürücü ve belge bitişleri var; sürücü belgeleri ve takip cihazı no yok; mevcut kaydı güncellemiyor)
- **Ne:** 75 araç, dorseler ve sürücülerin Excel'den tek seferde yüklenmesi.
- **Önerim:** (P1) İlk yükleme pilottan önce yapılacak. İki ek: (a) "plaka/kod eşleşirse güncelle" seçeneği — ilk yüklemedeki hataları ikinci dosyayla düzeltmek için; (b) sürücü belgeleri ve Arvento cihaz no sütunları.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 2.10 — Sürücü kimlik verisinin paylaşım izni (durum: kısmi — T.C. no ve adres şifreli ve maskeli; ortağa ve e-İrsaliye'ye "izin açıkken gönder" kuralı yok)
- **Ne:** sürücü T.C. no'sunun ZTO Fabrika'ya ya da e-İrsaliye belgesine yalnız izin açıkken gitmesi.
- **Önerim:** (P2) Tek başına anlamı yok; e-İrsaliye (6.11) ve entegrasyon (12.6) ile birlikte yapılır. İzin ortak bazında kapalı başlar.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 2.11 — Sürücünün şirketi (durum: kısmi — her sürücünün iş yeri zorunlu; avans ve maaşın şirketi buradan türetilmiyor)
- **Ne:** sürücünün hangi tüzel kişinin personeli olduğunun iş yerinden türetilmesi; avans ve maaşın doğru şirkete yazılması.
- **Önerim:** (P2) DA-9'un ilk işi olan personel kartıyla (9.12, 9.14) birlikte. Paket 4b avans ödemesinde iş yerini sürücüden türetiyor; maaş tarafı DA-9'da.
- **Sorular:**
  1. Bir sürücü yalnız tek şirketin personeli midir, başka şirketinizin seferine de çıkar mı? Varsayılan: tek şirketin personeli; diğer şirketin seferine çıkabilir, maaşı kendi şirketinden ödenir.
- **Cevap:**
- **Öncelik:p1**

### 2.12 — Taşeron etabında plaka ve şoför (durum: kısmi — alanlar ve giriş ekranı var; ZTO "Sevk Nakliye Masrafları" ayrıntı sütunlarının dolduğu doğrulanmadı)
- **Ne:** taşeron aracının plakası, dorsesi, şoför adı ve telefonunun finans ekranındaki ayrıntıda görünmesi.
- **Önerim:** (P2) Tarayıcıda bir taşeron seferiyle doğrulanır; eksikse sütunlar bağlanır. 3.4 uçtan uca turunda bakılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

---

## DA-3 — Veri aktarımı, eğitim, pilot

**Amaç:** müşterinin gerçek verisinin sisteme alınması, kullanıcıların eğitilmesi ve sınırlı sayıda araçla gerçek seferlerin yürütülmesi.
**Durum:** 16 satırdan 1'i bitti, 1'i kısmi, 14'ü yapılmadı. **Biten satırlar:** 3.14.

### 3.1 — Cari, açılış bakiyesi ve açık fatura aktarımı (durum: yapılmadı)
- **Ne:** müşteri ve tedarikçi kartlarının, açılış bakiyelerinin ve açık faturaların müşteri verisiyle yüklenmesi.
- **Önerim:** (P1) Önce müşterinin dosyasıyla yerelde prova, sonra canlıya. Açılış tek tarihle (pilotun başladığı ayın 1'i) yapılır.
- **Sorular:**
  1. Müşteri verisi hangi biçimde gelecek? Varsayılan: Excel; şablonu biz veririz.
  2. Açık alacak/borç nasıl taşınsın? Varsayılan: cari başına tek açılış bakiyesi; vadesi gelmemiş faturalar ayrıca tek tek.
- **Cevap:**
- **Öncelik:p2**

### 3.2 — Güzergâh, mesafe ve tarifelerin ilk yüklemesi (durum: yapılmadı)
- **Ne:** en sık kullanılan güzergâhların mesafesi ve fiyat tarifeleri.
- **Önerim:** (P1) Müşterinin en sık 50 güzergâhı Excel'den; kalanı kullanım sırasında eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 3.3 — Rol, kullanıcı ve iş yeri kapsamı kurulumu (durum: yapılmadı)
- **Ne:** ofis kullanıcılarının açılması, rollerin ve iş yeri kapsamlarının atanması.
- **Önerim:** (P1) Hazır rollerle (Patron, Operasyon, Muhasebe, Filo, Satış) başlanır; şifreler yönetici tarafından tanımlanır (3.14), ilk girişte değiştirilir.
- **Sorular:**
  1. Kaç ofis kullanıcısı, hangi görevlerde? Varsayılan: müşteriden ad–görev listesi istenir; hazır roller atanır.
- **Cevap:**
- **Öncelik:p2**

### 3.4 — Tarayıcıda uçtan uca deneme (durum: yapılmadı)
- **Ne:** teklif → sefer → atama → teslim → fatura → tahsilat zincirinin canlı ortamda baştan sona denenmesi.
- **Önerim:** (P1) Pilot kapısının son adımı; müşteri verisi yüklendikten sonra bir yurt içi, bir uluslararası, bir taşeronlu sefer.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 3.5 — Kullanıcı eğitimi ve kısa kılavuz (durum: yapılmadı)
- **Ne:** operasyon, muhasebe, filo ve sürücü için eğitim ve kılavuz.
- **Önerim:** (P1) Rol başına bir saatlik oturum + iki sayfalık resimli PDF. Sürücü kılavuzu "Hesabım" sayfasıyla sınırlı.
- **Sorular:**
  1. Eğitim nasıl verilsin? Varsayılan: uzaktan (ekran paylaşımı), kayıt alınır.
- **Cevap:**
- **Öncelik:p2**

### 3.6 — Pilot (durum: yapılmadı)
- **Ne:** sınırlı sayıda araçla gerçek seferler; bulguların kaydı ve sınıflandırılması.
- **Önerim:** (P1) Eski yöntemle paralel yürür; bulgular günlük toplanır, haftada bir düzeltme sürümü.
- **Sorular:**
  1. Pilot kaç araçla ve ne kadar sürsün? Varsayılan: 10 araç, 2 hafta.
- **Cevap: pilot iş direk müşteri olarak başlayacak. sistem hazır dedik 80 araç dorse vs eklenecek. cariler eklenecek. test kullanıcımız müşterimiz olacak.**
- **Öncelik:**

### 3.7 — Müşteri kartı ve tarife için Excel içe aktarma (durum: yapılmadı)
- **Ne:** müşteri kartı ve tarife satırlarının önizlemeli toplu yüklenmesi; indirilebilir şablon.
- **Önerim:** (P1) 3.1 ve 3.2'nin aracı; filo içe aktarmasının (2.6) kalıbıyla yazılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: uygun format örneği .csv olarak indirilir bir içi doldurularak .csv olarak yüklenir.**
- **Öncelik:**

### 3.8 — Kullanıcı kodu ve cep telefonu (durum: yapılmadı)
- **Ne:** kullanıcı kartına kısa kod ve cep telefonu alanı.
- **Önerim:** (P2) Küçük iş; SMS (5.10) ve bildirimler için telefon alanı gerekecek.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 3.9 — Tarayıcıda denenmemiş ekranların turu (durum: yapılmadı)
- **Ne:** Faz 0–11'de "tarayıcıda denenmedi" yazılan ekranların tek tek açılıp denenmesi (2FA, rol, çek/senet, transfer, taşeron, çok etap, gümrük, PDF'ler).
- **Önerim:** (P1) Paket 4b'deki 86 sayfalık ekran denetimi görünümü taradı; bu tur akışı dener. Depo ekranları (müşteri kullanmıyor) dışarıda bırakılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 3.10 — Banka/kasa açılışı ve çek/senet aktarımı (durum: yapılmadı)
- **Ne:** banka ve kasa açılış bakiyeleri ile eldeki ve verilmiş çek/senetlerin Excel'den yüklenmesi.
- **Önerim:** (P1) Banka/kasa açılışı elle girilir (az kayıt). Çek/senet sayısı azsa elle; çoksa Excel.
- **Sorular:**
  1. Geçiş gününde portföyde yaklaşık kaç çek/senet olacak? Varsayılan: 50'den az; elle girilir, Excel aracı yazılmaz.
- **Cevap: elle girilir. önemli veri teker teker . hataya yer yok.**
- **Öncelik:p2**

### 3.11 — Geçiş rehberinin yenilenmesi (durum: yapılmadı)
- **Ne:** `GECIS_REHBERI.md`'nin bugünkü yapıya göre (şirket/şube/iş yeri, fon açılışı, içe aktarma şablonları) yeniden yazılması.
- **Önerim:** (P1) 3.1–3.10 yapılırken adımlar yazılır; ikinci müşteride aynı rehber kullanılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 3.12 — Faz 12 otonom kararlarının toplu onayı (durum: yapılmadı)
- **Ne:** Faz 12.1–12.8 yürütülürken size sorulmadan alınan kararların (K-2…K-5, OK-…) gözden geçirilmesi.
- **Önerim:** (P1) Bu belgenin benzeri tek bir "evet / hayır / değişsin" listesi hazırlarım; muhasebeyi etkileyenler ayrı işaretlenir ve mali müşavire gider (bkz. G-9).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:  evet hazırla.**
- **Öncelik:p1**

### 3.13 — Gerçekçi veriyle yük ve yanıt süresi ölçümü (durum: yapılmadı)
- **Ne:** üretim sunucusunda 160 araç ve üç yıllık sefer hacmiyle pano, sefer ve rapor ekranlarının süresinin ölçülmesi.
- **Önerim:** (P1) Canlı veritabanına değil, sunucudaki ayrı bir deneme kiracısına üretilmiş veriyle. Yavaş çıkanlar R.84'e yazılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 3.15 — Kiracı bazında plan sınırları (durum: kısmi — kiracıya özel sınır konsolda var; ayrı sürücü sınırı yok)
- **Ne:** sürücü hesaplarının kullanıcı sınırına değil ayrı bir sürücü sınırına sayılması.
- **Önerim:** (P3) Sürücü hesapları PWA ile toplu açılacak (DA-10); o zamana dek kullanıcı sınırı 0.1'de yüksek tutulur.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 3.16 — "Demo" ifadelerinin kaldırılması (durum: yapılmadı)
- **Ne:** gerçek müşterinin ekranlarda "demo" görünmemesi; konsolda kiracı türü (demo / deneme / gerçek).
- **Önerim:** (P2) Konsola tür alanı; "gerçek" seçilince tüm demo ibareleri gizlenir. Sizden metin beklenmez. Pilot yeni temiz kiracıda açılırsa (G-2) bu iş P3'e iner.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

---

## DA-4 — Akıllı atama ve performans puanı

**Amaç:** yeni seferde uygun çekici + dorse + sürücü takımının kendiliğinden önerilmesi ve puanla sıralanması (müşteri maddesi 10, karar 5).
**Durum:** 8 satırın tamamı yapılmadı. Puanın beslendiği veri (teslim, masraf reddi, belge) Paket 4b'de oluşuyor; puan kolonu DA-4'te eklenecek (2026-11-21 kararı). **Biten satırlar:** yok.

### 4.1 — Öneri ucu (durum: yapılmadı)
- **Ne:** sefer kaydedilmeden, güzergâh, tarih ve yük bilgisiyle sıralı takım önerisi.
- **Önerim:** (P2) Karar 27 sırasıyla: önce aracın sabit sürücüsüyle hazır takım, sonra puan sırası. Mevcut çakışma ve belge denetimi yeniden kullanılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 4.2 — Yeni sefer formunda öneri paneli (durum: yapılmadı)
- **Ne:** formda uygun takımların listelenmesi ve tek tıkla atanması.
- **Önerim:** (P2) Formun sağında panel; ilk üç öneri görünür, "tümünü göster" ile liste. Uygun olmayan nedeniyle altta.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 4.3 — Yolda gelen kaynaklar (durum: yapılmadı)
- **Ne:** başka seferdeki aracın nerede ve ne zaman boşalacağının öneride görünmesi.
- **Önerim:** (P2) İlk sürüm planlanan etap bitişine dayanır; DA-5 gelince tahmini varışla değişir.
- **Sorular:**
  1. Bir araç boşaldıktan ne kadar sonra yeni yüke hazır sayılsın? Varsayılan: planlanan teslimden 2 saat sonra.
- **Cevap: boşaltmadan sonra hazır yapılsın. ancak statüsü admin ayrıca ayarlasın. eve dönüş gibi. lojistik programlarında bu işlem nasıl oluyor araştırma yap. boşaltıldı durumundan sonra aracın yeni görev ataması yapılmadıysa eve dönüş gibi mi oluyor. arvento ile haberleşip bunu anlayabilirmiyiz?**
- **Öncelik:p1**

### 4.4 — Uygunluk süzgeci (durum: yapılmadı)
- **Ne:** araç tipi, kapasite, soğutma ve ADR'ye göre adayların süzülmesi; uygun olmayanın nedeninin gösterilmesi.
- **Önerim:** (P2) Alanlar araç kartında var (2.5); yük bilgisiyle karşılaştırılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 4.5 — Performans puanı, 1. aşama (durum: yapılmadı)
- **Ne:** eldeki veriyle sürücü ve araç puanı (karar 27'deki ölçütler; araçta elle 1–5 fiziki durum notu).
- **Önerim:** (P2) 0–100 puan; hesap her gece yenilenir. Yalnız firmanın kendi sürücü ve araçları puanlanır, taşeron puanlanmaz.
- **Sorular:**
  1. Puan hangi dönem üzerinden hesaplansın? Varsayılan: son 6 ay.
  2. "Uzun yol deneyimi" eşiği ne olsun? Varsayılan: tek yön 800 km üzeri ya da uluslararası sefer.
  3. Verisi olmayan yeni sürücü/araç nasıl sıralansın? Varsayılan: filo ortalaması puanı + "yeni" etiketi.
- **Cevap:**
- **Öncelik:p2**

### 4.6 — Puan ağırlıkları ve açıklaması (durum: yapılmadı)
- **Ne:** ağırlıkların firma ayarı olması; puanın nasıl oluştuğunun ekranda görünmesi.
- **Önerim:** (P2) Puana tıklanınca bileşen dökümü. Ağırlıkları yalnız yönetici değiştirir; elle puan düzeltme yok.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 4.7 — Performans puanı, 2. aşama (durum: yapılmadı)
- **Ne:** ceza, hasar/kaza, gerçekleşen km ve gecikme uyarılarının puana girmesi.
- **Önerim:** (P3) Veri DA-5, DA-7 ve DA-9'dan gelir; onlar bittikçe bileşen eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 4.8 — Sıralama ve "Ad (puan)" gösterimi (durum: yapılmadı)
- **Ne:** her seçim listesinde, öneride ve atama satırında sürücü ve araç adının yanında puan; sürücüye gösterilmez (karar 27, 28).
- **Önerim:** (P2) 4.5 ile birlikte; sürücü ve araç listelerine de puan kolonu.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

---

## DA-5 — Araç takip, harita, varış uyarısı

**Amaç:** araç konumunun Arvento'dan otomatik gelmesi, haritada görünmesi ve gecikecek seferin önceden uyarılması (sunum sözü).
**Durum:** 12 satırın tamamı yapılmadı; yalnız asgari sağlayıcı tablosu ve araç kartındaki cihaz alanı var (2.3). **Biten satırlar:** yok.

### 5.1 — Takip sağlayıcı ayarları (durum: yapılmadı)
- **Ne:** şirket başına birden çok sağlayıcı ayarı (Arvento: kullanıcı adı, PIN1, PIN2), şifreli saklama, "bağlantıyı sına".
- **Önerim:** (P2) Şirket e-belge ayarı ekranının kalıbıyla; ayarı yalnız yönetici görür.
- **Sorular:**
  1. Arvento web servis bilgilerini (kullanıcı adı, PIN1, PIN2) müşteriden kim, ne zaman alacak? Varsayılan: siz, bu hafta; hesapta web servisin açık olduğu da Arvento'ya sordurulur.
  2. Arvento dışında kullanılan sağlayıcı var mı? Varsayılan: yok; yalnız Arvento bağlayıcısı yazılır.
- **Cevap:her araç için cihazı seçimi yapılmalı admin panelinden tek takip sistemi ve apisi şifresi eklendi ise seçili gelir. **
- **Öncelik:p2**

### 5.2 — Arvento bağlayıcısı (durum: yapılmadı)
- **Ne:** tüm filonun konumunun dakikada bir tek çağrıyla alınması; plakadan cihaz eşleme önerisi.
- **Önerim:** (P2) Belge v1.5'e göre; ilk gün erişim bilgisiyle saat dilimi ve çağrı sınırı denenir. İkinci sağlayıcı aynı arayüze sonradan eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 5.3 — Konum saklama ve temizleme (durum: yapılmadı)
- **Ne:** konum kayıtlarının ne kadar tutulacağı ve eskilerin silinmesi.
- **Önerim:** (P2) Ayrıntılı iz belli süre tutulur, sonra günlük özet (km, ilk-son konum) kalır.
- **Sorular:**
  1. Ayrıntılı konum izi ne kadar saklansın? Varsayılan: 90 gün; sonrası günlük özet.
- **Cevap:60 gün**
- **Öncelik:p2**

### 5.4 — Harita ekranı (durum: yapılmadı)
- **Ne:** filo konumu, sefer güzergâhı ve araç bazında geçmiş iz.
- **Önerim:** (P2) Açık kaynak harita bileşeni + OpenStreetMap tabanlı ücretli karo hizmeti (aylık küçük sabit ücret). Google Haritalar kullanılmaz (maliyet ve lisans).
- **Sorular:**
  1. Harita altlığı için aylık küçük bir ücret (yaklaşık 25–50 USD) kabul mü? Varsayılan: evet; OpenStreetMap tabanlı ücretli karo hizmeti.
- **Cevap: hayır. ücretsiz bir harita üzerinden görüntülensin kritik bir durum değeril yaklaşık konum ve yer bilgisi görünecek. **
- **Öncelik:p2**

### 5.5 — Tahmini varış ve otomatik mesafe (durum: yapılmadı)
- **Ne:** yoldaki seferin tahmini varış saati; güzergâh mesafesinin otomatik hesabı.
- **Önerim:** (P2) Kaba hesap: kalan mesafe ÷ ortalama hız + mola payı. Ücretli rota servisi ilk sürümde yok; sapma büyük çıkarsa sonra eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 5.6 — Varış gecikme uyarısı (durum: yapılmadı)
- **Ne:** planlanan varışa yetişemeyecek sefer için pano göstergesi ve bildirim.
- **Önerim:** (P2) Panoda kırmızı işaret + seferi açan kullanıcıya e-posta. Müşteriye otomatik bildirim gitmez.
- **Sorular:**
  1. Kaç dakikalık gecikme tahmini uyarı üretsin? Varsayılan: 60 dakika.
- **Cevap:60 **
- **Öncelik:**

### 5.7 — Müşteri takip sayfasında konum (durum: yapılmadı)
- **Ne:** müşteriye gönderilen takip bağlantısında aracın yeri ve tahmini varış.
- **Önerim:** (P2) Sunumdaki "müşteri aracım nerede diye aramaz" sözü. Yalnız sefer yüklü/yolda iken; firma ayarıyla kapatılabilir.
- **Sorular:**
  1. Müşterinizin müşterisi ne görsün? Varsayılan: ilçe/şehir + tahmini varış + son güncelleme saati; tam harita konumu gösterilmez.
- **Cevap: şimdilik veri paylaşılmayacak . zaten ztofabrika ve zto hal üzerinden takip yapılacak.**
- **Öncelik:p2**

### 5.8 — Sağlayıcı km'si (durum: yapılmadı)
- **Ne:** etap için Arvento GPS km'sinin operasyonun yazdığı km'nin yanında karşılaştırma olarak görünmesi (karar 19).
- **Önerim:** (P2) Fark %10'u aşarsa işaret; operasyon değeri değişmez.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:emin değilim araçta arvento varsa direkt arventodan da alabilir. önerinde olabilir.**
- **Öncelik:p2**

### 5.9 — Transit süresi ve teminat hatırlatması (durum: yapılmadı)
- **Ne:** açık transit belgesinin süresi dolmadan hatırlatma; açık transit varken sefer kapanışında uyarı.
- **Önerim:** (P2) Konuma bağlı değil; uluslararası sefer pilotta kullanıldığı için DA-5'i beklemeden yapılabilir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 5.10 — SMS sağlayıcısı (durum: yapılmadı)
- **Ne:** müşteri ve sürücü bildirimi ile belge hatırlatmasının SMS'le gitmesi.
- **Önerim:** (P3) E-posta ve (DA-10'da) push yeterli; SMS ek maliyet ve sağlayıcı sözleşmesi ister.
- **Sorular:**
  1. SMS bildirimi istiyor musunuz? Varsayılan: şimdilik hayır (P3).
- **Cevap:whatsapp veya telegram kullanılabilir.sms kimse bakmaz. whatsapp numarası ve business yapılması müşterinin şirket telefonu kullanılır. altyapı planlanır deneme vs. p3 te yaparız**
- **Öncelik:p3**

### 5.11 — Operasyon panosunda canlı göstergeler (durum: yapılmadı)
- **Ne:** bugün tamamlanan sefer ve km; seçili seferde ilerleme yüzdesi, kalan mesafe, tahmini varış, "son konum x dk önce".
- **Önerim:** (P2) 5.5 hesabının panoya yansıması.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 5.12 — Arvento'dan konum dışı veriler (durum: yapılmadı)
- **Ne:** kontak/hareket durumu, rölanti ve duraklama süreleri, alarmlar; CAN bus varsa yakıt seviyesi; sürücü kartı.
- **Önerim:** (P3) İlk dilim: kontak/hareket, rölanti, alarmlar. Yakıt seviyesi ve sürücü tanıma yalnız donanımı olan araçta çalışır. Arıza kodu ve takograf bu servisten gelmiyor; elle girilir (7.20).
- **Sorular:**
  1. 75 aracın kaçında CAN bus bağlantısı ya da sürücü tanıma ünitesi var? Varsayılan: yok sayılır; yalnız kontak, rölanti ve alarmlar alınır.
- **Cevap:**
- **Öncelik:p3**

---

## DA-6 — Yasal e-belge (Faz 12.10)

**Amaç:** navlun faturası ve irsaliyenin entegratör üzerinden yasal e-Fatura, e-Arşiv ve e-İrsaliye olarak gönderilmesi; gelen e-faturaların alınması.
**Durum:** 22 satırın tamamı yapılmadı; belge üretimi ve durum iskeleti hazır, gerçek sağlayıcı bağlantısı yok. Pilotta yasal belge eski yoldan kesilir (E1 tanımı). **Biten satırlar:** yok.

### 6.1 — Uyumsoft gerçek sağlayıcısı (durum: yapılmadı)
- **Ne:** e-Fatura, e-Arşiv ve e-İrsaliye'nin Uyumsoft'a gerçekten gönderilmesi; şirket başına saklanan ayarın kullanılması.
- **Önerim:** (P2) Test hesabı gelince başlanır; kayıtlı örnek yanıtlarla test yazılır (6.17).
- **Sorular:**
  1. Müşterinizin şirketleri e-belgede Uyumsoft mu kullanıyor? Varsayılan: evet; farklıysa ikinci bağlayıcı ayrı iş olur.
  2. Uyumsoft test hesabını ve servis belgesini kim, ne zaman alacak? Varsayılan: siz, bu hafta.
- **Cevap: deneme test yapılması bizim uygulamamız resmi değil şimdilik uygumsoft vs. konularına grmeyelim p3 ten sonra kontol edelim. ancak alt yapı uygun olmalı.**
- **Öncelik:p3**

### 6.2 — GİB şema doğrulaması ve belge numarası (durum: yapılmadı)
- **Ne:** üretilen belgenin GİB şemasına göre gönderimden önce doğrulanması; GİB biçiminde numara.
- **Önerim:** (P2) 6.1'in ön koşulu; reddi entegratörden önce yakalar.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:6.1 durumu**
- **Öncelik:p3**

### 6.3 — Durum sorgulama, iptal, ret, yeniden gönderim (durum: yapılmadı)
- **Ne:** gönderilen belgenin durumunun izlenmesi ve iptal/ret/yeniden gönderme.
- **Önerim:** (P2) 6.15 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 6.4 — Gelen e-fatura kutusu (durum: yapılmadı)
- **Ne:** tedarikçilerden gelen e-faturaların listelenmesi ve alış faturasına dönüştürülmesi.
- **Önerim:** (P2) Yakıt ve taşeron faturalarında elle girişi kaldırır; giden belgeden sonra.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 6.5 — Alış faturasında tevkifat ve satır kırılımı (durum: yapılmadı)
- **Ne:** alış faturasında birden çok satır ve tevkifat.
- **Önerim:** (P2) 6.4'ün ön koşulu (gelen fatura çok satırlıdır).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: eğer uyumsoft gibi otomatik bir fatura girişini kast ediyorsan p3 te entegrasyonlar yapılsın **
- **Öncelik:p3**

### 6.6 — Depo faturasının e-belgesi (durum: yapılmadı)
- **Ne:** depo hizmet faturasının e-belge olarak gönderilmesi.
- **Önerim:** (X, şimdilik) Bu müşteride depo hizmeti yok; depo hizmeti veren bir müşteri gelince açılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik: x**

### 6.7 — Eski e-belge ayar tablosunun kaldırılması (durum: yapılmadı)
- **Ne:** kullanılmayan eski ayar tablosunun silinmesi.
- **Önerim:** (P3) 6.1 canlıda doğrulandıktan sonra; 6.22 ile tek göç.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 6.8 — Navlun faturasında kalem tablosu (durum: yapılmadı — fatura kalemi tablosu Paket 4'te yansıtma kalemleri için açıldı)
- **Ne:** kalem bazında KDV, GİB kodlu tevkifat, iskonto, döviz ve TL karşılığı; canlı toplam.
- **Önerim:** (P2) Mevcut kalem tablosu genişletilir; toplu fatura (1.11) da aynı yapıyı kullanır, bu yüzden 1.11'den önce ya da birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:6.5 teki cevabım**
- **Öncelik:p3 **

### 6.9 — Gönderim diyaloğu (durum: yapılmadı)
- **Ne:** alıcı e-Fatura mükellefi mi sorgusu ve e-Fatura/e-Arşiv'in kendiliğinden seçimi; tek tıkla gönderim; VKN eksik uyarısı.
- **Önerim:** (P2) 6.1 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:6.5 teki cevabım**
- **Öncelik:p3**

### 6.10 — e-Belge listesi (durum: yapılmadı)
- **Ne:** süzgeçli liste, toplu durum güncelleme, XML ve entegratör PDF'i indirme.
- **Önerim:** (P2) Liste ilkesine göre (aramalı süzgeç kartları) yazılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:6.5 teki cevabım**
- **Öncelik:p3**

### 6.11 — Seferden tek adımda e-İrsaliye (durum: yapılmadı)
- **Ne:** seferden e-İrsaliye (sürücü, plaka, dorse, teslim adresi); ZTO Fabrika irsaliyeyi kesmişse TMS kesmez, fabrikanın belgesi sefere bağlanır (karar 11).
- **Önerim:** (P2) Fabrika belgesini bağlama kısmı DA-12'ye (12.13) kalır; önce elle "fabrika irsaliye no" alanı.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:6.5 teki cevabım**
- **Öncelik:p3**

### 6.12 — Gelen e-faturada cari eşleşmesi ve kabul/ret (durum: yapılmadı)
- **Ne:** gönderen VKN ile cari eşleşmesi, ticari faturaya kabul/ret yanıtı, şirkete göre ayrı kutu, taşeron gideriyle eşleşme.
- **Önerim:** (P2) 6.4'ün ikinci dilimi.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 6.13 — e-Belgesi gönderilmiş seferin iptali (durum: yapılmadı)
- **Ne:** e-belgesi olan seferin doğrudan iptal edilememesi; önce belge iptali.
- **Önerim:** (P2) Paket 4'teki kısmi bedelle iptal akışına tek koşul eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 6.14 — Ürün/hizmet kartı ve serbest satış faturası (durum: yapılmadı)
- **Ne:** seferden bağımsız, çok kalemli satış faturası (araç satışı, kira, hurda, hizmet) ve e-belgeye gönderimi.
- **Önerim:** (P3) Pilotta ZTO finans "Borç/Alacak belgesi" bu işi görür; yasal e-belge gerekince yapılır.
- **Sorular:**
  1. Sefer dışı satış faturası (araç, hurda, kira) ne sıklıkta kesiliyor? Varsayılan: ayda birkaç tane; P3 kalır.
- **Cevap:**
- **Öncelik:p3**

### 6.15 — Gönderimin güvenli sırası (durum: yapılmadı)
- **Ne:** önce "beklemede" kaydı, sonra entegratör çağrısı; başarısız olanın yeniden denenmesi; belirsiz kalanın sorgulanması.
- **Önerim:** (P2) 6.1 ile birlikte; çift gönderimi ve kaybolan belgeyi önler.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik: p3**

### 6.16 — Şirket e-belge ayarı tamamlayıcıları (durum: yapılmadı)
- **Ne:** bağlantıyı sına, mükellef sorgusu, ayrı e-Arşiv serisi, yıllık numara sıfırlama, kimlik hatası uyarısı.
- **Önerim:** (P2) 6.1 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 6.17 — e-Belge işlem günlüğü ve takip panosu (durum: yapılmadı)
- **Ne:** her entegratör çağrısının kaydı (kimlik bilgisi yazılmadan) ve sayaçlı takip ekranı.
- **Önerim:** (P2) Destek için şart; "fatura neden gitmedi" sorusunun yanıtı burada.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 6.18 — Alış tarafında tekillik ve eşleşme (durum: yapılmadı)
- **Ne:** aynı gelen faturanın iki kez işlenmemesi; elle girilmiş alış faturasının gelen e-faturayla eşleşmesi.
- **Önerim:** (P2) 6.4 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 6.19 — Borç/Alacak belgesinin e-belgeye bağlanması (durum: yapılmadı)
- **Ne:** ZTO finanstaki "Satış Faturası, e-Fatura, e-Arşiv" belge türlerinin şirket serisine ve gönderime bağlanması; mükerrer kayıt uyarısı.
- **Önerim:** (P3) 6.14 ile aynı ihtiyacı karşılar; ikisinden biri yeter. Önce 6.14 kararı.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 6.20 — Kur farkı faturası (durum: yapılmadı)
- **Ne:** Kur Farkı Raporu'ndaki belgeden KDV'li e-Fatura/e-Arşiv üretimi.
- **Önerim:** (P3) Mali müşavir "kur farkı faturası kesiyoruz" derse yapılır (bkz. G-9); demezse X.
- **Sorular:** Soru yok — müşavir yanıtına bağlı.
- **Cevap:**
- **Öncelik:p3**

### 6.21 — Gelen e-faturanın masraf ya da araç giderine dönüşmesi (durum: yapılmadı)
- **Ne:** gelen yakıt, servis, bakım faturasının alış faturası yerine doğrudan araç giderine işlenmesi.
- **Önerim:** (P2) Paket 4b'deki masraf girişi ve mükerrer fiş denetimiyle birleşir; yakıtta çift kaydı önler (7.22 tek kaynak kuralı).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 6.22 — Eski fatura numara sayaçlarının kaldırılması (durum: yapılmadı)
- **Ne:** kullanılmayan iki numara sayacının silinmesi.
- **Önerim:** (P3) 6.7 ile tek göç.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

---

## DA-7 — Araç ve şoför izlenebilirliği

**Amaç:** bir aracın ve bir şoförün tüm hareketlerini (sefer, yakıt, bakım, masraf, ceza, avans) tek yerde görmek (müşteri maddesi 1 ve 2).
**Durum:** 23 satırın tamamı işaretsiz. Paket 4b bu fazın bir kısmına dokunuyor: araç + sürücü + sefer bağlı masraf girişi, "sürücü ödedi", fiş no ve mükerrer fiş denetimi, sürücü çekmecesinde seferler/masraflar/ekstre sekmeleri, araç maliyetinde çift sayımın giderilmesi. **Biten satırlar:** yok.

### 7.1 — Araç dökümü (durum: yapılmadı)
- **Ne:** bir aracın sefer, yakıt, bakım, masraf, geçiş ve zimmetinin tek kronolojik listesi; başlıkta özet (km, litre, L/100 km, TL/km).
- **Önerim:** (P2) Araç çekmecesine "Döküm" sekmesi; tür süzgeci ve tarih aralığı. Dorse seçilince aynı ekran dorse için çalışır.
- **Sorular:**
  1. Dökümde gelir (navlun) de görünsün ve başlıkta net kâr yazsın mı? Varsayılan: evet; gelir ayrı sütunda.
- **Cevap:**
- **Öncelik:p1**

### 7.2 — Araca göre sefer listesi ve araç × sürücü kırılımı (durum: yapılmadı)
- **Ne:** bir aracın seferleri ve "bu aracı kullanan sürücüler" özeti.
- **Önerim:** (P2) Sefer listesi araç süzgeciyle zaten çalışıyor; araç çekmecesine bağlantı ve sürücü kırılımı eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: aynı aracı seferleri listelenirken sürücü yakıt tüketim ortalaması da olacak**
- **Öncelik:p1**

### 7.3 — Sefer başına yakıt (durum: yapılmadı — masrafa sefer bağlama Paket 4b'de yapılıyor)
- **Ne:** sefer satırında litre ve tutar; kapanmış sefere sonradan gelen yakıt; sefer L/100 km; bir deponun seferlere km oranında paylaştırılması (karar 32).
- **Önerim:** (P2) 4b'den sonra kalan: paylaştırma hesabı ve sefer satırında litre/tüketim gösterimi.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: **
- **Öncelik:p1**

### 7.4 — Ortalama yakıt fiyatı ve araç maliyetine sefer giderleri (durum: yapılmadı — araç maliyetinde sefer giderlerinin sayılması Paket 4b'de yapılıyor)
- **Ne:** ortalama TL/L, yalnız yakıt TL/km.
- **Önerim:** (P2) 4b'den sonra kalan iki gösterge; 7.1 başlığına ve araç raporuna eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 7.5 — Araç detayında giderler bölümü (durum: yapılmadı)
- **Ne:** araç çekmecesinde o aracın tüm giderleri; gider ekranında araç süzgeci.
- **Önerim:** (P2) 7.1 dökümünün "yalnız giderler" görünümü olarak; ayrı ekran açılmaz.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 7.6 — Şoför dökümü (durum: yapılmadı — sürücü çekmecesinde seferler, masraflar ve ekstre sekmeleri Paket 4b'de yapılıyor)
- **Ne:** sürücünün sefer, masraf, avans, harcırah ve priminin tek listesi.
- **Önerim:** (P2) 4b'den sonra kalan: üç sekmeyi tek kronolojik "Döküm"de birleştirmek ve Excel çıktısı.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 7.7 — Sürücü başına km, yakıt ve masraf ortalaması (durum: yapılmadı)
- **Ne:** sürücünün toplam/ortalama km'si, ona atfedilen yakıt tüketimi, sefer başına ortalama masraf.
- **Önerim:** (P2) Sefer dışı yakıt, o tarihteki sabit sürücüye yazılır. Sürücü listesine sütun, 7.6 başlığına özet.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: sürücüye yazılmaz. sefer dışı yakıt mantığı hatalı.**
- **Öncelik:p1**

### 7.8 — Ceza ve hasar/kaza kaydı (durum: yapılmadı — ceza masraf türü ve sürücü payı Paket 4b'de yapılıyor)
- **Ne:** olay kaydı: tür, tarih, yer, araç, sürücü, tutar, indirimli ödeme son günü, ödendi mi; sürücüye yansıtma (karar 23).
- **Önerim:** (P2) 4b'deki masraf + pay yapısının üstüne "olay" bilgileri eklenir; ayrı bir finans yolu açılmaz. HGS kaçak geçiş cezası aynı kaydın bir türüdür.
- **Sorular:**
  1. Ceza/hasar kaydında araç ve sürücü birlikte zorunlu mu? Varsayılan: araç zorunlu; sürücü o tarihteki eşlemeden önerilir ve değiştirilebilir.
- **Cevap: evet şürücüde araç ile bilikte cezaya bağlanır ve değiştirilebilir. **
- **Öncelik: p1**

### 7.9 — Bakım planı, servis geçmişi, lastik envanteri (durum: yapılmadı)
- **Ne:** süre/km'ye göre bakım hatırlatması, servis geçmişi; lastiklerin seri no ve pozisyonla takibi.
- **Önerim:** Bakım planı ve servis geçmişi (P2); lastik envanteri (P3, 7.19 stoğa bağlı).
- **Sorular:**
  1. Lastikleri tek tek (seri no, pozisyon, diş derinliği) takip etmek istiyor musunuz? Varsayılan: şimdilik hayır; lastik yalnız gider kaydı olarak kalır.
- **Cevap: şimdilik gider. ancak yeni lastik alımı ve araca tanımlaması yapılabilir. bu sayede kaç km yok kat ettiği hesabı yapılır. araç durumlarında lastik kullanım km yazar. **
- **Öncelik: p1**

### 7.10 — Dökümlerin Excel/PDF çıktısı (durum: yapılmadı)
- **Ne:** araç ve şoför dökümü ile maliyet ve yakıt raporlarının dışa aktarımı.
- **Önerim:** (P2) 7.1 ve 7.6 ile birlikte; hazır istemci tarafı Excel üreticisi kullanılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 7.11 — Boş km ve bekleme süresi (durum: yapılmadı)
- **Ne:** yüksüz gidilen km ve yükleme/boşaltmada bekleme süresinin kaydı.
- **Önerim:** (P3) 7.16 ile tek iş; bekleme süresi DA-5 konum verisi gelince kendiliğinden hesaplanabilir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 7.12 — Belge satırına dosya ve belge takip çizelgesi (durum: yapılmadı)
- **Ne:** belge satırına dosya ekleme, "x gün kaldı" gösterimi, eksik zorunlu belge işareti; araç × belge türü çizelgesi.
- **Önerim:** (P2) Paket 4b Filo Özet'e eksik belge kartlarını ekliyor; çizelge onun ayrıntı ekranı olur.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 7.13 — Poliçe, MTV ve yıllık giderin aylara dağıtımı (durum: yapılmadı)
- **Ne:** sigorta/kasko/MTV kaydında poliçe bilgisi; kayıtla belge bitişinin güncellenmesi; yıllık giderin aylara dağıtılması (DA-R kararı 6).
- **Önerim:** (P2) Araç kârlılığının doğru çıkması için gerekli; dağıtım kuralı kararlı.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 7.14 — Bakım kaydında garanti ve parça satırları (durum: yapılmadı)
- **Ne:** bakım/onarım kaydında parça satırları ve garanti bitişi.
- **Önerim:** (P3) 7.9 servis geçmişinin ayrıntısı.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:garanti bitişi 1 yıl seçili gelir eklemeyi yapan kişi düzenler. iki bakım arası kaç km olduğu vs bilgisi hesaplanır sonraki bakım km yazılır. **
- **Öncelik:p1**

### 7.15 — Birleşik araç kârlılık raporu (durum: yapılmadı)
- **Ne:** araç başına gelir, gider türü sütunları, L/100 km ve net kâr.
- **Önerim:** (P2) R.24 olarak yazılır; 7.13 ve 9.6 geldikçe sütunlar dolar.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik: p1**

### 7.16 — Dönüş durumu ve boş dönüş oranı (durum: yapılmadı)
- **Ne:** seferin dönüşünün boş mu yüklü mü olduğu ve dönüş seferine bağlantı; araç bazında boş dönüş oranı.
- **Önerim:** (P3) Sefere tek alan + dönüş seferi bağlantısı.
- **Sorular:**
  1. Boş dönüş takibi sizin için öncelikli mi? Varsayılan: hayır; P3 kalır.
- **Cevap:**
- **Öncelik:p2**

### 7.17 — Sefer, tonaj ve akaryakıt raporları (durum: yapılmadı)
- **Ne:** rota-yük listesi, gönderici/alıcı tonajı, sürücü kırılımlı kârlılık, akaryakıt alım raporu, tedarikçi ekstresinde plaka.
- **Önerim:** (P2) DA-R'deki R.10, R.12, R.31 olarak yazılır; ayrı ekran açılmaz.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik: p1**

### 7.18 — Ana panoya grafikler (durum: yapılmadı)
- **Ne:** aylık kâr-zarar, 6 aylık ciro, gelir dağılımı, net kâr %, doluluk %.
- **Önerim:** (P3) Rakamlar doğrulandıktan (1.6, 1.35) sonra; yanlış rakamın grafiği güveni zedeler.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 7.19 — Firma stoğu (durum: yapılmadı)
- **Ne:** yedek parça, lastik, yağ ve sarf için stok kartı, giriş-çıkış, en az stok uyarısı.
- **Önerim:** (P3) Firma kendi deposunda parça tutuyorsa yapılır.
- **Sorular:**
  1. Firma kendi yedek parça/lastik/yağ stoğunu tutuyor mu? Varsayılan: hayır (X); tutuyorsa P3.
- **Cevap: tutuyor olabilir. devreye alma esnasında listesi istenilir ve kullanıldıkça araçlara ejkleme yapılır.**
- **Öncelik:p2**

### 7.20 — Arıza ve duruş kaydı (durum: yapılmadı)
- **Ne:** arıza zamanı, türü, yolda/tesiste, servise giriş-çıkış, duruş süresi, etkilenen sefer.
- **Önerim:** (P3) Elle giriş; 7.9 servis geçmişiyle aynı ekranda.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 7.21 — Kısmi dolum işareti ve tüketim eşiği (durum: yapılmadı)
- **Ne:** yakıt alımında "depo dolmadı" işareti; anormal tüketim eşiğinin (bugün sabit %25) firma ayarı olması.
- **Önerim:** (P2) Küçük iş; yanlış "anormal tüketim" uyarılarını azaltır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:araçların depo kapasiteleri tanımlanır. alınan yakıt yazıldığı zaman daha iyi sonuç çıkar.**
- **Öncelik:p1 **

### 7.22 — Yakıt ödeme şekli (durum: yapılmadı — "tedarikçi / kasa-banka / sürücü ödedi", fiş no ve mükerrer fiş denetimi Paket 4b'de yapılıyor)
- **Ne:** yakıtta UTTS, yakıt kartı ve anlaşmalı istasyon ödeme şekilleri; "şirket ödedi" yakıt girişi ile ödeme arasındaki karşılaştırma uyarısı (karar 20, 33).
- **Önerim:** (P2) 4b'den sonra kalan: UTTS (yalnız tüketim kaydı), anlaşmalı istasyon carisi (7.23) ve "yapılması gereken ödemeler" uyarısı. Yakıt kartı, sağlayıcı dosyası gelince (13.5).
- **Sorular:**
  1. Pilotta yakıt alımları sisteme girilecek mi? Varsayılan: evet; UTTS ve istasyon seçenekleri pilotun ilk haftasında eklenir.
- **Cevap: şimdilik sürücüden bilgi alınır ve araca yakıt miktarı yazılır. ödeme bilgisi hesaptan cariye borç veya sürücü nakit ödedi sürücüye alacak yazılır. /advisor fable **
- **Öncelik:p1**

### 7.23 — Anlaşmalı istasyon tanımı (durum: yapılmadı)
- **Ne:** istasyon kartı (ad, marka, il/ilçe, bağlı tedarikçi carisi, anlaşma notu); yakıt girişinde aramalı liste.
- **Önerim:** (P2) 7.22 ile tek iş.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik: p1**

---

## DA-8 — Zimmet

**Amaç:** araca ve sürücüye verilen demirbaşların kaydı, iadesi, devri ve tutanağı (müşteri maddesi 3; karar 1, 21, 22).
**Durum:** 8 satırın tamamı yapılmadı; bugün zimmet kaydı yok. **Biten satırlar:** yok.

### 8.1 — Demirbaş kartı (durum: yapılmadı)
- **Ne:** kalem tanımı: ad, kategori, seri no ya da adet, değer, sahibi şirket, süreli kalemde bitiş tarihi.
- **Önerim:** (P3) Hem seri numaralı (telefon, takograf kartı) hem adetli (spanzet, takoz) kalem desteklenir. Değer yalnız kayıp bedeli için tutulur; amortisman hesaplanmaz.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 8.2 — Zimmet verme (durum: yapılmadı)
- **Ne:** araca ya da doğrudan sürücüye zimmet; araca verirken sürücü isteğe bağlı seçilir (karar 21).
- **Önerim:** (P3) Araç ve sürücü çekmecesinden "Zimmet ver". Dorse üzerindeki kalemler (branda, spanzet) dorseye zimmetlenir, sürücü yine isteğe bağlıdır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 8.3 — İade, kayıp, hurda (durum: yapılmadı)
- **Ne:** zimmetin kapanış türleri; kayıt silinmez.
- **Önerim:** (P3) 8.2 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: gorsel dokuman yükleme alanı olmalı stoktan düşmeli.sürücü araç içinde bu veri görünmeli. açıklaması yazmalı.**
- **Öncelik:p1**

### 8.4 — Devir-teslim (durum: yapılmadı)
- **Ne:** aracın sabit sürücüsü değişince açık kalemlerin yeni sürücüye tek işlemde devri ve tutanağı.
- **Önerim:** (P3) Yalnız sabit sürücü değişiminde öneri çıkar; tek seferlik geçici sürücüde devir istenmez.
- **Sorular:**
  1. Tek sefer için başka şoför çıktığında devir-teslim istensin mi? Varsayılan: hayır.
- **Cevap:**
- **Öncelik:p3**

### 8.5 — Zimmet listesi, tutanak PDF'i (durum: yapılmadı)
- **Ne:** süzgeçli zimmet listesi; araç ve sürücü çekmecesinde zimmet bölümü; zimmet ve devir tutanağı PDF'i (karar 22).
- **Önerim:** (P3) Liste ilkesine göre tek ekran; tutanak sürücünün "Hesabım" sayfasında da görünür.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 8.6 — Kayıp/hasar bedelinin sürücüye yazılması (durum: yapılmadı)
- **Ne:** kayıp kalemin bedelinin kısmen ya da tamamen sürücü carisine borç yazılması (karar 18, 23).
- **Önerim:** (P3) Paket 4b'deki "sürücü payı" yolu kullanılır; ayrı finans kodu yazılmaz.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: borç yazılmaya bilir. görmezden gelinebilir . ancak araç sürücü içinde bu satır kesinti miktarı ile  **
- **Öncelik:p2**

### 8.7 — Süreli kalem hatırlatması (durum: yapılmadı)
- **Ne:** yangın tüpü dolumu, takograf kartı geçerliliği gibi tarihli kalemler için hatırlatma.
- **Önerim:** (P3) Mevcut belge hatırlatma işine eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik: p2 **

### 8.8 — Mevcut zimmetlerin içe aktarımı (durum: yapılmadı)
- **Ne:** bugünkü zimmetlerin Excel'den yüklenmesi.
- **Önerim:** (P3) Filo içe aktarma kalıbıyla; yalnız firma elinde düzenli liste varsa.
- **Sorular:**
  1. Firmanın elinde mevcut zimmet listesi (Excel) var mı? Varsayılan: yok; zimmetler modül açılınca elle girilir, içe aktarma yazılmaz.
- **Cevap: şimdilik elle ekelenebilir. **
- **Öncelik: p23 **

---

## DA-9 — Sürücü finansı

**Amaç:** sürücü maaşı (resmi + elden iki net tutar), avans, harcırah, prim, kesinti ve sürücü borcunun tek düzende tutulması (karar 15–18, 30, 34–40).
**Durum:** 28 satırdan 8'i karar 15 ile sonraya bırakıldı (9.7, 9.15, 9.16, 9.17, 9.18, 9.20, 9.21, 9.22 — birim olarak yazılmadı, bkz. bölüm 4.2). Kalan 20 satır işaretsiz. Paket 4b bu fazın ön dilimini yapıyor: avans talebi ve onayı, tahakkuklu "basit ödeme" (maaş/prim/harcırah), asgari izin talebi, sürücü payı, "Hesabım" sayfasının ilk dilimi. **Biten satırlar:** yok.

**Önerdiğim iç sıra:** 9.12 → 9.14 → 9.4 → 9.8 (+9.28, 9.3) → 9.1 mahsup → 9.2 → 9.25 → 9.27 kalan → 9.23; sonra 9.5, 9.6, 9.10, 9.11, 9.19, 9.13, 9.9, 9.24.

### 9.1 — Avans (durum: yapılmadı — talep, onay, tutar eşiği ve tür ayrımı Paket 4b'de yapılıyor)
- **Ne:** sefer avansının sefer kapanışında masrafla mahsubu; kalan ve maaş avansının elden maaştan düşmesi (karar 18, 30).
- **Önerim:** (P2) 4b'den sonra kalan: mahsup eşleşmesi ve avans listesinde "açık kalan" sütunu. Mahsup yeni defter satırı yazmaz, yalnız eşleşme kaydıdır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik: p1**

### 9.2 — Harcırah tarifesi (durum: yapılmadı)
- **Ne:** gün başı ve sefer başı, yurt içi ve yurt dışı tarifeler; otomatik hesap, elle düzeltme (karar 17, 36).
- **Önerim:** (P2) Tarife tanım ekranı; sefer teslim edilince öneri hesaplanır, onaylanınca sürücü carisine alacak yazılır.
- **Sorular:**
  1. Harcırah ne zaman ödenir? Varsayılan: hak ediş sefer tesliminde cariye yazılır; ödeme her an yapılabilir, sefer avansıyla mahsup edilir.
  2. Yurt dışı harcırah dövizle mi tanımlansın? Varsayılan: evet (EUR); ödeme günü kuruyla TL karşılığı.
- **Cevap: dolar zto finanstaki ödeme ekranı kullanılır ve çapraz kur alaı var. belki ruble de yazılabilir.  **
- **Öncelik: p1**

### 9.3 — Sefer primi (durum: yapılmadı — "prim" türlü basit ödeme Paket 4b'de yapılıyor)
- **Ne:** her ödemede prim satırının tutarla eklenebilmesi; aynı sefer/dönem için ikinci primde uyarı (karar 17).
- **Önerim:** (P2) 4b'den sonra kalan: maaş ödeme ekranında (9.8) prim satırı ve mükerrer uyarısı.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik: p1**

### 9.4 — Maaş tanımı (durum: yapılmadı)
- **Ne:** personel kartında geçerlilik tarihli iki tutar: resmi ve elden aylık net (karar 15, 16); elden tutar girilirken açık sürücü borcu bilgisi.
- **Önerim:** (P2) 9.12 ve 9.14'ten hemen sonra. Sürücü listesinden toplu giriş (tablo halinde) ile 75 sürücü tek ekranda tanımlanır.
- **Sorular:**
  1. Ekranlarda ve çıktılarda hangi sözcükler görünsün? Varsayılan: "Ana ödeme / Ek ödeme" (sizin ifadeniz); "resmi / elden" sözcükleri ekranda geçmez.
- **Cevap: sayfada dinamik filtreleme olmalı**
- **Öncelik: p1 **

### 9.5 — Maaş performansı raporu (durum: yapılmadı)
- **Ne:** sürücü başına sefer, km, ciro, kâr ile maaş + prim + harcırahın yan yana gösterimi.
- **Önerim:** (P3) En az bir aylık 9.8 verisi birikince; R.41 olarak yazılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik: p2**

### 9.6 — Öz filo kârlılığına sürücü ücreti, bakım payı, amortisman (durum: yapılmadı)
- **Ne:** araç ve sefer kârına sürücü maaşının, bakım payının ve amortismanın girmesi.
- **Önerim:** (P3) Sürücü ücreti 9.8'den, bakım 7.13 dağıtımından gelir. Amortisman yönetim raporu içindir, muhasebe kaydı değildir.
- **Sorular:**
  1. Araç amortismanı nasıl hesaplansın? Varsayılan: alış bedeli ÷ 5 yıl, eşit aylık pay; araç kartından değiştirilebilir.
- **Cevap:**
- **Öncelik: p3**

### 9.8 — Aylık maaş tahakkuku ve ödemesi (durum: yapılmadı — tek tek tahakkuklu basit ödeme Paket 4b'de yapılıyor)
- **Ne:** her ay tüm personel için resmi ve elden tutarın önerilmesi, o ay için değiştirilebilmesi; ödeme ekranında izin kesintisi, avans ve borç mahsubu, prim satırları; "resmi ödendi, elden kaldı" durumu.
- **Önerim:** (P2) DA-9'un asıl işi. Kabul örneği 02'deki "Mehmet Ali" hesabıdır (26.000 TL). Bu ekran gelince 4b'deki basit ödemenin maaş türleri kapatılır; eski kayıtlar olduğu gibi kalır.
- **Sorular:**
  1. Maaş hangi tarihle tahakkuk etsin? Varsayılan: ayın son günü; ödeme tarihi serbest.
- **Cevap: maaş hesapla butonu ile tarih seçimi ile ve personellerin yanındaki chekbox ile seçili personellerin + tümünü seç butonu ve gönder.**
- **Öncelik: p1**

### 9.9 — Sürekli kesinti bilgi kaydı (durum: yapılmadı)
- **Ne:** icra, nafaka, BES gibi kesintilerin yalnız bilgi olarak tutulması (tür, aylık tutar, dosya no). Hesap sonraya (karar 15).
- **Önerim:** (P3) Personel kartına bir sekme; hesaba girmez.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik: p3**

### 9.10 — Aylık puantaj (durum: yapılmadı)
- **Ne:** günlük kodlarla (çalıştı, izin, rapor, seferde) puantaj; Excel dökümü.
- **Önerim:** (P3) İzin ve devamsızlık kaydı 9.28 kesintisi için yeterli; tam puantaj müşavir isterse.
- **Sorular:**
  1. Mali müşavire her ay puantaj çıktısı veriliyor mu? Varsayılan: hayır; P3 kalır.
- **Cevap:**
- **Öncelik:p3**

### 9.11 — İzin yönetimi (durum: yapılmadı — asgari izin talebi ve onayı Paket 4b'de yapılıyor)
- **Ne:** gün hesabı (pazar ve resmi tatil düşülür), kıdeme göre yıllık izin hakkı ve bakiye; onaylı iznin atamayı engellemesi.
- **Önerim:** (P3) 4b'den sonra kalan: hak ve bakiye hesabı. 4b'de izinle çakışan atama engel değil uyarıdır; öyle kalması önerilir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: bunlar sonra müşeri ile görüşülerek yanıtlanacak. muhtemelen izin yok. işe gelmediği günler ücretli izin olarak yazılır.**
- **Öncelik: p3**

### 9.12 — Personel kartı (durum: yapılmadı)
- **Ne:** ofis personeli dahil tek personel kartı; TCKN, IBAN ve adres şifreli; sürücü kimlik ve ücret alanları bu karta bağlanır.
- **Önerim:** (P2) DA-9'un ilk işi; 7.8 ve 8.6'nın da ön koşulu. 0.17 (ayrı anahtar) bundan önce.
- **Sorular:**
  1. Ofis personelinin maaşı da bu sistemden ödenecek mi? Varsayılan: evet; personel kartı herkes için açılır.
- **Cevap: evet**
- **Öncelik: p1**

### 9.13 — İstihdam dönemi (durum: yapılmadı)
- **Ne:** şirket, iş yeri, departman, giriş/çıkış tarihi ve çıkış nedeni; farklı şirkette eşzamanlı istihdam.
- **Önerim:** (P3) İlk sürümde personel kartında giriş/çıkış tarihi yeter; dönem tablosu yasal bordro istenirse.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 9.14 — Sürücü–personel bağı (durum: yapılmadı)
- **Ne:** her sürücünün bir personel kartına ve şirkete bağlı tek personel carisine bağlanması; mevcut sürücülerden personel üretimi.
- **Önerim:** (P2) 9.12 ile tek iş; 2.11'i de kapatır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 9.19 — Taksitli maaş avansı (durum: yapılmadı)
- **Ne:** maaş avansının aylara bölünüp her ay elden parçadan mahsup önerilmesi.
- **Önerim:** (P3) 9.8 mahsup önerisinin üstüne taksit planı.
- **Sorular:**
  1. Taksitli maaş avansı veriliyor mu? Varsayılan: nadiren; P3 kalır.
- **Cevap:**
- **Öncelik:p3**

### 9.23 — İK ve maaş izinleri (durum: yapılmadı)
- **Ne:** personel ve maaş verisini görme/yönetme izinleri; elden tutarı görme izni (finans ve yönetici, karar 34); izinsiz kullanıcıda tutar yerine `***`.
- **Önerim:** (P2) 9.4 ile birlikte; maaş verisi girilmeden önce izin hazır olmalı.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: bu en önemlilerden muhtemelen maaş alanını tamamı tüm personele gösterilmez. sadece patron ana admin gibi . maaş ile ilgili sayfalarda mutlaka süper rol benzeri bir alan olmalı.**
- **Öncelik: p1**

### 9.24 — Personel panosu (durum: yapılmadı)
- **Ne:** aktif, izinde, açık avans, açık sürücü borcu ve son ödeme özetleri. Brüt-net hesaplayıcı sonraya (karar 15).
- **Önerim:** (P3) Paket 4b'deki sürücü listesi çipleri (yolda, müsait, izinde, bekleyen talep) günlük ihtiyacı karşılıyor.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: önemli devreye alma esnasında müsayit personeller mutlaka görünmeli.**
- **Öncelik:p2**

### 9.25 — Sürücü cari kartında özet kartlar (durum: yapılmadı)
- **Ne:** seçili aralıkta (varsayılan son 3 ay) toplam maaş, harcırah, prim, kalan maaş (resmi/elden ayrı), yapılan ödeme, açık avans, açık borç (karar 16, 17).
- **Önerim:** (P2) 9.8'den hemen sonra; kartlar ekstreyi süzer. Sürücü çekmecesinin "Ekstre" sekmesinin üstüne.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 9.26 — "Sürücüye yaz" (durum: yapılmadı — masraflarda sürücü payı Paket 4b'de yapılıyor)
- **Ne:** kaza/hasar ve zimmet kaybı formlarından sürücüye kısmi tutar yazılması (karar 23, 35).
- **Önerim:** (P2) 4b'den sonra kalan iki giriş noktası 7.8 (ceza/hasar) ve 8.6 (zimmet) ile gelir; aynı pay yapısını kullanır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik: p1**

### 9.27 — Sürücünün "Hesabım" sayfası (durum: yapılmadı — özet, seferlerim, avanslarım, izinlerim ve şifre değişimi Paket 4b'de yapılıyor)
- **Ne:** sürücünün kendi maaşını (ödenen/kalan), kesinti, harcırah, prim, açık borç ve zimmetini görmesi (karar 34, 38).
- **Önerim:** (P2) 4b'den sonra kalan sekmeler: "Kazançlarım" (9.8 ve 9.25 gelince) ve "Zimmetim" (DA-8 gelince).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: aynı zamanda bu sayfada geçmiş ve kendisi ile ilgili planlanan seferleri gideceği adresi de görmeli. **
- **Öncelik:p1**

### 9.28 — İzin kesintisi (durum: yapılmadı — izin türü ücretli/ücretsiz Paket 4b'de tutuluyor)
- **Ne:** ücretsiz izin ve gelinmeyen günden kesinti: gün × (resmi + elden) ÷ 30; elden parçadan düşer, eldeni aşan kısım borç olarak devreder (karar 39, 40).
- **Önerim:** (P2) 9.8 ödeme ekranının bir satırı olarak; ayrı ekran yok.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

---

## DA-10 — Sürücü uygulaması (PWA)

**Amaç:** sürücü işlemlerinin tamamının telefondaki PWA'dan yapılması. Yalnız PWA; mağaza uygulaması yapılmaz (karar 8). Web sürümü tamamlandıktan sonra başlar.
**Durum:** 19 satırın tamamı yapılmadı. Mevcut sürücü uygulaması (sefer durumu, imza ve fotoğrafla teslim, masraf girişi) çalışmaya devam ediyor. Paket 4b sürücüye telefondan açılan web "Hesabım" sayfasını veriyor (avans ve izin talebi dahil); PWA ekranları aynı uçlara DA-10'da bağlanacak. **Biten satırlar:** yok.

### 10.1 — PWA altyapısı (durum: yapılmadı)
- **Ne:** ikonlar, iOS ana ekran ayarları, uygulamanın çevrimdışı açılması, güncelleme akışı, kuyrukta takılan işlemin atlanabilmesi.
- **Önerim:** (P3) DA-10'un ilk işi; gerçek cihaz denemesi (10.2) bunun ardından.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.2 — Gerçek cihaz denemesi (durum: yapılmadı)
- **Ne:** iOS ve Android'de kurulum, kamera, parmakla imza, çevrimdışı teslim denemesi (karar 25).
- **Önerim:** (P3) En az bir eski Android ve bir iPhone ile; bulgular 10.1'e geri döner.
- **Sorular:**
  1. Desteklenecek en eski telefon sürümü ne olsun? Varsayılan: iOS 16.4 ve Android 10; daha eski cihazda bildirim çalışmaz, diğer işler çalışır.
- **Cevap:**
- **Öncelik:p3**

### 10.3 — Sürücü hesabı (durum: yapılmadı — yöneticinin şifre tanımlaması Paket 4'te geldi)
- **Ne:** filo yöneticisinin sürücü hesabı açabilmesi, toplu hesap açma, sürücü rolünün yalnız sürücü alanına kilitlenmesi.
- **Önerim:** (P3) Sürücü listesinden "hesap aç" (tekli ve seçililere toplu). Sürücüde 2FA kapalı, oturum 30 gün kalır.
- **Sorular:**
  1. Sürücü hesabını Patron dışında kim açabilsin? Varsayılan: Filo yöneticisi de.
- **Cevap:**
- **Öncelik:p3**

### 10.4 — Seferlerim (durum: yapılmadı — web "Hesabım"da geçmiş ve gelecek seferler Paket 4b'de yapılıyor)
- **Ne:** PWA'da atanmış gelecek seferler ve geçmiş seferler; adres, irtibat, dorse, sefer notu.
- **Önerim:** (P3) 4b'deki uçların mobil ekranı. Kesinleşmemiş sefer "kesinleşmedi" etiketiyle görünür; sürücüden "gördüm" onayı istenmez.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.5 — Avans (durum: yapılmadı — talep, onay ve ofis ekranı Paket 4b'de yapılıyor)
- **Ne:** PWA'da avans bakiyesi, hareketler ve talep ekranı.
- **Önerim:** (P3) 4b'den sonra kalan yalnız PWA ekranı; uçlar hazır olacak.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.6 — Kazançlarım (durum: yapılmadı)
- **Ne:** maaş (ödenen/kalan), harcırah, prim, avans ve açık borcun sürücü görünümü; puan gösterilmez (karar 28).
- **Önerim:** (P3) 9.27'nin mobil düzeni; maaş verisi telefonda çevrimdışı saklanmaz.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.7 — Zimmetim (durum: yapılmadı)
- **Ne:** sürücünün adına kayıtlı kalemler ve tutanak PDF'i; teslim alma onayı (karar 21, 22).
- **Önerim:** (P3) DA-8'den sonra. Asıl belge indirilen PDF'tir; uygulamadaki onay tek dokunuşluk "teslim aldım" kaydıdır.
- **Sorular:**
  1. Sürücü zimmeti uygulamadan "teslim aldım" diye onaylasın mı? Varsayılan: evet, imzasız tek dokunuş; ıslak imzalı PDF ayrıca saklanır.
- **Cevap:**
- **Öncelik:p3**

### 10.8 — Push bildirimi (durum: yapılmadı)
- **Ne:** uygulama kapalıyken yeni sefer ve avans yanıtı bildirimi; iOS için ana ekrana kurulum yönlendirmesi.
- **Önerim:** (P3) iOS'ta bildirim ancak uygulama ana ekrana kurulursa çalışır; kurmayan sürücüye e-posta yedeği gider.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.9 — Sefer km'si ve yakıtta litre girişi (durum: yapılmadı)
- **Ne:** sürücünün sefer başı/sonu km'sini ve yakıtta litreyi girmesi; operasyon km'sini ezmez (karar 19).
- **Önerim:** (P3) 10.14 ile aynı ekran.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.10 — Mobil düzen ve görsel dil (durum: yapılmadı)
- **Ne:** büyük dokunma hedefleri ve yeni tasarımın sürücü uygulamasına uygulanması.
- **Önerim:** (P3) Sürücü teması Paket 1'de hazırlandı (48 px hedef); ekranlar DA-T T4'ün sürücü kümesiyle birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.11 — Çok dil (durum: yapılmadı)
- **Ne:** sürücü uygulamasının Türkçe dışı dilleri.
- **Önerim:** (X) Yabancı uyruklu sürücü yoksa yapılmaz.
- **Sorular:**
  1. Türkçe bilmeyen sürücünüz var mı? Varsayılan: yok; yapılmaz.
- **Cevap:**
- **Öncelik:p3**

### 10.12 — Seferlerim kartı ve alt gezinme (durum: yapılmadı)
- **Ne:** kartta plaka, ürün, tonaj, il/ilçe; durum süzgeci; alt gezinme çubuğu.
- **Önerim:** (P3) 10.4 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.13 — Açıklama ve tür seçerek belge yükleme (durum: yapılmadı)
- **Ne:** sefere ve durum olayına açıklama; kantar fişi, irsaliye, CMR gibi tür seçerek çoklu fotoğraf; çevrimdışı kuyruk.
- **Önerim:** (P3) 1.22 belge tipleri önce gelmeli.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.14 — Sürücüden yakıt girişi (durum: yapılmadı)
- **Ne:** istasyon, litre, birim fiyat, tutar ve araç; onayda araç yakıt kaydı oluşur.
- **Önerim:** (P3) 7.22/7.23 ve 4b'deki mükerrer fiş denetimi üzerine.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.15 — PWA için sunucu yapılandırması (durum: yapılmadı)
- **Ne:** IIS'te uygulama dosyalarının önbellek ayarı, manifest türü, kamera ve konum izin başlıkları.
- **Önerim:** (P3) 10.2 denemesinden önce; mevcut sürücü uygulaması pilotta kullanılacaksa bu satır P1'e çıkar.
- **Sorular:**
  1. Pilotta sürücüler mevcut sürücü uygulamasını (teslim, masraf) kullanacak mı, yoksa her şeyi ofis mi girecek? Varsayılan: ofis girer; sürücü yalnız web "Hesabım"ı kullanır.
- **Cevap:**
- **Öncelik:p3**

### 10.16 — Ofisin girdiği sürücü verilerinin telefondan girilmesi (durum: yapılmadı)
- **Ne:** durak durumu, sefer km'si, yakıt litresi, belge, puantaj/izin görüntüleme işlerinin sürücünün telefonuna taşınması.
- **Önerim:** (P3) Her parça kendi web karşılığı bittikten sonra eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.17 — Sefer güncellemesi bildirimi (durum: yapılmadı)
- **Ne:** rota, durak, tarih, araç değişikliği ve iptalin sürücüye bildirimle gitmesi.
- **Önerim:** (P3) 10.8 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.18 — Çevrimdışı kuyrukta sıkıştırma ve cihazda güvenlik (durum: yapılmadı)
- **Ne:** fotoğraf sıkıştırma, toplam boyut sınırı; cihazdaki kuyruk ve önbelleğin şifrelenmesi ya da süreli temizlenmesi.
- **Önerim:** (P3) 10.1 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 10.19 — Sürücü olay zamanı denetimi (durum: yapılmadı)
- **Ne:** sürücünün bildirdiği zamanın makul olup olmadığının denetlenmesi; şüpheli zamanın ofiste uyarı olarak görünmesi.
- **Önerim:** (P3) Zamanında teslim puanı (4.5) buna dayandığı için DA-10 içinde erken yapılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

---

## DA-11 — Ödeme onayı ve finans tamamlayıcıları

**Amaç:** ödemelerin onay kuralına bağlanması (müşteri maddesi 9) ve Faz 12'den kalan finans işleri: plan/onay ekranları, kredi, mevduat, nakit akış, rapor düzeltmeleri.
**Durum:** 35 satırdan 1'i sonraya bırakıldı (11.22 kredi kartı, karar 12); kalan 34 satır yapılmadı. **Biten satırlar:** yok.

### 11.1 — Onay kapsamı (durum: yapılmadı)
- **Ne:** hangi ödemelerin onaya düşeceğinin firma ayarı: plan zorunluluğu, tutar eşiği, çek/senetle ödeme, ikinci onay düzeyi.
- **Önerim:** (P2) Sunumdaki "ödemeler onaya gider" sözü. Eşik firma ayarıdır; eşiğin üstündeki doğrudan ödeme, çekle ödeme ve kasa/banka çıkışlı araç gideri onaya düşer. Sürücü avansı aynı kurala Paket 4b'de bağlanıyor.
- **Sorular:**
  1. Kaç onay düzeyi olsun? Varsayılan: tek düzey; ikinci düzey ayarı yazılır ama kapalı başlar.
  2. Eşiğin altındaki ödeme onaysız geçsin mi? Varsayılan: evet.
- **Cevap: patron ve finans rolü onaylasın  ödemenin yanında kimin onayladıpı ve ödeme girişini yaptığı yazması yeterli. 
bence seneryo tüm kullanıcılar örnek olarak şöför için özellikle açıklaması ile birlikte avans masraf vs. girişi yapar. bu finans admin patron tarafından onayda görünür. onaylarlar ve ödenmeyi yaparlar. patron onaylar finans banka üzerinden ödemeyi yapınca dekontunu yükler. yada aynı işlemi patronda zaten yapar. **
- **Öncelik: p1**

### 11.2 — ZTO ödeme onay panosu ve "Tüm Planlar" (durum: yapılmadı)
- **Ne:** ZTO finans menüsünde bugün pasif duran "Tüm Planlar", "Ödeme Onay" ve banka talimatı ekranları (Faz 12.4).
- **Önerim:** (P3) ZTO görünümüyle birebir yazılır. O zamana dek onay MUI "Ödeme Planı" ekranından verilir.
- **Sorular:**
  1. Finans ekibi günlük işini hangi ekranlardan yapacak? Varsayılan: ZTO finans ekranları asıl; MUI finans ekranları yedek. (Yanıt "MUI" ise bu satır X olabilir.)
- **Cevap: MUI finans ekranları şimdilik yedek kalsın basit operasyon gibi roldekiler kullanabilir yada cari hareket izlemesi yapabilir. belki süper role gerek kalmaz.  **
- **Öncelik: p1 **

### 11.3 — Fazla ödeme uyarısı (durum: yapılmadı)
- **Ne:** borçtan fazla ödeme ve eksik fatura tutarı uyarısının tüm ödeme ekranlarında aynı çalışması.
- **Önerim:** (P2) Uyarı kalır, engel olmaz; plan ödemesinde de çıkar.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 11.4 — Tek birleşik nakit akış öngörüsü (durum: yapılmadı)
- **Ne:** fatura, ödeme planı, çek, senet, maaş ve kredinin tek net tutarda toplandığı öngörü. Bugün MUI ve ZTO'da iki ayrı öngörü var.
- **Önerim:** (P3) ZTO Nakit Akış ekranı tek kaynak olur (görünüm değişmez, eksik kalemler eklenir); MUI raporu aynı hesabı okur.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:MUI ekranda krediler filan kalka bilir acelesi yok . mui ekran sadece müşteri carilerini görebilir gibi. şimdilik olduğu gibi kalsın.**
- **Öncelik: p3**

### 11.5 — MUI tahsilatta otomatik fatura eşleştirme (durum: yapılmadı)
- **Ne:** tahsilatın açık faturalara en eski vadeden başlayarak dağıtılması; faturanın "ödendi" olarak kapanması.
- **Önerim:** (P2) ZTO modalındaki mantığın aynısı; yaşlandırma raporu buna göre doğru çıkar.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 11.6 — Kredi ve leasing takibi (durum: yapılmadı)
- **Ne:** kredi/leasing sözleşmesi, taksit planı ve ödemeleri (Faz 12.5).
- **Önerim:** (P3) 11.16–11.18 ile tek paket.
- **Sorular:**
  1. Firmanın araç kredisi ya da leasing sözleşmesi var mı, kaç tane? Varsayılan: var; P3. (Yoksa 11.6, 11.16, 11.17, 11.18 X olur.)
- **Cevap:zto finans tan kontrol et.  (https://zto-factory.com/CreditContracts/Index) **
- **Öncelik:p3**

### 11.7 — Risk limitinin işlem etkisi (durum: yapılmadı)
- **Ne:** müşteri kredi/risk limiti aşılınca işlemin engellenmesi ya da onaya düşmesi.
- **Önerim:** (P3) Engel değil, onay tetiklenir; limit bilgisi yeni sefer formunda görünür.
- **Sorular:**
  1. Limiti aşan müşteriye yeni sefer açılınca ne olsun? Varsayılan: uyarı + yönetici onayı; engel yok.
- **Cevap:**
- **Öncelik:p3**

### 11.8 — Ertelenmiş finans kontrolleri (durum: yapılmadı)
- **Ne:** dönem kilidi (kapatılan aya kayıt girilmemesi), büyük liste performansı, çift sayım riski.
- **Önerim:** (P3) Dönem kilidi ilk ay kapanışından önce (P2 sonu) gerekli olur; kilitli aya düzeltme yalnız açık aya ters kayıtla.
- **Sorular:**
  1. Ay kapanışını kim kilitlesin? Varsayılan: muhasebe rolü kilitler, yalnız Patron açar.
- **Cevap: şimdilik kilitleme olayını yapmasakta olur diye düşünüyorum . çok hakim olduğum bir konu değil**
- **Öncelik: p3**

### 11.9 — Vadeli mevduat (durum: yapılmadı)
- **Ne:** mevduat açma, faiz, stopaj, vade sonu tahsil ve yenileme (Faz 12.6; karar 12 ile gerekli).
- **Önerim:** (P3) İlk sürümde yenileme elle yapılır; otomatik yenileme işi yazılmaz.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: https://zto-factory.com/TimeDeposits/Index incele ama acelesi yok.token tasarrufu yap**
- **Öncelik: p3**

### 11.10 — Cari kartında evrak sekmesi (durum: yapılmadı)
- **Ne:** ZTO cari kartına belge yükleme ve görüntüleme.
- **Önerim:** (P3) Mevcut dosya altyapısıyla; sözleşme ve vergi levhası için.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 11.11 — Cari mutabakat formu (durum: yapılmadı)
- **Ne:** şirket bazlı bakiyeyle mutabakat PDF'i, e-postayla gönderim, yanıtın kaydı. Elden parça dışarıda tutulur (karar 37).
- **Önerim:** (P3) PDF + e-posta; yanıt ofiste elle "mutabık / değil" işaretlenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 11.12 — Kasa/banka hareket raporunda alt toplam (durum: yapılmadı)
- **Ne:** hesap bazlı alt toplam ve genel toplam; PDF ve Excel.
- **Önerim:** (P2) Küçük iş; gün sonu kasa kontrolünde pilotta istenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**
ödeme planları kullanılmayabilir belki X yapılacak ben aşağıya p3 yazıyorum. token tasarrufu yap. 
### 11.13 — Ödeme planı araçları (durum: yapılmadı)
- **Ne:** yoğunluk ısı haritası, plan düzenleme, toplu kaydet, hatırlatmada gün/adet.
- **Önerim:** (P3) 11.2 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 11.14 — Ödeme planının kaynak belgeye kesin bağı (durum: yapılmadı)
- **Ne:** planın hangi belgeden doğduğunun kesin tutulması; kısmi ödenince kalanın yeni plan olması.
- **Önerim:** (P3) 11.2'den önce; Paket 4b'deki taşeron payı "ödenecek − pay" planı da buna dayanır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 11.15 — Maaş tahakkukundan ödeme planı (durum: yapılmadı)
- **Ne:** maaş tahakkukunun (9.8) ödeme planı satırı üretmesi; onay ve nakit akışın bunları görmesi.
- **Önerim:** (P3) 9.8 ve 11.4'ten sonra; şirket ayarıyla açılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: **
- **Öncelik:p3**

### 11.16 — Kredi sözleşmesi ve taksit tabloları (durum: yapılmadı)
- **Ne:** eşit taksit, eşit anapara, balon ve rotatif tabloların vergi ve fonlarla hesaplanması.
- **Önerim:** (P3) Banka ödeme planı örnekleriyle birebir doğrulanır; varsayılan oranlar mali müşavire sorulur (G-9).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 11.17 — Kredinin raporlara bağlanması (durum: yapılmadı)
- **Ne:** kredi borcu ve mevduatın bilanço, hızlı bakiye, nakit akış ve günlük raporda görünmesi.
- **Önerim:** (P3) 11.6 ve 11.9 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 11.18 — Mevcut kredi ve leasing sözleşmelerinin aktarımı (durum: yapılmadı)
- **Ne:** süren sözleşmelerin kalan anapara ve taksitleriyle sisteme alınması.
- **Önerim:** (P3) Sözleşme sayısı azsa elle giriş ekranı yeter; Excel aktarımı yazılmaz.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 11.19 — Taşeron yakıt avansı (durum: yapılmadı)
- **Ne:** taşerona verilen yakıt avansının etaba bağlanması ve hakedişten mahsubu.
- **Önerim:** (P3) Paket 4b'deki taşeron payı (bakiyeden düş) ile aynı mahsup yolunu kullanır.
- **Sorular:**
  1. Taşeronlara yakıt ya da nakit avans veriliyor mu? Varsayılan: ara sıra; P3. (Hiç verilmiyorsa X.)
- **Cevap:**
- **Öncelik:p1**

### 11.20 — Döviz bozum raporunda ağaç görünümü (durum: yapılmadı)
- **Ne:** ZTO'daki ağaç çizimi; pasif düğmenin açılması; ödeme listesinden bozuma geçiş.
- **Önerim:** (P3) ZTO birebirliği; günlük işi engellemez.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 11.21 — TCMB döviz satış kuru (durum: yapılmadı)
- **Ne:** kur tablosuna satış kuru; borç değerlemesinde kullanımı.
- **Önerim:** (P3) Mali müşavirin "alış mı satış mı" yanıtına göre (13.7, G-9).
- **Sorular:** Soru yok — müşavir yanıtına bağlı.
- **Cevap:**
- **Öncelik:p3**

### 11.23 — Teminat senedi (durum: yapılmadı)
- **Ne:** teminat senedinin cariye normal senet gibi işlenmesi; formda "Teminat Durumu" alanı; raporlarda ayrı işaret (karar 10).
- **Önerim:** (P2) Karar verilmiş, küçük iş.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:x**

### 11.24 — Finans raporu düzeltmeleri (durum: yapılmadı)
- **Ne:** konsolide nakit akışta grup içi çek/senedin çift sayılması, 30 günlük giriş/çıkışta açılış ve iç transferin sayılması, şirket adı yerine kimlik görünmesi gibi bilinen hatalar.
- **Önerim:** (P2) Birden çok şirketle çalışacağınız için konsolide rakamlar pilotta yanlış görünür; kısa bir düzeltme turu.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 11.25 — Finans arka uç düzeltmeleri (durum: yapılmadı)
- **Ne:** Türkçe İ/ı karşılaştırması, cari taşıma geri alma tarihi, çek önizlemesinde gereksiz zorunluluk, yavaş kur farkı sorgusu, eşzamanlı istek yanıtı.
- **Önerim:** (P2) 11.24 ile aynı turda.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 11.26 — Finans veri tutarlılığı (durum: yapılmadı)
- **Ne:** etap başına tek etkin taşeron satırı, eşzamanlı onaysız ödemede cari kilidi gibi tutarlılık kuralları.
- **Önerim:** (P2) Paket 4b taşeron satırına pay bağlıyor; "tek etkin satır" kuralı ondan hemen sonra gelmeli.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 11.27 — Faz 12 test borcu (durum: yapılmadı)
- **Ne:** Faz 12'de yazılmadan bırakılan testler (kur, pasif fon, kilitlenme, boş değerler).
- **Önerim:** (P3) 11.24–11.26 düzeltilirken ilgili testler yazılır; kalanı ayrı tur.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 11.28 — Finans ön yüz borcu (durum: yapılmadı)
- **Ne:** MUI ödeme ekranında çek no ve ters çevir düğmesi kuralı, bellek sızıntısı, ölü kod gibi küçük kusurlar.
- **Önerim:** (P3) Paket 4b finans listelerine süzgeç eklerken bir kısmı kapanır; kalanı sonra.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 11.29 — ZTO birebirlik kapanışı (durum: yapılmadı)
- **Ne:** her ZTO finans sayfasının özgün ZTO Fabrika ekranıyla görüntü olarak karşılaştırılması; çıktı biçimleri, sütun genişlikleri, köşe ve dolgu.
- **Önerim:** (P3) Sayfa başına ekran görüntüsü karşılaştırması; farklar listelenir, siz hangilerinin düzeltileceğini seçersiniz.
- **Sorular:**
  1. Karşılaştırma için özgün ZTO Fabrika'nın çalışır bir kopyası (örnek veriyle) kullanılabilir mi? Varsayılan: evet, yerel ZtoFabrika projesi; yoksa bu iş yapılamaz (X).
- **Cevap:hazır tüm repo kontrolü bizde.**
- **Öncelik:p1**

### 11.30 — ZTO cari eksikleri (durum: yapılmadı)
- **Ne:** Son 30 Hareket grafiği, sezon devri öncesi bakiye, ayrıntılı ekstrede indirim ve diğer vergiler, taşınan satırda kaynak cari kodu.
- **Önerim:** (P3) 11.29 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 11.31 — ZTO Müşteri Alacakları ekranı (durum: yapılmadı)
- **Ne:** bugün menüde pasif duran müşteri bazlı alacak, tahsilat ve net ekranı.
- **Önerim:** (P3) Yaşlandırma raporu (R.50) aynı ihtiyacı karşılıyorsa X.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 11.32 — ZTO Masraf Türleri ekranı ve dekont eki (durum: yapılmadı)
- **Ne:** masraf türlerinin ekrandan yönetimi; ödeme/tahsilat kaydına dekont eklenmesi.
- **Önerim:** (P2) Paket 4b yeni masraf türleri (geçiş, ceza, yıkama, otopark) ekliyor; türlerin ekrandan yönetimi onunla birlikte anlam kazanır. Dekont eki P3.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p1**

### 11.33 — Risk limitinin şirketler toplamıyla denetimi (durum: yapılmadı)
- **Ne:** limitin tüm şirketlerinizdeki toplam bakiyeyle karşılaştırılması; gerekirse şirket bazlı limit.
- **Önerim:** (P3) Toplam bakiye üzerinden; 11.7 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 11.34 — Bildirimler (durum: yapılmadı)
- **Ne:** günlük özete çek/senet vadesi ve kredi taksiti; anlık e-postanın avans, zimmet, sefer ataması, e-belge reddi ve belge bitişine yayılması.
- **Önerim:** (P2) Günlük özete vade bölümleri (P2); anlık e-postalar kullanıcı tercihiyle, kapalı başlar (P3).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 11.35 — Cari döviz çevirme belgesi (durum: yapılmadı)
- **Ne:** bir carinin dövizli bakiyesini seçilen kurla başka para birimine çeviren belge (karar 12 ile gerekli).
- **Önerim:** (P3) Uluslararası müşterilerde dövizli bakiye birikince gerekir; iki bacaklı kayıt tek finans motoruyla.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

---

## DA-12 — ZTO Fabrika – ZTO TMS – ZTO-Hal entegrasyonu (Faz 12.11)

**Amaç:** üç uygulamanın tek sözleşmeyle konuşması: fabrikanın sevk kaydı TMS'te talep olur; atanan plaka, konum ve teslim fabrikaya ve hale döner (müşteri maddesi 11, karar 6).
**Durum:** 16 satırın tamamı yapılmadı. Fabrika ve Hal depolarındaki işlerin ayrıntılı planı henüz yazılmadı. **Biten satırlar:** yok.

### 12.1 — Partner tanımı ve kimlik doğrulama (durum: yapılmadı)
- **Ne:** ortak sistem kaydı; kiracı, cari ve şirket eşlemesi; makineler arası güvenli kimlik.
- **Önerim:** (P3) Model baştan çoklu kurulur (bir nakliyeci – birden çok fabrika); ilk canlı tek fabrika ve tek halle yapılır. Ortak kaydı bir şirketinize bağlanır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 12.2 — Gelen taşıma talebi ucu (durum: yapılmadı)
- **Ne:** fabrikadan gelen talebin kabul edilmesi; dış referansla tekrar önleme.
- **Önerim:** (P3) 12.1 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 12.3 — Gelen talep kutusu (durum: yapılmadı)
- **Ne:** taleplerin listelendiği ekran; kabul edilince sefere dönüşme.
- **Önerim:** (P3) Operasyon menüsünde "Gelen talepler"; kabul tek tıkla sefer açar.
- **Sorular:**
  1. Fabrikadan gelen talep kendiliğinden mi sefere dönüşsün, operasyon mu kabul etsin? Varsayılan: operasyon kabul eder; ortak bazında "otomatik kabul" ayarı kapalı başlar.
- **Cevap:**
- **Öncelik:p3**

### 12.4 — Talep güncelleme ve iptalinin sefere yansıması (durum: yapılmadı)
- **Ne:** fabrikanın talebi değiştirmesi ya da iptal etmesinin sefere işlenmesi.
- **Önerim:** (P3) Yola çıkmamış seferde kendiliğinden; yoldaki seferde operasyona onay sorusu olarak.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 12.5 — Giden olay kuyruğu ve imzalı bildirim (durum: yapılmadı)
- **Ne:** TMS'teki olayların ortağa güvenli, yeniden denemeli iletilmesi ve izlenmesi.
- **Önerim:** (P3) 0.15 (zamanlanmış işler) önce.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 12.6 — Giden olaylar (durum: yapılmadı)
- **Ne:** atama (plaka, dorse, sürücü), yola çıkış, teslim ve teslim belgesinin fabrikaya gitmesi.
- **Önerim:** (P3) Taşeronlu seferde taşeron plakası ve şoförü gider (2.12); çok etaplıda yüklemeyi yapan etabın aracı.
- **Sorular:**
  1. Teslimde fabrika ne görsün? Varsayılan: teslim tarihi, teslim alan kişi ve imzalı teslim tutanağı PDF bağlantısı.
- **Cevap:**
- **Öncelik:**

### 12.7 — Konum ve tahmini varışın ortağa sunulması (durum: yapılmadı)
- **Ne:** fabrikanın (ve halin) aracın yerini ve tahmini varışını görmesi.
- **Önerim:** (P3) DA-5'ten sonra; yalnız sefer yüklü/yolda iken.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### 12.8 — Kullanıcısız çağrıda kapsam, denetim ve plan sınırı (durum: yapılmadı)
- **Ne:** ortaktan gelen çağrının doğru şirket/iş yeri kapsamıyla, denetim iziyle ve plan sınırına uyarak çalışması.
- **Önerim:** (P3) 12.2'nin güvenlik koşulu; ayrı yapılmaz.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### 12.9 — ZTO Fabrika tarafı (durum: yapılmadı)
- **Ne:** fabrikada bağlantı ayarı, sevk kaydında TMS durum alanları, talep gönderme, olay alma.
- **Önerim:** (P3) Fabrika deposunda ayrı iş paketi; önce üç taraflı sözleşme belgesi yazılır ve dondurulur.
- **Sorular:**
  1. Navlun fiyatını kim belirler? Varsayılan: TMS kendi tarifesinden fiyatlar; fabrikanın gönderdiği "anlaşılan navlun" bilgi olarak görünür, fark varsa uyarı çıkar.
- **Cevap:**
- **Öncelik:**

### 12.10 — ZTO-Hal tarafı (durum: yapılmadı)
- **Ne:** halin teslim bildirimini alması; kapsamı henüz planlanmadı.
- **Önerim:** (P3) İlk sürümde TMS → Fabrika → Hal zinciri (fabrika zaten hale sevk aracını gönderiyor); TMS–Hal doğrudan bağı ikinci adım.
- **Sorular:**
  1. TMS ile Hal doğrudan mı konuşsun, Fabrika üzerinden mi? Varsayılan: ilk sürümde Fabrika üzerinden.
  2. Halin "teslim aldım" onayı TMS'te teslim kanıtı yerine geçsin mi? Varsayılan: hayır; bilgi olarak eklenir, sürücünün imzalı teslimi asıl kalır.
- **Cevap:**
- **Öncelik:**

### 12.11 — Ortağa tanımlı araç listesi (durum: yapılmadı)
- **Ne:** fabrikaya çalışan araç–dorse–sürücü listesinin ortağa bildirilmesi; fabrikada rozetli süzgeç.
- **Önerim:** (P3) 12.6'dan sonra; kolaylık özelliği.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### 12.12 — Gelen "yükleme tamamlandı" olayı (durum: yapılmadı)
- **Ne:** fabrika yüklemeyi ve tartımı bitirince seferin kendiliğinden "Yüklendi" olması; plaka uyuşmazsa ret.
- **Önerim:** (P3) Ortak ayarıyla açılır; brüt/net kg yük kalemine yazılır.
- **Sorular:**
  1. Fabrika yüklemeyi bitirince sefer kendiliğinden "Yüklendi" olsun mu? Varsayılan: evet.
- **Cevap:**
- **Öncelik:**

### 12.13 — Navlun faturası olayları ve fabrika e-İrsaliyesi (durum: yapılmadı)
- **Ne:** navlun faturasının fabrikaya bildirilmesi (çift borç engeli); fabrikanın e-İrsaliye numarasının sefere bağlanması (karar 11).
- **Önerim:** (P3) DA-6'dan sonra.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### 12.14 — Olay kurtarma ve sıra güvencesi (durum: yapılmadı)
- **Ne:** kaçan olayların sonradan çekilebilmesi; eski olayın yenisini ezmemesi.
- **Önerim:** (P3) 12.5 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### 12.15 — Üç taraflı sözleşme testleri (durum: yapılmadı)
- **Ne:** üç uygulamanın aynı örnek iletilerle sınanması; imza, tekrar ve yük testi.
- **Önerim:** (P3) Sözleşme belgesiyle birlikte örnekler yazılır; üç depo aynı dosyaları kullanır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### 12.16 — ZTO Fabrika güvenlik düzeltmesi (durum: yapılmadı)
- **Ne:** ZTO Fabrika'daki gömülü Uyumsoft şifreleme anahtarının kaldırılması ve kısıtlanmamış Google Maps anahtarının kısıtlanması (karar 13).
- **Önerim:** (P1) Entegrasyondan bağımsız ve küçük; DA-12'yi beklemeden bugün yapılmalı. Açık anahtar her gün risk ve olası fatura demek.
- **Sorular:**
  1. Bu iki düzeltme DA-12'yi beklemeden hemen yapılsın mı? Varsayılan: evet.
- **Cevap:**
- **Öncelik:p3**

---

## DA-13 — Muhasebe ve banka aktarımı

**Amaç:** verinin mali müşavirin programına, bankaya ve dış dosyalara aktarılması; banka ekstresi, HGS/OGS ve yakıt kartı dosyalarının gerçek biçimleriyle okunması.
**Durum:** 13 satırın tamamı yapılmadı. Çoğu satır müşteriden gelecek örnek dosyaya ya da mali müşavirin yanıtına bağlı. **Biten satırlar:** yok.
müdavir konularına henüz girmedik bu işletmede (pilot işletmemiz için en önemli konu , araçlar söförler ,ödemeler, cari kontrol takip ,)

### 13.1 — Muhasebe programına aktarım (durum: yapılmadı)
- **Ne:** fatura ve hareketlerin müşavirin kullandığı programa aktarılması.
- **Önerim:** (P3) Programın içe aktarma biçiminde Excel/XML dosyası üretilir; doğrudan bağlantı kurulmaz. Elden parça aktarım dışında kalır (karar 37).
- **Sorular:**
  1. Mali müşavir hangi programı kullanıyor (Luca, Zirve, Mikro, Logo, diğer)? Varsayılan: Luca; fiş aktarım Excel'i.
- **Cevap:**
- **Öncelik:p3**

### 13.2 — Excel/PDF dışa aktarımın tüm listelere yayılması (durum: yapılmadı)
- **Ne:** bugün dört raporda olan dışa aktarımın bütün rapor ve listelere gelmesi.
- **Önerim:** (P2) Paket 4b tüm listelere ortak süzgeç çubuğu koyuyor; "görünen satırları Excel'e aktar" düğmesi aynı çubuğa eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 13.3 — Banka ekstresi dosya biçimleri (durum: yapılmadı)
- **Ne:** müşterinin bankalarının gerçek ekstre dosyalarının okunması; eşleşmeyen hareketten kayıt önerisi.
- **Önerim:** (P3) Banka başına okuyucu; önce en çok kullanılan iki banka.
- **Sorular:**
  1. Hangi bankalarla çalışılıyor ve örnek ekstre dosyası alınabilir mi? Varsayılan: müşteriden en çok kullanılan iki bankanın örnek dosyası istenir.
- **Cevap:**
- **Öncelik:x**

### 13.4 — Toplu ödeme talimatı dosyası (durum: yapılmadı)
- **Ne:** onaylı ödemelerin bankaya yüklenecek toplu talimat dosyası olarak üretilmesi.
- **Önerim:** (P3) 13.3'teki bankaların biçimiyle; maaş ödemeleri (9.8) için de kullanılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 13.5 — HGS/OGS ve yakıt kartı dosya biçimleri (durum: yapılmadı)
- **Ne:** sağlayıcıların gerçek dosyalarının okunması; kart/etiket no ile araç eşlemesi.
- **Önerim:** (P2) HGS dosyası her ay geldiği için erken; yakıt kartı kullanılıyorsa onunla birlikte.
- **Sorular:**
  1. Yakıt kartı kullanılıyor mu (hangi sağlayıcı); HGS ekstresi hangi kanaldan alınıyor? Varsayılan: yakıt kartı yok; HGS için PTT/banka Excel dökümü.
- **Cevap:**
- **Öncelik:p3**

### 13.6 — U-ETDS bildirimi (durum: yapılmadı)
- **Ne:** yük taşıma bildiriminin Bakanlık sistemine gönderilmesi.
- **Önerim:** (P3) Önce seferde "U-ETDS bildirildi / referans no" alanı; otomatik gönderim ayrı karar.
- **Sorular:**
  1. U-ETDS bildirimini bugün nasıl yapıyorsunuz ve sistemden otomatik gitmesini istiyor musunuz? Varsayılan: elle yapılıyor; sistemde yalnız işaret ve referans no tutulur (otomatik gönderim X).
- **Cevap:**
- **Öncelik:p3**

### 13.7 — Mali müşavir onayı bekleyen varsayımlar (durum: yapılmadı)
- **Ne:** alış kuru kullanımı ve açılış faturalarında KDV varsayımlarının müşavirce onaylanması.
- **Önerim:** (P1) Kod değil, görüşme; 13.9 ve 3.12'nin muhasebe maddeleriyle tek soru listesi (G-9).
- **Sorular:** Soru yok — G-9'a bağlı.
- **Cevap:**
- **Öncelik:p3**

### 13.8 — Rapor PDF'lerinde logolu başlık ve ortak süzgeç (durum: yapılmadı)
- **Ne:** rapor PDF'lerinde şirket logosu; MUI raporlarında ortak süzgeç seti ve alt toplam.
- **Önerim:** (P2) R.2 ve R.3 ile tek iş.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 13.9 — KDV, tevkifat ve belge türü doğrulaması (durum: yapılmadı)
- **Ne:** KDV ve tevkifat oran/kod tablosunun ve "taşıma irsaliyesi / e-İrsaliye" ayrımının müşavirce doğrulanması.
- **Önerim:** (P2) DA-6 başlamadan; 13.7 ile aynı görüşme.
- **Sorular:** Soru yok — G-9'a bağlı.
- **Cevap:**
- **Öncelik:p3**

### 13.10 — Hesap planı eşlemesi ve yevmiye fişi (durum: yapılmadı)
- **Ne:** hareket türlerinin muhasebe hesaplarına eşlenmesi ve fiş üretimi; sistemde defter tutulmayacağının yazılı kararı.
- **Önerim:** (P3) 13.1 ile tek iş; eşleme tablosunu müşavir doldurur.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 13.11 — Ekstreyle eşleşmiş ödemenin iptali (durum: yapılmadı)
- **Ne:** banka ekstresiyle eşleşmiş ödeme iptal edilmeden önce eşleşmenin çözülmesi (karar 14).
- **Önerim:** (P3) 13.3 kullanılmaya başlayınca gerekir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 13.12 — Ekstre satırından talimatlı planı ödeme (durum: yapılmadı)
- **Ne:** ekstre satırından ödeme planını seçip ödeme kaydı oluşturma ve aynı işlemde eşleştirme.
- **Önerim:** (P3) 13.3 ve 11.2'den sonra.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### 13.13 — ZTO finans tablolarında tüm satırların dışa aktarımı (durum: yapılmadı)
- **Ne:** ZTO tablolarında Excel/CSV/yazdır çıktısının yalnız görünen sayfayı değil, süzgeçli tüm satırları vermesi.
- **Önerim:** (P2) Pilotta 200'den fazla cari hareketi olan ekstrede eksik çıktı alınır; sunucu taraflı dışa aktarım ucu.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

---

## DA-14 — Ticari SaaS hazırlığı

**Amaç:** ürünün ikinci ve sonraki müşterilere satılabilir hale gelmesi: ücretli plan, KVKK, sözleşme, güvenlik testi, çok dil.
**Durum:** 16 satırın tamamı yapılmadı. İlk müşteri için gerekmez; ancak KVKK'nın bir bölümü gerçek personel verisi girildiği an geçerlidir (bkz. G-10). **Biten satırlar:** yok.

### 14.1 — Ücretli plan, ödeme sağlayıcısı, SaaS faturası (durum: yapılmadı)
- **Ne:** plan fiyatları, sürücü lisansının ayrı sınırı, müşteriden ödeme alma ve resmi fatura.
- **Önerim:** (P3) İlk birkaç müşteride havale + elle kesilen e-fatura yeter; ödeme sağlayıcısı sonra.
- **Sorular:**
  1. Fiyat neye göre olacak? Varsayılan: araç başına aylık ücret; sürücü hesapları ücretsiz.
- **Cevap:**
- **Öncelik:p2**

### 14.2 — KVKK: saklama, silme, başvuru, açık rıza (durum: yapılmadı)
- **Ne:** saklama süreleri, silme/anonimleştirme, ilgili kişi başvurusu, sürücü konumu için aydınlatma ve açık rıza; hukukçu onayı.
- **Önerim:** (P2) Aydınlatma metni ve sürücü konum rızası DA-5 canlıya çıkmadan gerekir; kalanı P3. 14.10 ile tek iş.
- **Sorular:**
  1. KVKK metinlerini kim hazırlayacak? Varsayılan: sizin tutacağınız bir hukukçu/danışman; biz teknik envanteri (hangi veri, nerede, ne kadar süre) veririz.
- **Cevap:**
- **Öncelik:p3**

### 14.3 — Sahip davetini yeniden gönderme, kiracı geçmişi (durum: yapılmadı)
- **Ne:** konsoldan sahip davetinin yeniden gönderilmesi; kiracı bazında hata ve geçmiş.
- **Önerim:** (P3) Paket 4'teki konsoldan şifre sıfırlama bugünkü ihtiyacı karşılıyor.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 14.4 — Sızma testi ve denetim günlüğü saklama süresi (durum: yapılmadı)
- **Ne:** dışarıdan güvenlik testi; denetim günlüğünün ne kadar tutulacağı.
- **Önerim:** (P3) İkinci müşteriden önce dış firmaya yaptırılır.
- **Sorular:**
  1. Denetim günlüğü ne kadar saklansın? Varsayılan: 5 yıl; sonra silinir.
- **Cevap:**
- **Öncelik:p3**

### 14.5 — Kullanım sözleşmesi ve hizmet düzeyi (durum: yapılmadı)
- **Ne:** müşteriyle imzalanacak kullanım sözleşmesi ve erişilebilirlik taahhüdü.
- **Önerim:** (P3) Hukukçu işi; biz teknik ekleri (yedek sıklığı, geri dönüş süresi) 0.3 provasındaki ölçümle veririz.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 14.6 — Müşteri portalı (durum: yapılmadı)
- **Ne:** müşterinizin müşterisinin girişle seferlerini ve belgelerini gördüğü portal.
- **Önerim:** (X) Daha önce "seçilmedi" (02 Sonraya tablosu); girişsiz takip bağlantısı (5.7) yeterli. Talep gelirse açılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:x**

### 14.7 — Çok sunucu hazırlığı (durum: yapılmadı)
- **Ne:** uygulamanın birden çok sunucuda aynı anda çalışabilmesi.
- **Önerim:** (P3) Tek sunucu onlarca müşteriye yeter; ihtiyaç doğunca.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:x**

### 14.8 — Spring Boot 4 yükseltmesi (durum: yapılmadı)
- **Ne:** altyapı sürüm yükseltmesi ve iki güvenlik taraması istisnasının kaldırılması.
- **Önerim:** (P3) Sakin bir dönemde, tek başına; özellik işiyle karıştırılmaz.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 14.9 — İkinci dil (İngilizce) (durum: yapılmadı)
- **Ne:** dil seçici; önce müşteri takip sayfası, e-posta ve PDF'ler; sonra ekranlar.
- **Önerim:** (P3) Uluslararası müşteriye giden belgeler (takip sayfası, teslim e-postası, CMR) için ilk dilim öne alınabilir; ekranların çevirisi ikinci müşteride.
- **Sorular:**
  1. Yurt dışı müşterilere giden e-posta ve takip sayfası İngilizce olsun mu? Varsayılan: evet, ama P3.
- **Cevap:**
- **Öncelik:p3**

### 14.10 — KVKK kaydının hukukçuyla tamamlanması (durum: yapılmadı)
- **Ne:** VERBİS, veri işleyen sözleşmesi, yurt dışı aktarım değerlendirmesi.
- **Önerim:** (P2) Veri işleyen sözleşmesi pilot başlamadan imzalanmalı (G-10); VERBİS ve kalanı P3.
- **Sorular:** Soru yok — G-10'a bağlı.
- **Cevap:**
- **Öncelik:p3**

### 14.11 — Her fazda KVKK kaydının güncellenmesi (durum: yapılmadı)
- **Ne:** yeni veri gruplarının (maaş, izin, ceza, zimmet, konum) KVKK envanterine işlenmesi; dışa aktarımda hassas alanların korunması.
- **Önerim:** (P2, sürekli) Her paket sonunda bir satır eklenir; Paket 4b (izin, avans talebi) ile başlanır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 14.12 — Kabul edilmiş risklerin yeniden onayı (durum: yapılmadı)
- **Ne:** bilerek kabul edilen güvenlik risklerinin (düz saklanan IBAN vb.) sızma testi ve KVKK incelemesinde yeniden değerlendirilmesi.
- **Önerim:** (P3) 14.4 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 14.13 — Erişilebilirlik ve yazdırma denetimi (durum: yapılmadı)
- **Ne:** klavye, odak, ekran okuyucu, kontrast ve yazdırma görünümü denetimi.
- **Önerim:** (P3) DA-T T4 biterken tek tur.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 14.14 — Üçüncü taraf varlık lisans kaydı (durum: yapılmadı)
- **Ne:** kullanılan CSS, yazı tipi ve görsellerin lisans listesi.
- **Önerim:** (P3) Yarım günlük belge işi; ikinci müşteriden önce.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### 14.15 — ZTO Fabrika finans verisinden göç aracı (durum: yapılmadı)
- **Ne:** ZTO Fabrika'daki cari, banka/kasa, çek/senet ve kredi verisini TMS finansına taşıyan araç.
- **Önerim:** (X, bu müşteri için) Bu müşteri ZTO Fabrika finansı kullanmıyor. ZTO Fabrika kullanan bir firma finansını buraya taşımak isterse açılır.
- **Sorular:**
  1. ZTO Fabrika finansından bu sisteme veri taşıyacak bir müşteri gündemde mi? Varsayılan: hayır; yapılmaz.
- **Cevap:**
- **Öncelik:x**

### 14.16 — Depo hizmeti tamamlayıcıları (durum: yapılmadı)
- **Ne:** barkod/el terminali, gözler arası transfer, otomatik aylık depo faturası.
- **Önerim:** (X, şimdilik) Müşteri depo hizmeti vermiyor; depo modülü bu kiracıda menüden kapatılır (G-11).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:x**

---

## DA-R — Raporlar

**Amaç:** tüm liste ve raporlarda ortak, aramalı süzgeçli ızgara; 83 raporluk sektör kataloğu. Rapor ekranı DA-R'de, raporun beslendiği veri kendi fazında yapılır.
**Durum:** 02'de bu satırlar "VAR / KISMİ / EKSİK" olarak işaretli. 89 satırdan 1'i var (R.55); katalogdaki diğer 82 satırın 48'i kısmi, 34'ü eksik; R.84–R.89 (6 iş) yapılmadı. Paket 4b süzgeç çubuğunu (FacetFilterBar) kalan liste sayfalarına yayıyor ve denetim günlüğüne süzgeç ekliyor. **Biten satırlar:** R.55.

### R.1 — Ortak ızgara (durum: kısmi — kartlı süzgeç çubuğu var ve Paket 4b'de tüm listelere yayılıyor; sütun başlığı süzgeci, sütun gizle/sırala ve toplam satırı yok)
- **Ne:** Excel tarzı sütun başlığı süzgeci, sütun gizleme/sıralama, toplam satırı, görünen satırları Excel'e aktarma.
- **Önerim:** (P2) Kart süzgeci günlük işi karşılıyor. Önce toplam satırı ve Excel düğmesi (13.2); sütun başlığı süzgeci rapor sayfalarıyla birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### R.2 — Rapor süzgeç çubuğu (durum: kısmi — dönem süzgeci var; hazır dönemler ve varsayılan "ay başı–bugün" Paket 4b'de yapılıyor)
- **Ne:** tarih tabanı seçimi (belge/yükleme/teslim/vade), şirket/şube/iş yeri kapsamı, rapora özel seçimler; durumun adreste saklanması.
- **Önerim:** (P2) 4b'den sonra kalan: tarih tabanı ve kapsam menüsü.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### R.3 — Sunucu kipi ve sunucu Excel/PDF'i (durum: kısmi — sefer, masraf, teklif, alış faturası ve cari listelerinde sunucu süzgeci var; ortak sözleşme ve logolu çıktı yok)
- **Ne:** yıllarca büyüyen listelerde süzgecin sunucuda çalışması; aynı süzgeçle sunucu Excel/PDF'i.
- **Önerim:** (P3) Hacim düşük (ayda ~300 sefer); 200 kayıt eşiğindeki karma çözüm ilk yıl yeter.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### R.4 — Kaydedilmiş kişisel görünüm (durum: eksik)
- **Ne:** süzgeç, sıralama ve sütun setinin adlandırılıp tarayıcıda saklanması (karar: kişisel yeterli).
- **Önerim:** (P3) Süzgeç zaten adreste duruyor; kullanıcı yer imiyle aynı sonucu alır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### R.5 — Mali veri izni (durum: eksik)
- **Ne:** izinsiz kullanıcıda fiyat, maliyet ve kâr sütunlarının süzgeç, toplam ve dışa aktarımdan da çıkması.
- **Önerim:** (P1) 1.25 ile tek iş.
- **Sorular:** Soru yok — 1.25'e bağlı.
- **Cevap:**
- **Öncelik:p1**

### R.84 — Rapor performansı (durum: yapılmadı)
- **Ne:** üç yıllık hacimle yük testi; yavaş raporlarda sayfalama ve süre hedefi.
- **Önerim:** (P2) 3.13 ölçümünün çıktısına göre; yalnız yavaş çıkanlar düzeltilir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### R.85 — Ana pano kişiselleştirmesi (durum: yapılmadı)
- **Ne:** kullanıcının pano kutularını gizleyip sıralaması.
- **Önerim:** (P3) Role göre hazır pano yeterli.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### R.86 — Zamanlanmış rapor e-postası (durum: yapılmadı)
- **Ne:** seçili raporun günlük/haftalık/aylık e-postayla gönderilmesi.
- **Önerim:** (P3) Günlük özet e-postası var; rapor eki sonra.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### R.87 — Çok etaplı seferde gelir/gider dağıtımı (durum: yapılmadı)
- **Ne:** gelir ve giderin etaplara km oranında dağıtılması (karar 14).
- **Önerim:** (P2) Araç ve sürücü kârlılığı çok etaplı seferde buna dayanır; 1.6 ile birlikte.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### R.88 — Finans tutarlılık denetimi (durum: yapılmadı)
- **Ne:** kaynağı silinmiş ya da ters kaydı eksik hareketleri ve uyuşmazlıkları sayan yönetici raporu.
- **Önerim:** (P2) Pilotta haftada bir bakılacak "sağlık raporu"; hatayı müşteriden önce görmek için.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p2**

### R.89 — Çapraz bölge kırılımı (durum: yapılmadı)
- **Ne:** bir iş yerinin birden çok şube grubuna bağlanabilmesi.
- **Önerim:** (X) Şirket → Şube → İş Yeri ağacı yeterli; ihtiyaç doğarsa açılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:x**

### Rapor kataloğu — grup tabloları

Aşağıdaki 12 grup 77 raporu kapsar. "Önerim" sütunu benim önceliğimdir; son sütuna kendi önceliğinizi yazın. "İlk eşik" 02'deki ilk sürüm eşiğidir (E1 pilot … E6 ticari SaaS). Pilot için önerdiğim çekirdek set: **R.10, R.17, R.50, R.53, R.54, R.63, R.68, R.76, R.78, R.80** (hepsi bugünkü veriyle çıkar).

### R-Yönetim — Yönetim raporları (6 rapor; 3 kısmi, 3 eksik)
- **Ne:** yönetim göstergeleri, şirket karşılaştırması, km başı maliyet, istisna özeti, şube kârlılığı, hedef/bütçe.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.6 | Yönetim gösterge panosu | kısmi | E3 | P3 | |
| R.7 | Şirket karşılaştırmalı gelir tablosu | eksik | E3 | P3 | |
| R.8 | Km başı maliyet ve başabaş | kısmi | E3 | P3 | |
| R.9 | İstisna özeti (zararına sefer, faturalanmamış teslim, dolan belge…) | kısmi | E2 | P3 | |
| R.81 | Şube ve iş yeri kârlılığı | eksik | E2 | P1 | |
| R.83 | Hedef ve bütçe karşılaştırması | eksik | E3 | X | |

- **Önerim:** R.9 pilotta en yararlı yönetim ekranıdır ("bugün neye bakmalıyım"). R.83 için hedef tanım ekranı planda yok; istenirse eklenir.
- **Sorular:**
  1. Ciro, sefer ve kâr için hedef/bütçe takibi istiyor musunuz? Varsayılan: hayır (R.83 yapılmaz).
- **Cevap: evet**

### R-Sefer — Sefer ve operasyon raporları (15 rapor; 9 kısmi, 6 eksik)
- **Ne:** sefer dökümü, kârlılık, tonaj, boş km, zamanında teslim, bekleme, açık seferler, faturalanmamışlar, dorse, uluslararası, güzergâh, geçiş belgesi, günlük araç durumu, iptaller, fire.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.10 | Sefer dökümü (tek ızgara) | kısmi | E1 | P1 | |
| R.11 | Sefer kârlılık | kısmi | E2 | P2 | |
| R.12 | Kırılımlı kârlılık ve tonaj | kısmi | E2 | P1 (1.6 ile) | |
| R.13 | Boş km ve dönüş yükü | eksik | E3 | P3 | |
| R.14 | Zamanında yükleme ve teslim | kısmi | E2 | P1 | |
| R.15 | Bekleme ve demuraj | eksik | E3 | P2 | |
| R.16 | Açık ve geciken seferler (anlık) | kısmi | E2 | P1 (DA-5 ile) | |
| R.17 | Faturalanmamış ve belgesi eksik seferler | kısmi | E1 | P1 | |
| R.18 | Dorse kullanım ve eşleşme | eksik | E3 | P2 | |
| R.19 | Uluslararası sefer ve transit | kısmi | E1 | P2 | |
| R.73 | Güzergâh analizi | eksik | E3 | P3 | |
| R.76 | Geçiş belgesi kota ve kullanım | kısmi | E1 | P1 | |
| R.77 | Günlük araç durumu (sabah listesi) | eksik | E2 | P1 | |
| R.78 | Planlanmamış yük ve iptaller | kısmi | E1 | P1 | |
| R.79 | Yükleme–boşaltma tonaj farkı (fire) | eksik | E3 | x | |

- **Önerim:** R.10 mevcut sefer listesinin "rapor görünümü" olarak çıkar (ek sütunlar + Excel). R.17 para kaçağını gösterdiği için pilotun ilk gününde olmalı. R.78 için iptal nedeni Paket 3'te zorunlu oldu; veri hazır.
- **Sorular:**
  1. Bekleme ücreti (demuraj) müşterilere faturalanıyor mu? Varsayılan: nadiren; R.15 P3 kalır.
- **Cevap: evet bekleme saati ve toplam tutarı müşteri masraflarına dahil edilir ve toplam sefer alacağına eklenir. bu raporda görünür. saat+ücret. **

### R-Müşteri — Müşteri ve satış raporları (6 rapor; 2 kısmi, 4 eksik)
- **Ne:** müşteri ciro trendi, teklif dönüşümü, fiyat uyumu, müşteri karnesi, talep karşılama, müşteri kârlılığı ve tahsil davranışı.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.20 | Müşteri ciro trendi ve ABC | eksik | E3 | P2 | |
| R.21 | Teklif dönüşüm | kısmi | E3 | P1 | |
| R.22 | Fiyat uyumu ve sapma | eksik | E3 | P2 | |
| R.23 | Müşteri hizmet karnesi | eksik | E3 | P2 | |
| R.70 | Araç talebi karşılama | eksik | E4 | P2 (DA-12 ile) | |
| R.75 | Müşteri kârlılığı ve tahsil davranışı | kısmi | E3 | P1 | |

- **Önerim:** Bu grup en az birkaç aylık veri ister; R.75 dışında pilot sonrasına bırakılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**

### R-Araç — Araç ve filo raporları (8 rapor; 5 kısmi, 3 eksik)
- **Ne:** araç kârlılığı, araç dökümü, filo kullanımı, envanter, yaşlandırma, arıza, telematik, araç × sürücü.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.24 | Birleşik araç kârlılık | kısmi | E3 | P1 (7.15) | |
| R.25 | Araç dökümü | kısmi | E3 | P1 (7.1) | |
| R.26 | Filo kullanım | eksik | E3 | P2 | |
| R.27 | Araç envanteri ve sahiplik | kısmi | E1 | P1 | |
| R.28 | Araç yaşlandırma ve toplam sahip olma maliyeti | eksik | E4 | P2 | |
| R.29 | Arıza ve duruş | eksik | E4 | P2 | |
| R.30 | Telematik hareket ve alarm dökümü | kısmi | E4 | P2 | |
| R.72 | Araca göre sefer, araç × sürücü | kısmi | E1 | P1 (7.2) | |

- **Önerim:** R.24 ve R.25 müşteri maddesi 1'in doğrudan karşılığı; DA-7 çekirdeğiyle birlikte gelir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**

### R-Yakıt — Yakıt raporları (5 rapor; 4 kısmi, 1 eksik)
- **Ne:** yakıt alım dökümü, tüketim ve verim, şüpheli alım, akaryakıt cari mutabakatı, anlaşma fiyatı uyumu.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.31 | Yakıt alım dökümü | kısmi | E1 | P1 (7.22 ile) | |
| R.32 | Yakıt tüketim, verim ve fiyat | kısmi | E3 | P1 | |
| R.33 | Şüpheli yakıt alımı | kısmi | E3 | P3 | |
| R.34 | Akaryakıt cari mutabakatı | kısmi | E4 | P2 | |
| R.74 | Yakıt anlaşma fiyatı uyumu | eksik | E4 | P2 | |

- **Önerim:** R.74 için istasyon kartına (7.23) "anlaşılan indirim" alanı gerekir; planda yok.
- **Sorular:**
  1. Anlaşmalı istasyonlarda sabit indirim/fiyat anlaşmanız var mı ve uyumu izlensin mi? Varsayılan: hayır (R.74 yapılmaz); istasyon kartında yalnız serbest "anlaşma notu".
- **Cevap: yakıt fiyatları her alımda değiştiği için( petrol fiyat değişimi) yakıt alım ekstresini ilgili görevli sisteme işler ve araca bağlanır. plaka + lt +  tutar olarak işlendiğini düşünüyorum . iskonto olarak anlaşma yapılır. fiyat olarak anlaşma olmaz. **

### R-Bakım — Bakım, lastik, stok raporları (4 rapor; 2 kısmi, 2 eksik)
- **Ne:** periyodik bakım uyumu, bakım-onarım gider dökümü, lastik envanteri, firma stoğu.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.35 | Periyodik bakım planı ve uyumu | kısmi | E3 | P1 (7.9) | |
| R.36 | Bakım-onarım gider dökümü | kısmi | E3 | P1 | |
| R.37 | Lastik envanteri ve km maliyeti | eksik | E4 | 7.9 sorusuna bağlı | |
| R.38 | Firma stoğu | eksik | E3 | 7.19 sorusuna bağlı | |

- **Önerim:** R.37 ve R.38, 7.9 ve 7.19'daki yanıtlarınıza göre açılır ya da kapanır.
- **Sorular:** Soru yok — 7.9 ve 7.19'a bağlı.
- **Cevap:**

### R-Sürücü — Sürücü ve İK raporları (9 rapor; 3 kısmi, 6 eksik)
- **Ne:** şoför dökümü, performans karnesi, sürücü maliyeti, harcırah-avans mahsubu, puantaj, kaza-ceza, çalışma-dinlenme, kadro-bordro, zimmet.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.39 | Şoför dökümü | kısmi | E3 | P2 (7.6) | |
| R.40 | Sürücü performans karnesi | kısmi | E2 | P2 (DA-4) | |
| R.41 | Sürücü maliyeti ve maaş performansı | eksik | E3 | P3 (9.5) | |
| R.42 | Harcırah ve avans mahsup | kısmi | E3 | P2 (9.1, 9.2) | |
| R.43 | Puantaj ve izin özeti | eksik | E3 | P3 | |
| R.44 | Kaza, hasar ve trafik cezası | eksik | E3 | P2 (7.8) | |
| R.45 | Sürücü çalışma ve dinlenme süreleri | eksik | E4 | X | |
| R.46 | Kadro, devir ve bordro icmali | eksik | E4 | X (karar 15) | |
| R.71 | Zimmet listesi ve raporu | eksik | E3 | P3 (DA-8) | |

- **Önerim:** R.45 takograf verisi ister; Arvento rapor servisinde yok. R.46 yasal bordroya bağlı (sonraya bırakıldı).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**

### R-Taşeron — Taşeron raporları (3 rapor; 2 kısmi, 1 eksik)
- **Ne:** taşeron marjı ve öz filo karşılaştırması, hakediş ve ödeme durumu, taşeron karnesi ve belge uygunluğu.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.47 | Taşeron marjı, öz filo karşılaştırması | kısmi | E2 | P3 | |
| R.48 | Taşeron hakediş ve ödeme durumu | kısmi | E3 | P3 | |
| R.49 | Taşeron karnesi ve belge uygunluğu | eksik | E3 | x | |

- **Önerim:** R.48, Paket 4b'deki taşeron payı (bakiyeden düş / ayrı satır) geldikten sonra daha anlamlı; pilotta taşeron mutabakatı için istenir.
- **Sorular:**
  1. Taşeron araç ve şoförlerinin belgeleri (yetki belgesi, sigorta, SRC) de izlensin mi? Varsayılan: hayır; yalnız taşeron firmanın yetki belgesi bitişi.
- **Cevap: hayır izlenmesin . **

### R-Finans — Finans ve cari raporları (10 rapor; 9 kısmi, 1 eksik; R.55 var)
- **Ne:** yaşlandırma ve ödeme takvimi, tahsilat performansı, nakit akış, ekstre ve mutabakat, günlük hareket, finansal durum, kredi takvimi, genel gider, şirketler arası mutabakat, banka mutabakatı.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.50 | Alacak/borç yaşlandırma ve ödeme takvimi | kısmi | E1 | P1 | |
| R.51 | Tahsilat performansı ve ortalama tahsil süresi | kısmi | E3 | P2 | |
| R.52 | Birleşik nakit akış (13 hafta) | kısmi | E3 | P3 (11.4) | |
| R.53 | Cari ekstre, mutabakat, müşteri sefer icmali | kısmi | E1 | P1 (ekstre), P2 (icmal 1.24) | |
| R.54 | Günlük ödeme/tahsilat ve banka/kasa hareketi | kısmi | E1 | P1 | |
| R.56 | Finansal durum raporları (döviz pozisyonu, bilanço, kur farkı) | kısmi | E3 | P2 | |
| R.57 | Kredi ve leasing taksit takvimi | eksik | E3 | 11.6 sorusuna bağlı | |
| R.58 | Genel gider ve masraf dağılımı | kısmi | E3 | P2 | |
| R.59 | Şirketler arası mutabakat | kısmi | E3 | P2 | |
| R.82 | Banka ekstresi mutabakatı | kısmi | E1 | P3 (13.3 ile) | |

- **Önerim:** R.50, R.53 ve R.54 ZTO finans ekranlarında büyük ölçüde var; pilot için eksik olan Excel'de tüm satırların çıkması (13.13). R.59 birden çok şirketle çalıştığınız için öne alındı.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**

### R-Vergi — Vergi ve e-belge raporları (3 rapor; 1 kısmi, 2 eksik)
- **Ne:** KDV ve tevkifat dökümü, e-belge izleme, BA/BS ön kontrol.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.60 | Satış ve alış KDV, tevkifat dökümü | eksik | E3 | P2 | |
| R.61 | e-Belge izleme | kısmi | E2 | x (DA-6 ile) | |
| R.62 | BA/BS ön kontrol | eksik | E4 | x | |

- **Önerim:** R.60 ve R.62'yi mali müşavir isterse öne alırız (G-9 görüşmesinde sorulur).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap: sonra yapılabilir. **

### R-Uyumluluk — Uyumluluk raporları (3 rapor; 2 kısmi, 1 eksik)
- **Ne:** belge takvimi, U-ETDS bildirim durumu, HGS/OGS geçiş ve ihlalli geçiş.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.63 | Araç, sürücü ve firma belge takvimi | kısmi | E1 | P1 | |
| R.64 | U-ETDS bildirim durumu | eksik | E4 | 13.6 sorusuna bağlı | |
| R.65 | HGS/OGS geçiş ve ihlalli geçiş | kısmi | E3 | P2 (13.5 ile) | |

- **Önerim:** R.63 belge engeli (1.7) açık olduğu için pilotta her gün bakılacak ekrandır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**

### R-Veri — Entegrasyon ve veri kalitesi raporları (5 rapor; 3 kısmi, 2 eksik)
- **Ne:** entegrasyon durum günlüğü, telematik–sefer tutarlılığı, eksik ana veri, müşteri malı depo, denetim günlüğü raporu.

| No | Rapor | Durum | İlk eşik | Önerim | Öncelik |
|---|---|---|---|---|---|
| R.66 | Entegrasyon durum ve hata günlüğü | kısmi | E4 | P3 (DA-5, DA-6 ile) | |
| R.67 | Telematik, sefer ve fiş tutarlılığı | eksik | E4 | P3 | |
| R.68 | Eksik ve hatalı ana veri | eksik | E1 | P3 | |
| R.69 | Müşteri malı depo | kısmi | E6 | X (bu müşteri) | |
| R.80 | Kullanıcı işlem ve denetim günlüğü raporu | kısmi | E1 | Paket 4b'de yapılıyor |x |

- **Önerim:** R.68 veri aktarımının (DA-3) kontrol listesidir: VKN'siz cari, km'siz sefer, belgesiz araç. Pilot kapısından önce yazılmalı.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**

---

## DA-T — Tasarım yenileme

**Amaç:** MUI ekranlarında "derinlik ve ayrışma": gri zemin üzerinde beyaz kutular, belirgin başlıklar, öne çıkan sayılar (müşteri maddesi 6; 04 kararları).
**Durum:** T0 (taban görüntüleri), T1 (tema) ve T2 (kabuk) bitti. T3 ve T4 yapılmadı; Paket 4b T3'ün bir kısmını yapıyor (boş durum, tablo boş durumu ve satır tıklama, tarih alanı, modül sekmeleri, menüde Araçlar/Sürücüler). **Biten adımlar:** T0, T1, T2.

### T3 — Ortak katman ve beş ekranlık pilot (durum: yapılmadı — ortak bileşenlerin bir kısmı Paket 4b'de yapılıyor)
- **Ne:** kutu (bölüm) bileşeni, sayfa başlığı ve kırıntı yolu, tablo yüzeyi; beş temsilî ekranın (ana sayfa, sefer listesi, sefer detayı, yeni sefer formu, kârlılık raporu) tam dönüştürülüp onayınıza sunulması.
- **Önerim:** (P2) 4b bittikten hemen sonra. Onay turunu pilot başlamadan yapmak isterseniz P1'e alınır; müşterinin "düz görünüyor" gözlemi ilk izlenimi etkiler.
- **Sorular:**
  1. Beş ekranlık onay turu pilottan önce mi yapılsın? Varsayılan: hayır; pilot yeni tema ve kabukla başlar, beş ekran pilotun ilk haftasında onaya gelir.
- **Cevap: rontend önemli proje durumuna göre ilk fırsatta gelsin **
- **Öncelik: p1 **

### T4 — Sayfalara yayılım (durum: yapılmadı)
- **Ne:** onaylanan dilin tüm MUI sayfalarına elle uygulanması. Kümeler aşağıda; her birinin yanına öncelik yazabilirsiniz.

| Küme | Önerim | Öncelik |
|---|---|---|
| Detay sayfaları (12 ekran): solda özet, sağda sekmeler | P1 | |
| Ana sayfa ve göstergeler | P1 | |
| Durum etiketleri: tek renk sözlüğü | P1 | |
| Rapor sayfaları: süzgeç kutusu, özet sırası, tablo kutusu | P2 | |
| Uzun formlar ve özel pencereler | P2 | |
| İkon geçişi | P2 | |
| Kimlik, SaaS konsolu, giriş ve müşteri takip sayfası | P3 | |
| Sürücü uygulaması (DA-10 ile) | P2 | |

- **Önerim:** (P3 genel) Yeni yazılan her ekran zaten yeni dille yazılıyor; yayılım, en çok kullanılan ekranlardan başlar. Durum renkleri erken birleştirilir (aynı durum her ekranda aynı renk).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

---

## 4. Devreden işler ve sonraya bırakılanlar

### 4.1 Devreden işler (GUNLUK "Devreden işler" — açık olanlar)

Kapananlar yazılmadı: D-9 (ZTO onay penceresi), D-10 (etap km ve taşeron giriş ekranı), D-15 (kısmi bedelle iptal, karar 41), D-18 (test belleği). D-11 → 2.2, D-12 → 0.1 ve 2.6, E-1 (PG15 tam koşu) → 0.10 içinde.

### D-1 — Yerel biçim denetimi (satır sonu) (durum: açık)
- **Ne:** bu Windows makinesinde `format:check` 187 dosyada satır sonu uyarısı veriyor; CI etkilenmiyor.
- **Önerim:** (P3) Frontend için `.gitattributes` ile `eol=lf`; beş dakikalık iş, bir paket arasında yapılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### D-2, D-3 — Oturum dışı sayfalarda dokunmatik tema ve giriş kartı deseni (durum: açık)
- **Ne:** müşteri takip sayfası ve giriş sayfasının telefonda büyük dokunma hedefleriyle çizilmesi; giriş kartındaki ızgara deseninin gözden geçirilmesi.
- **Önerim:** (P3) DA-T T4 "oturum dışı ekranlar" kümesinde. Takip sayfası müşterinizin müşterisine gittiği için o kümenin ilk işi olur.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### D-4 — Kurulum belgesine sürüm notu (durum: açık)
- **Ne:** derlemede sürüm numarasının nasıl verileceğinin kurulum belgesine yazılması.
- **Önerim:** (P1) 0.8 güncelleme prosedürü yazılırken eklenir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### D-5 — ZTO ekranlarında dar ekran ve çift kenar şeridi (durum: açık — sayfa taşması Paket 4b'de düzeltiliyor)
- **Ne:** ZTO cari listesinin dar ekrandaki kart görünümünde sütunlar çakışıyor; ZTO banka/kasa ve ödemelerde ZTO'nun kendi mavi kenar şeridi yeni koyu menünün yanında ikinci menü gibi duruyor.
- **Önerim:** (P3) "ZTO içeriği değişmez" kararınız (2026-11-21: yalnız taşma düzeltilir) gereği dokunulmaz. ZTO ekranları masaüstünde kullanılır.
- **Sorular:**
  1. ZTO'nun mavi kenar şeridi olduğu gibi kalsın mı? Varsayılan: evet, kalır.
- **Cevap:**
- **Öncelik:**

### D-6 — Sunucu günlüğünde Türkçe karakter ve kiracı kurulumunda yarış (durum: açık)
- **Ne:** üretim günlüklerinde Türkçe harfler bozuk çıkıyor; kiracı kurulum hatasında eşzamanlı askıya alma ile çakışma olasılığı.
- **Önerim:** Günlük kodlaması (P1): servis ayarına iki parametre, 0.8 ile birlikte — bozuk günlükle sorun aramak zor. Yarış düzeltmesi (P3).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### D-7 — Gece yarısı test yarışı ve ilk kur çekiminin yavaşlığı (durum: açık)
- **Ne:** bir test gece yarısını geçen koşuda düşüyor; günün ilk TCMB kur çekimi 38 saniye sürüyor ve ekranda zaman aşımı görünüyor.
- **Önerim:** Kur çekimi (P2): sabah arka planda çekilir, kullanıcı beklemez (0.15 ile). Test düzeltmesi (P3).
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### D-8 — ZTO finans stil paketinin büyüklüğü (durum: açık)
- **Ne:** ZTO finans stilleri 1,2 MB; finans ekranlarının ilk açılışı birkaç saniye sürüyor.
- **Önerim:** (P2) Stil dosyası sayfa bazında bölünür; görünüm değişmez. Pilotta finans kullanıcısının ilk şikâyeti bu olabilir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### D-13 — Canlı öncesi veri ve gizlilik denetimi (durum: açık)
- **Ne:** kiracıda iş yeri atanmamış sürücü ve kısıtlı kullanıcı sayımı; T.C. no aramasının adres satırında gitmesi (sunucu günlüğüne düşer).
- **Önerim:** (P1) T.C. no araması adres satırı yerine gövdede gönderilir; sayım veri aktarımından (DA-3) sonra bir kez yapılır.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:p3**

### D-14 — Araç listesinde gereksiz kişisel veri (durum: açık)
- **Ne:** araç listesi yanıtı piyasa şoförünün telefonunu da taşıyor; yalnız kartta gerekir.
- **Önerim:** (P2) Liste yanıtından çıkarılır; küçük iş.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### D-16 — Sefer çekirdeğinden kalan küçük işler (durum: açık — teslim kanıtı, taşeron plakası süzgeci ve ruhsat kapandı; denetim etiketleri Paket 4b'de yapılıyor)
- **Ne:** teklif e-postasının arka planda gönderilmesi; faturalı seferde fiyat alanının ekranda kilitli görünmesi; belge uyarılarının kayıt yanıtında gösterilmesi; durum renklerinin tek sözlüğe bağlanması; teklif ekranında bağlı seferler listesi; teklif satırında araç/sefer adedi; yük ağırlığı değişince fiyatın tarifeden yeniden hesaplanmaması.
- **Önerim:** (P2) İlk beşi tek küçük turda. Son ikisi karar ister.
- **Sorular:**
  1. Çok araçlı teklifte satıra "araç/sefer adedi" girilip tek seferde o kadar sefer açılsın mı? Varsayılan: evet.
  2. Seferde yük ağırlığı değişince fiyat tarifeden kendiliğinden yeniden hesaplansın mı? Varsayılan: hayır; yalnız "tarifeye göre fark var" uyarısı çıkar.
- **Cevap: biz kg kontrolü yapmıyoruz. müşteriden talep yok .**
- **Öncelik: p3**

### D-17, D-20 — Yük altında kararsız iki test (durum: açık)
- **Ne:** bir süzgeç testi ve bir ZTO taşeron testi tam koşuda birer kez düştü; tek başına geçiyor.
- **Önerim:** (P3) İzlenir; üçüncü kez düşerse bekleme koşulu düzeltilir.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### D-19 — Liste verisi ve etiketler (durum: açık — güncel eşleme alanı ve Türkçe denetim etiketleri Paket 4b'de yapılıyor)
- **Ne:** 4b'den sonra kalan: teklif listesinin görsel taban görüntüsünün yenilenmesi.
- **Önerim:** (P3) DA-T T3 görüntüleri yenilenirken.
- **Sorular:** Soru yok — önerimle ilerlenir.
- **Cevap:**
- **Öncelik:**

### 4.2 "Sonraya bırakılanlar ve yapılmayacaklar" tablosu

02'nin sonundaki tablo. Karar daha önce verildi; yalnız fikriniz değiştiyse "Cevap" ve "Öncelik" hücresini doldurun.

| Konu | Mevcut karar | Önerim | Cevap | Öncelik |
|---|---|---|---|---|
| Sefer, fatura, yakıt ve harcırahı tek formda kaydetme | Sonra yapılacak | P3. Paket 4b'deki "araç + sürücü + sefer tek kayıtta masraf" ihtiyacın bir kısmını karşılıyor; pilot bulgularına göre yeniden bakılır. | | |
| Piyasa aracı / komisyon modeli | Seçilmedi | X | | |
| Entegratör kontör bakiyesi uyarısı | Seçilmedi | X; DA-6 sırasında yarım günlük ek olarak yeniden sorulur. | | |
| e-SMM ve e-MM | Seçilmedi | X | | |
| SMS kodlu şifresiz sürücü girişi | Seçilmedi | X (karar 24: e-posta + yöneticinin tanımladığı şifre). | | |
| Sürücüde "Belgelerim / Aracım" görünümü | Seçilmedi; DA-10'da yeniden değerlendirilebilir | Paket 4b "Hesabım" özetinde sürücünün belgeleri ve güncel aracı zaten görünecek; ayrı ekran X. | | |
| Müşteri portalı, paket/modül hakları, sefer şablonu, özel alanlar, rapor tasarlayıcı | Seçilmedi | X. Yalnız "seferi kopyala" düğmesi küçük ve yararlı: P2 olarak öneririm. | | |
| Native iOS/Android uygulaması, mağaza yayını | Yapılmayacak (karar 8) | Karar kesin; sorulmuyor. | — | — |
| SSO, taşeron portalı, teklif e-imzası, rota optimizasyonu, intermodal, gömülü BI | Kapsam dışı | X | | |
| Kullanıcı ekranının canlı izlenmesi | Hukuki görüş alınmadan yapılmaz | X | | |
| Kredi kartı borç takibi (11.22) | Sonraya (karar 12) | P3; şirket kartıyla yakıt ve harcama yapılıyorsa P2'ye alınmalı. | | |
| Yatırım portföyü | Sonraya (karar 12) | X | | |
| Yasal bordro motoru (9.7, 9.15–9.18, 9.20–9.22, 9.24'ün bordro kısmı) | Sonraya (karar 15) | X; personel veri modeli ileride genişleyebilecek biçimde kuruluyor. | | |
| Kurala dayalı sefer primi | Sonraya (karar 17) | P3; birkaç aylık prim verisi birikince kural çıkarılabilir. | | |
| Sürücüye performans puanı gösterimi | Şimdilik yok (karar 28) | X | | |
| Self-servis firma kaydı | Sonraya (karar 14) | P3; ikinci müşteriden önce DA-14 ile. | | |

### 4.3 Paket 4b'de bilerek dışarıda bırakılanlar (PLAN.md "Paket 4b" (d))

| Konu | Önerim | Cevap | Öncelik |
|---|---|---|---|
| ZTO ekranlarındaki çalışmayan "Faz 12.x ile gelecek" düğmeleri | Kararınız gereği kalır (2026-11-21); 11.2, 11.6, 11.9 yazıldıkça kendiliğinden açılır. | | |
| Birleşik "Tüm masraflar" raporu (filo masrafları + ZTO masraf ekranı tek listede) | P2; masraf paylaştırma canlıya çıkınca "toplam ne harcadık" sorusunun tek yanıtı. | | |
| Eski yansıtma sütunlarının veritabanından kaldırılması | P3; 4b canlıda bir ay sorunsuz çalıştıktan sonra. | | |
| Gümrük, depo ve e-belge listelerinde sunucu sayfalaması | P3; kayıt sayısı 200'ü geçince. | | |
| Filo raporları ile Raporlar > Filo ekranının birleştirilmesi | P3; DA-R araç raporlarıyla birlikte. | | |
| Dar ekranda tablo yerine kart görünümü | G-14 yanıtına bağlı; ofis masaüstünde çalışıyorsa X. | | |
| Rapor dışa aktarma eksikleri (gösterge, tahsilat) | 13.2 içinde. | | |

### 4.3-T — "Şube" ve "İş Yeri" terimi (durum: açık)
- **Ne:** aynı kayıt MUI ekranlarında "Şube", ZTO finans ekranlarında "İş Yeri" adıyla geçiyor; yapı Şirket → Şube → İş Yeri olduğu için "Şube" sözcüğü iki anlama geliyor.
- **Önerim:** (P2) MUI ekranlarında da "İş Yeri" kullanılır; "Şube" yalnız üst gruplama için kalır. Yalnız metin değişir; testlerdeki seçiciler de güncellenir.
- **Sorular:**
  1. MUI ekranlarında "Şube" yerine "İş Yeri" yazılsın mı? Varsayılan: evet.
- **Cevap: evet . ilk pilot müşterimizde 2 tane iş yeri adına araçlar müşteriler söförler vs. kayıt yapılacak. **
- **Öncelik:**

---

## 5. Genel ve çapraz sorular

Yalnız bugüne dek yanıtlanmamış olanlar. Her biri tek karar; boş kalırsa varsayılanla ilerlenir.

### G-1 — Pilot başlangıç tarihi
- **Soru:** Pilot hangi tarihte başlasın?
- **Varsayılan:** Paket 4b ve P1 işleri (DA-0 sunucu işleri, veri aktarımı, eğitim) bittikten bir hafta sonra; tarih hedefi vermek isterseniz P1 listesi ona göre daraltılır.
- **Cevap: 5 gün sonra **

### G-2 — Pilot hangi kiracıda yürüyecek
- **Soru:** Pilot, canlıdaki mevcut "demo" görünen kiracıda mı sürsün, yoksa temiz yeni bir kiracı mı açılsın?
- **Varsayılan:** Temiz yeni kiracı (firma kodunu siz belirlersiniz); mevcut kiracı sunum ve deneme için kalır. Böylece demo verisi gerçek veriye karışmaz, 3.16 da aciliyetini yitirir.
- **Cevap: temiz kiracı p2 den sonra yaparız. **

### G-3 — Şirketler ve iş yerleri
- **Soru:** Müşteri kaç tüzel kişiyle (şirket) ve kaç iş yeriyle açılacak; araçlar ve sürücüler hangi şirkette?
- **Varsayılan:** Müşteriden şirket (unvan, VKN), iş yeri ve "araç/sürücü hangi şirketin" listesi istenir; 2–3 şirket, her birinde en az bir iş yeri.
- **Cevap: ilk pilot müşterimizde 2 tane iş yeri adına araçlar müşteriler söförler vs. kayıt yapılacak. **

### G-4 — Pilotu başlatma koşulları
- **Soru:** Aşağıdaki liste "pilot başlayabilir" kararı için yeterli mi?
- **Varsayılan:** (1) sunucu yedeğinden geri yükleme provası yapıldı; (2) e-posta dış adrese ulaşıyor; (3) plan ve sınırlar atandı; (4) müşteri verisi yüklendi ve eksik ana veri raporu (R.68) temiz; (5) uçtan uca tur (3.4) hatasız; (6) kullanıcılar eğitildi; (7) açık P1 işi yok.
- **Cevap: p2 tamamlanınca benim testüm ve denemelerim düzenltmelerim sonrasında . **

### G-5 — Pilotta sürüm sıklığı
- **Soru:** Pilot sürerken yeni sürüm ne sıklıkla yüklensin?
- **Varsayılan:** Haftada bir planlı sürüm (0.8 prosedürüyle) + işi durduran hata için aynı gün düzeltme.
- **Cevap: p2 sonrası **

### G-6 — Destek ve bulgu kanalı
- **Soru:** Pilotta müşteri sorunlarını kime, hangi kanaldan iletecek?
- **Varsayılan:** Tek iletişim kişisi sizsiniz; müşteriyle tek bir yazışma grubu. Bulguları ben günlük sınıflarım (hata / eksik / istek) ve bu belgenin biçiminde size sunarım.
- **Cevap: seninle özetleyip ben paylaşacağım. **

### G-7 — Kodun uzak depoya gönderilmesi (push)
- **Soru:** Çalışma dalı ne zaman uzak depoya gönderilecek?
- **Varsayılan:** Her paket sonunda, sizin onayınızla. Gerekçe: Paket 1–4b'nin tamamı bugün yalnız bu makinede duruyor (disk arızası = iş kaybı); ayrıca PG15 ve CI denetimleri push olmadan koşmuyor. Kural "push yapılmaz" olarak kalacaksa, en azından dalın şifreli bir yedeği ayrı bir diske alınmalı.
- **Cevap: p2 sonrası **

### G-8 — Ürün adı ve logo
- **Soru:** Ekranlarda bugün "Blackrose Nakliye" yazıyor; müşteriye "ZTO TMS" anlatılıyor. Hangisi görünsün?
- **Varsayılan:** "ZTO TMS"; logo ve sekme başlığı pilottan önce değişir (küçük iş, P1).
- **Cevap: tüm sayfalardaki "blackrose" değişecek. web sayfası zto-tms.com ancak uygulama zto Lojistik adı ile anılacak. . program içinde kullanılan tüm yorum ve sistem satırları lojistik olarak düzenlenecek. benim sana sorum : search üzerinden büyük küçük harf ayrımına dikkat ederek benim tarafımdan blackrose->lojistik değişimini replace yapayımmı ? p1 tamamlandıktan sonra. şuan arama sonrası : küçükharf blackrose ile 5728 sonuç çıkıyor. Blackrose aramasında 609 sonuç **

### G-9 — Mali müşavir görüşmesi
- **Soru:** Muhasebeyi etkileyen varsayımlar (alış/satış kuru, açılış faturalarında KDV, KDV ve tevkifat kodları, irsaliye türü, kur farkı faturası, kredi vergi/fon oranları, 3.12'deki Faz 12 kararları) için mali müşavirle kim, ne zaman görüşecek?
- **Varsayılan:** Siz görüşürsünüz; ben tek sayfalık soru listesini hazırlarım. Görüşme veri aktarımından (3.1) önce yapılır.
- **Cevap: şimdilik mali müşavir durumu yok. normal raporlar manuel gönderilir. p3 ten sonra konuşulacak.**

### G-10 — Pilot protokolü ve veri işleme sözleşmesi
- **Soru:** Pilot başlamadan müşteriyle yazılı bir pilot protokolü ve kişisel veri işleme (veri işleyen) sözleşmesi imzalanacak mı?
- **Varsayılan:** Evet. Sisteme gerçek sürücülerin T.C. no, adres, maaş ve (DA-5 ile) konum verisi girecek; sorumluluk sınırı yazılı olmalı. Metni hukukçunuz hazırlar; teknik eki (hangi veri, nerede, yedek, silme) ben veririm.
- **Cevap: sorun yok kvkk ve protokol p3 sonrası **

### G-11 — Kullanılmayan modüller
- **Soru:** Müşteri depo hizmeti vermiyor. Depo modülü bu kiracıda menüden kapatılsın mı?
- **Varsayılan:** Evet; gümrük modülü açık kalır (uluslararası sefer var). En basit yol rollerden depo izinlerini kaldırmaktır; menü izne göre çizildiği için kod gerekmez.
- **Cevap:**

### G-12 — Pilot sonrası ilk büyük iş
- **Soru:** Pilot sürerken hangisi önce gelsin: sürücü finansının çekirdeği (DA-9: maaş, avans mahsubu, harcırah) mı, sunumda söz verilen harita, gecikme uyarısı ve akıllı atama (DA-5, DA-4) mı?
- **Varsayılan:** Önce DA-9 çekirdeği (yaklaşık bir paket), ardından DA-5 ve DA-4. Gerekçe: Paket 4b'deki geçici "basit ödeme" ile para kaydı başlıyor; asıl yapı geciktikçe düzeltilecek kayıt birikir. Arvento erişim bilgileri ve harita hesabı bu arada hazırlanır, DA-5 beklemeden başlar.
- **Cevap:**

### G-13 — ZTO Fabrika entegrasyonunun zamanı
- **Soru:** Fabrika – TMS – Hal entegrasyonu (DA-12) ne zaman başlasın?
- **Varsayılan:** DA-5 ve DA-6'dan sonra (02'deki E4 sırası). Fabrika tarafı sizin için ticari olarak daha acilse, "talep → atama → durum → teslim" dilimi e-belgeyi ve haritayı beklemeden öne alınabilir (yaklaşık bir paket TMS + bir paket Fabrika).
- **Cevap: p3 sonrası **

### G-14 — Tablet ve telefon kullanımı (ofis ekranları)
- **Soru:** Ofis kullanıcıları (operasyon, yönetici) sistemi tablet ya da telefondan da kullanacak mı?
- **Varsayılan:** Hayır; ofis ekranları masaüstü içindir, dar ekranda yalnız "bozulmadan görünür" düzeyi sağlanır. Evet ise 14 px yoğunluk ve tabloların kart görünümü ayrıca planlanır.
- **Cevap: p3 sonrası **

### G-15 — ZTO finans ekranlarının çerçevesi
- **Soru:** ZTO finans ekranları yeni kabuğun içinde gri zeminde beyaz blok olarak mı kalsın, tam alan beyaz mı olsun? (04, soru 2)
- **Varsayılan:** Bugünkü gibi kalır.
- **Cevap:**
