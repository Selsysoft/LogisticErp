# 04 — Tasarım Yenileme Planı (DA-T)

**Tarih:** 2026-11-19 · **Sürüm:** 2 (yön seçildi: AdminLTE klasik düzeni) · **Müşteri maddesi:** 6
**Ayrıntı:** [ek/09_adminlte_uyarlama.md](ek/09_adminlte_uyarlama.md) (AdminLTE incelemesi, renk ve ölçü tabloları, bileşen eşlemesi), [ek/04_frontend_tasarim.md](ek/04_frontend_tasarim.md) (mevcut arayüz envanteri).

## Sorun ve hedef

Müşteri gözlemi: sayfalar çok düz, veriler birbirinden ayrışmıyor, görünüm "yapay zekâ üretimi" hissi veriyor.

Hedef: daha kurumsal bir görünüm; **derinlik ve ayrışma** (gri zemin üzerinde beyaz kutular, belirgin bölüm başlıkları, öne çıkan sayılar, renk ve ikonla ayırt edilen durumlar).

## Kararlar (ürün sahibi, 2026-11-19)

1. Yön: **AdminLTE klasik düzeni** (`adminlte.io/themes/AdminLTE`): koyu yan menü, dolu renkli üst çubuk, açık gri zemin, üstü renkli çizgili beyaz kutular.
2. **Renkler ZTO finans paletinden alınır**; iki görsel dil birbirinden çok ayrılmaz.
3. Yalnız **MUI ekranları** ve sürücü uygulaması değişir. ZTO finans ekranlarının içeriği olduğu gibi kalır.
4. Yan menü ve üst çubuk ZTO finans ekranlarını da sarar; **kabuğun değişmesi kabul**.
5. Üç yön arasından seçim yapılmaz; **tek yön beş temsilî ekranda hazırlanıp onaya sunulur**.
6. Birincil renk **ZTO'nun parlak mavisi** (`#007bff`).
7. Yazı tipi **Open Sans**; temel yazı **14 px**.
8. Yan menü **bölüm başlıklarıyla gruplanır**; modül sekmeleri sayfa üstünde kalır.
9. Detay sayfaları **"solda özet, sağda sekmeler" düzeniyle yeniden kurulur**.
10. Ana sayfa özet kutuları **beyaz kutu + renkli ikon ve çizgi** olur (tam renk dolgulu değil).

## AdminLTE'den ne alınıyor

İncelenen sürüm AdminLTE 2.4 (MIT lisanslı; Bootstrap 3 ve jQuery tabanlı). **Kodu kopyalanmaz**; yapı ve ölçüler MUI teması ve ortak React bileşenleriyle yeniden kurulur.

| AdminLTE öğesi | Ne yapıyor | Derinlik ve ayrışmaya katkısı |
|---|---|---|
| Kabuk | 50 px dolu üst çubuk, solunda logo kutusu; 230 px koyu yan menü; açık gri içerik zemini | Gezinme ile içerik net ayrılır |
| Yan menü | Bölüm başlıkları, ağaç menü, etkin öğede sol renk şeridi, sayaç rozetleri; ikon rayına daralır | Modüller gruplanır |
| İçerik başlığı | Sayfa adı + alt başlık, sağda kırıntı yolu | Kullanıcı nerede olduğunu görür |
| Kutu (box) | Beyaz panel, üstte 3 px renk çizgisi, çizgiyle ayrılmış başlık, sağda araç düğmeleri, gövde, alt bant | Her veri kümesi kendi yüzeyinde durur |
| Özet kutuları | Büyük rakam + etiket + ikon (renkli kutu ya da ikonlu beyaz kutu) | Sayılar öne çıkar |
| Tablo | Kutu içinde, başlık satırı ayrışık, sayfalama alt bantta | Liste ile süzgeç ayrılır |
| Profil düzeni | Solda özet kutusu, sağda sekmeli bölümler | Detay sayfasında öncelik oluşur |
| Zaman çizelgesi, callout, etiket | Olay akışı, vurgulu not, durum etiketi | Durumlar renkle okunur |

AdminLTE'den **alınmayanlar** ve nedeni:

- **Kendi renkleri.** Karar gereği palet ZTO'dan gelir. Ayrıca AdminLTE'nin beyaz yazılı renk çiftleri okunabilirlik eşiğinin altında (üst çubuk mavisi yaklaşık 3,7:1; bilgi ve uyarı renkleri yaklaşık 2,2:1).
- **Alt bilgi çubuğu.** ZTO finans sayfalarının yükseklik hesaplarını bozar; sürüm bilgisi kullanıcı menüsüne taşınır.
- **Sağ kontrol paneli, tam dolgulu ve degrade kutular.**
- **Source Sans Pro yazı tipi** (aşağıda soru 2).

## Renkler

ZTO finans stilleri AdminLTE kökenli değil; SB Admin ve Bootstrap 4 tabanlı. İki dil aynı "yönetim paneli" ailesinden olduğu için uyum kolay: MUI ekranları bugünkü gradyanlı ve yuvarlak görünümden çıkınca ZTO ekranlarına bugünkünden daha yakın durur.

Önerilen palet (yapı AdminLTE, renk kodları ZTO finans CSS'inden):

| Rol | Renk | Kaynak |
|---|---|---|
| Üst çubuk | `#007bff`, yazı beyaz | ZTO birincil mavisi |
| Logo kutusu | `#0062cc` | ZTO birincil düğme koyu tonu |
| Yan menü zemini | `#1e293b` | ZTO'nun en sık kullandığı koyu ton |
| Menü bölüm başlığı | zemin `#0f172a`, yazı `#94a3b8` | ZTO nötrleri |
| Menü bağlantısı | `#cbd5e1`; etkin öğede beyaz + sol 3 px `#007bff` şerit | ZTO yan menüsündeki etkin şerit |
| İçerik zemini | `#ecf0f5` | AdminLTE; ZTO grileriyle aynı aile |
| Kutu | `#ffffff`, gölge `0 1px 2px rgba(15,23,42,.12)` | — |
| Kutu üst çizgisi (3 px) | varsayılan `#cbd5e1`; birincil `#007bff`, başarı `#28a745`, uyarı `#ffc107`, tehlike `#dc3545`, bilgi `#17a2b8` | ZTO Bootstrap ana tonları |
| İç ayırıcı | `#e2e8f0` | ZTO'da en yaygın çizgi rengi |
| Birincil (düğme) | `#007bff`; üzerine gelince `#0069d9` | ZTO |
| Başarı / uyarı / tehlike / bilgi | `#218838` / `#ffc107` (koyu yazıyla) / `#dc3545` / `#117a8b` | ZTO düğme tonları |
| Tablo başlığı | `#f8fafc`, yazı `#475569` | ZTO |

Birincil renk kararı gereği düğme ve üst çubukta ZTO'nun parlak mavisi (`#007bff`) kullanılır; böylece MUI ve ZTO finans ekranlarındaki düğmeler aynı renkte olur. Bilinen ödünleşim: bu ton beyaz yazıyla 3,98:1 kontrast verir (küçük metin için önerilen eşik 4,5:1). Bu yüzden düğme ve üst çubuk yazıları kalın (600) tutulur; uzun metin bu zemin üzerine yazılmaz. Gradyan kullanılmaz.

## Ölçüler

| Değişken | AdminLTE | Önerilen | Not |
|---|---|---|---|
| Üst çubuk yüksekliği | 50 px | 56 px | Bugün 64/56; ZTO sayfalarının konum hesaplarıyla uyum |
| Yan menü genişliği | 230 px | 240 px | Değişmez; uzun Türkçe etiketler sığar |
| Daraltılmış menü | 50 px | 56 px | Düğmeyle; tercih hatırlanır |
| İçerik dolgusu, kutu arası | 15 px, 20 px | 16 px | |
| Köşe yarıçapı | 3 px | 4 px | ZTO düğme ve giriş alanlarıyla aynı |
| Kutu üst çizgisi | 3 px | 3 px | |
| Yazı tipi | Source Sans Pro | Open Sans (400, 600) | ZTO ile aynı aile; paket kurulu |
| Temel yazı | 14 px | 14 px | Bugün 16 px |
| Sayfa başlığı / kutu başlığı | — | 20 px / 16 px, kalın | |
| Gösterge rakamı | 38 px | 24–28 px, sabit genişlikli rakam | |
| Tablo satırı | yaklaşık 37 px | 37 px (sıkı 33 px) | |
| Giriş alanı, düğme | 34 px | 36 px | |
| Durum etiketi | — | 22 px, pastel zemin + koyu yazı | |
| Sürücü uygulaması dokunma hedefi | — | 48–56 px korunur | Yoğunluk sürücüye uygulanmaz; yalnız renk ve yüzey |

## Bileşen eşlemesi

| AdminLTE öğesi | Bizdeki karşılığı | Büyüklük |
|---|---|---|
| Üst çubuk, logo kutusu | Mevcut uygulama kabuğu | M |
| Yan menü, ağaç menü, rozetler | Mevcut kabuk; menü gruplanır | M |
| İçerik başlığı + kırıntı | Yeni sayfa başlığı ve modül yerleşimi bileşeni | M |
| Kutu ve varyantları | Yeni bölüm (yüzey) bileşeni | L |
| Renkli özet kutusu | Mevcut gösterge kutusuna vurgu varyantı | S |
| İkonlu özet kutusu | Mevcut gösterge kutusu ve ızgarası | M |
| Tablo + sayfalama | Mevcut ortak tablo | M |
| Form ve giriş alanları | Mevcut form diyaloğu; yeni form bölümü | M |
| Düğmeler, sekmeler, uyarılar, pencereler | Tema ayarı | S |
| Durum etiketi | Yeni durum etiketi + tek durum-renk sözlüğü | M |
| Zaman çizelgesi | Yeni bileşen | M |
| Profil / detay düzeni | Yeni detay yerleşimi ve ayrıntı listesi | L |
| Fatura / belge düzeni | Yeni belge sayfası bileşeni | M |
| Giriş ekranı | Mevcut ortalanmış kart | S |
| Sürücü ve SaaS kabukları | Mevcut yerleşimler | M |

Büyüklük: S = 1 güne kadar, M = birkaç gün, L = 1–2 hafta.

## Adımlar

### T0 — Hazırlık

- Aşağıdaki açık soruların kararı.
- Görsel taban görüntüleri: beş MUI sayfası, kabuk ve üç-dört ZTO finans ekranı, geniş ve dar ekranda. Geliştirme Windows, CI Linux olduğu için tabanlar yalnız CI ortamında üretilir.

### T1 — Tema (tek dosya, sayfaya dokunmadan)

- Palet, Open Sans, yazı ölçeği, 4 px köşe, gölgeler; düğme, kart, tablo hücresi, sekme, etiket, uyarı, pencere, giriş alanı ayarları. Gradyanlar düz renge çevrilir.
- **Sonuç:** 76 sayfanın tamamı renk, yazı tipi, köşe ve yoğunluk olarak dönüşür.

### T2 — Kabuk

- Üst çubuk (56 px, logo kutusu, kullanıcı menüsü), koyu ve gruplu yan menü, ikon rayına daraltma.
- ZTO finans ekranlarının kabuğa bağlanan stil eki ve ilgili testler güncellenir; ardından ZTO finans uçtan uca testlerinin tamamı koşulur.

### T3 — Ortak katman ve pilot

- Ortak bileşenler tek klasöre taşınır (sayfaların içe aktarma satırları değişmez); bölüm (kutu) bileşeni, tablo yüzeyi, yükleme iskeleti, boş durum.
- **Sonuç:** yaklaşık 40 liste sayfası kutulanır.
- Sayfa başlığı, kırıntı ve modül yerleşimi.
- **Pilot:** beş temsilî ekran (ana sayfa, sefer listesi, sefer detayı, "Yeni sefer" formu, kârlılık raporu) tam olarak dönüştürülür ve **onaya sunulur**. Onaydan sonra yayılım başlar.

### T4 — Sayfalara yayılım

Elle elden geçecek kümeler:

- **Ana sayfa ve göstergeler:** üst sırada özet kutuları, altında kutulu tablolar ve grafikler.
- **Detay sayfaları (12 ekran):** solda özet kutusu, sağda sekmeli bölümler.
- **Rapor sayfaları:** süzgeç kutusu, özet sırası, tablo kutusu.
- **Uzun formlar ve özel pencereler:** alanların kutularla gruplanması.
- **Durum etiketleri:** 10 dağınık renk tanımının tek sözlüğe bağlanması.
- **İkon geçişi:** eylem ve durumlara ikon.
- **Kimlik, SaaS konsolu, oturum dışı ekranlar** (giriş, müşteri takip sayfası).
- **Sürücü uygulaması:** renk ve yüzey; DA-10 ile birlikte.

Her küme sonrası uçtan uca testler koşulur ve görsel tabanlar yenilenir.

## Kaba büyüklük

İncelemeden çıkan tahminlerdir; açık sorulara göre değişir.

| Adım | Tahmin |
|---|---|
| T0–T2 hazırlık, tema, kabuk | yaklaşık 1 hafta |
| T3 ortak katman ve pilot | 1,5–2 hafta |
| T4 elle kümeler | 3,5–4,5 hafta |

Tek yön seçildiği için önceki plandaki üç yönlü vitrin (1–1,5 hafta) kalktı. Planlama panosu ve araç uygunluk ekranının zaman çizelgesi görünümüne çevrilmesi bu toplamın dışındadır (DA-4).

## Riskler

- **Kırılacağı bilinen testler:** kabuk testi içerik dolgusunu 24 px olarak arıyor; ZTO finans uçtan uca testi üst çubuk yüksekliğini 64 px bekliyor. İkisi T2'de güncellenir.
- **Gezinme testleri:** kırıntı yolu ikinci bir gezinme bölgesi olur; modül adını bağlantı olarak tekrar ederse 7 test dosyasındaki 18 menü seçicisi iki öğe bulur. Kırıntıdaki modül adı düz metin olmalı.
- **Daraltılmış menü:** yazı gizlenince bağlantının erişilebilir adı kaybolmamalı.
- **ZTO finans ekranları:** kabuk yüksekliği ve menü genişliği bu sayfaların konum hesaplarına giriyor; menü genişliği bu yüzden 240 px'te sabit tutuluyor.
- **Yoğunluk:** temel yazı 16 px'ten 14 px'e iniyor. Tablet ya da dokunmatik kullanım varsa gözden geçirilmeli.
- **Güvence:** bugün görsel regresyon testi yok; T0'daki taban görüntüleri bunun için.

## Diğer fazlarla ilişki

- **T1 ve T2, pilot eşiğinden (E1) önce yapılır.** DA-4'ten itibaren yazılacak yeni ekranlar (öneri paneli, harita, araç ve şoför dökümü, zimmet) doğrudan bu dille yazılır.
- **T3 ve T4 diğer fazlarla paralel yürür;** canlı kullanım yeni tema ve kabukla başlayabilir, elle kümeler sırayla dönüşür.

## Yanıt bekleyen sorular

1. **Ürün adı ve logo:** arayüzde "Blackrose Nakliye" yazıyor, müşteriye "ZTO TMS" anlatılıyor. Hangisi kullanılacak?
2. **ZTO finans ekranlarının çerçevesi:** gri zeminde dolgulu beyaz blok olarak mı kalsın, tam alan beyaz mı olsun? (Varsayım: bugünkü gibi kalır.)
3. **Tablet ve dokunmatik kullanım** var mı? Varsa 14 px yoğunluk ofis ekranları için ayrıca gözden geçirilir.
