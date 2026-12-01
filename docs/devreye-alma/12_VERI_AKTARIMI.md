# 12 — Veri Aktarımı: Durum, Yöntem ve Adımlar

Tarih: 2026-12-01. Bu belge, eski sistemdeki ve Excel'deki bilgilerin (araç, dorse, sürücü, cari, açılış bakiyesi, açık fatura, tarife, stok) yeni sisteme nasıl aktarılacağını anlatır.

## 1. Kısa özet

| Veri | Araç hazır mı? | Nasıl | Nerede |
|---|---|---|---|
| Araç ve dorse | **Hazır** | Şablonu indir → doldur → önizle → aktar | Filo > Araçlar > İçe aktar |
| Sürücü | **Hazır** | Aynı ekran, "Sürücü" türü | Filo > Araçlar > İçe aktar |
| Araç/sürücü belge bitişleri (muayene, trafik, kasko, K, egzoz, ehliyet, SRC, psikoteknik) | **Hazır** | Araç/sürücü dosyasındaki sütunlar | aynı dosya |
| Cari kart (müşteri, tedarikçi) | **Hazır** | CSV şablonu | CRM > İçe aktar (Müşteriler) |
| Tarife | **Hazır** | CSV şablonu | CRM > İçe aktar (Tarifeler) |
| Cari açılış bakiyesi | **Hazır** | CSV (`docs/ornekler/acilis-bakiyesi.csv`) | Finans > Cariler > Açılış bakiyesi |
| Açık (ödenmemiş) faturalar | **Hazır** | CSV (`docs/ornekler/acik-faturalar.csv`) | Finans > Cariler > Açık faturalar |
| Açılış stoğu (depo) | **Hazır** | CSV (`docs/ornekler/acilis-stogu.csv`) | Depo > Stok > Açılış stoğu |
| Banka ve kasa açılışı | Elle (kararınız) | Her hesap için tek tek | Bankalar, Kasalar |
| Çek/senet portföyü | Elle (kararınız: "hataya yer yok") | Tek tek | Çek/Senet |
| Zimmetler | Elle (kararınız) | Tek tek | Filo > Zimmet |
| HGS/OGS ve yakıt dökümü | **Hazır** (genel biçim) | Aylık dosya yükle → eşleştir → işle | Entegrasyonlar > İçe aktarmalar |
| Kredi/leasing sözleşmeleri | Yok (P3, elle giriş planlandı) | — | — |
| **Muhasebe programına aktarım** (bizden müşavire) | **Yok** (P3-6'da yapılacak) | Fiş dosyası üretilir | — |

Önemli ayrım: "muhasebe kayıtlarının **içeri** alınması" açılış bakiyesi ve açık faturalarla yapılır; bunlar hazır. Eski hareketlerin (geçmiş yılların fiş fiş dökümü) taşınması **planlanmadı ve önerilmez**. Geçmiş eski programda kalır; yeni sistem açılış tarihinden başlar. Ters yön, yani bizden muhasebe programına fiş aktarımı (13.1/13.10) ayrı bir iştir ve P3-6 paketinde yapılacak.

## 2. Ortak çalışma şekli (tüm içe aktarma ekranları)

1. **Şablonu indir.** Ekrandaki "Örnek dosya / Şablon" düğmesiyle. CSV, ayraç `;`, UTF-8; Excel'de açılır.
2. **Doldur.** Zorunlu sütunlar `*` ile işaretlidir. Tarih `gg.aa.yyyy`, ondalık virgülle (24,5).
3. **Önizle.** Dosyayı yükleyince hiçbir şey kaydedilmez. Her satır "eklenecek / güncellenecek / hatalı (nedeni)" olarak listelenir.
4. **Düzelt ve yeniden yükle.** Hatalı satır varken aktarım yapılmaz; dosya tek işlemde ya hep ya hiç yazılır.
5. **Aktar.** Sonuçta eklenen ve güncellenen sayıları kontrol et.
6. **Güncelleme seçeneği.** "Var olanı güncelle" işaretlenirse plaka, sürücü kodu ya da cari kodu kayıtlıysa satır güncellenir. İlk yüklemedeki hataları ikinci bir dosyayla düzeltmek için kullanın.

## 3. Önerilen sıra (pilot kiracı için)

Bağımlılık sırası; her adımdan sonra ekrandaki sayıyı Excel'deki sayıyla karşılaştırın.

1. **Şirketler ve iş yerleri.** Elle; 2–3 kayıt. Her iş yerinin **kodu** sonraki dosyalarda kullanılır.
2. **Kullanıcılar ve roller.** Elle.
3. **Takip sağlayıcıları.** Veri modeli birden çok sağlayıcıyı destekliyor (Arvento ve diğerleri), ama **sağlayıcı ekleme ekranı henüz yok**; araç kartında yalnız seçim listesi var. Sağlayıcı yönetimi ve bağlantı ayarları (adres, kullanıcı, şifre) araç takip paketinde (5.1) gelecek. O zamana kadar cihaz no boş bırakılabilir.
4. **Araç ve dorseler.** Filo içe aktarma (bkz. §4).
5. **Sürücüler.** Sürücü kodu, iş yeri kodu, ehliyet/SRC/psikoteknik bitişleri.
6. **Çekici–dorse ve araç–sürücü eşlemesi.** Araç dosyasındaki "Dorse plaka" ve "Sürücü kodu" sütunlarıyla ya da sonradan ekrandan.
7. **Cari kartlar.** Müşteri ve tedarikçi; vergi no ile tekilleştirilir.
8. **Tarifeler.** Müşteri koduna bağlı; en sık kullanılan güzergâhlar.
9. **Açılış tarihi kararı.** Pilotun başladığı ayın 1'i önerilir.
10. **Cari açılış bakiyeleri.** Cari başına, şirket kırılımlı, tek tarihle.
11. **Açık faturalar.** Vadesi gelmemiş ya da ödenmemiş faturalar tek tek; tutar faturanın açık kalan kısmıdır. Her fatura cariye kendi tarihiyle yazılır (yaşlandırma doğru çıkar); müşteri faturası nakit öngörüsüne, tedarikçi faturası ödeme takvimine düşer. **Aynı cari ve para biriminde açılış bakiyesi ile açık fatura birlikte yüklenemez** (sistem engeller; bakiye iki kez sayılırdı). Her cari için birini seçin: faturası belli olanlar açık fatura, kalanlar tek açılış bakiyesi.
12. **Banka/kasa açılışı ve çek/senet.** Elle.
13. **Depo açılış stoğu.** Varsa.
14. **Mutabakat.** Cari ekstreleri ve toplam bakiye eski programın aynı tarihli mizanıyla karşılaştırılır; fark varsa düzeltme ters kayıtla yapılır, kayıt silinmez.

Prova: her dosya önce yerelde ya da deneme kiracısında yüklenir, sonra temiz pilot kiracıda (G-2).

## 4. Sizin Excel'leriniz ile şablon karşılaştırması (çekici ve dorse)

Gönderdiğiniz "Tüm firmalar çekici listesi" ve dorse listesi şu şekilde eşlenir. Sol sütundaki başlıklar dosyanızda **olduğu gibi** kalabilir: içe aktarma bu başlıkları şablon sütununa kendisi eşler (büyük/küçük harf ve Türkçe karakter fark etmez; ör. "TAKILAN EMTİA (MOTOR)" da olur). Şablonun "Kodlar" sayfası her sütunu ve kabul edilen başlığı anlatır.

| Sizin sütun | Şablon sütunu | Durum |
|---|---|---|
| Plaka | Plaka* | var |
| Marka | Marka | var |
| Model yılı | Model yılı | var |
| Şase no | Şasi no | var (başlık olduğu gibi tanınır) |
| Motor no | Motor no | var |
| Seri no | Ruhsat seri no | var (başlık olduğu gibi tanınır) |
| Muayene bitiş / Muayene tarihi | Muayene bitiş | var |
| Trafik bitiş tarihi | Trafik sigortası bitiş | var |
| Kasko bitiş / Kasko bitiş tarihi | Kasko bitiş | var |
| Firma / Kayıtlı firma | Kayıtlı firma | var; şirket **kodu ya da adı** (kısa ad/unvan) yazılır; bulunamazsa satır hatası |
| L2 firması / L2 firma | L2 firması | var; L2 yetki belgesi sahibi şirket, kod ya da adla; bulunamazsa satır hatası |
| Seyir | Seyir | var; serbest bilgi (en çok 100 karakter) |
| Thermoking kimde takıldığı | Soğutucu marka | var; dorseye takılı soğutucu ünitenin markası/tedarikçisi |
| Takılan emtia (motor) | Soğutucu model | var; ör. "VECTOR 1850 2012", "SLX E300" |
| — | Soğutucu yıl, Soğutucu seri | var; isteğe bağlı (ünite dorseler arasında yer değiştirmez, dorse kartında durur) |
| CMR (sigortalayan şirket) | CMR sigortacısı | var; "CMR bitiş" doluysa CMR sigortası belgesinin **numarası** olarak yazılır, bitiş yoksa aracın **açıklamasına** "CMR sigortacısı: …" diye eklenir ve satır uyarı taşır |
| CMR bitiş tarihi | CMR bitiş | var; CMR sigortası belgesi (dorsenin varsayılan zorunlu belgesi) |
| Takip cihazı sağlayıcısı | Takip sağlayıcı | var; sağlayıcı adıyla (etkin sağlayıcılardan) |
| Takip cihazı no | Takip cihaz no | var; aynı sağlayıcıda tekil (dosyada iki kez ya da başka araçta olamaz) |
| Tür (çekici/dorse) | Tür* | sizin dosyada sütun yok; "Çekici" ya da "Dorse" eklenmeli |
| Sahiplik | Sahiplik* | sizin dosyada yok; çoğu "Özmal" |
| — | İş yeri kodu | araç hangi iş yerine bağlıysa onun kodu (kayıtlı firmadan ayrıdır) |

"Eşleşirse güncelle" açıkken yeni sütunlar da güncellenir; boş hücre kayıtlı değeri korur. Dorsenin zorunlu belgeleri araçlardan ayrıdır (varsayılan muayene, kasko, CMR; Filo → Zorunlu belgeler); egzoz gibi yalnız motorlu araca ait bir belge araç kümesinde zorunlu olsa da dorse eksik sayılmaz.

## 5. Sizden gerekenler

- Çekici ve dorse Excel'lerinin **tek dosyada**, şablon sütun adlarıyla birleştirilmesi; ya da size dönüştürülmüş dosyayı biz hazırlarız (§6).
- Sürücü listesi: kod, ad soyad, telefon, iş yeri, ehliyet/SRC/psikoteknik bitişleri.
- Cari listesi: kod, unvan, vergi no, tür (müşteri/tedarikçi), iş yeri.
- **Açılış tarihi** ve o tarihli **cari bakiye listesi** (eski programdan mizan ya da cari bakiye raporu, Excel).
- Açık fatura listesi (fatura no, tarih, vade, cari kodu, tutar, para birimi, şirket).
- Mali müşavirin kullandığı **program adı** (Luca, Zirve, Mikro, Logo…). Bu, bizden müşavire fiş aktarımının (13.1) biçimini belirler.
- Müşavir onayı gereken iki varsayım (13.7): açılış faturalarında KDV'nin ayrıca gösterilmemesi ve dövizli işlemde alış kuru kullanımı.

## 6. Önerilen yöntem: dönüştürme yardımı

Excel'leriniz şablondan farklı sütun adları ve düzenle geliyor (birleştirilmiş başlık, renkli işaret, firma adı). En az hatayla şu yol izlenir:

1. Ham Excel'leri bize verin. Kişisel veri içerdiği için **repoya konmaz**, yerel klasörde kalır.
2. Bir dönüştürme betiği (yerel, tek seferlik) sizin sütunlarınızı şablon sütunlarına eşler ve tarihleri `gg.aa.yyyy` yapar.
3. Çıkan CSV önce deneme kiracısında önizlenir; hatalı satır listesi size döner.
4. Temiz önizlemeden sonra pilot kiracıya yüklenir.

## 7. Sonraki işler (planlı)

| İş | Paket | Not |
|---|---|---|
| Şablona takip sağlayıcı/cihaz no, L2 firması, CMR, soğutucu ünite sütunları | Paket 15 (K3) | **yapıldı** (V91; dorse zorunlu belge kümesi ve kritik eşik ile) |
| Muhasebe programına fiş aktarımı + hesap planı eşlemesi (13.1, 13.10) | P3-6 | Program adı gerekli; eşleme tablosunu müşavir doldurur |
| Toplu ödeme talimatı dosyası (13.4) | P3-6 | Banka dosya biçimi gerekli |
| HGS/yakıt kartı gerçek dosya biçimleri (13.5) | P3-6 | Gerçek örnek dosya gerekli |
| Kredi/leasing sözleşmeleri elle giriş (11.18) | ertelendi | kullanılıyorsa söyleyin |
