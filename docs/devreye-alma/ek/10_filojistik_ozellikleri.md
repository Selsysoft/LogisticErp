# Ek 10 — Filojistik özellik listesi

> Kaynak: filojistik.org/Ozellikler.aspx, menüdeki 16 özellik sayfası, 13 ayrıntı sayfası ve fiyat tablosu (2026-11-19). Görsel kartlardaki yazılar dahildir. Bu liste rakibin anlattığı özelliklerdir; ürünlerinin gerçekte nasıl çalıştığı denenmedi. Karşılaştırma ve plan: [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md).

## Erişim notları

OKUNAN SAYFALAR (hepsi HTTP 200, filojistik.org içinde): Ozellikler.aspx (ana sayfa) + menüdeki 16 özellik sayfası (SeferEmri, RotaYonetimi, GelirGider, DijitalEvrak, PiyasaAraclari, TopluFaturalama, CokFirmaliEFatura, EDonusum, AracFilo, PersonelIK, CariHesap, UrunStok, KasaBanka, Raporlar, YetkiYonetimi, MobilUygulama) + 13 OzellikDetay.aspx sayfası (O=19197..19207, 8914, 8927) + Fiyatlar.aspx (paket/özellik tablosu, işaretleriyle birlikte).
OKUNAN GÖRSELLER (71 dosya indirildi): 23 SVG illüstrasyon/kart (Ozellikler sayfasındaki ill-*.svg, konsolide-*.svg, cokfirma-*.svg, sefer-emri-*.svg, e-belge svg) — içlerindeki tüm <text> etiketleri metin olarak çıkarıldı (görsel olarak render edilmedi; yerleşim değil yalnız yazılar okundu). 40 ekran görüntüsü (images/EHD_Dosyalari/*.png, *.webp) ve 7 mobil uygulama ekranı (images/mobil/*.webp) Read aracıyla tek tek açılıp okundu.
OKUNAMAYAN / BOŞ: images/EHD_Dosyalari/rapor-analiz-dashboard.svg içinde yazı yok (yalnız çizim), içerik çıkarılamadı. assets/images/modern-hero.webp süs fotoğrafı (yazı yok). e-fatura-gonderim.png ve piyasa-sevkiyat-liste.png ekranları alttan kesik; yalnız görünen kısım okundu. Satır işlem ikonlarının (ikon-only düğmeler) anlamı yazısız olduğu için tahmin edilmedi.
BAKILMAYAN: Default.aspx (ana sayfa), Blog.aspx, SayfaDetay (Hakkımızda, TİO, KVKK vb.), Iletisim, SiziArayalim; site dışı: app.filojistik.org demo uygulaması, Google Play sayfası, divizyon.com. Logo, mağaza rozetleri, referans logoları atlandı.
NOTLAR: (1) Sayfada "canlı takip / son konum / tahmini varış" yalnız Ozellikler sayfasındaki sefer illüstrasyonunda geçiyor; metinlerde araç takip cihazı/telematik entegrasyonu anlatılmıyor (F12). (2) "Stok kritik seviye / min. stok" ve "depo doluluğu" yalnız illüstrasyonda var (F62). (3) Fiyatlar tablosundaki "Online Ödeme" satırı işaretsiz; abonelik ödeme bölümü başlığı gibi duruyor, özellik olarak yazılmadı. (4) "Çek & Senet Takibi" yalnız Fiyatlar tablosunda ve sefer listesi "satır içi çek" ifadesinde geçiyor; ayrıntı sayfası yok. (5) Ekran görüntüsünde e-belge entegratörü olarak Nilvera görünüyor. (6) Lastik takibi ayrı modül olarak yok; yalnız araç kârlılık raporunda "Lastik" gider kolonu var.
GEÇİCİ DOSYALAR: (geçici indirme klasörü) (html/ ham sayfalar ve .txt dökümleri, img/ görseller, ALL.txt birleşik metin). Proje dosyalarına dokunulmadı.

## Dinamik Sefer Emri

**F01 — Tek dinamik sefer ekranı (çok taşıma modeli)** (metin + görsel)

15'e yakın ayrı sefer ekranı yerine firmaya göre şekillenen tek ekran. Modeller: dağıtım ağı, parsiyel, maden, hafriyat/toprak, otomotiv lojistiği, araç taşıma, otobüs/hat, dövizli ihracat, rotalı giriş, tek yön, faturalandırma, + firmaya özel. Listede görünecek kolonlar ve girilecek özel alanlar firma ayarından gelir.

**F02 — Kapsamlı sefer girişi: sefer + fatura + yakıt + harcırah tek kayıtta** (metin + görsel)

Tek formda: sefer tarihi (önceki/sonraki gün düğmesi), yurt içi/dışı seçimi, durum (Açık), sefer no (S-0454); araç (seçince şoför otomatik), sürücü, çıkış KM, dönüş KM; gönderici cari + il/ilçe; ürün, miktar, birim, yükleme tarihi, teslim tarihi; alıcı cari + il/ilçe. Nakliye bedeli faturası: borçlu cari, ürün/hizmet, işlem tipi, fatura tarihi/no, KDV, para birimi, miktar, fiyat, tevkifat %, tevkifat tutarı, tevkifata tabi işlem tutarı, hesaplanan KDV, toplam net/KDV/brüt, ödenecek tutar. Akaryakıt gideri: akaryakıt firması carisi, yakıt ürünü, tarih, fiş no, KDV, para birimi, miktar, fiyat, toplamlar, ödeme kasası. Personel harcırahı: sürücü, kasa, tarih, para birimi, tutar. Notlar. Sonradan da sefere fatura/yakıt/harcırah/ödeme-tahsilat eklenebilir.

**F03 — Sade ve hızlı sefer girişi** (metin + görsel)

Sadeleştirilmiş form: lokasyon bazlı gönderen/alıcı (nereden–nereye + ilçe), ürün, miktar-tonaj, birim, birim fiyat, toplam tutar, yükleme/teslim tarihi, fatura no ve muhasebe açıklaması, sevkiyat notu. Form içinden '+ Araç Ekle' ve '+ Cari Hesap / Sürücü Ekle' hızlı tanım düğmeleri.

**F04 — Çoklu yük ve fiş girişi** (metin + görsel)

Tek sefer kaydında 12'ye kadar tonaj (Tonaj-1..12) ve 12 fiş numarası; gönderen/alıcı cari, ürün, birim, KM, sevkiyat durumu; akaryakıt bedeli (ödeme kasası) ve nakliye bedeli (tahsilat kasası) ayrı ayrı; personel harcırahı; operasyon birimi notları.

**F05 — Araç taşıma / şasi (VIN) takipli sefer** (metin + görsel)

Oto taşıyıcı işleri için: şasi no/VIN listesi ve yük numaraları, ürün/araç türü, yük miktarı, birim, şube seçimi, kilometre; akaryakıt gideri (miktar/litre), personel harcırahı (birim fiyat × miktar). Her araç VIN ile izlenir.

**F06 — Esnek navlun hesabı ve fiyat önerisi** (metin)

Navlun tonaj, kilometre veya elle belirlenir. Ürün seçilince satış fiyatı önerilir; müşteriye tanımlı fiyat çarpanı otomatik uygulanır.

**F07 — Öz mal + piyasa (kiralık) araç aynı sefer kaydında, marj görünümü** (metin + görsel)

Kendi aracıyla ve piyasadan tutulan araçla yapılan iş tek sefer kaydında; satış ile taşıyıcıya ödeme yan yana, kâr marjı görünür. Görselde: öz mal sefer (müşteri satışı − yakıt&masraf − şoför hakedişi = net kâr, % marj) ile piyasa seferi (müşteri satışı − taşıyıcı ödemesi − sigorta&masraf = komisyon/marj) karşılaştırması; hakediş & ödemeler listesi (şoför hakedişi, taşıyıcı ödemesi; durum Ödendi / Onayda).

**F08 — Dönüş yükü / boş dönüş takibi** (metin)

Her seferde dönüş durumu (boş döndü / yük alarak döndü) kaydedilir ve raporlanır. Gidiş ve dönüş yükü aynı ya da farklı işletme için ayrı ayrı kaydedilir; atıl kilometre maliyeti görünür olur.

**F09 — e-Belge kesilmiş seferde silme koruması** (metin)

e-Fatura, e-Arşiv veya e-İrsaliye kesilmiş sefer silinemez.

**F10 — Belge galerisi, sevk fişi PDF ve WhatsApp gönderimi** (metin + görsel)

İrsaliye, kantar fişi, fotoğraf ve sefer evrakı sefere bağlı tek galeride. Sevk fişi tek tıkla PDF üretilir ve WhatsApp ile şoföre gönderilir.

**F11 — Sefer listesi ekranı (statü, satır içi işlemler, muhasebe özeti)** (metin + görsel)

Renkli dinamik statü lejantı; durum sekmeleri ve sayıları (Tümü, Yolda, Yük Alındı, Tamamlandı, Planlandı); satır içi fatura / fiş / ödeme / çek / belge; muhasebe özeti + Satış / Alış / Marj (günlük özet, marj %, haftalık ciro); fatura, irsaliye ve belge no ile canlı arama; sayfalı hızlı liste. Satır işlem menüsü: Sefer Bilgisi Güncelle, Yük Bilgileri Güncelle/Ekle, Kaydı Sil, Fatura Ekle, Ödeme-Tahsilat Ekle, Belge Yükle. Satırda: sefer no, tarih, plaka + araç tipi (TIR/KAMYON), sürücü, gönderen/alıcı, çıkış-varış ili, ürün ve miktar, harcırah notu.

**F12 — Canlı takip paneli (yalnız illüstrasyonda)** (görsel)

Ozellikler sayfası sefer kartı görselinde: aktif/yolda sefer sayısı, bugün tamamlanan, bugünkü toplam mesafe (km), seçili seferin güzergâhı, ilerleme %, mesafe, tahmini varış saati, 'son konum 2 dk önce güncellendi'. Metinlerde araç takip/telematik entegrasyonu anlatılmıyor.

**F13 — Dövizli sefer (ihracat)** (metin + görsel)

Nakliye faturası, akaryakıt, harcırah ve fiş bölümlerinde para birimi ve kur girişi; TL dışı işler aynı ekrandan. Fatura kaleminde dövizli fiyat ($-€) alanı.

**F14 — Sektöre özel alanlar (maden/hafriyat, otomotiv, dağıtım)** (metin)

Maden/hafriyat: işletme bazlı farklı fiyat ve koşullar, irsaliye takibi, yüklü tonaj. Otomotiv/araç taşıma: taşınan araç bilgisi, sürücü-araç-kilometre, şube kırılımı. Dağıtım ağı: her durak için gönderen/alıcı ve tonaj bazlı navlun.

## Rota ve Çoklu Teslimat

**F15 — Çok duraklı sefer (durak bazlı rota bilgisi)** (metin + görsel)

Bir sefere birden çok alım/teslim durağı. Her durak için: gönderici cari, alım tarihi, teslim tarihi; gönderici il/ilçe, enlem, boylam, GPS adresi; alıcı cari, alıcı açıklama, alıcı il/ilçe, enlem, boylam, GPS adresi; ürün, sıra no, rota yönü, miktar, birim, rota açıklama. Durak listesi kolonları: alım/teslim tarihi, gönderen, gönderen adres, ürün-tonaj-desi, alıcı, alıcı adres, açıklamalar, işlemler.

**F16 — Renkli durak statüsü ve yük sevkiyat durumu** (metin + görsel)

Her durak dört statüden biriyle renkli izlenir: Planlandı, Yük Alınacak, Tamamlandı, Araç Arızalandı. Sefer için yük sevkiyat durumu seçimi; saha güncelledikçe ofis anlık görür.

**F17 — Durak bazlı teslim fişi ve belge bağlama** (metin + görsel)

Durak satırında düzenle, sil, belge yükle, durum değiştir, fiş/belge, yazdır ve ödeme işlemleri; teslim fişi ve belge durağa/sefere bağlanır.

**F18 — Rota özeti (yalnız illüstrasyonda)** (görsel)

Rota kartı görselinde: durak sayısı, teslim edilen / bekleyen durak sayısı, toplam km, tahmini süre; durak tipleri ÇIKIŞ / ARA DURAK / VARIŞ; durak başına gönderen → alıcı, ürün ve tonaj, durum (Teslim edildi / Bekliyor).

## Sefer Gelir-Gider

**F19 — Sefere bağlı fatura girişi** (metin + görsel)

Sefer üzerinden fatura eklenir; KDV ve tevkifat otomatik; tutar cariye ve kasaya işlenir. Form: cari, işlem tipi (ör. Akaryakıt Alımı), fatura tarihi/no, para birimi, kur; ürün/stok, depo, KDV oranı, miktar, fiyat, iskonto % ve tutarı, tevkifat % ve tutarı, tevkifata tabi işlem tutarı, hesaplanan KDV, net/KDV/toplam/ödenecek; eklenen ürün kalemleri tablosu ve toplamlar; sefere bağlı mevcut faturalar arasında seçim.

**F20 — Sefer gider kalemleri (yakıt, harcırah, HGS, ceza, diğer)** (metin + görsel)

Akaryakıt, sürücü harcırahı (personelin carisine otomatik işlenir), otoyol-köprü (HGS) geçişi, trafik cezası ve diğer masraflar sefere veya araca bağlı kaydedilir; her kalem ilgili cari ve kasaya otomatik işlenir.

**F21 — Sefer bazlı ödeme/tahsilat (cari hareket) girişi** (metin + görsel)

Seferin altında cari hareket: cari hesap, işlem türü (Nakliye Tahsilatı, Akaryakıt Ödemesi, Harcırah), kasa, işlem tarihi, tutar, para birimi, açıklama; sefere ait hareket listesi (düzenle/sil).

**F22 — Sefer bazlı veya genel gider seçimi** (metin)

Gider doğrudan sefere bağlanır ya da genel gider (ofis, kira, sabit giderler, toplu masraflar) olarak işlenir; genel giderler ayrı raporlanır, ikisi de aynı cari/kasa altyapısına yazar.

**F23 — Sefer bazlı kâr-zarar** (metin + görsel)

Sefer başına gelir (nakliye faturası) − giderler (yakıt, harcırah, otoyol/köprü, ceza, komisyon) = net kâr ve kâr marjı %; satış / maliyet / marj; sefer, araç, güzergâh, taşıyıcı ve müşteri bazlı kârlılık; raporlara otomatik yansır.

## Dijital Evrak

**F24 — Sefere bağlı dijital evrak arşivi** (metin + görsel)

Her sefere sınırsız belge: belge tipi seçimi, belge no/açıklama, dosya yükleme; yüklenen belgeler sefer kaydında önizlenir, indirilir, paylaşılır, silinir (ör. kantar fişi: tartım I-II, net, plaka, şoför). Ofisten veya sürücü mobil uygulamasından yüklenir. Dosya türleri JPG, PDF, PNG.

**F25 — Firmaya özel belge tipleri** (metin + görsel)

Belge tipleri tanım ekranı (belge tipi + belge türü, ekle/düzenle/sil). Hazır tipler: Araç Arızası, Boşaltma Evrağı, Dolum Evrağı, Fatura-Fiş, Kantar Fişi, Karma/Diğer Belgeler, Teslim Evrağı; istenildiği kadar yeni tip eklenir.

## Faturalama

**F26 — Konsolide (toplu) faturalama: N sefer → 1 fatura** (metin + görsel)

Gönderen/müşteri ve tarih aralığı (isteğe bağlı araç, şoför, sefer no filtresi) seçilir; dönemin faturalanmamış seferleri listelenir (tarih, güzergâh, plaka, tutar); çoklu seçilenler tek faturada birleşir. Her sefer ayrı kalem (güzergâh ve araç bilgisi kalem açıklamasına taşınır) ya da tümü tek kalem.

**F27 — Mükerrer faturalama engeli** (metin + görsel)

Faturalanmış sefer varsayılan listede görünmez / rozetli ve seçilemez gelir; zorlandığında sistem uyarır.

**F28 — Kalem bazında KDV, tevkifat, iskonto, döviz ve canlı toplam** (metin + görsel)

Kalem bazında KDV, güncel GİB kodlarıyla tevkifat (yük taşımacılığı 2/10 dahil), iskonto, döviz; ara toplam, KDV, tevkifat, iskonto, ödenecek tutar canlı hesaplanır; dövizli faturada TL karşılığı gösterilir.

**F29 — Logolu cari mutabakat / icmal PDF** (metin + görsel)

Fatura kesmeden önce ya da sonra; firma logosu, müşteri iletişimi ve sefer dökümüyle mutabakat/icmal belgesi tek tıkla PDF (önizleme dahil).

## e-Dönüşüm

**F30 — Program içinden fatura hazırlama (taslak dahil)** (metin + görsel)

Yeni Fatura Girişi: cari, işlem tipi, fatura tarihi/no, para birimi, kur; ürün/stok, depo, KDV oranı, miktar, birim, fiyat, iskonto % / tutarı, tevkifat % / tutarı, tevkifata tabi işlem tutarı ve hesaplanan KDV, net / KDV / brüt / ödenecek toplam, açıklama. Düğmeler: Kaydet-Tamamlandı, Taslak Olarak Kaydet, Faturayı Yazdır, Formu Temizle, Sil. Tutarlar otomatik hesaplanır.

**F31 — Mükellef sorgulama ve e-Fatura / e-Arşiv yönlendirme** (metin + görsel)

Alıcının VKN/TCKN'si sorgulanır; mükellefse e-Fatura, değilse e-Arşiv olarak yönlendirilir. Cari kartında VKN/TCKN yoksa uyarı verir.

**F32 — e-Fatura / e-Arşiv oluşturma ve tek tıkla gönderim** (metin + görsel)

Senaryo (Ticari/Temel), tip (Satış, Tevkifat, İstisna…), fatura serisi seçimi; alıcı unvanı, VKN/TCKN, alıcı e-posta/etiket; fatura açıklaması ve ek bilgi (sefer no, araç plakası otomatik); ürün-hizmet kalemleri ve toplamlar; GİB uyumlu entegratöre tek tıkla gönderim (ekranda entegratör Nilvera), Durum Sorgula.

**F33 — e-Belge durum takibi, PDF/XML** (metin + görsel)

Gönderim işlemleri listesi; filtreler: cari, fatura no, fatura tipi, e-fatura oluşturulma durumu, gönderim aşaması, başlangıç/bitiş tarihi; 'Durumları Güncelle'. Durumlar: taslak, entegratör sistemine gönderildi, GİB tarafından kabul edildi. Belge PDF görüntülenir/indirilir, XML indirilir. Listede fatura/e-fatura tarih ve no, cari, toplam brüt, senaryo, durum, e-fatura tipi, alıcı e-posta.

**F34 — Sevkiyattan/seferden otomatik e-İrsaliye** (metin)

e-İrsaliye sevkiyat ve sefer ekranından otomatik oluşur; araç, sürücü ve teslimat bilgisi belgeye taşınır.

**F35 — Gelen e-Fatura: otomatik karşılama, cari eşleşme, alış faturasına dönüştürme** (metin + görsel)

Gelen e-Faturalar otomatik alınır, gönderen VKN ile cari kartına eşleşir, tek adımda alış faturasına dönüşür (tevkifat ve iskonto taşınır); gelen e-faturaya otomatik yanıt.

**F36 — e-SMM ve e-MM desteği** (metin)

e-Serbest Meslek Makbuzu ve e-Müstahsil Makbuzu aynı akışla düzenlenir.

**F37 — Kontör yönetimi** (metin)

Gönderim kontörleri program içinden yönetilir.

**F38 — Çok firmalı (alt firma) e-Fatura** (metin + görsel)

Tek operasyonda birden çok vergi levhası. Fatura ekranında gönderen alt firma seçilir; unvan, VKN, vergi dairesi, adres ve seri o firmadan dolar. Seri ve numara sırası firma bazında. Her alt firmanın kendi entegratörü, erişim bilgileri ve gelen kutusu bağımsız. Gelen fatura alıcı VKN'ye göre doğru firmaya ayrışır; gelen kutusu tek firma ya da tümü birlikte görüntülenir. e-Fatura, e-Arşiv, e-İrsaliye, tevkifat, çoklu KDV seçilen firmanın kimliğiyle çalışır. Tek alt firma seçiliyken tek firmalı kullanımla aynı.

## Mobil Sürücü Uygulaması

**F39 — Seferlerim listesi** (metin + görsel)

Sürücüye atanan seferler: sefer no, tarih, plaka, gönderen ve alıcı (il/ilçe), ürün, tonaj, durum rozeti; durum filtresi ve ek filtre. Alt menü: Araç, Yakıt, Sefer, Özlük, Profil. Web'deki seferlerle birebir bağlı.

**F40 — Tek dokunuşla sefer durumu güncelleme** (metin + görsel)

Durum Değiştir penceresi: Açık, Planlandı, Yola Çıktı, Tamamlandı, İptal Edildi (renk kodlu). Değişiklik ofise anında düşer. Sefer işlemleri menüsü: Belge Yükle, Açıklama Gir, Durum Değiştir.

**F41 — KM ve açıklama girişi (çift yönlü not)** (metin + görsel)

Sürücü açıklaması, çıkış km ve dönüş km sahadan girilir; operasyonun notu sürücüye görünür.

**F42 — Yakıt ve fiş girişi (taslak, operasyon onaylı)** (metin + görsel)

Yakıt girişi: araç, cari (yakıt istasyonu), ürün (ör. motorin Lt), miktar (Lt), birim fiyat, araç km, fiş tarihi, açıklama, tutar (KDV dahil), fiş fotoğrafı eki. Fiş taslak kaydedilir; operasyon ekibi onaylar. Son yakıt girişleri listesi. Gider sefere/araca işlenir.

**F43 — Özlük ve belgeler (geçerlilik, eksik uyarısı, yükleme)** (metin + görsel)

Sürücü kartı (kod, firma, araç); 'x zorunlu belge eksik' uyarısı; belge listesi (Kimlik, İkametgâh, Adli Sicil, Sağlık Raporu, İş Sözleşmesi, SGK İşe Giriş, Ehliyet, SRC, Psikoteknik) Geçerli/Eksik durumu ve bitiş tarihiyle; belge görüntüleme ve fotoğraflayıp yükleme; özlük bilgileri; zimmet belgeleri.

**F44 — Araç bilgileri ve tarih hatırlatmaları** (metin + görsel)

Sürücüye tanımlı araç: plaka, dorse, marka/model, model yılı, yakıt/vites, renk, tonaj, kilometre, şasi no, motor no, ruhsat, tescil tarihi, sahiplik (öz mal); sigorta firması, poliçe no, başlangıç/bitiş; 'dikkat gerektiren tarihler' (sigorta/kasko bitişine az kaldı), muayene ve vergi tarihleri.

**F45 — Anlık bildirim (push)** (metin)

Yeni sefer emri düştüğünde telefona bildirim; bildirime dokununca sefer ekranı açılır.

**F46 — Telefon numarasıyla giriş** (metin)

Şoför kendi telefon numarasıyla eşleşip giriş yapar; kullanıcı adı/şifre takibi gerekmez.

**F47 — Sahadan dijital evrak yükleme** (metin + görsel)

Kantar fişi, teslim tutanağı, irsaliye vb. sefere bağlı belgeler fotoğraflanıp (çek veya seç) sefer arşivine eklenir; sefere sınırsız belge.

**F48 — Platform ve lisans** (metin)

Android 7.0+ (Google Play'de yayında), Türkçe, abonelik dahilinde ücretsiz; iOS sürümü 'pek yakında'.

## Piyasa Araçları ve Komisyon

**F49 — Sevkiyat kaydı: alış + satış + komisyon tek ekranda (3 iş modeli)** (metin + görsel)

Model seçimi: Faturalı Alış-Satış / Faturalı Alış-Satış + Komisyon / Komisyon. Alanlar: sevkiyat tarihi; fabrika/alım yeri ve depo/yükleme yeri; ürün, tonaj, talep eden kişi; alım fatura no, irsaliye no; fabrika alış fiyatı + KDV; hedef/rota (çoklu seçim) ve araç türü tercihi; araç ve şoför (+ Araç Ekle, + Sürücü Ekle); şoför satış fiyatı + KDV; şoför fatura/irsaliye no; şoför komisyon bedeli ve komisyon ödeme tipi (seçilmezse veresiye kaydı); açıklama.

**F50 — Otomatik alış/satış faturası, KDV, kâr farkı ve tek tıkla e-Fatura** (metin + görsel)

Her sevkiyatın alış ve satış faturası, KDV'si ve kâr farkı otomatik hesaplanır; sevkiyat tek tıkla e-Fatura olarak gönderilir.

**F51 — Şoför komisyon, hakediş ve alacak-verecek takibi** (metin + görsel)

Şoför bazında komisyon ve alacak-verecek bakiyesi; ödeme tipi veresiye / nakit / komisyon; şoför carisi sevkiyatla anlık güncellenir; dönem sonu hakediş kapanışı (kim ne hak etti, ne ödendi).

**F52 — Sevkiyat listesi (iş emri ve sevkiyat atama)** (metin + görsel)

Filtreler: sevkiyat tarihi/aralığı, fabrika, gidilecek yer/rota, plaka, sürücü, sürücü fatura no, sevkiyat durumu, sevkiyat tipi, sevkiyatı açan kullanıcı, depo/yükleme yeri, talep eden kişi, ürün, fatura no, açıklama. Kolonlar: sevkiyat/kayıt/sürücü tarihi, fabrika-alım yeri-talep eden, ürün-tonaj, alım fatura tutarı-KDV, alım fatura/irsaliye no, satış fatura tutarı-KDV-fark, satış fatura/irsaliye no, gidilecek yer/rota (çok duraklı), araç tercihi, araç-sürücü-telefon, ödeme tipi-komisyon, açıklama, durum (Verildi / Teslim Edildi); alt toplamlar (tonaj, alış, satış, fark, veresiye/nakit komisyon); satır işlemleri.

**F53 — Fabrika/tesis ve rota bazlı ciro, tonaj, kâr-zarar raporu** (metin)

Fabrika ve tesis bazında ciro, tonaj ve kâr-zarar; hangi rotanın ne kazandırdığı.

## Cari Hesap ve Evrak

**F54 — Cari tipleri ve tip bazlı bakiye/rapor** (metin + görsel)

Tek cari yapısında tipler: Sürücü (öz mal ve piyasa şoförü; hakediş, komisyon), Ofis Çalışanı/Personel (maaş, avans, harcırah), Dış Paydaşlar (tedarikçi, hizmet sağlayıcı), Firmalar (gönderici, alıcı, müşteri), Fabrika ve Tesisler (yükleme/teslim noktaları). Her tip için ayrı bakiye, hareket ve rapor; tip filtresiyle arama.

**F55 — Detaylı cari kartı ve kullanıcı bağlantısı** (metin + görsel)

Alanlar: cari tipi, kodu, adı, soyadı/unvan, kullanıcı hesabı (personel/kullanıcı bağlantısı), yetkili kişi I-II-III, cari alanı, TC kimlik no, vergi dairesi, vergi no, banka, IBAN, GSM, telefon, e-posta, adres, bölge, il, ilçe. Cari bir kullanıcı hesabına bağlanarak web/mobil erişim ve yetki cari üzerinden yönetilir.

**F56 — Cariye bağlı dijital evrak arşivi** (metin + görsel)

Belge adı ve açıklamasıyla dosya yükleme (pdf, png, jpg): ehliyet, SRC, psikoteknik, sözleşme, ruhsat, vergi levhası, imza sirküleri, faaliyet belgesi vb.; tek ekrandan görüntüle, indir, sil; sınırsız evrak.

**F57 — Otomatik cari hareket, ekstre ve mutabakat** (metin + görsel)

Sefer, fatura, ödeme ve tahsilat ilgili cariye otomatik işlenir; bakiye anlık (kartta güncel bakiye); tarih aralığına göre cari ekstre, bakiye ve mutabakat dökümü.

## Araç ve Filo

**F58 — Araç kartı (öz mal / piyasa)** (metin + görsel)

Plaka, dorse plaka, tonaj/kapasite, araç türü, araç kategorisi, nakliye firması/şoför ilişkisi, açıklama, aktivasyon (aktif/pasif), sahiplik (öz mal işareti); kayıt/güncelleme/silme izleri. Görselde ayrıca model yılı ve toplam kilometre.

**F59 — Araç dijital evrak arşivi ve vade uyarısı** (metin + görsel)

Belge tipleri: Ruhsat (zorunlu), TİO, C2 yetki belgesi, K1 yetki belgesi, Tır karnesi, ADR, SRC, araç muayene raporu, sigorta poliçesi, kasko poliçesi, egzoz emisyon pulu, takograf; durum (Yüklendi/Yüklenmedi), belge no; PDF/JPG/PNG. Süreli belgede bitiş tarihi izlenir, dolmadan uyarır (Geçerli / x gün kaldı / Süresi doldu), zorunlu belge eksikse işaretler; otomatik hatırlatma/bildirim.

**F60 — Sigorta, kasko, muayene, egzoz, MTV takvimi ve otomatik gider fişi** (metin + görsel)

Araç Gider Fişi: kayıt türü (ör. Trafik Sigortası), araç, hizmetin alındığı cari, poliçe/fiş tarihi, fiş/makbuz no (boşsa otomatik), tutar (KDV dahil), KDV oranı, poliçe no, poliçe başlangıç/bitiş, sigorta şirketi, açıklama, 'aylık maliyete dağıt' seçeneği; ödeme bölümü (ödeme tarihi, kasa/banka, ödenen tutar). Tutar girilince otomatik gider fişi ve cari hareket oluşur; cari seçiliyse 'ödeme', değilse kasadan çıkış, boşsa cariye borç. Tutarsız kayıt yalnız takip amaçlı durur. Araç Takip Kartı.

**F61 — Sanayi bakım, yakıt ve sarfiyat gider takibi** (metin + görsel)

Motor/mekanik onarım, sanayi bakımı, akaryakıt ve diğer sarfiyat araç bazında: fiş tarihi, garanti tarihi, bakım KM, stok kodu/adı, depo, miktar, fiyat, toplam. 'Araç Bazında Gider-Sarfiyat Listesi' raporu (tarih aralığı).

**F62 — Araç bazlı gelir-gider ve kârlılık raporu** (metin + görsel)

Dönem seçimiyle araç/sürücü başına: sefer sayısı, yakıt alım sayısı, en düşük/en yüksek km, yapılan km, nakliye geliri, bakım/sanayi, personel maaşı, kasko, sigorta, MTV, HGS, muayene, egzoz, lastik, diğer, yakıt litre, 100 km yakıt tüketimi, yakıt tutarı, yakıt oranı %, giderler toplamı, net kâr. Şube ve araç türü kırılımı; aylık maliyete dağıtılmış giderler dahil.

## Personel ve İK

**F63 — Detaylı özlük kartı ve yaka kartı** (metin + görsel)

Personel listesi (ad/cari kodu/sicil no arama; çalışanlar, sürücü/diğer, belge durumu filtreleri; eksik belge rozeti). Çalışma bilgileri: sicil no, görev, bölüm, çalışma şekli, işe giriş, işten çıkış, çıkış nedeni, ücret tipi, ücret, net/brüt, çalışma yeri, ekip lideri. Kişisel: doğum tarihi/yeri, cinsiyet, medeni durum, kan grubu, öğrenim, askerlik, ehliyet sınıfı/no. Acil durumda aranacak kişi (ad, yakınlık, telefon). Fotoğraf yükleme; tek tıkla Yaka Kartı (PDF). Kimlik/iletişim/banka bilgisi cari karttan gelir; sürücünün aracı kartta görünür.

**F64 — Personel belge takibi ve vade uyarıları** (metin + görsel)

Tanımlı belge tipleri: Kimlik, İkametgâh, Adli Sicil, Sağlık Raporu, İş Sözleşmesi, SGK İşe Giriş Bildirgesi, Diploma, Askerlik Durum Belgesi, İSG Eğitim Belgesi, Sürücü Belgesi, SRC, Psikoteknik, Sürücü (Takograf) Kartı, ADR, Pasaport, Vize, SGK İşten Çıkış Bildirgesi, İbraname. Tip özellikleri: süreli/süresiz, uyarı süresi (30/60/90 gün önce), zorunlu, yalnız sürücü, özel nitelikli. Belge kaydı: tip, belge no, düzenleme tarihi, geçerlilik bitiş, dosya (PDF/JPG/PNG, en çok 10 MB), açıklama. Eksik belgeler kırmızı rozetle (ör. '9 eksik') listelenir.

**F65 — Aylık puantaj** (metin + görsel)

Yıl/ay/görünüm seçimi; günlük kodlar: X normal çalışma, HT hafta tatili, RT resmi tatil, Y yol, D devamsız, Yİ yıllık izin, Ü ücretli izin (mazeret), R raporlu, Üİ ücretsiz izin, Eİ evlilik, Dİ doğum/babalık, Öİ ölüm izni; yarım gün için kod sonuna '-'. 'Boş Günleri Doldur', Excel dökümü. Otomatik: hak ediş günü, ücretsiz gün, mesai saati. Çalışma yerleri (şantiye, şube, proje) kodla tanımlanır ve hücreye yazılır. Hak ediş hesap ayarları: ay gün böleni (30), mesai saat böleni (225), mesai çarpanı (1,5).

**F66 — Maaş tahakkuku ve toplu ödeme (yasal bordro değil)** (metin + görsel)

Dönem seçilir; personel başına maaş, prim, mesai, diğer ek, kesinti, sürekli kesinti, açıklama, tahakkuk, dönem avansı, bakiye. Maaş ve mesai özlükteki ücret ve puantajdan önerilir. Seçilen personelin bakiyesi ödeme tarihi ve kasa/banka seçilerek tek seferde ödenir ('Maaş Ödemesi' kaydı). Vergi/SGK hesabı yapmaz; tutar personel carisine alacak işlenir.

**F67 — Avans, ödeme ve sürekli kesintiler** (metin + görsel)

Avans/ödeme: işlem, tarih, kasa/banka, tutar, açıklama; cariye 'ödeme' işlenir, kasadan düşer. Sürekli kesinti (icra, nafaka, BES…): kesinti türü, aylık tutar, toplam borç (boşsa süresiz), başlangıç, açıklama (dosya no); her ay tahakkuktan otomatik düşer, toplam borca ulaşınca biter.

**F68 — İzin yönetimi ve yıllık izin bakiyesi** (metin + görsel)

İzin kaydı: personel, izin türü (yıllık, mazeret, evlilik, doğum…), ilk/son izin günü, gün sayısı (boşsa pazar ve resmi tatiller düşülerek hesaplanır; yarım gün 0,5), durum (onaylandı vb.), açıklama. Yıllık hak kıdemle otomatik: 1–5 yıl 14, 5–15 yıl 20, 15+ yıl 26 gün. Bakiye tablosu: hak edilen, fark (açılış/devir farkı), kullanılan, bekleyen, kalan. Onaylı izin ilgili ayın puantajına işlenir; red/silmede kalkar.

**F69 — Zimmet takibi** (metin + görsel)

Demirbaş/ekipman (telefon, yakıt kartı, takım çantası…) personele zimmetlenir: seri/kart no, veriliş tarihi, değeri, açıklama; iade alınan zimmet bugünün tarihiyle kapanır. Araç dışındaki zimmetler içindir.

## Ürün ve Stok

**F70 — Ürün ve hizmet kartı (barkodlu)** (metin + görsel)

Alanlar: ürün kodu / barkod no, evrensel ürün kodu, ad, tip (ürün/hizmet), grup, marka, birim, vergi (KDV) oranı, tevkifat kodu (faturaya eklenince tevkifat otomatik gelir), depo, garanti süresi, açıklama, satış/alış fiyatı, aktivasyon, ürün görseli; Barkod Yazdır. Nakliye hizmeti de hizmet kartı olarak tanımlanır.

**F71 — Giren-çıkan-kalan stok ve çoklu depo** (metin + görsel)

Alış, satış ve sevkiyat hareketleri stok kartına yansır; ürün ve depo bazında giren/çıkan/kalan anlık. Merkez depo ve şube depoları ayrı yönetilir. Görselde ayrıca: barkod tarama ile arama, minimum stok / 'kritik seviyede ürün' uyarısı, depo doluluk %, günün toplamı.

**F72 — Stok bakiye ve ürün bazlı lojistik raporları** (metin + görsel)

Stok bakiye raporu (ürün grubu ve ürün tipi filtresi; barkod, ürün, birim, giren, çıkan, kalan, toplamlar) ve depo bazında stok bakiye raporu (depo filtresi); ürün bazlı lojistik raporu (hangi üründen ne kadar giriş-çıkış, taşıma hacmi); Excel/PDF.

## Kasa ve Banka

**F73 — Çoklu kasa/banka ve çoklu para birimi** (metin + görsel)

Sınırsız nakit kasa ve banka hesabı: kasa kodu/türü, kasa adı, para birimi (TL, USD, EUR…), açılış bakiyesi, banka adı, aktivasyon. Her kasa kendi para biriminde ayrı bakiye; toplam varlık TL karşılığı ve son hareketler (görselde).

**F74 — İşletme masraf-gelir girişi** (metin + görsel)

Masraf, gelir, harcırah, ödeme, tahsilat: işlem türü, kasa, işlem tarihi, tutar, para birimi, açıklama. Sefer, araç ve personel tarafındaki ödeme/tahsilat/harcırah seçilen kasaya otomatik işlenir.

**F75 — Kasa giriş-çıkış ve kasa bazlı alt toplam raporları** (metin + görsel)

Tarih aralığıyla Kasa Giriş-Çıkış Raporu (işlem türü, kasa, tarih, cari, giriş, çıkış) ve Kasa Bazında Alt Toplam Giriş-Çıkış Raporu (kasa başlığı altında işlem türü, tarih, cari, sefer no'lu açıklama, giriş, çıkış); işlem türü ve cari bazlı izleme.

**F76 — Çek ve senet takibi** (metin)

Paket özellik listesinde 'Çek & Senet Takibi'; sefer listesinde satır içi çek işlemi. Ayrıntı sayfası yok.

## Raporlar ve Analiz

**F77 — Sefer emri raporları (11)** (metin)

Sefer Emirleri Listesi, Araç Sefer Döküm Listesi, Rota-Yük Listesi, Rota ve Muhasebe (Kâr-Zarar), Taşıyıcı Bazlı Sefer/Muhasebe, Detaylı Taşıma Dökümü, Araç Bazlı Nakliye Dökümü, Şoför Bazlı Nakliye Dökümü, Gönderici Bazlı Nakliye (Tonaj), Alıcı Bazlı Nakliye (Tonaj), Gönderici/Alıcı Nakliye (Tonaj+Fiyat).

**F78 — Sevkiyat ve komisyon raporları (4)** (metin)

Sevkiyat Listesi, Fabrika-Tesis Bazlı Sevkiyat, Sürücü Bazlı Sevkiyat, Araç Bazlı Sevkiyat.

**F79 — Cari hesap raporları (5)** (metin)

Cari Hesap Bilgileri (I-II), Cari Ekstre Özet, Cari Ekstre Özet (Devirli), Borç-Alacak Bakiye, Cari Ekstresi: Araç Giderleri.

**F80 — Araç ve filo raporları (6)** (metin + görsel)

Öz Mal Araç Listesi, Piyasa Araçları Listesi, Sigorta-Kasko-Muayene-Egzoz-Vergi Takip, Akaryakıt Alımları (I-II-III), Gelir-Gider Kârlılık Raporu, Sarfiyat ve Bakım Giderleri.

**F81 — Ürün-stok ve kasa raporları (4 + 2)** (metin + görsel)

Ürün Listesi, Barkod/Evrensel Kod Listesi, Stok Durum Raporu, Depo Bazında Stok Durumu; Kasa Giriş-Çıkış Listesi, Kasa Bazlı Alt Toplam Raporu.

**F82 — Ortak rapor özellikleri: filtre, sıralama, Excel/PDF/yazdır** (metin + görsel)

Her raporda: tarih aralığı; fabrika/tesis, depo, sürücü, araç, ürün, rota, durum ve cari filtreleri; çoklu sıralama; alt toplamlar; Excel'e aktarım, PDF ve yazdırma. Raporlar firma logolu çıktı verir.

**F83 — Özet pano ve grafikler** (metin + görsel)

Örnek pano: toplam sefer, doluluk %, net kâr %, aylık kâr-zarar çubuk grafiği; görselde gelir dağılımı (yurt içi, ihracat, depolama, diğer), 6 aylık ciro, hazır rapor kısayolları (Sefer Kârlılık, Araç Bazlı Gider Dağılımı, Cari Ekstre) Excel/PDF düğmeleriyle.

## Uyarlama ve Yetki

**F84 — Kullanıcı yönetimi (sınırsız kullanıcı)** (metin + görsel)

Kullanıcı kartı: adı soyadı, kullanıcı kodu, kullanıcı adı, şifre (göster/gizle), e-posta, GSM, aktivasyon, mobil bildirim kimliği (OneSignal). Yönetici istediği kadar kullanıcı açar (paket limitine göre); kullanıcı bir cariye bağlanabilir.

**F85 — Ayrı web ve mobil rol, role özel giriş sayfası** (metin + görsel)

Her kullanıcıya ayrı web rolü ve mobil rolü; her rol için web arayüz giriş sayfası ve mobil arayüz giriş sayfası tanımlanır.

**F86 — Rol bazlı yetki (modül, ekran, işlem)** (metin + görsel)

Hangi rolün hangi modül, ekran ve işleme erişeceği tanımlanır. Örnek roller: Yönetici (tüm yetki), Operasyon (sefer/sevkiyat/rota, araç-sürücü-belge girişi), Muhasebe (fatura, tahsilat, cari, mali raporlar), Saha/Şoför (mobilde kendi seferleri; ofis ve mali ekranlar kapalı), Fabrika/Tesis.

**F87 — Rol bazlı muhasebe modu (mali veriyi gizleme)** (metin)

Yetkisiz operasyon personelinden ciro, maliyet, fatura ve diğer mali kayıtlar gizlenir; yalnız operasyonel bilgi görünür.

**F88 — Fabrika/tesis (müşteri) kullanıcıları ve araç talebi** (metin + görsel)

Müşteri/fabrika/tesis için kısıtlı yetkili kullanıcı; 'Yetkili Olduğu Fabrikalar' ataması (çoklu ekle/sil). Kullanıcı yalnız kendi firması için araç talebi oluşturur, kendi taleplerinin durumunu görür; başka firmaların verisine erişemez.

**F89 — Firmaya özel uyarlama (dinamik kolon, özel alan, tanımlar)** (metin)

Firma ayarından: dinamik sefer emri kolonları, firmaya özel alanlar, özel belge tipleri, taşıma modelleri, role özel giriş sayfası, statü ve renk lejantı.

**F90 — Çoklu cihaz, eşzamanlı kullanım** (metin)

Telefon, tablet ve bilgisayardan aynı anda çalışma; herkes rolüne göre güncel veriyi görür.

**F91 — Kullanıcı bazlı işlem izleme (denetim kaydı)** (metin + görsel)

Hangi kaydı kim ekledi, değiştirdi, sildi otomatik izlenir; kartlarda kayıt / son güncelleme / silme tarihi alanları (silme iz bırakır).

## Paket ve Hizmetler

**F92 — Excel'den veri aktarımı** (metin)

Excel'den data aktarım hizmeti (Entegre ve Ultra paketlerde).

**F93 — Müşteriye özel rapor, ekran ve modül geliştirme** (metin)

Listede olmayan rapor ek ücretsiz hazırlanır (pakete göre 1 / 3 / sınırsız adet); modüller üzerinde değişiklik (Entegre 1 adet, Ultra var); ek modül geliştirme (Ultra); firmaya özel yeni sefer giriş ekranı tasarımı.

**F94 — Paket yapısı ve limitler** (metin)

Standart (500 $/yıl): 100 öz mal araç-sürücü, 10 kullanıcı, 2000 komisyon/piyasa araç-sürücü; e-dönüşüm yok. Entegre (750 $/yıl): 500 / 25 / 5000; e-Fatura, e-İrsaliye, e-Arşiv, çok firmalı e-Fatura, tevkifatlı e-Fatura/e-Arşiv dahil. Ultra (teklif): sınırsız. Tüm program özellikleri her pakette; yıllık peşin, 15 gün ücretsiz deneme.

**F95 — Paket listesinde ayrıca adı geçen takip kalemleri** (metin)

Fiyatlar tablosunda ayrı satır olarak: Sürücü Borç ve Alacak Takibi, Fabrika Sevkiyat Takibi, Fabrika Kullanıcısı Tanımlama, Akaryakıt Gider Takibi, Sigorta & Kasko Takibi, Sanayi Bakım Takibi, Egzoz Emisyon Takibi, Trafik Cezası & Yol/Köprü Gider Takibi, Genel Gider Takibi, Fatura & Fiş, Personel Harcırah/Puantaj.
