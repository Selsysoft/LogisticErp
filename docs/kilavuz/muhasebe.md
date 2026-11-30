# Muhasebe kılavuzu

Menü: **Finans**. Sekmeler: **Özet**, **Cari**, **Banka ve Kasa**, **Ödeme ve Tahsilat**, **Çek ve Senet**, **Faturalar**, **Günlük Kur**, **Onay kutusu**, **Raporlar**, **Tanımlar** (Ödeme Planı sekmesi gizlidir; plana Onay kutusu ve Ödeme ve Tahsilat ekranlarından ulaşılır). Gereken izin: finans görüntüleme/yönetim. İsterseniz **ZTO Finans** menüsündeki ZTO görünümlü ekranlar da aynı kayıtları kullanır. Kılavuz dizini: [README](README.md).

İlke: cari hareketi tek yerden, banka/kasa hareketi tek yerden yazılır; yanlış kayıt silinmez, **Ters çevir** ile düzeltilir.

## 1. Cari

1. **Finans > Cari** > **Cari ekle**: kod, ad, tür (müşteri, tedarikçi, taşeron, personel, banka), vergi no. Cari ortaktır; bakiye şirket bazında izlenir.
2. Carinin satırındaki **Ekstre** hareketleri, bakiyeyi ve vadeleri gösterir; ekstre Excel/PDF olarak indirilir.
3. Hatalı hareket için hareketin yanındaki **Ters çevir** (isteğe bağlı gerekçe yazılır).
4. Döviz carisinde TL'ye çevirme **Döviz çevir** (cari döviz çevirme) penceresiyle yapılır.
5. İlk veri yüklemesi: **Açılış bakiyesi içe aktar**, **Açık faturaları içe aktar** (bkz. [Geçiş rehberi](../GECIS_REHBERI.md)).

[Ekran: Cari listesi ve ekstre]

## 2. Tahsilat ve ödeme

**Finans > Ödeme ve Tahsilat**:

- **Tahsilat**: müşteriden gelen para. Cari, banka/kasa hesabı, tutar, para birimi, tarih, yöntem (nakit, banka havalesi/EFT, kredi kartı, Çek/Senet). Açık fatura/hareketlerle eşleştirilir; kısmi ödeme desteklenir.
- **Ödeme**: tedarikçi/taşeron/personele ödeme; yön ve hesap aynı biçimde.
- Çek/Senet yöntemi seçilirse kayıt **Çek ve Senet** sekmesine de düşer; durumu (portföy, tahsil, ciro, karşılıksız…) orada **Durum değiştir** ile izlenir.
- Para birimi farklıysa günlük kur sistemden gelir (**Günlük Kur** sekmesinde elle girilen kur TCMB kurundan önceliklidir); **Kurları güncelle** ile yenilenir.
- Ödeme sırasında uyarılar çıkabilir (fazla ödeme, bekleyen plan gibi); okuyup onaylayın.
- Yanlış kayıt **Ters çevir**; cari ve banka/kasa hareketi birlikte ters kaydedilir.
- **Banka ve Kasa** sekmesi: **Hesap ekle**, **Hareket ekle**, **Transfer**, **Ekstre**; hesabı **Pasifleştir** ile kapatın (geçmiş korunur).

## 3. Fatura

- **Finans > Faturalar** > **Fatura ekle**: tedarikçi ve taşeron (alış) faturası girilir, cariye borç yazılır ve ödeme planı oluşur. Yanlış fatura **İptal et** ile iptal edilir (cariye bugünün tarihiyle ters kayıt yazılır, geri alınamaz).
- Müşteriye (satış/navlun) fatura **Operasyon** tarafında seferden **Fatura kes** ile ya da **Toplu Fatura** ile kesilir; kesilmeden önce **Fatura önizlemesi** görülür. Faturayı iptal etmek için sefer detayında **Faturayı iptal et**.
- KDV ve gider türü kırılımı fatura/giderde görünür.

## 4. Onay kutusu

**Finans > Onay kutusu**: onay bekleyen ödeme planları ve giderler tek listede.

1. Satırı açıp tutar, cari ve belgeyi (dekont) inceleyin.
2. **Onayla**, **Reddet** ya da **Ertele**. Onaylanan plan **Öde** ile ödenir.
3. Plan giren kişi kendi planını onaylayamaz (dört göz); tek kişilik firmada **Tanımlar > Onay ayarları**'ndan "Kullanıcı kendi oluşturduğu ödeme planını onaylayabilsin" açılır.
4. Karar e-postayla bildirilir (Hesabım'da bildirim konuları seçilir).

## 5. Raporlar ve gün sonu

- **Finans > Raporlar**: Yaşlandırma, Nakit öngörüsü, gelir/kârlılık ve analiz raporları; her rapor Excel/PDF indirilir.
- **Özet** sekmesi: vadesi geçen ve bugün ödenecekler.
- Gün sonu: [ ] banka/kasa bakiyeleri ekstreyle aynı; [ ] Onay kutusu boş; [ ] günün kuru girilmiş; [ ] çek/senet vadeleri (7 gün içindekiler) kontrol edildi.
