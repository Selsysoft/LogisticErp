# Operasyon kılavuzu

Menü: **Operasyon**. Sekmeler: **Seferler**, **Sevkiyat panosu**, **Sefer kârlılığı**, **Sürücü masrafları**, **Noktalar**, **Müşteriden tahsil edilecekler**. Gereken izin: sefer görüntüleme (düzenleme için sefer düzenleme/atama izinleri). Kılavuz dizini: [README](README.md).

## 1. Sefer aç

1. **Operasyon > Seferler** > **Yeni sefer**.
2. Alan grupları:
   - **Müşteri ve iş yeri:** müşteri ve iş yeri.
   - **Güzergâh ve tarih:** çıkış, varış, planlanan tarih ve teslim. Birden çok yükleme/teslim için **Duraklar ve bekleme** (durak adı, şehri, durak müşteri masrafı). Durak eklemezseniz çıkış ve varış yukarıdaki alanlardan alınır.
   - **Yük ve araç:** yük kalemleri; araç isteğe bağlıdır. Plaka yazarak arayın; sürücü ve dorse araç eşlemesinden gelir, sefer açılınca araç ilk etaba atanır.
3. Aynı gün, aynı müşteri ve güzergâhta başka iş yerinde sefer varsa uyarı çıkar; **Yine de kaydet** ile devam edilir.
4. Fiyat müşterinin geçerli tarifesinden gelir (**Satış/CRM > Tarifeler**); elle değiştirilebilir. Faturası kesilmiş seferin fiyatı değişmez; önce faturayı iptal edin.

[Ekran: Yeni sefer formu]

## 2. Ata

Sefer detayında (listede seferin numarasına tıklayın ya da **Tüm ayrıntılar**) **İlerleyiş** bölümünde etaplar listelenir.

- **Etap ekle** ile ek etap açın.
- **Araç ve sürücü ata**: kendi araç ve sürücünüz; belgesi süresi dolmuş araç/sürücü atanamaz, uyarı çıkar. **Filo > Uygunluk** sekmesi hangi araç/sürücünün müsait olduğunu gösterir.
- **Taşeron ata**: seferi taşerona verirken.
- **Araç değiştir**: yolda araç değişirse; **Km gir**: çıkış/varış kilometresi.
- **Sevkiyat panosu** sekmesinde seferleri aşamalarına göre görür, **Ata** ile atanmamış etapları hızlıca atarsınız.

## 3. İlerlet ve teslim et

Durum düğmeleri sıradaki adımı gösterir: **Planlandı yap** > **Yüklendi yap** > **Yola çıkar** > **Teslim edildi yap**. Yüklenen ya da yoldaki seferde yalnız alıcı, teslim tarihi, fiyat ve not değişir.

- Teslimde **Teslim kanıtı gir** (alıcı adı, tarih/saat, imza ya da fotoğraf). Sürücü uygulamasından girilen kanıt da burada görünür.
- **CMR hazırla** ve **İrsaliye hazırla** ile belgeler üretilir; **Yayımla** ve **PDF indir** ile paylaşılır (**Belgeler** bölümü).
- Seferi vazgeçerseniz **Seferi iptal et**.
- Sefer **Fatura kes** ile faturalanır (muhasebe izniniz varsa); toplu faturalama için [muhasebe kılavuzu](muhasebe.md). Tamamlanan sefer **Seferi kapat** ile kapatılır.

[Ekran: Sefer detayı, İlerleyiş]

## 4. Gider gir

1. Sefer detayı > **Giderler** > **Gider ekle** (gider türü, tutar, para birimi, ödeyen: Tedarikçi (veresiye), Kasa / banka ya da Sürücü ödedi).
2. Araca ait gider zaten girildiyse **Araç gideri bağla** ile seferle ilişkilendirilir (aynı gideri iki kez girmeyin).
3. Müşteriye yansıtılacak gider "Müşteriden tahsil edilecekler" sekmesinde listelenir; faturaya eklenir.
4. **Sürücü masrafları** sekmesi: sürücünün uygulamadan girdiği masraflar burada onaylanır ya da reddedilir. Onaylanan masraf sefer giderine ve sürücü hesabına işlenir.
5. Faturalanmış/kapanmış sefere de gider eklenebilir; yalnız iptal edilmiş sefere eklenemez.
6. Yanlış gider **ters çevrilir** (silinmez); **Değişiklik günlüğü** bölümünde kim, ne zaman değiştirdi görünür.

## 5. Günlük kontrol listesi

- [ ] **Sevkiyat panosu**: atanmamış etap yok.
- [ ] Yolda olan seferlerin konumu (**Araç konumu** bölümü) ve teslim saatleri güncel.
- [ ] Teslim edilen seferlerde teslim kanıtı girilmiş, CMR/irsaliye yayımlanmış.
- [ ] **Sürücü masrafları** sekmesinde bekleyen kayıt yok.
- [ ] **Sefer kârlılığı** sekmesinde zararlı sefer incelendi.
- [ ] Kayıtlarda eksik bilgi ikonu (eksik durum) varsa tamamlandı.
