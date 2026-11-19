# Ek 3 — Madde 4 + 5: PWA altyapısı ve sürücü uygulaması

> Ham doğrulama kaydı (2026-11-19). İki geçişli incelemeden çıkmıştır: ilk denetçi kodu okuyup bulgu yazdı, ikinci denetçi her bulguyu çürütmeye çalıştı. Metinlerdeki "önceki denetçi" ifadesi ilk geçişi kasteder. Ekranlar tarayıcıda denenmedi, test çalıştırılmadı. Özet ve plan için: [03_MUSTERI_TALEPLERI.md](../03_MUSTERI_TALEPLERI.md), [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md).

Büyüklük: S = 1 güne kadar, M = birkaç gün, L = 1–2 hafta, XL = daha büyük. Yollar depo köküne göredir.

## Özet tablo

| No | Durum | Büyüklük | Alt iddia |
|---|---|---|---|
| 4.1 | KISMİ | S | Web uygulama manifesti kurulabilir bir PWA için tamdır (ad, start_url, scope, display, PNG 192/512 ve maskable ikon). |
| 4.2 | KISMİ | M | Service worker uygulama kabuğunu önbellekler ve yeni sürümü güvenli biçimde devreye alır. |
| 4.3 | KISMİ | S | Uygulama Android Chrome'da kurulabilir (ana ekrana eklenir, tam ekran açılır). |
| 4.4 | KISMİ | S | Uygulama iOS Safari'de ana ekrana eklenip uygulama gibi çalışır (ikon, tam ekran, çentik/güvenli alan). |
| 4.5 | KISMİ | S | Düşük bağlantıda / çevrimdışı çalışma: sürücü işlemleri cihazda kuyruğa alınır, bağlantı gelince tekrarsız gönderilir. |
| 4.6 | KISMİ | S | Kamera/dosya girişi ve imza tuvali telefonda çalışır (teslim fotoğrafı, fiş, alıcı imzası). |
| 4.7 | EKSİK | L | Push bildirimi (uygulama kapalıyken bildirim) iOS ve Android'de çalışır. |
| 4.8 | KISMİ | S | Sürücü konumu uygulama üzerinden izlenir. |
| 4.9 | DOĞRULANAMADI | S | Üretim sunucusu PWA için doğru yapılandırılmıştır (HTTPS, sw.js önbelleksiz, .webmanifest MIME türü, CSP worker-src/manifest-src, kamera/konum izni). |
| 5.1 | KISMİ | S | PWA'yı yalnız şoförler kullanır; sürücü rolü yalnız sürücü alanına erişir. |
| 5.2 | KISMİ | M | Her şoför için sürücü hesabı kolayca açılır ve sürücü kartına bağlanır. |
| 5.3 | KISMİ | S | 75 sürücü hesabı plan kullanıcı sınırına takılmadan açılabilir. |
| 5.4 | KISMİ | S | Şoför kendi geçmiş seferlerini görür. |
| 5.5 | KISMİ | S | Şoför yeni planlanan gelecek seferlerini (tarih, güzergâh, araç, dorse) görür. |
| 5.6 | EKSİK | M | Şoför avans bakiyesini ve avans hareketlerini görür. |
| 5.7 | EKSİK | M | Şoför avans talebi girer (tutar + neden) ve talebin durumunu/nedenini görür; ofis onaylar. |
| 5.8 | EKSİK | L | Şoför sefer primini görür. |
| 5.9 | EKSİK | XL | Şoför maaş bilgisini (sabit maaş, bordro/ödeme) görür. |
| 5.10 | KISMİ | M | Harcırah sürücü tarafından görülür/takip edilir (ücret modeli: maaş + sefer primi + harcırah). |
| 5.11 | EKSİK | L | Şoför üzerindeki zimmet listesini görür (kendisine ve kullandığı araca zimmetli kalemler dahil). |
| 5.12 | KISMİ | M | Yeni sefer atandığında şoför haberdar olur. |
| 5.13 | KISMİ | M | Sürücü girişi (şifre politikası, 2FA, oturum süresi) telefonda kullanıma uygundur. |
| 5.14 | EKSİK | M | Sürücü uygulaması yabancı/çok dilli sürücüler için kullanılabilir. |
| 5.15 | KISMİ | M | Sürücü ekranları telefonda büyük dokunma hedefleri ve mobil düzenle kullanılabilir. |
| 5.16 | VAR | — | Mevcut sürücü işlevleri: sefer durum bildirimi, teslim tutanağı (imza + fotoğraf), sefer masrafı girişi ve ofis onayı. |
| 5.17 | EKSİK | M | Araç ile onu kullanan şoför arasında kalıcı eşleme vardır; araca zimmetlenen kalem teslim alan şoförün adına da kayıtlıdır (ürün sahibi kuralı). |

## Ayrıntı

### 4.1 — Web uygulama manifesti kurulabilir bir PWA için tamdır (ad, start_url, scope, display, PNG 192/512 ve maskable ikon).

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** PNG 192x192 ve 512x512 ikon yok, maskable ikon yok, id/description/orientation yok. Ad 'Blackrose'; müşteriye söylenen ürün adı ZTO TMS. Önceki denetçinin atladığı nokta: sw.js adı hash'siz dosyaları da (manifest.webmanifest, favicon.svg, ileride eklenecek ikon PNG'leri) 'önce önbellek' ile sunar; manifest ya da ikon değiştirildiğinde uygulamayı daha önce açmış cihazlar, sw.js içindeki önbellek adı (blackrose-shell-v1) değişmedikçe eski manifesti görmeye devam eder.

**Yapılacak:** public/ altına icon-192.png, icon-512.png, icon-maskable-512.png, apple-touch-icon-180.png; manifestte icons dizisi (any ve maskable ayrı girdiler), id, description, orientation 'portrait' (imza tuvali hatası için de yararlı), nihai ad. sw.js'te manifest ve ikonları 'önce ağ' yap ya da önbellek adını her sürümde değiştir. Backend işi yok.

**Bağımlılık:** Nihai marka adı ve logo kararı; yeni görsel tasarım çalışması.

**Kanıt:**
- frontend/public/manifest.webmanifest (name 'Blackrose Sürücü', short_name 'Blackrose', start_url '/driver', scope '/', display 'standalone'; tek ikon /favicon.svg sizes 'any' purpose 'any')
- frontend/public (yalnız favicon.svg, manifest.webmanifest, sw.js)
- frontend/index.html satır 8-9 (link rel=manifest; başlık 'Blackrose Nakliye')

### 4.2 — Service worker uygulama kabuğunu önbellekler ve yeni sürümü güvenli biçimde devreye alır.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Ön-önbellekleme yok. Önceki denetçinin eksik bıraktığı: ilk açılışta ana JS/CSS paketi service worker devralmadan ÖNCE indirildiği için önbelleğe hiç girmez; yalnız '/' ve devralmadan sonra istenen parçalar girer. Yani uygulamayı bir kez çevrimiçi açmış sürücünün ikinci açılışı çevrimdışıysa açılış tarayıcının HTTP önbelleğine kalır (garanti değil; iOS'ta kurulu uygulama Safari'den ayrı depolama kullandığı için ilk açılış yeniden sayılır). Çevrimiçiyken hiç açılmamış ekran çevrimdışı açılamaz. Önbellek adı sabit olduğundan eski sürüm dosyaları silinmez. Hash'siz dosyalar (manifest, favicon) kalıcı bayat kalır. 'Yeni sürüm var' bildirimi yok; skipWaiting + clients.claim açık sayfada eski HTML ile yeni parçaları karıştırabilir (vite:preloadError yeniden yüklemesi bunu kısmen toparlar). Tüm uygulama (ofis ekranları dahil) aynı önbelleğe girer.

**Yapılacak:** Derleme çıktısından üretilen dosya listesiyle ön-önbellekleme (vite-plugin-pwa injectManifest ya da derleme sonrası betik): en az giriş paketi + sürücü rotası parçaları install aşamasında. Önbellek adına derleme kimliği, eski önbelleğin activate'te silinmesi. Hash'siz dosyalar için önce-ağ. Bekleyen yeni service worker için sürücü kabuğunda 'Güncelle' bandı. Çevrimdışı soğuk açılışı gerçek Android ve iPhone'da (kurulu uygulama, uçak modu) test et.

**Kanıt:**
- frontend/public/sw.js (install: yalnız '/' önbelleğe alınır + skipWaiting; activate: adı farklı önbellekleri siler + clients.claim; navigate: önce ağ, hata olursa önbellekteki '/'; diğer GET: önce önbellek, yoksa ağdan alıp sakla)
- FE/main.tsx satır 39-41 (yalnız PROD'da register) ve satır 23-37 (vite:preloadError'da yeniden yükleme)
- FE/App.tsx satır 97-100 (sürücü sayfaları lazyPage ile ayrı parçalar)

### 4.3 — Uygulama Android Chrome'da kurulabilir (ana ekrana eklenir, tam ekran açılır).

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Chrome'un belgelenmiş otomatik kurulum ölçütü (192 + 512 px ikon) karşılanmıyor; tek SVG ikonun kabul edilip edilmediği birincil kaynakla doğrulanamadı. Kullanıcı menüden elle ekleyebilir ama ikon/açılış ekranı kalitesi ve tam ekran davranışı denenmedi. Uygulama içinde 'Kur' düğmesi yok. Hiçbir Android cihazda kurulum yapılmadı.

**Yapılacak:** 4.1 ikonları. Sürücü kabuğunda beforeinstallprompt yakalayan 'Ana ekrana ekle' düğmesi ve kurulu değilken görünen yönerge. Güncel Chrome'lu gerçek Android cihazda kurulum, açılış ekranı, maskable ikon kırpma, çevrimdışı açılış testi.

**Bağımlılık:** 4.1; HTTPS ile yayımlanmış ortam; test cihazı.

**Kanıt:**
- frontend/public/manifest.webmanifest (name, short_name, start_url, display standalone var; ikon yalnız SVG 'any')
- frontend/src içinde beforeinstallprompt / display-mode / standalone araması: sonuç yok
- docs/fazlar/FAZ_10_Mobil_Surucu_POD.md satır 3 ve 12 ('Gerçek telefon, ... ana ekrana ekleme ve HTTPS üzerinde çalışma' denenmedi)

### 4.4 — Uygulama iOS Safari'de ana ekrana eklenip uygulama gibi çalışır (ikon, tam ekran, çentik/güvenli alan).

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** apple-touch-icon yok ve manifestteki tek ikon SVG: iOS 26 öncesinde ana ekran ikonu varsayılan/sayfa görüntüsü olur. Güvenli alan ayarı yok. Kurulum yönergesi ekranı yok (iOS'ta kurulum istemi hiç yoktur; Paylaş menüsünden elle eklenir). Kurulu uygulamanın depolaması Safari'den ayrı: davet bağlantısı ve bildirim e-postalarındaki bağlantılar Safari'de açılır, sürücü kurulu uygulamada ayrıca giriş yapar; alt alan adı yoksa firma kodunu da elle yazar. Kodun kullandığı API'ler nedeniyle fiilî alt sınır yaklaşık iOS 15.4'tür (crypto.randomUUID yoksa hiçbir işlem kuyruğa giremez); desteklenen en eski sürüm tanımlı değil. Gerçek iPhone'da hiç denenmedi.

**Yapılacak:** index.html: apple-touch-icon (180 px PNG), apple-mobile-web-app-title, viewport-fit=cover. Sürücü kabuğunda env(safe-area-inset-*) ve 100dvh. Standalone değilken görünen 'Paylaş > Ana Ekrana Ekle' yönergesi (navigator.standalone / display-mode). crypto.randomUUID için yedek üretici ya da desteklenmeyen sürüm uyarısı. Gerçek iPhone'da kurulum, giriş, kamera, imza, çevrimdışı kuyruk, 7+ gün kullanılmadıktan sonra veri kalıcılığı testi.

**Bağımlılık:** 4.1; test için iPhone; desteklenecek en eski iOS sürümü kararı.

**Kanıt:**
- frontend/index.html (viewport 'width=device-width, initial-scale=1.0', theme-color, manifest; apple-touch-icon, apple-mobile-web-app-*, viewport-fit=cover yok)
- FE/pages/driver/DriverApp.tsx satır 142 (minHeight '100vh'); frontend/src içinde safe-area / viewport-fit araması boş
- FE/pages/driver/driverQueue.ts satır 74 (crypto.randomUUID), satır 164 (createImageBitmap); FE/api/client.ts satır 75-79 (navigator.locks)

### 4.5 — Düşük bağlantıda / çevrimdışı çalışma: sürücü işlemleri cihazda kuyruğa alınır, bağlantı gelince tekrarsız gönderilir.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Kuyruk ve sunucu tarafı tekilleştirme gerçekten uçtan uca var ve testli; ancak iddiayı 'tam' karşılamıyor: (1) Sıra başı tıkanması: kuyruğun başındaki işlem sürekli 5xx alırsa syncQueue her seferinde durur; bekleyen işlemi kaldırma ya da atlama yolu yok (kaldır düğmesi yalnız 4xx ile reddedilmiş işlemde), arkasındaki bütün işlemler süresiz bekler. (2) Çevrimdışı soğuk açılış service worker'ın ön-önbelleksiz yapısına bağlı (4.2); garanti değil. (3) Kalıcı depolama istenmiyor (navigator.storage.persist çağrısı yok); kuyruktaki imza/fotoğraf blob'ları depolama baskısında silinebilir, kuyruk boyutu sınırsız. (4) Zayıf bağlantıda oturum yenileme yanıtı kaybolursa oturum ailesi iptal olur (5.13); kuyruk cihazda kalır ama sürücü yeniden giriş yapana kadar hiçbir şey gönderilmez. (5) Masraf listesi çevrimdışı görünmez. (6) Gönderim yalnız uygulama açıkken; Background Sync yok (iOS'ta platformda da yok). (7) Yalnız masaüstü tarayıcıda denendi.

**Yapılacak:** offlineQueue.syncQueue: art arda N kez 5xx alan işlemi 'sorunlu' işaretleyip sıradaki bağımsız işlemlere geç ya da bekleyen işlem için de 'Kaldır/Atla' sun (sıra bağımlılığı yalnız aynı seferin durum olayları arasında). Sürücü kabuğu açılışında navigator.storage.persist(). Kuyruk boyutu/yaşı uyarısı. Masraf listesi için saveCache/readCache. Yeni işlem türleri (avans talebi, zimmet onayı) OpKind + sendOp + sunucuda aynı claim()/finish() ile eklenir. Gerçek cihazda uçak modu senaryosu.

**Bağımlılık:** 4.2 (çevrimdışı açılış), 5.13 (yenileme token toleransı)

**Kanıt:**
- FE/pages/driver/offlineQueue.ts (IndexedDB 'blackrose-driver'; syncQueue satır 115-139: geçici hatada durur ve sırayı korur; isRetryable satır 96-103: 5xx/408/429/401 ve ağ hatası)
- FE/pages/driver/driverQueue.ts (enqueue, sync, retry, discard, sendOp)
- FE/pages/driver/DriverApp.tsx satır 37-60 (sefer listesi önbelleği), 80-88 (online olayı + 60 sn), 182-211 (bekleyen işlemde yalnız 'Şimdi gönder'; 'Kaldır' yalnız reddedilmiş işlemde), 269-276 (masraf listesi önbelleksiz)

### 4.6 — Kamera/dosya girişi ve imza tuvali telefonda çalışır (teslim fotoğrafı, fiş, alıcı imzası).

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Kod uçtan uca yazılmış ve sunucu tarafı testli, ama 'telefonda çalışır' iddiası kanıtsız: fotoğraf yükleme arayüzü masaüstü tarayıcıda bile denenmemiş, parmakla imza ve kamera hiçbir cihazda denenmemiş. Koddan görülen hatalar: (a) tuval yalnız bir kez boyutlanır; telefon döndürülürse CSS genişliği değişir, tuvalin iç boyutu değişmez, çizim parmağın altından kayar; manifest yön kilitlemiyor. (b) devicePixelRatio ölçeği yok; imza yaklaşık 360x180 piksel çıkar. (c) Tuvalin beyaz zemini yalnız CSS'tir; PNG saydam zeminlidir. (d) pointercancel işlenmiyor. (e) capture özniteliği galeriden seçimi kapatır; önceden çekilmiş fiş eklenemez. (f) createImageBitmap ile küçültmede EXIF yönü cihazlar arasında denenmedi.

**Yapılacak:** SignaturePad: resize/orientationchange'de yeniden boyutlama (çizimi koruyarak), devicePixelRatio ölçeği, beyaz zemin doldurma, pointercancel; manifestte orientation 'portrait'. PhotoInput: 'Fotoğraf çek' ve 'Galeriden seç' ayrı seçenek. SignaturePad ve PhotoInput'u ortak dosyaya çıkar (zimmet teslim onayında yeniden kullanılacak). Gerçek Android ve iPhone'da imza, kamera, büyük fotoğraf, yatay/dikey testi.

**Bağımlılık:** Gerçek cihaz testi

**Kanıt:**
- FE/pages/driver/DriverTripPage.tsx PhotoInput satır 30-51 (input type=file accept='image/*' capture='environment'), SignaturePad satır 53-128 (tuval yalnız ilk yerleşimde offsetWidth/offsetHeight ile boyutlanır; pointer olayları; touchAction 'none'), PodDialog, ExpenseDialog
- FE/pages/driver/driverQueue.ts shrinkImage() satır 163-178
- BE/driverapp/web/DriverAppController.java POST /api/v1/driver/trips/{id}/pod ve /expenses (multipart)

### 4.7 — Push bildirimi (uygulama kapalıyken bildirim) iOS ve Android'de çalışır.

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Web Push altyapısı hiç yok: abonelik tablosu, VAPID anahtarı, gönderici servis, service worker push işleyicisi, izin isteme ekranı. SMS/WhatsApp gibi yedek kanal da yok.

**Yapılacak:** Tenant migration (sıradaki boş V numarası): push_subscription (user_id, endpoint, p256dh, auth, user_agent, created_at, son başarı/başarısızlık). Backend: VAPID anahtar ayarı, POST/DELETE /api/v1/driver/push-subscriptions, WebPush gönderici (Java web-push kütüphanesi; 404/410 dönen aboneliği sil), olay dinleyicileri (sefer atama/değişiklik/iptal, avans talebi kararı, masraf kararı, zimmet). Frontend: sw.js push + notificationclick (ilgili sürücü sayfasını aç), sürücü hesabında izin düğmesi (iOS'ta yalnız kurulu uygulamada, kullanıcı dokunuşuyla). Olay kaynağı için mevcut InstantMail/NotificationTopic deseni yeniden kullanılır.

**Bağımlılık:** 4.1–4.4 (iOS'ta push için ana ekrana kurulum ve iOS 16.4+ şart); HTTPS üretim ortamı; 5.12

**Kanıt:**
- frontend/public/sw.js (push ve notificationclick işleyicisi yok)
- frontend (src, public, index.html) içinde PushManager / Notification.requestPermission / showNotification araması: sonuç yok
- backend (pom.xml ve src/main) içinde webpush / vapid / firebase / fcm / sms / whatsapp araması: sonuç yok

### 4.8 — Sürücü konumu uygulama üzerinden izlenir.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Konum varsayılan kapalı ve sürücünün isteğine bağlı; yalnız uygulama açık ve öndeyken alınır. Telefon kilitliyken/arka planda konum PWA ile alınamaz (platform sınırı). Wake Lock kullanılmıyor. Sürekli takip araç takip cihazı entegrasyonundan gelmelidir.

**Yapılacak:** PWA içinde zorunlu iş yok. İsteğe bağlı: yoldayken ekranı açık tutan Wake Lock seçeneği. Sürekli izleme araç takip sağlayıcı entegrasyonu maddesinde.

**Bağımlılık:** Araç takip sağlayıcı entegrasyonu (ayrı madde); KVKK aydınlatma/rıza metni

**Kanıt:**
- FE/pages/driver/DriverApp.tsx satır 108-128 (yalnız LOADED/IN_TRANSIT iken, uygulama açıkken 5 dakikada bir; konum kuyruğa girmez)
- FE/pages/driver/driverQueue.ts satır 121-157 (locationEnabled varsayılan kapalı; getCurrentPosition 4 sn zaman aşımı)
- BE/driverapp/service/DriverAppService.java recordPosition() satır 275-299 (NO_ACTIVE_TRIP; GpsService.ingest)

### 4.9 — Üretim sunucusu PWA için doğru yapılandırılmıştır (HTTPS, sw.js önbelleksiz, .webmanifest MIME türü, CSP worker-src/manifest-src, kamera/konum izni).

**Durum:** DOĞRULANAMADI · **Büyüklük:** S

**Eksik / çekince:** Üretim IIS üzerinde; gerçek web.config depoda değil, sunucudaki durum koddan görülemez. Belgedeki örnek doğru uygulanmışsa PWA ölçütleri karşılanır. Ek risk: ters vekil arkasında FORWARD_HEADERS_STRATEGY ayarlanmadıysa giriş/yenileme hız sınırı tek IP'ye (vekil) uygulanır; 75 sürücünün ilk gün toplu girişinde dakikada 30 giriş sınırı herkesi birlikte kilitleyebilir. Giden e-posta engeli sürüyorsa sürücü daveti gönderilemez.

**Yapılacak:** Üretimdeki web.config'i depoya al ve nginx yapılandırmasıyla eşle. FORWARD_HEADERS_STRATEGY ve X-Forwarded-For'u doğrula. Canlı alan adında Chrome DevTools Application sekmesi ile manifest, service worker ve başlıkları denetle.

**Bağımlılık:** Üretim sunucusuna erişim (DA-0.5, DA-0.6, DA-0.12)

**Kanıt:**
- frontend/nginx/default.conf.template ve security-headers.conf (depodaki hazır yapılandırma nginx içindir)
- docs/URETIM_KURULUM.md satır 366-430 (IIS web.config örneği: .webmanifest mimeMap, sw.js ve index.html DisableCache, CSP, Permissions-Policy) — belgenin sonuna yapıştırılmış sohbet yanıtı; depoda web.config dosyası yok (Glob **/web.config boş)
- backend/src/main/resources/application.yml satır 3 (forward-headers-strategy varsayılan none), satır 100-103 (login 30/dk, refresh 300/dk)

### 5.1 — PWA'yı yalnız şoförler kullanır; sürücü rolü yalnız sürücü alanına erişir.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Sunucuda veri erişimi doğru kilitli (testli). Ancak: (a) sürücü /account ve /dashboard'da masaüstü kabuğunu görür; sürücüye özel hesap ekranı yok. (b) Manifest ve service worker bütün uygulamaya aittir, start_url '/driver' sabittir: uygulamayı kuran ofis kullanıcısı DRIVER_APP izni yoksa menüsüz 'yetkiniz yok' sayfasında kalır; PATRON (tüm izinler) menüde 'Sürücü' görür ve DRIVER_NOT_LINKED hatası alır. (c) Ofis kullanıcısının mobil kullanımını engelleyen ya da yönlendiren kural yok. (d) DRIVER rolü Roller ekranından düzenlenebilir; 'yalnız sürücü alanı' kod kuralı değil, tohum veridir.

**Yapılacak:** Sürücü alanında kendi hesap ekranı (/driver/account: şifre değiştir, çıkış, bildirim izni, dil) — AccountPage kartları yeniden kullanılır. Manifest start_url'ini '/' yap (LandingRedirect role göre yönlendirir) ya da sürücüye ayrı manifest (scope '/driver'). Yalnız DRIVER_APP izni olan kullanıcıyı AppShell rotalarından /driver'a yönlendir.

**Bağımlılık:** Ofis kullanıcılarının da mobil kullanıp kullanmayacağı kararı

**Kanıt:**
- MIG/tenant/V2__create_identity.sql satır 103, 134 (DRIVER rolü: landing '/driver', tek izin DRIVER_APP); satır 90, 94 (PATRON koddan tüm izinleri alır)
- BE/identity/domain/Role.java satır 63-65
- BE/driverapp/web/DriverAppController.java (tüm /api/v1/driver/* uçları hasAuthority('DRIVER_APP'))

### 5.2 — Her şoför için sürücü hesabı kolayca açılır ve sürücü kartına bağlanır.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** İki ayrı elle adım: Kullanıcılar ekranından Sürücü rolüyle e-posta daveti, sonra sürücü kartında e-posta yazarak bağlama (75 sürücü için 150 işlem). Önceki denetçinin atladığı: tohum rollerle sürücü hesabını yalnız PATRON açabilir (davet USER_MANAGE ister ve davet edenin DRIVER_APP iznine de sahip olması gerekir; Filo Yöneticisi yalnız var olan hesabı bağlayabilir). Her sürücünün kendine ait e-postası olmalı ve giden e-posta çalışmalı; telefon/kullanıcı adı ile giriş, yöneticinin geçici şifre vermesi, toplu hesap açma yok. Sürücü kartındaki telefon alanı kimlik doğrulamada kullanılmıyor.

**Yapılacak:** Sürücü kartında tek adımlı 'Uygulama hesabı aç': POST /api/v1/fleet/drivers/{id}/user/invite (FLEET_EDIT; UserService.invite + Driver.linkUser tek işlemde; DRIVER rolü sabit, bu akışta ensureActorHolds yalnız DRIVER rolüne izin verecek şekilde daraltılır). Toplu davet (seçili sürücüler ya da içe aktarma). E-postası olmayan sürücü için karar: kullanıcı adı/telefon + yöneticinin verdiği tek kullanımlık şifre (app_user'a login_name/phone, AuthService.login ve LoginPage, ilk girişte şifre değiştirme zorunluluğu, yöneticinin şifre sıfırlaması) — bu seçilirse büyüklük L olur; SMS OTP seçilirse SMS sağlayıcısı gerekir.

**Bağımlılık:** Giden e-postanın üretimde çalışması; sürücülerin e-postası olup olmadığı; hesapları hangi rolün açacağı; SMS sağlayıcısı (seçilirse)

**Kanıt:**
- BE/identity/service/UserService.java invite() satır 85-103 (planLimits.require; ensureActorHolds: davet eden, verdiği rolün tüm izinlerine sahip olmalı), ensureActorHolds satır 198-208
- BE/identity/web/IdentityAdminController.java satır 108-113 (davet USER_MANAGE ister; yöneticinin şifre belirleme/sıfırlama ucu yok)
- MIG/tenant/V2__create_identity.sql satır 106-136 (USER_MANAGE ve DRIVER_APP, PATRON dışında hiçbir tohum role birlikte verilmemiş)

### 5.3 — 75 sürücü hesabı plan kullanıcı sınırına takılmadan açılabilir.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Sürücü hesapları ofis kullanıcılarıyla aynı sayaca girer; davet edilmiş ama giriş yapmamış sürücü de sayılır. DENEME planında 11. kullanıcı PLAN_LIMIT_EXCEEDED alır. Ayrı sürücü lisansı yok. Aynı sayaç araçlarda dorseleri de sayar (75 araç + dorseler).

**Yapılacak:** En az: SaaS konsolundan bu müşteriye yeterli sınırlı plan tanımlanıp atanması (veri işi). Ürün kararı sürücüleri ayrı sayacaksa: admin plan tablosuna max_driver_users, SaasTypes.LimitedResource.DRIVER_USERS, PlanLimitService.count()'ta yalnız DRIVER rolü olanları ayrı sayma, UserService.invite'ta role göre sınır, Abonelik ekranında gösterim.

**Bağımlılık:** Fiyatlandırma kararı: sürücü hesabı lisansa sayılacak mı (DA-0.1)

**Kanıt:**
- BE/saas/service/PlanLimitService.java count() satır 84-101 (app_user: deleted=false ve status<>'DISABLED' — rol ayrımı yok; vehicle: deleted=false — dorse dahil), require() satır 48-62 (plan yoksa sınır yok)
- BE/identity/service/UserService.java satır 92, 132
- MIG/admin/V4__create_saas_billing.sql satır 79-82 (tek tohum plan DENEME: 10 kullanıcı, 25 araç, 200 sefer/ay)

### 5.4 — Şoför kendi geçmiş seferlerini görür.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Yalnız son 7 günde güncellenmiş ve hâlâ DELIVERED durumundaki seferler görünür; sefer faturalanınca (INVOICED) ya da kapanınca (CLOSED) listeden hemen çıkar, 7 günden eski sefer hiç görünmez. Süzgeç teslim tarihine değil updatedAt'e bakar. Tarih aralığı, sayfalama, geçmiş sekmesi yok; geçmiş seferde kazanç gösterilmez.

**Yapılacak:** Backend: GET /api/v1/driver/trips/history?from=&to=&page= (ShipmentLeg.driverId üzerinden DELIVERED, INVOICED, CLOSED; teslim tarihi POD'dan; sayfalı). Frontend: /driver/history (ay seçici, liste, salt-okunur detay), gezinmeye 'Geçmiş'. toTrip() eşlemesi yeniden kullanılır. Prim/harcırah hazır olduğunda satıra kazanç eklenir (5.8).

**Kanıt:**
- BE/driverapp/service/DriverAppService.java satır 65-67 (DELIVERED_VISIBLE 7 gün; ACTIVE = PLANNED, LOADED, IN_TRANSIT), trips() satır 129-141
- BE/shipment/repository/ShipmentRepositories.java satır 77-90 visibleToDriver (status in :active or (status = DELIVERED and updatedAt >= :since))
- BE/shipment/domain/ShipmentTypes.java satır 7-16

### 5.5 — Şoför yeni planlanan gelecek seferlerini (tarih, güzergâh, araç, dorse) görür.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** PLANNED seferler tarih, güzergâh ve çekici plakasıyla görünür. Eksikler: dorse plakası yanıtta ve ekranda yok; yükleme/boşaltma adresi, sefer notu ve gönderici talimatı modelde olduğu hâlde gösterilmiyor; irtibat telefonu alanı modelde de yok. Önceki denetçinin atladığı: sefer QUOTED başlar ve sürücü bu durumda atanabilir, ama sürücü listesi QUOTED'ı içermez — atanmış sürücü, ofis seferi elle PLANNED'a geçirene kadar planı görmez. PLANNED seferde etap yeniden atanırsa sefer sürücünün listesinden sessizce kaybolur. Aktif ve gelecek seferler tek listede; takvim/'yaklaşan' ayrımı yok.

**Yapılacak:** TripLeg'e trailerPlate (toTrip'te vehiclesById üzerinden); TripResponse'a adresler, not, gönderici talimatı; irtibat telefonu için Shipment'a alan (DA-1.1 sefer düzenleme ile). Karar: atanmış QUOTED seferi 'taslak plan' olarak gösterme. types.ts + DriverTripPage; liste için 'Bugün / Yaklaşan' gruplaması; adres için harita bağlantısı.

**Bağımlılık:** QUOTED seferin sürücüye gösterilip gösterilmeyeceği kararı

**Kanıt:**
- BE/driverapp/service/DriverAppService.java toTrip() satır 301-333 (yalnız çekici plakası; leg.getTrailerId() kullanılmıyor)
- BE/driverapp/web/DriverAppDtos.java TripResponse/TripLeg satır 25-44
- BE/shipment/domain/ShipmentLeg.java satır 32 (trailerId)

### 5.6 — Şoför avans bakiyesini ve avans hareketlerini görür.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Avans yalnız ofis tarafından verilebiliyor ve genel ödeme kaydı olarak sürücü carisine yazılıyor; sürücünün bakiyesini ya da hareketlerini göreceği uç ve ekran yok. Avans ayrı bir tür olarak işaretlenmediği için 'avans hareketleri' cari hareketlerinden ayırt edilemiyor.

**Yapılacak:** Backend: GET /api/v1/driver/account (DRIVER_APP; currentDriver deseni): Driver.accountId için bakiye (şirket ve para birimi kırılımlı; saklı bakiye yok, ekstre sorgusundan) + sayfalı hareketler (tarih, açıklama, borç/alacak, tür: avans, masraf, harcırah, prim, maaş). Yalnız okuma; tek finans motoru kuralı korunur. Avansı ayırt etmek için DriverAdvanceService'in oluşturduğu kayda source_type='DRIVER_ADVANCE' (5.7'deki talep tablosuyla bağ). Frontend: sürücüde bakiye kartı + hareket listesi, çevrimdışı önbellek. Yanıtta diğer cari bilgileri sızdırılmaz.

**Bağımlılık:** Çok şirketli yapıda sürücünün hangi şirket bakiyesini göreceği kararı; 5.7

**Kanıt:**
- BE/driverapp/web/DriverAppController.java (sürücü uçları: trips, events, pod, expenses, positions — bakiye/avans ucu yok)
- BE/fleet/service/DriverAdvanceService.java giveAdvance() satır 40-74 (SettlementService ile sürücü carisine ödeme; ayrı avans kaydı ya da türü yok, açıklama 'Sürücü avansı')
- BE/fleet/web/FleetController.java satır 163-172 (POST /drivers/{id}/advances, FLEET_EDIT; listeleme ucu yok)

### 5.7 — Şoför avans talebi girer (tutar + neden) ve talebin durumunu/nedenini görür; ofis onaylar.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Avans talebi kavramı yok: tablo, servis, sürücü ucu, ofis onay ekranı, bildirim yazılmamış. Mevcut masraf akışı sefere bağlı olmayı zorunlu kılar; avans talebi için kullanılamaz.

**Yapılacak:** Tenant migration (sıradaki boş V numarası): driver_advance_request (id, driver_id, company_id + bileşik FK, shipment_id null, amount, currency, reason zorunlu, status PENDING/APPROVED/REJECTED/PAID, review_note, reviewed_by, settlement_id, denetim kolonları). Backend: sürücü POST/GET /api/v1/driver/advance-requests (clientId ile tekilleştirme: claim()/finish()); ofis GET /api/v1/fleet/advance-requests, POST .../{id}/approve (kasa/banka, şirket ve iş yeri seçimiyle DriverAdvanceService.giveAdvance; idempotency anahtarı talep kimliği; settlement_id bağlanır), .../{id}/reject (not zorunlu). Bildirim: yeni NotificationTopic, ExpenseDecisionNotifier deseni (+ push hazırsa). Frontend: sürücüde talep formu (tutar, para birimi, neden, isteğe bağlı sefer) + talep listesi (durum, ret nedeni, ödeme tarihi); ofiste onay sayfası (DriverExpenseReviewPage şablonu). Çevrimdışı kuyruğa yeni OpKind. Testlerle birlikte M'nin üst sınırı.

**Bağımlılık:** Onay yetkisi kimde (filo/finans), talep limiti, hangi şirket/kasadan ödeneceği; 5.6

**Kanıt:**
- MIG/tenant/V13__create_driver_app.sql (yalnız driver_client_op, driver_event, driver_expense)
- BE/driverapp/web/DriverAppController.java (avans talebi ucu yok)
- FE/pages/fleet/DriversPage.tsx satır 160-210 AdvanceDialog (yalnız ofisin doğrudan avans vermesi)

### 5.8 — Şoför sefer primini görür.

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Sefer primi için kural tanımı, hesaplama, kayıt ve gösterim yok.

**Yapılacak:** Tenant migration: trip_bonus_rule (şirket, kapsam: güzergâh/mesafe/sefer türü/araç türü, sabit tutar ya da km başı oran, geçerlilik) ve driver_trip_earning (driver_id, shipment_id, leg_id, tür PRIM/HARCIRAH, tutar, para birimi, durum HESAPLANDI/ONAYLANDI/BORDROYA_ALINDI, kaynak kural, company_id). Servis: teslim/kapanışta hesaplayan TripEarningService; onayda sürücü carisine alacak yalnız LedgerService ile (source_type/source_id). Uçlar: ofis kural tanımı + hakediş listesi/onay; sürücü GET /api/v1/driver/earnings?period=. Ekranlar: ofiste prim kuralları ve hakediş onayı; sürücüde 'Kazançlarım'.

**Bağımlılık:** Prim hesaplama kuralının müşteriden alınması; Faz 12.9 personel/bordro tasarımı

**Kanıt:**
- backend/src/main içinde payroll|bordro|salary|bonus|prim|hakediş|earning araması: shipment, fleet, reporting, identity, notification paketlerinde prim/hakediş kodu yok (eşleşmeler yalnız personel carisi açıklamaları)
- BE/shipment/domain/ShipmentTypes.java satır 39-46 CostKind (prim türü yok)
- docs/devreye-alma/01_FAZ_DENETIM_RAPORU.md satır 47, 80

### 5.9 — Şoför maaş bilgisini (sabit maaş, bordro/ödeme) görür.

**Durum:** EKSİK · **Büyüklük:** XL

**Eksik / çekince:** Personel kartı, ücret tanımı, bordro, maaş tahakkuku/ödemesi yok; sürücüye gösterilecek maaş verisi sistemde üretilmiyor.

**Yapılacak:** Faz 12.9: personel (driver ile bağlı), ücret tanımı (sabit maaş, geçerlilik), aylık bordro (maaş + sefer primi + harcırah − avans kesintisi; yasal kurallara göre), tahakkuk LedgerService, ödeme FundLedgerService; company_id + bileşik FK. Sürücü tarafı: GET /api/v1/driver/payslips ve /{period}, 'Maaşım' ekranı ve PDF pusula. Bordro hazır olduktan sonra yalnız gösterim kısmı M büyüklüğündedir.

**Bağımlılık:** Faz 12.9; ücret modeli ayrıntıları (net/brüt, kesintiler); 5.8

**Kanıt:**
- BE/fleet/domain/Driver.java (maaş, işe giriş, TCKN alanı yok)
- MIG/tenant/V6__create_fleet.sql satır 24-38 (driver tablosu)
- FE/zto/finans/navItems.ts satır 146-155 (personel öğesi step '12.9', implemented: false)

### 5.10 — Harcırah sürücü tarafından görülür/takip edilir (ücret modeli: maaş + sefer primi + harcırah).

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Harcırah yalnız sürücünün elle girdiği, sefere bağlı bir masraf türüdür; otomatik harcırah hesabı, sefer planlanırken 'bu seferin harcırahı' gösterimi, dönem toplamı yok. Ek: masraf düğmesi sefer DELIVERED olunca gizlenir (teslimden sonra harcırah/dönüş masrafı girilemez); sefere bağlı olmayan masraf girilemez; liste son 30 kayıt; cariye yansıma sefer kapanışına bağlı.

**Yapılacak:** 5.8'deki driver_trip_earning yapısına HARCIRAH türü: harcırah tarifesi (güzergâh/gün/yurt içi-dışı, para birimi), sefer atamasında otomatik hesap, sürücü sefer kartında ve 'Kazançlarım'da gösterim. Mevcut PER_DIEM masraf girişi istisna/ek talep olarak kalır; teslimden sonra belirli süre masraf girişine izin (nextActions + sunucu kuralı).

**Bağımlılık:** Harcırah tarifesi kuralı (müşteri); 5.8 ile ortak altyapı

**Kanıt:**
- FE/pages/driver/DriverTripPage.tsx satır 26 (EXPENSE_KINDS içinde PER_DIEM), ExpenseDialog
- FE/pages/driver/offlineQueue.ts satır 159-168 nextActions (expense: status !== 'DELIVERED')
- BE/driverapp/service/DriverAppService.java addExpense() satır 221-267, myExpenses() satır 269-272 (son 30 kayıt)

### 5.11 — Şoför üzerindeki zimmet listesini görür (kendisine ve kullandığı araca zimmetli kalemler dahil).

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Zimmet modülü hiç yok: kalem tanımı, araca/sürücüye zimmet, teslim-iade kaydı, ofis ekranı, sürücü ekranı. Ürün sahibi kuralı (araca zimmetlenen kalem teslim alan şoförün adına da kayıtlı) için gereken kalıcı araç–sürücü eşlemesi de yok (5.17).

**Yapılacak:** Tenant migration: custody_item (kod, ad, kategori, seri no, değer, şirket, durum), custody_assignment (item_id, vehicle_id null, driver_id — araca zimmette teslim alan sürücü zorunlu; verilme/iade tarihi, teslim eden, durum, imza dosyası, not; geçmiş korunur, silme yerine iade/devir kaydı). Servis: CustodyService (ata, devret — araç sürücüsü değişince devir tutanağı, iade, kayıp/hasar). Uçlar: ofis /api/v1/fleet/custody-items, /custody-assignments; sürücü GET /api/v1/driver/custody (kendi adına + teslim aldığı araca zimmetli kalemler), POST .../{id}/acknowledge (imzayla teslim aldım; çevrimdışı kuyruk). Ekranlar: ofiste zimmet tanımı, araç ve sürücü kartında zimmet bölümü, tutanak PDF; sürücüde 'Zimmetlerim'. İmza için SignaturePad, dosya için FileService yeniden kullanılır.

**Bağımlılık:** 5.17 (kalıcı araç–sürücü eşlemesi); araç sürücüsü değişince devir kuralı; zimmet kalemi türleri

**Kanıt:**
- backend/src/main içinde zimmet|custody|demirbaş|equipment|handover araması: yalnız çek emanet kasası (MIG/tenant/V37__instrument_extensions.sql ve finance paketi) eşleşiyor; varlık zimmeti yok
- MIG/tenant/V6__create_fleet.sql (vehicle, driver, compliance_document, vehicle_expense, resource_block — zimmet tablosu yok)
- MIG/tenant/V40__expense.sql satır 86-92 (context_type 'DRIVER' yalnız masrafın sürücüye bağlanmasıdır; zimmet değil)

### 5.12 — Yeni sefer atandığında şoför haberdar olur.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Bildirim yalnız uygulama açık ve öndeyken 60 saniyelik yoklamayla, uygulama içi bantla gelir; uygulama kapalı ya da arka plandayken sürücü hiçbir kanaldan haberdar olmaz (push, SMS, e-posta yok). Bant ilk açılışta gösterilmez. İptal, araç/saat değişikliği, atamanın kaldırılması bildirilmez. Sefer sürücüye ancak PLANNED olunca göründüğü için 'atandı' anı ile 'gördü' anı arasında ofisin elle durum değiştirmesi de vardır. Sürücünün 'gördüm/kabul ettim' onayı yok.

**Yapılacak:** DispatchService atama/çıkarma ve ShipmentService PLANNED geçişi/iptalinde olay yayımla (DriverAssignmentEvent); dinleyici: 4.7 Web Push + yedek olarak bağlı hesaba e-posta (InstantMail, yeni NotificationTopic.DRIVER_ASSIGNMENT). İstemcide 'görülmemiş sefer' işaretini IndexedDB'de tut; sürücüden 'gördüm' onayı ve ofiste görüldü bilgisi (isteğe bağlı).

**Bağımlılık:** 4.7 (push); SMS istenirse SMS sağlayıcısı

**Kanıt:**
- FE/pages/driver/DriverApp.tsx satır 33, 40-45 (refetchInterval 60 sn; arka planda yenileme ayarı yok), satır 71-72, 96-106 (bilinen kimlikler yalnız bellekte; yeni kimlik görülünce 'driver.newTrip' bandı)
- BE/shipment/service/DispatchService.java assign() satır 142-165 (yalnız sefer geçmişine not; olay/bildirim yok)
- BE/shipment/service/ShipmentService.java changeStatus() satır 179-214 (bildirim yalnız müşteriye, IN_TRANSIT ve DELIVERED'da)

### 5.13 — Sürücü girişi (şifre politikası, 2FA, oturum süresi) telefonda kullanıma uygundur.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** 30 gün kayan oturum ve çevrimdışı açılışa dayanıklılık telefon için uygun. Zayıf yanlar: (a) giriş e-posta + en az 10 karakterli şifre; telefon numarası, PIN, passkey yok. (b) Şifre sıfırlama yalnız e-postayla, bağlantı 1 saat. (c) Yenileme token'ı rotasyonunda tolerans yok ve erişim token'ı bellekte olduğundan her açılışta yenileme yapılır: sunucu token'ı yenileyip yanıt telefona ulaşmazsa (zayıf bağlantı, tünel, istek sürerken uygulamanın arka plana alınması) sonraki denemede eski çerez 'yeniden kullanım' sayılır, oturum ailesi iptal edilir ve sürücü çıkış yapmış olur — koddan çıkan risk, sahada ölçülmedi. (d) 2FA isteğe bağlı; sürücü için kural yok. (e) Alt alan adı kullanılmıyorsa sürücü firma kodunu da yazar. (f) 30 gün açmayan sürücü yeniden giriş yapar ve şifresini unutmuşsa e-postaya muhtaçtır. (g) Hız sınırı IP başına; vekil ayarına göre tüm kullanıcılara ortak uygulanabilir (4.9).

**Yapılacak:** RefreshTokenService.rotate'e kısa tolerans: son N saniye içinde döndürülmüş token tekrar gelirse aileyi iptal etmeden yeni token ver (önceki token'a 'değiştirildiği an' kolonu). Sürücü girişi kararı: telefon/kullanıcı adı + yöneticinin verdiği şifre (5.2) ve/veya WebAuthn passkey. Yöneticinin sürücü şifresini sıfırlaması (IdentityAdminController'a uç + ekran). Rol bazlı daha uzun refresh süresi isteğe bağlı.

**Bağımlılık:** 5.2'deki giriş yöntemi kararı

**Kanıt:**
- BE/identity/service/PasswordPolicy.java (en az 10 karakter, harf + rakam)
- backend/src/main/resources/application.yml satır 89-91 (access 15 dk, refresh 30 gün)
- BE/identity/service/RefreshTokenService.java rotate() satır 52-77 (iptal edilmiş token gelirse revokeFamily; tolerans penceresi yok)

### 5.14 — Sürücü uygulaması yabancı/çok dilli sürücüler için kullanılabilir.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Arayüz yalnız Türkçe; dil seçimi ve kullanıcıya özgü dil tercihi yok. Sunucu hata iletileri Türkçe metin olarak döner ve kuyruk hatasında doğrudan gösterilir. Müşteri metninde çok dil açıkça istenmiyor; gereksinim müşteri sürücü profiline bağlı.

**Yapılacak:** i18n altyapısı hazır (react-i18next, anahtar tabanlı): driver.* ve ortak anahtarlar için ek dil dosyaları, sürücü hesabında dil seçimi (app_user.locale ya da yerel tercih), sunucu hatalarını koda göre istemcide çevirme (ApiError.body.code), sabit Türkçe metinlerin anahtara taşınması. Sağdan sola dil istenirse MUI RTL.

**Bağımlılık:** Hangi dillerin gerektiği (müşteri sürücü profili)

**Kanıt:**
- FE/i18n.ts (lng 'tr', fallbackLng 'tr', resources { tr })
- FE/locales (yalnız tr klasörü)
- BE/driverapp/service/DriverAppService.java satır 72-77 (EVENT_LABELS) ve hata iletileri sabit Türkçe

### 5.15 — Sürücü ekranları telefonda büyük dokunma hedefleri ve mobil düzenle kullanılabilir.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Ana işlem düğmeleri yeterince büyük. Eksikler: alt gezinme çubuğu yok (iki metin düğmesi üstte), 'Çıkış' üst çubukta ve onaysız, geri düğmesi küçük, güvenli alan boşlukları yok, karanlık tema yok, sürücüye özel hesap ekranı yok. Telefon genişliğinde görsel doğrulama hiç yapılmadı. Yeni görsel tasarım uygulanmamış.

**Yapılacak:** Sürücü kabuğunu yeni tasarımla yeniden düzenle: alt gezinme (Seferler, Kazanç/Avans, Zimmet, Masraf, Hesap), çıkışı Hesap ekranına taşı ve onay iste (bekleyen işlem varsa uyar), safe-area boşlukları, büyük durum kartları. Yeni ekranlar (5.4, 5.6–5.11) bu kabuğa eklenir.

**Bağımlılık:** Frontend tasarım planlaması (ürün sahibi: örnekler içinden seçim)

**Kanıt:**
- FE/pages/driver/DriverTripPage.tsx satır 25 (TOUCH minHeight 56), fullScreen diyaloglar, inputMode 'decimal', satır 371-373 (geri düğmesi standart boy)
- FE/pages/driver/DriverApp.tsx satır 35 (ACTIVE_TOUCH 48), satır 133-139 ve 163-165 (çıkış onaysız; sefer önbelleğini siler), satır 167 (maxWidth 640), satır 213-229 (konum kartı her sayfanın altında)
- docs/fazlar/FAZ_10_Mobil_Surucu_POD.md satır 12 ('telefon genişliği görsel olarak da doğrulanmadı')

### 5.16 — Mevcut sürücü işlevleri: sefer durum bildirimi, teslim tutanağı (imza + fotoğraf), sefer masrafı girişi ve ofis onayı.

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Kod düzeyinde uçtan uca var ve entegrasyon testli; yetki, profil ya da plan koşulu engellemiyor. Çekinceler: gerçek telefonda hiç denenmedi (4.6); durum etap bazlı değil sefer bazlıdır (çok etaplı seferde etaptaki her sürücü durumu değiştirebilir); masraf yalnız teslimden önce ve bir sefere bağlı girilebilir; sürücü yalnız ofisin PLANNED'a geçirdiği seferde işlem yapabilir; kapanmış sefere masraf onaylanamaz.

**Kanıt:**
- BE/driverapp/web/DriverAppController.java (GET /api/v1/driver/trips; POST /trips/{id}/events, /pod, /expenses; GET /driver/expenses; POST /driver/positions; ofis: GET /api/v1/shipment/driver-expenses, POST .../approve, .../reject)
- BE/driverapp/service/DriverAppService.java recordEvent(), deliver(), addExpense()
- FE/pages/driver/DriverTripPage.tsx satır 408-459; FE/pages/driver/driverQueue.ts sendOp() satır 11-34 (uçları çağırır)

### 5.17 — Araç ile onu kullanan şoför arasında kalıcı eşleme vardır; araca zimmetlenen kalem teslim alan şoförün adına da kayıtlıdır (ürün sahibi kuralı).

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Kalıcı araç–sürücü eşlemesi yok; sürücü uygulaması 'aracım' bilgisini gösteremez, araca zimmetli kalemin hangi sürücünün adına da kayıtlı olduğu türetilemez. Önceki denetçi bunu 5.11'in bağımlılığı olarak andı; ürün sahibi kuralı olduğu için ayrı alt iddia yapıldı.

**Yapılacak:** Tenant migration: vehicle_driver_assignment (vehicle_id, driver_id, başlangıç, bitiş null, not; aynı anda araç başına tek açık kayıt) ve çekici–dorse için benzeri. Servis: atama/devir (devirde açık zimmetler için devir tutanağı tetikler — 5.11). Uçlar: ofis araç ve sürücü kartında 'kullanan sürücü' bölümü; DispatchService.candidates'te varsayılan sürücü/dorse önerisi; sürücü GET /api/v1/driver/vehicle (aracım, plaka, dorse, belge bitişleri).

**Bağımlılık:** DA-1.4 ile aynı iş; sürücü değişiminde zimmet devri kuralı

**Kanıt:**
- MIG/tenant/V6__create_fleet.sql satır 1-21 (vehicle tablosunda sürücü alanı yok)
- backend/src/main içinde driver_vehicle|vehicle_driver|default_driver|assigned_driver|default_trailer araması: sonuç yok
- BE/shipment/domain/ShipmentLeg.java satır 31-33 (araç–dorse–sürücü ilişkisi yalnız sefer etabında)

## Açık sorular

- Sürücülerin kişisel e-posta adresi var mı? Yoksa giriş telefon numarası/kullanıcı adı + yöneticinin verdiği şifreyle mi, SMS koduyla mı olacak (sistemde SMS sağlayıcısı yok)?
- Sürücü hesaplarını kim açacak? Bugün tohum rollerle yalnız Patron açabiliyor; Filo Yöneticisine bu yetki verilsin mi?
- Sürücü hesapları plan kullanıcı sınırına ve fiyatına dahil mi, yoksa ayrı sürücü lisansı mı tanımlanacak? Bu müşteriye hangi plan atanacak (araç sayacı dorseleri de sayıyor)?
- Sürücülerin telefon dağılımı nedir (iOS/Android oranı, en eski iOS ve Android sürümü)? Desteklenecek en eski sürüm ne olacak (kod bugün yaklaşık iOS 15.4, push için 16.4 ister)? Test için gerçek cihaz sağlanabilir mi?
- Sürücüler kendi telefonlarını mı kullanacak, firma telefonu ya da ortak cihaz mı?
- Uygulama kapalıyken yeni sefer bildirimi şart mı? Şartsa iOS kullanan sürücülerin uygulamayı ana ekrana kurması zorunlu olur; yedek olarak SMS/WhatsApp istenir mi?
- Atanmış ama henüz 'Planlandı' durumuna geçirilmemiş (teklif aşamasındaki) sefer sürücüye taslak plan olarak gösterilsin mi? Sürücüden 'gördüm/kabul ettim' onayı istenecek mi?
- Sürücü gelecek seferde neleri görmeli: yükleme/boşaltma adresi, irtibat kişisi ve telefonu, sefer notu, dorse? Müşteri ve fiyat bilgisi gizli kalmaya devam mı?
- Geçmiş seferler ne kadar geriye gösterilecek ve geçmiş seferde kazanç (prim/harcırah) tutarı sürücüye gösterilecek mi?
- Sefer primi nasıl hesaplanıyor: sefer başı sabit, km başı, güzergâh tarifesi, ciro yüzdesi, elle? Ne zaman hak edilir (teslimde mi, kapanışta mı) ve kim onaylar?
- Harcırah kuralı nedir: gün başı, sefer başı, yurt içi/yurt dışı ayrımı, para birimi? Sefer öncesi mi verilir (avans gibi) yoksa maaşla mı ödenir? Sürücü teslimden sonra ya da sefere bağlı olmayan masraf girebilmeli mi?
- Maaş bilgisinde sürücü neyi görecek: yalnız net ödenen tutar ve ödeme tarihi mi, tam bordro pusulası mı? Bordro bu sistemde mi hesaplanacak, dışarıdan mı aktarılacak?
- Avans talebini kim onaylar (filo yöneticisi, operasyon, finans)? Talep limiti, sefere bağlama zorunluluğu, hangi şirket/kasadan ödeneceği kuralı nedir? Avans maaştan mı primden mi mahsup edilir?
- Çok şirketli yapıda sürücü hangi şirketin personelidir ve uygulamada bakiyesini şirket kırılımlı mı tek toplam mı görecek?
- Zimmet kalemleri nelerdir (yakıt kartı, HGS/OGS, telefon, takograf kartı, stepne, yangın tüpü, branda, palet, evrak)? Sürücü zimmeti uygulamada imzayla onaylayacak mı, yalnız görecek mi?
- Araç sürücüsü değiştiğinde araca zimmetli kalemler yeni sürücüye otomatik mi devredilir, imzalı devir tutanağı mı istenir? Bir aracı iki sürücü dönüşümlü kullanıyorsa zimmet kimin adına yazılır?
- Kalıcı araç–sürücü eşlemesi (DA-1.4) sürücü uygulaması işlerinden önce mi yazılacak? Zimmet ve 'aracım' görünümü buna bağlı.
- Ofis kullanıcıları (planlama, patron) da telefondan PWA olarak kullanacak mı? 'Yalnız şoförler' ifadesi ofis ekranlarının mobilde kurulmasını engellemeyi mi kastediyor?
- Üretimde firma alt alan adı kullanılıyor mu? Kullanılmıyorsa sürücü her girişte firma kodunu da yazacak; kabul edilebilir mi?
- Sürücüler için 2FA kapalı mı kalacak; oturum süresi 30 gün yeterli mi?
- Yabancı uyruklu sürücü var mı; hangi diller gerekli?
- Ürün adı ve ikon ne olacak (ZTO TMS / Blackrose)? Ana ekran adı ve logosu yeni görsel tasarımla birlikte mi belirlenecek?
- Sürücü konumu için KVKK aydınlatma/açık rıza metnini kim hazırlayacak; konum paylaşımı sürücünün isteğine mi bağlı kalacak, teslimde fotoğraf ve konum zorunlu olacak mı?
- Üretimde giden e-posta engeli çözüldü mü ve ters vekil başlıkları (X-Forwarded-For, FORWARD_HEADERS_STRATEGY) ayarlı mı? Sürücü daveti ve toplu giriş bunlara bağlı.

## İkinci geçişte değişenler

- **4.5:** VAR → KISMI. Kuyruk ve sunucu tarafı tekilleştirme uçtan uca var ve testli, ancak iddiayı tam karşılamıyor: offlineQueue.syncQueue geçici hatada durur ve DriverApp.tsx bekleyen işlem için yalnız 'Şimdi gönder' sunar, bu yüzden sürekli 5xx alan ilk işlem arkasındaki bütün işlemleri süresiz tıkar; kalıcı depolama istenmiyor; çevrimdışı soğuk açılış service worker'ın ön-önbelleksiz yapısına bağlı; zayıf bağlantıda yenileme token'ı yeniden kullanım sayılıp oturum düşebilir; yalnız masaüstü tarayıcıda denenmiş (FAZ_10 notu: iOS IndexedDB denenmedi). Önceki denetçi bu eksiklerin bir kısmını kendi gap alanında saydığı hâlde VAR ve iş büyüklüğü YOK demişti.
- **4.6:** VAR → KISMI. 'Telefonda çalışır' iddiası kanıtsız: FAZ_10 Uygulama Notu gerçek telefon, parmakla imza ve kameranın denenmediğini, fotoğraf yükleme arayüzünün tarayıcıda bile denenmediğini yazıyor. Kodda somut hata var: SignaturePad tuvali yalnız ilk yerleşimde boyutlanıyor ve manifest yön kilitlemiyor; ekran dönünce çizim koordinatı kayar. Ayrıca devicePixelRatio ölçeği ve beyaz zemin yok, capture özniteliği galeriden seçimi kapatıyor. Önceki denetçi geliştirme gereği (S) yazdığı hâlde durumu VAR bırakmıştı.

## Denetçi notları

ÖZET: Önceki denetçinin bulguları büyük ölçüde kodla doğrulandı; verdiği dosya/satır kanıtlarının açtıklarımın hepsi doğru çıktı. İki durum düzeltildi (4.5 ve 4.6: VAR → KISMI), bir alt iddia eklendi (5.17), birkaç KISMI/EKSIK maddede eksik listesi genişletildi. EKSIK denen maddeler (avans görüntüleme/talep, prim, maaş, zimmet, push, çok dil) Türkçe ve İngilizce eşanlamlılarla backend, migration ve frontend'de arandı; başka adla ya da modülde karşılığı bulunmadı.

ÖNCEKİ DENETÇİNİN ATLADIKLARI
- Sürücü hesabını tohum rollerle yalnız PATRON açabilir: davet USER_MANAGE ister ve UserService.ensureActorHolds davet edenin DRIVER_APP iznine de sahip olmasını şart koşar; Filo Yöneticisi yalnız var olan hesabı sürücü kartına bağlayabilir.
- Yeni sefer QUOTED başlar ve bu durumda sürücü atanabilir, ama sürücü listesi QUOTED'ı içermez: sürücü planı ancak ofis seferi elle PLANNED'a geçirince görür.
- Service worker ilk açılışta ana JS/CSS paketini önbelleğe almaz (devralmadan önce indirilir); hash'siz dosyaları (manifest, ikon) 'önce önbellek' ile sunduğu için ikon/manifest güncellemesi eski cihazlara ulaşmaz.
- Çevrimdışı kuyrukta sıra başı tıkanması: sürekli 5xx alan ilk işlem arkasındaki her şeyi durdurur; bekleyen işlemi kaldırma yolu yok. Kalıcı depolama istenmiyor.
- İmza tuvali ekran dönünce bozulur (tek seferlik boyutlama, manifest yön kilitlemiyor); FAZ_10 notuna göre fotoğraf yükleme arayüzü masaüstü tarayıcıda bile denenmedi.
- Masraf düğmesi sefer DELIVERED olunca gizlenir; teslimden sonra ya da sefere bağlı olmayan masraf/harcırah girilemez.
- Sefer modelinde adres, not ve gönderici talimatı var ama sürücüye verilmiyor; irtibat telefonu alanı modelde yok.
- Giriş/yenileme hız sınırı request.getRemoteAddr() ile; FORWARD_HEADERS_STRATEGY varsayılan 'none' olduğundan ters vekil arkasında sınır tüm kullanıcılara ortak uygulanabilir (üretim ayarı koddan görülemiyor).
- Plan araç sayacı dorseleri de sayar.

MİMARİ GÖZLEMLER / YENİDEN KULLANILABİLECEKLER
- Sürücü uçları tek controller'da (driverapp/web/DriverAppController.java), DRIVER_APP izni + currentDriver() ile 'yalnız kendi verisi' deseni; yeni salt-okunur uçlar (hesap, kazanç, zimmet, geçmiş, aracım) aynı desenle eklenir.
- Sürücünün personel carisi var (Driver.accountId); avans (DriverAdvanceService → SettlementService) ve onaylı masraf (TripFinanceService) bu cariye yazılıyor. Bakiye gösterimi yeni tablo gerektirmez; tek finans motoru kuralı korunur. Driver'da şirket alanı yok; çok şirketli yapıda sürücünün hangi şirketin personeli olduğu modelde tanımsız.
- Çevrimdışı kuyruk (offlineQueue.ts + driver_client_op) genel amaçlı; avans talebi ve zimmet onayı için OpKind eklenerek kullanılır.
- Masraf onay akışı (DriverExpenseReviewService + DriverExpenseReviewPage + ExpenseDecisionNotifier) avans talebi onayı için şablon.
- SignaturePad ve PhotoInput DriverTripPage.tsx içinde yerel; ortak dosyaya çıkarılmalı.
- Son tenant migration V41; yeni tablolar sıradaki boş numarayı alır; para tablolarında company_id + bileşik FK (MX5).
- i18n altyapısı anahtar tabanlı; yeni dil dosya eklemekle gelir, ancak sunucu hata metinleri sabit Türkçe.

RİSKLER
- Hiçbir gerçek telefonda deneme yapılmadı (FAZ_10 Uygulama Notu): kurulum, kamera, parmakla imza, iOS IndexedDB, HTTPS üzerinde çalışma, telefon genişliğinde görünüm. Madde 4'ün 'iOS ve Android uygunluğu' iddiası bugün kanıtsız.
- Yenileme token'ı rotasyonunda tolerans yok ve her uygulama açılışı bir yenileme çağrısı yapar; kaybolan yanıt sürücüyü sistemden düşürür. Mobil ağ ve uygulamanın arka plana alınması bu senaryoyu olası kılar.
- iOS platform sınırları: push yalnız ana ekrana kurulu uygulamada ve iOS 16.4+; Background Sync yok; arka plan konumu yok; kurulum istemi yok; kurulu uygulamanın depolaması Safari'den ayrı; SVG manifest ikonu ancak iOS 26+. Kodun kullandığı API'ler nedeniyle fiilî alt sınır yaklaşık iOS 15.4.
- 75 sürücü = 75 kullanıcı; hepsi plan sayacına girer, her biri için e-posta gerekir. 02_DEVREYE_ALMA_FAZLARI.md'ye göre giden e-posta VDS firewall'da engelli; çözülmeden hiçbir sürücü hesabı açılamaz.
- Prim ve maaş gösterimi Faz 12.9 yazılmadan yapılamaz; madde 5'in en büyük bağımlılığı.
- Zimmet kuralı kalıcı araç–sürücü eşlemesi (5.17 / DA-1.4) olmadan işletilemez.
- Marka tutarsızlığı: manifest, sayfa başlığı, TOTP etiketi 'Blackrose'; müşteriye 'ZTO TMS' deniyor.

DIŞ KAYNAKLAR
- Chrome kurulum ölçütleri (192 ve 512 px ikon; service worker ölçüt değil; ölçüt karşılanmasa da elle kurulum mümkün): https://web.dev/articles/install-criteria ve https://developer.mozilla.org/en-US/docs/Web/Progressive_web_apps/Guides/Making_PWAs_installable
- iOS PWA uyumluluk tablosu (push 16.4+ yalnız kurulu uygulamada, Background Sync yok, beforeinstallprompt yok, maskable yok sayılır, SVG manifest ikonu 26.0+, depolama Safari ile paylaşılmaz): https://firt.dev/notes/pwa-ios/
- Manifestte SVG ikon varken varsayılan ikon seçilmesi (eski iOS): https://bugs.webkit.org/show_bug.cgi?id=256429
- Doğrulanamayanlar: tek SVG ikonun Android Chrome otomatik kurulum istemini tetikleyip tetiklemediği; iOS'ta createImageBitmap'in EXIF yönünü nasıl işlediği; üretim IIS yapılandırması. Bunlar gerçek cihaz ve canlı ortamda sınanmalı.

TOPLAM İŞ (kabaca): PWA sertleştirme (4.1–4.6, 4.9) S'ler + 4.2 M ve gerçek cihaz testi; push + atama bildirimi L + M; geçmiş/gelecek sefer S + S; avans görüntüleme + talep M + M; kalıcı araç–sürücü eşlemesi M; zimmet L; prim L + harcırah M; maaş/bordro XL (Faz 12.9); hesap açma M (telefonla giriş seçilirse L) ve giriş dayanıklılığı M; çok dil M; yeni tasarımla sürücü kabuğu M.
