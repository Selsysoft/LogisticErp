# Filo kılavuzu

Menü: **Filo**. Sekmeler: **Özet**, **Araçlar**, **Sürücüler**, **Belge tipleri**, **Giderler**, **Uygunluk**, **Raporlar**, **İstasyonlar**, **Yakıt ekstresi**, **Bakım / Servis**, **Lastikler**, **Arızalar**, **Ceza / Hasar**, **Demirbaş**, **Zimmet**. Gereken izin: filo görüntüleme; kayıt eklemek için filo düzenleme. Kılavuz dizini: [README](README.md).

## 1. Araç ve belge

1. **Filo > Araçlar** > **Araç ekle** (plaka, tür, sahiplik, iş yeri, marka/model, kapasite...). Toplu giriş için **İçe aktar** ([Geçiş rehberi](../GECIS_REHBERI.md)). Dorse de araç kaydıdır.
2. Araç kartı bölümleri: genel bilgiler, **Belgeler**, yakıt tüketimi, araç maliyeti, **Değişiklik günlüğü**.
3. **Belge ekle**: muayene, trafik sigortası, kasko, K belgesi, egzoz, ruhsat; bitiş tarihi ve dosya. Personel belge tipleri **Filo > Belge tipleri** sekmesinde tanımlanır. Süresi dolan belgeli araç sefere atanamaz.
4. **Hatırlatmalar** ve **Filo ayarları > Hatırlatma süresi (gün)**: belge bitişinden kaç gün önce uyarılacağı; "Hatırlatmaları her sabah e-postayla gönder" açık olursa günlük özet e-postası gelir (kullanıcı **Hesabım**'dan kapatabilir).
5. **Özet** sekmesindeki **Araç belge takibi** çizelgesi tüm araç/sürücü belgelerini renkli gösterir; **Excel indir** / **PDF indir**.
6. Sürücü: **Sürücüler** > **Sürücü ekle**; ehliyet, SRC, psikoteknik belgeleri ve kullanıcı bağlantısı (sürücü uygulaması / Hesabım için) kart içindedir. Avans için **Avans ver**.

[Ekran: Araç kartı, Belgeler]

## 2. Bakım, lastik, arıza, ceza/hasar

- **Bakım / Servis** > **Servis ekle**: tür (periyodik bakım, onarım, lastik servisi, kaporta/boya, diğer), km, parça, tutar, **Sonraki bakım** (boşsa önceki aralıktan önerilir), garanti. Yanlış kayıt **İptal et**.
- **Lastikler** ve **Arızalar**: lastik ömrü/değişimi ve arıza kayıtları.
- **Ceza / Hasar** > **Ceza / hasar ekle**: kayıt sürücüye yazılabilir ("Sürücüye yaz"); sürücü kesintisi ve puanı etkiler.
- Poliçeler (sigorta) gün oranıyla aylara dağıtılır; **Giderler** sekmesinde görünür.

## 3. Yakıt

- **İstasyonlar** > **İstasyon ekle**: yakıt aldığınız istasyon ve anlaşma bilgisi.
- **Yakıt ekstresi**: istasyon ekstresindeki alımlar tek seferde girilir; alım araçlara ve seferlere km oranıyla paylaştırılır.
- Araç kartında **Yakıt tüketimi** ve sapma görünür; sürücü tüketimi yalnız seferlerden hesaplanır.
- Depo (tank) kapasitesi istasyon/depo ayarındadır.

## 4. Demirbaş ve zimmet

1. **Demirbaş** > **Demirbaş ekle** (ad, kategori, seri no, değer, stok).
2. **Zimmet ver** (demirbaş satırı) ile bir araca ya da kişiye zimmetlenir; **Zimmet** sekmesinde zimmet durumu: Zimmette, İade edildi, Kayıp, Hurda.
3. İade, kayıp ya da hurda durumu işlenir; **zimmet tutanağı** yazdırılır. Sürücüye ait kayıpta kesinti, sürücünün şirketiyle uyuşmuyorsa uyarı verilir. Sürücü kendi zimmetini **Hesabım > Zimmetim**'de görür.

## 5. Performans puanı ayarları

- **Özet** sekmesi > **Performans puanı ağırlıkları**: sürücü bileşenleri (Zamanında teslim, Sefer sayısı, Uzun yol / uluslararası deneyim, Masraf ret oranı, Belge durumu, Ceza ve hasar) ve araç bileşenleri (Araç yaşı, Fiziki durum, Yakıt tüketim sapması, Onarım gideri / km, Belge durumu) için 0–100 arası tam sayı ağırlık girilir.
- **Ağırlıkları kaydet** kaydeder ve puanları yeniden hesaplar; **Yeniden hesapla** yalnız hesaplamayı tetikler. Verisi olmayan bileşen nötrdür, ağırlığı diğerlerine dağıtılır.
- Sürücü/araç satırındaki **Puan** sütunu ya da puan düğmesi "performans puanı dökümü"nü açar: bileşen, ham değer, alt puan, ağırlık.
- Araçta **Fiziki durumu değerlendir** ile 1–5 arası değerlendirme girilir.
- **Uygunluk** sekmesi: sefere hangi araç/sürücünün uygun olduğu (belge ve takvim kapatması dikkate alınır); öneri sırasında sabit sürücü önce, sonra puan gelir. **Takvim kapatmaları** bakım/izin dönemlerini kapatır.
