# Ek 7 — Madde 10: Araç/dorse/sürücü ataması, canlı takip, gecikme uyarısı

> Ham doğrulama kaydı (2026-11-19). İki geçişli incelemeden çıkmıştır: ilk denetçi kodu okuyup bulgu yazdı, ikinci denetçi her bulguyu çürütmeye çalıştı. Metinlerdeki "önceki denetçi" ifadesi ilk geçişi kasteder. Ekranlar tarayıcıda denenmedi, test çalıştırılmadı. Özet ve plan için: [03_MUSTERI_TALEPLERI.md](../03_MUSTERI_TALEPLERI.md), [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md).

Büyüklük: S = 1 güne kadar, M = birkaç gün, L = 1–2 hafta, XL = daha büyük. Yollar depo köküne göredir.

## Özet tablo

| No | Durum | Büyüklük | Alt iddia |
|---|---|---|---|
| 10.1 | VAR | S | Sefere çekici, dorse ve sürücü birlikte (tek işlemde) atanır. |
| 10.2 | VAR | S | Atamada çakışma denetlenir (aynı araç/dorse/sürücü aynı anda iki seferde olamaz). |
| 10.3 | VAR | — | Atamada müsaitlik denetlenir (takvim kapatması, bakım/izin durumu). |
| 10.4 | KISMİ | M | Adaylar 'sefere uygun' ölçütlere göre süzülür (araç tipi, kapasite, ADR, soğutma vb.). |
| 10.5 | KISMİ | M | Yeni siparişte hazır/planlanan kalkış tarihi için yolda gelmekte olan (o tarihten önce boşalacak) uygun araç ve sürücüler de listelenir. |
| 10.6 | VAR | S | Muayene, sigorta, ehliyet ya da SRC süresi dolan araç ve sürücü sefere atanamaz (dördü de engel). |
| 10.7 | EKSİK | M | Araçlar ZTO TMS içinde HARİTA üzerinde görünür. |
| 10.8 | EKSİK | L | Araç takip sisteminin (Arvento) ekranına ayrıca girmeden: sağlayıcıdan konum otomatik gelir. |
| 10.9 | EKSİK | M | Araç planlanan varış saatine yetişemeyecekse sistem operasyonu uyarır. |
| 10.10 | VAR | S | Yola çıkış ve teslim müşteriye e-postayla bildirilir. |
| 10.11 | KISMİ | M | Müşteriye takip bağlantısı 'aracım nerede?' sorusunu yanıtlar. |
| 10.12 | VAR | S | Sürücü teslimi telefondan imza ve fotoğrafla kaydeder. |
| 10.13 | KISMİ | S | Teslim evrakı aynı dakika ofistedir. |
| 10.14 | KISMİ | L | (Ek a) Yeni sefer planlanırken uygun araç, dorse ve sürücü önerileri otomatik olarak kullanıcının önüne düşer (75 araç arasından elle aramadan). |
| 10.15 | EKSİK | L | (Ek b) Araç ve sürücü performans puanı hesaplanır; adaylar puana göre sıralanır, yüksek puanlılar (uzun yola uygun, sorunsuz şoför) ilk sıralarda listelenir. |
| 10.16 | KISMİ | M | (Ek b) Puan için gereken veriler bugün sistemde var: zamanında teslim, masraf, yakıt verimi, belge durumu, arıza/bakım, ceza, hasar, istisna olayları. |
| 10.17 | EKSİK | M | (Ek c) Firma yönetici ayar sayfasında birden çok (2–3) araç takip sağlayıcısı için kullanıcı adı, şifre, API adresi gibi ayarlar girilebilir. |
| 10.18 | EKSİK | S | (Ek c) Araç tanım ekranında takip sağlayıcısı / cihaz markası seçimi (tek sağlayıcı varsa seçili gelir) ve araca takılı cihazın seri numarası alanı vardır. |
| 10.19 | EKSİK | S | (Ek a'nın ön koşulu) Aracın alışılmış sürücüsü ve çekicinin alışılmış dorsesi tanımlanabilir; öneride takım olarak hazır gelir (ürün sahibi: 'normalde bir aracı genelde bir personel kullanır'). |

## Ayrıntı

### 10.1 — Sefere çekici, dorse ve sürücü birlikte (tek işlemde) atanır.

**Durum:** VAR · **Büyüklük:** S

**Eksik / çekince:** Doğrulandı; uçtan uca çalışıyor. Sınırlar: (1) Dorse isteğe bağlı; çekici (TRACTOR) dorsesiz atanabilir, sistem uyarmaz. (2) Atama yalnız QUOTED/PLANNED durumunda (lockEditable → SHIPMENT_NOT_EDITABLE); yüklenmiş/yoldaki seferde araç ya da sürücü değişimi yapılamaz, atamayı kaldırma ucu da yok. (3) Atama, sefer kaydedilip detay sayfasına girildikten sonra etap başına ayrı diyalogdan yapılır; yeni sefer formunda atama yok. (4) Sefer oluştuktan sonra etap tarihini değiştiren uç yok (yalnız etap ekle/sil); tarih kayarsa etap silinip yeniden eklenmeli.

**Yapılacak:** DispatchService.assignOwnFleet içine 'araç türü TRACTOR ise dorse zorunlu' kuralı (firma ayarıyla). Yoldaki seferde araç/sürücü değişimi için ayrı 'yeniden atama' ucu + ShipmentEvent kaydı (ayrı iş, M). Etap tarihini güncelleyen uç (çakışma ve belge denetimi yeniden çalışacak şekilde).

**Kanıt:**
- BE/shipment/service/DispatchService.java — assign() / assignOwnFleet() (satır 142-216): vehicleId + trailerId + driverId tek @Transactional istekte, araç/dorse/sürücü satırları findForUpdate ile kilitlenir
- BE/shipment/web/ShipmentController.java — POST /api/v1/shipment/legs/{id}/assign, @PreAuthorize(SHIPMENT_DISPATCH) (satır 212-215)
- FE/pages/operations/LegsSection.tsx — AssignFleetDialog: üç seçim alanı, tek POST (satır 27-100); ekran ucu gerçekten çağırıyor

### 10.2 — Atamada çakışma denetlenir (aynı araç/dorse/sürücü aynı anda iki seferde olamaz).

**Durum:** VAR · **Büyüklük:** S

**Eksik / çekince:** Denetim yalnız PLANLANAN saat aralığına dayanır. (1) Sefer gecikip planned_end'i aşmışsa (hâlâ IN_TRANSIT) araç ve sürücü o andan sonrası için serbest sayılır; fiilen yolda olan araç ikinci sefere çakışmasız atanır. (2) Ardışık seferler arasında tampon yok (bitiş 10:00, yeni başlangıç 10:00 kabul edilir); boşalma yeri ile yeni yükleme yeri arasındaki mesafe hesaba katılmaz (Hatay'da 08:00'de biten araç 10:00'da İstanbul yüklemesine atanabilir). (3) Aday listesi (gün bazlı BUSY) ile atama denetimi (saat bazlı) tutarsız: aynı gün içinde boşalan araç listede 'Başka seferde / Engelli' görünür ama sunucu atamayı kabul eder. (4) Yeniden atama diyaloğunda etabın kendi aracı da 'Başka seferde' görünür (busyBetween kendi etabını dışlamıyor).

**Yapılacak:** ShipmentLegRepository.conflicting(): 'sefer LOADED/IN_TRANSIT ve planned_end geçmişse bitişi şimdi (+ tahmini kalan süre) say' kuralı; fleet_settings'e seferler arası asgari tampon (saat) kolonu; route_distance (TableDistanceProvider) ile boş dönüş süresi denetimi (uyarı). DispatchService.busyBetween/candidates saat bazına çevrilir ve kendi etabı dışlanır (10.5 ile ortak).

**Kanıt:**
- BE/shipment/service/DispatchService.java — ensureNoConflict() (satır 320-330): çakışmada 409 ASSIGNMENT_CONFLICT, firma ayarından bağımsız her zaman engeller
- BE/shipment/repository/ShipmentRepositories.java — ShipmentLegRepository.conflicting() (satır 115-126): l.plannedStart < :end and l.plannedEnd > :start; sefer durumu QUOTED/PLANNED/LOADED/IN_TRANSIT; vehicleId, trailerId, driverId üçü de aranır
- TEST/shipment/ShipmentIT.java — ASSIGNMENT_CONFLICT / RESOURCE_BLOCKED doğrulamaları (3 eşleşme)

### 10.3 — Atamada müsaitlik denetlenir (takvim kapatması, bakım/izin durumu).

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Doğrulandı. Takvim kapatması gün bazlıdır (saat yok). Sürücünün yasal sürüş/dinlenme süresi (takograf) denetimi yok. Kapatma atamadan SONRA girilirse mevcut atama etkilenmez, uyarı çıkmaz.

**Kanıt:**
- BE/fleet/service/FleetInsightService.java — check() (satır 222-231) ve evaluate() (satır 328-366): resource_block çakışması 'CALENDAR', araç ACTIVE değilse / sürücü ON_LEAVE ise 'STATUS' sert engel; LEFT sürücü hiç listelenmez
- BE/fleet/repository/FleetRepositories.java — ResourceBlockRepository.overlapping(type, start, end) (satır 156-164)
- BE/shipment/service/DispatchService.java — collectCompliance() (satır 332-344): BLOCKED → 409 RESOURCE_BLOCKED; araç, sürücü ve dorse ayrı ayrı

### 10.4 — Adaylar 'sefere uygun' ölçütlere göre süzülür (araç tipi, kapasite, ADR, soğutma vb.).

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Önceki denetçinin listesi doğru; iki ek: (1) Yeni sefer formundaki 'ADR' onay kutusu atamayı etkilemez; ADR belge denetimi yalnız kargo satırında 'ADR sınıfı' metni doluysa çalışır — kutu işaretlenip sınıf boş bırakılırsa ADR'siz araç/sürücü uyarısız atanır. (2) Hacim kolonu (shipment_cargo.volume_m3) var ama yeni sefer formu göndermediği için her zaman boş. Ayrıca: shipment.vehicle_type adaylarla eşleştirilmiyor; m3 ve palet süzülmüyor; kasa tipi/frigo/lift alanı araç kartında yok; kapasite süzgeci yalnız listede, assign() kapasiteyi denetlemiyor (kapasitesi yetersiz kamyon doğrudan atanabilir).

**Yapılacak:** Migration: vehicle.body_type (lookup), vehicle.refrigerated, vehicle.equipment; shipment.required_body_type + required_refrigerated + adr_required (formdaki adr bayrağı saklanır). DispatchService.candidates: tip, m3, palet süzgeci ve 'uymuyor' nedeni; assign() içinde aynı denetim (uyarı/engel); hasDangerousGoods adr_required'i de saysın. Ekran: VehiclesPage formuna alanlar; yeni sefer formunda araç tipi seçimi ve hacim alanı.

**Bağımlılık:** Müşterinin kullandığı araç/dorse tip listesi

**Kanıt:**
- BE/shipment/service/DispatchService.java — candidates() (satır 376-413): tek süzgeç yük ağırlığı ≤ capacity_ton (çekici ve kapasitesi boş araç her zaman geçer); ADR'li yükte withAdr() ile VEHICLE_ADR / DRIVER_ADR belgesi aranır; hasDangerousGoods() yalnız shipment_cargo.adr_class dolu ise true (satır 255-258)
- MIG/tenant/V6__create_fleet.sql — vehicle: kind, capacity_ton, capacity_m3, capacity_pallet, fuel_type; kasa tipi/soğutma/donanım kolonu yok
- MIG/tenant/V7__create_shipment.sql — shipment.vehicle_type VARCHAR(50) serbest metin; shipment_cargo.volume_m3, adr_class

### 10.5 — Yeni siparişte hazır/planlanan kalkış tarihi için yolda gelmekte olan (o tarihten önce boşalacak) uygun araç ve sürücüler de listelenir.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Önceki 'EKSİK' fazla sert: plana dayalı çakışma denetimi gereği, bugün başka seferde olup planlanan bitişi yeni kalkıştan önce olan araç ve sürücü aday listesinde yer alır ve atanabilir. Eksik olan, bunun kullanıcıya gösterilmesi ve uygunluk hesabı: (1) Kaynağın yolda olduğu, hangi seferde olduğu, nerede ve ne zaman boşalacağı gösterilmez; 'şu an boşta' ile 'yarın Mersin'de boşalacak' ayırt edilemez. (2) Yeni kalkışla AYNI GÜN boşalan kaynak listede 'Başka seferde / Engelli' görünüp en sona düşer; oysa sunucu atamayı kabul eder (liste ve denetim tutarsız). (3) Boşalma yeri ile yeni yükleme yeri arasındaki mesafe/süre hesaba katılmaz; 'uygun' sözcüğü karşılanmaz. (4) Boşalma zamanı yalnız planlanan bitiştir; GPS'e dayalı tahmin yok. (5) Ayrı bir 'hazır tarihi' alanı yok (yalnız planned_pickup). (6) Liste ancak sefer kaydedildikten sonra açılır. Gereken ham veri (shipment_leg.planned_end, destination) tutuluyor; varış yeri serbest metin, koordinat yok.

**Yapılacak:** 1) ShipmentLegRepository'ye kaynak başına yeni başlangıçtan önceki son etkin etabı veren sorgu; DispatchService.candidates her satıra durum (MÜSAİT / YOLDA_GELİYOR / DOLU), currentShipmentNumber, releaseAt (planned_end ya da GPS ETA), releasePlace (leg.destination), yeni yükleme yerine mesafe/süre (route_distance) ekler — yeni CandidateRow DTO. 2) BUSY hesabı gün yerine saat aralığına çevrilir (conflicting ile aynı mantık, kendi etabı hariç). 3) Yetişemeyecek kaynak (releaseAt + yol süresi > plannedStart) 'yetişmez' olarak işaretlenir. 4) Ekran: atama diyaloğunda 'Müsait' ve 'Yolda geliyor' grupları, boşalma yeri/saat sütunları. 5) Sefer açılmadan tarih+güzergâh parametreli sorgu (10.14 ile ortak uç).

**Bağımlılık:** Gerçek ETA için 10.8; onsuz planlanan bitişe göre çalışır. Mesafe için route_distance tablosunun dolu olması

**Kanıt:**
- BE/shipment/service/DispatchService.java — candidates() tüm araç/sürücüleri döner; busyBetween() (satır 446-459) GÜN bazlı: clock.startOf(from) .. startOf(to+1)
- BE/fleet/service/FleetInsightService.java — vehicleAvailability()/driverAvailability(): dönem günlerinde etabı olan kaynak 'BUSY' → BLOCKED; etabı yeni seferin başlangıç gününden ÖNCE biten kaynak AVAILABLE döner (yolda olduğu bilgisi olmadan)
- BE/shipment/repository/ShipmentRepositories.java — conflicting(): saat bazlı; mevcut etabı yeni başlangıçtan önce biten kaynak atanabilir

### 10.6 — Muayene, sigorta, ehliyet ya da SRC süresi dolan araç ve sürücü sefere atanamaz (dördü de engel).

**Durum:** VAR · **Büyüklük:** S

**Eksik / çekince:** Dört belge de varsayılan ayarda sunucu tarafında ENGEL (ekranda engelli satır seçilebilir, sunucu reddeder). Koşullar: (1) block_on_expired ayarı FLEET_EDIT yetkisi olan herkesçe (filo yöneticisi rolü dahil) kapatılabilir; kapatılırsa dördü de yalnız UYARI olur. (2) 'Sigorta' yalnız trafik sigortasıdır; kasko, K belgesi, egzoz, sağlık yalnız hatırlatılır. (3) Belge HİÇ girilmemişse de engeller (MISSING): canlıya geçmeden tüm araç, dorse ve sürücülerin muayene/sigorta/ehliyet/SRC/psikoteknik kayıtları girilmezse hiçbir atama yapılamaz; toplu belge içe aktarma yok. (4) Denetim yalnız atama anında ve etabın planlanan bitiş gününe göre; sefer gecikirse ya da belge sonradan silinirse 'Yüklendi/Yola çıktı' geçişinde yeniden denetlenmez. (5) Taşeron atamasında belge denetimi yok.

**Yapılacak:** ShipmentService.changeStatus içinde LOADED/IN_TRANSIT geçişinde insights.check ile yeniden denetim. block_on_expired değişimini ayrı/üst yetkiye bağlama ve AuditEvent. Canlıya geçiş için belge toplu içe aktarma (CSV: plaka/sürücü kodu, belge türü, bitiş tarihi).

**Bağımlılık:** Canlı öncesi belge verisinin hazırlanması

**Kanıt:**
- BE/fleet/domain/FleetTypes.java — requiredFor() (satır 55-59): VEHICLE → INSPECTION, TRAFFIC_INSURANCE; DRIVER → LICENSE, SRC, PSYCHOTECHNIC
- BE/fleet/service/FleetInsightService.java — evaluate(): belge yoksa MISSING, bitişi etabın bitiş gününden önceyse EXPIRED; blockOnExpired ise BLOCKED, değilse WARNING (satır 346-364)
- BE/shipment/service/DispatchService.java — collectCompliance(): BLOCKED → 409 RESOURCE_BLOCKED '… atanamaz: süresi dolmuş belge …'; araç, sürücü, dorse ayrı (satır 198-202, 332-344)

### 10.7 — Araçlar ZTO TMS içinde HARİTA üzerinde görünür.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Harita bileşeni yok; konum yalnız koordinat metni. Ekran kendini yenilemez ('anlık' değil). Araç izi, adres çözümleme, durum süzgeci yok. Koordinatsız sefer çıkış/varış noktaları haritada gösterilemez.

**Yapılacak:** Frontend: harita kütüphanesi (Leaflet + karo sağlayıcı ya da MapLibre) eklenir; 'Filo Haritası' sayfası: araç işaretleri (plaka, hız, son sinyal yaşı, sefer no, sürücü, varış), durum renkleri, 30–60 sn refetchInterval, araç seçilince son 24 saat izi, geofence daireleri; sefer detayına mini harita. Backend: GET /integration/gps/positions yanıtına sürücü adı, sefer varış yeri, sinyal yaşı; GET /integration/gps/vehicles/{id}/track?from&to; positionResponses'taki araç başına sorgu toplu sorguya çevrilir. Üretimde CSP/ters vekil başlıklarında karo sunucusu izni.

**Bağımlılık:** Karo sağlayıcı seçimi; anlamlı veri için 10.8

**Kanıt:**
- Depo genelinde leaflet/mapbox/maplibre/google-maps/openlayers araması (node_modules, target, docs hariç): harita kütüphanesi yok
- FE/pages/integrations/GpsPage.tsx — üç tablo: son konumlar ('enlem, boylam' metni, hız, sefer), bölgeler, bölge olayları; refetchInterval yok
- FE/locales/tr/integrations.ts satır 88 — 'Konumlar GPS sağlayıcısı seçilince otomatik gelecek. Bugün API ile alınıyor; harita yok.'

### 10.8 — Araç takip sisteminin (Arvento) ekranına ayrıca girmeden: sağlayıcıdan konum otomatik gelir.

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Hiçbir takip sağlayıcısına bağlanan kod yok. Bugünkü kaynaklar: sürücünün telefonu (tarayıcı açıkken, 5 dk'da bir, isteğe bağlı, yalnız seferdeyken) ve yetkili kullanıcı oturumuyla dışarıdan POST. Boşta aracın konumu hiç gelmez. Zamanlanmış çekme, cihaz eşlemesi, sağlayıcı kimlik bilgisi, saklama/temizleme politikası yok.

**Yapılacak:** Mimari: (a) Arayüz integration/service/TrackingProvider { type(); List<ProviderPosition> fetchLatest(ProviderConfig); testConnection(ProviderConfig) }; ArventoTrackingProvider (Arvento servis dokümanına göre) + sahte sağlayıcı (@Profile("!prod")); EDocumentProvider / MockEDocumentProvider / UnconfiguredEDocumentProvider deseni örnek. Her ek sağlayıcı ayrı sınıf (her biri S–M). (b) Veri: tracking_provider (10.17), vehicle.tracking_provider_id + tracking_device_serial (10.18); vehicle_position'a source (DRIVER_APP/PROVIDER/API), provider_id, heading, ignition, odometer_km. (c) TrackingPollJob: @Scheduled (1–2 dk) + TenantJobs.forEachActiveTenant (EDocumentStatusJob deseni); etkin her sağlayıcı için fetchLatest → cihaz seri no (yoksa plaka) ile eşle → GpsService.ingest'in vehicleId alan toplu sürümü (tekilleştirme ve geofence olayı aynen); last_sync_at/last_error yazılır; hata sağlık konsolunda görünür. (d) Saklama: ham konum için süre + gece temizleme işi; 75 araç × 1 dk ≈ 108.000 satır/gün. (e) İsteğe bağlı: odometre sağlayıcıdan güncellenir. (f) Sağlayıcı sahte sunucusuyla IT.

**Bağımlılık:** Arvento web servis erişimi (API kullanıcısı, doküman, istek sınırı, araç anahtarı); 10.17 ve 10.18

**Kanıt:**
- 'arvento', 'mobiliz', 'tracking provider', 'telematics' aramaları backend/src/main ve frontend/src içinde boş
- BE/integration/service/GpsService.java — ingest(): yalnız kendisine verilen konumu kaydeder; plaka ile eşler; dış istek atmaz
- BE/integration/web/IntegrationController.java — POST /api/v1/integration/gps/positions @PreAuthorize(FLEET_EDIT): kullanıcı oturumuyla; cihaz/sağlayıcı kimliği ya da API anahtarı yok

### 10.9 — Araç planlanan varış saatine yetişemeyecekse sistem operasyonu uyarır.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Ne tahmini varış hesabı ne de 'planlanan varış geçti, hâlâ yolda' denetimi var. Varış noktası koordinatı tutulmuyor (destination VARCHAR(100) serbest metin); geofence'ler seferin varış yeriyle ilişkili değil. Operasyona e-posta, ekran rozeti ya da ana sayfa göstergesi yok. Geofence olayı altyapısı kullanılabilir ama sefer gecikince (planned_end geçince) olay sefere bağlanmaz (billableAt).

**Yapılacak:** 1) Veri: shipment_leg.destination_lat/lon ya da destination_geofence_id (teslim noktası kütüğü; müşteri adresi → koordinat). 2) EtaService: son konum → varış kalan mesafe (GpsService.distanceMeters mevcut) × yol katsayısı / ortalama hız ya da route_distance.minutes oranı. 3) ArrivalWatchJob (@Scheduled 5–10 dk, TenantJobs): IN_TRANSIT seferlerde eta > planned_end + eşik ya da planned_end geçtiyse tekil shipment_alert + ShipmentEvent EXCEPTION 'Gecikme riski'. 4) NotificationTopic.SHIPMENT_DELAY (SHIPMENT_DISPATCH) + InstantMail; DigestSection'a 'geciken seferler'. 5) Ekran: BoardPage ve sefer listesinde 'Gecikiyor' rozeti + ETA sütunu; OperationsWidget'a geciken sefer sayısı; haritada kırmızı işaret. 6) billableAt'in gecikmiş seferi de eşlemesi. Konum verisi olmadan asgari sürüm: 'planlanan varış geçti, teslim yok' uyarısı (S). Yol ağına dayalı gerçek ETA (rota servisi) ayrı ve daha büyük iştir.

**Bağımlılık:** 10.8 (düzenli konum), varış noktası koordinatı; rota servisi kararı

**Kanıt:**
- backend shipment/fleet/integration/driverapp/reporting/notification paketlerinde eta/delay/gecik araması: karşılık yok
- BE/notification/NotificationTopic.java — FLEET_REMINDERS, DRIVER_EXPENSE_APPROVAL, PAYMENT_APPROVAL, PAYMENT_DUE, PLAN_DECISION, EXPENSE_DECISION; sefer gecikmesi konusu yok
- BE/notification/DigestSection.java — sefer/gecikme bölümü yok

### 10.10 — Yola çıkış ve teslim müşteriye e-postayla bildirilir.

**Durum:** VAR · **Büyüklük:** S

**Eksik / çekince:** Doğrulandı. Koşullar: (1) Varsayılan kapalı: müşteri kartındaki kişilerde iki kutu işaretlenmezse hiçbir e-posta gitmez ve ekranda uyarı çıkmaz. (2) Alıcılar yalnız seferin carisinin (faturalanan müşteri) kişileri; alıcı firma (consignee) ya da sefere özel adres girilemez. (3) Yalnız e-posta; SMS/WhatsApp yok. (4) Gönderim hatası kullanıcıya dönmez (arka planda); zaman çizelgesine 'gönderildi' notu gönderimden önce yazılır. (5) Üretimde giden posta yapılandırması koddan görülemez (önceki denetim raporu 'sunucuda giden posta engeli çözülmeden çalışmaz' diyor).

**Yapılacak:** İstenirse: sefer formunda 'ek bildirim e-postaları' (shipment.notify_emails) ve DeliveryNotifier.prepare'de birleştirme; işaretli kişi yoksa sefer detayında uyarı; canlıya geçişte müşteri kişilerinin işaretlenmesi (veri hazırlığı).

**Bağımlılık:** Üretimde SMTP/BulkMail ayarının çalışır olması

**Kanıt:**
- BE/shipment/service/ShipmentService.java — changeStatus() satır 208-212: IN_TRANSIT → DEPARTURE, DELIVERED → DELIVERY
- BE/shipment/service/DeliveryNotifier.java — prepare(): seferin carisinin işaretli kişilerine takip bağlantılı e-posta; send() @Async AFTER_COMMIT (AsyncConfig @EnableAsync mevcut); zaman çizelgesine not
- MIG/tenant/V19__contact_delivery_notice.sql, V20__contact_departure_notice.sql

### 10.11 — Müşteriye takip bağlantısı 'aracım nerede?' sorusunu yanıtlar.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Sayfa 'hangi aşamada' sorusunu yanıtlar; 'nerede' ve 'ne zaman gelir' sorusunu yanıtlamaz: konum, harita, son görülen yer, tahmini varış bilinçli olarak dışarıda. 'Yolda' adımı saatlerce/günlerce değişmeden kalır; gecikme bilgisi yok; sayfa kendini yenilemez. 'Müşteri aramaz' iddiası bugün karşılanmaz.

**Yapılacak:** PublicView'e isteğe bağlı alanlar: lastSeenAt, lastSeenPlace (koordinat yerine il/ilçe — ters geokodlama) ve/veya konum + ETA + gecikme notu; firma ayarı 'müşteriye konum göster: kapalı / şehir düzeyi / harita'. TrackingPage'e mini harita, 'Tahmini varış', otomatik yenileme. ShipmentTrackingService.view içinde seferin aracının son konumu yalnız IN_TRANSIT iken okunur.

**Bağımlılık:** 10.7, 10.8, 10.9; müşteriye konum gösterme kararı (ticari gizlilik, KVKK)

**Kanıt:**
- BE/shipment/service/ShipmentTrackingService.java — sınıf açıklaması: '…fiyat, sürücü, araç, konum ve iç notlar gösterilmez'; PublicView alanları: company, number, status, origin, destination, plannedPickup, plannedDelivery, steps, deliveredAt, recipientInitials; VALIDITY = 60 gün
- FE/pages/TrackingPage.tsx — durum adımları + planlanan yükleme/teslim + teslim bilgisi; harita/konum/ETA yok; refetchInterval yok
- FE/App.tsx — /track/:tenant/:token rotası (oturumsuz)

### 10.12 — Sürücü teslimi telefondan imza ve fotoğrafla kaydeder.

**Durum:** VAR · **Büyüklük:** S

**Eksik / çekince:** Kod uçtan uca var. Sınırlar ve canlı riskleri: (1) Fotoğraf isteğe bağlı ve tek; yalnız imza zorunlu. Hasarlı/eksik teslim için yapılandırılmış alan yok. (2) Yerel uygulama değil, tarayıcıda çalışan PWA; önceki denetim raporuna göre gerçek telefonda sahada denenmemiş. (3) Her sürücüye DRIVER rolünde kullanıcı hesabı açılıp sürücü kartına bağlanmalı (DriverUserSection); kullanıcılar plan sınırına sayılır (PlanLimitService USERS) — 75 sürücü + ofis için plan buna göre tanımlanmalı; hazır tek plan DENEME 10 kullanıcı / 25 araç ve dorseler de araç sayılır. (4) Üretim profilinde dosya taraması varsayılanı ClamAV: sunucuda ClamAV çalışmıyorsa ya da FILE_SCAN_MODE ayarlanmamışsa imza dosyası kaydedilemez, teslim 503 ile geri alınır ve telefonda sonsuza dek 'bekliyor' kalır (5xx yeniden denenir). Üretim yapılandırması koddan DOĞRULANAMADI. (5) Teslim düğmesi yalnız IN_TRANSIT durumunda çıkar; sürücü/ofis 'Yüklendi' ve 'Yola çıktı' adımlarını atlamışsa teslim girilemez. (6) LIMITED şube kapsamlı sürücü kullanıcısı, kapsamı dışındaki iş yerinin seferinde 403 alır (scope.requireVisible).

**Yapılacak:** Firma ayarı 'teslimde fotoğraf zorunlu', çoklu fotoğraf, 'hasarlı/eksik teslim' işareti (10.16 için de veri). Canlı öncesi: üretimde dosya tarama ayarının doğrulanması, sürücü hesaplarının toplu açılması (CSV), plan sınırlarının tanımlanması, gerçek cihazlarda saha denemesi.

**Bağımlılık:** Üretimde ClamAV ya da FILE_SCAN_MODE kararı; plan sınırları; sürücü kullanıcı hesapları

**Kanıt:**
- FE/pages/driver/DriverTripPage.tsx — PodDialog: teslim alan adı, SignaturePad (canvas), PhotoInput (capture=environment), konum; kuyruk üzerinden gönderim
- BE/driverapp/service/DriverAppService.java — deliver() (satır 179-218): imza zorunlu, tutanak + dosyalar + DELIVERED aynı işlemde; clientId ile tekilleştirme; PNG/JPEG içerik denetimi
- BE/files/FileService.java — storeSubmitted(): önce requireClean (virüs taraması), tarayıcıya ulaşılamazsa 503 FILE_SCAN_UNAVAILABLE

### 10.13 — Teslim evrakı aynı dakika ofistedir.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Çevrimiçi sürücüde kayıt anında sunucudadır; ama ofis ancak sefer sayfasını açar/yenilerse görür: ofise bildirim, e-posta ya da kendini yenileyen liste yok. Çevrimdışında işlem telefonda bekler; gecikme bağlantı gelene ve sürücü uygulamayı açık tutana kadar sürer (arka plan eşitlemesi yok); oturum süresi dolmuşsa (401) yeniden giriş gerekir; kuyruktaki önceki bir işlem reddedilirse sürücü müdahalesi gerekir. İmza ve fotoğraf POD bölümünde önizleme olarak değil, dosya listesinde adla ('imza-xxxx.png') görünür. İmzalı teslim tutanağı PDF'i üretilmez.

**Yapılacak:** 1) NotificationTopic.SHIPMENT_DELIVERED (SHIPMENT_DISPATCH) + InstantMail ya da ekran içi bildirim. 2) Sefer listesi, BoardPage, ShipmentDetailPage için refetchInterval (30–60 sn) ve 'bugün teslim edilenler' görünümü. 3) PodSection'da imza ve fotoğraf küçük resmi + teslim konumu. 4) İsteğe bağlı: imzalı teslim tutanağı PDF (ShipmentPdf yeniden kullanılır) ve müşteri e-postasına ek. 5) sw.js'e Background Sync (destekleyen tarayıcılarda).

**Kanıt:**
- BE/driverapp/service/DriverAppService.java — deliver(): savePod + storeImage('imza'/'teslim-foto') + changeStatus(DELIVERED) tek işlem
- FE/pages/operations/ShipmentDetailPage.tsx — PodSection (teslim alan, zaman, not) ve FilesSection ownerType=SHIPMENT; sayfada refetchInterval yok
- frontend/src genelinde refetchInterval yalnız HealthConsolePage ve DriverApp'te; sefer listesi, pano, sefer detayı kendini yenilemez

### 10.14 — (Ek a) Yeni sefer planlanırken uygun araç, dorse ve sürücü önerileri otomatik olarak kullanıcının önüne düşer (75 araç arasından elle aramadan).

**Durum:** KISMİ · **Büyüklük:** L

**Eksik / çekince:** Öneri kendiliğinden önüne düşmez: sefer kaydedilmeli, detayında her etap için diyalog açılmalı. Önerilmiş takım (çekici + dorse + sürücü) yok; üç bağımsız düz açılır liste, 75 araç + dorseler tek listede. Yakınlık, boşalma yeri, alışılmış eşleşme, puan gibi sıralama ölçütü yok. Uygun olmayanlar listede kalır.

**Yapılacak:** Backend: POST /api/v1/shipment/dispatch/suggestions (origin, destination, plannedStart, plannedEnd, ağırlık/m3/palet, araç tipi, ADR) — sefer açılmadan çalışır; DispatchService.candidates mantığı legId'den bağımsız hale getirilir; yanıt sıralı 'takım' önerileri (çekici + varsayılan dorsesi + varsayılan sürücüsü, bkz. 10.19) ve tekil listeler; her satırda neden (müsait / yolda geliyor: yer+saat / uzaklık / puan). Ekran: yeni sefer formu genel FormDialog'dan özel sayfaya taşınır; tarih+güzergâh girilince yan panelde öneriler; 'Bu takımı ata' ile sefer + atama tek işlemde (ShipmentService.create + DispatchService.assign); atama diyaloğunda aranabilir, gruplu liste, engelli satırlar devre dışı. Ürün sahibinin istediği ayrı ön yüz tasarım planlaması bu ekranı kapsamalı.

**Bağımlılık:** 10.5, 10.15, 10.19 ile birlikte tasarlanmalı; ön yüz tasarım kararı

**Kanıt:**
- BE/shipment/web/ShipmentController.java — GET /api/v1/shipment/legs/{id}/candidates: yalnız var olan etap kimliğiyle
- BE/shipment/service/DispatchService.java — candidates(): araç/dorse/sürücü üç ayrı liste; sıralama yalnız AVAILABLE→WARNING→BLOCKED, içinde plaka/ad alfabetik
- FE/pages/operations/ShipmentsPage.tsx — NewShipmentDialog: genel FormDialog; aday/öneri yok; kayıttan sonra sefer detayına yönlendirir

### 10.15 — (Ek b) Araç ve sürücü performans puanı hesaplanır; adaylar puana göre sıralanır, yüksek puanlılar (uzun yola uygun, sorunsuz şoför) ilk sıralarda listelenir.

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Puan kavramı yok; aday sıralaması puana bağlı değil. Var olan tek ölçüm, sürücü başına zamanında teslim yüzdesi raporudur; araç için eşdeğeri yok. Sefer tipine (uzun yol) göre değişen sıralama yok.

**Yapılacak:** 1) Tablo: resource_score (subject_type, subject_id, period_end, score 0–100, bileşenler JSON, hesaplanma zamanı) + score_settings (ağırlıklar, uzun yol km eşiği, dönem). 2) PerformanceScoreService: son N ay verisinden hesap; gece işi (@Scheduled + TenantJobs) ve elle 'yeniden hesapla'. 3) Uzun yol alt puanı: aracın yaşı/km'si, onarım sıklığı, sürücünün tamamladığı uzun seferler (shipment.distance_km ≥ eşik) ve bunlardaki zamanında teslim. 4) DispatchService.candidates / suggestions: uygunluk sonrası puana göre sıralama; sefer mesafesi eşiği aşıyorsa uzun yol alt puanı ağırlıklı. 5) Ekran: aday satırında puan rozeti + bileşen açıklaması; araç ve sürücü kartında puan geçmişi; ayar ekranında ağırlıklar. 6) Gerekçeli yönetici düzeltmesi. Az veri (yeni sürücü/araç) için varsayılan puan kuralı.

**Bağımlılık:** 10.16 (eksik verilerin toplanması), 10.14; ölçüt ve ağırlıkların kararlaştırılması; canlıda birkaç aylık veri birikmeden puanın anlamlı olmaması

**Kanıt:**
- backend/src/main ve migration'larda score/puan/rating tablosu, kolonu ya da servisi yok (arama boş)
- BE/shipment/service/DispatchService.java — candidates(): sıralama yalnız Comparator.comparing(AvailabilityResponse::availability) (satır 403-411)
- BE/reporting/service/ReportService.java — drivers(): sürücü başına sefer, teslim, zamanında teslim sayısı/yüzdesi ('Sürücü performansı' raporu)

### 10.16 — (Ek b) Puan için gereken veriler bugün sistemde var: zamanında teslim, masraf, yakıt verimi, belge durumu, arıza/bakım, ceza, hasar, istisna olayları.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Önceki denetçinin 'ceza sürücüye/araca bağlanamıyor' tespiti eksikti: Faz 12.7 masraf kaydı (expense) 'Ceza' kalemiyle bir sürücüye YA DA bir araca YA DA bir sefere bağlanabiliyor — ama üçü birlikte değil, ihlal tarihi/yeri/türü gibi alanlar yok. Var olanlar: zamanında teslim, masraf, yakıt tüketimi, belge durumu, kısmen ceza. Eksik ya da yapısız: arıza olayı (yalnız masraf satırı), hasar (yalnız cari belgesi), istisna (sınıflandırılmamış serbest metin), sürüş davranışı (takip sağlayıcısından gelebilir), yakıtın sürücüye atfı, uzun yol deneyimi (shipment.distance_km mesafe tablosu boşsa null kalır; gerçekleşen km tutulmuyor). Canlı başlangıcında geçmiş veri olmayacağı için puan ilk aylarda boş/eşit çıkar.

**Yapılacak:** Tablo: fleet_incident (type: ARIZA/KAZA/HASAR/TRAFIK_CEZASI/ŞİKAYET/GEÇ_TESLİM/EKSİK_TESLİM, occurred_at, vehicle_id, driver_id, shipment_id — üçü birlikte dolabilir, severity, amount, açıklama, ilgili expense_id / account_document_id / vehicle_expense_id, dosya). Servis + uç /api/v1/fleet/incidents (CRUD); sefer detayında EXCEPTION eklerken tür seçimi ve fleet_incident'e yazma; 'Ceza' masrafı ve ceza/hasar cari belgesi kaydında araç+sürücü seçimiyle otomatik olay. Ekran: araç ve sürücü kartında 'Olaylar' bölümü, filo raporunda özet. Sürüş ihlali verisi sağlayıcıdan alınabiliyorsa TrackingProvider üzerinden içe alma. shipment.distance_km'nin her seferde dolması.

**Bağımlılık:** Hangi olayların puana gireceği kararı; sürüş davranışı için 10.8

**Kanıt:**
- VAR — zamanında teslim: BE/reporting/service/ReportService.java — drivers(): proof_of_delivery.delivered_at <= shipment.planned_delivery (sürücü bazında; araç için aynı birleştirmeyle türetilebilir)
- VAR — masraf: BE/fleet/service/FleetInsightService.java — vehicleCosts(): bakım/onarım/lastik/yakıt/genel masraf, km başına maliyet
- VAR — yakıt verimi: FleetInsightService.fuelConsumption(): L/100 km ve %25 üstü anomali (araç bazında; sürücüye bağlanmıyor)

### 10.17 — (Ek c) Firma yönetici ayar sayfasında birden çok (2–3) araç takip sağlayıcısı için kullanıcı adı, şifre, API adresi gibi ayarlar girilebilir.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Hiç yok. E-belge ayar deseni (şifreli saklama, şifrenin yanıtta dönmemesi, boş şifrenin korunması, denetim kaydı) örnek alınabilir; ancak o yapı şirket başına TEK satırdır (PK = company_id), takip sağlayıcısı için kiracı başına ÇOK satır gerekir. Ayrıca e-belge ayarı bugün yalnız saklanıyor, hiçbir istemci onu kullanmıyor: 'ayar → çalışan dış istemci' zinciri projede henüz örneklenmemiş.

**Yapılacak:** Migration (tenant): tracking_provider (id, name, provider_type — ARVENTO/…/GENERIC, api_url, username, password_enc, api_key_enc, extra JSON, enabled, poll_interval_sec, last_sync_at, last_error, denetim kolonları, deleted) + etkin adlar için tekil dizin; yeni yetki (ör. INTEGRATION_MANAGE) ve role_permission ekleri (yönetici rolü). Backend: TrackingProviderSettingsService (CompanyEDocumentSettingsService deseni), CryptoConfig'te ayrı tuzlu yeni TextEncryptor bean'i, uçlar GET/POST/PUT/DELETE /api/v1/integration/tracking-providers ve POST /{id}/test. Ekran (MUI): Entegrasyonlar altında 'Araç Takip Sağlayıcıları' — liste (ad, tür, durum, son eşitleme, son hata) + form (tür, API adresi, kullanıcı adı, şifre, çekme sıklığı, etkin) + 'Bağlantıyı sına'; bağlı araç varken silme engeli. Türe göre değişen ek alanlar için extra JSON + tür başına alan tanımı.

**Bağımlılık:** Sağlayıcıların istediği kimlik alanlarının netleşmesi; ayarın kiracı mı şirket mi düzeyinde olacağı

**Kanıt:**
- Takip sağlayıcı ayarı için tablo, servis, uç ya da ekran yok (tenant V1–V41 listelendi; 'tracking_provider' vb. arama boş)
- Örnek yapı: BE/organization/CompanyEDocumentSettingsService.java — save(): boş şifre kayıtlıyı korur, @Qualifier("edocumentSecretEncryptor") TextEncryptor ile password_enc, yanıtta yalnız 'şifre var' bayrağı, AuditEvent
- MIG/tenant/V22__company.sql — company_edocument_settings (şirket başına tek satır)

### 10.18 — (Ek c) Araç tanım ekranında takip sağlayıcısı / cihaz markası seçimi (tek sağlayıcı varsa seçili gelir) ve araca takılı cihazın seri numarası alanı vardır.

**Durum:** EKSİK · **Büyüklük:** S

**Eksik / çekince:** Alanlar yok; konum eşlemesi yalnız plakayla (sağlayıcıda plaka farklı yazılmışsa ya da plaka değişirse eşleşmez). Araç için toplu içe aktarma ucu da görülmedi; 75 aracın cihaz bilgisi tek tek girilir.

**Yapılacak:** Migration: vehicle ADD tracking_provider_id UUID REFERENCES tracking_provider(id), tracking_device_serial VARCHAR(60); tekil dizin (tracking_provider_id, tracking_device_serial) WHERE ikisi dolu ve deleted = false. Backend: SaveVehicleRequest/VehicleResponse/Vehicle.update'e iki alan; FleetRegistryService'te doğrulama (sağlayıcı etkin mi, seri no başka araçta mı). Ekran: VehiclesPage formuna 'Takip sağlayıcısı / cihaz' seçimi (seçenekler GET /integration/tracking-providers; yeni araçta tek etkin kayıt varsa defaultValue o) ve 'Cihaz seri no'; araç detayında son sinyal zamanı. Toplu ilk yükleme için CSV (plaka → sağlayıcı, seri no). Takip cihazlı dorseler için aynı alanlar.

**Bağımlılık:** 10.17 (tracking_provider tablosu)

**Kanıt:**
- MIG/tenant/V6__create_fleet.sql — vehicle tablosunda takip sağlayıcı/cihaz kolonu yok; sonraki migration'larda vehicle'a böyle kolon eklenmemiş
- FE/pages/fleet/VehiclesPage.tsx — useVehicleFields(): plate, kind, brand, model, modelYear, capacityTon, capacityM3, capacityPallet, fuelType, ownership, status, branchId; vehiclePayload aynı 12 alan
- BE/integration/service/GpsService.java — ingest(): eşleme yalnız plaka ile (CsvRows.plate)

### 10.19 — (Ek a'nın ön koşulu) Aracın alışılmış sürücüsü ve çekicinin alışılmış dorsesi tanımlanabilir; öneride takım olarak hazır gelir (ürün sahibi: 'normalde bir aracı genelde bir personel kullanır').

**Durum:** EKSİK · **Büyüklük:** S

**Eksik / çekince:** Önceki denetçi bunu 10.14 içinde geçiştirmişti; ayrı ve küçük bir iştir, otomatik öneri ile puanın temelidir. Bugün her seferde üç kaynak elle seçilir; araç seçilince sürücüsü ve dorsesi gelmez.

**Yapılacak:** Migration: vehicle.default_driver_id UUID REFERENCES driver(id), vehicle.default_trailer_id UUID REFERENCES vehicle(id) (istenirse geçmişli vehicle_assignment tablosu: araç, sürücü, başlangıç, bitiş). Backend: SaveVehicleRequest/VehicleResponse alanları; CandidatesResponse'a araç başına varsayılan sürücü/dorse kimliği. Ekran: VehiclesPage formunda iki seçim; atama diyaloğunda araç seçilince sürücü ve dorse önerilen değerle dolar (değiştirilebilir). Diğer maddelerdeki araç zimmeti ile aynı kayıt kullanılmalı.

**Bağımlılık:** Zimmet modelinin (tek alan mı, tarihçeli tablo mu) diğer maddelerle ortak kararı

**Kanıt:**
- MIG/tenant/V6__create_fleet.sql — vehicle ve driver tablolarında varsayılan sürücü/dorse ya da zimmet kolonu yok
- backend/src/main içinde default_driver / defaultDriver / zimmet / assigned_driver / default_trailer araması boş
- FE/pages/operations/LegsSection.tsx — AssignFleetDialog: defaultValue yalnız etabın mevcut ataması; araç seçilince sürücü/dorse kendiliğinden dolmaz

## Açık sorular

- Arvento: müşterinin web servis (API) erişimi var mı; hangi kimlik alanları gerekiyor, servis dokümanı ve istek sınırı nedir, araç hangi anahtarla tanınıyor (plaka mı, cihaz/seri numarası mı)?
- Müşterinin diğer (eski/yeni) takip sağlayıcıları hangileri? Her biri için ayrı istemci yazılacağından sayı ve marka iş büyüklüğünü doğrudan değiştirir.
- Takip sağlayıcı ayarı kiracı (firma) düzeyinde mi, çoklu şirket yapısında şirket (tüzel kişi) düzeyinde mi tutulmalı? Ayarı hangi rol yönetecek?
- Üretim sunucusunda dosya virüs taraması (ClamAV) kurulu mu, yoksa FILE_SCAN_MODE kapalı mı? Kapalı değilse ve ClamAV yoksa sürücünün imzalı teslimi kaydedilemez.
- Bu müşteri için plan sınırları ne olacak? Dorseler araç sınırına, her sürücü hesabı kullanıcı sınırına sayılıyor.
- Harita için hangi karo/harita sağlayıcısı kullanılacak (ücretsiz OpenStreetMap koşulları yeterli mi, ücretli mi)? Üretimdeki güvenlik başlıkları buna göre ayarlanmalı.
- Müşterinin müşterisine canlı konum gösterilsin mi: hiç / yalnız şehir + tahmini varış / harita? (Bugün bilinçli olarak gösterilmiyor; ticari gizlilik ve KVKK kararı gerekir.)
- Gecikme uyarısı: eşik kaç dakika, kime gidecek, hangi kanal (ekran içi, e-posta, SMS/WhatsApp), müşteriye de bildirilecek mi?
- ETA nasıl hesaplanacak: kuş uçuşu × katsayı ya da mesafe tablosuyla kaba tahmin mi, ücretli rota servisi mi? Sürücü mola/dinlenme süreleri hesaba katılacak mı?
- Teslim/yükleme noktalarının koordinatı nereden gelecek: koordinatlı müşteri adres kütüğü, haritadan işaretleme ya da adres çözümleme servisi? Bugün yalnız şehir adı serbest metin.
- Performans puanı: hangi ölçütler ve ağırlıklar; 'uzun yol' kaç km üstü; dönem (son 3/6/12 ay); puan sürücüye gösterilecek mi; yönetici elle düzeltebilecek mi; veri birikene kadar yeni sürücü/araç nasıl sıralanacak?
- Ceza, hasar, kaza, arıza ve şikâyet kayıtlarını kim, hangi ekrandan girecek? Ceza masrafı ya da hasar bedeli belgesi girilirken sürücü VE araç birlikte zorunlu olsun mu (bugün yalnız biri seçilebiliyor)?
- Araç–sürücü–dorse sabit eşleşmesi tek alan mı (varsayılan sürücü/dorse), tarihçeli zimmet kaydı mı olacak? Diğer maddelerdeki araç zimmetiyle aynı kayıt mı kullanılacak? Çekicide dorse seçimi zorunlu olmalı mı?
- 'Yolda gelen araç' için boşalma anı ne sayılacak: planlanan etap bitişi mi, sürücünün 'Boşaltıldı/Teslim' bildirimi mi, GPS'e göre tahmini varış + boşaltma süresi mi? Seferler arası asgari tampon kaç saat? Ayrı bir 'yük hazır tarihi' alanı gerekli mi?
- Belge engeli ayarı bu müşteri için kilitli (her zaman engel) mi kalmalı, kim değiştirebilmeli? Yola çıkışta belgeler yeniden denetlensin mi? Taşeron araçlarında belge denetimi istenir mi?
- Canlı öncesi 75 araç, dorseler ve sürücülerin belge bitiş tarihleri ile takip cihazı seri numaraları toplu (CSV) mı yüklenecek, elle mi girilecek?
- Teslimde fotoğraf zorunlu olsun mu; birden çok fotoğraf ve hasarlı/eksik teslim işareti gerekli mi? İmzalı teslim tutanağı PDF olarak müşteriye e-postayla gitsin mi?
- Sürücü telefonundan gelen konum, sağlayıcı konumu varken de kullanılsın mı (yedek kaynak)? Ham konum verisi ne kadar süre saklanacak?
- Yola çıkış/teslim e-postası yalnız seferin carisindeki işaretli kişilere gidiyor; alıcı firmaya ya da sefere özel adreslere de gönderilsin mi?
- Yoldaki seferde araç/sürücü değişimi (arıza, aktarma) ve sefer tarihinin sonradan değiştirilmesi gerekiyor mu? Bugün ikisi de yapılamıyor.
- Yeni sefer ve atama ekranı için ayrı ön yüz tasarım planlaması ne zaman yapılacak? Otomatik öneri paneli (10.14) bu tasarıma bağlı.

## İkinci geçişte değişenler

- **10.5:** EKSIK → KISMI. Çakışma denetimi planlanan saatlere dayandığı için (ShipmentLegRepository.conflicting), başka seferde olup planlanan bitişi yeni kalkıştan önce olan araç ve sürücü bugün de aday listesinde yer alıyor ve atanabiliyor; etabı önceki gün biten kaynak 'Uygun' görünüyor. Yani iddianın çekirdeği (yoldaki kaynağın yeni sefere önceden bağlanabilmesi) var. Eksik olan: kaynağın yolda olduğunun, mevcut seferinin, boşalma yeri ve zamanının gösterilmesi; aynı gün boşalan kaynağın listede yanlışlıkla 'Başka seferde / Engelli' görünmesi (DispatchService.busyBetween gün bazlı); boşalma yerinden yeni yükleme yerine yetişme hesabı ve GPS'e dayalı tahmin. Önceki 'karşılığı yok' değerlendirmesi fazla sertti; geliştirme kapsamı aynı kalıyor.

## Denetçi notları

İKİNCİ DENETİM SONUCU: Önceki bulguların büyük bölümü kodda doğrulandı; kanıt gösterilen dosya ve metotlar var ve söyleneni yapıyor. Bir durum değişti (10.5 EKSİK → KISMİ), bir alt iddia eklendi (10.19), 10.14'ün büyüklüğü M'den L'ye çıkarıldı, 10.16'da ceza verisine ilişkin tespit düzeltildi. VAR denen altı alt iddia (10.1, 10.2, 10.3, 10.6, 10.10, 10.12) çürütülemedi; ancak hepsinin canlıda koşulları var.

BUGÜN MÜŞTERİ METNİNDE DOĞRU OLMAYAN CÜMLELER:
1. 'Araçlar ZTO TMS haritasında görünür; Arvento ekranına ayrıca girmezsiniz' — harita ve sağlayıcı bağlantısı yok.
2. 'Araç planlanan varış saatine yetişemeyecekse sistem operasyonu uyarır' — yok.
3. 'Müşteri aracım nerede diye aramaz' — takip sayfası yalnız durum adımı gösterir.
4. 'Yolda gelmekte olan uygun araç ve sürücüler de listelenir' — bu kaynaklar atanabiliyor ama yolda oldukları, nerede/ne zaman boşalacakları gösterilmiyor; aynı gün boşalan araç listede 'Başka seferde' görünüyor.
5. 'Evrak aynı dakika ofistedir' — kayıt sunucuya düşer ama ofise bildirim ya da kendini yenileyen ekran yok; çevrimdışında gecikir.

ÖNCEKİ DENETÇİNİN ATLADIĞI CANLI RİSKLERİ:
- Üretim profilinde dosya taraması varsayılanı ClamAV (application-prod.yml). Sürücünün imza/fotoğraf dosyaları FileService.storeSubmitted ile taramadan geçer; tarayıcıya ulaşılamazsa teslim 503 ile geri alınır ve telefon kuyruğunda süresiz bekler. Üretim sunucusunda ClamAV kurulu mu, FILE_SCAN_MODE ne — koddan görülemiyor; canlı öncesi doğrulanmalı.
- Plan sınırları: PlanLimitService araç sayısına dorseleri de katar (vehicle tablosu) ve DISABLED olmayan her kullanıcıyı sayar. 75 çekici + dorseler + her sürücüye bir kullanıcı hesabı için plan buna göre tanımlanmalı; hazır tek plan 10 kullanıcı / 25 araç / ayda 200 sefer.
- Belge engeli MISSING'i de engeller: tüm araç, dorse ve sürücülerin beş zorunlu belgesi girilmeden hiçbir atama yapılamaz; toplu içe aktarma yok.
- Yeni sefer formundaki 'ADR' kutusu atamayı etkilemez; ADR belge denetimi yalnız kargo satırında ADR sınıfı doluysa çalışır.
- Belge engeli ayarını (block_on_expired) FLEET_EDIT yetkisi olan herkes kapatabilir.
- Sefer oluştuktan sonra etap tarihi değiştirilemez; yoldaki seferde araç/sürücü değiştirilemez.

MİMARİ GÖZLEMLER:
- Aday listesi (FleetInsightService.availability + DispatchService.busyBetween) GÜN bazlı, atama denetimi (ShipmentLegRepository.conflicting) SAAT bazlı. Öneri ve puan işinden önce tek bir saat bazlı 'kaynak zaman çizelgesi' sorgusuna indirgenmeli; kendi etabı dışlanmalı.
- Çakışma ve GPS–sefer eşlemesi (billableAt) yalnız planlanan saatlere dayanıyor: sefer gecikince araç serbest sayılıyor ve konum/geofence olayı sefere bağlanmıyor.
- Sefer çıkış/varış yerleri serbest metin (VARCHAR(100)), koordinat yok. ETA, gecikme uyarısı, yakınlık sıralaması ve harita için teslim noktası koordinatı ya da geofence bağı şart; Madde 10'un en temel veri eksiği.
- GpsService.ingest her çağrıda tüm araçları ve bölgeleri yükler, plaka ile eşler; sağlayıcıdan toplu çekmeye geçerken vehicleId tabanlı toplu sürüm yazılmalı. vehicle_position için saklama/temizleme yok.
- Sürücü uygulaması PWA; konum yalnız sayfa açıkken ve sürücü izni açıksa gelir — filo takibi için güvenilir kaynak değil.
- Yeni sefer formu genel FormDialog bileşeni; öneri paneli için özel sayfa gerekir (ürün sahibinin istediği ön yüz tasarım planlamasıyla birlikte ele alınmalı).

YENİDEN KULLANILABİLECEKLER:
- Şifreli ayar saklama: CompanyEDocumentSettingsService + edocumentSecretEncryptor + CompanyEDocumentTab.tsx (çok satırlı tabloya uyarlanır).
- Sağlayıcı soyutlaması: EDocumentProvider, MockEDocumentProvider (@Profile("!prod")), UnconfiguredEDocumentProvider.
- Kiracı başına zamanlanmış iş: EDocumentStatusJob + TenantJobs.forEachActiveTenant.
- Konum kaydı, tekilleştirme, geofence olayı, mesafe hesabı: GpsService.
- Güzergâh süre/mesafe: route_distance + TableDistanceProvider.
- Bildirim: NotificationTopic, InstantMail, DigestSection, DailyDigestMailer; müşteri e-postası için DeliveryNotifier / ShipmentNoticeEmail.
- Puan bileşenleri: ReportService.kpi()/drivers(), FleetInsightService.vehicleCosts()/fuelConsumption(), expense tablosunun DRIVER/VEHICLE bağlamı.
- Herkese açık takip: ShipmentTrackingService / PublicTrackingController / TrackingPage.

ÖNERİLEN SIRA: (1) tracking_provider ayarı + araç cihaz alanları + varsayılan sürücü/dorse (10.17, 10.18, 10.19) → (2) Arvento istemcisi + çekme işi (10.8) → (3) harita (10.7) → (4) varış noktası koordinatı + ETA + gecikme uyarısı (10.9) → (5) müşteri takip sayfasında konum/ETA (10.11) → (6) saat bazlı aday sorgusu + yolda gelenler + otomatik öneri (10.2, 10.5, 10.4, 10.14) → (7) olay kaydı + performans puanı (10.16, 10.15). Küçük işler (10.1, 10.6, 10.10, 10.12, 10.13) araya alınabilir. Kaba toplam: 3 L + 7 M + 8 S; tek geliştiriciyle yaklaşık 9–11 hafta, Arvento erişimi gecikirse sağlayıcıya bağlı işler kayar.

SINIRLAR: Salt okunur inceleme; hiçbir dosya değiştirilmedi, derleme/test çalıştırılmadı. Durumlar kod okumasına dayanır; çalışma zamanı davranışı, gerçek telefonda sürücü uygulaması ve üretim sunucusu yapılandırması (posta, dosya taraması, atanmış plan) sınanmadı.
