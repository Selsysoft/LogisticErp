# 03 — Müşteri Talepleri: Hazırlık Değerlendirmesi

**Tarih:** 2026-11-19 · **Müşteri:** 75 araçlı nakliye firması (ZTO TMS kullanacak)
**Yöntem:** 11 madde 154 alt iddiaya bölündü; her biri kodda iki geçişle doğrulandı (ilk inceleme + bulguyu çürütmeye çalışan ikinci inceleme). Ekranlar tarayıcıda denenmedi.
**Ayrıntı:** her alt iddianın kanıtı, eksiği ve yapılacak işi [ek/](ek/) klasöründe. Plan: [02_DEVREYE_ALMA_FAZLARI.md](02_DEVREYE_ALMA_FAZLARI.md).

## Genel tablo

| # | Madde | VAR | KISMİ | EKSİK | Sonuç | Faz |
|---|---|---|---|---|---|---|
| 1 | Araç izlenebilirliği | 2 | 6 | 5 | Veri var, tek liste ve ekran yok | DA-2, DA-7 |
| 2 | Şoför izlenebilirliği | 2 | 3 | 9 | Sefer sayısı ve zamanında teslim var; km, yakıt, ücret yok | DA-7, DA-9 |
| 3 | Zimmet | 0 | 1 | 6 | Hiç yok | DA-8 |
| 4 | PWA altyapısı (iOS/Android) | 0 | 7 | 1 | Çekirdek var; telefonda denenmemiş, push yok | DA-10 |
| 5 | Sürücü uygulaması içeriği | 1 | 9 | 7 | Sefer ve teslim var; avans, prim, maaş, zimmet yok | DA-10 |
| 6 | Görsel tasarım | 2 | 15 | 1 | Ortak bileşen katmanı var, merkezi yönetim kısmi | [04](04_TASARIM_PLANI.md) |
| 7 | Kârlılık, tek giriş, hatırlatma, denetim izi | 9 | 13 | 1 | Büyük oranda var; "anında" ve "silinmez" sözcüklerinde boşluk | DA-1 |
| 8 | Tekliften tahsilata akış | 5 | 7 | 2 | Akış çalışıyor; e-posta, tek tık ve yasal e-belge eksik | DA-1, DA-6 |
| 9 | Ödeme takvimi ve onay | 1 | 4 | 1 | Dört göz kuralı var; onay kapsamı dar | DA-11 |
| 10 | Atama, canlı takip, gecikme uyarısı | 6 | 6 | 7 | Atama ve belge engeli var; harita, sağlayıcı, uyarı, öneri, puan yok | DA-4, DA-5 |
| 11 | ZTO Fabrika – TMS – ZTO-Hal | 0 | 5 | 9 | Entegrasyonun hiçbir parçası yazılmamış | DA-12 |

Madde 4'te bir alt iddia (üretim sunucusunun PWA yapılandırması) koddan doğrulanamadı.

## Müşteriye söylenip bugün doğru olmayan cümleler

Bunlar sunumda geçti ve kodda karşılığı yok ya da eksik. Öncelik sırasıyla:

| Söylenen | Gerçek durum | Faz |
|---|---|---|
| "Araçlar ZTO TMS haritasında görünür; Arvento ekranına ayrıca girmezsiniz." | Harita yok, hiçbir takip sağlayıcısına bağlantı yok. | DA-5 |
| "Araç planlanan varış saatine yetişemeyecekse sistem operasyonu uyarır." | Tahmini varış hesabı ve uyarı yok. | DA-5 |
| "Müşteri 'aracım nerede?' diye aramaz." | Takip sayfası yalnız durum adımlarını gösterir; konum ve tahmini varış yok. | DA-5 |
| "Yolda gelmekte olan uygun araç ve sürücüler de listelenir." | Bu kaynaklar atanabiliyor, ama yolda oldukları, nerede ve ne zaman boşalacakları gösterilmiyor. | DA-4 |
| "Teklif PDF olarak e-postayla gider." | "Gönder" yalnız durumu işaretler ve PDF'i arşivler; e-posta gitmez. | DA-1 |
| "Teklif tek tıkla sefere döner." | Dönüştürme eylemi yok; yeni sefer formunda bilgiler yeniden yazılır, teklif satırı seçilip yalnız fiyat taşınır. | DA-1 |
| "Navlun faturası kesilir." / "İrsaliye sefere bağlıdır." | Belgeler uygulama içi; yasal e-Fatura ve e-İrsaliye gönderimi üretimde çalışmaz. | DA-6 |
| "Her aracın, müşterinin ve güzergâhın kârı anında görünür." | Sefer bazında tahmini kâr anında görünür; müşteri, araç ve güzergâh kırılımları yalnız faturası kesilmiş seferleri sayar. | DA-1 |
| "Belgesi dolan araç sefere atanamaz." | Muayene ve trafik sigortası engeller; kasko, K belgesi, U-ETT ve egzozda ne engel ne uyarı var. | DA-1 |
| "Ödemeler onaya gider." | Yalnız plan üzerinden yapılan ödeme onaya girer; doğrudan ödeme, çekle ödeme, araç gideri ve sürücü avansı onaysız geçer. | DA-11 |

## Madde madde

### 1. Araç izlenebilirliği

- **Var:** araç kartı ve detay ekranı; araç bazında ortalama tüketim (L/100 km) ve anormal tüketim işareti; dönem bazında toplam km başı maliyet. Her etapta araç, dorse ve sürücü kayıtlı.
- **Eksik:** bir aracın sefer, yakıt, bakım, masraf ve geçişlerini tek kronolojik listede gösteren döküm; araca göre sefer listesi; ortalama yakıt birim fiyatı (TL/L); bu listelerin Excel/PDF çıktısı; kalıcı araç–sürücü eşlemesi; zimmet.
- **Geliştirilmeli:**
  - Sefer başına yakıt: yakıt sefere bağlanabiliyor ama litre toplamı hiçbir ekranda yok, sürücü uygulamasından girilen yakıt tüketim hesabına girmiyor, kapanmış sefere sonradan yakıt bağlanamıyor.
  - Km: sefer km'si planlanan mesafedir ve boş kalabilir; sefer başı/sonu sayaç değeri alınmıyor, araç kartından km girilemiyor.
  - Masraflar üç ayrı kayıt türünde duruyor; araç detayında yalnız yakıt tablosu var.

### 2. Şoför izlenebilirliği

- **Var:** dönemde gidilen sefer sayısı; zamanında teslim oranı.
- **Eksik:** sürücünün sefer listesi; toplam ve ortalama km; sürücüye atfedilen yakıt tüketimi; sabit maaş kaydı; sefer primi kuralı ve hesabı; maaş performansı (ödenen ücret ↔ sefer, km, ciro); ceza ve hasar kaydı; performans puanı.
- **Geliştirilmeli:** sürücü detayında döküm (sefer, masraf, avans, harcırah); sefer sonrası masraf ortalaması; avansın sefere bağlanması ve masrafla mahsubu; harcırahın kurala göre otomatik hesabı.
- **Not:** sürücü avansını bugün filo düzenleme yetkisi olan herkes finans onayı olmadan kasa ya da bankadan çıkarabiliyor.

### 3. Zimmet

- **Eksik:** demirbaş tanımı, araca ve sürücüye zimmet, iade ve geçmiş, zimmet listesi ekranı ve tutanağı. Depo modülü bu amaçla kullanılamaz (stok müşteri carisine bağlı).
- **Kural (2026-11-19 kararı):** araca zimmetlenen kalem aynı anda onu teslim alan şoförün adına da kayıtlıdır; aracın sürücüsü değişince devir-teslim yapılır. Bu, kalıcı araç–sürücü eşlemesini ön koşul yapar.
- **Kısmen var:** kayıp ya da hasarlı kalemin bedeli, sürücünün personel carisine Borç/Alacak belgesiyle elle yazılabiliyor; zimmet kaydına bağlı değil.

### 4. PWA altyapısı, iOS ve Android

- **Var olan çekirdek:** manifest, elle yazılmış service worker, çevrimdışı işlem kuyruğu ve sunucuda tekrar önleme, imza tuvali, kamera girişi.
- **Geliştirilmeli:** PNG ve maskable ikon yok (yalnız SVG); iOS ana ekran etiketleri eksik; service worker ana paketi ilk açılışta önbelleğe almıyor ve ikon/manifest güncellemesi eski cihazlara ulaşmıyor; kuyrukta sürekli hata alan ilk işlem arkasındakileri durduruyor.
- **Eksik:** push bildirimi. iOS'ta push için uygulamanın ana ekrana kurulmuş olması gerekir.
- **Platform sınırı:** PWA telefon kilitliyken konum gönderemez; canlı konum araç takip cihazından gelmelidir (DA-5).
- **Denenmemiş:** gerçek telefonda kamera, parmakla imza ve iOS davranışı; üretim sunucusunun PWA yapılandırması.

### 5. Sürücü uygulamasının içeriği

- **Var:** sefer durum bildirimi, imza ve fotoğrafla teslim, sefer masrafı girişi ve ofis onayı.
- **Geliştirilmeli:**
  - Geçmiş ve gelecek seferler görünüyor, ama sürücü atanmış seferi ancak ofis seferi elle "Planlandı" durumuna alınca görüyor.
  - Sürücü rolü sürücü alanına yönleniyor; kısıt ve hesap açma akışı sıkılaştırılmalı. Sürücü hesabını bugün yalnız Patron rolü açabiliyor.
  - 75 sürücü hesabı plan kullanıcı sınırına sayılıyor.
  - Yeni sefer bildirimi yalnız uygulama açıkken 60 saniyelik yoklamayla geliyor.
- **Eksik:** avans bakiyesi ve hareketleri; avans talebi (tutar, neden, onay); sefer primi; maaş; zimmet listesi; çok dil.

### 6. Görsel tasarım

- **Durum:** 76 MUI sayfası var; tablo, bölüm başlığı, form diyaloğu ve yükleme/boş durum bileşenleri ortak ve yaygın kullanılıyor. "Düzlüğün" kaynağı yüzey yokluğu: sayfalarda kart/yüzey katmanı hemen hiç kullanılmamış, sayılar ve durum renkleri merkezi yönetilmiyor.
- **Karar:** derinlik ve ayrışma hedeflenir; yalnız MUI ekranları ve sürücü uygulaması değişir, ZTO finans ekranlarının içeriği olduğu gibi kalır. Yön seçildi: AdminLTE klasik düzeni, renkler ZTO finans paletinden.
- **Plan:** [04_TASARIM_PLANI.md](04_TASARIM_PLANI.md).

### 7. Kârlılık, tek giriş, hatırlatma, ters kayıt, denetim izi

- **Var (9 alt iddia):** sefer kârı (yoldaki sefer dahil, tahmini), müşteri ve güzergâh kârı; fatura, yakıt ve taşeron giderinin cariye kendiliğinden işlenmesi; belge hatırlatma; belgesi dolan sürücünün atanamaması (ehliyet, SRC, psikoteknik); günlük özet e-postası.
- **Geliştirilmeli:**
  - Kırılımlı kârlılık faturası kesilmemiş seferleri kapsamıyor; araç kırılımı dorseyi saymıyor.
  - Öz filoda kâra sürücü maaşı, bakım payı ve amortisman girmiyor.
  - Harcırah elle giriliyor; HGS/OGS içe aktarımında sefer bulunamazsa satır eşleşmiyor.
  - Araçta kasko, K belgesi, U-ETT ve egzoz atamada denetlenmiyor.
  - İki ayrı nakit akış öngörüsü var (MUI ve ZTO); hiçbiri fatura, ödeme planı, çek ve senedi tek net tutarda toplamıyor.
  - Silme: iş kayıtlarında fiziksel silinen tek tablo güzergâh mesafe satırı; diğer silmeler yumuşak, ama denetim olayı yazmıyor.
  - Denetim izi kimlik, organizasyon ve finans olaylarında geniş; sefer, araç, sürücü, tarife değişikliklerinde alan düzeyinde eski/yeni değer yok, ekranda süzgeç yok.
- **Eksik:** hatalı girilen sefer bilgisinin (fiyat, müşteri, güzergâh, tarih) sonradan düzeltilmesi.

### 8. Tekliften tahsilata akış

- **Var:** tarifeden fiyat hesabı; araç, dorse ve sürücü ataması; sefere bağlı CMR; gelirin cariye kendiliğinden işlenmesi; tahsilatta banka/kasa ve carinin aynı işlemde güncellenmesi.
- **Geliştirilmeli:**
  - Teklif e-postası ve tek tıkla sefere dönüştürme (yukarıdaki tabloda).
  - Teslimde imza sürücü uygulamasında zorunlu, fotoğraf isteğe bağlı; web tarafında imzalı belge zorunlu değil.
  - Bir sefere bir fatura; dönemsel ya da çok seferli fatura yok.
  - Fatura eşleştirme ZTO ekranında vade sırasıyla otomatik dolduruyor; MUI ekranında yok ve fatura "ödendi" olarak kapanmıyor.
- **Eksik:** yasal e-Fatura/e-Arşiv; açılmış seferin düzenlenmesi.

### 9. Ödeme takvimi ve onay

- **Var:** planı giren kişi kendi planını onaylayamaz (kodda ve testte).
- **Geliştirilmeli:** onay yalnız plan üzerinden ödemede zorunlu; tutar eşiği ve kademeli onay yok; fazla ödeme uyarısı ve eksik fatura tutarı var ama uyarı düzeyinde ve her ekranda aynı değil.
- **Eksik:** ZTO finans menüsündeki "Tüm Planlar" ve "Ödeme Onay" (Faz 12.4 yazılmadı). Onay bugün yalnız MUI ekranından verilebilir.

### 10. Atama, canlı takip, gecikme uyarısı — mutlaka yapılacak

- **Var:** çekici, dorse ve sürücünün tek işlemde atanması; çakışma ve müsaitlik denetimi; muayene, sigorta, ehliyet ve SRC engeli; yola çıkış ve teslim e-postası; telefondan imza ve fotoğrafla teslim.
- **Geliştirilmeli:**
  - Adaylar araç tipi, kapasite, soğutma gibi uygunluk ölçütlerine göre süzülmüyor (ADR hariç).
  - Öneri kendiliğinden gelmiyor: sefer kaydedilip her etap için diyalog açılmalı; 75 araç ve dorseler üç ayrı düz listede.
  - Teslim evrakı ofise sürücünün bağlantısı varsa hemen düşer; ofis ekranı kendiliğinden yenilenmez.
- **Eksik:** harita; Arvento ve diğer sağlayıcılardan otomatik konum; varış gecikme uyarısı; performans puanı ve puana göre sıralama; firma başına birden çok takip sağlayıcısı ayarı; araç kartında sağlayıcı seçimi ve cihaz seri numarası; aracın alışılmış sürücüsü ve dorsesi.
- **Puan için bugün var olan veri:** zamanında teslim, sefer sayısı, belge durumu, yakıt tüketimi, bakım/onarım gideri, masraf beyanları. **Olmayan:** ceza, hasar/kaza, gerçekleşen km, şikâyet.

### 11. ZTO Fabrika – ZTO TMS – ZTO-Hal

- **Var olan yalnız TMS içi parçalar:** sefer, atama, durum makinesi, teslim kanıtı, konum saklama, müşteriye e-posta ve takip bağlantısı.
- **Eksik:** dış sistemden talep kabul eden uç; gelen talep kutusu; partner sistem tanımı ve makineler arası kimlik doğrulama; seferde dış referans ve tekrar önleme; giden olay kuyruğu ve imzalı webhook; tahmini varış; talep güncelleme/iptal.
- **ZTO Fabrika tarafı:** plaka, dorse ve şoför bugün elle giriliyor; TMS'e yönelik bağlantı yok. Depoda dışarıdan çağrılabilen bir `api/*` katmanı var; ayrıntılı plan sonraya bırakıldı.
- **Karar (2026-11-19):** üç uygulama birbiriyle haberleşecek; TMS'te tek ortak entegrasyon katmanı kurulacak.

## Yanıt bekleyen sorular

Planın kapsamını ya da sırasını değiştirenler. Tam liste eklerin "Açık sorular" bölümlerinde.

**Ücret ve sürücü finansı**
1. Bordro bu sistemde mi hesaplanacak, yoksa dışarıda hesaplanıp buraya yalnız aylık sabit ücret ve ödenen tutar mı girilecek? İkincisi maaş performansını çok öne çeker. şimdilik dışarda hesaplansın ve ödenecek tutar olarak yazılsın . ek olarak para asgari resmi  ve elden özel ödeme olarak 2 parça ödenebilir.
 bu yüzden maaş tanımında 2 giriş olmalı. ödeme sonrası ana ödeme tamam, ek ödeme kaldığı anlaşılsın. 
2. Sefer primi neye göre belirleniyor (sefer başı sabit, km bandı, güzergâh, yurt içi/dışı) ve hangi koşula bağlı (zamanında, hasarsız teslim)? zorunlu sefer primi yok. sefer harcırahı olabilir. sefer primi seçeneği olsun ödeme sırasında yazılsın .
 şöför cari kartı içinde seçili tarihler içinde ( sıtandart son 3 ay gelir) toplam maaş kartı - toplam alınan harcırah - toplam kazılan prim- kalan maaş ödemesi (resmi  ve elden alt alta) - toplam yapılan ödeme gibi kartlar olsun. 
3. Harcırah kuralı nedir (gün başı, sefer başı, yurt içi/dışı)? evet.
4. Avansı kim onaylar; sefer avansı ve maaş avansı ayrı mı; avans masraftan mı maaştan mı düşülür? avans ana maaştan düşmez ( resmi) elden alınan maaştan düşer. mobil uygulama üzeridnen avans harcırah ödeme talebi sebebi gibi admine döküman forograf yüklemeli talep oluşmalı. onaylanması durumunda onaylı rakam isterse değişterek , şirket hesabından mı şöföre borç -avans olarak mı seçeneği olmalı. iki seçenekte aynı anda yapılabilir. ( örnek: söför kendi hatası yüzünden lastik patlattı. uygulamadan görsel yükler lastikçi faturası yükler. masraf yarı yarıya şirket ve söför hesabından karşılanır. yapılan bu iki ödeme finans ödemeler sayfasında ayrıca beklemede olarak üstte belirir. finans rolüne sahip kişiler banka veya kasa aracılışı ile bu işlemi gerçekleştirince carilere işlenir. ) 

**Km ve yakıt**
5. Sefer km'sinin kaynağı ne olacak: sürücünün girdiği sayaç, araç takip km'si, güzergâh tablosu? operasyon biriminin yazdığı km bilgisi olmalı. 
6. Yakıt nasıl alınıyor (yakıt kartı, anlaşmalı istasyon, cepten ödeme) ve bir depo birden çok sefere yayıldığında nasıl paylaştırılacak? hepsi olmalı. yakıt seçilince söför ödedi nakit ödedi -Ulusal Taşıt Tanıma Sistemi (UTTS)- anlaşmalı istasyon ve hangi istasyon . (anlaşmalı istasyonlar carisi ve tanımlaması olmalı. )

**Zimmet**
7. Araçta tanımlı sürücü yokken araca zimmet verilebilir mi; dönüşümlü iki sürücüde kimin adına yazılır? araç zimmeti araç içinde zimmet eklerken eğer dropdown menüden sürücü seçerse sürücüye yazılır ve düzenlenebilir olmalı. açıklama kısmına 2. sürücü varsa elle manuel yazılır. 
8. Tutanak ıslak imzalı PDF mi, sürücünün uygulamadan onayı mı? zimmet dökümanı indirilebilir olur. pdf indirme +  pwa içinden sürücüde de görünür. 
9. Kayıp ya da hasar bedeli sürücüye rücu edilip maaştan kesilecek mi? evet . kaza- kayıp - trafik cezası -araç masrafları - ekleme menülerinden sürücüye yaz seçeneği varsa ve sürücü seçilirse masraf turarı belirterek sürücüye yazılır. 1 milyon masraftan 200 bin yazılabilir. sürücünün elden aldığı maaştan düşer her ay ödellikle elden maaş tanımlanırken sürücünün şirkete borçlu olduğu altta bilgi yazar. ancak elden maaşı tam alabilir. sürücü borcu kapanana kadar bir sonraki ay aynı uyarı belirir.

**Sürücü uygulaması**
10. Sürücülerin e-posta adresi var mı; yoksa giriş nasıl olacak (telefon numarası + şifre, SMS kodu)? evet vardır. ancak admin sayfasından şifre tanımlaması olmalı . kullanıcılarının tümünün bu seçeneği olmalı şifre değiştirilmeli , kullanıcı devre dışı bırakılmalı vs. işlemleri yapılmalı. 
11. Telefon dağılımı (iOS/Android, en eski sürüm) ve test için gerçek cihaz? şimdilik pwa sonra yapılacak. pwa adımı yapılacağı zaman temel kurulum sonrası test yapılır. 
12. Sürücü hesapları plan kullanıcı sınırına ve fiyatına dahil mi? tüm opsiyonlar bizim şirket tanımı alanımızdan düzenlebilir olmalı. kullanıcı sayısı şöför sayısı . şuanki müşterimiz sistemde demo görünüyor ancak gerçek müşteri .daha sonra demo ifadeleri düzenlenecek. 

**Atama ve puan**
13. Sıralamada aracın sabit sürücüsü mü, puanı en yüksek uygun sürücü mü öncelikli? sabt sürücü. ancak her sürücünün herzaman yanında puanı parantez içinde görünmeli. aynı şekilde araç puanı varsa yenilik fiziki yapısı yakıt tasarrufu gibi verilere göre puanı yazmalı. 
14. Puan sürücüye de gösterilecek mi; hangi dönem üzerinden hesaplanacak? sürücüye puan gösterilemesin. ileride belki . 

**Araç takip**
15. Arvento dışında hangi sağlayıcılar kullanılıyor; API erişim bilgileri alınabilir mi? api dökümantasyonu var. docs\devreye-alma\ARVENTO Vehicle Tracking Reports Web Services_v1_5 (2).pdf
