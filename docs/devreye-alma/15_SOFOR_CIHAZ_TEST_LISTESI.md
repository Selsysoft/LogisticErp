# Şoför portalı — gerçek cihaz test listesi (SFR-F12-001)

Tüm şoförler aynı gün geçeceği için (SFR-072) bu liste geçişten **önce** gerçek telefonlarda bir kez eksiksiz yürütülür. Otomatik testler (vitest, IT) tarayıcı API'lerini taklit eder; ana ekrana ekleme, gerçek push, Web Share, GPS ve uçak modu yalnız cihazda doğrulanır.

## Cihazlar

En eski desteklenen sürüm iOS 16.4 / Android 10 (SFR-002). En az şu üç ortam:

| # | Cihaz | Tarayıcı / kip | Not |
|---|---|---|---|
| C1 | iPhone, iOS 16.4–17 | Safari → **Ana Ekrana Ekle** ile açılan uygulama | Push yalnız bu kipte çalışır |
| C2 | iPhone | Safari sekmesi (ana ekrana eklenmeden) | Push yok; uyarı görünmeli |
| C3 | Android 10+ | Chrome (yüklü uygulama ve sekme) | |

Mümkünse iOS 16.4'ten eski bir iPhone ve Android 9 bir telefonda yalnız 1.3 maddesi denenir.

Her madde için **Geçti / Kaldı / Denenmedi** ve kalanda ekran görüntüsü yazılır.

## Ön hazırlık

- Üretim benzeri ortam: HTTPS zorunlu (service worker, push, konum ve Web Share HTTPS ister). VAPID anahtarı tanımlı olmalı (gizli paket).
- Test kiracısında iki şoför hesabı (Ş1, Ş2), bir ofis kullanıcısı (Filo Müdürü), Ş1'e atanmış bir sefer, bir zimmet ve süresi hatırlatma eşiği içinde dolan bir belge (Filo ayarları › hatırlatma günü).

## 1. Kurulum ve oturum

| # | Adım | Beklenen |
|---|---|---|
| 1.1 | C1: Safari'de giriş yap, Paylaş → Ana Ekrana Ekle, simgeden aç | Adres çubuğu yok, uygulama ikonu ve açılış görseli doğru |
| 1.2 | C2: Safari sekmesinde aç | "Bildirim almak için uygulamayı ana ekrana ekleyin" uyarısı görünür |
| 1.3 | Eski sürüm cihazda aç | "Bu cihazın sürümü desteklenmiyor" uyarısı görünür, uygulama yine açılır |
| 1.4 | Yeni sürüm yayınla, açık uygulamaya dön | "Uygulamanın yeni sürümü hazır" → Yenile ile yeni sürüm gelir |
| 1.5 | Ş1 çıkış, Ş2 giriş (aynı telefon) | Ş1'in seferleri, önbelleği ve bildirimleri görünmez |

## 2. Bildirim (push)

| # | Adım | Beklenen |
|---|---|---|
| 2.1 | Bildirimler → "Bildirimleri aç", izin ver | "Anlık bildirimler açık." |
| 2.2 | Uygulama kapalıyken ofis şoföre mesaj yazar | Telefona bildirim gelir; dokununca ilgili sohbet açılır |
| 2.3 | Ofis masrafı reddeder / avansı onaylar | Bildirim gelir |
| 2.4 | İzni telefon ayarlarından kapat, uygulamayı aç | "Bildirim izni kapalı…" uyarısı |
| 2.5 | Çıkış yap, ofis yine mesaj yazar | Bu telefona bildirim **gelmez** |

## 3. Konum ve acil durum

| # | Adım | Beklenen |
|---|---|---|
| 3.1 | Açık alanda "Acil Konum Gönder" | "Konum hazır (doğruluk ~… m)", Gönder → ofiste Şoför Masası'nda acil kayıt + bildirim |
| 3.2 | Kapalı alanda / GPS zayıfken gönder | "Konum yaklaşık" uyarısı; ofiste "yaklaşık" etiketi |
| 3.3 | Konum iznini reddet | "Konum izni kapalı…" mesajı |
| 3.4 | **Uçak modunda** acil gönder | "Bağlantı yok. Acil konum telefonda saklandı…"; uçak modu kapanınca kayıt gider, ofiste "gecikmeli gönderildi" etiketi |
| 3.5 | Konum paylaşımını aç, takip cihazı olmayan araçla yola çık | Ofis haritasında 5 dakikada bir konum |

## 4. Sefer ve belgeler

| # | Adım | Beklenen |
|---|---|---|
| 4.1 | Sefer adımları (yüklendi → yola çıktı → teslim) | Sıradaki adım düğmesi doğru; geri al süresi işler |
| 4.2 | Teslimde imza ve fotoğraf (kamera) | Fotoğraf küçültülür, yükleme kısa sürer |
| 4.3 | Sefer belgeleri → CMR → Paylaş | C1/C3: paylaşım sayfası açılır, WhatsApp'a PDF gider. Paylaşım yoksa dosya iner |
| 4.4 | Evraklarım → belge yükle (kamera ve PDF) | Ofis kuyruğuna düşer; Paylaş düğmesi yok |
| 4.5 | Masraf → PDF fiş ekle | Kabul edilir, dosya adı fis.pdf |

## 5. Çevrimdışı (SFR-071)

| # | Adım | Beklenen |
|---|---|---|
| 5.1 | Uçak modunda uygulamayı aç | Seferler son alınan haliyle, "Son güncelleme: …" zamanıyla görünür |
| 5.2 | Uçak modunda Hesabım → Özet | Cari özeti son alınan haliyle ve zamanıyla görünür |
| 5.3 | Uçak modunda olay, masraf, tahsilat, mesaj gir | "N işlem gönderilmeyi bekliyor"; sohbette "Gönderilmeyi bekliyor: …" |
| 5.4 | Uçak modunu kapat (uygulama açık) | Kayıtlar sırayla gider, sayaç sıfırlanır, ofiste **tek** kayıt |
| 5.5 | Uçak modunda kayıt gir, uygulamayı kapat, bağlantıyı aç, uygulamayı aç | Açılışta kayıtlar gider (iOS'ta arka plan eşitleme yok; açılış şart) |
| 5.6 | Bekleyen kayıt varken Çıkış | "N kayıt henüz gönderilmedi…" onayı; Vazgeç → çıkılmaz; Tamam → kayıtlar silinir |

## 6. Sohbet, zimmet, mutabakat

| # | Adım | Beklenen |
|---|---|---|
| 6.1 | Şoför fotoğraf/PDF ekli mesaj gönderir | Ofiste görünür, dosya açılır |
| 6.2 | Zimmet teslim onayı (fotoğraflı) | Ofiste teslim tarihi görünür |
| 6.3 | Belgesi hatırlatma eşiği içinde dolan şoför | Hatırlatma bildirimi (sabah 08:30 işi) |

## Sonuç

Kalan her madde ya geçişten önce düzeltilir ya da geçiş günü şoförlere söylenecek bilinen sorun olarak `16_SOFOR_KULLANIM_KILAVUZU.md`'ye yazılır.
