# Ek 11 — Filojistik ile karşılaştırma

> 2026-11-19. Rakibin 95 özelliği ([ek/10](10_filojistik_ozellikleri.md)) kodumuz ve devreye alma planıyla karşılaştırıldı. Her grup önce bir denetçiyle karşılaştırıldı, sonra ikinci bir denetçi sonucu çürütmeye çalıştı. **Sınır:** kullanım sınırı nedeniyle on gruptan dördünde (yaklaşık F61–F95) ikinci denetim çalışmadı; bu satırlar tek geçişlidir. Fazlara eklenenler: [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md).

**Sonuç:** VAR 5, KISMİ 75, EKSİK 15. "KISMİ" çoğunlukla çekirdeğin var, ayrıntının eksik olduğu anlamına gelir.

| No | Özellik | Durum | Planda | Önerilen faz | Seçenek | Eksik |
|---|---|---|---|---|---|---|
| F01 | Tek dinamik sefer ekranı (çok taşıma modeli) | KISMİ | — | DA-14 | evet | Firma ayarına göre şekillenen sefer modelleri (parsiyel, maden, hafriyat, araç taşıma vb.), özel alan tanımı ve liste kolonu seçimi yok. |
| F02 | Kapsamlı sefer girişi: sefer + fatura + yakıt + harcırah tek kayıtta | KISMİ | DA-1 1.3; DA-2 2.1, 2.2; DA-7 7.3; DA-9 9.2 | DA-1 | evet | Tek formda fatura, yakıt ve harcırah girişi yok; gönderici/alıcı serbest metin (shipperName), il/ilçe yok; sefer giderinde ödeme kasası yok; fatura teslimden önce kesilemiyor. |
| F03 | Sade ve hızlı sefer girişi | KISMİ | — | DA-1 |  | Sadeleştirilmiş form görünümü, il/ilçe seçimi, form içinden '+ Araç' ve '+ Cari / Sürücü' hızlı tanım, fatura no ve muhasebe açıklaması alanı yok. |
| F04 | Çoklu yük ve fiş girişi | KISMİ | DA-1 1.3 | DA-1 |  | Yük kaleminde fiş/kantar no yok; sefer içinde yakıt ödeme kasası ve nakliye tahsilat kasası seçimi yok (ayrı ödeme/tahsilat ekranından yapılıyor). |
| F05 | Araç taşıma / şasi (VIN) takipli sefer | EKSİK | — | DA-1 | evet | Taşınan araçların VIN listesi, yük numarası ve VIN ile izleme yok. |
| F06 | Esnek navlun hesabı ve fiyat önerisi | KISMİ | — | DA-1 | evet | Ürün kataloğundan fiyat önerisi ve genel tarifeye uygulanan müşteri fiyat çarpanı yok (yerine müşteriye özel tarife var). |
| F07 | Öz mal + piyasa (kiralık) araç aynı sefer kaydında, marj görünümü | KISMİ | DA-9 9.6 | DA-1 |  | Sefer kâr kartında gider türü kırılımı (yakıt, masraf, sürücü hakedişi, taşeron) yok; sürücü ücreti kâra girmiyor (DA-9 9.6'da planlı). |
| F08 | Dönüş yükü / boş dönüş takibi | EKSİK | DA-7 7.11 | DA-7 |  | Dönüş durumu (boş/yüklü), gidiş–dönüş seferi bağlantısı ve boş dönüş raporu yok; 7.11 yalnız boş km verisini kapsıyor. |
| F09 | e-Belge kesilmiş seferde silme koruması | KISMİ | — | DA-6 |  | Gönderilmiş/kabul edilmiş e-İrsaliyesi olan seferin iptali engellenmiyor. |
| F10 | Belge galerisi, sevk fişi PDF ve WhatsApp gönderimi | KISMİ | DA-1 1.12 (yalnız teslim belgesi) | DA-1 | evet | Fotoğraf/evrak için küçük resimli galeri ve önizleme yok; sevk fişinin şoföre WhatsApp ile gönderimi yok. |
| F11 | Sefer listesi ekranı (statü, satır içi işlemler, muhasebe özeti) | KISMİ | DA-2 2.7; DA-1 1.1 | DA-1 |  | Durum sekmeleri ve sayıları, satır işlem menüsü, araç tipi ve yük-miktar kolonu, fatura/irsaliye no araması, listede satış/alış/marj özeti yok. |
| F12 | Canlı takip paneli (yalnız illüstrasyonda) | KISMİ | DA-5 5.4, 5.5, 5.6 | DA-5 |  | Panoda bugün tamamlanan sefer ve bugünkü toplam km, seçili seferde ilerleme % ve 'son konum x dk önce' planda adıyla yok. |
| F13 | Dövizli sefer (ihracat) | KISMİ | — | DA-1 |  | MUI sefer gideri formunda kur alanı yok; dövizli gider yalnız TCMB kuruyla çevriliyor. |
| F14 | Sektöre özel alanlar (maden/hafriyat, otomotiv, dağıtım) | KISMİ | DA-1 1.3 | DA-1 | evet | Taşınan araç (plaka/şasi/model) kaydı, işletme/saha bazlı koşul, durak bazında tonajla navlun hesabı yok (ton tarifesi sefer toplamında). |
| F15 | Çok duraklı sefer (durak bazlı rota bilgisi) | KISMİ | DA-1 1.3 (yalnız çoklu yük kalemi) | DA-1 |  | Durak modeli yok: durak başına alım/teslim tipi, gönderen/alıcı cari, il/ilçe, enlem/boylam, adres, ürün-miktar-birim ve durak listesi ekranı. |
| F16 | Renkli durak statüsü ve yük sevkiyat durumu | KISMİ | — | DA-1 |  | Durak bazında durum (Planlandı, Yük Alınacak, Tamamlandı, Arıza) ve sürücü güncellemesinin ofis ekranına anlık düşmesi yok. |
| F17 | Durak bazlı teslim fişi ve belge bağlama | KISMİ | DA-1 1.12 (web'de imzalı teslim) | DA-1 |  | Durak başına teslim fişi/kanıtı, durağa belge yükleme, durak satırından yazdırma ve ödeme işlemi yok. |
| F18 | Rota özeti (yalnız illüstrasyonda) | EKSİK | DA-5 5.5 (mesafe ve ETA) | DA-5 |  | Sefer detayında durak sayısı, teslim edilen/bekleyen durak, toplam km, tahmini süre ve ÇIKIŞ/ARA DURAK/VARIŞ tipli rota kartı yok. |
| F19 | Sefere bağlı fatura girişi | KISMİ | DA-1 1.11; DA-6 6.5 | DA-1 |  | Sefer ekranından alış faturası/masraf açılmıyor; sefere bağlı masraflar gider listesinde görünmüyor (yalnız kâra giriyor); navlun faturasında satır/iskonto yok; stok/depo yok. |
| F20 | Sefer gider kalemleri (yakıt, harcırah, HGS, ceza, diğer) | KISMİ | DA-1 1.10, 1.13; DA-7 7.8; DA-9 9.1, 9.2 | DA-1 |  | Ofisten girilen harcırah sürücü carisine kendiliğinden gitmiyor; sefer gider formunda ceza türü ve kasa/banka ile ödeme seçeneği yok. |
| F21 | Sefer bazlı ödeme/tahsilat (cari hareket) girişi | KISMİ | DA-1 1.10 (kısmen); DA-9 9.1 (kısmen) | DA-1 |  | Sefer ekranından kasa/banka seçimli ödeme ve tahsilat yok; düzenleme yok; SHIPMENT bağlamlı masraflar ve tahsilatlar sefer gider listesinde görünmüyor, tek hareket listesi yok. |
| F22 | Sefer bazlı veya genel gider seçimi | VAR | — | — |  |  |
| F23 | Sefer bazlı kâr-zarar | KISMİ | DA-1 1.6; DA-7 7.4; DA-9 9.6 | DA-1 |  | Taşeron dışı sefer giderinde (yakıt, otoyol, harcırah) net/KDV ayrımı yok; ceza ve komisyon ayrı tür değil (OTHER ya da masraf kalemiyle girilebilir). Taşıyıcı kırılımı VEHICLE içinde var. |
| F24 | Sefere bağlı dijital evrak arşivi | KISMİ | — | DA-1 |  | Belge tipi, belge no/açıklama, tarayıcıda önizleme, paylaşım bağlantısı yok; sürücü uygulamasından tipli belge yükleme yok; kantar fişi alanları yok. |
| F25 | Firmaya özel belge tipleri | EKSİK | — | DA-1 |  | Sefer evrakı için firma tanımlı belge tipi tablosu ve tanım ekranı yok. |
| F26 | Konsolide (toplu) faturalama: N sefer → 1 fatura | EKSİK | DA-1 1.11 | DA-1 |  | 1.11 yalnız başlık; seçim ekranı süzgeçleri (müşteri, tarih, araç, şoför, sefer no) ve kalem biçimi (sefer başına kalem ya da tek kalem) yazılmamış. |
| F27 | Mükerrer faturalama engeli | KISMİ | DA-1 1.11 | DA-1 |  | Çok seferli faturada tekillik kısıtının fatura–sefer bağına taşınması; seçim listesinde faturalanmışın gizlenmesi/rozetle seçilemez olması. |
| F28 | Kalem bazında KDV, tevkifat, iskonto, döviz ve canlı toplam | KISMİ | DA-6 6.2 (yalnız UBL doğrulama) | DA-6 |  | Navlun faturasında kalem yapısı, kalem bazında KDV/tevkifat/iskonto, GİB tevkifat kodu (624) ve canlı ara toplam gösterimi yok. |
| F29 | Logolu cari mutabakat / icmal PDF | KISMİ | — | DA-1 |  | Müşteri ve dönem için sefer dökümlü (tarih, güzergâh, plaka, tutar, fatura durumu) logolu icmal/mutabakat PDF'i ve önizlemesi yok. |
| F30 | Program içinden fatura hazırlama (taslak dahil) | KISMİ | — | DA-6 | evet | Çok kalemli serbest satış faturası (kalem KDV/iskonto/tevkifat), taslak kaydet, yazdır yok; ürün/stok/depo kalemli fatura yok. |
| F31 | Mükellef sorgulama ve e-Fatura / e-Arşiv yönlendirme | KISMİ | — | DA-6 |  | GİB mükellef sorgusu yok; e-Fatura/e-Arşiv otomatik seçilmiyor; müşteri carisinde VKN/TCKN eksik uyarısı yok (yalnız gönderimde hata). |
| F32 | e-Fatura / e-Arşiv oluşturma ve tek tıkla gönderim | KISMİ | DA-6 6.1, 6.2 | DA-6 |  | Senaryo (Temel/Ticari) ve tip (Tevkifat kodu, İstisna) seçimi, seri seçimi, alıcı e-posta/etiket, açıklamaya sefer no/plaka, çok kalem ve fatura ekranından tek tıkla gönderim yok. |
| F33 | e-Belge durum takibi, PDF/XML | KISMİ | DA-6 6.3 | DA-6 |  | Süzgeç yok (cari, no, tip, durum, tarih); tarih/cari/brüt/senaryo/e-posta sütunları yok; PDF yok; XML indirme düğmesi ekranda yok; toplu 'Durumları Güncelle' yok. |
| F34 | Sevkiyattan/seferden otomatik e-İrsaliye | KISMİ | DA-6 6.1, 6.2 | DA-6 |  | Sefer ekranından tek adımda irsaliye oluştur+gönder yok; UBL'de sürücü TCKN, dorse, sevk tarih/saati, teslim adresi eksik. |
| F35 | Gelen e-Fatura: otomatik karşılama, cari eşleşme, alış faturasına dönüştürme | EKSİK | DA-6 6.4, 6.5 | DA-6 |  | Plan VKN ile cari otomatik eşleşmesini (yoksa cari açma önerisi), iskonto taşınmasını ve ticari faturaya kabul/ret yanıtını yazmıyor. |
| F36 | e-SMM ve e-MM desteği | EKSİK | — | DA-6 | evet | e-SMM ve e-MM düzenleme yok. |
| F37 | Kontör yönetimi | EKSİK | — | DA-6 | evet | Entegratör kontör bakiyesi görünmüyor, azalma uyarısı yok. |
| F38 | Çok firmalı (alt firma) e-Fatura | KISMİ | DA-6 6.1, 6.2, 6.4 | DA-6 |  | Gelen kutusunun alıcı VKN'ye göre şirkete ayrılması ve şirket süzgeci/tümü görünümü planda yok; EDocumentsPage firma bilgisi diyaloğu hâlâ varsayılan şirketi düzenliyor. |
| F39 | Seferlerim listesi | KISMİ | DA-10 10.4, 10.9, 10.10 | DA-10 |  | Liste kartında plaka, ürün, tonaj, il/ilçe yok; durum süzgeci yok; alt gezinme çubuğu ve Aracım (araç kartı) / Özlük sayfaları planda yok. |
| F40 | Tek dokunuşla sefer durumu güncelleme | KISMİ | — | DA-10 |  | Olay gönderiminde açıklama yok (TripEventRequest.note var, ekran göndermiyor; yalnız POD'da not); POD ve masraf fişi dışında belge yükleme (CMR, kantar fişi) yok. |
| F41 | KM ve açıklama girişi (çift yönlü not) | KISMİ | DA-10 10.4 (sefer notu), 10.9 (sefer başı/sonu km); DA-2 2.2 | DA-10 |  | Sürücünün sefere/olaya serbest açıklama yazması ve bunun ofiste sefer geçmişinde görünmesi planda yok |
| F42 | Yakıt ve fiş girişi (taslak, operasyon onaylı) | KISMİ | DA-10 10.9 (yakıtta litre); DA-7 7.3 (sürücü uygulamasında litre ve km) | DA-10 |  | Sürücüde istasyon carisi, birim fiyat, KDV, araç seçimi ve seferi olmayan yakıt yok (shipment_id NOT NULL); onaylı yakıt vehicle_expense'e, dolayısıyla araç tüketimine girmiyor |
| F43 | Özlük ve belgeler (geçerlilik, eksik uyarısı, yükleme) | KISMİ | DA-2 2.4 (sürücü özlük alanları); DA-10 10.7 (zimmet) | DA-10 | evet | Sürücüde belge listesi/görüntüleme/yükleme yok; kimlik, ikametgâh, adli sicil, iş sözleşmesi, SGK giriş türleri yok; expires_on NOT NULL (süresiz belge girilemez). DA-1 1.7 yalnız araç belgeleri |
| F44 | Araç bilgileri ve tarih hatırlatmaları | KISMİ | DA-2 2.1 (kalıcı araç–sürücü eşlemesi), 2.4 (şasi/motor no, ruhsat) | DA-10 | evet | Sürücüde 'Aracım' yok; sigorta firması, vites, renk, tescil tarihi alanı yok; vergi (MTV) belge türü yok |
| F45 | Anlık bildirim (push) | EKSİK | DA-10 10.8 | DA-10 |  |  |
| F46 | Telefon numarasıyla giriş | EKSİK | DA-10 10.3 | DA-10 | evet | 10.3 telefon/kullanıcı adı + şifreyi kapsar; şifre gerektirmeyen SMS tek kullanımlık kodla giriş ek/03'te açık soru |
| F47 | Sahadan dijital evrak yükleme | KISMİ | DA-10 10.2 (gerçek cihazda kamera denemesi) | DA-10 |  | Sürücünün sefere türlü, çoklu belge (kantar fişi, irsaliye, tutanak) eklemesi ve galeriden seçmesi yok |
| F48 | Platform ve lisans | KISMİ | DA-10 10.1, 10.2; DA-14 14.1 (sürücü lisansı) | DA-10 | evet | Google Play / App Store'da yayın yok |
| F49 | Sevkiyat kaydı: alış + satış + komisyon tek ekranda (3 iş modeli) | KISMİ | — | DA-1 | evet | Komisyon modeli (taşerondan komisyon, ödeme tipi, veresiye) yok; alış ve satış tek hızlı ekranda değil; formda araç/sürücü ekleme yok |
| F50 | Otomatik alış/satış faturası, KDV, kâr farkı ve tek tıkla e-Fatura | KISMİ | DA-6 6.1–6.4 (e-Fatura gönderimi, gelen fatura); DA-1 1.10 | DA-6 |  | Taşeron gideri purchase_invoice'a bağlanmıyor, gelen e-faturayla eşleşmiyor (6.4 yalnız dönüştürme); komisyon faturası yok |
| F51 | Şoför komisyon, hakediş ve alacak-verecek takibi | KISMİ | DA-9 9.3 (yalnız öz sürücü primi) | DA-9 | evet | Piyasa aracı için komisyon oranı/tutarı ve ödeme tipi (veresiye/nakit/komisyon) yok. Dönem hakediş kapanışı ve hak edilen–ödenen–kalan raporu yok. |
| F52 | Sevkiyat listesi (iş emri ve sevkiyat atama) | KISMİ | DA-2 2.7; DA-13 13.2 | DA-1 |  | Tarih aralığı, müşteri, yükleme yeri, güzergâh, tip, açan kullanıcı, yük, fatura no süzgeçleri yok. Listede tonaj, gelir/gider/fark, fatura no kolonları ve alt toplam yok. |
| F53 | Fabrika/tesis ve rota bazlı ciro, tonaj, kâr-zarar raporu | KISMİ | — | DA-1 |  | Kârlılıkta tonaj kolonu ve yükleme/teslim noktası (fabrika/tesis) kırılımı yok. DA-1 1.6 yalnız tahmini gösterim ve dorseyi kapsıyor. |
| F54 | Cari tipleri ve tip bazlı bakiye/rapor | KISMİ | — | DA-1 |  | 'Fabrika ve Tesis' (yükleme/teslim noktası) türü ve kartı yok. Seferde çıkış/varış serbest metin. |
| F55 | Detaylı cari kartı ve kullanıcı bağlantısı | KISMİ | DA-10 10.3 | DA-9 | evet | Bölge alanı yok. ZTO kartında birden çok yetkili kişi yok (CRM contact yalnız MUI müşteri ekranında). Sürücü dışı carinin kullanıcı hesabına bağlanması yok. |
| F56 | Cariye bağlı dijital evrak arşivi | KISMİ | — | DA-11 |  | ZTO cari kartında (tedarikçi, nakliye firması, personel dahil) evrak bölümü yok. Dosyaya belge türü/adı ve açıklama verilemiyor; önizleme yok. |
| F57 | Otomatik cari hareket, ekstre ve mutabakat | KISMİ | DA-1 1.10 | DA-11 |  | Sefer giderleri fatura/kapanış beklemeden cariye düşmüyor (1.10'da). Cari mutabakat formu yok (tarihli bakiye, PDF/e-posta, karşı taraf yanıtı). |
| F58 | Araç kartı (öz mal / piyasa) | KISMİ | DA-2 2.1, 2.4, 2.5; DA-1 1.8, 1.9 | DA-2 |  | Piyasa (SUBCONTRACTED) aracı araç kartında nakliye firması carisine ve şoförüne bağlanamıyor. Araç kartında açıklama alanı yok. |
| F59 | Araç dijital evrak arşivi ve vade uyarısı | KISMİ | DA-1 1.7; DA-5 5.10 | DA-7 |  | Belge satırına dosya ekleme ekranı yok (politika var). Süresiz belge (ruhsat) girilemiyor. Kalan gün sayısı ve araç kartında eksik zorunlu belge işareti yok. Tır karnesi türü yok. |
| F60 | Sigorta, kasko, muayene, egzoz, MTV takvimi ve otomatik gider fişi | KISMİ | DA-7 7.4, 7.5 | DA-7 |  | Gider fişinde poliçe no, başlangıç/bitiş, sigorta şirketi yok. Gider ilgili belgenin bitişini güncellemiyor. MTV takvimi ve aylık maliyete dağıtım yok. |
| F61 | Sanayi bakım, yakıt ve sarfiyat gider takibi | KISMİ | DA-7 7.1, 7.5, 7.9, 7.10 | DA-7 |  | Araç giderinde garanti bitiş tarihi ve parça/sarfiyat satırı (stok kodu, miktar, birim fiyat) yok; satır düzeyinde 'araç bazında gider-sarfiyat listesi' raporu yok. Yedek parça deposu/stoku yok. |
| F62 | Araç bazlı gelir-gider ve kârlılık raporu | KISMİ | DA-1 1.6; DA-7 7.4, 7.10; DA-9 9.6 | DA-7 |  | Gelir ile gider kalemleri tek raporda değil; maaş, kasko, sigorta, MTV, HGS, muayene, egzoz kolonları, yakıt alım sayısı, min/max km, yakıt oranı, araç türü kırılımı ve yıllık giderlerin aylara dağıtımı yok. |
| F63 | Detaylı özlük kartı ve yaka kartı | KISMİ | DA-2 2.4 | DA-9 | evet | Özlük alanları (sicil, görev, bölüm, çıkış tarihi/nedeni, ücret tipi, kan grubu, askerlik, öğrenim, acil durum kişisi), fotoğraf, yaka kartı PDF ve ofis personeli kartı yok; Faz 12.9 personel kartı DA-9 tablosunda satır değil. |
| F64 | Personel belge takibi ve vade uyarıları | KISMİ | DA-1 1.7 (zorunlu belge kümesi firma ayarı, araç belgeleri) | DA-2 |  | Tanımlanabilir belge tipi yok (kimlik, adli sicil, sözleşme, SGK, takograf kartı, pasaport, vize, ibraname vb.); süresiz belge yok (bitiş zorunlu); tip başına uyarı süresi ve 'N eksik' rozeti yok. |
| F65 | Aylık puantaj | EKSİK | DA-9 9.7 (kısmen, Faz 12.9 devamsızlık) | DA-9 | evet | Günlük kodlu aylık puantaj, boş günleri doldurma, çalışma yeri kodu, hak ediş/mesai hesabı ve ayarları, Excel dökümü yok. |
| F66 | Maaş tahakkuku ve toplu ödeme (yasal bordro değil) | EKSİK | DA-9 9.4, 9.7 (kısmen) | DA-9 |  | Dönemsel tahakkuk ekranı (maaş, prim, mesai, ek, kesinti, avans mahsubu, bakiye) ve seçilen personele tek işlemde kasa/banka toplu ödeme yok. |
| F67 | Avans, ödeme ve sürekli kesintiler | KISMİ | DA-9 9.1 (avans) | DA-9 |  | Sürekli kesinti tanımı ve aylık tahakkuktan otomatik düşüm yok; avans yalnız sürücüye, ofis personeline yok. |
| F68 | İzin yönetimi ve yıllık izin bakiyesi | KISMİ | — | DA-9 | evet | İzin türü, onay, gün hesabı (pazar/resmi tatil, yarım gün), kıdeme göre yıllık hak, bakiye tablosu ve puantaja işleme yok; Faz 12.9 izin DA-9 tablosunda satır değil. |
| F69 | Zimmet takibi | EKSİK | DA-8 8.1–8.8 | DA-8 |  |  |
| F70 | Ürün ve hizmet kartı (barkodlu) | KISMİ | — | DA-6 | evet | Ürün/hizmet kartı (tip, birim, KDV oranı, tevkifat kodu, alış/satış fiyatı) ve faturada otomatik KDV/tevkifat yok; nakliye hizmeti kart olarak tanımlanamıyor. Barkod, görsel, garanti yok. |
| F71 | Giren-çıkan-kalan stok ve çoklu depo | KISMİ | DA-7 7.9 (yalnız lastik envanteri) | DA-7 | evet | Firma stoğu (yedek parça, lastik, yağ) yok; alış faturasından stok girişi, min stok/kritik seviye uyarısı, barkodla arama, depo doluluk % yok. |
| F72 | Stok bakiye ve ürün bazlı lojistik raporları | KISMİ | DA-13 13.2 (Excel/PDF yayılımı) | DA-1 | evet | Dönemsel giren/çıkan/kalan raporu, ürün grubu/tipi, toplamlar yok; yük kalemi ürün kartına bağlı olmadığından ürün bazlı taşıma (ton, m3) raporu yok. |
| F73 | Çoklu kasa/banka ve çoklu para birimi | VAR | — | — |  |  |
| F74 | İşletme masraf-gelir girişi | KISMİ | DA-9 9.1, 9.2 (avans, harcırah tarifesi) | DA-1 |  | Sefer ekranında yakıt/harcırah/geçiş girerken ödeme kasası seçilip aynı işlemde kasadan çıkış yapılamıyor; ödeme ayrıca girilmeli. |
| F75 | Kasa giriş-çıkış ve kasa bazlı alt toplam raporları | KISMİ | DA-13 13.2 (Excel/PDF yayılımı) | DA-11 |  | Çok kasalı listede kasa başlığı altında gruplama ve kasa bazında alt toplam yok; PDF çıktısı yok. |
| F76 | Çek ve senet takibi | VAR | — | — |  |  |
| F77 | Sefer emri raporları (11) | KISMİ | DA-1 1.6; DA-2 2.7; DA-7 7.1, 7.2, 7.6, 7.10; DA-13 13.2 | DA-7 |  | Tarih aralıklı sefer emri listesi, rota-yük listesi, gönderici/alıcı bazlı tonaj ve tonaj+fiyat, sürücü kırılımlı kârlılık yok. |
| F78 | Sevkiyat ve komisyon raporları (4) | KISMİ | — | DA-1 | evet | Piyasa aracının plaka ve şoförü tutulmuyor; fabrika/tesis (yükleme noktası) cari kartına bağlı değil; sevkiyat listesi, fabrika/sürücü/araç bazlı sevkiyat ve komisyon raporu yok. |
| F79 | Cari hesap raporları (5) | KISMİ | DA-7 7.5 (gider ekranında araç süzgeci, kısmen) | DA-7 |  | Tedarikçi cari ekstresinde araç kırılımı (Cari Ekstresi: Araç Giderleri) yok; ekstre araç bilgisi taşımıyor. |
| F80 | Araç ve filo raporları (6) | KISMİ | DA-1 1.7; DA-2 2.7; DA-7 7.1, 7.4, 7.10; DA-13 13.2 | DA-7 |  | MTV (vergi) takibi yok; tüm araçlar için belge takip çizelgesi yok; akaryakıt alım raporu (istasyon/dönem) yok; öz mal/piyasa sahiplik süzgeci yok. |
| F81 | Ürün-stok ve kasa raporları (4 + 2) | KISMİ | DA-13 13.2 | DA-13 | evet | Barkod/evrensel kod alanı ve listesi yok; depo stok ekranlarında Excel/PDF yok (13.2 kapsar). |
| F82 | Ortak rapor özellikleri: filtre, sıralama, Excel/PDF/yazdır | KISMİ | DA-13 13.2; DA-7 7.10 | DA-13 |  | Rapor çıktılarında firma logosu yok; MUI raporlarında araç/sürücü/güzergâh/durum/cari süzgeç seti ve alt toplam standart değil. |
| F83 | Özet pano ve grafikler | KISMİ | DA-5 5.6 (pano gecikme göstergesi); DA-7 7.11 | DA-7 |  | Ana panoda grafik yok: aylık kâr-zarar, 6 aylık ciro, gelir dağılımı, doluluk %, net kâr %, hazır rapor kısayolları. |
| F84 | Kullanıcı yönetimi (sınırsız kullanıcı) | KISMİ | DA-0 0.1; DA-10 10.3, 10.8 | DA-3 |  | Kullanıcı kodu, GSM alanı yok; kullanıcının bir cariye bağlanması yok; push kimliği DA-10 10.8 kapsamında. |
| F85 | Ayrı web ve mobil rol, role özel giriş sayfası | KISMİ | DA-10 10.3 | DA-10 | evet | Kullanıcıya ayrı mobil rol ve rol başına mobil giriş sayfası yok. |
| F86 | Rol bazlı yetki (modül, ekran, işlem) | VAR | DA-3 3.3 | — |  |  |
| F87 | Rol bazlı muhasebe modu (mali veriyi gizleme) | KISMİ | — | DA-1 |  | Sefer, teklif ve araç ekranlarında fiyat, maliyet, kâr alanları yetkisiz operasyon kullanıcısından gizlenmiyor. |
| F88 | Fabrika/tesis (müşteri) kullanıcıları ve araç talebi | EKSİK | DA-14 14.6; DA-12 12.2–12.3 | DA-14 | evet | Müşteri kullanıcısı, yetkili olduğu fabrika/cari ataması, kendi araç talebini açma ve durumunu görme ekranı yok. |
| F89 | Firmaya özel uyarlama (dinamik kolon, özel alan, tanımlar) | KISMİ | — | DA-14 | evet | Dinamik sefer kolonları, firmaya özel alanlar, özel belge tipi ve taşıma modeli tanımı, statü renk lejantı yok. |
| F90 | Çoklu cihaz, eşzamanlı kullanım | VAR | DA-10 10.1, 10.2 | — |  |  |
| F91 | Kullanıcı bazlı işlem izleme (denetim kaydı) | KISMİ | DA-1 1.8, 1.9 | DA-1 |  | Silme tarihi ve silen kişi için ayrı alan yok; MUI kart ve detay ekranlarında (araç, sürücü, sefer, müşteri) kaydı oluşturan ve son güncelleyen bilgisi gösterilmiyor. |
| F92 | Excel'den veri aktarımı | KISMİ | DA-2 2.6, DA-3 3.1–3.2, DA-8 8.8, DA-13 13.3, 13.5 | DA-3 |  | İçe aktarımlar yalnız CSV kabul ediyor (.xlsx doğrudan yüklenemiyor); CRM müşteri kartı (adres, vergi no, irtibat) ve tarife için toplu içe aktarım ucu yok. |
| F93 | Müşteriye özel rapor, ekran ve modül geliştirme | EKSİK | — | DA-14 | evet | Kullanıcının kendi raporunu tanımlayabileceği yapı ve firmaya özel ekran/alan desteği yok; bu bir hizmet kalemi olarak da tanımlı değil. |
| F94 | Paket yapısı ve limitler | KISMİ | DA-0 0.1, DA-14 14.1 | DA-14 | evet | Yıllık peşin faturalama dönemi yok; pakete göre modül kısıtı (örn. e-dönüşüm yalnız üst pakette) yok; öz mal ve taşeron/piyasa aracı için ayrı sınır yok. |
| F95 | Paket listesinde ayrıca adı geçen takip kalemleri | KISMİ | DA-1 1.7, 1.13; DA-7 7.8, 7.9; DA-9 9.1, 9.2; DA-12; DA-13 13.5; DA-14 14.6 | DA-9 | evet | Personel puantajı (çalışılan gün, izin, rapor) planda yok; diğer kalemler planda. |

## Ayrıntı

### F01 — Tek dinamik sefer ekranı (çok taşıma modeli)

**Durum:** KISMİ · **Seçenek**

**Bizde:** Tek sefer ekranı var (ShipmentsPage/ShipmentDetailPage), etapta TransportMode ROAD/SEA/RAIL/AIR ve uluslararası bölüm. Özel alan ya da liste kolonu ayarı kodda yok (customField vb. aramasında sonuç yok).

**Eksik:** Firma ayarına göre şekillenen sefer modelleri (parsiyel, maden, hafriyat, araç taşıma vb.), özel alan tanımı ve liste kolonu seçimi yok.

**Önerilen iş (DA-14):** Sefer modeli şablonları: firma ayarında model tanımı, modele göre özel alanlar (tip, zorunluluk) ve sefer listesinde görünecek kolon seçimi.

**Seçenek notu:** Çok sektörlü SaaS satışı için gerekir; 75 araçlı tek firmanın günlük işi için şart değil. Büyük iş (veri modeli, dinamik form ve liste).


### F02 — Kapsamlı sefer girişi: sefer + fatura + yakıt + harcırah tek kayıtta

**Durum:** KISMİ · **Seçenek**

**Bizde:** Sefer formu, etap ataması, trip_cost (FUEL/PER_DIEM/TOLL, documentNo, accountId) ve navlun faturası (tevkifat dahil) ayrı adımlarda. Fatura yalnız DELIVERED sonrası (TripFinanceService:118); TripCost'ta kasa alanı yok.

**Eksik:** Tek formda fatura, yakıt ve harcırah girişi yok; gönderici/alıcı serbest metin (shipperName), il/ilçe yok; sefer giderinde ödeme kasası yok; fatura teslimden önce kesilemiyor.

**Önerilen iş (DA-1):** Hızlı sefer modu: sefer, navlun faturası, yakıt (litre, fiş no, ödeme kasası) ve harcırahı (kasa) tek formda kaydetme; gönderici/alıcıyı cari ve il/ilçe olarak seçme.

**Seçenek notu:** Mevcut akış adım adım çalışıyor; tek form ve teslim öncesi fatura, akış kuralını değiştirir. Orta-büyük iş, finans motoruna dokunur.


### F03 — Sade ve hızlı sefer girişi

**Durum:** KISMİ

**Bizde:** NewShipmentDialog (ShipmentsPage.tsx) tek diyalog; origin/destination serbest metin; form içinden araç/cari/sürücü ekleme düğmesi yok.

**Eksik:** Sadeleştirilmiş form görünümü, il/ilçe seçimi, form içinden '+ Araç' ve '+ Cari / Sürücü' hızlı tanım, fatura no ve muhasebe açıklaması alanı yok.

**Önerilen iş (DA-1):** Yeni sefer formunda sade görünüm (gelişmiş alanlar katlanır), il/ilçe seçimi ve form içinden hızlı araç/cari/sürücü tanımı.


### F04 — Çoklu yük ve fiş girişi

**Durum:** KISMİ

**Bizde:** shipment_cargo sefer başına çok kalem destekliyor; ön yüz tek kalem gönderiyor (ShipmentsPage:166). ShipmentCargo'da fiş/kantar no yok; seferde ödeme/tahsilat kasası yok.

**Eksik:** Yük kaleminde fiş/kantar no yok; sefer içinde yakıt ödeme kasası ve nakliye tahsilat kasası seçimi yok (ayrı ödeme/tahsilat ekranından yapılıyor).

**Önerilen iş (DA-1):** Yük kalemine fiş/kantar no alanı; sefer toplam tonajının kalemlerden hesaplanması ve listede gösterimi.


### F05 — Araç taşıma / şasi (VIN) takipli sefer

**Durum:** EKSİK · **Seçenek**

**Bizde:** vin/chassis/şasi aramasında yalnız finans eşleşmeleri çıktı (yanlış eşleşme); yük kaleminde VIN alanı yok. DA-2 2.4 yalnız kendi aracın şasi no'su.

**Eksik:** Taşınan araçların VIN listesi, yük numarası ve VIN ile izleme yok.

**Önerilen iş (DA-1):** Araç taşıma seferi: yük kaleminde VIN/şasi no ve yük no listesi, VIN ile sefer arama ve teslimde VIN bazlı onay.

**Seçenek notu:** Yalnız oto taşıyıcı işi yapan firma için gerekir; müşterinin bu işi yaptığı belgelerde yok. Orta iş.


### F06 — Esnek navlun hesabı ve fiyat önerisi

**Durum:** KISMİ · **Seçenek**

**Bizde:** tariff/tariff_line (V5): unit, origin/destination, müşteriye özel tarife (account_id), yakıt/ADR ekleri; sefer formunda tarife, teklif satırı ya da manualNet seçimi (ShipmentsPage:91-120).

**Eksik:** Ürün kataloğundan fiyat önerisi ve genel tarifeye uygulanan müşteri fiyat çarpanı yok (yerine müşteriye özel tarife var).

**Önerilen iş (DA-1):** Müşteri kartında fiyat çarpanı (%) ve genel tarife fiyatına otomatik uygulanması; yük türü/ürün seçilince tarife satırından fiyat önerisi.

**Seçenek notu:** Müşteriye özel tarife aynı ihtiyacı karşılıyor; çarpan kolaylık sağlar. Küçük iş.


### F07 — Öz mal + piyasa (kiralık) araç aynı sefer kaydında, marj görünümü

**Durum:** KISMİ

**Bizde:** Etap araç ya da carrier_account_id alır; taşeron gideri cariye işlenir. Sefer kâr kartı (FinanceSections) ve Kârlılık raporunda OWNERSHIP kırılımı (Öz filo / Taşeron) ekranda var.

**Eksik:** Sefer kâr kartında gider türü kırılımı (yakıt, masraf, sürücü hakedişi, taşeron) yok; sürücü ücreti kâra girmiyor (DA-9 9.6'da planlı).

**Önerilen iş (DA-1):** Sefer kâr kartında ve kârlılık raporunda gider türü kırılımı (yakıt, geçiş, harcırah, diğer masraf, taşeron).


### F08 — Dönüş yükü / boş dönüş takibi

**Durum:** EKSİK

**Bizde:** Seferde dönüş durumu ya da dönüş seferi bağlantısı yok; backhaul/return/boş km aramasında sonuç yok.

**Eksik:** Dönüş durumu (boş/yüklü), gidiş–dönüş seferi bağlantısı ve boş dönüş raporu yok; 7.11 yalnız boş km verisini kapsıyor.

**Önerilen iş (DA-7):** Seferde dönüş durumu (boş/yüklü) ve dönüş seferine bağlantı; araç bazında boş dönüş oranı ve atıl km maliyeti raporu.


### F09 — e-Belge kesilmiş seferde silme koruması

**Durum:** KISMİ

**Bizde:** Sefer silme ucu yok; iptal IN_TRANSIT öncesi serbest, yalnız cariye işlenmiş taşeron gideri engelliyor (ShipmentService:194). İrsaliye etaplar atanınca yayımlanıp e-İrsaliye gönderilebiliyor.

**Eksik:** Gönderilmiş/kabul edilmiş e-İrsaliyesi olan seferin iptali engellenmiyor.

**Önerilen iş (DA-6):** Gönderilmiş/kabul edilmiş e-İrsaliyesi olan seferin iptalini engelleme; önce e-İrsaliye iptali istenmesi.


### F10 — Belge galerisi, sevk fişi PDF ve WhatsApp gönderimi

**Durum:** KISMİ · **Seçenek**

**Bizde:** FilesSection ownerType SHIPMENT yalnız düz liste ve indirme (önizleme yok); CMR/irsaliye PDF (ShipmentDetailPage:226); teslim imza/fotoğrafı var. whatsapp/wa.me aramasında sonuç yok.

**Eksik:** Fotoğraf/evrak için küçük resimli galeri ve önizleme yok; sevk fişinin şoföre WhatsApp ile gönderimi yok.

**Önerilen iş (DA-1):** Sefer dosyalarında küçük resimli galeri ve önizleme; sevk fişi PDF'i için süreli paylaşım bağlantısı ve WhatsApp ile gönder düğmesi.

**Seçenek notu:** Sürücü uygulaması (DA-10) seferi zaten gösteriyor; WhatsApp yalnız kolaylık. Galeri küçük, WhatsApp bağlantısı küçük-orta iş.


### F11 — Sefer listesi ekranı (statü, satır içi işlemler, muhasebe özeti)

**Durum:** KISMİ

**Bizde:** ShipmentsPage.tsx: no, müşteri, güzergâh, tarih, renkli durum çipi, tutar; durum süzgeci; arama yalnız no/çıkış/varış (ShipmentRepositories:54). Marj yalnız sefer detayında ve ProfitPage'de.

**Eksik:** Durum sekmeleri ve sayıları, satır işlem menüsü, araç tipi ve yük-miktar kolonu, fatura/irsaliye no araması, listede satış/alış/marj özeti yok.

**Önerilen iş (DA-1):** Sefer listesi: durum sekmeleri ve sayıları, satır işlem menüsü (düzenle, fatura, gider, ödeme/tahsilat, belge yükle), araç tipi ve yük/miktar kolonu, fatura-irsaliye no araması, satış/alış/marj % özeti.


### F12 — Canlı takip paneli (yalnız illüstrasyonda)

**Durum:** KISMİ

**Bizde:** Pano OperationsWidget: son 30 gün KPI, yoldaki ve fatura bekleyen sayısı. Sefer detayında LocationSection son konum satırı (plaka, zaman, koordinat, hız); harita, ETA, ilerleme yok.

**Eksik:** Panoda bugün tamamlanan sefer ve bugünkü toplam km, seçili seferde ilerleme % ve 'son konum x dk önce' planda adıyla yok.

**Önerilen iş (DA-5):** Operasyon panosuna bugün tamamlanan sefer ve bugünkü km göstergesi; seçili seferde ilerleme %, kalan mesafe, tahmini varış ve 'son konum x dk önce' satırı (DA-5 verisiyle).


### F13 — Dövizli sefer (ihracat)

**Durum:** KISMİ

**Bizde:** Yeni sefer formunda para birimi; navlun faturasında elle kur (FinanceSections:122); SaveCostRequest exchangeRate alıyor ama AddCostDialog göndermiyor; ZTO masraf ve taşeron formunda kur var.

**Eksik:** MUI sefer gideri formunda kur alanı yok; dövizli gider yalnız TCMB kuruyla çevriliyor.

**Önerilen iş (DA-1):** Sefer gideri formuna elle kur alanı (boşsa TCMB); yakıt, harcırah, geçiş satırlarında döviz tutar ve TL karşılığı birlikte gösterilsin.


### F14 — Sektöre özel alanlar (maden/hafriyat, otomotiv, dağıtım)

**Durum:** KISMİ · **Seçenek**

**Bizde:** Müşteriye özel tarife, birim TRIP/TON/PALLET/KM (CrmTypes.PriceUnit); ek durak ücreti; yükte weight_kg; irsaliye belgesi; şube (branch_id). Taşınan araç alanı yok.

**Eksik:** Taşınan araç (plaka/şasi/model) kaydı, işletme/saha bazlı koşul, durak bazında tonajla navlun hesabı yok (ton tarifesi sefer toplamında).

**Önerilen iş (DA-1):** Yük kalemine sektör alanları: taşınan araç (plaka, şasi, marka/model), işletme/saha adı; ton bazlı tarifeyle durak tonajından navlun hesabı.

**Seçenek notu:** Müşteri genel yük taşıyorsa gerekmez; sektör müşterisi gelirse orta büyüklükte iş (yük modeli + fiyatlama).


### F15 — Çok duraklı sefer (durak bazlı rota bilgisi)

**Durum:** KISMİ

**Bizde:** shipment_leg: sıra, çıkış/varış metni, planlı başlangıç/bitiş, araç/dorse/sürücü/taşeron (V7). Gönderen/alıcı seferde tek ve metin; durakta cari, il/ilçe, koordinat, ürün yok.

**Eksik:** Durak modeli yok: durak başına alım/teslim tipi, gönderen/alıcı cari, il/ilçe, enlem/boylam, adres, ürün-miktar-birim ve durak listesi ekranı.

**Önerilen iş (DA-1):** Sefer durakları (shipment_stop): sıra, tip (alım/teslim), gönderen/alıcı cari, il/ilçe, adres, enlem/boylam, planlı tarih, ürün-miktar-birim; sefer detayında durak listesi ve düzenleme.


### F16 — Renkli durak statüsü ve yük sevkiyat durumu

**Durum:** KISMİ

**Bizde:** Sefer düzeyinde renkli durum ve ilerletme düğmesi (common.ts STATUS_COLORS, nextStatus); EXCEPTION olayı kırmızı; sürücü uygulamasından durum. Ofis ekranında refetchInterval/push yok.

**Eksik:** Durak bazında durum (Planlandı, Yük Alınacak, Tamamlandı, Arıza) ve sürücü güncellemesinin ofis ekranına anlık düşmesi yok.

**Önerilen iş (DA-1):** Durak durumu (planlandı, yük alınacak, tamamlandı, araç arızalı) ve renkleri; sürücü uygulamasından durak güncellemesi; sefer ve durak ekranlarının kendiliğinden yenilenmesi.


### F17 — Durak bazlı teslim fişi ve belge bağlama

**Durum:** KISMİ

**Bizde:** Teslim kanıtı sefere tek (proof_of_delivery.shipment_id UNIQUE); CMR/irsaliye sefer başına tek (UNIQUE shipment_id,type); dosyalar FilesSection ile sefere bağlı.

**Eksik:** Durak başına teslim fişi/kanıtı, durağa belge yükleme, durak satırından yazdırma ve ödeme işlemi yok.

**Önerilen iş (DA-1):** Durak başına teslim kanıtı (alıcı, imza, foto) ve belge bağlama; durak satırında düzenle, belge yükle, durum değiştir, teslim fişi yazdır işlemleri.


### F18 — Rota özeti (yalnız illüstrasyonda)

**Durum:** EKSİK

**Bizde:** Durak modeli yok; etaplar sıra numaralı tabloda (LegsSection); mesafe seferde elle/tablodan (distance_km); tahmini süre hesabı yok.

**Eksik:** Sefer detayında durak sayısı, teslim edilen/bekleyen durak, toplam km, tahmini süre ve ÇIKIŞ/ARA DURAK/VARIŞ tipli rota kartı yok.

**Önerilen iş (DA-5):** Sefer detayında rota özeti kartı: durak sayısı, teslim edilen/bekleyen, toplam km, tahmini süre; durak tipi (çıkış/ara/varış), gönderen→alıcı, ürün-tonaj, durum.


### F19 — Sefere bağlı fatura girişi

**Durum:** KISMİ

**Bizde:** Navlun faturası sefer başına tek, KDV/tevkifat otomatik. ZTO masraf formu SHIPMENT bağlamlı satırlı (iskonto, KDV, tevkifat, kur, cari/kasa/banka), sefer kârına giriyor. Araç gideri sefere bağlanabiliyor.

**Eksik:** Sefer ekranından alış faturası/masraf açılmıyor; sefere bağlı masraflar gider listesinde görünmüyor (yalnız kâra giriyor); navlun faturasında satır/iskonto yok; stok/depo yok.

**Önerilen iş (DA-1):** Sefer detayından 'Fatura Ekle': SHIPMENT bağlamlı masraf formunu açma, var olan alış faturasını sefere bağlama, bağlı masrafların gider listesinde gösterimi; navlun faturasına satır ve iskonto.


### F20 — Sefer gider kalemleri (yakıt, harcırah, HGS, ceza, diğer)

**Durum:** KISMİ

**Bizde:** CostKind: FUEL, TOLL, PER_DIEM, BORDER_FEE, OTHER; ofis formunda cari elle seçilir; sürücü masrafı onayda sürücü carisine. Ceza türü yok; ZTO masrafta kalem kullanıcı tanımlı, kasa/banka ödemeli.

**Eksik:** Ofisten girilen harcırah sürücü carisine kendiliğinden gitmiyor; sefer gider formunda ceza türü ve kasa/banka ile ödeme seçeneği yok.

**Önerilen iş (DA-1):** Sefer gider formu: harcırahta etap sürücüsünün carisi kendiliğinden seçilsin; ceza türü (DA-7 kaydına bağlı); ödeme şekli cari/kasa/banka (FundLedgerService ile).


### F21 — Sefer bazlı ödeme/tahsilat (cari hareket) girişi

**Durum:** KISMİ

**Bizde:** ShipmentDetailPage CostsSection/AddCostDialog: tür, cari, tutar, para birimi, tarih, açıklama, açık satırı silme (trip_cost). ZTO masraf ekranında SHIPMENT bağlamlı masraf nakit/banka ödenebilir.

**Eksik:** Sefer ekranından kasa/banka seçimli ödeme ve tahsilat yok; düzenleme yok; SHIPMENT bağlamlı masraflar ve tahsilatlar sefer gider listesinde görünmüyor, tek hareket listesi yok.

**Önerilen iş (DA-1):** Sefer ekranında 'sefer hareketleri': kasa/banka seçimli ödeme ve tahsilat (FundLedgerService/LedgerService, kaynak sefer); sefere bağlı trip_cost, masraf, tahsilat tek listede; ters kayıtla düzeltme.


### F22 — Sefer bazlı veya genel gider seçimi

**Durum:** VAR

**Bizde:** Expense bağlam türü GENERAL/VEHICLE/SHIPMENT/WAREHOUSE/DRIVER (FinanceTypes, expenseFormLogic); firma tanımlı expense_item; ödeme cari ya da nakit/banka; ZTO genel masraf ekranları.


### F23 — Sefer bazlı kâr-zarar

**Durum:** KISMİ

**Bizde:** Sefer ekranında gelir/gider/marj % (tahmini dahil). ReportService kırılımları SHIPMENT, CUSTOMER, ROUTE, VEHICLE (taşeron ayağı 'Taşeron: cari' satırı), OWNERSHIP; yalnız faturalı sefer.

**Eksik:** Taşeron dışı sefer giderinde (yakıt, otoyol, harcırah) net/KDV ayrımı yok; ceza ve komisyon ayrı tür değil (OTHER ya da masraf kalemiyle girilebilir). Taşıyıcı kırılımı VEHICLE içinde var.

**Önerilen iş (DA-1):** Sefer gider girişine net/KDV ayrımı (taşeron dışı türler) ve ceza, komisyon gider türleri; kârın net tutardan hesabı.


### F24 — Sefere bağlı dijital evrak arşivi

**Durum:** KISMİ

**Bizde:** stored_file owner SHIPMENT, ShipmentDetailPage FilesSection: yükle/listele/indir/sil; FileService pdf, png, jpg kabul. Sürücü uygulaması yalnız teslim fotoğrafı ve masraf fişi yükler.

**Eksik:** Belge tipi, belge no/açıklama, tarayıcıda önizleme, paylaşım bağlantısı yok; sürücü uygulamasından tipli belge yükleme yok; kantar fişi alanları yok.

**Önerilen iş (DA-1):** Sefer dosyalarına belge tipi, belge no ve açıklama; ekranda resim/PDF önizleme ve süreli paylaşım bağlantısı; sürücü uygulamasından tipli belge yükleme (DA-10 ekranı).


### F25 — Firmaya özel belge tipleri

**Durum:** EKSİK

**Bizde:** stored_file'da tür kolonu yok (V5, sonradan değişmedi); account_document_type yalnız finans belgeleri için; filo belge türleri kodda sabit.

**Eksik:** Sefer evrakı için firma tanımlı belge tipi tablosu ve tanım ekranı yok.

**Önerilen iş (DA-1):** Sefer belge tipi tablosu ve tanım ekranı (ekle/düzenle/pasif); hazır tipler: Araç Arızası, Boşaltma, Dolum, Fatura-Fiş, Kantar Fişi, Teslim Evrakı, Diğer.


### F26 — Konsolide (toplu) faturalama: N sefer → 1 fatura

**Durum:** EKSİK

**Bizde:** freight_invoice.shipment_id NOT NULL ve freight_invoice_active_uq: bir sefere bir fatura (V7); kodda çok seferli fatura yok.

**Eksik:** 1.11 yalnız başlık; seçim ekranı süzgeçleri (müşteri, tarih, araç, şoför, sefer no) ve kalem biçimi (sefer başına kalem ya da tek kalem) yazılmamış.

**Önerilen iş (DA-1):** 1.11 kapsamına ek: toplu fatura ekranında müşteri+tarih (araç, şoför, sefer no) süzgeci, çoklu seçim; sefer başına kalem (güzergâh, plaka açıklamada) ya da tek kalem seçeneği.


### F27 — Mükerrer faturalama engeli

**Durum:** KISMİ

**Bizde:** freight_invoice_active_uq (sefer başına tek ISSUED fatura) ve sefer INVOICED durumu engelliyor; toplu seçim listesi olmadığından rozet/gizleme yok.

**Eksik:** Çok seferli faturada tekillik kısıtının fatura–sefer bağına taşınması; seçim listesinde faturalanmışın gizlenmesi/rozetle seçilemez olması.

**Önerilen iş (DA-1):** Toplu faturada sefer başına tek etkin fatura kısıtı (fatura–sefer bağ tablosunda tekil indeks); seçim listesinde faturalanmış seferin gizlenmesi ya da rozetli ve seçilemez gösterimi.


### F28 — Kalem bazında KDV, tevkifat, iskonto, döviz ve canlı toplam

**Durum:** KISMİ

**Bizde:** freight_invoice tek tutar: net, KDV, tevkifat, toplam, döviz + net_tl (V7); iskonto kolonu yok. UblWriter tek InvoiceLine 'Navlun bedeli'; GİB tevkifat kodu yok.

**Eksik:** Navlun faturasında kalem yapısı, kalem bazında KDV/tevkifat/iskonto, GİB tevkifat kodu (624) ve canlı ara toplam gösterimi yok.

**Önerilen iş (DA-6):** Navlun faturasına kalem tablosu: kalem bazında KDV, GİB kodlu tevkifat (624 dahil), iskonto, döviz ve TL karşılığı; ekranda canlı toplam; UBL'de çok kalem ve tevkifat kodu.


### F29 — Logolu cari mutabakat / icmal PDF

**Durum:** KISMİ

**Bizde:** ZTO AccountStatementPage: şirket logolu cari ekstre, tarayıcıdan yazdır. Sefer dökümlü icmal/mutabakat kodda yok ('reconcil' yalnız banka ekstresi ve kur).

**Eksik:** Müşteri ve dönem için sefer dökümlü (tarih, güzergâh, plaka, tutar, fatura durumu) logolu icmal/mutabakat PDF'i ve önizlemesi yok.

**Önerilen iş (DA-1):** Müşteri + dönem için logolu sefer icmali/mutabakat belgesi (tarih, güzergâh, plaka, tutar, faturalı/faturasız) önizleme ve PDF; toplu fatura ekranından da açılır.


### F30 — Program içinden fatura hazırlama (taslak dahil)

**Durum:** KISMİ · **Seçenek**

**Bizde:** Borç/Alacak belgesi 'Satış Faturası': tek satır iskonto, KDV, tevkifat, döviz/kur (V28; durum OPEN/CANCELLED). Çok kalemli yapı yalnız alış masrafında (expense_line, V40). Taslak yok.

**Eksik:** Çok kalemli serbest satış faturası (kalem KDV/iskonto/tevkifat), taslak kaydet, yazdır yok; ürün/stok/depo kalemli fatura yok.

**Önerilen iş (DA-6):** Serbest satış faturası ekranı: çok kalem (hizmet/ürün, birim, miktar, fiyat, iskonto, KDV, tevkifat), taslak/tamamlandı durumu, yazdır, e-belgeye gönderim; stok/depo kalemi isteğe bağlı.

**Seçenek notu:** Nakliye işi navlun faturasıyla yürür; serbest çok kalemli fatura ve stok/depo kalemi genel ERP özelliği. Orta–büyük iş (L).


### F31 — Mükellef sorgulama ve e-Fatura / e-Arşiv yönlendirme

**Durum:** KISMİ

**Bizde:** EDocumentsPage gönderimde tür elle seçilir (chooseKind ipucu); EFATURA'da alıcı VKN yoksa CUSTOMER_TAX_REQUIRED. CompanyEDocumentTab 'GİB Mükellef Sorgula' pasif. Cari formunda VKN yalnız YPS/AKY grubunda zorunlu.

**Eksik:** GİB mükellef sorgusu yok; e-Fatura/e-Arşiv otomatik seçilmiyor; müşteri carisinde VKN/TCKN eksik uyarısı yok (yalnız gönderimde hata).

**Önerilen iş (DA-6):** Entegratör üzerinden GİB mükellef sorgusu (sonuç ve etiket önbelleği); gönderimde e-Fatura/e-Arşiv otomatik seçimi; müşteri cari kartında ve fatura kesiminde VKN/TCKN eksik uyarısı.


### F32 — e-Fatura / e-Arşiv oluşturma ve tek tıkla gönderim

**Durum:** KISMİ

**Bizde:** EDocumentService.sendInvoice: profil TEMELFATURA/EARSIVFATURA sabit, tek toplam (net/KDV/tevkifat); gönderim yalnız e-belge ekranındaki 'bekleyenler' listesinden; sağlayıcı sahte/ayarsız.

**Eksik:** Senaryo (Temel/Ticari) ve tip (Tevkifat kodu, İstisna) seçimi, seri seçimi, alıcı e-posta/etiket, açıklamaya sefer no/plaka, çok kalem ve fatura ekranından tek tıkla gönderim yok.

**Önerilen iş (DA-6):** Fatura gönderim diyaloğu: senaryo (Temel/Ticari), tip (Satış/Tevkifat kodu/İstisna), şirket serisi, alıcı e-posta/GİB etiketi; açıklamaya sefer no ve plaka; UBL'de çok kalem; navlun faturası ekranından tek tıkla gönder.


### F33 — e-Belge durum takibi, PDF/XML

**Durum:** KISMİ

**Bizde:** EDocumentsPage: gönderilenler listesi (şirket, no, tür, ETTN, durum), satır başı Durum Sorgula/İptal; EDocumentStatusJob otomatik sorgu. GET /e-documents/{id}/ubl var ama ekran çağırmıyor.

**Eksik:** Süzgeç yok (cari, no, tip, durum, tarih); tarih/cari/brüt/senaryo/e-posta sütunları yok; PDF yok; XML indirme düğmesi ekranda yok; toplu 'Durumları Güncelle' yok.

**Önerilen iş (DA-6):** e-Belge listesine süzgeçler (cari, no, tip, durum, tarih aralığı), tarih/cari/brüt/senaryo/e-posta sütunları, toplu durum güncelleme, XML indirme düğmesi ve entegratörden PDF görüntüleme/indirme.


### F34 — Sevkiyattan/seferden otomatik e-İrsaliye

**Durum:** KISMİ

**Bizde:** ShipmentDetailPage 'İrsaliye' düğmesi → ShipmentDocumentService.generate(WAYBILL) (plaka, sürücü, ağırlık); UblWriter.waybill; gönderim e-belge ekranından elle; numara IRS-yıl-sıra, şirket bazlı değil.

**Eksik:** Sefer ekranından tek adımda irsaliye oluştur+gönder yok; UBL'de sürücü TCKN, dorse, sevk tarih/saati, teslim adresi eksik.

**Önerilen iş (DA-6):** Sefer ekranından tek adımda e-İrsaliye oluştur ve gönder (yüklemede otomatik öneri); UBL'ye sürücü ad/TCKN, çekici ve dorse plakası, sevk tarih/saati, teslim adresi.


### F35 — Gelen e-Fatura: otomatik karşılama, cari eşleşme, alış faturasına dönüştürme

**Durum:** EKSİK

**Bizde:** Gelen kutusu kodu yok; CompanyEDocumentSettings'de yalnız inboxEnabled/inboxLastSync alanları; Faz 12.10 planında edocument_inbox (Z32) ve EDocumentInboxJob yazılmamış.

**Eksik:** Plan VKN ile cari otomatik eşleşmesini (yoksa cari açma önerisi), iskonto taşınmasını ve ticari faturaya kabul/ret yanıtını yazmıyor.

**Önerilen iş (DA-6):** Gelen e-faturada gönderen VKN ile cari eşleşmesi (yoksa cari açma önerisi), iskontonun alış faturasına taşınması, ticari faturaya kabul/ret yanıtı.


### F36 — e-SMM ve e-MM desteği

**Durum:** EKSİK · **Seçenek**

**Bizde:** EDocumentKind yalnız EFATURA, EARSIV, EIRSALIYE; Müstahsil Makbuzu ZTO belge türlerinden bilerek çıkarılmış (MX1, InvoicesModal).

**Eksik:** e-SMM ve e-MM düzenleme yok.

**Önerilen iş (DA-6):** e-SMM ve e-MM belge türleri: UBL üretimi, entegratör gönderimi, cariye işleme.

**Seçenek notu:** Nakliye firmasında serbest meslek ve müstahsil makbuzu nadir; orta büyüklükte iş, entegratör sözleşmesine bağlı.


### F37 — Kontör yönetimi

**Durum:** EKSİK · **Seçenek**

**Bizde:** Backend ve frontend'de kontör/bakiye sorgusu yok (arama: kontör, credit balance).

**Eksik:** Entegratör kontör bakiyesi görünmüyor, azalma uyarısı yok.

**Önerilen iş (DA-6):** Şirket başına entegratör kontör bakiyesi sorgusu, e-belge ekranında gösterim ve eşik altı uyarısı.

**Seçenek notu:** Bakiye entegratör portalından da görülür; küçük iş, entegratör API'si destekliyorsa.


### F38 — Çok firmalı (alt firma) e-Fatura

**Durum:** KISMİ

**Bizde:** Şirket modeli (12.1a); CompanyEDocumentSettings şirket başına sağlayıcı, kullanıcı, fatura/irsaliye serisi, inboxEnabled; gönderen kaynak belgenin şirketi; EDocument.companyId kapsamı. Sağlayıcı tek bean, ayar kullanılmıyor.

**Eksik:** Gelen kutusunun alıcı VKN'ye göre şirkete ayrılması ve şirket süzgeci/tümü görünümü planda yok; EDocumentsPage firma bilgisi diyaloğu hâlâ varsayılan şirketi düzenliyor.

**Önerilen iş (DA-6):** Gelen kutusunun alıcı VKN ile şirkete ayrışması, şirket süzgeci ve 'tümü' görünümü; e-belge ekranındaki varsayılan-şirket firma bilgisi diyaloğunun şirket kartına taşınması.


### F39 — Seferlerim listesi

**Durum:** KISMİ

**Bizde:** DriverTripsPage kartı: sefer no, durum, çıkış→varış, planlanan yükleme; DriverTripPage detayında gönderen/alıcı, ayak plakası, yük ve kg. Gezinme yalnız Seferler ve Masraflar; Profil = Hesabım bağlantısı.

**Eksik:** Liste kartında plaka, ürün, tonaj, il/ilçe yok; durum süzgeci yok; alt gezinme çubuğu ve Aracım (araç kartı) / Özlük sayfaları planda yok.

**Önerilen iş (DA-10):** Seferlerim kartına plaka, ürün, tonaj, il/ilçe; durum süzgeci; alt gezinme çubuğu (Sefer, Masraf/Yakıt, Aracım, Özlük, Profil); Aracım (plaka, muayene/sigorta bitişi) ve Özlük (ehliyet, SRC, belge bitişleri) salt okunur sayfaları.


### F40 — Tek dokunuşla sefer durumu güncelleme

**Durum:** KISMİ

**Bizde:** DriverTripPage: Yüklendi, Yola çıktı, Mola, Boşaltıldı, Teslim (imzalı POD) düğmeleri; DriverAppService.recordEvent → shipmentService.changeStatus ofise anında düşer; çevrimdışı kuyruk.

**Eksik:** Olay gönderiminde açıklama yok (TripEventRequest.note var, ekran göndermiyor; yalnız POD'da not); POD ve masraf fişi dışında belge yükleme (CMR, kantar fişi) yok.

**Önerilen iş (DA-10):** Sürücü uygulamasında sefere açıklama girişi (mevcut note alanı) ve belge/fotoğraf yükleme (CMR, kantar fişi); ofiste sefer zaman çizelgesinde ve belgelerde görünmesi.


### F41 — KM ve açıklama girişi (çift yönlü not)

**Durum:** KISMİ

**Bizde:** driver_event.note API'de var ama DriverTripPage.report göndermiyor; ofiste driver_event okuyan ekran yok; teslimde not var; sefer notu sürücüye gitmiyor; km girişi yok

**Eksik:** Sürücünün sefere/olaya serbest açıklama yazması ve bunun ofiste sefer geçmişinde görünmesi planda yok

**Önerilen iş (DA-10):** Sürücü uygulamasında sefere ve durum olayına serbest açıklama girişi (API'deki note alanı ekrana bağlanır, çevrimdışı kuyruk), açıklamanın ofiste sefer geçmişinde görünmesi.


### F42 — Yakıt ve fiş girişi (taslak, operasyon onaylı)

**Durum:** KISMİ

**Bizde:** Sürücü masrafı FUEL: tutar, döviz, tarih, açıklama, fiş foto; PENDING→ofis onayı yalnız trip_cost yazar; ofis yakıtında (vehicle_expense) istasyon carisi, litre, km var

**Eksik:** Sürücüde istasyon carisi, birim fiyat, KDV, araç seçimi ve seferi olmayan yakıt yok (shipment_id NOT NULL); onaylı yakıt vehicle_expense'e, dolayısıyla araç tüketimine girmiyor

**Önerilen iş (DA-10):** Sürücü yakıt girişine istasyon carisi, litre ve birim fiyat, KDV dahil tutar, araç; shipment_id isteğe bağlı; onayda araç yakıt kaydı (vehicle_expense FUEL; km, litre) oluşması.


### F43 — Özlük ve belgeler (geçerlilik, eksik uyarısı, yükleme)

**Durum:** KISMİ · **Seçenek**

**Bizde:** Ofiste compliance_document (LICENSE, SRC, PSYCHOTECHNIC, DRIVER_ADR, HEALTH), bitiş, dosya eki, hatırlatma, atamada engel; sürücü uygulamasında belge ekranı yok

**Eksik:** Sürücüde belge listesi/görüntüleme/yükleme yok; kimlik, ikametgâh, adli sicil, iş sözleşmesi, SGK giriş türleri yok; expires_on NOT NULL (süresiz belge girilemez). DA-1 1.7 yalnız araç belgeleri

**Önerilen iş (DA-10):** Sürücüde 'Belgelerim': geçerli/eksik/bitiş, görüntüleme, fotoğrafla yükleme (ofis onaylı); özlük belge türleri (kimlik, ikametgâh, adli sicil, iş sözleşmesi, SGK giriş), süresiz belge.

**Seçenek notu:** Belge takibi ofiste var; sürücü ekranı ve özlük türleri M; özlük kısmı 12.9 personel tasarımıyla birlikte düşünülmeli.


### F44 — Araç bilgileri ve tarih hatırlatmaları

**Durum:** KISMİ · **Seçenek**

**Bizde:** Araç kartı: plaka, marka/model, yıl, yakıt, tonaj, km, sahiplik; sigorta/kasko/muayene belge no, başlangıç, bitiş, hatırlatma (V6 compliance_document); sürücüde araç ekranı yok

**Eksik:** Sürücüde 'Aracım' yok; sigorta firması, vites, renk, tescil tarihi alanı yok; vergi (MTV) belge türü yok

**Önerilen iş (DA-10):** Sürücüde salt okunur 'Aracım': kalıcı eşlemedeki çekici ve dorse bilgileri, sigorta/kasko/muayene bitişleri ve yaklaşan tarih uyarısı; belgeye sigorta firması alanı.

**Seçenek notu:** Günlük iş için zorunlu değil; 2.1 ve 2.4 bittikten sonra S–M.


### F45 — Anlık bildirim (push)

**Durum:** EKSİK

**Bizde:** Kodda push/notificationclick/VAPID/webpush/FCM yok (yalnız ek/03 belgesinde geçiyor); yeni sefer yalnız uygulama açıkken 60 sn yoklamayla bant olarak görünür


### F46 — Telefon numarasıyla giriş

**Durum:** EKSİK · **Seçenek**

**Bizde:** Giriş e-posta + şifre (+TOTP); identity'de telefon/SMS kodu yok; driver.phone kimlik doğrulamada kullanılmıyor (ek/03 5.2, 5.13)

**Eksik:** 10.3 telefon/kullanıcı adı + şifreyi kapsar; şifre gerektirmeyen SMS tek kullanımlık kodla giriş ek/03'te açık soru

**Önerilen iş (DA-10):** Sürücü için şifresiz giriş seçeneği: telefon numarasına SMS tek kullanımlık kod (DA-5 5.10 SMS sağlayıcısıyla), cihazda uzun oturum.

**Seçenek notu:** Telefonla giriş 10.3'te; SMS kodlu şifresiz giriş SMS sağlayıcısı ve mesaj maliyeti ister, ürün sahibi kararı (ek/03: telefonla giriş seçilirse L).


### F47 — Sahadan dijital evrak yükleme

**Durum:** KISMİ

**Bizde:** Sürücü teslimde tek fotoğraf + imza, masrafta tek fiş yükler (SHIPMENT sahibine stored_file); ofiste sefere sınırsız dosya (ShipmentFilePolicy); capture="environment" galeriyi kapatıyor

**Eksik:** Sürücünün sefere türlü, çoklu belge (kantar fişi, irsaliye, tutanak) eklemesi ve galeriden seçmesi yok

**Önerilen iş (DA-10):** Sürücüde sefere belge ekleme: tür (kantar fişi, irsaliye, teslim tutanağı, diğer), çoklu fotoğraf çek veya galeriden seç, çevrimdışı kuyruk; ofiste sefer dosyalarında türüyle görünür.


### F48 — Platform ve lisans

**Durum:** KISMİ · **Seçenek**

**Bizde:** Sürücü uygulaması PWA (Android ve iOS, Türkçe); manifest yalnız SVG ikon, gerçek cihazda denenmedi; mağazada yok; sürücü hesapları plan kullanıcı sınırına sayılıyor (ek/03 4.1–4.6)

**Eksik:** Google Play / App Store'da yayın yok

**Önerilen iş (DA-10):** Google Play yayını için PWA'nın TWA paketi (Digital Asset Links, imza, mağaza kaydı); App Store için ayrı karar.

**Seçenek notu:** PWA mağazasız kurulabiliyor; mağaza yayını güven ve kolay kurulum sağlar, geliştirici hesabı ve bakım yükü getirir (S–M).


### F49 — Sevkiyat kaydı: alış + satış + komisyon tek ekranda (3 iş modeli)

**Durum:** KISMİ · **Seçenek**

**Bizde:** Sefer satış fiyatı + taşeron (SUBCONTRACTOR) sefer gideri: KDV, tevkifat, kesinti, belge no, cariye yazım (V39); piyasa aracı = ownership SUBCONTRACTED; sefer komisyonu kodu yok

**Eksik:** Komisyon modeli (taşerondan komisyon, ödeme tipi, veresiye) yok; alış ve satış tek hızlı ekranda değil; formda araç/sürücü ekleme yok

**Önerilen iş (DA-1):** Piyasa aracı seferi hızlı kaydı: tek ekranda müşteri satışı + taşeron alışı (KDV, fatura/irsaliye no), formda araç/sürücü ekleme; komisyon modeli (tutar, ödeme tipi, ödenmezse cariye borç).

**Seçenek notu:** Aracılık/komisyon modeli öz filolu firmada ikincil olabilir; müşterinin piyasa aracı kullanımına göre karar (M).


### F50 — Otomatik alış/satış faturası, KDV, kâr farkı ve tek tıkla e-Fatura

**Durum:** KISMİ

**Bizde:** Navlun faturası seferden KDV'li üretilir; taşeron gideri KDV/tevkifat/belge no ile cariye yazılır (V39); sefer kârı (tahmini dahil) var; yasal e-Fatura üretimde kapalı

**Eksik:** Taşeron gideri purchase_invoice'a bağlanmıyor, gelen e-faturayla eşleşmiyor (6.4 yalnız dönüştürme); komisyon faturası yok

**Önerilen iş (DA-6):** Taşeron sefer giderinden alış faturası kaydının otomatik oluşması ve gelen e-faturayla eşleşmesi; komisyon modelinde komisyon faturasının seferden kesilmesi.


### F51 — Şoför komisyon, hakediş ve alacak-verecek takibi

**Durum:** KISMİ · **Seçenek**

**Bizde:** Taşeron sefer gideri cariye anında yazılıyor (SubcontractCostService, V39 kesinti). ZTO SubcontractCostsPage: nakliyeci bazında sefer sayısı, net ve ödenecek toplam. Sürücü carisi var. Komisyon kodda yok.

**Eksik:** Piyasa aracı için komisyon oranı/tutarı ve ödeme tipi (veresiye/nakit/komisyon) yok. Dönem hakediş kapanışı ve hak edilen–ödenen–kalan raporu yok.

**Önerilen iş (DA-9):** Piyasa aracı/taşeron seferinde komisyon (oran ya da tutar) ve ödeme tipi (veresiye/nakit/komisyon); dönem hakediş kapanışı ve hak edilen–ödenen–kalan raporu, cariye LedgerService ile.

**Seçenek notu:** Komisyonla piyasa aracı çalıştırma (aracılık) modeline bağlı. Öz sürücü primi DA-9 9.3'te. Orta büyüklükte iş.


### F52 — Sevkiyat listesi (iş emri ve sevkiyat atama)

**Durum:** KISMİ

**Bizde:** GET /shipments yalnız durum ve metin süzgeci alıyor; ShipmentsPage kolonları no, müşteri, çıkış-varış, tarih, durum, tutar. Gelir/gider/fark ayrı ProfitPage'de. Atama BoardPage'de.

**Eksik:** Tarih aralığı, müşteri, yükleme yeri, güzergâh, tip, açan kullanıcı, yük, fatura no süzgeçleri yok. Listede tonaj, gelir/gider/fark, fatura no kolonları ve alt toplam yok.

**Önerilen iş (DA-1):** Sefer listesine süzgeçler: tarih aralığı, müşteri, yükleme yeri, güzergâh, tip, açan kullanıcı, yük, fatura no. Kolonlar: tonaj, gelir, gider, fark, fatura no. Alt toplam satırı.


### F53 — Fabrika/tesis ve rota bazlı ciro, tonaj, kâr-zarar raporu

**Durum:** KISMİ

**Bizde:** ReportService.profitability müşteri, güzergâh (çıkış-varış metni), araç, sahiplik kırılımı veriyor; /reports/export ile Excel/PDF var. ProfitRow'da tonaj yok.

**Eksik:** Kârlılıkta tonaj kolonu ve yükleme/teslim noktası (fabrika/tesis) kırılımı yok. DA-1 1.6 yalnız tahmini gösterim ve dorseyi kapsıyor.

**Önerilen iş (DA-1):** Kârlılık raporuna tonaj (yük ağırlığı toplamı) kolonu ve yükleme/teslim noktası (fabrika/tesis) kırılımı; mevcut Excel/PDF çıktısına eklenmesi.


### F54 — Cari tipleri ve tip bazlı bakiye/rapor

**Durum:** KISMİ

**Bizde:** V27 account_group: Müşteri, Acente, Tedarikçi türleri, Nakliye Firması, Personel (Sürücü/Ofis), Banka; rapor türü bazlı cari raporu (FinanceReportService). Cari listesinde grup süzgeci var.

**Eksik:** 'Fabrika ve Tesis' (yükleme/teslim noktası) türü ve kartı yok. Seferde çıkış/varış serbest metin.

**Önerilen iş (DA-1):** Yükleme/teslim noktası (fabrika/tesis) kartı: ad, adres, il/ilçe, bağlı cari, irtibat. Seferde çıkış/varış bu karttan seçilir, listede ve raporda süzgeç olarak kullanılır.


### F55 — Detaylı cari kartı ve kullanıcı bağlantısı

**Durum:** KISMİ · **Seçenek**

**Bizde:** Cari kartında kod, ad, grup, vergi dairesi, VKN/TCKN (şifreli), telefon, e-posta, adres, il/ilçe, tek yetkili kişi (V27); IBAN tablosu var. Kullanıcı bağlantısı yalnız sürücüde (driver.user_id, V13).

**Eksik:** Bölge alanı yok. ZTO kartında birden çok yetkili kişi yok (CRM contact yalnız MUI müşteri ekranında). Sürücü dışı carinin kullanıcı hesabına bağlanması yok.

**Önerilen iş (DA-9):** Cari kartına bölge alanı ve ZTO kartında birden çok yetkili kişi (CRM contact tablosundan). Personel carisi ile kullanıcı hesabı bağlantısı.

**Seçenek notu:** Yetki bizde rol/kullanıcı üzerinden. Cari üzerinden erişim yalnız portal ya da personel modeli istenirse gerekir. Küçük iş.


### F56 — Cariye bağlı dijital evrak arşivi

**Durum:** KISMİ

**Bizde:** stored_file ACCOUNT/DRIVER/VEHICLE sahipli; FilesSection yükle/indir/sil MUI müşteri, sürücü, araç ekranlarında. ZTO cari kartında (accounts/) dosya bölümü yok. stored_file'da belge türü/açıklama yok.

**Eksik:** ZTO cari kartında (tedarikçi, nakliye firması, personel dahil) evrak bölümü yok. Dosyaya belge türü/adı ve açıklama verilemiyor; önizleme yok.

**Önerilen iş (DA-11):** ZTO cari kartına evrak sekmesi (tüm cari türleri): belge adı/türü, açıklama, pdf/png/jpg yükleme, görüntüleme, indirme, silme. stored_file'a ad ve açıklama alanı.


### F57 — Otomatik cari hareket, ekstre ve mutabakat

**Durum:** KISMİ

**Bizde:** Fatura, ödeme, tahsilat, taşeron ve masraf LedgerService ile cariye kendiliğinden işleniyor; bakiye anlık. ZTO AccountStatementPage tarih aralıklı ekstre. Cari mutabakat kodu yok (yalnız banka ekstresi eşleştirme).

**Eksik:** Sefer giderleri fatura/kapanış beklemeden cariye düşmüyor (1.10'da). Cari mutabakat formu yok (tarihli bakiye, PDF/e-posta, karşı taraf yanıtı).

**Önerilen iş (DA-11):** Cari mutabakat formu: seçilen tarihteki şirket bazlı bakiye, PDF ve e-posta ile gönderim, mutabık/değil yanıtının kaydı.


### F58 — Araç kartı (öz mal / piyasa)

**Durum:** KISMİ

**Bizde:** vehicle: plaka, tür (TRAILER dahil), marka, model, model yılı, ton/m3/palet, sahiplik (OWNED/LEASED/SUBCONTRACTED), durum, km, created/updated_by, yumuşak silme (V6). Taşeron yalnız etapta (carrier_account_id).

**Eksik:** Piyasa (SUBCONTRACTED) aracı araç kartında nakliye firması carisine ve şoförüne bağlanamıyor. Araç kartında açıklama alanı yok.

**Önerilen iş (DA-2):** Araç kartına açıklama alanı. Piyasa aracında nakliye firması carisi ve şoför (ad, telefon) bağlantısı; atamada bu bilgiyle gelmesi.


### F59 — Araç dijital evrak arşivi ve vade uyarısı

**Durum:** KISMİ

**Bizde:** compliance_document (muayene, trafik, kasko, K, U-ETT, egzoz, ADR), bitiş zorunlu; Geçerli/Süresi doldu çipi; filo panosunda Yaklaşıyor/Gecikti listesi; Uygunluk ekranında MISSING; e-posta hatırlatma; araç kartında genel dosya.

**Eksik:** Belge satırına dosya ekleme ekranı yok (politika var). Süresiz belge (ruhsat) girilemiyor. Kalan gün sayısı ve araç kartında eksik zorunlu belge işareti yok. Tır karnesi türü yok.

**Önerilen iş (DA-7):** Belge satırına dosya ekleme/görüntüleme (COMPLIANCE_DOCUMENT); bitiş tarihi isteğe bağlı; 'x gün kaldı' gösterimi; araç kartında eksik zorunlu belge işareti; tır karnesi türü.


### F60 — Sigorta, kasko, muayene, egzoz, MTV takvimi ve otomatik gider fişi

**Durum:** KISMİ

**Bizde:** V40 expense: araç bağlamlı masraf, ödeme yöntemi cari/kasa/banka, cari ve fon hareketi kendiliğinden (12.7); INSURANCE kalemi var. vehicle_expense türleri bakım/onarım/lastik/yakıt.

**Eksik:** Gider fişinde poliçe no, başlangıç/bitiş, sigorta şirketi yok. Gider ilgili belgenin bitişini güncellemiyor. MTV takvimi ve aylık maliyete dağıtım yok.

**Önerilen iş (DA-7):** Araç gider fişine poliçe no, başlangıç/bitiş, sigorta şirketi; kayıtla ilgili belgenin (trafik, kasko, muayene, egzoz) bitişinin güncellenmesi; MTV türü; aylık maliyete dağıtım seçeneği.


### F61 — Sanayi bakım, yakıt ve sarfiyat gider takibi

**Durum:** KISMİ

**Bizde:** vehicle_expense (V6): MAINTENANCE/REPAIR/TIRE/FUEL, tarih, km, sonraki bakım tarih/km; araç bağlamlı satırlı masraf expense_line (V40); /fleet/reports/vehicle-costs tarih aralıklı

**Eksik:** Araç giderinde garanti bitiş tarihi ve parça/sarfiyat satırı (stok kodu, miktar, birim fiyat) yok; satır düzeyinde 'araç bazında gider-sarfiyat listesi' raporu yok. Yedek parça deposu/stoku yok.

**Önerilen iş (DA-7):** Araç bakım/onarım kaydına garanti bitiş tarihi ve parça/sarfiyat satırları (kod, ad, miktar, birim fiyat, toplam); tarih aralıklı 'Araç Bazında Gider-Sarfiyat Listesi' raporu ve Excel çıktısı.


### F62 — Araç bazlı gelir-gider ve kârlılık raporu

**Durum:** KISMİ

**Bizde:** ReportService ProfitGroup.VEHICLE (gelir, gider, şube süzgeci); FleetInsightService.vehicleCosts: bakım, onarım, lastik, yakıt, genel masraf, litre, L/100 km, TL/km

**Eksik:** Gelir ile gider kalemleri tek raporda değil; maaş, kasko, sigorta, MTV, HGS, muayene, egzoz kolonları, yakıt alım sayısı, min/max km, yakıt oranı, araç türü kırılımı ve yıllık giderlerin aylara dağıtımı yok.

**Önerilen iş (DA-7):** Birleşik araç kârlılık raporu: dönem, şube, araç türü süzgeci; sefer ve yakıt alım sayısı, min/max/yapılan km, gelir, gider kolonları (bakım, maaş, kasko, sigorta, MTV, HGS, muayene, lastik, diğer), L/100 km, yakıt oranı, net kâr; yıllık giderlerin aylara dağıtımı.


### F63 — Detaylı özlük kartı ve yaka kartı

**Durum:** KISMİ · **Seçenek**

**Bizde:** driver tablosu (V6): kod, ad, telefon, ehliyet sınıfı, durum, personel carisi; sürücüye dosya eklenebilir (FleetFilePolicies). Sürücü dışı personel kartı ve fotoğraf/yaka kartı yok

**Eksik:** Özlük alanları (sicil, görev, bölüm, çıkış tarihi/nedeni, ücret tipi, kan grubu, askerlik, öğrenim, acil durum kişisi), fotoğraf, yaka kartı PDF ve ofis personeli kartı yok; Faz 12.9 personel kartı DA-9 tablosunda satır değil.

**Önerilen iş (DA-9):** Personel özlük kartı (sürücü ve ofis): sicil, görev, bölüm, işe giriş/çıkış ve nedeni, ücret tipi, kan grubu, öğrenim, askerlik, acil durum kişisi, fotoğraf; sürücünün aracı kartta; tek tıkla yaka kartı PDF.

**Seçenek notu:** Sürücü kartındaki temel alanlar DA-2 2.4 ile gelir; ofis personeli özlüğü ve yaka kartı İK kapsamı, orta büyüklükte iş.


### F64 — Personel belge takibi ve vade uyarıları

**Durum:** KISMİ

**Bizde:** compliance_document: sürücüde LICENSE, SRC, PSYCHOTECHNIC, DRIVER_ADR, HEALTH; no, düzenleme/bitiş tarihi, dosya eki; fleet_settings.reminder_days tek değer; zorunlular kodda sabit

**Eksik:** Tanımlanabilir belge tipi yok (kimlik, adli sicil, sözleşme, SGK, takograf kartı, pasaport, vize, ibraname vb.); süresiz belge yok (bitiş zorunlu); tip başına uyarı süresi ve 'N eksik' rozeti yok.

**Önerilen iş (DA-2):** Personel belge tipi tanımı (süreli/süresiz, tip başına uyarı günü, zorunlu, yalnız sürücü, özel nitelikli); takograf kartı, adli sicil, sözleşme, SGK vb. tipler; listede eksik belge rozeti.


### F65 — Aylık puantaj

**Durum:** EKSİK · **Seçenek**

**Bizde:** Kodda ve migration'larda puantaj/devamsızlık tablosu yok; Faz 12.9 planında devamsızlık geçiyor, DA-9'da yalnız 9.7 yasal bordro

**Eksik:** Günlük kodlu aylık puantaj, boş günleri doldurma, çalışma yeri kodu, hak ediş/mesai hesabı ve ayarları, Excel dökümü yok.

**Önerilen iş (DA-9):** Aylık puantaj: günlük kodlar (X, HT, RT, Yİ, R, Üİ vb., yarım gün), boş günleri doldur, çalışma yeri kodu, hak ediş günü ve mesai saati hesabı (gün/saat böleni, çarpan ayarı), Excel dökümü.

**Seçenek notu:** Bordro bu sistemde mi kararına bağlı (DA-9 karar notu); orta büyüklükte İK işi.


### F66 — Maaş tahakkuku ve toplu ödeme (yasal bordro değil)

**Durum:** EKSİK

**Bizde:** Maaş kaydı yok; cariye elle Borç/Alacak belgesi (account_document) ve tek tek ödeme mümkün; DA-9 9.4 sabit maaş kaydı, 9.7 yasal bordro

**Eksik:** Dönemsel tahakkuk ekranı (maaş, prim, mesai, ek, kesinti, avans mahsubu, bakiye) ve seçilen personele tek işlemde kasa/banka toplu ödeme yok.

**Önerilen iş (DA-9):** Aylık maaş tahakkuku: personel başına maaş, prim, mesai, ek, kesinti, avans, bakiye (özlük ve puantajdan öneri); LedgerService ile carisine alacak; seçilenlere tek işlemde kasa/banka toplu ödeme; vergi/SGK yok.


### F67 — Avans, ödeme ve sürekli kesintiler

**Durum:** KISMİ

**Bizde:** DriverAdvanceService.giveAdvance + POST /fleet/drivers/{id}/advances: kasa/banka, tutar, açıklama, cariye ödeme. Sürekli kesinti (icra, nafaka, BES) tablosu yok

**Eksik:** Sürekli kesinti tanımı ve aylık tahakkuktan otomatik düşüm yok; avans yalnız sürücüye, ofis personeline yok.

**Önerilen iş (DA-9):** Sürekli kesinti kaydı (icra, nafaka, BES): tür, aylık tutar, toplam borç (boşsa süresiz), başlangıç, dosya no; her ay tahakkuktan otomatik düşer, toplam borca ulaşınca kapanır.


### F68 — İzin yönetimi ve yıllık izin bakiyesi

**Durum:** KISMİ · **Seçenek**

**Bizde:** resource_block (V6): sürücü için tarih aralıklı müsait değil kaydı ve neden; DriverStatus.ON_LEAVE. İzin türü, gün hesabı, yıllık hak ve bakiye yok

**Eksik:** İzin türü, onay, gün hesabı (pazar/resmi tatil, yarım gün), kıdeme göre yıllık hak, bakiye tablosu ve puantaja işleme yok; Faz 12.9 izin DA-9 tablosunda satır değil.

**Önerilen iş (DA-9):** İzin yönetimi: tür, tarih aralığı, gün hesabı (pazar ve resmi tatil düşülür, yarım gün), onay; kıdeme göre yıllık hak (14/20/26), bakiye tablosu; onaylı izin puantaja işlenir ve sürücüyü atamada bloke eder.

**Seçenek notu:** Yıllık izin takibi yasal yükümlülük ama bordro programında da tutulabilir; bordro kararına bağlı, orta iş.


### F69 — Zimmet takibi

**Durum:** EKSİK

**Bizde:** Kodda zimmet tablosu yok; 03 madde 3 'hiç yok'; DA-8 8.1–8.8 demirbaş kartı, araca/sürücüye zimmet, iade, liste; Faz 12.9 personel zimmeti (Z28) ile tek model


### F70 — Ürün ve hizmet kartı (barkodlu)

**Durum:** KISMİ · **Seçenek**

**Bizde:** expense_item (V3/V40): kod, ad, varsayılan birim, aktif; stock_item (V8): müşteri bazlı depo SKU. KDV/tevkifat kodlu satış ürün/hizmet kartı ve barkod yok

**Eksik:** Ürün/hizmet kartı (tip, birim, KDV oranı, tevkifat kodu, alış/satış fiyatı) ve faturada otomatik KDV/tevkifat yok; nakliye hizmeti kart olarak tanımlanamıyor. Barkod, görsel, garanti yok.

**Önerilen iş (DA-6):** Ürün/hizmet kartı: kod, ad, tip, birim, KDV oranı, tevkifat kodu, alış/satış fiyatı, aktiflik; fatura satırında seçilince KDV ve tevkifat otomatik gelir; nakliye hizmeti hizmet kartı olarak.

**Seçenek notu:** Nakliye faturası seferden üretiliyor; hizmet kartı e-belge satır kodu için yararlı, küçük-orta iş. Barkod/görsel/stok kısmı nakliyeci için gereksiz.


### F71 — Giren-çıkan-kalan stok ve çoklu depo

**Durum:** KISMİ · **Seçenek**

**Bizde:** V8 warehouse/stock_item/stock_balance/stock_movement/stock_count; StockPage, MovementsPage, CountsPage. Mal müşterinin (3PL), stock_item account_id'ye bağlı; min stok, barkod yok.

**Eksik:** Firma stoğu (yedek parça, lastik, yağ) yok; alış faturasından stok girişi, min stok/kritik seviye uyarısı, barkodla arama, depo doluluk % yok.

**Önerilen iş (DA-7):** Firma stoğu (yedek parça, lastik, yağ): stok kartı, alış faturası ve araç gideriyle giriş-çıkış, depo bazında kalan, min stok uyarısı, barkodla arama.

**Seçenek notu:** Nakliyecinin günlük işi için zorunlu değil; mevcut 3PL deposu müşteri malı içindir. Orta-büyük iş (2-3 hafta).


### F72 — Stok bakiye ve ürün bazlı lojistik raporları

**Durum:** KISMİ · **Seçenek**

**Bizde:** GET /warehouse/balances depo ve cari süzgeçli bakiye listesi; hareket listesi var. Dönem giren/çıkan/kalan raporu, Excel/PDF yok; shipment_cargo.description serbest metin.

**Eksik:** Dönemsel giren/çıkan/kalan raporu, ürün grubu/tipi, toplamlar yok; yük kalemi ürün kartına bağlı olmadığından ürün bazlı taşıma (ton, m3) raporu yok.

**Önerilen iş (DA-1):** Depo stok raporu (dönem giren/çıkan/kalan; depo, cari, ürün süzgeci; toplamlar); yük kalemini ürün kartına bağlayıp ürün bazlı taşıma raporu (ton, m3, sefer sayısı).

**Seçenek notu:** Depo raporu küçük iş; ürün bazlı taşıma raporu yük kalemine ürün kartı eklemeyi gerektirir (orta).


### F73 — Çoklu kasa/banka ve çoklu para birimi

**Durum:** VAR

**Bizde:** fund_account (para birimi, şirket), V31 fund_opening açılış bakiyesi; ZTO CashesPage/BanksPage, kasa/banka formu; TreasuryModal ve /reports/treasury para birimi kırılımı.


### F74 — İşletme masraf-gelir girişi

**Durum:** KISMİ

**Bizde:** V40 expense (GENERAL/VEHICLE/SHIPMENT/DRIVER, CASH/BANK); fon hareketi INCOME/EXPENSE; avans fundAccountId. Sefer gideri trip_cost (PER_DIEM dahil) yalnız cariye yazılır.

**Eksik:** Sefer ekranında yakıt/harcırah/geçiş girerken ödeme kasası seçilip aynı işlemde kasadan çıkış yapılamıyor; ödeme ayrıca girilmeli.

**Önerilen iş (DA-1):** Sefer gideri (yakıt, harcırah, geçiş) girişinde isteğe bağlı ödeme kasası/bankası: cari kaydıyla birlikte FundLedgerService ile kasadan çıkış; gider ters çevrilince ödeme de ters kayıtla döner.


### F75 — Kasa giriş-çıkış ve kasa bazlı alt toplam raporları

**Durum:** KISMİ

**Bizde:** ZTO FundTransactionsPage: tarih aralığı, kasa, işlem türü, yön süzgeci, cari kolonu, CSV; SelectedFundSummary yalnız tek kasa seçilince; FundActivityReportPage tek kasa.

**Eksik:** Çok kasalı listede kasa başlığı altında gruplama ve kasa bazında alt toplam yok; PDF çıktısı yok.

**Önerilen iş (DA-11):** Kasa/banka hareket raporunda kasa bazında gruplama ve alt toplam (giriş, çıkış, net), seçili kasaların genel toplamı; PDF ve Excel çıktısı.


### F76 — Çek ve senet takibi

**Durum:** VAR

**Bizde:** Faz 12.3, V37-V38; ZTO ChecksPage, BillsPage, CheckBooksPage, CheckDetailedReportPage, durum modalları; /instruments/{id}/transition.


### F77 — Sefer emri raporları (11)

**Durum:** KISMİ

**Bizde:** Sefer listesi yalnız durum+arama; kârlılık SHIPMENT/CUSTOMER/ROUTE/VEHICLE/OWNERSHIP (Excel/PDF); sürücü raporu; taşeron maliyet sayfası. Gönderici/alıcı serbest metin.

**Eksik:** Tarih aralıklı sefer emri listesi, rota-yük listesi, gönderici/alıcı bazlı tonaj ve tonaj+fiyat, sürücü kırılımlı kârlılık yok.

**Önerilen iş (DA-7):** Sefer raporları: tarih aralıklı sefer listesi, rota-yük listesi, gönderici/alıcı bazlı tonaj ve tonaj+fiyat (gönderici/alıcı cari kartına bağlanarak), sürücü kırılımlı kârlılık; Excel/PDF.


### F78 — Sevkiyat ve komisyon raporları (4)

**Durum:** KISMİ · **Seçenek**

**Bizde:** shipment_leg.carrier_account_id; ZTO SubcontractCostsPage ve SubcontractCarrierDetailPage (taşıyıcı bazlı). Piyasa aracı plaka/şoförü, yükleme noktası kartı, komisyon kodda yok.

**Eksik:** Piyasa aracının plaka ve şoförü tutulmuyor; fabrika/tesis (yükleme noktası) cari kartına bağlı değil; sevkiyat listesi, fabrika/sürücü/araç bazlı sevkiyat ve komisyon raporu yok.

**Önerilen iş (DA-1):** Taşeron etabında piyasa aracı plakası ve şoför adı; yükleme noktasının cari kartına bağlanması; fabrika/tesis, sürücü, araç bazlı sevkiyat raporu ve komisyon (satış-alış) kolonu.

**Seçenek notu:** Müşterinin piyasa aracı/aracılık yapıp yapmadığı belgelerde yok; yapıyorsa orta iş (1-2 hafta).


### F79 — Cari hesap raporları (5)

**Durum:** KISMİ

**Bizde:** /accounts/{id}/statement (açılış/devir bakiyeli, çok dövizli), /reports/ledger-summary, ledger-accounts, aging; CustomerAccountReportPage; V29 sezon devri.

**Eksik:** Tedarikçi cari ekstresinde araç kırılımı (Cari Ekstresi: Araç Giderleri) yok; ekstre araç bilgisi taşımıyor.

**Önerilen iş (DA-7):** Tedarikçi cari ekstresinde araç süzgeci ve plaka kolonu (araç giderleri ekstresi): araç gideri ve sefer gideri satırları plakayla listelenir.


### F80 — Araç ve filo raporları (6)

**Durum:** KISMİ

**Bizde:** Araç listesinde sahiplik kolonu (süzgeç yok); belge türleri+/fleet/reminders; /fleet/reports/vehicle-costs (bakım, onarım, lastik, yakıt, L/100km, TL/km); kârlılık VEHICLE.

**Eksik:** MTV (vergi) takibi yok; tüm araçlar için belge takip çizelgesi yok; akaryakıt alım raporu (istasyon/dönem) yok; öz mal/piyasa sahiplik süzgeci yok.

**Önerilen iş (DA-7):** Araç belge takip çizelgesi (araç x muayene/sigorta/kasko/egzoz/MTV, kalan gün) ve MTV taksit kaydı; akaryakıt alım raporu (araç, istasyon, dönem); araç listesinde sahiplik süzgeci.


### F81 — Ürün-stok ve kasa raporları (4 + 2)

**Durum:** KISMİ · **Seçenek**

**Bizde:** Depo: StockItem (sku), /warehouse/items, /balances (depo süzgeçli), StockPage. Kasa: ZTO FundTransactionsPage, CashesPage bakiye kartları, FundActivityReport/Extract.

**Eksik:** Barkod/evrensel kod alanı ve listesi yok; depo stok ekranlarında Excel/PDF yok (13.2 kapsar).

**Önerilen iş (DA-13):** Depo stok kartına barkod/evrensel kod alanı ve barkod listesi raporu (depo modülü kullanılırsa).

**Seçenek notu:** Depo/3PL modülü 75 araçlı nakliyecinin günlük işi değil; barkod küçük iş, el terminali ayrıca büyük.


### F82 — Ortak rapor özellikleri: filtre, sıralama, Excel/PDF/yazdır

**Durum:** KISMİ

**Bizde:** ZtoDataTable: kopyala/Excel/PDF/yazdır, çok sütunlu sıralama. MUI raporlarda dışa aktarım yalnız 4 rapor (ReportDtos.ExportReport). Rapor PDF/yazdırmada logo yok.

**Eksik:** Rapor çıktılarında firma logosu yok; MUI raporlarında araç/sürücü/güzergâh/durum/cari süzgeç seti ve alt toplam standart değil.

**Önerilen iş (DA-13):** Rapor PDF ve yazdırma çıktılarına şirket logolu başlık (CompanyPdfHeader); MUI raporlarına ortak süzgeç seti (araç, sürücü, güzergâh, durum, cari) ve alt toplam.


### F83 — Özet pano ve grafikler

**Durum:** KISMİ

**Bizde:** DashboardWidgets: operasyon/finans/filo/gümrük KPI kartları (yolda, fatura bekleyen, zamanında %, net pozisyon). Grafik yalnız ZTO finans sayfalarında (ZtoChart).

**Eksik:** Ana panoda grafik yok: aylık kâr-zarar, 6 aylık ciro, gelir dağılımı, doluluk %, net kâr %, hazır rapor kısayolları.

**Önerilen iş (DA-7):** Ana panoya grafikler: aylık kâr-zarar ve 6 aylık ciro çubuk grafiği, gelir dağılımı, net kâr %, doluluk % (DA-2 kapasite verisiyle), hazır rapor kısayolları.


### F84 — Kullanıcı yönetimi (sınırsız kullanıcı)

**Durum:** KISMİ

**Bizde:** app_user: e-posta, ad soyad, durum, 2FA, davetle şifre; UsersPage; plan max_users sınırı; driver.user_id eşlemesi.

**Eksik:** Kullanıcı kodu, GSM alanı yok; kullanıcının bir cariye bağlanması yok; push kimliği DA-10 10.8 kapsamında.

**Önerilen iş (DA-3):** Kullanıcı kartına kullanıcı kodu ve GSM alanı; kullanıcının bir cariye bağlanabilmesi (portal kullanıcısı için).


### F85 — Ayrı web ve mobil rol, role özel giriş sayfası

**Durum:** KISMİ · **Seçenek**

**Bizde:** role.landing_path (V2) RolesPage'den düzenlenir: role özel web giriş sayfası var. Sürücü uygulaması DRIVER rolü/DRIVER_APP izniyle ayrılır.

**Eksik:** Kullanıcıya ayrı mobil rol ve rol başına mobil giriş sayfası yok.

**Önerilen iş (DA-10):** Rol başına mobil giriş sayfası (mobilde açılış yolu) ve kullanıcıya web rolünden ayrı mobil rol atanabilmesi.

**Seçenek notu:** Tek sürücü rolü ve role özel web açılışı günlük iş için yeterli; ayrı mobil rol modeli orta büyüklükte iş.


### F86 — Rol bazlı yetki (modül, ekran, işlem)

**Durum:** VAR

**Bizde:** Permission enum (modül+işlem, ~30 izin), role_permission, düzenlenebilir roller (RolesPage), tohum roller: Patron, Finans, Muhasebe, Operasyon, Filo, Depo, Gümrük, Sürücü; şube kapsamı.


### F87 — Rol bazlı muhasebe modu (mali veriyi gizleme)

**Durum:** KISMİ

**Bizde:** Finans modülü FINANCE_VIEW, fatura SHIPMENT_INVOICE ile kapalı; ancak ShipmentController VIEW yetkisiyle sefer fiyatı/maliyeti dönüyor, alan maskeleme yok.

**Eksik:** Sefer, teklif ve araç ekranlarında fiyat, maliyet, kâr alanları yetkisiz operasyon kullanıcısından gizlenmiyor.

**Önerilen iş (DA-1):** Mali alan görme izni (örn. SHIPMENT_PRICE_VIEW): yoksa sefer, teklif, araç ve rapor yanıtlarında fiyat, maliyet, kâr alanları sunucuda gizlenir.


### F88 — Fabrika/tesis (müşteri) kullanıcıları ve araç talebi

**Durum:** EKSİK · **Seçenek**

**Bizde:** Müşteri girişli portal yok; yalnız herkese açık takip bağlantısı (TrackingPage, V18). ZTO Fabrika talebi makineler arası olarak DA-12'de.

**Eksik:** Müşteri kullanıcısı, yetkili olduğu fabrika/cari ataması, kendi araç talebini açma ve durumunu görme ekranı yok.

**Önerilen iş (DA-14):** Müşteri portal kullanıcısı: yetkili olduğu cariler (çoklu), yalnız kendi carisi için araç talebi açma ve talep/sefer durumunu izleme; talep DA-12 talep kutusuna düşer.

**Seçenek notu:** Plan 'talep olursa' diyor; orta-büyük iş (yeni rol, veri kapsamı, ekranlar).


### F89 — Firmaya özel uyarlama (dinamik kolon, özel alan, tanımlar)

**Durum:** KISMİ · **Seçenek**

**Bizde:** Role özel açılış sayfası var (role.landing_path). Belge tipleri ve taşıma modları sabit enum (FleetTypes.DocumentType, ShipmentTypes.TransportMode); özel alan tablosu yok.

**Eksik:** Dinamik sefer kolonları, firmaya özel alanlar, özel belge tipi ve taşıma modeli tanımı, statü renk lejantı yok.

**Önerilen iş (DA-14):** Firma ayarından özel alan tanımı (sefer/araç/sürücü), sefer listesinde seçilebilir kolonlar, tanımlanabilir belge tipleri ve statü renkleri.

**Seçenek notu:** Çok kiracılı SaaS için değerli, tek müşteri için zorunlu değil; büyük iş (veri modeli + tüm ekranlar).


### F90 — Çoklu cihaz, eşzamanlı kullanım

**Durum:** VAR

**Bizde:** Web arayüzü + sürücü PWA'sı; JWT ve refresh_token aileleri ile aynı kullanıcı birden çok cihazda oturum açabilir; yetki her istekte rol ve şube kapsamına göre.


### F91 — Kullanıcı bazlı işlem izleme (denetim kaydı)

**Durum:** KISMİ

**Bizde:** common/audit/AuditableEntity: createdBy/At, updatedBy/At, deleted bayrağı; AuditService + AuditLogPage olay bazlı; ZtoAuditCell yalnız ZTO finans ekranlarında. MUI filo sayfalarında gösterim yok.

**Eksik:** Silme tarihi ve silen kişi için ayrı alan yok; MUI kart ve detay ekranlarında (araç, sürücü, sefer, müşteri) kaydı oluşturan ve son güncelleyen bilgisi gösterilmiyor.

**Önerilen iş (DA-1):** MUI detay ekranlarında (araç, sürücü, sefer, müşteri, fatura) oluşturan/oluşturma tarihi ve son güncelleyen/tarih bilgisinin gösterimi; silinen kayıtta silen ve silme tarihi.


### F92 — Excel'den veri aktarımı

**Durum:** KISMİ

**Bizde:** CsvRows tabanlı önizlemeli içe aktarım: OpeningBalanceImportService (cari açar), OpeningInvoiceImportService, OpeningStockImportService, ExpenseImportService (HGS/yakıt), BankStatementService. .xlsx okuma yok.

**Eksik:** İçe aktarımlar yalnız CSV kabul ediyor (.xlsx doğrudan yüklenemiyor); CRM müşteri kartı (adres, vergi no, irtibat) ve tarife için toplu içe aktarım ucu yok.

**Önerilen iş (DA-3):** İçe aktarımlarda .xlsx dosyasının doğrudan kabulü ve indirilebilir şablon; CRM müşteri kartı (adres, vergi no, irtibat) ve tarife satırları için önizlemeli toplu içe aktarım.


### F93 — Müşteriye özel rapor, ekran ve modül geliştirme

**Durum:** EKSİK · **Seçenek**

**Bizde:** Ürün içinde rapor tasarlayıcı, kayıtlı özel rapor, özel alan ya da form özelleştirme yok (ReportDefinition/CustomField/SavedView araması boş). Raporlar sabit kodlu.

**Eksik:** Kullanıcının kendi raporunu tanımlayabileceği yapı ve firmaya özel ekran/alan desteği yok; bu bir hizmet kalemi olarak da tanımlı değil.

**Önerilen iş (DA-14):** Özel rapor hizmeti ya da ürün içi rapor tasarlayıcı kararı: alan seçimi, süzgeç, gruplama, Excel çıktısı, kayıtlı rapor; firma bazlı özel alan desteği.

**Seçenek notu:** Rakipte paket hizmeti. Ürün içi rapor tasarlayıcı büyük iş (haftalar); hizmet olarak özel rapor yazmak iş modeli kararı.


### F94 — Paket yapısı ve limitler

**Durum:** KISMİ · **Seçenek**

**Bizde:** admin V4 plan: monthly_price, max_users, max_vehicles, max_shipments_month, deneme süresi; V8 şirket/şube sınırı; PlanLimitService; BillingService yalnız aylık (plusMonths(1)); tek tohum plan DENEME.

**Eksik:** Yıllık peşin faturalama dönemi yok; pakete göre modül kısıtı (örn. e-dönüşüm yalnız üst pakette) yok; öz mal ve taşeron/piyasa aracı için ayrı sınır yok.

**Önerilen iş (DA-14):** Plana faturalama dönemi (aylık/yıllık peşin) ve modül hakları (e-belge vb.) alanı; abonelikte yıllık fatura üretimi; kapalı modülün menü ve uçta engellenmesi.

**Seçenek notu:** Fiyatlama ve paketleme ürün sahibi kararı; teknik iş orta büyüklükte. Bu müşteri için DA-0 0.1 yeterli.


### F95 — Paket listesinde ayrıca adı geçen takip kalemleri

**Durum:** KISMİ · **Seçenek**

**Bizde:** Yakıt, genel gider (12.7), fatura, HGS/yakıt CSV, personel carisi + avans var; KASKO/EXHAUST belge türü ve bitiş hatırlatması (FleetDigestSection) var. Ceza, bakım planı, harcırah hesabı, puantaj, fabrika kullanıcısı yok.

**Eksik:** Personel puantajı (çalışılan gün, izin, rapor) planda yok; diğer kalemler planda.

**Önerilen iş (DA-9):** Sürücü/personel puantajı: günlük çalışma, izin, rapor, seferde geçen gün; aylık çizelge ve harcırah/maaş hesabına girdi.

**Seçenek notu:** Puantaj, bordronun bu sistemde hesaplanıp hesaplanmayacağı kararına (DA-9) bağlı; orta büyüklük.

