# 14 — Müşterinin "Sefer Hesabı" Tablosu ile Sistem Kârlılığının Karşılaştırması

Tarih: 2026-12-01. Kaynak: müşterinin 3 tur tablosu (USD) ve kod incelemesi (salt okuma).

## 1. Müşteri tablosunun mantığı

Bir tablo, bir gidiş-dönüş turudur: tek çekici, tek dorse, tek şoför ve iki ayrı müşterinin yükü.

| Kalem | Örnek | Formül / not |
|---|---|---|
| Girdiler | 11.000 + 3.800 = 14.800 | Gidiş yükü ve dönüş yükü; her biri ayrı müşteri. |
| Çıktılar (şoföre) | Masraf 176 + Dönüşt1 60 + Sefer 3.000 + Karne + Yemek 500 = 3.736 | Masraf kalem kalem yazılır: mazot cezası, AdBlue, tır parkı, gümrük, otoban, doktor… TL, RUB ve GEL'den USD'ye çevrilir. |
| Ödenecek (şoför) | 676 | Ödenecek = çıktılar − avanslar − 60. |
| Mazot kartı | E100 3.575 L / 2.482 $ ve AdBlue 200 L / 91 $ → toplam 2.573 $ | İstasyon/kart bazında litre ve tutar. AdBlue ve gemi ayrı satırdır. |
| Depo farkı | (dönüş − gidiş) = −1.120 L × 0,69 $ = −772,80 | Maliyet olarak düşülür. |
| Sabit paylar | sigorta+kasko 269, şoför sigortası 240, genel bakım 230, HGS+MTV+muayene+OSGB 130 | Yıllık ya da aylık tutarın tura düşen payı. |
| Net kâr | 6.849,20 | Girdi − çıktı − mazot kartı − sabit paylar − depo farkı. |
| Alt notlar | 4.695 L alım; Seyir ortalama tüketim 2.484 L + frigo 16 gün × 50 L; 32,56 % | Seyir = takip cihazının ölçtüğü tüketim. |

## 2. Sistemde durum

| Kalem | Durum |
|---|---|
| Yük geliri (sefer başına, faturalı + tahmini) | Var, doğru |
| Şoför yol masrafı (onaylı sürücü masrafı → sefer gideri, sürücü carisine alacak) | Var, doğru |
| Avanslar (sürücü carisine borç) | Var, doğru |
| Müşteriye yansıtılan masraf: sefer giderinde kalır, müşteri payı gelire eklenir; faturada müşteri carisine alacak | Var, doğru (kayıtlı masraf hariç: HATA 1) |
| Şirkete yazılan masraf → sefer kârından düşer | Var, doğru |
| Şoföre/taşerona yazılan pay → cari doğru, ama **kârdan düşülmüyor** | HATA 2 |
| Yakıt: yalnız sefere elle bağlanırsa sefer kârına girer. Km oranlı paylaştırma hesaplanıyor ama kâra girmiyor. | Eksik |
| AdBlue | Eksik (ayrı tür yok) |
| R.24 araç raporu: etapsız sefer gideri ve sefersiz döviz şoför masrafı atlanıyor | HATA 3, HATA 4 |
| Tur kartı (gidiş + dönüş yükü, şoför ödenecek, mazot kartı, depo farkı, sabit paylar, USD) | Eksik |
| Depo seviyesi (gidiş/dönüş litre), Seyir tüketimi, frigo günü | Eksik |
| Şoför sigortası, genel bakım, muayene, OSGB sabit payları | Eksik (sigorta/kasko ve MTV payı yalnız R.24'te aylık) |
| Sefer ücreti + yemek aynı seferde iki harcırah satırı | Eksik (sefer başına tek harcırah) |

## 3. Plan

**Hemen (Paket 16b, kararsız işler):**
- HATA 2: şoför ve taşeron payı kârdan düşer.
- HATA 1: kayıtlı masrafın müşteri payı sefer gelirine girer.
- AdBlue gider türü: araç masrafı, sefer gideri ve şoför masrafı. Depo hesabına girmez.
- R.24 düzeltmeleri (HATA 3–4).
- Km oranlı yakıt payının sefer kârına alınması (sefere bağlı yakıtla çift sayım olmadan).

**Yanıtlardan sonra (Paket 17'ye eklenir):**
- "Sefer Hesabı" tur kartı: araç + tarih aralığı ya da seçilen seferler; USD görünüm; Excel.
- Tur kaydı (depo litreleri, depo mazotu fiyatı, Seyir tüketimi, frigo günü).
- Sabit gider tanımları.
- Sefer başına birden çok şoför ücreti/harcırah satırı.

## 4. Kullanıcıya sorulanlar

1. "DÖNÜŞT1 60 $" nedir? Sabit kesinti mi, ücret mi? Her turda 60 $ mı?
2. "32,56 %" neyi gösteriyor?
3. Depo mazotu fiyatı (0,69 $/L) nereden geliyor? "Gidiş mazotu" tur başında depoda olan litre mi?
4. Sabit paylar (genel bakım 230 $, HGS+MTV+muayene+OSGB 130 $, şoför sigortası 240 $) her turda sabit tutar mı, tur gün sayısına göre mi hesaplanmalı?
5. Hangi şoför masrafları müşteriye ya da şoföre yazılır (ör. mazot cezası 104 $)? Tablonuzda hepsi şirket gideri.

## 5. Sekiz turun çözümlemesi (2026-12-02)

Kullanıcı 5 tablo daha verdi; toplam 8 tur. Aşağıdaki formüller sekizinde de kuruşuna kadar tutuyor.

### 5.1 Net kâr
Net = girdiler − çıktılar − mazot kartı − araç sigorta/kasko payı − şoför sigortası payı − genel bakım − HGS/MTV/muayene/OSGB + depo farkı tutarı.

Depo farkı tutarı = (dönüş mazotu − gidiş mazotu) × 0,69 $/L. Örnekler:
- Emrah, Ekim: +55 L → +37,95 $.
- Emrah, Kasım: −793 L → −547,17 $.

Dönüşte depoda daha çok yakıt varsa kâra eklenir, daha az varsa düşülür.

### 5.2 Depo fiyatı 0,69 $/L
Azerbaycan E100 kartının litre fiyatıyla örtüşüyor; Rusya Lukoil 0,924 $/L. Kartlarda Türkiye mazotu 1,53 $/L.
- Depo farkı yurt dışı (ucuz) yakıt fiyatıyla değerleniyor.
- **Karar:** depo fiyatı = turdaki yurt dışı yakıt alımlarının ağırlıklı litre fiyatı. Yurt dışı alım yoksa son yurt dışı alımın fiyatı. Elle değiştirilebilir.

### 5.3 DÖNÜŞT1
Gördüğümüz değerler: 60, 60, 60, 60, 105, 105, 160 $.
- Çıktılar toplamına girer, yani maliyettir.
- Ama şoföre ödenecekten geri düşülür; şoföre ödenmez.
- Bu yüzden şirketin doğrudan ödediği bir sefer gideri olmalı. En olası: dönüş yükünün T1 transit belgesi ya da gümrük işlemi.
- **Model:** sefer gideri (şirket öder). Şoför ödemesine girmez. Tutar elle girilir.
- **Açık:** kullanıcı müşteriye soracak. Prim çıkarsa şoföre ödenecek tarafına alınır.

### 5.4 Şoför hesabı
Ödenecek = hak ediş − kesintiler.
- **Hak ediş:**
  - şoförün cebinden ödediği masraflar (ayrıntılı, TL/RUB/GEL → USD);
  - sefer ücreti (2.800–3.000 $);
  - yemek (500–820 $);
  - karne.
- **Kesintiler:**
  - garajdan ya da Rusya'dan nakit avans;
  - hesabına atılan (avans ve asgari ücret: resmi maaş da tur hak edişinden düşülür);
  - haciz ya da icra ödemesi (şirket şoför adına öder, ondan keser);
  - taksitli avansın taksiti ("5.000 USD / 1. taksit avans kesintisi 800 $");
  - yakıt açığı (aşağıda).

### 5.5 Yakıt mutabakatı
Emrah, Kasım turu örneği:
- **Alınan:** gidiş depo 1.053 L + kart 3.171 L = 4.224 L.
- **Tüketilen:** 4.224 − dönüş depo 260 = 3.964 L.
- **Beklenen:** Seyir km tüketimi 3.049 L + frigo (151 motor saati) 500 L + Webasto 290 L = 3.839 L. Eski turlarda frigo "gün × 50 L" olarak hesaplanıyor.
- **Açık:** 3.964 − 3.839 = 125 L. Şoförden kesilir: 125 × 0,923 $ (Lukoil fiyatı) = 115 $.
- **Yüzde (31,56 %, 32,56 % …):** 100 km'de litre. Tüketilen litre / km × 100.

### 5.6 Sabit paylar
Turun gün sayısı 24–40 arasında değişse de pay sabit kalıyor.
- Araç sigorta/kasko yıllık TL'nin aylık payı: 269 / 203 / 204 $.
- Şoför sigortası aylık 12.000 TL: 240–252 $ (kura göre değişiyor).
- Genel bakım 230 $ ve HGS+MTV+muayene+OSGB 130 $ her turda sabit.
- **Karar:** sabit gider tanımı. Tutar + para birimi + dönem (YIL / AY / TUR). Tur payı = aylık karşılık (yıllık/12, aylık aynen, TUR sabit), turun tarihindeki kurla USD.

### 5.7 Masraf sahibi
Yönetici bir masrafı şirket, şoför ve müşteri arasında paylaştırabiliyor; varsayılan şirket. "Ceza" kelimesi sınıflandırmada kullanılmaz.
Mevcut sistem bunu destekliyor; kâr etkisi Paket 16b'de düzeltiliyor.

### 5.8 Tur kartı tasarımı (Paket 17'ye K12 olarak eklenir)
- **Tur kaydı** (`vehicle_tour`): çekici, dorse, şoför, gidiş/dönüş tarihi, görüntü para birimi (USD) ve seferler. Bir tur 2–3 yük taşır; her yük ayrı müşterinin ayrı seferidir.
  - Mazot alanları: gidiş ve dönüş depo litresi, depo fiyatı (5.2).
  - Seyir ve ısıtma alanları: Seyir tüketimi (L) ve km, frigo motor saati (ya da gün) ve litre oranı, Webasto litresi, açık toleransı.
- **Girdiler:** turun seferlerinin navlunu (ProfitBasis; USD karşılığı tur kuruyla).
- **Çıktılar:**
  - onaylı şoför masrafları (sahibi şirket olanlar kârdan düşer; müşteri/şoför payı ayrı gösterilir);
  - sefer ücreti ve yemek (birden çok harcırah satırı);
  - T1 / diğer sefer giderleri.
- **Mazot kartı:** turun tarih aralığında araca yazılan yakıt ve AdBlue alımları, istasyon/ülke kırılımı, litre ve tutar. Gemi masrafı ayrı satır.
- **Hesaplar:**
  - depo farkı tutarı;
  - yakıt mutabakatı (beklenen, tüketilen, açık);
  - açığın şoföre kesinti önerisi (onayla şoför carisine borç, tek finans motoru);
  - 100 km'de litre.
- **Sabit paylar:** sabit gider tanımlarından.
- **Şoför ödenecek:** hak ediş − (turdaki avanslar + hesabına atılan + haciz/icra + taksit + yakıt açığı + diğer kesintiler).
- **Net kâr** ve Excel/PDF çıktısı, müşterinin tablo düzeninde.

## 6. Müşteri yanıtları (2026-12-02)

- **DÖNÜŞT1:** sınır kapısı geçiş ücreti.
  - Araç yüklü dönerken sınır kapısında ödenir; tutar kapıya göre değişir.
  - Gümrükçü belge gönderir, ofis tutarı sisteme yazar.
  - Model: şirketin ödediği sefer gideri, şoför ödenecek hesabına girmez. Tur kartında etiket "Sınır geçiş ücreti (T1)".
- **Yakıt cezası (Türkiye girişi):** Gümrükte kesilen, vergi gibi bir ücrettir.
  - Şoför ödeyip masraf yazar ya da şirket öder; şirket gideridir.
  - Yakıt açığından ayrıdır.
- **Yakıt açığı:** Takip sistemi verisinden ve sınır geçişinden sonra depoda ölçülen yakıttan çıkar. Ortalama tüketime göre şoförün yakıt sattığı anlaşılırsa tutar şoförden tahsil edilir.
  - **Elle giriş:** açık litresi ile birim fiyat ve para birimi (ör. 0,923 $ ya da 1 $) elle yazılır.
  - **Tolerans:** firma kendisi belirler. Sistemdeki tolerans alanı yalnız bilgi amaçlıdır.
  - **Öneri satırı:** hesap kesilirken takip cihazı tüketimi ve sistemin hesapladığı açık yanında gösterilir.
- **Kur:** Yönetici günlük kuru elle yazar, yanında TCMB kuru görünür. Elle girilen değer esastır; girilmezse TCMB kuru geçerlidir. Mevcut günlük kur ekranı bunu karşılıyor.
- **Sabit paylar:** Tur 20 gün de sürse 40 gün de sürse her tura bir aylık pay yazılır; müşteri "böyle kalsın" dedi. Varsayılan bu kalır. Alternatif dağıtım yöntemleri araştırıldı (Fable).
- **Ekran istekleri:** tur listesinde net kâr sütunu; ana menüde "Sefer Hesabı" kısayolu; km oranlı yakıt paylaştırma ayarı için ekran.

## 7. Sabit gider dağıtımı (Fable araştırması, 2026-12-02)

**Sektördeki yöntemler:**
- **Günlük oran (en yaygın):** yıllık ÷ 365 × tur günü. Boş günler ayrı "boşta maliyet" olarak raporlanır.
- **Tur başına aylık pay (müşterinin yöntemi):** yalnız tur ≈ 30 gün olduğunda doğrudur.
- **Km / motor saati:** kullanıma bağlı kalemler için uygundur.
- **Ay sonu tam dağıtım:** fiyatlama görünümü için kullanılır.

**Müşteri yönteminin sapması:** aylık sabit toplam 869 $, turlar arası 3 gün dinlenme varsayımıyla.

| Tur süresi | Turlara yazılan (yıllık) | Gerçeğe göre |
|---|---|---|
| 20 gün | 13.790 $ | %32 fazla |
| 30 gün | — | %8 eksik |
| 40 gün | 7.376 $ | %29 eksik |

Aynı ay iki tur olursa iki aylık pay yazılır.

**Karar (K12b):**
- **Ayar `fixedCostAllocation`:** `TOUR_MONTHLY` (varsayılan) ya da `DAILY_PRORATA`.
- **`DAILY_PRORATA` formülü:** pay = Σ yıllık karşılık ÷ 365 × gün(tur ∩ geçerlilik). Bir önceki turla arası N günden (varsayılan 5) kısaysa dinlenme günleri tura eklenir; daha uzunsa boşta sayılır.
- **Araç-ay mutabakat raporu:**
  - F = o ayın sabit gideri (gün oranıyla).
  - Y = turlara yazılan pay (tur günü ∩ ay oranıyla).
  - Fark = F − Y (boşta ya da eksik/fazla yüklenmiş).
  - Ayrıca boş gün ve kullanım yüzdesi.
  - Yıllık Σ Y + Σ Fark = gerçek gider.
- **Düzeltmeler:**
  - Tür başına tek tanım: tur ortasında poliçe yenilemesi çift pay yazmasın.
  - Aynı çekicide tarihleri çakışan turlar engellenir.
  - Tur kapanışında paylar saklanır (anlık görüntü); kapalı tur tanım değişikliğinden etkilenmez.
