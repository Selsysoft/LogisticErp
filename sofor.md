# Şoför Portalı ve PWA — Analiz, Tespitler ve Karar Soruları

> **Durum:** Aşama 1 (analiz) ✅ · Aşama 2 (sorular) ✅ kullanıcı cevapladı (2026-12-19) · Aşama 3 (fazlı plan) ✅ **§24'te** — uygulamaya hazır.
> **Tarih:** 2026-12-19 · **Kaynak istem:** `sofor_promt.md` · **Dal:** `zto-finans-eklemeleri`
> Analiz ve planlama sırasında bu belge dışında hiçbir dosya, tablo, ekran veya API değiştirilmedi.
>
> **Fazları çalıştıracak kişi için:** önce §23.0 karar özetini, sonra §24 faz planını oku. Kararlar bağlayıcıdır; §23.1'deki
> **açık kalan** maddelerde kendin karar verme, kullanıcıya sor. Proje kuralları: `CLAUDE.md` (tek finans motoru, silme yerine
> ters kayıt, saklı bakiye yok, sıradaki boş migration numarası — şu an son tenant migration `V109`).

**İşaretler:** ✅ kodda/şemada doğrulandı · ⚠️ belirsiz veya kısmen doğrulandı (kesin bilgi değildir) · ❌ yok · ⚔️ önceki planla çelişki

---

## 1. Proje ve mevcut sistem analizi

| Katman | Tespit |
|---|---|
| Backend | Spring Boot 3.5 / Java 21, paket `org.ece.blackrose`; şoför uçları `driverapp/web/DriverAppController.java` (sefer, olay, POD, masraf, konum) ve `DriverSelfController.java` (özet, seferler, kazançlar, zimmet, avans) ✅ |
| Veritabanı | PostgreSQL 15, şema-başına-kiracı, Flyway tenant migration'ları ✅ |
| Ön yüz | React 18 + MUI + Vite. **İki ayrı şoför arayüzü var** ✅: |
| | • `/driver` — PWA sürücü ekranı (`frontend/src/pages/driver/DriverApp.tsx`, `DriverTripPage.tsx`, `driverQueue.ts`, `offlineQueue.ts`) |
| | • `/hesabim` — web self-servis (`frontend/src/pages/selfservice/*`: özet, seferler, avanslar, kazançlarım, zimmetim, izinler, ayarlar) |
| PWA | `public/manifest.webmanifest` (ad "ZTO Lojistik Sürücü", `start_url /driver`, `display standalone`, **yalnız SVG ikon**), `public/sw.js` (yalnız kabuk önbelleği, ağ-öncelikli gezinme, API önbelleği yok, **push yok**), servis çalışanı yalnız üretim derlemesinde kaydolur ✅ |
| Çevrimdışı | IndexedDB kuyruğu + istemci işlem kimliği (`driver_client_op`) ile idempotent yeniden gönderim ✅ |
| Finans motoru | Cari hareketi yalnız `LedgerService`, banka/kasa yalnız `FundLedgerService`; `source_type/source_id` tekilliği; silme yerine ters kayıt; saklı bakiye yok ✅ (bu oturumda ayrıca izlendi, ihlal bulunmadı) |

**Kapsam dışı bırakılanlar:** Arvento/Seyir canlı takip entegrasyonu (DA-5, ayrı plan), bordro hesaplama (dışarıda hesaplanıyor; karar 2026-11-20).

## 2. Mevcut kullanıcı rolleri

✅ Kiracı rolleri: `DRIVER`, `CUSTOMS`, `WAREHOUSE`, `FLEET_MANAGER`, `SALES`, `OPERATIONS`, `ACCOUNTING`, `FINANCE`, `FINANCE_SUPER`, `PATRON`.

- `DRIVER` rolünün tek yetkisi `DRIVER_APP`; açılış sayfası `/hesabim`. ✅
- Şoför kaydı ↔ kullanıcı bağı: `driver.user_id`; ofiste `/fleet/drivers/{id}/user` ile hesap açılır. ✅
- Oturum: erişim jetonu 15 dk, yenileme 30 gün (çerez), `token_version` ile toplu iptal, TOTP, `must_change_password`, `branch_scope`. ✅
- Bellekteki karar: şoför performans puanı şoföre **hiç gösterilmez**; PWA yalnız şoförler içindir. ✅ (devreye alma kararları)

## 3. Mevcut şoför ve sefer yapısı

✅ Tablolar ve durumlar:

- `shipment.status`: `QUOTED → PLANNED → LOADED → IN_TRANSIT → DELIVERED → INVOICED → CLOSED` (+ `CANCELLED`).
- `shipment_leg`: şoför, araç, dorse, başlangıç/bitiş km, ağırlıklar.
- `shipment_stop`: tür (`PICKUP` …), durum `PENDING/ARRIVED/COMPLETED/SKIPPED`, iletişim, enlem/boylam, `arrived_at/completed_at`. **Durak durumunu yalnız ofis ucu değiştirir** (`POST /stops/{id}/status`).
- `driver_event`: `LOADED`, `IN_TRANSIT`, `BREAK`, `UNLOADED`, `DELIVERED`; zaman + konum + not; gelecek tarih reddedilir. `LOADED/IN_TRANSIT/DELIVERED` sevkiyat durumunu değiştirir.
- `proof_of_delivery`: alıcı, teslim zamanı, konum, not, miktarlar, hasar + hasar notu; imza ve fotoğraf çok parçalı yüklenir.
- Teslim edilen seferler şoför ekranında 7 gün görünür (FAZ 10).

**İstenen 7 adımın mevcut yapıyla eşlenmesi:**

| İstenen adım | Bugün karşılığı | Boşluk |
|---|---|---|
| Teslim aldım (araç/sefer) | yok | yeni olay türü |
| Yola çıktım | `IN_TRANSIT`? ⚠️ | yükleme öncesi yola çıkış ayrı değil |
| Yükleme noktasına ulaştım | durak `ARRIVED` (yalnız ofis) | şoför tetikleyemiyor |
| Yükleme tamamlandı | `LOADED` olayı ✅ | — |
| Müşteriye ulaştım | durak `ARRIVED` (yalnız ofis) | şoför tetikleyemiyor |
| Teslimat tamamlandı | `DELIVERED` + POD ✅ | — |
| Seferi bitirdim | yok (ofis `CLOSED`) | yeni olay; ofis kapanışından ayrı |

## 4. Mevcut finans ve cari hesap yapısı

✅ **Avans:** `driver_advance_request` (tür `TRIP/SALARY/EXPENSE`; `SUBMITTED → SENT_TO_FINANCE → APPROVED → PAID`, `REJECTED`, `CANCELLED`) + olay tablosu (kim, ne zaman, not). **Onaylandı ≠ ödendi** ayrımı kodda var; ödeme mahsup/ödeme akışıyla deftere yazılır, ödeme iptali talebi `APPROVED`'a geri alır.

✅ **Masraf:** `driver_expense` (durum yalnız `PENDING/APPROVED/REJECTED`; şoför türleri `FUEL/TOLL/PER_DIEM/OTHER`); **tek** `review_note`, **tek** fiş dosyası; onayda `trip_cost` ve gerekirse ödeme planı bağlanır.

✅ **Diğer:** `driver_payment`, `driver_cash_collection` (şoförün tahsil ettiği nakit), `trip_fee_accrual` (sefer ücreti tahakkuku), `driver_leave_request`.

✅ **Şoför ekranındaki kazanç satırı alanları:** resmi maaş, elden maaş, harcırah, prim, kesinti, ödenen, ödenen avans, diğer, kalan, açık avans, açık borç, sefer ücreti, masraflar; ayrıca `account-summary`.

**Bellekteki bağlayıcı kararlar (tekrar sorulmayacak):** avans gider değildir, mahsup edilir; avans/ödeme türü zorunlu (maaşa mahsuben / sefere özel / şirket adına harcama); yurt dışı sefer ücretli modelde resmi maaş ödeme günü kuruyla hak edişten düşülür, kıstelyevm; kesintiler yalnız elden kısımdan; elden tutar şoföre görünür; yakıtın tek kaynağı araç gideri; harcırah sefer giderinde.

⚠️ Kazanç kodundaki "ilk seferde resmi maaş mahsubu" yorumu, DA-23 kararıyla (ödeme günü kuru) birebir örtüşüyor mu doğrulanmadı — portal geliştirmesinden önce ayrıca kontrol edilmeli.

## 5. Mevcut zimmet sistemi

✅ `fleet_asset` (kategori, `ACTIVE/PASSIVE`) + `fleet_asset_assignment` (araç ve/veya şoför; `ACTIVE/RETURNED/LOST/SCRAPPED`; kesinti/şoföre yansıtma; kapanış notu); PDF tutanak (`AssetAssignmentPdf`); tutanak dosyaları için ayrı dosya politikası.
✅ Şoför `/driver/assets` ile zimmetini **yalnız görür**; iade/hasar/kayıp **talebi yok**, "teslim aldım" onayı yok.
✅ Kural korunur: zimmet ≠ masraf; kayıp/hasar bedeli kesinti olarak yalnız ofis kararıyla ve elden kısımdan.

## 6. Mevcut belge ve görsel sistemi

✅ Dosya altyapısı: `stored_file` (sahip türü/kimliği), sahip türüne göre erişim politikası, ClamAV taraması, izinli türler PDF/PNG/JPEG, en çok 20 MB. Mevcut politikalar: ödeme kanıtı, zimmet, olay (incident), sevkiyat.

✅ **İki ayrı belge sistemi var:**
1. `compliance_document` — konu `VEHICLE/DRIVER`; şoför türleri `LICENSE, SRC, PSYCHOTECHNIC, DRIVER_ADR, HEALTH`; bitiş tarihi zorunlu; uyarılar `alert` modülünde.
2. `driver_document` + kiracının tanımladığı `personnel_document_type` (ör. adli sicil, iş sözleşmesi, SGK girişi, takograf kartı; süreli mi, uyarı günü, zorunlu mu, yalnız şoför mü, yurt dışı için zorunlu ülkeler).

❌ İkisinde de **onay durumu yok**, **şoförün yüklediği belge akışı yok**, şoför kendi belgelerini göremiyor.
❌ `ShipmentFilePolicy` sevkiyat görüntüleme yetkisi + şube kapsamı istediği için **şoför, ofisin yüklediği sevkiyat belgelerini (CMR, irsaliye vb.) açamaz**.
✅ Güvenli dış paylaşım deseni mevcut: `shipment_tracking_link` (jetonun özeti saklanır, bitiş süresi, iptal, görüntülenme sayısı) — teslimat belgesi paylaşımı için örnek alınabilir.
✅ Görsel sıkıştırma: uzun kenar 1600 px, JPEG 0.8 (`driverQueue.ts`).

## 7. Mevcut sohbet altyapısı

❌ **Sohbet, mesaj veya yorum tablosu yok.** Şoförle tek yazılı kanal: masraf `review_note`, avans `reject_reason` ve avans olay notları.
❌ Uygulama içi bildirim tablosu ve push aboneliği yok; bildirimler **yalnız e-posta** (`NotificationTopic`: `EXPENSE_DECISION`, `DRIVER_ADVANCE`, `DRIVER_EXPENSE_APPROVAL` …; tercih tablosu kullanıcı × konu × e-posta).
✅ Şoför ekranı açıkken 60 sn'de bir yoklama yapıyor (FAZ 10).
✅ Değişmezlik için hazır parçalar: `audit_log`, `entity_change_log`.

## 8. Web ve PWA gereksinimleri

**Mevcut boşluklar (doğrulandı):** PNG ikon yok (192/512), maskable ikon yok, `apple-touch-icon` yok, iOS açılış görselleri yok, `id` alanı yok, push yok, güncelleme bildirimi ("yeni sürüm var, yenile") yok, servis çalışanı API yanıtlarını saklamıyor.

**Araştırma bulguları (kaynaklar §26):**
- iOS'ta web push **yalnız iOS/iPadOS 16.4+** ve **yalnız ana ekrana eklenmiş** uygulamada; izin isteği kullanıcı dokunuşuyla tetiklenmeli. iOS 18.4'ten itibaren servis çalışanı gerektirmeyen "Declarative Web Push" da var.
- Badging API iOS 16.4+ ana ekran uygulamalarında var.
- **Background Sync iOS Safari'de yok** → kuyruk uygulama açılışında ve `online` olayında boşaltılmalı (mevcut tasarım buna uygun).
- iOS depolama: ana ekran uygulamaları Safari'nin 7 günlük betik-depolama sınırından ayrı sayılır; `navigator.storage.persist()` kalıcılık isteği sezgisel olarak verilir. Kuyrukta bekleyen veri için yine de "gönderilmeyen kayıt var" uyarısı gerekir.
- Web Share Level 2 (dosya paylaşımı) her tarayıcıda yok → `navigator.canShare({files})` ile sınanmalı, yoksa indirme/bağlantı kopyalama yedeği.
- Konum yalnız HTTPS'te; `maximumAge: 0` taze konum zorlar; `timeout` verilmeli; `coords.accuracy` metre cinsinden.
- Kilitli ekranda PWA konum gönderemez (DA-10 platform notu).

## 9. Şoför menü ağacı (kesin — SFR-001 (b))

İki arayüz **ayrı kalır, aralarına bağlantı konur**. Manifest `scope: "/"` olduğu için (✅ doğrulandı) `/hesabim` sayfaları da ana ekran uygulamasının içinde açılır; şoför iki bölüm arasında uygulamadan çıkmadan geçer.

```
/driver — "Yoldayım" (sefer işleri, PWA başlangıcı)     /hesabim — "Hesabım" (kişisel ve finans)
├─ Ana Sayfa (aktif sefer, okunmamış, gönderilmemiş)    ├─ Özet
├─ Aktif / Gelecek Seferler → Sefer detayı               ├─ Geçmiş Seferler (ay akordeonu) — SFR-014
│     (adımlar, POD, sefer belgeleri, sefer sohbeti)     ├─ Cari Hareketler + Avans + Masraf durumları
├─ Sohbet (genel akış + sefer başlıkları akordeon)       ├─ Zimmetlerim (teslim aldım, iade/hasar/kayıp)
├─ Bildirimler                                           ├─ Evraklarım
└─ [Hesabım ↗]                                           ├─ İzinlerim (mevcut)
                                                         ├─ Ayarlar (bildirim, dil) + [Yoldayım ↗]
Her iki bölümde sabit: [Acil Konum Gönder]
```
⚠️ Modüllerin hangi bölüme yerleştirildiği (yukarıdaki dağılım) cevaba dayanan **uygulama yorumudur**: sefer anındaki işler `/driver`'da, kişisel/finans işleri `/hesabim`'da. Sohbet ve bildirim her iki bölümün üst çubuğunda okunmamış sayısıyla görünür.

## 10. Şoför ekran ve işlev açıklamaları

| Ekran | Bölüm | İçerik | Mevcut parça |
|---|---|---|---|
| Ana Sayfa | /driver | aktif sefer kartı + sıradaki adım düğmesi, okunmamış mesaj, gönderilmemiş kayıt sayısı, süresi yaklaşan evrak | `/driver` liste |
| Sefer detayı | /driver | duraklar, adım düğmeleri, POD, CMR/irsaliye/POD belgeleri (paylaş), masraf ekle, sefer sohbeti | `DriverTripPage.tsx` |
| Sohbet | /driver | genel akış + sefer başlıkları akordeon; ofis duyuruları | yok |
| Bildirimler | /driver | uygulama içi liste | yok |
| Geçmiş seferler | /hesabim | tüm geçmiş, ay akordeonu; yalnız kendi ücreti ve masrafı (kâr/müşteri fiyatı yok) | `/hesabim` seferler |
| Cari | /hesabim | hareketler, TL karşılığı + döviz ayrıntı (SFR-024 ön kontrolüne bağlı), avans/masraf durum zaman çizelgesi | `account-summary`, avans/masraf uçları |
| Zimmetlerim | /hesabim | liste, teslim aldım (+ zorunlu fotoğraf/belge), iade/hasar/kayıp talebi, ofisin belirttiği kesinti tutarı | `/driver/assets` |
| Evraklarım | /hesabim | iki belge sisteminin birleşik listesi, yükle, durum, süre; paylaş düğmesi **yok** | yok |

## 11. Sefer yaşam döngüsü (kesin — SFR-010…014)

SFR-010 kararıyla **"Teslim aldım" ve "Yola çıktım" adımları iptal**; mevcut olaylar (yükleme, teslim, kanıt yükleme) yeterli. İstemdeki 7 adım 5 adıma iner:

```
PLANNED ─[1 Yükleme noktasına ulaştım]= PICKUP durağı ARRIVED (şoför, SFR-011)
        ─[2 Yükleme tamamlandı]= LOADED olayı (mevcut) ─▶ sevkiyat LOADED / IN_TRANSIT (mevcut kural)
        ─[3 Müşteriye ulaştım]= teslim durağı ARRIVED (şoför)
        ─[4 Teslimat tamamlandı]= DELIVERED olayı + POD (mevcut)
        ─[5 Seferi bitirdim]= yeni olay; sevkiyat durumu değişmez
Ofis: INVOICED / CLOSED (mevcut) → CLOSED'dan sonra şoför tarafı kilitlenir (SFR-013)
```
- **Sıra zorunlu** (SFR-012 a): sunucu, bir önceki adım yoksa sonrakini reddeder; çok duraklı seferde her durak için 1/3 tekrarlanır. `BREAK` ve `UNLOADED` mevcut olayları sıranın dışında kalır.
- **Geri alma** (SFR-012 c): şoför yalnız **son** adımını, adımdan sonra **10 dk** içinde geri alabilir; bu bir **düzeltme olayı**dır, ilk olay silinmez. Durum değiştiren bir adım geri alınırsa önceki durum yine olayla geri yüklenir. 10 dk sonra yalnız ofis düzeltir (mevcut ofis ucu + düzeltme olayı).
- **Seferi bitirdim sonrası** (SFR-013 a): masraf ve mesaj eklenebilir; ofis `CLOSED` yapınca kilit.
- Her adım ekleme-yalnız, istemci işlem kimliğiyle idempotent; cihaz zamanı ve sunucu zamanı ayrı saklanır.

## 12. Avans ve masraf iş akışı (kesin — SFR-020…022)

Mevcut akış korunur (avans: talep → finansa gönder → onay → ödeme; masraf: gönder → onay/ret).
- Masraf üzerinde karşılıklı yazışma **ortak sohbet kaydıyla** (SFR-020): masraf bağlamlı mesaj, sefer ve genel sohbette de görünür.
- Masrafa **en çok 6 görsel dosya** (SFR-021). ⚠️ "görsel" ifadesi nedeniyle PDF'nin dahil olup olmadığı açık (§23.1).
- Reddedilen masraf **yeni kayıt olarak** yeniden gönderilir, eski kayıt ve ret gerekçesi korunur; kapanmış sefere masraf **ofis onayıyla** girer (SFR-022).
- Şoför, avans ve masrafın durum geçmişini (kim, ne zaman, neden) görür — avans olay tablosu mevcut, masraf için ekleme-yalnız geçmiş gerekir.

## 13. Cari hesap mutabakatı (kesin — SFR-023 (c))

Mutabakat **yalnız şoförün işten ayrılışında** yapılır (aylık zorunlu mutabakat yok). Ayrılış sürecinde şoför cari ekstresini görür, "Mutabıkım / İtirazım var" seçer; kayıt ekleme-yalnız; bakiye o anki defterden hesaplanır, saklanmaz. İtiraz akışı A-3 kararıyla yazıldı; şoför ekranında itiraz düğmesi gizli.

## 14. Zimmet yönetimi (kesin — SFR-025, SFR-026)

- **Teslim aldım:** onay düğmesinden sonra **fotoğraf veya belge yüklemek zorunlu** (SFR-025 b). Fotoğraf/belge yüklenmeden teslim alındı kaydı oluşmaz.
- **İade / hasar / kayıp talebi:** **Filo Müdürü onaylar**; kesinti tutarı onaydan önce **şoföre gösterilir** (SFR-026 a). Talep zimmeti değiştirmez; onayla mevcut kapanış akışı (`RETURNED/LOST/SCRAPPED`, kesinti yalnız elden kısımdan) çalışır.
- Zimmet ≠ masraf ilkesi korunur.

## 15. Sohbet ve senkronizasyon yapısı (kesin — SFR-020, 030…034)

**Tek kayıt, çok görünüm:** tek mesaj tablosu; her mesajın bir **konuşması** (şoför başına bir genel konuşma) ve isteğe bağlı **bağlamı** (sefer, masraf, avans, evrak, zimmet talebi, acil konum) vardır. Masraf detayında yazılan mesaj kopyalanmadan sefer sohbetinde ve genel sohbette görünür.
- **Düzenleme:** 5 dk içinde; eski sürüm saklanır, "düzenlendi" görünür (SFR-030 b).
- **Geri çekme:** silinmez; "geri çekildi" satırı görünür, içerik ofiste görünmeye devam eder (SFR-030 c).
- **Ofiste kim:** **tüm ofis rolleri** yazar ve görür (SFR-031 c).
- **İletim:** yoklama (60 sn, mevcut) + push; WebSocket/SSE yok (SFR-032 a).
- **Şoförler arası sohbet yok; ofisten toplu duyuru var** (SFR-033 a).
- **Ek:** fotoğraf + PDF (SFR-034 a); ses yok.
- Okundu bilgisi kişi başına; istemci kimliğiyle idempotent gönderim; çevrimdışı mesaj kuyruğa girer (SFR-071).
- Ofis ekranı "Şoför Masası" içinde: şoför listesi (okunmamış sayısı) + seçili şoförün genel akışı + son iki seferin akordeonu.

## 16. Acil konum paylaşımı (kesin — SFR-040…042)

- **Acil konum ayrı** bir düğmedir, tek seferliktir.
- **Mevcut 5 dakikalık paylaşım:** araç takip cihazı olan araçlarda **kaldırılır**; cihazı olmayan araçlarda mevcut haliyle (şoförün açtığı, isteğe bağlı) **kalır** (SFR-040 c). "Takip cihazı var" ölçütü: `vehicle.tracking_provider_id` + `tracking_device_serial` dolu (✅ V107 açıklaması).
- **Alım:** `enableHighAccuracy: true`, `maximumAge: 0`, makul zaman aşımı. Mevcut `driverQueue.currentPosition` (`maximumAge: 60000`, `timeout: 4000`) acil düğme için **kullanılmaz**.
- **Kabul eşiği:** doğruluk ≤ 200 m **ve** yaş ≤ 2 dk; dışındaysa şoföre uyarı gösterilir ve konum **"yaklaşık"** etiketiyle gönderilir — acil durumda hiç göndermemek daha kötü (SFR-042). Çevrimdışı kuyruktan gecikmeli giden kayıt "gecikmeli gönderildi" etiketi alır.
- **Saklanan alanlar:** enlem, boylam, doğruluk, cihaz zamanı, sunucu zamanı, şoför, sefer (varsa), açıklama, etiket (normal/yaklaşık/gecikmeli).
- **Kime gider:** sohbette kırmızı satır + push + e-posta; alıcılar Operasyon ve Filo (SFR-041 a). Harita bağlantısı OpenStreetMap.
- **Saklama süresi:** cevaplanmadı → karar verilene kadar **silinmez** (§23.1).

## 17. Evraklarım modülü (kesin — SFR-050…052)

- İki belge sistemi (`compliance_document` şoför türleri + `driver_document`) **tek listede** gösterilir; sistemler birleştirilmez (SFR-050 a).
- Kategori uydurulmaz; mevcut belge türleri kullanılır.
- Şoför yükler → **Filo Müdürü + admin** onaylar/reddeder (gerekçe zorunlu) (SFR-051). ⚠️ "admin" = sahip rolü `PATRON` olarak yorumlandı (kiracıda ayrı ADMIN rolü yok, ✅ `Role.OWNER_CODE = "PATRON"`).
- Durumlar: `Yüklendi → İncelemede → Onaylandı / Reddedildi(gerekçe)`; süre durumları (`Süresi yaklaşıyor`, `Süresi doldu`) tarihten hesaplanır, saklanmaz. Onaylanan belge yeni sürüm olarak eklenir, eskisi silinmez.
- Süre hatırlatma: belge türündeki **aynı uyarı günüyle şoföre push** (SFR-052 a). ⚠️ `compliance_document` türlerinde tür başına uyarı günü alanı olup olmadığı F00'da kontrol edilecek; yoksa alert modülünün mevcut eşiği kullanılır.

## 18. Teslimat belgesi ve paylaşım sistemi (kesin — SFR-060, SFR-061)

- Şoför, **yalnız kendi seferinin** şu belgelerini görür: **CMR, irsaliye, POD** (sabit liste, SFR-060 b). Sevkiyat dosya erişimine "sefere atanmış şoför + sabit liste" kuralı eklenir.
- Paylaşım: **dosyanın kendisi** Web Share ile (`navigator.canShare({files})`), desteklenmezse **indirme** (SFR-061 a). **Süreli dış bağlantı yok.**
- Kişisel evraklar (Evraklarım) ayrı listede durur ve paylaşım düğmesi taşımaz.

## 19. Admin ve idari birim ekranları (kesin — SFR-070 (b))

Ayrı bir **"Şoför Masası"** ekranı: sohbet, acil konum kutusu (vurgulu, okunana kadar en üstte), onay kuyrukları (evrak, zimmet talepleri, kapanmış sefere masraf), ofis duyurusu gönderme, sefer adımları zaman çizelgesi. Liste ekranı ilkesine uygun: tek ekran, aramalı dinamik süzgeç. Mevcut avans/masraf onay ekranları yerinde kalır, Şoför Masası'ndan bağlantı verilir.

## 20. Veri modeli ve teknik ilişkiler (taslak — tablolar uygulama fazında oluşturulur)

| Tablo (öneri ad) | Ana alanlar | Faz |
|---|---|---|
| `driver_message` | id, driver_id (konuşma), sender_user_id, kind (MESSAGE/ANNOUNCEMENT/EMERGENCY/SYSTEM), body, context_type/context_id, client_op_id (tekil), created_at, retracted_at | F04 |
| `driver_message_version` | message_id, body, edited_at (5 dk kuralı) | F04 |
| `driver_message_read` | message_id, user_id, read_at | F04 |
| `driver_announcement` + alıcı/okundu | duyuru metni, gönderen, hedef şoförler | F04 |
| `driver_emergency_location` | lat, lon, accuracy, device_time, server_time, driver_id, shipment_id?, note, label, message_id | F05 |
| `in_app_notification` | user_id, topic, ref_type/ref_id, created_at, read_at | F02 |
| `push_subscription` | user_id, endpoint (tekil), p256dh, auth, user_agent, created_at, revoked_at | F02 |
| `driver_trip_step` veya `driver_event` genişletmesi | step, stop_id, corrects_event_id, device_time, server_time | F03 |
| `driver_expense_file` | expense_id, file_id, sıra (≤ 6) | F06 |
| `driver_expense_event` | expense_id, action, from/to, note, user, at | F06 |
| `fleet_asset_request` (V116) | assignment_id, client_id, kind (RETURN/DAMAGE/LOSS), note, file_id, status (PENDING/QUOTED/APPROVED/REJECTED), kesinti, outcome | F07 |
| `fleet_asset_assignment` + (V116) | driver_received_at, driver_received_file_id (ikisi birlikte; teslim aldım) | F07 |
| `driver_document_submission` | driver_id, kaynak (compliance/driver_document), type, file_id, status, review_note, reviewer, sürüm | F08 |
| `driver_exit_reconciliation` | driver_id, decision, note, at, ekstre özeti (salt görüntü) | F11 |

Tümü ekleme-yalnız; para tutarı ve bakiye bu tablolarda **saklanmaz**, defterden okunur. Migration'lar sıradaki boş `V` numarasıyla (şu an V110'dan başlar) yazılır.

## 21. Yetkilendirme ve güvenlik

- Her şoför ucu kimliği oturumdan alır (istemciden şoför kimliği alınmaz) ✅ mevcut desen; yeni uçlar da aynı kuralla, **arka uçta** zorlanır.
- Şoför hesabını açma/kapatma: **Yönetici (PATRON) + Filo Müdürü** (SFR-005). ✅ Bağlama ucu `FLEET_EDIT` istiyor; Filo Müdürü'nde bu izin var — F01'de kullanıcı oluşturma tarafı da kontrol edilecek.
- Dosya erişimi: her yeni sahip türü (mesaj eki, masraf dosyası, zimmet talep dosyası, evrak başvurusu) için ayrı dosya politikası; şoför yalnız kendi kayıtlarına bağlı dosyaları açar.
- Sohbeti tüm ofis rolleri görür (SFR-031 c). ⚠️ Mevcut `branch_scope` (şube kapsamı) kuralının sohbete uygulanıp uygulanmayacağı açık (§23.1).
- Acil konum ve kişisel evrak kişisel veridir (KVKK); saklama süresi açık (§23.1).
- Kaybolan telefon: `token_version` ile oturum iptali mevcut ✅; F10'daki okuma önbelleği çıkışta temizlenir.

## 22. Araştırma sonucunda önerilen ek özellikler

| Özellik | Gerekçe / örnek | Durum |
|---|---|---|
| Ofisten toplu duyuru | Motive broadcast | **Kabul** (SFR-033) → F04 |
| Gönderilmemiş kayıt göstergesi | iOS Background Sync yok | **Plana alındı** (teknik zorunluluk) → F10 |
| Hazır hızlı yanıtlar ("Yoldayım", "Gümrükteyim") | Webfleet/Samsara | Öneri — kullanıcı onayı yok, plana alınmadı |
| Belge tarama (kenar kırpma, perspektif) | Motive/Scanbot | Öneri — plana alınmadı |
| Sesli okuma | Samsara TTS | Öneri — plana alınmadı |
| Sürüş sırasında sade mod | Motive | Öneri — plana alınmadı |
| Belgeden bitiş tarihi okuma | Motive AI capture | Öneri — plana alınmadı |
| Geofence ile otomatik "ulaştım" | Motive | Plana alınmadı — sürekli konum ister, ⚔️ ilkeyle çelişir |
| Müşteriye tahmini varış bildirimi | Webfleet | Öneri — plana alınmadı |

## 23. Belirsizlikler ve benden karar bekleyen sorular

### 23.0 Karar özeti (kullanıcı cevapları, 2026-12-19 — bağlayıcı)

| ID | Karar |
|---|---|
| SFR-001 | (b) `/driver` ve `/hesabim` ayrı kalır, aralarına bağlantı |
| SFR-002 | iOS 16.4 / Android 10 en eski sürüm |
| SFR-003 | Push P0: mesaj, onay/ret, acil konum yanıtı |
| SFR-004 | Türkçe; altyapı çok dile hazır |
| SFR-005 | Hesap açma/kapatma: Yönetici + Filo Müdürü |
| SFR-010 | "Teslim aldım" ve "Yola çıktım" iptal; mevcut olaylar yeterli |
| SFR-011 | Şoför durağa doğrudan "ulaştım/tamamlandı" der; ofis düzeltebilir |
| SFR-012 | Sıra zorunlu; şoför son adımı 10 dk içinde geri alabilir (düzeltme olayı); sonrasını ofis düzeltir |
| SFR-013 | "Seferi bitirdim" sonrası masraf/mesaj devam; ofis kapatınca kilit |
| SFR-014 | Tüm geçmiş; yalnız kendi ücreti/masrafı |
| SFR-020 | Masraf yazışması ortak sohbet kaydıyla |
| SFR-021 | Masrafa çoklu dosya, en çok 6 görsel |
| SFR-022 | Ret → yeni kayıtla yeniden gönderim (eski korunur); kapanmış sefere masraf ofis onayıyla |
| SFR-023 | Mutabakat yalnız ayrılışta (c) — kullanıcı "Seçenekler" satırını (c) olarak değiştirdi |
| SFR-024 | TL karşılığı + döviz ayrıntı — **finans/cari ekranında sorun çıkarmıyorsa** (F00 kontrolü) |
| SFR-025 | Zimmet teslim aldım: onaydan sonra fotoğraf/belge zorunlu |
| SFR-026 | İade/hasar/kayıp: Filo Müdürü onaylar, kesinti şoföre gösterilir |
| SFR-030 | 5 dk düzenleme (eski sürüm saklı, "düzenlendi") + geri çekme satırı (içerik ofiste görünür) |
| SFR-031 | Tüm ofis rolleri yazar/görür |
| SFR-032 | Yoklama + push |
| SFR-033 | Şoför–şoför sohbet yok; ofisten duyuru var |
| SFR-034 | Ek: fotoğraf + PDF |
| SFR-040 | Acil konum ayrı; 5 dk paylaşım takip cihazlı araçlarda kaldırılır |
| SFR-041 | Acil konum: sohbet + push + e-posta (Operasyon, Filo) |
| SFR-042 | ≤ 200 m ve ≤ 2 dk; dışındaysa uyarıyla "yaklaşık" etiketiyle gönder |
| SFR-050 | Evraklarım iki sistemi tek listede gösterir |
| SFR-051 | Evrak onayı: Filo Müdürü + admin |
| SFR-052 | Süre hatırlatma: belge türünün uyarı günüyle şoföre push |
| SFR-060 | Şoföre açık sefer belgeleri: CMR, irsaliye, POD (sabit liste) |
| SFR-061 | Web Share ile dosya, yoksa indirme (dış bağlantı yok) |
| SFR-070 | Ayrı "Şoför Masası" ekranı |
| SFR-071 | Mesaj ve acil konum kuyruğa + sefer/cari verisi okuma önbelleği |
| SFR-072 | Tüm şoförler aynı anda geçer |

### 23.1 Açık kalanlar — uygulayan kişi karar vermez, kullanıcıya sorar

| No | Konu | Neden açık | Karar gelene kadar davranış |
|---|---|---|---|
| ~~A-1~~ | Acil konum saklama süresi (SFR-041) | **Kapandı (2026-12-20):** "Silinmesin, sorun yok." → kayıt silinmez (F05'te böyle uygulandı) | — |
| ~~A-2~~ | Masraf dosyalarında PDF (SFR-021) | **Kapandı (2026-12-20):** "Masrafa PDF de eklensin." → 6 dosyalık sınır içinde JPEG/PNG/PDF | F06 eki SFR-F06-007 |
| A-3 | Ayrılış mutabakatında itiraz akışı (SFR-023) | **Karar 2026-12-20** | Senaryo eksiksiz yazılır (gerekçeli itiraz kaydı + ofis sohbetine bağlamlı mesaj + Şoför Masası kuyruğu + düzeltme sonrası yeniden isteme), ama şoför ekranında "İtirazım var" düğmesi **gizli** (`DISPUTE_ENABLED = false`). Müşteri muhtemelen kullanmayacak; tam devreye almadan sonra talep ederse açılır |
| A-4 | "admin" rolünün karşılığı (SFR-051) | Kiracıda ADMIN rolü yok | ⚠️ Teyit bekliyor (kullanıcı uzakta). Uygulama: onay FLEET_EDIT iznine bağlı; Filo Müdürü ve PATRON (tüm izinler) onaylar. Başka bir rol istenirse yalnız izin denetimi değişir |
| ~~A-5~~ | Sohbette şube kapsamı (SFR-031) | **Kapandı (2026-12-20):** "Tümünü görsün." → tüm ofis kullanıcıları iş yeri kapsamından bağımsız tüm şoför konuşmalarını görür ve yazar | F04 eki SFR-F04-009 |
| ~~A-6~~ | SFR-024 ön kontrolü | **Kapandı (F00-001):** sorun yok, (b) uygulanır | — |
| ~~A-7~~ | Kazanç kodundaki "ilk seferde resmi maaş mahsubu" yorumu ↔ DA-23 | **Kapandı (F00-002):** hesap DA-23'e uygun, yalnız iki yorum eskimiş | Yorum düzeltmesi SFR-F06-006 |
| ~~A-8~~ | İrsaliye kapsamı (SFR-060) | **Kapandı (2026-12-19):** "Şoföre gösterilecek irsaliye yalnız yüklenen sevkiyat irsaliyesi." → Sevkiyata **dosya olarak yüklenen** irsaliye gösterilir; sistemin ürettiği `WAYBILL` belgesi ve Uyumsoft e-irsaliyesi gösterilmez. Hazır yükleme türlerinde irsaliye olmadığı için F09'da `shipment_document_type`'a hazır `WAYBILL` "İrsaliye" türü eklenir | — |
| ~~A-9~~ | POD kapsamı (SFR-060) | **Kapandı (2026-12-19):** POD olarak yalnız imza ve teslim fotoğrafı gösterilir; "Teslim evrakı" yüklemeleri gösterilmez | — |
| ~~A-10~~ | Filo Müdürü'nün şoför hesabı açması (SFR-005) | **Kapandı (2026-12-19):** dar yol — Filo Müdürü şoför kartından yalnız `DRIVER` rollü hesap açar/kapatır; tam `USER_MANAGE` verilmez | — |

### 23.2 Önceki planlarla çelişkiler (durum)
- ⚔️ **Ç1:** FAZ 10 "kilitli ekranda konum/push gerekirse native değerlendirilir" der; bellek kararı "yalnız PWA, native/mağaza yok". → PWA-only esas; FAZ 10 notu güncel değil.
- ⚔️ **Ç2:** Mevcut 5 dakikalık konum paylaşımı ↔ "sürekli takip yok" → **çözüldü** (SFR-040: takip cihazlı araçlarda kaldırılır).
- ⚔️ **Ç3:** İki şoför arayüzü ↔ istemdeki tek menü → **çözüldü** (SFR-001 b: ayrı kalır, bağlantılı).
- ⚔️ **Ç4:** `docs/devreye-alma/07` DA-10 soruları → **çözüldü** (SFR-002, 004, 005, 025). 07'deki "pilot ofis girişiyle" notu ↔ SFR-072 (tüm şoförler aynı anda) — yeni karar geçerli.
- ⚔️ **Ç5:** İstemdeki 7 sefer adımı ↔ SFR-010 → 5 adım (§11).

### 23.3 Sorular ve cevaplar (kullanıcının yazdığı haliyle)

### Grup A — Kapsam ve platform (öncelikli)

**Soru ID:** SFR-001
**Konu:** Tek portal
**Mevcut durum:** `/driver` (PWA, sefer odaklı) ve `/hesabim` (web, finans/zimmet/izin) ayrı.
**Karar verilmesi gereken konu:** İki arayüz birleşsin mi?
**Cevap: (b) İkisi kalır, aralarına bağlantı; 


**Soru ID:** SFR-002
**Konu:** Asgari cihaz sürümü
**Mevcut durum:** Belirlenmemiş (07 DA-10 sorusu cevapsız).
**Karar verilmesi gereken konu:** Desteklenecek en eski iOS/Android.
**Cevap:** (a) iOS 16.4 / Android 10; 


**Soru ID:** SFR-003
**Konu:** Push bildirimi ilk sürümde mi?
**Mevcut durum:** Yalnız e-posta + ekran açıkken 60 sn yoklama.
**Karar verilmesi gereken konu:** Push P0 mı?
**Cevap:** (a) P0 — mesaj, onay/ret, acil konum yanıtı; 

**Soru ID:** SFR-004
**Konu:** Dil
**Mevcut durum:** Yalnız Türkçe; yabancı uyruklu şoför alanı (`nationality`) var.
**Karar verilmesi gereken konu:** İlk sürümde yalnız Türkçe mi?
**Cevap:**  (c) Türkçe, altyapı çok dilli hazır.


**Soru ID:** SFR-005
**Konu:** Şoför hesaplarını kim açar
**Mevcut durum:** Ofiste `/fleet/drivers/{id}/user`; yetki sahibi rol kararı açık (07).
**Karar verilmesi gereken konu:** Hesap açma/kapatma yetkisi.
**Cevap:** (b) Yönetici + Filo Müdürü; 
### Grup B — Sefer adımları

**Soru ID:** SFR-010
**Konu:** "Teslim aldım" ve "Yola çıktım"
**Mevcut durum:** İkisi de yok; `IN_TRANSIT` yalnız yükleme sonrası anlamında kullanılıyor.
**Karar verilmesi gereken konu:** Bu iki adım ne anlama geliyor ve sevkiyat durumunu değiştirmeli mi?
**Cevap:** "Teslim aldım" ve "Yola çıktım" iptal et. özellikle teslim ettim ve kanıt yükleme gibi mevccut olaylar yeterli. 

**Soru ID:** SFR-011
**Konu:** Şoför durağa "ulaştım" işaretleyebilir mi?
**Mevcut durum:** Durak durumunu yalnız ofis değiştirir.
**Karar verilmesi gereken konu:** Şoför `ARRIVED`/`COMPLETED` yapabilsin mi?
**Cevap:** (a) Evet, doğrudan . (ofis düzeltebilir);  

**Soru ID:** SFR-012
**Konu:** Adım atlama ve geri alma
**Mevcut durum:** Olaylar sırayla zorlanmıyor ⚠️ (yalnız gelecek tarih kontrolü doğrulandı).
**Karar verilmesi gereken konu:** Sıra zorunlu mu, şoför yanlış adımı geri alabilir mi?
**Cevap:** a + (c) 10 dk.(a) Sıra zorunlu, geri alma yok (ofis düzeltir); (c) Şoför son adımı X dk içinde geri alabilir (düzeltme olayı).


**Soru ID:** SFR-013
**Konu:** "Seferi bitirdim" ile ofis kapanışı
**Mevcut durum:** Kapanış (`CLOSED`) ofiste.
**Karar verilmesi gereken konu:** Şoför bitirdikten sonra seferde ne yapabilir?
**Cevap:** (a) Bitirince masraf/mesaj eklemeye devam eder, ofis kapatınca kilitlenir; 

**Soru ID:** SFR-014
**Konu:** Geçmiş seferlerin görünürlüğü
**Mevcut durum:** `/driver` teslim edilen seferi 7 gün gösteriyor; `/hesabim` seferler listesi var.
**Karar verilmesi gereken konu:** Geçmiş ne kadar geriye gitsin, şoför sefer kârını görsün mü?
**Cevap:** (a) Tüm geçmiş, yalnız kendi ücreti/masrafı; 

### Grup C — Finans

**Soru ID:** SFR-020
**Konu:** Masraf üzerinde yazışma
**Mevcut durum:** Tek `review_note`.
**Karar verilmesi gereken konu:** Masrafta karşılıklı mesajlaşma olsun mu?
**Cevap:** (a) Evet, ortak sohbet kaydıyla (§15); 

**Soru ID:** SFR-021
**Konu:** Masrafa birden fazla fiş/fotoğraf
**Mevcut durum:** Tek dosya.
**Cevap:** (a) Çoklu dosya; 6 görsel dosya 

**Soru ID:** SFR-022
**Konu:** Reddedilen ve geç gönderilen masraf
**Mevcut durum:** Reddedilen masraf için yeniden gönderim tanımlı değil.
**Karar verilmesi gereken konu:** Düzeltip yeniden gönderme ve sefer kapandıktan sonra masraf.
**Cevap:** (a) Ret → yeni kayıt olarak yeniden gönder (eski korunur), kapanmış sefere masraf ofis onayıyla; 

**Soru ID:** SFR-023
**Konu:** Cari mutabakat
**Mevcut durum:** Yok.
**Karar verilmesi gereken konu:** Şoför mutabakat onayı verecek mi, sıklığı ne?
**Seçenekler:** (c) Yalnız ayrılışta.
**Önerin:** (a), itiraz sohbet konusu açar.
**Etkisi:** Hukuki kanıt değeri; ekran ve kayıt modeli.

**Soru ID:** SFR-024
**Konu:** Döviz gösterimi
**Mevcut durum:** Yurt dışı sefer ücreti dövizli tahakkuk; bakiye para birimi gösterimi şoför ekranında ⚠️ doğrulanmadı.
**Cevap:** eğer finans - cari ekranında sayfasında sorun olmaz ise (b) TL karşılığı + döviz ayrıntı.

**Soru ID:** SFR-025
**Konu:** Zimmet "teslim aldım"
**Mevcut durum:** Yok (07 sorusu cevapsız).
**Cevap:** (b) onay butonu sonrası  Fotoğraf - döküman zorunlu; 

**Soru ID:** SFR-026
**Konu:** Zimmet iade/hasar/kayıp talebi
**Mevcut durum:** Yalnız ofis kapatır.
**Karar verilmesi gereken konu:** Talebi kim onaylar, kesinti şoföre önceden bildirilsin mi?
**Cevap:** (a) Filo Müdürü onaylar, kesinti tutarı şoföre gösterilir;

### Grup D — Sohbet ve bildirim

**Soru ID:** SFR-030
**Konu:** Mesaj düzenleme/silme
**Mevcut durum:** Sohbet yok.
**Cevap:** (b) 5 dk içinde düzenleme, eski sürüm saklanır ve "düzenlendi" görünür +(c) Geri çekme = "geri çekildi" satırı, içerik ofiste görünür.


**Soru ID:** SFR-031
**Konu:** Ofiste kim yazar/görür
**Cevap:**  (c) Tüm ofis rolleri.
 

**Soru ID:** SFR-032
**Konu:** Anlık iletim
**Cevap:** (a) Yoklama + push;  

**Soru ID:** SFR-033
**Konu:** Şoförler arası sohbet ve toplu duyuru
**Cevap:** (a) Şoför–şoför yok, ofisten duyuru var;  

**Soru ID:** SFR-034
**Konu:** Mesajda dosya/fotoğraf/ses
**Cevap:** (a) Fotoğraf + PDF; 

### Grup E — Acil konum

**Soru ID:** SFR-040
**Konu:** Mevcut 5 dakikalık konum paylaşımı
**Mevcut durum:** Şoför açarsa yüklü/yoldaki seferde 5 dk'da bir konum gönderiliyor.
**Karar verilmesi gereken konu:** Bu özellik kalsın mı?
**Cevap:**    acil konum ayrı; (c) Araç takip cihazı olan araçlarda kaldırılır.
 

**Soru ID:** SFR-041
**Konu:** Acil konum kime gider, ne kadar saklanır
**Cevap:** (a) Sohbet + push + e-posta (operasyon, filo);  

**Soru ID:** SFR-042
**Konu:** Kabul eşiği
**Cevap:** doğruluk ≤ 200 m ve ≤ 2 dk; dışındaysa uyarıyla "yaklaşık" etiketiyle gönder  acil durumda hiç göndermemek daha kötü 

### Grup F — Evraklar ve paylaşım

**Soru ID:** SFR-050
**Konu:** Hangi belge sistemi
**Mevcut durum:** `compliance_document` ve `driver_document` ayrı.
**Cevap:** (a) Evraklarım ikisini tek listede gösterir;

**Soru ID:** SFR-051
**Konu:** Evrak onayı
**Cevap:** (a) Filo Müdürü + admin ;  

**Soru ID:** SFR-052
**Konu:** Süre hatırlatma
**Mevcut durum:** Belge türünde uyarı günü var; uyarılar ofise.
**Cevap:** (a) Aynı uyarı günüyle şoföre push;  

**Soru ID:** SFR-060
**Konu:** Şoförün görebileceği sefer belgeleri
**Mevcut durum:** Şoför sevkiyat dosyalarını açamıyor.
**Karar verilmesi gereken konu:** Hangi türler şoföre açılır?
**Cevap:**  (b) Sabit liste (CMR, irsaliye, POD);  

**Soru ID:** SFR-061
**Konu:** Dış paylaşım
**Cevap:** (a) Dosyanın kendisi (Web Share) + yoksa indirme;  

### Grup G — Ofis ve çevrimdışı

**Soru ID:** SFR-070
**Konu:** Ofis ekranlarının yeri
**Cevap:**  (b) Ayrı "Şoför Masası" ekranı (sohbet + acil + onay kuyrukları).
 

**Soru ID:** SFR-071
**Konu:** İlk sürümde çevrimdışı kapsam
**Mevcut durum:** Olay, POD, masraf, tahsilat kuyrukta.
**Cevap:** (a) + mesaj ve acil konum kuyruğa;   (c) + sefer/cari verisi okuma önbelleği.
 

**Soru ID:** SFR-072
**Konu:** Pilot geçişi
**Mevcut durum:** Pilot ofis girişiyle çalışıyor (07).
**Cevap:**  (b) Tüm şoförler aynı anda.
 

## 24. Önceliklendirme ve fazlı geliştirme planı (kesin)

### 24.1 Faz özeti

| Faz | Kapsam | Öncelik | Karmaşıklık | Bağımlılık | Kararlar | Durum |
|---|---|---|---|---|---|---|
| F00 | Ön kontroller (kod değişikliği yok, rapor) | P0 | Düşük | — | SFR-024, 052, A-7 | Bitti (3f95bd0) |
| F01 | PWA temeli + iki bölüm arası bağlantı + dil altyapısı + hesap yetkisi | P0 | Orta | F00 | SFR-001…005 | Bitti (d3e8cc9) |
| F02 | Uygulama içi bildirim + Web Push | P0 | Yüksek | F01 | SFR-003, 032 | Bitti (69734a0) |
| F03 | Sefer adımları (5 adım, sıra, 10 dk geri alma, seferi bitirdim) | P0 | Orta | F01 | SFR-010…014 | Bitti (8415715) |
| F04 | Ortak sohbet + duyuru + Şoför Masası (sohbet bölümü) | P0 | Yüksek | F02 | SFR-020, 030…034, 070 | Bitti (fc7531a) |
| F05 | Acil konum + 5 dk paylaşımın takip cihazlı araçta kapanması | P0 | Orta | F02, F04 | SFR-040…042 | Bitti |
| F06 | Masraf: çoklu görsel, yeniden gönderim, durum geçmişi, döviz gösterimi | P1 | Orta | F04 | SFR-020…022, 024 | Bitti |
| F07 | Zimmet: teslim aldım + iade/hasar/kayıp talepleri | P1 | Orta | F04 | SFR-025, 026 | Bitti |
| F08 | Evraklarım + onay kuyruğu + süre hatırlatma | P1 | Orta | F02 | SFR-050…052 | Bitti |
| F09 | Sefer belgeleri (CMR/irsaliye/POD) görüntüleme + paylaşım | P1 | Düşük | F01 | SFR-060, 061 | Bitti |
| F10 | Çevrimdışı genişletme (mesaj/acil kuyruğu, okuma önbelleği) | P1 | Orta | F04, F05 | SFR-071 | Bitti |
| F11 | Ayrılışta cari mutabakat | P2 | Düşük | F04 | SFR-023 | Bitti |
| F12 | Devreye alma (gerçek cihaz testi, eğitim, tüm şoförlere geçiş) | P0 (son) | Orta | F01–F10 | SFR-002, 072 | Bitti (gerçek cihaz testi ve yüklü testler geçiş öncesi, başka bilgisayarda) |

Sıra: F00 → F01 → F02 → F03 → F04 → F05 → F06 → F07 → F08 → F09 → F10 → F11 → F12. F03 ile F09, F01'den sonra paralel yürüyebilir; makine kaynak kuralı nedeniyle **ağır doğrulamalar paralel çalıştırılmaz**.

### 24.2 Görev listesi

Durum değerleri: `Bekliyor` · `Devam` · `Bitti` · `Engelli` (engel nedeni yazılır). Her görev bitince bu tablo güncellenir.

**F00 — Ön kontroller (yalnız inceleme, sonuç bu belgeye yazılır)**

| ID | Görev | Durum |
|---|---|---|
| SFR-F00-001 | Şoför cari/kazanç ekranı ve finans cari ekranı dövizli hareketi nasıl gösteriyor; "TL karşılığı + döviz ayrıntı" hangi kurla, ekranlarda çelişki yaratır mı? Sonuç → A-6 | Bitti |
| SFR-F00-002 | Kazanç kodundaki "ilk seferde resmi maaş mahsubu" yorumu DA-23 ile uyumlu mu? Sonuç → A-7 | Bitti |
| SFR-F00-003 | Sevkiyat belge türlerinde CMR, irsaliye, POD'un kodlarını/kaynaklarını belirle (`shipment_document`, `shipment_document_type`, `proof_of_delivery`, e-irsaliye) | Bitti |
| SFR-F00-004 | `compliance_document` şoför türlerinde uyarı günü kaynağını belirle (SFR-052) | Bitti |
| SFR-F00-005 | Şoför kullanıcısını **oluşturma** (yalnız bağlama değil) hangi izni istiyor; Filo Müdürü yapabiliyor mu (SFR-005) | Bitti |

**F01 — PWA temeli ve bağlantı**

| ID | Görev | Durum |
|---|---|---|
| SFR-F01-001 | Manifest: PNG 192/512, maskable ikon, `id`; `index.html`'e `apple-touch-icon` ve iOS açılış görselleri | Bitti |
| SFR-F01-002 | Servis çalışanı güncelleme bildirimi ("Yeni sürüm var — Yenile"); önbellek adı sürümlü | Bitti |
| SFR-F01-003 | `/driver` ↔ `/hesabim` karşılıklı bağlantı (üst/alt çubuk), Acil Konum düğmesi için ortak yer (düğme F05'te bağlanır) | Bitti |
| SFR-F01-004 | Metinleri tek kaynağa taşıyan dil altyapısı; yalnız Türkçe metin dosyası | Bitti |
| SFR-F01-005 | Cihaz uygunluğu: iOS < 16.4 / Android < 10 için uyarı; iOS'ta "Ana ekrana ekle" rehberi (ilk giriş) | Bitti |
| SFR-F01-006 | Şoför hesabı açma/kapatma: Yönetici + Filo Müdürü. Filo Müdürü için şoför kartından **yalnız `DRIVER` rollü** hesap açma/kapatma yolu (tam `USER_MANAGE` verilmez; A-10 teyidi) | Bitti |

**F02 — Bildirim**

| ID | Görev | Durum |
|---|---|---|
| SFR-F02-001 | `in_app_notification` + `push_subscription` tabloları (sıradaki V) | Bitti |
| SFR-F02-002 | VAPID anahtarları (gizli paket/ortam değişkeni; repoya girmez), Web Push gönderici servis; geçersiz abonelik (404/410) iptal edilir | Bitti |
| SFR-F02-003 | Abone ol/çık uçları (oturumdaki kullanıcıya bağlı); izin isteği yalnız kullanıcı dokunuşuyla | Bitti |
| SFR-F02-004 | Servis çalışanında `push` ve `notificationclick` (ilgili ekrana gider); rozet sayısı | Bitti |
| SFR-F02-005 | Bildirim konuları: mesaj, avans/masraf onay-ret, acil konum yanıtı, evrak süresi; mevcut e-posta tercih tablosuyla birlikte çalışır | Bitti |
| SFR-F02-006 | Bildirimler ekranı (liste, okundu); 60 sn yoklama korunur | Bitti |

**F03 — Sefer adımları**

| ID | Görev | Durum |
|---|---|---|
| SFR-F03-001 | Şoförün durak `ARRIVED`/`COMPLETED` yapabilmesi (yalnız kendi seferi), olay kaydıyla | Bitti |
| SFR-F03-002 | Sunucuda sıra zorunluluğu (çok duraklı sefer dahil); `BREAK`/`UNLOADED` sıra dışı | Bitti |
| SFR-F03-003 | Son adımı 10 dk içinde geri alma = düzeltme olayı; durum değiştiren adımda önceki durum olayla geri gelir | Bitti |
| SFR-F03-004 | "Seferi bitirdim" olayı; `CLOSED` sonrası şoför yazımları reddedilir | Bitti |
| SFR-F03-005 | Ofiste adım düzeltme (mevcut uç + düzeltme olayı) ve sefer zaman çizelgesi | Bitti |
| SFR-F03-006 | `/hesabim` geçmiş seferler: tüm geçmiş, ay akordeonu, yalnız kendi ücreti/masrafı | Bitti |
| SFR-F03-007 | `/driver` sefer detayında 5 adım düğmeleri (yalnız sıradaki etkin), geri al düğmesi (10 dk sayacı) | Bitti |

**F04 — Sohbet**

| ID | Görev | Durum |
|---|---|---|
| SFR-F04-001 | Mesaj, sürüm, okundu, duyuru tabloları; `client_op_id` tekilliği | Bitti |
| SFR-F04-002 | Şoför uçları: genel akış, sefer bağlamı, bağlamlı gönderim, 5 dk düzenleme, geri çekme, okundu | Bitti |
| SFR-F04-003 | Ek: fotoğraf + PDF; mesaj eki için dosya politikası (ClamAV, 20 MB mevcut kurallar) | Bitti |
| SFR-F04-004 | Ofis uçları: tüm ofis rolleri (A-5 teyidiyle), duyuru gönderme | Bitti |
| SFR-F04-005 | Masraf ve avans detayında bağlamlı mesaj alanı (aynı kayıt) | Bitti |
| SFR-F04-006 | Şoför arayüzü: genel sohbet + sefer başlıkları akordeonu; "düzenlendi"/"geri çekildi" görünümü | Bitti |
| SFR-F04-007 | Şoför Masası (ofis): şoför listesi + okunmamış, genel akış, son iki sefer akordeonu, duyuru | Bitti |
| SFR-F04-008 | Yeni mesajda push + uygulama içi bildirim (F02) | Bitti |
| SFR-F04-009 | A-5 kararı: Şoför Masası ve ofis sohbet uçlarında iş yeri kapsamı kaldırılır; tüm ofis kullanıcıları tüm şoförleri görür | Bitti |

**F05 — Acil konum**

| ID | Görev | Durum |
|---|---|---|
| SFR-F05-001 | Acil konum tablosu + uç (idempotent; sunucu zamanı ve yaş hesabı sunucuda) | Bitti |
| SFR-F05-002 | İstemci: `maximumAge: 0`, yüksek doğruluk; ≤ 200 m ve ≤ 2 dk değilse uyarı + "yaklaşık" etiketi; açıklama alanı | Bitti |
| SFR-F05-003 | Sohbette kırmızı satır + OSM harita bağlantısı; Şoför Masası'nda vurgulu acil kutusu | Bitti |
| SFR-F05-004 | Push + e-posta: Operasyon ve Filo rolleri | Bitti |
| SFR-F05-005 | 5 dk konum paylaşımı: takip cihazlı araçta (`tracking_provider_id` + `tracking_device_serial`) kapalı ve gizli; diğerlerinde mevcut hali | Bitti |

**F06 — Masraf ve cari**

| ID | Görev | Durum |
|---|---|---|
| SFR-F06-001 | Masrafa en çok 6 görsel (A-2 teyidi); mevcut tek dosya alanıyla geriye uyum | Bitti |
| SFR-F06-002 | Reddedileni yeni kayıtla yeniden gönder (eskisine bağ, eski korunur) | Bitti |
| SFR-F06-003 | Kapanmış sefere masraf: ofis onayı zorunlu; onay mevcut sefer kârı düzeltme akışıyla | Bitti |
| SFR-F06-004 | Masraf durum geçmişi (ekleme-yalnız) + avans olaylarının şoföre gösterimi | Bitti |
| SFR-F06-005 | Cari ve kazanç ekranı TL karşılığı + döviz ayrıntı: finans carisiyle aynı kaynak (`tlBalance`, işlem günü kurları), aynı etiket "TL karşılığı"; kazanç sorgusuna `tl_amount` toplamı eklenir (F00-001) | Bitti |
| SFR-F06-007 | A-2 kararı: masraf dosyalarına PDF (JPEG/PNG/PDF, en çok 6) | Bitti |
| SFR-F06-006 | Eskimiş yorumları düzelt: `DriverEarningsDtos` sefer ücreti alanı ve `TripFeeAccrual.officialOffset` açıklaması (F00-002) | Bitti |

**F07 — Zimmet**

| ID | Görev | Durum |
|---|---|---|
| SFR-F07-001 | Teslim aldım: onay → fotoğraf/belge zorunlu yükleme; dosya olmadan kayıt oluşmaz | Bitti |
| SFR-F07-002 | İade/hasar/kayıp talebi (fotoğraf isteğe bağlı), talep zimmeti değiştirmez | Bitti |
| SFR-F07-003 | Filo Müdürü onayı (Şoför Masası kuyruğu); kesinti tutarı onaydan önce şoföre gösterilir; onayla mevcut kapanış akışı | Bitti |
| SFR-F07-004 | Talep olaylarının sohbete bağlamlı sistem mesajı olarak düşmesi | Bitti |

**F08 — Evraklarım**

| ID | Görev | Durum |
|---|---|---|
| SFR-F08-001 | İki belge sisteminden şoföre ait kayıtların tek listede okunması (salt okuma birleşimi) | Bitti |
| SFR-F08-002 | Şoför yükleme → başvuru kaydı; onay/ret (gerekçe) Filo Müdürü + PATRON (A-4 teyidi) | Bitti |
| SFR-F08-003 | Onayda ilgili belge tablosuna yeni sürüm; eskisi silinmez | Bitti |
| SFR-F08-004 | Süre hatırlatma push'u: personel evrakında türün `warning_days` değeri, uyum belgesinde firma ayarı `reminderDays` (F00-004); günde bir kez, tekrar göndermez | Bitti |
| SFR-F08-005 | Şoför Masası evrak onay kuyruğu | Bitti |

**F09 — Sefer belgeleri**

| ID | Görev | Durum |
|---|---|---|
| SFR-F09-001 | Dosya erişimi: sefere atanmış şoför yalnız CMR (`shipment_document` CMR PDF'i), sevkiyata **yüklenen irsaliye** dosyası (yeni hazır yükleme türü `WAYBILL` "İrsaliye") ve POD (imza + teslim fotoğrafı) açar (F00-003, A-8, A-9). **Dikkat:** şoförün masraf fişleri de sevkiyata bağlı dosya olarak saklanıyor; erişim sevkiyatın bütün dosyalarına açılmaz, yalnız bu listeye | Bitti |
| SFR-F09-002 | Sefer detayında belge listesi; `canShare({files})` ile paylaş, yoksa indir | Bitti |
| SFR-F09-003 | Evraklarım'da paylaş düğmesi olmadığının testi | Bitti |

**F10 — Çevrimdışı**

| ID | Görev | Durum |
|---|---|---|
| SFR-F10-001 | Mesaj ve acil konum mevcut idempotent kuyruğa; acil kayıt gecikmeli gönderimde etiket alır | Bitti |
| SFR-F10-002 | Sefer ve cari verisi okuma önbelleği (IndexedDB), "son güncelleme" zamanı görünür | Bitti |
| SFR-F10-003 | Gönderilmemiş kayıt göstergesi; `online` olayında ve açılışta boşaltma (iOS'ta Background Sync yok) | Bitti |
| SFR-F10-004 | Çıkışta önbellek ve kuyruk temizliği (gönderilmemiş kayıt varsa uyarı) | Bitti |

**F11 — Ayrılış mutabakatı**

| ID | Görev | Durum |
|---|---|---|
| SFR-F11-001 | Ayrılış sürecinde şoföre ekstre + "Mutabıkım / İtirazım var" (A-3 teyidi) | Bitti |
| SFR-F11-002 | Ekleme-yalnız kayıt; bakiye defterden, saklanmaz | Bitti |

**F12 — Devreye alma**

| ID | Görev | Durum |
|---|---|---|
| SFR-F12-001 | Gerçek cihaz test listesi: iOS 16.4+ ana ekran, iOS Safari, Android 10+ Chrome; push, paylaşım, konum, çevrimdışı | Bitti (liste: `docs/devreye-alma/15_SOFOR_CIHAZ_TEST_LISTESI.md`; yürütme geçiş öncesi) |
| SFR-F12-002 | Şoför kısa kullanım kılavuzu (ana ekrana ekleme, bildirim izni, acil konum) | Bitti (`docs/devreye-alma/16_SOFOR_KULLANIM_KILAVUZU.md`) |
| SFR-F12-003 | Tüm şoförlere aynı anda geçiş (SFR-072): hesapların toplu açılması, ilk gün destek planı, geri dönüş yolu (yeni özellikleri kapatan kiracı ayarı) | Bitti (kararlar 2026-12-20: toplu hesap kullanıcı adıyla; geri dönüş ayarı yazılmadı; plan `docs/devreye-alma/17_SOFOR_GECIS_GUNU.md`) |

### 24.3 Test stratejisi (makine kaynak kuralı: paralel ağır komut yok)

- **Görev sırasında:** yalnız ilgili IT sınıfı (`mvn -B -f backend/pom.xml -Dit.test=<Sınıf> verify` benzeri tek sınıf) ve ilgili vitest dosyası (`--maxWorkers=2`).
- **Faz sonunda (orta kapı):** fazın bütün yeni/etkilenen IT'leri + `npm run lint && npm run format:check` + ilgili vitest klasörü + `npm run build`.
- **Tam doğrulama** (`mvn verify` ~9–15 dk, tam vitest): yalnız F05 sonunda ve F12 öncesinde.
- Her fazda zorunlu test türleri: başka şoförün kaydına erişim reddi; aynı `client_op_id` ile ikinci istekte yeni kayıt oluşmaması; silme yerine ekleme; para tutarı yazan her yolun yalnız `LedgerService`/`FundLedgerService` üzerinden geçmesi.
- CI eşikleri: JaCoCo satır %93, dal %76.

### 24.4 Faz test raporu şablonu (her faz sonunda bu bölümün altına eklenir)

```
#### Faz Fxx test raporu — YYYY-AA-GG
- Çalıştırılan komutlar ve sonuçları (geçen/kalan sayısı):
- Yeni testler:
- Bilinen kararsız (flaky) testler ve gerekçe:
- Açık kalan konular / kullanıcıya sorulanlar:
- Commit:
```

### 24.5 Faz F00 raporu — 2026-12-19

Yalnız inceleme yapıldı; kod, veritabanı ve ekran değişmedi. Docker kapalı olduğu için veritabanı sorgusu çalıştırılmadı.

**SFR-F00-001 — Döviz gösterimi (SFR-024): sorun yok, (b) uygulanabilir.** ✅
- Her cari hareket satırı işlem günü kuruyla hesaplanmış `tl_amount` taşıyor (V3 `account_transaction`).
- Bakiye sorgusu (`FinanceRepositories` `BalanceRow`) para birimi başına bakiyeyle birlikte `tlBalance` döndürüyor. Finans cari ekranları bu değeri **"TL karşılığı"** etiketiyle gösteriyor (`pages/finance/AccountsPage.tsx`) ve cari listesinde para birimleri arasında TL toplamı alıyor (`zto/finans/pages/accounts/accountsListLogic.ts`).
- Şoförün `account-summary` ucu (`DriverAdvanceRequestService.accountSummary`) **aynı sorguyu** kullanıyor ama `tlBalance`'ı atıyor; işaret de aynı (borç − alacak). Kazanç ucu (`DriverEarningsService`) satırları para birimine göre ayırıyor, TL karşılığı yok.
- Sonuç: şoför ekranında aynı `tlBalance` ve aynı etiket kullanılırsa finans ekranıyla çelişki olmaz. Koşul: TL karşılığı **işlem günü kurlarıyla**dır, bugünkü kurla değerleme değildir (bilanço raporundaki `asOf` değerlemesinden farklıdır); ekranda bu not yazılır. Kur farkı kararı (rapor + elle onaylı belge) değişmez.

**SFR-F00-002 — Resmi maaş mahsubu ↔ DA-23: hesap uyumlu, iki yorum eskimiş.** ✅
- `TripFeeService.resync` her seferi **tam ücretle** yazıyor (`officialOffset` = 0).
- Resmi maaş, ödeme gününün kuruyla sefer hak edişinden düşüyor: `PayrollService.feeObligation` (cari tarafı) ve `TourSheetService.officialSalaryOffsets` (ayın ilk tur kartı, `PAYMENT_FX_OUT` tutarı).
- Sefer ücretli şoförde resmi maaş tahakkuku cariye ayrıca yazılmıyor (`PayrollService.feeCovered`), kazanç ekranında çift sayım yok.
- Eskimiş yorumlar: `DriverEarningsDtos` (sefer ücreti alanı: "ilk seferde resmi maaş mahsubu sonrası") ve `TripFeeAccrual` (`officialOffset` "ayın ilk seferinde düşülen resmi maaş"). Düzeltme → SFR-F06-006.
- ⚠️ Eski kayıtlarda sıfırdan farklı `official_offset` kalıp kalmadığı veritabanında sorgulanmadı.

**SFR-F00-003 — CMR, irsaliye, POD kaynakları.** ✅
| Belge | Kaynak | Şoföre gösterim |
|---|---|---|
| CMR | `shipment_document` (`type = CMR`, `DRAFT/ISSUED`), PDF: `GET /api/v1/.../documents/{id}/pdf` | CMR PDF'i |
| İrsaliye | `shipment_document` (`type = WAYBILL`); ayrıca Uyumsoft e-irsaliyesi (`EDocumentService`, `EIRSALIYE`) | `WAYBILL` PDF'i; e-irsaliye açık (A-8) |
| POD | `proof_of_delivery` kaydı + imza ve teslim fotoğrafı (sevkiyata bağlı görsel dosyalar); POD PDF'i **yok** | imza + fotoğraf; "Teslim evrakı" yüklemeleri açık (A-9) |
- Ofisin türüyle yüklediği dosyalar `shipment_file_info` + kiracı tanımlı `shipment_document_type` (hazır türler: `WEIGHBRIDGE`, `DELIVERY_DOCUMENT`, `BREAKDOWN`, `INVOICE_RECEIPT`, `OTHER`); hazır türlerde CMR veya irsaliye yok.
- Güvenlik notu: şoför masraf fişi de (`storeImage(..., "masraf", ...)`) sevkiyata bağlı dosya olarak saklanıyor. F09'da erişim sevkiyatın tüm dosyalarına açılırsa şoför başka şoförün fişini görebilir; erişim yalnız listedeki belgelerle sınırlanmalı.

**SFR-F00-004 — Evrak uyarı günü kaynağı (SFR-052).** ✅
- Personel evrakı (`driver_document`): türde `warning_days` var (V45, varsayılan 30).
- Uyum belgesi (`compliance_document`): tür başına uyarı günü **yok**; alert modülü firma ayarlarındaki `reminderDays` (yaklaşan) ve `criticalDays` (kritik) değerlerini kullanıyor (`AlertService.compute`, `AlertContext`).
- Plan: şoföre giden push aynı eşikleri kullanır (SFR-F08-004).

**SFR-F00-005 — Şoför hesabını kim açabiliyor (SFR-005).** ✅
- Kullanıcı oluşturma/silme/şifre işlemleri `USER_MANAGE` istiyor (`IdentityAdminController`); bu izin tohum verisinde hiçbir role verilmemiş, yalnız PATRON (tüm izinler) taşıyor.
- Şoför kartındaki bağlama ucu (`PUT /api/v1/fleet/drivers/{id}/user`) `FLEET_EDIT` istiyor; Filo Müdürü'nde var ama yalnız **var olan** ve `DRIVER_APP` izinli bir kullanıcıyı bağlıyor; ayrıca `userScope.requireManageable` kontrolü var (⚠️ `USER_MANAGE` olmayan Filo Müdürü için sonucu testle doğrulanmadı).
- Sonuç: bugün Filo Müdürü şoför hesabı **açamıyor ve kapatamıyor**. SFR-005 (b) için dar kapsamlı yol gerekir (A-10, SFR-F01-006).

#### Faz F00 test raporu — 2026-12-19
- Çalıştırılan komutlar: yalnız kaynak kod ve migration incelemesi (grep/okuma); test çalıştırılmadı (kod değişikliği yok).
- Yeni testler: yok.
- Açık kalan konular: A-8, A-9, A-10 — kullanıcı 2026-12-19'da cevapladı (§23.1).
- Commit: yok (yalnız belge güncellendi).

### 24.6 Faz F01 raporu — 2026-12-19

| Görev | Yapılan |
|---|---|
| F01-001 | `scripts/generate-pwa-icons.py` (Pillow) `favicon.svg` tasarımından `public/icons/` altına PNG 192/512, maskable 512 (güvenli alan %70), `apple-touch-icon` 180 ve 6 iOS açılış görseli üretir. Manifest'e `id` ve PNG/maskable ikonlar; `index.html`'e `apple-touch-icon`, `apple-mobile-web-app-*` ve açılış görseli bağlantıları |
| F01-002 | `sw.js` artık kurulumda hemen devralmıyor; `SKIP_WAITING` iletisiyle devralır. Önbellek adı `blackrose-shell-<derleme kimliği>`: `vite.config.ts` içindeki `swBuildIdPlugin` derlemede `dist/sw.js`'e yazar. `src/pwa/serviceWorker.ts` bekleyen sürümü yakalar, 30 dk'da bir ve sayfa görünür olunca günceller; "Yenile" ile bir kez yenilenir, ilk kurulumda yenilemez |
| F01-003 | Sürücü ekranına "Hesabım" düğmesi (Hesabım'dan Sürücü'ye bağlantı zaten vardı). Acil Konum düğmesi F05'te iki kabuğun üst bildirim alanına bağlanacak |
| F01-004 | Dil altyapısı (`i18next`, `src/locales/tr`) zaten vardı ve şoför ekranları kullanıyor; yeni metinler yalnız `locales/tr`'ye eklendi |
| F01-005 | `src/pwa/device.ts` (iOS ≥ 16.4, Android ≥ 10, iPadOS masaüstü kimliğinde engel yok) + `PwaNotices`: yeni sürüm, desteklenmeyen cihaz ve iOS tarayıcıda "Ana Ekrana Ekle" rehberi (bir kez kapatılır). Sürücü ve Hesabım kabuklarında |
| F01-006 | Yeni izin `DRIVER_ACCOUNT_MANAGE` (V110 ile yalnız `FLEET_MANAGER`'a; PATRON tüm izinleri alır). `POST/DELETE /api/v1/fleet/drivers/{id}/account`: yalnız `DRIVER` rolüyle davet (rol yalnız `DRIVER_APP` taşımıyorsa 409 `DRIVER_ROLE_NOT_PLAIN`), kapatma yalnız sürücü-yalnız hesapta (409 `USER_NOT_DRIVER_ONLY`), oturumlar düşer, bağ kalkar. Şoför kartında "Hesap aç / Hesabı kapat" |

#### Faz F01 test raporu — 2026-12-19
- `mvn verify -Dit.test=AuthorizationIT,FinancialPermissionIT,DriverAppIT,DriverAccountIT`: 26/26 geçti (yeni `DriverAccountIT` 4 test).
- `vitest src/pwa src/pages/driver src/pages/selfservice DriverUserSection.test.tsx`: 8 dosya, 63/63 geçti (yeni: `device.test.ts` 4, `serviceWorker.test.ts` 3, `PwaNotices.test.tsx` 4, `DriverUserSection.test.tsx` 2).
- `npm run lint`: 0 hata (1 eski uyarı, `ExpenseItemInvoicesPage.tsx`); `format:check` temiz; `build` başarılı, `dist/sw.js` içinde derleme kimliği doğrulandı.
- Gerçek cihazda ikon/açılış görseli ve güncelleme akışı denenmedi (F12-001).
- Commit: F01 commit'i.

### 24.7 Faz F02 raporu — 2026-12-19

| Görev | Yapılan |
|---|---|
| F02-001 | V111: `app_notification` (silinmez, `read_at`), `push_subscription` (iptalde `revoked_at`; etkin adres tekil) |
| F02-002 | Kütüphanesiz Web Push: `WebPushCrypto` (RFC 8291 / aes128gcm, RFC 8291 örneğini birebir üretir), `Vapid` (ES256 JWT), `PushDispatcher` (işlem sonrası, ayrı iş parçacığı; 404/410'da abonelik iptali). Anahtarlar `PUSH_VAPID_PUBLIC_KEY`/`PUSH_VAPID_PRIVATE_KEY` (üretim: `EcKeys` main); boşsa push kapalı, uygulama içi bildirim çalışır. Abonelik adresi yalnız bilinen push servisleri (https) — sunucu tarafı istek sahteciliğine karşı |
| F02-003 | `GET /notifications/push/config`, `POST /notifications/push/subscribe`, `POST /notifications/push/unsubscribe` (kimlik oturumdan); ön yüzde `src/pwa/push.ts`, izin yalnız düğmeyle. Çıkışta ve şoför hesabı kapanınca abonelik kalkar |
| F02-004 | `sw.js`: `push` (başlık, metin, acilse kalıcı, rozet sayısı) ve `notificationclick` (yalnız aynı kökene gider, açık pencereyi odaklar) |
| F02-005 | Bağlanan konular: masraf kararı (`ExpenseDecisionNotifier`) ve avans onay/ret/ödeme (`DriverAdvanceChangedEvent` → `AdvanceDecisionNotifier`). Mesaj, acil konum yanıtı ve evrak süresi kendi fazlarında (F04, F05, F08) bağlanacak. E-posta tercihleri değişmedi |
| F02-006 | `/driver/notifications` ekranı (okunmamış vurgulu, dokununca okunur ve bağlantıya gider, tümünü okundu say, bildirim aç/kapat kartı); Sürücü ve Hesabım kabuklarında okunmamış sayısı; 60 sn yoklama korunur |

#### Faz F02 test raporu — 2026-12-19
- Birim: `WebPushCryptoTest` 3 (RFC 8291 örneği birebir), `VapidTest` 2 — geçti.
- `mvn verify -Dit.test=DriverAdvanceRequestIT,ApprovalInboxIT,DriverExpenseOfficeIT,DriverAppIT,PushNotificationIT,DriverAccountIT`: 29/29 geçti (yeni `PushNotificationIT` 3: adres/anahtar doğrulaması, avans kararında gelen kutusu + şifreli push, 410'da abonelik iptali).
- `vitest src/pwa src/pages/driver src/pages/selfservice`: 9 dosya, 67/67 geçti (yeni `push.test.ts` 4, `DriverNotificationsPage.test.tsx` 2).
- `lint` 0 hata (1 eski uyarı), `format:check` temiz, `build` başarılı.
- Gerçek push servisine (FCM/Apple/Mozilla) gönderim ve iOS ana ekran bildirimi gerçek cihazda denenmedi → F12-001. Üretimde VAPID anahtarı tanımlanmalı (gizli paket).

### 24.8 Faz F03 raporu — 2026-12-19

| Görev | Yapılan |
|---|---|
| F03-001 | Şoför "yükleme noktasına ulaştım" ve "müşteriye ulaştım" adımlarında sıradaki bekleyen yükleme/teslim durağı ulaşıldı olur; "yükleme tamamlandı" ulaşılmış yükleme durağını, teslim tutanağı ulaşılmış teslim durağını tamamlar (mevcut durak servisinin kuralları ve geçmiş kaydıyla). Durağı olmayan seferde yalnız olay yazılır |
| F03-002 | `TripSteps` (saf kural) + `TripStepService`: sıra sunucuda zorunlu (409 `STEP_OUT_OF_ORDER`); aşama, düzeltilmemiş son adım olayından ve sevkiyat durumundan hesaplanır (ofisin ilerlettiği sefer de doğru görünür), saklanmaz. Çok yükleme duraklı seferde "yükleme noktasına ulaştım" tekrar edilebilir. Mola ve boşaltma sıra dışı. Sevkiyat satır kilidiyle eşzamanlı adım sırayı bozamaz |
| F03-003 | `POST /driver/trips/{id}/undo` (istemci anahtarıyla idempotent): yalnız son adım, sunucu kayıt zamanından 10 dk içinde; ilk olay silinmez, `CORRECTION` olayı yazılır (V112 `corrects_event_id`), varış adımının durağı bekliyor durumuna döner. ⚠️ Karar uygulanırken daraltıldı: şoför yalnız varış adımlarını ve "seferi bitirdim"i geri alabilir; "yükleme tamamlandı" (sevkiyat durumunu değiştirir) ve teslim tutanağı (belge) şoför tarafından geri alınamaz, ofis düzeltir |
| F03-004 | `FINISHED` olayı (sevkiyat durumu değişmez); `CLOSED`/`CANCELLED` seferde şoför olayı ve teslim 409 `TRIP_CLOSED`. "Yola çıktım" adımı kalktığı için müşteriye varış, yüklenmiş seferi otomatik "yolda" yapar (eski `IN_TRANSIT` olayı hâlâ kabul edilir) |
| F03-005 | Ofis düzeltmesi mevcut durak durumu ucuyla yapılır; şoför adımları ve geri almalar sefer zaman çizelgesine "Sürücü: …" notu olarak düşer. Ayrı ofis ekranı yapılmadı (Şoför Masası F04) |
| F03-006 | Hesabım geçmiş seferleri zaten tarih sınırsız ve fiyatsızdı; ay başlıklarıyla gruplandı. Sefer detayına `myFees` (kendi etkin sefer ücreti tahakkuku) ve `myExpenses` (kendi masrafları ve durumu) eklendi; kâr ve müşteri fiyatı yok |
| F03-007 | Sürücü sefer ekranında sunucunun verdiği sıradaki adım düğmeleri, "Geri al (… dk)" düğmesi ve tüm adımlar bitince bilgi notu; çevrimdışı bekleyen adım sıradaki adımı cihazda ilerletir. Eski önbellekte `steps` yoksa eski düğmeler kalır. Sürücü sefer kartı yanıtına `steps` alanı eklendi (geriye uyumlu) |

#### Faz F03 test raporu — 2026-12-19
- Birim: `TripStepsTest` 4 — geçti.
- `mvn verify -Dit.test=DriverAppIT,DriverSelfServiceIT,DriverListIT,ShipmentStopIT,StopChargeWaitingIT`: 24/24 geçti. Yeni test: `DriverAppIT.tripStepsMoveStopsInOrderAndLastArrivalCanBeUndone` (sıra, durak etkileri, geri alma + idempotent anahtar, süre/izin, teslim ve bitiş). Sıra zorunluluğu nedeniyle `DriverAppIT`, `DriverListIT`, `DriverSelfServiceIT` testlerine varış adımları eklendi; `DriverSelfServiceIT` alan listesi korumasına `steps` eklendi.
- `vitest src/pages/driver src/pages/selfservice src/pwa`: geçti (yeni `tripSteps.test.ts` 4).
- `lint` 0 hata, `build` başarılı.
- Ofisin girdiği seferlerde (şoför uygulaması kullanılmadan) davranış değişmedi; ofis uçlarına dokunulmadı.

### 24.9 Faz F04 raporu — 2026-12-20

| Görev | Yapılan |
|---|---|
| F04-001 | V113: `driver_message` (şoför başına tek konuşma; isteğe bağlı sefer ve bağlam; `client_id` tekil; silme yok), `driver_message_version` (düzenlemede önceki metin), `driver_message_read` (kişi başına okundu) |
| F04-002 | Şoför uçları: `GET/POST /driver/messages` (genel, `shipmentId` ya da bağlam süzgeci; çok parçalı gönderim), `unread-count`, `read`; ortak `PUT /messages/{id}` (yalnız gönderen, 5 dk), `POST /messages/{id}/retract` (yalnız gönderen; şoförde metin gizlenir, ofiste kalır). Aynı istemci anahtarı ikinci satır açmaz |
| F04-003 | Ek: yalnız PNG/JPEG/PDF (içerikten tanınır), en çok 10 MB, ClamAV taramalı `storeSubmitted`; `GET /messages/{id}/file` yalnız konuşmanın taraflarına. Ek dosyalar genel dosya uçlarından açılmaz |
| F04-004 | Ofis uçları (`/fleet/driver-messages/...`, `/fleet/drivers/{id}/messages`, `recent-trips`, `versions`, `announcements`): sürücü-yalnız kullanıcı 403 `OFFICE_ONLY`; ⚠️ A-5 cevabı beklenmeden plandaki varsayılan uygulandı: mevcut iş yeri kapsamı (`branch_scope`) geçerli |
| F04-005 | Bağlam: `DRIVER_EXPENSE` ve `DRIVER_ADVANCE` (kayıt şoföre ait olmalı; sefer kayıttan türetilir). Şoför tarafında masraf ve avans kartlarında "Mesajlar" penceresi — yazılan mesaj aynı satır olarak genel akışta ve sefer sohbetinde görünür. Ofis bu mesajları Şoför Masası'nda görür; ofisin masraf/avans onay ekranlarına ayrı bağlam penceresi eklenmedi |
| F04-006 | `/driver/messages`: genel akış + sefer başlıkları akordeonu (aktif seferler ve mesajı olan seferler), `?trip=` ile tek sefer sohbeti; sefer ekranında "Sefer sohbeti"; "düzenlendi", "geri çekildi", "okundu", duyuru ve acil işaretleri |
| F04-007 | Şoför Masası (`/driver-desk`, ofis menüsünde Lojistik altında, tüm ofis rolleri): aramalı konuşma listesi (okunmamış sayısı, okunmamış acil vurgusu), seçili şoförün akışı, son iki seferin sohbet akordeonu, duyuru gönderme |
| F04-008 | Ofisten şoföre mesaj ve duyuru uygulama içi bildirim + push (F02) üretir; şoför mesajı ofise push üretmez (Şoför Masası sayaçları) |

**Düzeltme (F01–F04 genelinde):** `OpenApiContractIT` depodaki `docs/api/openapi.json`'un güncelliğini şart koşuyor; F01–F03 commit'lerinde bu dosya güncellenmemişti (test o commit'lerde kırık kalırdı). F04 commit'inde şema `-Dopenapi.update=true` ile yeniden üretildi ve ön yüz sözleşme testine yeni tipler eşlendi.

#### Faz F04 test raporu — 2026-12-20
- `mvn verify -Dit.test=DriverChatIT`: 4/4 (tek kayıt + bağlam + okundu + ofis yanıtında bildirim; düzenleme sürümü, geri çekme görünürlüğü, sınırlar; ek türü ve erişim; duyuru).
- `mvn verify -Dit.test=OpenApiContractIT`: 2/2 (şema yenilendi).
- `vitest src/pages/chat src/pages/driver src/pages/selfservice src/components src/pwa src/api`: geçti (yeni `ChatThread.test.tsx` 3; menü sırası testine Şoför Masası eklendi; sözleşme testi 28/28).
- `lint` 0 hata, `format:check` temiz, `build` başarılı.

### 24.10 Faz F05 raporu — 2026-12-20

| Görev | Yapılan |
|---|---|
| F05-001 | V114 `driver_emergency_location` (etiket `NORMAL/APPROXIMATE/DELAYED` CHECK; `client_id` tekil, tekrar gönderim ikinci kayıt açmaz). `POST /api/v1/driver/emergency`; sunucu zamanı ve konum yaşı sunucuda hesaplanır |
| F05-002 | `src/pwa/emergency.ts`: `maximumAge: 0`, yüksek doğruluk; doğruluk > 200 m ya da konum > 2 dk ise uyarı ve "yaklaşık" etiketi; açıklama alanı. Acil düğmesi şoför uygulamasında ve Hesabım'da |
| F05-003 | Acil kayıt sohbete kırmızı `EMERGENCY` satırı (bağlam `EMERGENCY_LOCATION`) ve OSM harita bağlantısıyla düşer; Şoför Masası'nda okunmamış acil vurgulu |
| F05-004 | İş yeri kapsamındaki `SHIPMENT_DISPATCH` ya da `FLEET_EDIT` sahiplerine acil uygulama içi bildirim + push; anlık e-posta yeni `NotificationTopic.DRIVER_EMERGENCY` (`FLEET_VIEW`) ile |
| F05-005 | Takip cihazlı araçta (`tracking_provider_id` + seri no) `POST /driver/positions` 409 `TRACKING_DEVICE`; sefer yanıtında `trackedByDevice`; tüm yoldaki seferler cihazlıysa "Konumumu paylaş" anahtarı gizli |

Açık: A-1 (acil konum saklama süresi) cevapsız; varsayılan uygulandı — kayıt silinmez.

#### Faz F05 test raporu — 2026-12-20
- `EmergencyRulesTest` 2/2, `EmergencyIT` 1/1 (sütun adı hatası `accuracy_m` düzeltildi), `DriverSelfServiceIT` 3/3, `NotificationIT` 1/1, `OpenApiContractIT` 2/2.
- `vitest src/pwa src/pages/driver src/pages/selfservice src/pages/account`: 74/74; lint 0 hata; build başarılı.
- Tam `mvn verify` ilk denemesi geçersiz sayıldı: koşu sürerken F06 Java dosyaları düzenlendi, editörün otomatik derlemesi `target/classes`'ı temizledi ve sonraki testlerde kiracı şeması boş kaldı ("No migration necessary"). Düşen testler (ör. `PersonnelPanelPerformanceIT`) ayrı koşuda geçti. Tam doğrulama F05 + F06 birlikte yeniden koşuldu (aşağıda, F06 raporu).

### 24.11 Faz F06 raporu — 2026-12-20

| Görev | Yapılan |
|---|---|
| F06-001 | V115 `driver_expense_file` (masraf başına sıra 1–6); eski `receipt_file_id` ilk dosya olarak kalır ve geri doldurulur. Şoför ucu aynı `receipt` alanında en çok 6 dosya alır (fazlası 400 `TOO_MANY_FILES`); PNG/JPEG/PDF (A-2 kararı, 2026-12-20; tür içerik imzasından tanınır, PDF küçültülmeden gider; imza, teslim fotoğrafı ve tahsilat fişi yine yalnız görsel). Şoför kendi dosyasını `GET /driver/expenses/{id}/files/{fileId}` ile açar; ofis inceleme ekranında her dosya ayrı "Fiş n" düğmesi |
| F06-002 | `resubmitOf` ile yeniden gönderim: yalnız şoförün kendi **reddedilmiş** masrafı (409 `EXPENSE_NOT_REJECTED`), bir kez (409 `EXPENSE_ALREADY_RESUBMITTED`, ayrıca kısmi tekil indeks). Yeni kayıt eskisine `resubmits_id` ile bağlı; eski kayıt ve ret gerekçesi değişmez. Şoför listesinde "Düzelt ve yeniden gönder" formu eski alanlarla açılır |
| F06-003 | Ofisin kapattığı (`CLOSED`) sefere girilen masraf `after_close` ile işaretlenir ve her masraf gibi onaya düşer; onay mevcut `TripFinanceService.addCost` akışıyla sefer giderine yazılır (kapanmış sefere gider P9-B5 ile zaten açık). Şoförde ve ofis inceleme ekranında "Kapanmış sefer" etiketi |
| F06-004 | V115 `driver_expense_event` (ekleme-yalnız: `SUBMITTED/RESUBMITTED/APPROVED/REJECTED`, not, şoför/ofis ayrımı); eski kayıtlar için gönderim ve karar satırı geri dolduruldu. Avans geçmişi: `GET /driver/advance-requests/{id}/events` (yalnız kendi talebi; işlemi yapanın adı verilmez). Şoför masraf kartında geçmiş listesi, avans kartında "Geçmiş" |
| F06-005 | `account-summary` bakiyesine `tlAmount` (finans carisindeki `tlBalance`, aynı sorgu), kazanç satırına `tlRemaining` (hareketlerin `tl_amount` toplamı). Ekranda yalnız dövizli satırda "TL karşılığı" ve "işlem günü kurlarıyla; bugünkü kurla değerleme değildir" notu |
| F06-006 | `DriverEarningsDtos.tripFee` ve `TripFeeAccrual` yorumları DA-23'e göre düzeltildi |

#### Faz F06 test raporu — 2026-12-20
- `DriverAppIT` 9/9 (yeni: 7 görsel 400, 2 görsel ve ofiste `fileIds`, yeniden gönderim kuralları, geçmiş, şoförün kendi görseli / başka masrafın dosyası 404, kapanmış sefere masraf ve onayı), `DriverExpenseOfficeIT` 5/5, `ApprovalInboxIT` 6/6, `DriverSelfServiceIT` 3/3, `DriverExpenseReviewServiceTest` 1/1.
- `DriverEarningsIT` 2/2 (`tlRemaining` = defterin `tl_amount` toplamı; izinsiz kullanıcıda null), `DriverAdvanceRequestIT` 4/4 (`tlAmount`, şoför avans geçmişi), `PerformanceScoreIT` 7/7, `PersonnelPanelPerformanceIT` 4/4, `OpenApiContractIT` 2/2 (şema yenilendi).
- vitest `src/pages/driver src/pages/selfservice src/pages/operations src/pages/chat src/pwa src/api`: 46 dosya / 310 test (yeni `ExpenseDialog.test.tsx` 2, `BalanceAmount.test.tsx` 2, kuyrukta çoklu dosya testi). Tip denetimi, lint ve biçim temiz.
**A-2 / A-5 ekleri (2026-12-20):**

| # | Ne yapıldı |
|---|---|
| SFR-F06-007 | Masraf yüklemesi `%PDF` imzalı dosyayı `application/pdf` olarak saklar; diğer şoför yüklemeleri yalnız PNG/JPEG. Ön yüzde dosya seçici PDF de alır, PDF `shrinkImage`'dan geçmez ve `fis.pdf` adıyla gider. `DriverAppIT` 3 dosyalı (biri PDF) masrafı ve PDF'in `application/pdf` olarak açılmasını; `ExpenseDialog.test` ve `driverQueue.test` PDF yolunu dener |
| SFR-F04-009 | `DriverMessageService` konuşma listesi, duyuru ve ofis sohbet uçlarında iş yeri süzgeci kaldırıldı (ofis izni şartı kalır). Acil konum uyarısı da artık iş yerinden bağımsız: sefer yönetme ya da filo düzenleme izni olan herkese gider (Şoför Masası'nda herkes acil satırını gördüğü için). `DriverChatIT.officeUserLimitedToAnotherBranchStillSeesEveryDriver` |

- Tam doğrulama (F05 + F06): yarıda kaldı. Sunucu `verify` yaklaşık 289 test sınıfını hatasız geçtikten sonra Docker Desktop kilitlendi (bellek). A-2/A-5 sonrası sunucu testleri (DriverAppIT, DriverChatIT, EmergencyIT) **çalıştırılmadı**; kullanıcı 2026-12-20'de "testleri atla" dedi. Ön yüz: lint, biçim, 2954 test ve build geçti. ⚠️ Sonraki ilk Docker'lı oturumda tam `verify` koşulmalı.

### 24.12 Faz F07 raporu — 2026-12-20

| # | Ne yapıldı |
|---|---|
| F07-001 | V116: zimmete `driver_received_at` + `driver_received_file_id` (ikisi birlikte dolar). `POST /driver/assets/{id}/receive` dosya ister (yoksa 400 `FILE_REQUIRED`); tekrar çağrı ilk kaydı döner. Dosya zimmetin belgeleri arasında (`ASSET_ASSIGNMENT`) saklanır; ofis mevcut belge listesinden görür. Şoför kendi zimmetinde `receivedAt` görür |
| F07-002 | `fleet_asset_request`; `POST /driver/assets/{id}/requests` (clientId, tür İade/Hasar/Kayıp, açıklama, isteğe bağlı JPEG/PNG/PDF). Zimmet başına tek açık talep (409 `ASSET_REQUEST_OPEN`, kısmi benzersiz dizin); aynı clientId ikinci kayıt açmaz; talep zimmeti değiştirmez. `GET /driver/asset-requests` |
| F07-003 | Ofis: `GET /fleet/asset-requests` (FLEET_VIEW), `quote` / `approve` / `reject` (FLEET_EDIT). Kesinti yalnız hasar/kayıpta, FINANCIAL_VIEW ister; şoföre QUOTED olarak gösterilir. Onay `FleetAssetService.close`'u teklif edilen kesinti ve "cariye yaz" işaretiyle çağırır (kesinti yalnız kayıp/hurdada; cari yazımı tek motor `LedgerService` üzerinden mevcut akış). Şoför Masası'nın üstünde "Zimmet talepleri" kuyruğu |
| F07-004 | Talep, kesinti bildirimi, onay ve ret şoförün konuşmasına `ASSET_REQUEST` bağlamlı sistem mesajı olarak düşer; kararlar şoföre `ASSET_DECISION` bildirimi gönderir. Teslim aldım genel konuşmaya sistem satırı düşer |
| UI | Hesabım › Zimmetim: "Teslim aldım" (dosya seçilmeden onay pasif), "İade / hasar / kayıp bildir" (açık talep varken gizli), talep satırı, bildirilen kesinti uyarısı, bağlamlı sohbet düğmesi |

**Doğrulama:**
- Ön yüz: tsc, lint (1 eski uyarı), biçim, build; `SelfService.test` 30/30 (3 yeni), `AssetRequestQueue.test` 3/3, `contract.test` 12/12 geçti. Tam ön yüz test takımı bu fazda koşulmadı.
- Sunucu: derleniyor; yeni `AssetRequestIT` (2 senaryo) yazıldı ama **çalıştırılmadı** (Docker kilitli; kullanıcı "testleri atla" dedi).
- ⚠️ `docs/api/openapi.json` F07 şemaları ve uçları elle eklendi (Docker olmadan `OpenApiContractIT -Dopenapi.update=true` koşulamadı). Docker'lı ilk oturumda üretilip farkı kontrol edilmeli.

### 24.13 Faz F08 raporu — 2026-12-20

| # | Ne yapıldı |
|---|---|
| F08-001 | `GET /driver/documents`: iki belge sistemi birleştirilmeden tek listede. Uygunluk belgesinin şoför türlerinin hepsi (Ehliyet, SRC, Psikoteknik, Sürücü ADR, Sağlık; yoksa "Yok") ve personel evrakında zorunlu türler ile belgesi ya da başvurusu olanlar. Tür başına en geç bitişli belge; süre durumu (Geçerli / Süresi yaklaşıyor / Süresi doldu / Yok) tarihten hesaplanır, saklanmaz. Uyarı günü: personel evrakında türün `warning_days`, uygunluk belgesinde firma ayarı `reminderDays` |
| F08-002 | V117 `driver_document_submission` + `driver_document_submission_file` (1–3 dosya, JPEG/PNG/PDF). `POST /driver/documents/submissions`; dosyasız 400 `FILE_REQUIRED`, aynı türde incelemede başvuru varken 409 `DOCUMENT_SUBMISSION_OPEN`, aynı clientId aynı kaydı döner. Durumlar: Yüklendi/incelemede (SUBMITTED) → Onaylandı / Reddedildi (gerekçe zorunlu). Onay ve ret FLEET_EDIT (A-4 notu) |
| F08-003 | Onay mevcut belge servislerinden geçer (`FleetRegistryService.addDocument`, `PersonnelDocumentTypeService.addDocument`: aynı tarih kuralları ve iş yeri kapsamı) ve **yeni kayıt** ekler; eski belge silinmez. Başvuru yeni belgenin kimliğini tutar |
| F08-004 | `DocumentReminderJob` her sabah 08:30 (İstanbul), tek örnek, her etkin kiracı: hesabı olan şoförün geçerli belgesi uyarı penceresine girince (ya da süresi dolunca) bir kez `DOCUMENT_EXPIRY` push'u. Belge + bitiş tarihi başına tek kayıt (`driver_document_reminder`); yenilenen belge yeni bitişle yeniden hatırlatılır |
| F08-005 | Şoför Masası'nda "Evrak başvuruları" kuyruğu (dosya düğmeleri, onay, gerekçeli ret). Dosyalar yeni `DRIVER_DOCUMENT` sahip türünde (ofis FLEET_VIEW + şoförün iş yeri kapsamı; genel yükleme/silme kapalı); şoför kendi dosyasını `GET /driver/documents/submissions/{id}/files/{fileId}` ile açar. Başvuru ve kararlar `DRIVER_DOCUMENT` bağlamlı sohbet satırı ve `DOCUMENT_DECISION` bildirimi üretir |
| UI | Hesabım'a "Evraklarım" sekmesi (Zimmetim'den sonra): tür satırları, durum rozeti, red gerekçesi, "Yükle / Yenisini yükle" (incelemedeyken gizli), "Belge yükle" (tür seçerek), bağlamlı sohbet |

**Doğrulama:**
- Sunucu: derleniyor; `DocumentExpiryStateTest` 3/3 geçti (Docker'sız birim testi). `DocumentSubmissionIT` yazıldı ama **çalıştırılmadı** (Docker kilitli; kullanıcı "testleri atla" dedi). Hatırlatma işinin IT'si yok.
- Ön yüz: tsc, lint (1 eski uyarı), biçim, build; `selfservice` 34/34, `chat` + `contract` + `locales` 34/34 geçti.
- ⚠️ `openapi.json` F08 şemaları elle eklendi; Docker'lı ilk oturumda `OpenApiContractIT -Dopenapi.update=true` ile yeniden üretilmeli.

### 24.14 Faz F09 raporu — 2026-12-20

| # | Ne yapıldı |
|---|---|
| F09-001 | V118: hazır yükleme türü `WAYBILL` "İrsaliye" (aynı kodlu tür varsa hazır sayılır; "İrsaliye" adı doluysa "İrsaliye (yüklenen)"). `GET /driver/trips/{id}/documents` yalnız sabit liste: CMR (`shipment_document`), türü WAYBILL olan yüklemeler, türsüz `imza-*` / `teslim-foto-*` görselleri. `GET …/documents/cmr` PDF'i üretir; `GET …/documents/files/{fileId}` yalnız listedeki dosyayı açar (masraf fişi, kantar, "Teslim evrakı" 404). Sahiplik `CurrentDriver.requireOwnTrip`; ofis iş yeri kapsamı şoför yolunda uygulanmaz (`ShipmentDocumentService.cmrForDriver`) |
| F09-002 | Sefer detayında "Sefer belgeleri" listesi; "Paylaş" dosyanın kendisini `navigator.canShare({files})` ile paylaşır, desteklenmezse indirir; süreli bağlantı yok |
| F09-003 | Evraklarım'da "Paylaş" düğmesi olmadığı testle doğrulandı |

**Doğrulama (kullanıcı kararı 2026-12-20: faz başına yalnız basit test; yüklü testler fazlar bitince başka bilgisayarda):**
- Ön yüz: tsc, eslint, prettier; `pages/driver` + `pages/selfservice` + `contract.test` 83/83 (yeni `TripDocuments.test` 3).
- Sunucu: derleniyor. `DriverAppIT.driverOpensOnlyCmrWaybillAndPodFilesOfOwnTrip` yazıldı, **çalıştırılmadı** (Docker yükü kaldırmıyor). Yüklenen WAYBILL dosyasının listede göründüğü ayrıca denenmedi.
- ⚠️ `openapi.json` F09 şeması elle eklendi.

### 24.15 Faz F10 raporu — 2026-12-20

| # | Ne yapıldı |
|---|---|
| F10-001 | Kuyruğa `MESSAGE` ve `EMERGENCY` türleri. Şoför mesajı ve acil konum önce doğrudan gönderilir; ağ/sunucu hatasında **aynı istemci anahtarıyla** kuyruğa girer (sunucu ikinci kayıt açmaz). Kuyruktan giden acil kayıt `queued: true` taşır, sunucu "gecikmeli gönderildi" (`DELAYED`) etiketini verir (arka uçta zaten vardı). Sohbette bekleyen mesaj "Gönderilmeyi bekliyor" satırıyla görünür; acil pencerede "telefonda saklandı" uyarısı |
| F10-002 | `readThrough` okuma önbelleği (IndexedDB, anahtar `sahip#ad`, `{value, savedAt}`): sefer listesi ve cari özeti (Hesabım › Özet). Bağlantı yoksa son veri "Son güncelleme: …" zamanıyla gösterilir; 403/404 önbellekle örtülmez. IndexedDB kapalıysa önbellek sessizce devre dışı |
| F10-003 | Ortak `QueueNotices` (bekleyen sayısı + "Şimdi gönder", reddedilenler) ve `useQueueLifecycle` (açılışta, `online` olayında, dakikada bir boşaltma) hem sürücü ekranında hem Hesabım'da |
| F10-004 | Ortak çıkış: gönderilmemiş kayıt varsa onay sorulur; çıkışta o sürücünün kuyruğu ve tüm önbellek anahtarları silinir (`clearOwner`), push kapatılır |

**Doğrulama (yalnız basit test):** tsc, eslint, prettier, build; vitest `pages/driver`, `selfservice`, `chat`, `pwa`, `api`, `locales` 144/144 (yeni: `readThrough` 2, `clearOwner` 1, `sendOp` acil/mesaj 2). Arka uç değişmedi. Gerçek cihazda uçak modu denemesi F12 listesinde.

### 24.16 Faz F11 raporu — 2026-12-20

| # | Ne yapıldı |
|---|---|
| F11-001 | V119 `driver_reconciliation_event` (REQUESTED / AGREED / DISPUTED; itiraz gerekçe ister; şoför yanıtı istemci anahtarıyla tekil). Ofis (FLEET_EDIT) Şoför Masası'nda seçili şoför için "Ayrılış mutabakatı iste" der; şoföre push + bağlamlı sohbet mesajı. Hesabım › Özet'te şoför carisinin bakiyesi ve ekstresi (defterden, en çok 2000 satır) ve "Mutabıkım". İtiraz: sunucu ve ofis tarafı tam (gerekçe sohbete ve "Ayrılış mutabakatları" kuyruğuna düşer, "Düzeltildi, yeniden iste"); şoför ekranında düğme gizli (A-3) |
| F11-002 | Kayıt ekleme-yalnız; bakiye saklanmaz, yanıt anı (`created_at`) saklanır, ekstre o ana kadarki defterden yeniden üretilir. Açık istek varken ikinci istek 409 |

**Doğrulama (yalnız basit test):** arka uç derleniyor; `DriverReconciliationIT` yazıldı, **çalıştırılmadı** (Docker yükü). Ön yüz: tsc, eslint, prettier, build; vitest `selfservice`, `chat`, `api`, `locales` 88/88 (yeni: `SelfReconciliation.test` 2, `ReconciliationQueue.test` 2). ⚠️ `openapi.json` F11 uçları elle eklendi; `ContextType` ve bildirim türü enum'larına yeni değerler eklendi.

### 24.17 Faz F12 raporu — 2026-12-20

| # | Ne yapıldı |
|---|---|
| F12-001 | `docs/devreye-alma/15_SOFOR_CIHAZ_TEST_LISTESI.md`: C1 iOS ana ekran, C2 iOS Safari, C3 Android Chrome; kurulum, push, konum/acil, belge, çevrimdışı, sohbet/zimmet maddeleri. **Yürütülmedi** (gerçek cihaz gerekli) |
| F12-002 | `docs/devreye-alma/16_SOFOR_KULLANIM_KILAVUZU.md` |
| F12-003 | Kullanıcı kararları (2026-12-20): kullanıcı adı `sofor` + cep telefonu, ilk şifre = kullanıcı adı, ilk girişte değişim zorunlu, doğrulama yok, geri dönüş ayarı **yok**. `POST /fleet/driver-accounts/bulk` (DRIVER_ACCOUNT_MANAGE): hesabı olmayan, ayrılmamış, kapsamdaki şoförler; her şoför ayrı işlemde (biri reddedilse diğerleri açılır), telefon geçersizse gerekçeyle atlanır. Kullanıcı adı `user_code`'a yazılır; e-posta sütununa teslim edilmeyen `…@sofor.invalid` yer tutucu ve posta katmanı bu adreslere göndermez. Giriş: "@" içermeyen değer kullanıcı koduyla aranır (`LoginRequest.email` artık e-posta biçimi şartı taşımaz; ön yüz "E-posta ya da kullanıcı adı"). Filo › Sürücüler'de "Toplu hesap aç" + yazdırılabilir sonuç. Geçiş günü planı `17_SOFOR_GECIS_GUNU.md` |

**Doğrulama (yalnız basit test):** `DriverAccountMobileTest` 3/3 (telefon kuralı, yer tutucu adres). `DriverAccountIT.bulkOpensUsernameAccountsWithForcedPasswordChange` yazıldı, **çalıştırılmadı**. Ön yüz: tsc, eslint, prettier, build; vitest ilgili 73/73 (yeni `BulkDriverAccounts.test` 2). ⚠️ `openapi.json` elle güncellendi (toplu uç, 3 şema, `LoginRequest.email` biçimi).

**Başka bilgisayarda yapılacaklar (tüm fazlar):** tam `mvn -B -f backend/pom.xml verify`; özellikle `DriverAppIT`, `DriverChatIT`, `EmergencyIT`, `AssetRequestIT`, `DocumentSubmissionIT`, `DriverReconciliationIT`, `DriverAccountIT`, kimlik/giriş IT'leri; `OpenApiContractIT -Dopenapi.update=true` ile elle düzenlenen `openapi.json`'ın yeniden üretilmesi; tam vitest. Ardından `15_SOFOR_CIHAZ_TEST_LISTESI.md` gerçek cihazlarda.

### 24.18 Başka bilgisayarda çalıştırılacak test komutları

Depo kökünden (`LogisticErp`), sırayla. Docker Desktop açık olmalı. PowerShell'de `-D…` argümanları tırnak içinde yazılır.

```powershell
# 0) Kodu alın: dal zto-finans-eklemeleri, son commit b23f800
docker compose up -d --wait

# 1) OpenAPI dosyasını yeniden üretin (elle düzenlendi, mutlaka ilk adım)
mvn -B -f backend/pom.xml verify "-Dit.test=OpenApiContractIT" "-Dopenapi.update=true"
git diff --stat docs/api/openapi.json   # fark çıkarsa inceleyip commit edin

# 2) Şoför fazlarının hiç çalıştırılmamış entegrasyon testleri (hızlı ön kontrol)
mvn -B -f backend/pom.xml verify "-Dit.test=DriverAppIT,DriverChatIT,EmergencyIT,AssetRequestIT,DocumentSubmissionIT,DriverReconciliationIT,DriverAccountIT,OpenApiContractIT"

# 3) Tam arka uç doğrulaması (~9–15 dk; JaCoCo eşikleri: satır %93, dal %76)
mvn -B -f backend/pom.xml verify

# 4) Tam ön yüz doğrulaması
cd frontend
npm ci
npm run lint
npm run format:check
npm test
npm run build
cd ..
```

- 1. adım `openapi.json`'u değiştirirse 4. adımdaki `contract.test.ts` ön yüz tiplerini yeni dosyaya göre denetler. Orada kırılan bir şey olursa sebebi elle yazılmış şemadır.
- 2. adım isteğe bağlıdır: 3. adım bu testleri de kapsar. Yalnız hata çıkarsa sorunu daha hızlı daraltır.
- Testlerden sonra gerçek telefonlarda `docs/devreye-alma/15_SOFOR_CIHAZ_TEST_LISTESI.md` yürütülür.

## 25. Kabul kriterleri

1. Şoför yalnız kendi seferini, carisini, zimmetini, evrakını ve mesajını görür; başka şoförün kaydına istek 403/404 döner (arka uç testiyle).
2. Aynı istemci işlem kimliğiyle gelen ikinci istek yeni kayıt üretmez (adım, mesaj, masraf, acil konum, zimmet talebi).
3. Masraf detayında yazılan mesaj sefer sohbetinde ve genel sohbette **aynı kimlikle** görünür; veritabanında tek satırdır.
4. Mesaj silinmez: 5 dk sonra düzenleme reddedilir; düzenlenen mesajın eski sürümü ve geri çekilen mesajın içeriği ofiste görünür.
5. Sefer adımları sırasız gönderilemez; son adım 10 dk içinde geri alınabilir, 11. dakikada reddedilir; geri alma bir düzeltme olayıdır.
6. Acil konum `maximumAge: 0` ile alınır; ≤ 200 m ve ≤ 2 dk dışındaki konum "yaklaşık" etiketiyle kaydedilir; ofiste kırmızı satır, OSM bağlantısı, push ve e-posta oluşur.
7. Takip cihazlı araçta 5 dk konum paylaşımı seçeneği görünmez ve uç reddeder; cihazsız araçta mevcut davranış sürer.
8. Avans `APPROVED` ve `PAID` ayrı gösterilir; hiçbir yeni tablo bakiye saklamaz.
9. Zimmet "teslim aldım" fotoğraf/belge olmadan kaydedilemez; kesinti tutarı onaydan önce şoföre görünür.
10. Şoför yalnız kendi seferinin CMR/irsaliye/POD belgelerini açar; Web Share desteklenmezse indirme çalışır; dış bağlantı üretilmez; Evraklarım'da paylaş düğmesi yoktur.
11. Çevrimdışı girilen kayıt bağlantı gelince bir kez gönderilir; gönderilmeyen kayıt sayısı görünür.
12. iOS 16.4+ ana ekran uygulamasında ve Android 10+ Chrome'da push alınır (gerçek cihaz testi).
13. Arayüz `anti-ui-slop` bitiş kapısından ve erişilebilirlik denetiminden (48 px dokunma hedefi, kontrast) geçer.

## 26. Araştırma kaynakları

PWA / platform:
- WebKit — Web Push for Web Apps on iOS and iPadOS (iOS 16.4): https://webkit.org/blog/13878/web-push-for-web-apps-on-ios-and-ipados/
- WebKit — Meet Declarative Web Push (iOS 18.4): https://webkit.org/blog/16535/meet-declarative-web-push/
- WebKit — Updates to Storage Policy: https://webkit.org/?p=14403
- WebKit Bugzilla 237350 — ana ekran uygulaması 7 gün tartışması: https://bugs.webkit.org/show_bug.cgi?id=237350
- Can I use — Background Sync API: https://caniuse.com/background-sync
- MDN — Navigator.canShare(): https://developer.mozilla.org/en-US/docs/Web/API/Navigator/canShare
- MDN — Web Share API: https://developer.mozilla.org/docs/Web/API/Web_Share_API
- W3C — Web Share API: https://www.w3.org/TR/web-share/
- MDN — Geolocation.getCurrentPosition() / PositionOptions: https://developer.mozilla.org/en-US/docs/Web/API/PositionOptions/maximumAge
- W3C — Geolocation API: https://www.w3.org/TR/geolocation-api/
- web.dev — Add a web app manifest: https://web.dev/articles/add-manifest
- web.dev — Maskable icons: https://web.dev/articles/maskable-icon
- web.dev — Learn PWA, Web app manifest: https://web.dev/learn/pwa/web-app-manifest

Sektör örnekleri (üretici tanıtımları — bağımsız değerlendirme değildir):
- Samsara — Documents & Messaging: https://www.samsara.com/fleet/document-management
- Samsara — Driver workflows: https://www.samsara.com/uk/products/samsara-apps/driver
- Samsara — Aralık 2026 ürün özeti: https://www.samsara.com/blog/december-2026-product-roundup
- Motive — Driver App Overview: https://helpcenter.gomotive.com/hc/en-us/articles/31054123805853-Driver-App-Overview
- Motive — Driver Workflow: https://helpcenter.gomotive.com/hc/en-us/articles/30914499707549-Driver-Workflow
- Motive — AI workforce management (belge yakalama): https://gomotive.com/blog/ai-powered-workforce-management/
- Scanbot — Motive vaka çalışması: https://scanbot.io/success-stories/motive/
- Webfleet — Work App: https://www.webfleet.com/en_ie/webfleet/products/mobile-apps/work-app/
- Webfleet — ePOD: https://www.webfleet.com/en_us/webfleet/fleet-management/workflow-management/electronic-proof-of-delivery/

Proje içi: `docs/fazlar/FAZ_10_Mobil_Surucu_POD.md`, `docs/devreye-alma/02_DEVREYE_ALMA_FAZLARI.md` (DA-10), `docs/devreye-alma/07_KALAN_ISLER_ONERI_SORU.md`, `docs/devreye-alma/ek/04_frontend_tasarim.md` §6.12, `docs/devreye-alma/ek/10_filojistik_ozellikleri.md`.
