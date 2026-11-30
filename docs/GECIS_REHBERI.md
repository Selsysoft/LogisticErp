# Önceki sistemden geçiş rehberi

Bu rehber, başka bir ERP veya muhasebe programından gelen bir firmanın Blackrose'a nasıl taşınacağını anlatır. Adımlar bu sırayla yapılmalıdır; her adım bir öncekinin verisine dayanır. Menü ve düğme adları ekrandaki yazılarla aynıdır. Ekran görüntüleri yerine `[Ekran: …]` işaretleri konmuştur; görüntüler canlı ortamda alınıp eklenecektir.

Rol bazlı kullanım kılavuzları: [Kılavuz dizini](kilavuz/README.md).

## İçindekiler

0. [Geçiş günü ve hazırlık](#0-geçiş-günü-ve-hazırlık)
1. [Sıra özeti](#1-aktarım-sırası-özeti)
2. [Şirket, iş yeri, kullanıcı ve kapsam](#2-şirket-iş-yeri-kullanıcı-ve-kapsam)
3. [Cariler ve bakiyeler (CSV)](#3-cariler-ve-bakiyeler-csv)
4. [Güzergâh ve tarife (CSV)](#4-güzergâh-ve-tarife-csv)
5. [Banka, kasa, çek ve senet (elle)](#5-banka-kasa-çek-ve-senet-elle)
6. [Araç ve sürücü (Excel)](#6-araç-ve-sürücü-excel)
7. [Depo açılış stoğu (CSV)](#7-depo-açılış-stoğu-csv)
8. [Dosyaları hazırlama kuralları](#8-dosyaları-hazırlama-kuralları)
9. [Yanlış yüklenen satırı düzeltme](#9-yanlış-yüklenen-satırı-düzeltme)
10. [Doğrulama listesi ve bakiye mutabakatı](#10-doğrulama-listesi-ve-bakiye-mutabakatı)
11. [Geri dönüş planı](#11-geri-dönüş-planı)

## 0. Geçiş günü ve hazırlık

Önce bir **geçiş tarihi** seçin (ör. ay sonu). Eski sistemde o güne kadar olan her şey kapatılır; bakiyeler, açık faturalar, banka/kasa bakiyeleri ve depo stoğu o tarihteki haliyle taşınır. Geçiş tarihinden sonraki işlemler yalnız Blackrose'a girilir. Taşınan verilerin eski sistemle tutarlılığı, geçiş günü iki sistemden alınan raporlar karşılaştırılarak doğrulanır (bkz. [bölüm 10](#10-doğrulama-listesi-ve-bakiye-mutabakatı)).

Eski sistemden önceden alın:

- Cari bakiye listesi (kod, ünvan, tür, para birimi, bakiye, vergi no) ve açık fatura listesi (belge no, belge tarihi, vade, **açık kalan** tutar).
- Banka ve kasa hesap listesi ile geçiş günü bakiyeleri (banka ekstresi/kasa sayımı ile teyitli).
- Portföydeki ve verilmiş çek/senet listesi (numara, vade, tutar, cari, banka).
- Araç, dorse ve sürücü listesi; belge bitiş tarihleri.
- Müşteri bazlı güzergâh ve fiyat listeleri (tarife).
- Mümkünse depo stok listesi.

Hazırlığın son adımı: geçiş öncesi **deneme kiracısında** (ayrı firma kaydı) tüm dosyaları bir kez yükleyip önizleme çıktılarını temizleyin. Gerçek kiracıya hatasız dosyalarla geçilir.

## 1. Aktarım sırası özeti

| Sıra | Adım | Yöntem | Ekran yolu |
|---|---|---|---|
| 1 | Şirketler, iş yerleri | Elle | ZTO Finans > Temel Tanımlar > Şirketler / İş Yerleri |
| 2 | Kullanıcılar, roller, iş yeri yetkisi | Elle | Kullanıcılar, Roller ve İzinler |
| 3 | Cariler + açılış bakiyesi | CSV | Finans > Cari > Açılış bakiyesi içe aktar |
| 4 | Açık faturalar | CSV | Finans > Cari > Açık faturaları içe aktar |
| 5 | Müşteri kartı detayları (isteğe bağlı) | CSV | Satış/CRM > İçe aktarma > Müşteri kartı |
| 6 | Tarife ve güzergâh fiyatları | CSV | Satış/CRM > İçe aktarma > Tarife |
| 7 | Banka/kasa hesapları ve açılış bakiyeleri | Elle | Finans > Banka ve Kasa |
| 8 | Çek ve senetler | Elle (tek tek) | Finans > Çek ve Senet / ZTO Finans > Çekler, Senetler |
| 9 | Araç, dorse, sürücü | Excel | Filo > Araçlar > İçe aktar |
| 10 | Depo açılış stoğu | CSV | Depo > Stok > Açılış stoğu içe aktar |
| 11 | Doğrulama | Rapor | [Bölüm 10](#10-doğrulama-listesi-ve-bakiye-mutabakatı) |

## 2. Şirket, iş yeri, kullanıcı ve kapsam

Bir kiracı en çok planında izin verilen sayıda tüzel kişi (şirket) ile çalışır; hiyerarşi **Şirket > Şube > İş yeri**'dir. Para ve yasal belgeler şirkete bağlıdır, bu yüzden şirketler cariden **önce** açılır.

1. Firma, SaaS yöneticisi tarafından açılır; firma sahibine davet e-postası gider. Yönetici, SaaS konsolunda (`/saas`, **Firmalar** sekmesi) **Aboneliği başlat** ile aboneliği Etkin yapar ve **Sınırlar** penceresinden kullanıcı, araç, aylık sefer, şirket ve iş yeri sınırlarını kontrol eder (sınır aşımında yeni kayıt "PLAN_LIMIT_EXCEEDED" ile reddedilir, mevcut kayıtlar kalır).
2. **ZTO Finans > Temel Tanımlar > Şirketler** (`/zto-finans/tanimlar/sirketler`): her tüzel kişiyi kendi vergi numarasıyla ekleyin.
3. **ZTO Finans > Temel Tanımlar > İş Yerleri** (`/zto-finans/tanimlar/is-yerleri`): her şirkete en az bir iş yeri ekleyin. Ayrıca **Finans > Tanımlar > İş yerleri** sekmesi aynı kayıtları listeler. Bütün içe aktarmalar bir iş yerine yazılır; iş yeri yoksa "İşlem yapmak için önce Tanımlar sekmesinden iş yeri ekleyin" uyarısı çıkar.
4. **Kullanıcılar** > **Kullanıcı davet et**: ad soyad, e-posta, roller seçilir. Rol izinleri **Roller ve İzinler**'de değiştirilebilir. Önerilen rol dağılımı: operasyon, muhasebe, filo, sürücü (bkz. [kılavuzlar](kilavuz/README.md)).
5. **İş yeri kapsamı:** kullanıcı düzenleme penceresinde **İş Yeri Yetkisi** sekmesi: **Tüm iş yerleri** ya da **Seçili iş yerleri** (en az bir iş yeri ve **Varsayılan iş yeri**). Sınırlı kullanıcı, kapsam dışı iş yerinin kaydını göremez; sunucu da bunu uygular. Kullanıcı listesindeki **İş Yerleri** sütunu (Tümü / Sınırlı) kontrol için kullanılır.
6. Ödeme planları varsayılan olarak "dört göz" ilkesiyle çalışır: planı giren kişi onaylayamaz. Tek kişilik firmada **Finans > Tanımlar > Onay ayarları**'ndan "Kullanıcı kendi oluşturduğu ödeme planını onaylayabilsin" seçeneği açılır.
7. Sürücü kullanıcıları: sürücü kaydı açıldıktan sonra kullanıcıya bağlanır (bkz. [bölüm 6](#6-araç-ve-sürücü-excel)); bağlı kullanıcı kendi **Hesabım** ekranını görür.

[Ekran: Kullanıcı düzenleme > İş Yeri Yetkisi sekmesi]

## 3. Cariler ve bakiyeler (CSV)

Her cari için iki yoldan biri seçilir; **aynı cari ve para biriminde ikisi birlikte kullanılamaz** (bakiye iki kez sayılır, sistem buna izin vermez):

| Yol | Ne zaman | Sonuç |
|---|---|---|
| **Açılış bakiyesi** | Carinin tek toplam bakiyesi yeterli (personel, banka, vade takibi gerekmeyen cariler) | Cariye geçiş tarihli tek hareket. Vade bilgisi yoktur. |
| **Açık faturalar** | Vadesi takip edilecek alacak ve borçlar | Her açık fatura cariye belge tarihiyle yazılır; müşteri faturası nakit öngörüsüne vadesiyle girer, tedarikçi/taşeron faturası taslak ödeme planı olur. Yaşlandırma doğru dilimleri gösterir. |

Cariler ortaktır (tüm şirketlerde tek kart); bakiye şirket kırılımlı izlenir. Cari kodlarını eski sistemden aynen taşıyın: sonraki dosyalar (açık fatura, tarife, stok) cariyi **koduyla** bulur.

### 3a. Açılış bakiyesi — carileri de açar

**Finans > Cari** sekmesi > **Açılış bakiyesi içe aktar**. Pencerede **Açılış tarihi** (geçiş günü), **Dosya seç**, **Örnek dosya**, **Önizle**, **İçe aktar** düğmeleri vardır. Örnek: [`ornekler/acilis-bakiyesi.csv`](ornekler/acilis-bakiyesi.csv)

| Sütun başlığı | Zorunlu | Kabul edilen başka başlıklar | Açıklama |
|---|---|---|---|
| Kod | evet | Cari kod, Cari kodu | Cari kodu; varsa mevcut cariyle eşleşir |
| Ad | yeni cari için (sütun zorunlu) | Ünvan, Cari adı | Mevcut caride değişmez |
| Tür | evet | Tip, Cari türü | Müşteri, Tedarikçi, Taşeron (ya da Taşıyıcı), Personel, Banka |
| Bakiye | evet | Tutar | Pozitif: cari bize borçlu. Negatif: biz cariye borçluyuz. **0: cari hareketsiz açılır** |
| Para birimi | hayır | Döviz, PB | Varsayılan TRY |
| Kur | dövizde | | Geçiş tarihinde sistemde kur yoksa gerekir |
| Vergi no | hayır | VKN | |

Açık faturaları yüklenecek carileri de bu dosyayla, **bakiyeyi 0 yazarak** açın; böylece yüzlerce cariyi elle girmeniz gerekmez. "Grup şirketi" ve "aday" türleri dosyadan açılamaz.

### 3b. Açık faturalar

**Finans > Cari** sekmesi > **Açık faturaları içe aktar**. Cariler önceden açılmış olmalıdır (3a). Örnek: [`ornekler/acik-faturalar.csv`](ornekler/acik-faturalar.csv)

| Sütun başlığı | Zorunlu | Kabul edilen başka başlıklar | Açıklama |
|---|---|---|---|
| Cari kodu | evet | Kod, Cari | Müşteri faturası alacak, tedarikçi/taşeron faturası borç olarak yazılır |
| Belge no | evet | Fatura no, Belge | Eski sistemdeki fatura numarası; aynı caride iki kez yüklenemez |
| Belge tarihi | evet | Fatura tarihi, Tarih | Yaşlandırma buna göre hesaplanır |
| Vade | evet | Vade tarihi | Belge tarihinden önce olamaz |
| Tutar | evet | Açık tutar, Bakiye | Faturanın **açık kalan** tutarı (kısmen tahsil edildiyse kalan) |
| Para birimi, Kur | hayır | | Kur, belge tarihinde sistemde kur yoksa gerekir |

Açık faturalar kendi fatura numaralarınıza (NF-, DF-), Faturalar sayfasına ve gelir/kârlılık raporlarına girmez; yalnız açık tutarı ve vadesi taşınır. KDV'nin eski sistemde beyan edildiği varsayılır — **bu varsayımı mali müşavirinizle doğrulayın.**

### 3c. Müşteri kartı detayları (isteğe bağlı)

Cari 3a ile açıldıktan sonra adres, iletişim, şirket ve iş yeri bilgileri **Satış/CRM > İçe aktarma > Müşteri kartı** sekmesiyle eklenir (**Şablonu indir (.csv)** > doldur > **Önizle** > **Yükle**). Cari kodu eşleşirse satır "Atlandı" olur; **Eşleşirse güncelle** işaretliyse güncellenir.

| Sütun başlığı | Zorunlu | Açıklama |
|---|---|---|
| Unvan | evet | |
| Cari kodu | hayır | Verilirse mevcut cariyle eşleşir |
| Vergi no, Vergi dairesi | hayır | Vergi no başka carinin koduyla çakışırsa satır hatalı |
| Adres, İl, İlçe, Telefon, E-posta | hayır | E-posta geçerli biçimde olmalı |
| Şirket | hayır | Şirket adı; kapsamınız dışındaysa hata |
| İş yeri kodu | hayır | İş yeri kartındaki kod |

Dosya en çok 2000 satır ve 5 MB olabilir. Sütunlar başlık adıyla bulunur; başlık satırındaki `*` işaretleri şablonda zorunlu sütunları gösterir.

## 4. Güzergâh ve tarife (CSV)

Güzergâh, tarife satırının **Çıkış** ve **Varış** alanlarıdır; ayrı bir güzergâh kartı yoktur. Sık kullanılan yükleme/teslim noktaları ayrıca **Operasyon > Noktalar** sekmesinden elle girilir (içe aktarması yoktur).

**Satış/CRM > İçe aktarma > Tarife** sekmesi. Cari (müşteri) önceden açılmış olmalıdır (bölüm 3). **Şablonu indir (.csv)** ile gelen şablon kullanılır; kayıt sonrası tarifeler **Satış/CRM > Tarifeler**'de görünür.

| Sütun başlığı | Zorunlu | Açıklama |
|---|---|---|
| Müşteri kodu | evet | Cari kodu; yoksa ya da yetki dışıysa satır hatalı |
| Çıkış, Varış | evet | Güzergâh uçları (en çok 100 karakter) |
| Araç tipi | hayır | Aynı tarifede aynı güzergâh + araç tipi dosyada iki kez olamaz |
| Birim | hayır | Sefer (varsayılan), Ton, Palet, Km |
| Fiyat | evet | Tutar kuralları [bölüm 8](#8-dosyaları-hazırlama-kuralları)'deki gibi |
| Para birimi | evet | TRY, USD, EUR gibi 3 harf; "TL" yazılırsa TRY alınır |
| Geçerlilik başlangıç | evet | gg.aa.yyyy |
| Geçerlilik bitiş | hayır | Başlangıçtan önce olamaz |
| Asgari tutar | hayır | |
| Tarife kodu | hayır | Boşsa `ICE-<müşteri>-<para birimi>-<başlangıç>[-<bitiş>]` üretilir (50 karakteri aşarsa sütunu doldurun) |

Aynı **Tarife kodu**, tek müşteri + para birimi + geçerlilik aralığına ait olmalıdır; aynı kodlu satırlar tek tarifenin kalemleri olur. Kayıtta her satır kendi işleminde yazılır: hatalı satır diğerlerini engellemez, nedeni satırda yazar.

## 5. Banka, kasa, çek ve senet (elle)

Bu adımların içe aktarması yoktur; hesap ve belge sayısı genelde azdır ve her kayıt tek tek kontrol edilmelidir. Tüm hareketler banka/kasa hareket motoru üzerinden yazılır; yanlış girilen kayıt silinmez, **Ters çevir** ile düzeltilir.

### 5a. Banka ve kasa hesapları

1. **Finans > Banka ve Kasa** > **Hesap ekle**: her banka hesabı (IBAN, banka) ve her kasa için; hesabın şirketi ve para birimi doğru seçilmelidir. (ZTO görünümünde: ZTO Finans > Bankalar > Yeni, Kasalar > Yeni.)
2. Hesabın geçiş günü bakiyesini **Hareket ekle** ile, geçiş tarihli **Giriş** olarak girin (açıklama: "Açılış bakiyesi"). Eksi bakiyeli (kredili) hesapta **Çıkış** olarak girilir.
3. Banka ekstresiyle (veya kasa sayım tutanağıyla) hesap bakiyesini karşılaştırın; fark varsa hareketi **Ters çevir** ile iptal edip doğrusunu girin.
4. Kullanılmayacak hesap **Pasifleştir** ile kapatılır; geçmiş hareketler korunur.

### 5b. Çek ve senet — tek tek giriş

Çek ve senet toplu yüklenmez. Portföydeki (alınan) ve verilmiş çek/senetler şu iki yoldan biriyle girilir; geçiş günü carinin bakiyesi 3a ile zaten yazıldığı için çek/senetin cari etkisini **iki kez** yazmamaya dikkat edin:

- **Finans > Çek ve Senet** sekmesi (durumları buradan izlenir) ve **Finans > Ödeme ve Tahsilat** > **Ödeme** / **Tahsilat** penceresinde **Çek/Senet** yöntemi: çek/senet kaydı ödeme ya da tahsilatla birlikte oluşur.
- **ZTO Finans > Çekler** (çek defterleri: **Çekler > Koçanlar**) ve **ZTO Finans > Senetler**: ZTO görünümünde ekleme ve durum değiştirme.

Önerilen yöntem: geçişte açık (henüz vadesi gelmemiş) çek/senet için, bakiyeyi **açılış bakiyesine dahil etmeyin**; bunun yerine cariyi çek/senet düşülmüş bakiyeyle açın ve belgeleri portföye bu ekranlardan girin. Ya da bakiyeyi açılış bakiyesine dahil edip belgeleri yalnız takip amacıyla girin ve tahsil edilince **hareketin cari etkisini** muhasebecinizle netleştirin. Hangisinin seçildiği geçiş günü kararı olarak not edilmeli ve bölüm 10'daki kontrol listesinde işaretlenmelidir. Her belge için numara, vade, tutar, cari, banka ve (verilmişse) hesap bilgisi eski listeyle birebir karşılaştırılır.

[Ekran: Çek ve Senet listesi]

## 6. Araç ve sürücü (Excel)

**Filo > Araçlar** sayfasında **İçe aktar** bağlantısı (`/fleet/vehicles/import`, başlık "Toplu içe aktarma"). Bu içe aktarma **.xlsx** kullanır, CSV değil.

1. **Şablonu indir**: `filo-ice-aktarma-sablonu.xlsx`, "Araçlar" ve "Sürücüler" sayfaları (biri boş olabilir).
2. Araçlar sayfası — zorunlu: **Plaka**, **Tür** (Çekici, Kamyon, Kamyonet, Dorse), **Sahiplik** (Özmal, Kiralık, Taşeron). Diğer: Durum, İş yeri kodu, Marka, Model, Model yılı, Kapasite ton/m3/palet, Yakıt, Şasi no, Motor no, Ruhsat seri no, Ruhsat tarihi, Kasa tipi, Soğutmalı, Güncel km, **Muayene bitiş, Trafik sigortası bitiş, Kasko bitiş, K belgesi bitiş, Egzoz bitiş**, Sürücü kodu, Dorse plaka, Açıklama.
3. Sürücüler sayfası — zorunlu: **Sürücü kodu**, **Ad soyad**, **İş yeri kodu**. Diğer: Telefon, Ehliyet sınıfı, Durum, İşe giriş, Uyruk, T.C. kimlik no, Adres, **Ehliyet bitiş, SRC bitiş, Psikoteknik bitiş**, Belge türü, Belge no, Belge bitiş.
4. Dorse de araç kaydıdır ve plan sınırındaki araç sayısına dahildir.
5. **Önizle**: hatalı satır varsa hiçbir kayıt yazılmaz (**Yalnız hatalı satırlar** süzgeci). Hatasız dosya **Kaydet** ile yazılır; güncel km, "İçe aktarma" kaynaklı km kaydı olur. Plaka ya da kimlik no / sürücü kodu eşleşirse güncellemek için **Eşleşirse güncelle** işaretlenir.
6. Belgesi süresi dolmuş araç veya sürücü sefere atanamaz; bitiş tarihlerinin doğru girilmesi önemlidir. Geçiş günü yolda olan seferler yeni sefer olarak açılır (**Operasyon > Seferler > Yeni sefer**).
7. Sürücünün kendi ekranı için kullanıcı hesabı sürücü kaydına bağlanır; böylece sürücü **Hesabım**'ı görür.

[Ekran: Toplu içe aktarma önizlemesi]

Personel, maaş ve harcırah tanımları **Personel** modülünden (**Maaş tanımı**, **Maaş hesapla**, **Harcırah tarifesi**) elle girilir; maaş sistem dışında hesaplanır, resmi ve elden iki net tutar girilir.

## 7. Depo açılış stoğu (CSV)

Depo kullanan firmalar için. **Depo > Tanımlar**: depoları ekleyin. Gözleri önceden girmeniz gerekmez; açılış stoğundaki göz kodları yoksa açılır. Sonra **Depo > Stok** > **Açılış stoğu içe aktar**. Mal sahibi müşterilerin carisi önceden açılmış olmalıdır (3a). Örnek: [`ornekler/acilis-stogu.csv`](ornekler/acilis-stogu.csv)

| Sütun başlığı | Zorunlu | Kabul edilen başka başlıklar | Açıklama |
|---|---|---|---|
| Müşteri kodu | evet | Cari kodu, Müşteri | Mal sahibinin cari kodu |
| Ürün kodu | evet | Stok kodu, SKU | Yoksa müşteri adına açılır |
| Ürün adı, Birim | yeni ürün için | | |
| Göz | evet | Adres, Raf | Yoksa depoda açılır |
| Lot, Son kullanma | hayır | | Aynı lotun son kullanma tarihi tek olmalıdır |
| Miktar | evet | Adet | En çok üç ondalık |

Her satır "Açılış stoğu" referanslı bir mal kabulüdür; depolama ücreti açılış tarihinden işler. Açılış boş depoya yapılır: aynı göz, ürün ve lotta stok varsa satır reddedilir. Depoda açık sayım varken yüklenemez.

## 8. Dosyaları hazırlama kuralları

- Excel'de **Farklı Kaydet > CSV UTF-8** veya **CSV (noktalı virgülle ayrılmış)** seçin; ikisi de okunur (UTF-8 ve Windows-1254). Türkçe karakterler korunur. Ayraç **noktalı virgül**dür.
- İlk satır başlıktır; sütunlar **başlık adıyla** bulunur (büyük/küçük harf, Türkçe karakter ve boşluk farkı önemsizdir), sıraları önemli değildir. Fazla sütunlar yok sayılır.
- Tarih: `31.12.2026` veya `2026-12-31`.
- Tutar ve miktar: `1500`, `1500,00` veya `1.500,00`. **`1.500` gibi yalnız binlik noktası olan yazım reddedilir** (1,5 mi 1500 mü belirsizdir).
- Müşteri kartı ve tarife dosyaları en çok 2000 satır / 5 MB; Excel dosyaları Dosya Servisi kurallarına tabidir (en çok 20 MB).
- Her içe aktarma önce **Önizle** ile denetlenir. Finans ve depo dosyalarında tek bir hatalı satır varsa **hiçbir şey yazılmaz**; hatalar satır satır gösterilir, dosyayı düzeltip yeniden yükleyin. Müşteri kartı ve tarife dosyalarında hatalı satır atlanır, diğerleri yazılır.
- Aynı dosyayı yanlışlıkla iki kez yüklemek zararsızdır: ikinci yüklemede satırlar "zaten var" diye reddedilir (müşteri/tarife dosyalarında "Atlandı").

## 9. Yanlış yüklenen satırı düzeltme

| Ne | Nasıl |
|---|---|
| Açılış bakiyesi | Cari ekstresinde satırın **Ters çevir** düğmesi; sonra doğru tutarla yeniden yüklenebilir |
| Açık fatura | Cari ekstresinde **Ters çevir**; bağlı ödeme planı da iptal olur. Plan ödenmişse önce ödeme ters çevrilir |
| Banka/kasa açılış hareketi | Hesap ekstresinde hareketin **Ters çevir** düğmesi; doğrusu **Hareket ekle** ile girilir |
| Çek/senet | Durumu **Durum değiştir** ile düzeltin; ödeme/tahsilat bağlantılıysa ilgili kaydı **Ters çevir** |
| Açılış stoğu | **Depo > Hareketler**'de girişi ters çevirin |
| Tarife kalemi, müşteri kartı | **Satış/CRM > Tarifeler** ve **Müşteriler** ekranlarından düzenlenir; ya da dosya düzeltilip **Eşleşirse güncelle** ile yeniden yüklenir |
| Araç/sürücü | Kayıt düzenlenir; ya da Excel düzeltilip **Eşleşirse güncelle** ile yeniden yüklenir |

Kayıtlar silinmez; her düzeltme ters kayıt olarak izlenebilir ve **Denetim Günlüğü**'nde görünür.

## 10. Doğrulama listesi ve bakiye mutabakatı

Geçiş günü eski sistemle karşılaştırın; her satır için eski ve yeni değeri, farkı ve imzayı bir mutabakat tablosuna yazın.

**Cari**
- [ ] **Finans > Raporlar > Yaşlandırma**: müşteri ve tedarikçi toplamları eski sistemin cari bakiye raporuyla aynı (şirket bazında ayrı ayrı).
- [ ] Cari sayısı: dosyadaki satır sayısı = **Finans > Cari** listesindeki yeni cari sayısı.
- [ ] Döviz carilerinde döviz bakiyeleri aynı (TL karşılığı kur farkıyla değişebilir).
- [ ] Rastgele 10 cari için **Ekstre** açılıp açılış hareketi ve açık fatura tutarları eski kayıtla karşılaştırıldı.
- [ ] **Raporlar > Nakit öngörüsü**: tahsilat vadeleri eski sistemdeki vade listesiyle uyumlu.
- [ ] **Finans > Ödeme Planı**: açık tedarikçi faturaları taslak plan olarak listede; onaya gönderilebilir.

**Banka, kasa, çek/senet**
- [ ] **Banka ve Kasa**: her hesabın bakiyesi banka ekstresi / kasa sayımıyla aynı; para birimi ve şirket doğru.
- [ ] **Çek ve Senet**: adet ve toplam tutar eski portföy listesiyle aynı; vadesi geçmiş belge sayısı beklenenle sınırlı.
- [ ] Çek/senetin cari etkisinin iki kez yazılmadığı (bölüm 5b kararı) doğrulandı.

**Tarife ve operasyon**
- [ ] **Satış/CRM > Tarifeler**: müşteri başına tarife ve kalem sayısı fiyat listesiyle aynı; geçerlilik tarihleri doğru.
- [ ] Deneme olarak bir sefer açılıp fiyatın tarifeden geldiği görüldü; sefer deneme sonrası iptal edildi.

**Filo ve personel**
- [ ] **Filo > Araçlar** ve **Sürücüler**: kayıt sayısı eski listeyle aynı; belge bitiş tarihleri doğru; süresi geçmiş belge uyarısı beklenenlerle sınırlı.
- [ ] Plan sınırı: **Abonelik** ekranında araç/kullanıcı kullanımı sınırın altında.

**Depo**
- [ ] **Depo > Stok**: müşteri bazında miktarlar eski sistemin stok raporuyla aynı.

**Kullanıcı ve yetki**
- [ ] Her rolden bir deneme kullanıcısı girip menü ve izinler kılavuzla uyumlu (bkz. [kılavuzlar](kilavuz/README.md)); sınırlı iş yeri kullanıcısı kapsam dışı kaydı göremiyor.

## 11. Geri dönüş planı

Geçiş, eski sistem **salt okunur** olarak saklanarak yapılır; Blackrose'a geçişten sonra en az bir tam dönem eski sistem açık tutulur.

1. **Geçiş öncesi:** eski sistemin tam yedeği ve geçiş günü raporları (cari bakiye, açık fatura, banka/kasa, stok) PDF/Excel olarak saklanır. Blackrose'da deneme kiracısı üzerinde tüm adımlar bir kez denenir.
2. **Hatalı satır:** [bölüm 9](#9-yanlış-yüklenen-satırı-düzeltme)'daki ters kayıtla düzeltilir; veri silinmez.
3. **Hatalı dosya toplu yüklendiyse:** finans ve depo dosyaları hatalı satır varken hiç yazılmadığından yarım yükleme olmaz. Yazılmış ama yanlış dosya için tüm satırlar ters çevrilir ve doğru dosya yeniden yüklenir.
4. **Mutabakat tutmuyorsa (kritik fark):** canlı kullanıma geçmeyin; farkın nedeni bulunana dek eski sistem kullanılmaya devam eder. Ters kayıtlarla düzeltme geçiş gününden sonraki ilk işlem gününe kadar tamamlanamıyorsa geçişi bir sonraki döneme erteleyin.
5. **Canlıya geçildikten sonra vazgeçme:** geçiş tarihinden sonra Blackrose'da girilen işlemler eski sisteme elle aktarılır (geçiş tarihinden sonraki işlem listesi **Cari hareketler** ve **Banka ve Kasa** raporlarından alınır). Bu yüzden geçişten sonraki ilk iki hafta, her gün sonunda kasa ve banka bakiyesinin kontrolü önerilir.
6. **Veri çıkışı:** Blackrose'dan istenen her tablo ekrandan **Excel/CSV** olarak dışa aktarılabilir; SaaS yöneticisi kiracının tam veri dışa aktarımını da alabilir. Çıktılar geri dönüşte yedek olarak kullanılır.
7. **Karar günü:** geri dönüş kararı, geçiş sonrası ilk mutabakat toplantısında (firma sahibi, muhasebe, SaaS yöneticisi) yazılı olarak verilir.
