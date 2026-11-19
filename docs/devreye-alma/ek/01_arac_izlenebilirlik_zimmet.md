# Ek 1 — Madde 1 + 3: Araç izlenebilirliği ve zimmet

> Ham doğrulama kaydı (2026-11-19). İki geçişli incelemeden çıkmıştır: ilk denetçi kodu okuyup bulgu yazdı, ikinci denetçi her bulguyu çürütmeye çalıştı. Metinlerdeki "önceki denetçi" ifadesi ilk geçişi kasteder. Ekranlar tarayıcıda denenmedi, test çalıştırılmadı. Özet ve plan için: [03_MUSTERI_TALEPLERI.md](../03_MUSTERI_TALEPLERI.md), [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md).

Büyüklük: S = 1 güne kadar, M = birkaç gün, L = 1–2 hafta, XL = daha büyük. Yollar depo köküne göredir.

## Özet tablo

| No | Durum | Büyüklük | Alt iddia |
|---|---|---|---|
| 1.1 | VAR | — | Araç kartı ve araç detay ekranı vardır (kimlik bilgileri, belgeler, takvim kapatma, dosyalar). |
| 1.2 | EKSİK | L | Bir aracın tüm hareketleri (sefer, yakıt, bakım/onarım/lastik, genel masraf, geçiş ücreti, zimmet) cari hesap ekstresi gibi tek kronolojik listede, yürüyen toplamla görülür. |
| 1.3 | KISMİ | M | Bir aracın nerelere gittiği (araç bazında sefer/etap geçmişi: tarih, çıkış–varış, müşteri, durum) listelenir. |
| 1.4 | KISMİ | L | Her seferde aracın ne kadar yakıt yaktığı (sefer başına litre ve tutar) görülür. |
| 1.5 | VAR | — | Araç bazında ortalama yakıt tüketimi (L/100 km) hesaplanır ve ekranda gösterilir; anormal tüketim işaretlenir. |
| 1.6 | KISMİ | M | Sefer başına km ve aracın dönem/ortalama km'si izlenir; araç km sayacı geçmişi tutulur. |
| 1.7 | EKSİK | S | Ortalama yakıt birim fiyatı (TL/litre) araç ve dönem bazında görülür. |
| 1.8 | KISMİ | S | Km başına maliyet (TL/km) ve km başına yakıt maliyeti araç bazında görülür. |
| 1.9 | KISMİ | M | Aracın çıkardığı tüm masraflar (yakıt, bakım, onarım, lastik, geçiş, ceza, sigorta, genel masraf) araç bazında dökülür. |
| 1.10 | EKSİK | S | Araca ait zimmet listesi araç kartında görülür. |
| 1.11 | KISMİ | M | Araç–sefer–şoför ilişkisi geçmişe dönük sorgulanır (hangi araç, hangi dorse, hangi şoförle hangi sefere gitti). |
| 1.12 | EKSİK | S | Araç dökümü, araç maliyet raporu ve yakıt tüketimi Excel/PDF olarak dışa aktarılır. |
| 1.13 | EKSİK | M | Araca kalıcı sürücü (ve çekiciye kalıcı dorse) tanımlanır; atamada varsayılan olarak gelir ve aracın o anki sorumlu sürücüsü bilinir. |
| 3.1 | EKSİK | M | Zimmetlenecek demirbaş/ekipman tanımlanır (ad, kategori, seri no, değer, durum). |
| 3.2 | EKSİK | M | Araca zimmet verilir (yangın tüpü, stepne, branda, spanzet, HGS etiketi, takograf vb. hangi araca ne zaman verildi). |
| 3.3 | EKSİK | S | Sürücüye zimmet verilir (telefon, tablet, yakıt kartı, takograf kartı vb. kime ne zaman verildi). |
| 3.4 | EKSİK | M | Zimmetin iade ve geçmişi izlenir (ne zaman iade edildi, hangi kondisyonda; kayıp/hurda). |
| 3.5 | EKSİK | M | Zimmet listesi ekranı vardır (tüm zimmetler; araç, sürücü, kategori, durum süzgeci) ve liste/zimmet tutanağı dışa aktarılır. |
| 3.6 | KISMİ | M | Kayıp/hasarlı zimmet sürücüye borç yazılır (cari) ve gerekirse maaştan kesilir. |
| 3.7 | EKSİK | M | Araca zimmetlenen her kalem aynı anda onu teslim alan şoförün adına da kayıtlıdır; aracın sürücüsü değişince zimmet devir-teslimle yeni sürücüye geçer. |

## Ayrıntı

### 1.1 — Araç kartı ve araç detay ekranı vardır (kimlik bilgileri, belgeler, takvim kapatma, dosyalar).

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Uçtan uca çalışıyor; durum doğru. Ek koşullar: (1) Varsayılan planda 25 araç sınırı var ve sayım çekici + dorse + taşeron + servis dışı tüm satırları kapsar; 75 çekici ve dorseleri için yaklaşık 150 kayıt gerekir. Plan yönetim konsolundan yükseltilebilir (yapılandırma, kod işi değil). (2) Araç formunda km sayacı yok (SaveVehicleRequest'te odometer alanı yok); devralınan aracın güncel km'si yalnız ilk gider kaydıyla girilebilir. (3) Araç kartında sürücü alanı yok; detay ekranında sefer, gider, zimmet, sürücü bölümü yok. (4) Liste yalnız plaka/marka arar; tür ve durum süzgeci yok.

**Yapılacak:** Bu alt iddia için iş yok. Detay ekranının sekmeli yapıya çevrilmesi 1.2, 1.3, 1.9, 1.10, 1.13 işleriyle gelir; ekran düzeni ayrı ön yüz tasarım planında seçilecek (ürün sahibi kararı).

**Bağımlılık:** Plan sınırının müşteri için yükseltilmesi (yapılandırma).

**Kanıt:**
- backend/src/main/java/org/ece/blackrose/fleet/web/FleetController.java (GET /api/v1/fleet/vehicles, GET/PUT /vehicles/{id}, POST /vehicles; FLEET_VIEW / FLEET_EDIT)
- backend/src/main/java/org/ece/blackrose/fleet/service/FleetRegistryService.java (createVehicle -> planLimits.require(VEHICLES); getVehicle -> scope.requireVisible)
- frontend/src/pages/fleet/VehiclesPage.tsx (VehiclesPage; VehicleDetailPage: DocumentsSection, BlocksSection, yakıt tablosu, FilesSection)

### 1.2 — Bir aracın tüm hareketleri (sefer, yakıt, bakım/onarım/lastik, genel masraf, geçiş ücreti, zimmet) cari hesap ekstresi gibi tek kronolojik listede, yürüyen toplamla görülür.

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Başka ad ya da modülde karşılığı bulunamadı. Tedarikçi cari ekstresinde araç gideri satırı araca bağlantı verir (AccountTransactionQueryService: VEHICLE_EXPENSE -> /fleet/vehicles/{id}) ama bu carinin ekstresidir, aracın değil. Kaynaklar dört ayrı tabloda (shipment_leg, vehicle_expense, expense.vehicle_id, trip_cost) ve farklı tarih tiplerinde (sefer TIMESTAMPTZ, gider DATE) duruyor.

**Yapılacak:** Backend: VehicleLedgerService + native UNION ALL sorgu: (a) shipment_leg+shipment (vehicle_id ya da trailer_id = araç), (b) vehicle_expense, (c) expense where vehicle_id (POSTED), (d) trip_cost (etabı bu araca ait; vehicle_expense_id dolu olanlar (b) ile tekilleştirilir), (e) zimmet veriliş/iade/devir satırları. Uç: GET /api/v1/fleet/vehicles/{id}/ledger?from&to&types&page -> satır: tarih, tür, referans (sefer no/belge no), güzergâh, sürücü, km, litre, tutar TL, yürüyen maliyet (pencere fonksiyonu); başlıkta özet (sefer adedi, toplam km, litre, L/100 km, TL/L, TL/km, toplam masraf; karara göre gelir ve kâr). Tarihler TenantClock ile kiracı saat dilimine çevrilir; LIMITED kullanıcı kapsamı her kaynağın kendi branch_id'siyle uygulanır. Ekran: araç detayında 'Hareket dökümü' bölümü (düzen ayrı ön yüz tasarım planında seçilecek; mevcut cari ekstre ekranları örnek). Migration gerekmez (zimmet tabloları hariç). FleetIT'e test. Yeniden kullanım: shipment_leg_vehicle_idx/trailer_idx, vehicle_expense_vehicle_idx, ReportService BASE sorgusundaki gider mantığı, TableExporter ya da frontend zto/export/excel.ts.

**Bağımlılık:** 1.4 ve 1.6 (sefer km ve sefer yakıtı kolonlarının dolu gelmesi için), 3.x (zimmet satırları için), ön yüz tasarım kararı. Çekirdek döküm bunlar olmadan yazılabilir.

**Kanıt:**
- backend/src/main/java/org/ece/blackrose/fleet/web/FleetController.java (araç için yalnız /vehicles/{id}, /vehicles/{id}/fuel-consumption, /expenses?vehicleId, /reports/vehicle-costs; döküm ucu yok)
- backend/src/main/java/org/ece/blackrose/fleet/service/FleetInsightService.java (fuelConsumption, vehicleCosts; birleşik döküm yok)
- frontend/src/pages/fleet/VehiclesPage.tsx (VehicleDetailPage: döküm bölümü yok)

### 1.3 — Bir aracın nerelere gittiği (araç bazında sefer/etap geçmişi: tarih, çıkış–varış, müşteri, durum) listelenir.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Önceki eksik listesi doğru. Ekler: (1) Sefer listesi satırında araç ve sürücü hiç görünmüyor (ShipmentSummary'de alan yok); yalnız sefer detayında ve etkin seferler panosunda görünür. (2) Kârlılık raporunun araç kırılımı dorseyi saymaz. (3) Çıkış/varış serbest metin; il/ilçe yapılı olmadığı için 'nerelere gitti' özetleri yazım farkına duyarlı. (4) Seferi olmayan hareket (boş dönüş, servise gidiş) hiçbir yerde kayıt değil. (5) GPS tarafında araç bazında güzergâh geçmişi ucu/ekranı yok; yalnız son konum ve son bölge olayları. (6) Gerçek kalkış/varış zamanı etapta tutulmuyor; shipment_event/driver_event/proof_of_delivery'den türetilmeli.

**Yapılacak:** ShipmentLegRepository'ye araç (vehicle_id veya trailer_id) ve tarih aralığına göre sayfalı native sorgu; uç GET /api/v1/fleet/vehicles/{id}/trips?from&to. Satır: sefer no, müşteri, etap güzergâhı, planlanan/gerçek tarih, sürücü, dorse, durum, km, navlun. GET /shipment/shipments'e vehicleId ve driverId süzgeci; ShipmentSummary'ye ilk etabın plaka ve sürücü adı. Ekran: araç detayında 'Seferler' bölümü; ShipmentsPage'e araç ve sürücü süzgeci ve kolonu. 1.2 dökümünün sefer satırları aynı sorguyu kullanır.

**Bağımlılık:** Madde 2 (şoför izlenebilirliği) ile aynı sorgu; birlikte yazılmalı.

**Kanıt:**
- backend/src/main/resources/db/migration/tenant/V7__create_shipment.sql (shipment_leg.vehicle_id/trailer_id/driver_id; origin/destination VARCHAR(100) serbest metin; shipment_leg_vehicle_idx)
- backend/src/main/java/org/ece/blackrose/shipment/repository/ShipmentRepositories.java (ShipmentRepository.search: yalnız durum + numara/çıkış/varış metni; ShipmentLegRepository.activeBetween yalnız QUOTED–IN_TRANSIT)
- backend/src/main/java/org/ece/blackrose/shipment/web/ShipmentController.java (GET /shipments: status, search; GET /board)

### 1.4 — Her seferde aracın ne kadar yakıt yaktığı (sefer başına litre ve tutar) görülür.

**Durum:** KISMİ · **Büyüklük:** L

**Eksik / çekince:** Önceki eksik listesi doğru ve abartısız. Ekler: (1) 'Gider bağla' diyaloğunda sefer gider türünü kullanıcı seçer ve listede araç giderinin türü görünmez; lastik gideri FUEL olarak bağlanabilir. Sefer yakıtı sorgusu trip_cost.kind'a değil vehicle_expense.kind = 'FUEL' koşuluna dayanmalı. (2) Bağlanabilir giderler yalnız çekici/kamyon için listelenir; dorse giderleri bağlanamaz. (3) Kapanmış (CLOSED) sefere gider bağlanamaz; yakıt kartı ekstresi ay sonunda gelirse kapanan seferlerin yakıtı araçta kalır, sefere düşmez. (4) Sefer başına litre toplamı hiçbir sorgu, DTO ya da ekranda yok (CostResponse ve LinkableExpense litre taşımıyor). (5) Bir yakıt alımı tek sefere bağlanır; paylaştırma yok. (6) Sürücü uygulamasından girilen yakıtta litre/km yok ve tüketim hesabına girmez.

**Yapılacak:** (a) SaveVehicleExpenseRequest'e isteğe bağlı shipmentId/legId; VehicleExpenseService.create içinde TripFinanceService.addCost ile aynı işlemde bağlama; ExpenseDialog'a aracın o tarihteki seferlerinden seçim (ShipmentLegRepository.billableAt yeniden kullanılır). (b) driver_expense'e liters, odometer_km kolonları ve sürücü uygulaması formuna alanlar; onayda FUEL türü için VehicleExpenseService üzerinden vehicle_expense (sürücü cebinden ödediyse sürücü carisine alacak) + bağlı trip_cost; böylece defter kaydı tek yerden yazılır. (c) Sefer yakıt özeti sorgusu: shipment_id -> sum(ve.liters), sum(ve.tl_amount) where ve.kind = 'FUEL'; ShipmentResponse/ProfitResponse ve 1.2 dökümüne fuelLiters, fuelTl, litersPer100Km. (d) Paylaştırma: karar verilen kurala göre (sefer başı–sonu km aralığına düşen tüketim ya da km oranı) yakıtın birden çok sefere dağıtımı; trip_cost_expense_uq tek sefer kuralı bu durumda gevşetilir ya da dağıtım ayrı bir görünümde hesaplanır. (e) LinkExpenseDialog etiketine gider türü; bağlamada tür araç giderinden türetilir. (f) Kapanmış sefere yalnız bilgi amaçlı (finans kaydı üretmeyen) yakıt bağlama.

**Bağımlılık:** 1.6 (sefer km); yakıtın sefere dağıtım kuralı kararı; sürücü uygulaması değişikliği (madde 4–5).

**Kanıt:**
- backend/src/main/resources/db/migration/tenant/V7__create_shipment.sql (trip_cost.vehicle_expense_id; trip_cost_expense_uq: bir araç gideri tek sefere)
- backend/src/main/java/org/ece/blackrose/shipment/service/TripFinanceService.java (addCost -> linkExpense: gider tutarının tamamı tek sefere; tür istekteki kind'dan gelir)
- backend/src/main/java/org/ece/blackrose/shipment/service/LinkableExpenseService.java (forShipment: yalnız ShipmentLeg.vehicleId, etap tarihleri ±1 gün, aynı şirket)

### 1.5 — Araç bazında ortalama yakıt tüketimi (L/100 km) hesaplanır ve ekranda gösterilir; anormal tüketim işaretlenir.

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Hesap ve ekran uçtan uca var; çürütülemedi. Güvenilirlik koşulları: (1) Yalnız filo ekranından ya da projenin kendi CSV biçimiyle girilen yakıt hesaba girer; CSV'de km sütunu zorunlu, km'siz sağlayıcı ekstresi satır hatası verir. Sürücü uygulamasından girilen yakıt hiç girmez (bkz. 1.4). (2) Kod 'her alımda depo dolu' varsayar; kısmi dolumda satır bazındaki oran ve anomali etiketi yanıltır (dönem ortalaması bundan az etkilenir). (3) Aynı km'de iki fiş girilirse fuelConsumption ikinci fişin litresini ortalamaya katmaz (mesafe 0 olduğu için atlanır); costRow ise katar, iki ekran farklı sonuç verebilir. (4) Araç detayındaki ortalama tüm zamanlar içindir; tarih aralığı seçilemez.

**Yapılacak:** Zorunlu iş yok. İsteğe bağlı iyileştirme: vehicle_expense'e full_tank BOOLEAN ve hesabın dolu–dolu aralıklara göre yapılması; fuelConsumption'a from/to parametresi; aynı km'deki fişlerin litrelerinin birleştirilmesi.

**Kanıt:**
- backend/src/main/java/org/ece/blackrose/fleet/service/FleetInsightService.java (fuelConsumption: ardışık alımlar arası km / sonraki alımın litresi; ANOMALY_FACTOR 1.25; costRow/per100)
- backend/src/main/java/org/ece/blackrose/fleet/web/FleetController.java (GET /fleet/vehicles/{id}/fuel-consumption; GET /fleet/reports/vehicle-costs)
- frontend/src/pages/fleet/VehiclesPage.tsx (VehicleDetailPage: ortalama + satır bazında L/100 km + anomali etiketi; uç gerçekten çağrılıyor)

### 1.6 — Sefer başına km ve aracın dönem/ortalama km'si izlenir; araç km sayacı geçmişi tutulur.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Önceki eksik listesi doğru. Sefer km'si planlanan güzergâh mesafesidir ve isteğe bağlıdır (mesafe tablosunda yoksa ve elle girilmezse boş kalır); etap bazında yoktur. Sefer başı/sonu km sayacı hiçbir yerde alınmıyor. Km geçmişi ayrı kayıt değil; yalnız gider satırlarındaki odometer_km'den dolaylı çıkar. Araç kartından km girilemiyor ve düzeltilemiyor; yanlış yüksek girilen km geri alınamaz (recordOdometer yalnız artar, gider ters kaydı sayacı düşürmez) ve bakım km hatırlatması bu değere bağlıdır. Dönem km'si rapor ucunda hesaplanıyor ama ekranda yok. Boş km ve sefer başına ortalama km yok. GPS konumlarından km türetilmiyor.

**Yapılacak:** Migration (sıradaki boş V): shipment_leg'e start_odometer_km, end_odometer_km, actual_km; yeni vehicle_odometer_log (vehicle_id, recorded_at, km, source FUEL|TRIP_START|TRIP_END|MANUAL|GPS, source_id, düzeltme için ters kayıt alanı). Servis: OdometerService (kayıt, geriye gidişte uyarı, elle düzeltme); Vehicle.recordOdometer bunu çağırır. Uçlar: POST /fleet/vehicles/{id}/odometer (elle giriş/düzeltme; açılış km'si için de kullanılır), sürücü uygulamasında yola çıkış ve teslimde km alanı (TripEventRequest ve deliver'a odometerKm). Ekran: araç formuna açılış km'si, araç detayında km geçmişi; dökümde sefer km; FleetReportsPage'e distanceKm, liters, sefer başı ortalama km kolonları. GPS km'si için GpsService.distanceMeters ve vehicle_position yeniden kullanılabilir.

**Bağımlılık:** Sürücü uygulaması (madde 4–5) km girişi için; araç takip entegrasyonu (madde 10) GPS km'si için; km kaynağı kararı.

**Kanıt:**
- backend/src/main/resources/db/migration/tenant/V7__create_shipment.sql (shipment.distance_km; shipment_leg'de km kolonu yok)
- backend/src/main/java/org/ece/blackrose/shipment/service/ShipmentService.java (create: distanceKm istekten ya da DistanceProvider'dan)
- backend/src/main/resources/db/migration/tenant/V10__create_integration.sql (route_distance elle doldurulan tablo; vehicle_position)

### 1.7 — Ortalama yakıt birim fiyatı (TL/litre) araç ve dönem bazında görülür.

**Durum:** EKSİK · **Büyüklük:** S

**Eksik / çekince:** Hesap, alan ve ekran yok; başka ekranda da bulunamadı. Ham veri mevcut (vehicle_expense.tl_amount, liters, station; VehicleExpenseResponse ikisini de taşıyor).

**Yapılacak:** VehicleCostRow'a fuelLitersTotal (tüm alımlar) ve avgFuelPriceTl (fuelTl / toplam litre); FuelConsumptionRow'a tutar ve unitPriceTl; FleetReportsPage, araç detay yakıt tablosu ve gider listesine kolon. İsteğe bağlı: istasyon bazında ortalama fiyat.

**Kanıt:**
- backend/src/main/java/org/ece/blackrose/fleet/service/FleetInsightService.java (costRow: fuelTl ve liters var, birim fiyat hesabı yok; liters ilk alımı saymaz)
- backend/src/main/java/org/ece/blackrose/fleet/web/FleetDtos.java (VehicleCostRow, FuelConsumptionRow: birim fiyat ve tutar alanı yok)
- frontend/src/pages/fleet/ExpensesPage.tsx (gider listesinde litre kolonu yok; birim fiyat gösterilmiyor)

### 1.8 — Km başına maliyet (TL/km) ve km başına yakıt maliyeti araç bazında görülür.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Toplam TL/km dönem raporunda var. Eksikler doğru: yalnız yakıt TL/km ayrı hesaplanmıyor; sefer üzerinden yazılan giderler (geçiş ücreti, harcırah, sınır, sürücü masrafları) araç maliyetine girmiyor, bu yüzden TL/km olduğundan düşük çıkar; payda yakıt alımlarına dayandığı için dönemde iki yakıt kaydı yoksa oran boş; araç detayında gösterilmiyor.

**Yapılacak:** costRow'a fuelCostPerKmTl; vehicleCosts'a aracın etaplarına düşen trip_cost toplamı (ReportService 'legs' CTE'sindeki paylaştırma yeniden kullanılır; vehicle_expense'e bağlı trip_cost çift sayılmaz). Km paydası 1.6'daki km kaydına geçirilir. Araç detay özetine eklenir.

**Bağımlılık:** 1.6 (güvenilir km paydası)

**Kanıt:**
- backend/src/main/java/org/ece/blackrose/fleet/service/FleetInsightService.java (vehicleCosts/costRow: costPerKmTl = (araç giderleri + araç bağlamlı genel masraf) / (son − ilk yakıt km))
- frontend/src/pages/fleet/FleetReportsPage.tsx (costPerKm kolonu)
- backend/src/main/java/org/ece/blackrose/finance/repository/ExpenseRepositories.java (netTlByVehicle)

### 1.9 — Aracın çıkardığı tüm masraflar (yakıt, bakım, onarım, lastik, geçiş, ceza, sigorta, genel masraf) araç bazında dökülür.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Önceki eksik listesi doğru. Masraf üç ayrı modelde: vehicle_expense (4 tür), expense (araç bağlamı) ve trip_cost. Araç başına dönem toplamı var; tek aracın masraf satırlarını gösteren ekran yok: araç detayında yalnız yakıt tablosu var (bakım/onarım/lastik geçmişi görünmez), filo gider ekranında araç süzgeci yok (backend destekliyor), genel masraf listesinde araç süzgeci yok. Geçiş ücreti araca değil sefere yazılır; sefersiz geçiş yazılamaz. Ceza ve sigorta yalnız genel masraf kalemi. Aynı fatura hem araç gideri hem genel masraf olarak girilebilir (çift sayım).

**Yapılacak:** ExpensesPage'e araç süzgeci (mevcut vehicleId parametresi) ve litre kolonu; araç detayında 'Giderler' bölümü; ExpenseQueryRepository.LIST_WHERE'e vehicleId süzgeci ve uç parametresi; 1.2 dökümünde üç kaynağın birleşimi. Sefersiz geçiş ücreti: ExpenseImportService.postToll'da sefer yoksa expense (context VEHICLE, kalem TOLL) üretimi. Çift sayım için uyarı: aynı araç + tedarikçi + tarih + tutar.

**Bağımlılık:** 1.2 ile ortak sorgu

**Kanıt:**
- backend/src/main/java/org/ece/blackrose/fleet/domain/FleetTypes.java (ExpenseKind: MAINTENANCE, REPAIR, TIRE, FUEL)
- backend/src/main/java/org/ece/blackrose/fleet/repository/FleetRepositories.java (VehicleExpenseRepository.search: vehicleId süzgeci var)
- frontend/src/pages/fleet/ExpensesPage.tsx (istek yalnız kind gönderir; vehicleId kullanılmıyor)

### 1.10 — Araca ait zimmet listesi araç kartında görülür.

**Durum:** EKSİK · **Büyüklük:** S

**Eksik / çekince:** Zimmet modülü hiç yok (bkz. 3.1–3.7). Bugün tek yol, imzalı zimmet formunu araç kartındaki Dosyalar bölümüne yüklemek; bu bir liste değildir.

**Yapılacak:** 3.x'teki model üzerinden: GET /api/v1/fleet/vehicles/{id}/assets (açık atamalar + istenirse geçmiş); her satırda kalem, seri no, adet, veriliş tarihi ve teslim alan sürücü (ürün sahibi kuralı: araç zimmeti aynı satırda sürücü adına da kayıtlıdır). Araç detayında 'Zimmet' bölümü; 1.2 dökümünde veriliş/iade/devir satırları.

**Bağımlılık:** 3.1, 3.2, 3.7

**Kanıt:**
- Proje genelinde zimmet|demirbas|asset|equipment|inventory|custody|envanter araması (docs hariç): zimmet kavramına ait tablo, sınıf, uç, ekran yok; eşleşmeler çek emanet/ciro (finance/Instrument*), bilanço 'assets' ve AuditEvent
- frontend/src/pages/fleet/VehiclesPage.tsx (VehicleDetailPage: zimmet bölümü yok)
- frontend/src/pages/fleet/FleetLayout.tsx (sekmeler: özet, araçlar, sürücüler, giderler, uygunluk, raporlar)

### 1.11 — Araç–sefer–şoför ilişkisi geçmişe dönük sorgulanır (hangi araç, hangi dorse, hangi şoförle hangi sefere gitti).

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** İlişki her etapta kayıtlı ve sefer detayında görülüyor; araca ya da sürücüye göre geçmiş listesi ve araç×sürücü kırılımı yok. Önceki denetçinin 'yeniden atamada önceki atama saklanmıyor' tespiti yalnız yola çıkmadan önceki değişiklikler için geçerli: sefer yola çıktıktan sonra atama kilitlenir (SHIPMENT_NOT_EDITABLE), yani tamamlanan seferlerin kaydı sonradan bozulmaz. Asıl eksik ters yönde: yolda araç ya da sürücü değişimi (arıza, aktarma, sürücü değişimi) kaydedilemez; geçmiş bu durumda yanlış aracı/sürücüyü gösterir. Atama olay notunda plaka/sürücü adı yok.

**Yapılacak:** 1.3'teki sorgunun sürücü karşılığı: GET /api/v1/fleet/drivers/{id}/trips; araç detayında 'bu aracı kullanan sürücüler' özeti (sürücü, sefer adedi, km, litre, ilk/son tarih) ve sürücü detayında 'kullandığı araçlar'. DispatchService.assign olay notuna plaka/dorse/sürücü adı ve önceki atama. Yoldaki seferde kaynak değişimi için etabı bölme ya da değişim kaydı (devreye alma planı DA-1 madde 1.2).

**Bağımlılık:** Madde 2 ile ortak sorgular; 1.13 (kalıcı eşleme) ayrı alt iddia.

**Kanıt:**
- backend/src/main/java/org/ece/blackrose/shipment/service/DispatchService.java (assign: olay notu yalnız 'Etap N atandı'; lockEditable: atama yalnız QUOTED/PLANNED durumunda değişir; board yalnız etkin seferler)
- backend/src/main/java/org/ece/blackrose/shipment/web/ShipmentDtos.java (LegResponse: vehiclePlate, trailerPlate, driverName)
- backend/src/main/java/org/ece/blackrose/reporting/service/ReportService.java (drivers: sürücü başına sefer/teslim/zamanında sayısı; araç kırılımı yok)

### 1.12 — Araç dökümü, araç maliyet raporu ve yakıt tüketimi Excel/PDF olarak dışa aktarılır.

**Durum:** EKSİK · **Büyüklük:** S

**Eksik / çekince:** Filo ekranlarının hiçbirinde dışa aktarım yok. Dışa aktarılabilen komşu raporlar: kârlılık raporunun araç kırılımı (araç başına sefer adedi, gelir, gider, kâr) ve sürücü performansı. İstenen üç listenin (döküm, maliyet, yakıt) hiçbiri aktarılamıyor.

**Yapılacak:** ExportReport'a VEHICLE_COSTS, VEHICLE_LEDGER, FUEL_CONSUMPTION, ASSETS (ya da /fleet altında vehicleId parametreli ayrı uç); TableExporter ve ExportButtons yeniden kullanılır. Yalnız Excel yeterliyse frontend zto/export/excel.ts ile istemci tarafında daha ucuza yapılır. PDF başlığında plaka ve dönem.

**Bağımlılık:** 1.2, 3.5

**Kanıt:**
- backend/src/main/java/org/ece/blackrose/reporting/web/ReportController.java (GET /reports/export: yalnız PROFITABILITY, DRIVERS, POSITION, FORECAST)
- backend/src/main/java/org/ece/blackrose/reporting/web/ReportDtos.java (enum ExportReport)
- frontend/src/pages/fleet/FleetReportsPage.tsx (dışa aktarım düğmesi yok)

### 1.13 — Araca kalıcı sürücü (ve çekiciye kalıcı dorse) tanımlanır; atamada varsayılan olarak gelir ve aracın o anki sorumlu sürücüsü bilinir.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Önceki denetçi bunu 1.11 içinde isteğe bağlı saymıştı. Ürün sahibinin ek bilgisi (genelde bir aracı tek personel kullanır; araç zimmeti teslim alan şoför adına da kayıtlı olacak) bunu zorunlu kılıyor: aracın sorumlu sürücüsü bilinmeden araç zimmeti kimin adına yazılacağı ve sürücü değişiminde devir belirlenemez. Bugün araç–sürücü ilişkisi yalnız sefer etabında.

**Yapılacak:** Migration: vehicle_driver (id, vehicle_id, driver_id, trailer_id NULL, valid_from, valid_to, note, denetim kolonları); kısmi benzersiz indeks (vehicle_id) WHERE valid_to IS NULL. Servis: VehicleDriverService.assign/close (geçmiş korunur, silme yok). Uçlar: GET/POST /api/v1/fleet/vehicles/{id}/driver, GET /fleet/drivers/{id}/vehicle. DispatchService.candidates'e varsayılan sürücü/dorse önerisi; LegsSection atama formunda araç seçilince sürücü ve dorse dolu gelir. Ekran: araç kartında 'Sürücü' alanı ve geçmişi, sürücü kartında 'Aracı'. Sürücü değişimi zimmet devrini tetikler (3.7).

**Bağımlılık:** Çift şoförlü araç ve yedek şoför kuralı kararı.

**Kanıt:**
- backend/src/main/resources/db/migration/tenant/V6__create_fleet.sql (vehicle ve driver tablolarında karşılıklı alan yok)
- backend/src/main/resources/db/migration/tenant (ALTER TABLE vehicle/driver araması: yalnız V13 driver.user_id)
- backend/src/main/java/org/ece/blackrose/fleet/domain/Vehicle.java (sürücü alanı yok)

### 3.1 — Zimmetlenecek demirbaş/ekipman tanımlanır (ad, kategori, seri no, değer, durum).

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Kodda karşılığı yok. Depo modülü bu amaçla kullanılamaz: stok müşteri carisine bağlıdır, kişiye/araca atama, iade, kondisyon kavramı yok. Plandaki Z28 yalnız personele zimmeti öngörüyor; demirbaş kartı ve araç boyutu yok.

**Yapılacak:** Migration (sıradaki boş V; 04 §4'e yeni Z-kimliği, Z28 ile birleştirilerek): asset (id, company_id [sahibi tüzel kişi], code, name, category, serial_no, tracking SERIAL|BULK, quantity_total, unit, value, currency, purchase_date, expires_on [yangın tüpü, takograf kartı gibi süreli kalemler], status IN_STOCK|ASSIGNED|LOST|SCRAPPED, note, denetim kolonları, soft delete) + asset_category (tohum: yangın tüpü, stepne, branda, spanzet, takoz, takograf kartı, yakıt kartı, HGS etiketi, telefon, tablet, diğer). Servis AssetService; uçlar /api/v1/fleet/assets (CRUD, arama); izin ASSET_VIEW/ASSET_MANAGE ya da FLEET_VIEW/EDIT. Ekran: Filo > Zimmet, demirbaş listesi + form. expires_on için FleetInsightService.reminders'a yeni ReminderType. Yeniden kullanım: AuditableEntity, FormDialog/DataTable, FilesSection.

**Bağımlılık:** Tek zimmet modeli kararı (araç + sürücü + 12.9 personeli); seri/adet kapsamı kararı.

**Kanıt:**
- backend/src/main/resources/db/migration/tenant (V1–V41: zimmet/asset tablosu yok)
- backend/src/main/resources/db/migration/tenant/V8__create_warehouse.sql (stock_item, stock_balance, stock_movement: account_id NOT NULL; müşteri stoku)
- docs/zto-finans/analiz/04_UYARLAMA_KARAR_MATRISI.md (Z28 personnel_asset: yalnız planda, 12.9)

### 3.2 — Araca zimmet verilir (yangın tüpü, stepne, branda, spanzet, HGS etiketi, takograf vb. hangi araca ne zaman verildi).

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Yok. Önceki denetçinin önerdiği holder_type VEHICLE|DRIVER + holder_id (tek sahipli) modeli ürün sahibi kuralını karşılamaz: araç zimmeti aynı anda teslim alan sürücü adına da kayıtlı olmalı; tek sahipli satır bunu taşıyamaz.

**Yapılacak:** asset_assignment (id, asset_id, quantity, vehicle_id NULL [FK vehicle], driver_id NOT NULL [FK driver; teslim alan/sorumlu], assigned_on, expected_return_on, closed_on, close_reason RETURNED|HANDOVER|LOST|SCRAPPED, condition_out, condition_in, handover_id, previous_assignment_id, driver_ack_at, note, denetim kolonları). Kısmi benzersiz indeks: seri takipli kalemde (asset_id) WHERE closed_on IS NULL; indeksler (vehicle_id) ve (driver_id) WHERE closed_on IS NULL. Kural: vehicle_id doluysa driver_id zorunludur ve varsayılanı aracın kalıcı sürücüsüdür (1.13); araçta sürücü tanımlı değilse kayıt reddedilir ya da karar verilen sorumlu seçilir. Uç: POST /api/v1/fleet/assets/{id}/assign {vehicleId, driverId, ...}; toplu veriliş (bir araca birden çok kalem tek tutanakla). Tek satır iki listeyi besler: araç listesi = vehicle_id, sürücü listesi = driver_id.

**Bağımlılık:** 3.1, 1.13

**Kanıt:**
- backend/src/main/java/org/ece/blackrose/fleet (domain/service/web: zimmet sınıfı yok)
- backend/src/main/java/org/ece/blackrose/fleet/web/FleetController.java (/{subject}/{id}/documents ve /blocks deseni; zimmet ucu yok)
- frontend/src/pages/fleet/VehiclesPage.tsx (FilesSection ownerType VEHICLE: yalnız dosya eki)

### 3.3 — Sürücüye zimmet verilir (telefon, tablet, yakıt kartı, takograf kartı vb. kime ne zaman verildi).

**Durum:** EKSİK · **Büyüklük:** S

**Eksik / çekince:** Yok.

**Yapılacak:** 3.2 ile aynı tablo; kişisel zimmette vehicle_id boş, driver_id dolu. Sürücü detayında 'Zimmet' bölümü iki grubu birlikte gösterir: kişisel kalemler ve kullandığı araç üzerinden adına kayıtlı kalemler (plaka kolonu). Uç: GET /api/v1/fleet/drivers/{id}/assets. Sürücü uygulaması: GET /api/v1/driver/assets (üzerindeki zimmetler) ve teslim aldım onayı (driver_ack_at; driver_client_op deseniyle). 12.9 personel modeli gelince sürücü = personel eşlemesi (MX6) ile ofis personeli de aynı tabloya bağlanır.

**Bağımlılık:** 3.1, 3.2; sürücü uygulaması ekranı madde 5 ve ön yüz tasarım planı kapsamında

**Kanıt:**
- frontend/src/pages/fleet/DriversPage.tsx (DriverDetailPage: kullanıcı bağlama, belgeler, takvim, dosyalar; zimmet bölümü yok)
- backend/src/main/java/org/ece/blackrose/driverapp/service/DriverAppService.java (trips, recordEvent, deliver, addExpense, myExpenses, recordPosition; zimmet yok)

### 3.4 — Zimmetin iade ve geçmişi izlenir (ne zaman iade edildi, hangi kondisyonda; kayıp/hurda).

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Yok. Projenin 'silme yerine kapatma/ters kayıt' ilkesi zimmette de uygulanmalı.

**Yapılacak:** AssetService.returnAsset (closed_on, close_reason RETURNED, condition_in, not), markLost, scrap; satır silinmez, kapanır. Uçlar: POST /fleet/assets/assignments/{id}/return, /lost, /scrap. Ekran: demirbaş kartında atama geçmişi; iade diyaloğu (tek ve toplu). Denetimler: sürücü LEFT durumuna alınırken ve araç servis dışına alınırken açık zimmet varsa engel ya da zorunlu iade/devir (FleetRegistryService.updateDriver/updateVehicle içinde).

**Bağımlılık:** 3.2, 3.3

**Kanıt:**
- Kodda karşılığı yok (bkz. 3.1 kanıtları)
- backend/src/main/java/org/ece/blackrose/fleet/service/FleetRegistryService.java (updateDriver/updateVehicle: durum değişiminde zimmet denetimi yok)

### 3.5 — Zimmet listesi ekranı vardır (tüm zimmetler; araç, sürücü, kategori, durum süzgeci) ve liste/zimmet tutanağı dışa aktarılır.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Yok.

**Yapılacak:** Frontend: pages/fleet/AssetsPage.tsx (liste + süzgeç + veriliş/iade/devir), FleetLayout'a sekme, App.tsx'e rota, locales/tr'ye metinler; düzen ayrı ön yüz tasarım planında seçilecek. Backend: GET /api/v1/fleet/assets/assignments?vehicleId&driverId&category&status&open; Excel/PDF dışa aktarım; asset_handover başlığı (id, company_id, number [document_series], kind ISSUE|RETURN|HANDOVER, vehicle_id, from_driver_id, to_driver_id, handover_date, signed_file_id) ve bundan üretilen zimmet teslim / devir tutanağı PDF'i (şirket kimliği, kalem listesi, kondisyon, imza alanları). Beklenen iade tarihi geçenler ve süresi dolan kalemler hatırlatma listesine eklenir.

**Bağımlılık:** 3.1–3.4, 3.7

**Kanıt:**
- frontend/src/pages/fleet/FleetLayout.tsx (zimmet sekmesi yok)
- frontend/src/App.tsx (/fleet altında zimmet rotası yok)
- backend/src/main/java/org/ece/blackrose/reporting/service/TableExporter.java (yeniden kullanılabilir)

### 3.6 — Kayıp/hasarlı zimmet sürücüye borç yazılır (cari) ve gerekirse maaştan kesilir.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Finans yarısı elle yapılabiliyor: sürücünün personel carisine Borç/Alacak belgesi ekranından ceza/kesinti belgesi yazılarak borçlandırma ve iptal mümkün. Eksikler: zimmet kaydı olmadığı için borç bir demirbaşa bağlı değil (hangi kalem, hangi atama izlenemez); zimmet ekranından tek adımda borçlandırma yok; maaştan kesinti yok (bordro, Faz 12.9, yazılmamış). Elle yolun sürücü carisinde uçtan uca denenmediğini not ediyorum; kod yolu personel carisine izin veriyor.

**Yapılacak:** Zimmet ekranından 'borçlandır' işlemi: AssetService.charge mevcut AccountDocumentService üzerinden sürücü carisine belge açar (yeni belge türü tohumu ZIMMET_BEDELI; şirket = demirbaşın şirketi), asset_assignment'a charge_document_id yazar; iptal mevcut belge iptaliyle. Böylece ayrı bir defter yazım yolu açılmaz (tek finans motoru kuralı). Uç: POST /fleet/assets/assignments/{id}/charge. Sürücü cari ekstresinde görünür. Bordro kesintisi 12.9 ile (MX6 kesinti sırası).

**Bağımlılık:** 3.4; maaş kesintisi için Faz 12.9; müşteri kararı (rücu isteniyor mu).

**Kanıt:**
- backend/src/main/resources/db/migration/tenant/V28__account_document.sql (belge türü RECEIVABLE / CEZA_KARSI_TARAF 'Ceza / Kesinti (karşı tarafa kesilen)', audience ALL)
- backend/src/main/java/org/ece/blackrose/finance/service/AccountDocumentService.java (insert: LedgerService.post, kaynak ACCOUNT_DOCUMENT; EMPLOYEE carisi employeeVisible yetkisiyle; iptal = reverseSource)
- backend/src/main/java/org/ece/blackrose/finance/web/AccountLedgerController.java (POST /accounts/{id}/documents, /account-documents/{id}/cancel)

### 3.7 — Araca zimmetlenen her kalem aynı anda onu teslim alan şoförün adına da kayıtlıdır; aracın sürücüsü değişince zimmet devir-teslimle yeni sürücüye geçer.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Ürün sahibinin ek kuralı; önceki denetimde alt iddia olarak yoktu ve önerilen tek sahipli model bunu karşılamıyordu. Araç–sürücü kalıcı eşlemesi de olmadığı için 'teslim alan şoför' bugün sistemde tanımsız.

**Yapılacak:** Model 3.2'deki çift kolonlu asset_assignment (vehicle_id + driver_id). Devir-teslim: AssetService.handover(vehicleId, fromDriverId, toDriverId, tarih, kalem bazında kondisyon) tek işlemde aracın açık satırlarını close_reason HANDOVER ile kapatır ve aynı vehicle_id + yeni driver_id ile yeni satırlar açar (previous_assignment_id zinciri), asset_handover başlığı ve devir tutanağı PDF'i üretir; eksik çıkan kalem LOST olur ve 3.6 borçlandırması önerilir. Tetikleyici: VehicleDriverService'te kalıcı sürücü değişimi (1.13) devir sihirbazını zorunlu açar. Geçici sürücü (tek seferlik başka şoför) için DispatchService.assign'da uyarı: 'araç zimmeti X adına kayıtlı' ve karara göre hızlı devir. Uçlar: POST /api/v1/fleet/vehicles/{id}/asset-handover, GET /fleet/asset-handovers/{id}/pdf. Ekran: devir sihirbazı (kalem listesi, kondisyon, eksik işaretleme), sürücü uygulamasında teslim aldım onayı. Dorse üzerindeki kalemler için sorumlu sürücü kuralı karara bağlı.

**Bağımlılık:** 3.1, 3.2, 1.13; geçici sürücü, çift şoför ve dorse kuralı kararları.

**Kanıt:**
- Kodda zimmet yok (bkz. 3.1); araç–sürücü kalıcı ilişkisi yok (bkz. 1.13)
- backend/src/main/java/org/ece/blackrose/shipment/service/DispatchService.java (assignOwnFleet: araç ve sürücü her seferde serbest seçilir; zimmet denetimi yok)

## Açık sorular

- Araca zimmet verilirken araçta tanımlı sürücü yoksa (yedek araç, park halinde) kalem kimin adına kaydedilecek: kayıt engellensin mi, filo sorumlusu gibi bir kişi adına mı yazılsın?
- Geçici sürücü değişiminde (tek sefer için başka şoför) devir-teslim zorunlu mu, yoksa yalnız aracın kalıcı sürücüsü değiştiğinde mi yapılacak?
- Çift şoförlü araçta zimmet tek sorumlu adına mı, iki sürücü adına birlikte mi kaydedilecek? Bir sürücü aynı anda birden çok aracın kalıcı sürücüsü olabilir mi?
- Dorse üzerindeki kalemler (branda, spanzet, takoz) kimin adına: dorseyi çeken çekicinin sürücüsü mü? Kalıcı çekici–dorse eşlemesi var mı, dorseler sık değişiyor mu?
- Araca zimmetli kalem kaybolduğunda da bedel sürücüye mi rücu edilecek? Kayıp/hasar borcu maaştan kesilecek mi? (Evetse Faz 12.9 bordroya bağımlı.)
- Zimmet teslim ve devir tutanağı nasıl olacak: yazdırılıp ıslak imzalanan PDF mi, sürücünün uygulama üzerinden onayı mı, ikisi birden mi?
- Zimmet kapsamı: yalnız seri numaralı demirbaş mı (telefon, tablet, takograf kartı), adetli ekipman da mı (10 spanzet, 2 takoz)? Değer ve amortisman takibi isteniyor mu? Süreli kalemlerde (yangın tüpü dolumu, takograf kartı geçerliliği) hatırlatma isteniyor mu?
- Ürün kararı: araç, sürücü ve ofis personeli için tek zimmet modeli mi kurulacak, yoksa Faz 12.9'daki personnel_asset (Z28) ayrı mı kalacak? Demirbaş hangi tüzel kişiye (şirkete) ait olarak kaydedilecek?
- Yakıt kartı ve HGS etiketi zimmeti içe aktarım eşleştirmesine bağlanacak mı (kart/etiket no -> araç)? Bugün eşleşme yalnız plaka üzerinden.
- "Ortalama km yakıt fiyatı" ifadesi tam olarak neyi kastediyor: km başına yakıt maliyeti (TL/km) mi, yoksa ayrı ayrı ortalama sefer km'si, L/100 km ve litre birim fiyatı (TL/L) mı?
- Sefer başına yakıt nasıl ölçülecek: her sefer sonunda depo doldurma, yakıt kartı/istasyon ekstresi, yoksa araç takip cihazının yakıt verisi mi? Bir depo birden çok sefere yayıldığında paylaştırma kuralı ne (km oranı mı)?
- Sürücüler yakıtı çoğunlukla nasıl alıyor: firma yakıt kartı/anlaşmalı istasyon mu, cepten ödeme + fiş mi? Sağlayıcı ekstresinde km bilgisi var mı? Cepten ödemede sürücü uygulamasında litre ve km zorunlu olsun mu?
- Sefer km'sinin kaynağı ne olacak: sürücünün girdiği başlangıç/bitiş km sayacı mı, araç takip km'si mi, güzergâh mesafe tablosu mu? Boş (yüksüz) dönüş km'si de izlenecek mi?
- Araç dökümünde gelir (navlun) de gösterilip araç kârı yürüyen bakiye olarak mı isteniyor, yoksa yalnız maliyet dökümü mü?
- Dorse için de ayrı döküm istenecek mi? Taşeron araçları dökümde ve plan sınırı sayımında yer alacak mı?
- Yolda araç ya da sürücü değişimi (arıza, aktarma) ne sıklıkta oluyor? Dökümde seferin iki araca/sürücüye bölünmesi gerekiyor mu?
- Mevcut veriler nasıl devralınacak: 75 aracın güncel km sayacı, bugünkü zimmetler ve geçmiş yakıt kayıtları Excel'den içe aktarılacak mı?
- Ceza (trafik, HGS kaçak geçiş) araç dökümünde ayrı tür olarak ve sürücüye rücu ile birlikte isteniyor mu?

## İkinci geçişte değişenler

- **3.6:** EKSIK → KISMI. Borçlandırmanın finans yarısı bugün elle yapılabiliyor: Faz 12.1 Borç/Alacak belgesi (AccountDocumentService + AccountLedgerController POST /accounts/{id}/documents + zto DocumentModal) sürücünün personel carisine 'Ceza / Kesinti (karşı tarafa kesilen)' türünde belge yazıp LedgerService üzerinden borçlandırıyor ve iptal edebiliyor (V28 tohumu, audience ALL; EMPLOYEE carisi employeeVisible yetkisiyle). Zimmet kaydına bağ ve maaş kesintisi yok. Elle yol sürücü carisinde çalıştırılarak denenmedi; kod okumasına dayanır.
- **1.13:** (yeni alt iddia; önceki denetimde 1.11 içinde isteğe bağlı not) → EKSIK. Ürün sahibinin ek bilgisi kalıcı araç–sürücü eşlemesini zimmetin ön koşulu yapıyor. Kodda vehicle ve driver arasında kalıcı ilişki yok (V6 ve sonraki göçlerde alan yok; Vehicle varlığında sürücü alanı yok).
- **3.7:** (yeni alt iddia) → EKSIK. Ürün sahibi kuralı: araç zimmeti aynı anda teslim alan şoför adına da kayıtlı olmalı. Kodda zimmet yok; önceki denetçinin önerdiği tek sahipli model (holder_type + holder_id) bu kuralı karşılamadığı için tasarım çift kolonlu atama ve devir-teslim olarak değiştirildi.

## Denetçi notları

ÖZET: Önceki denetimin bulguları kodda büyük ölçüde doğrulandı; hiçbir kanıt dosyası ya da metot uydurma çıkmadı. Madde 1 KISMI, Madde 3 fiilen EKSIK. Bir durum değişti (3.6 EKSIK -> KISMI), iki alt iddia eklendi (1.13 kalıcı araç–sürücü eşlemesi, 3.7 araç zimmetinin sürücü adına çift kaydı ve devir-teslim), zimmet tasarımı ürün sahibi kuralına göre yeniden yazıldı, iki büyüklük düzeltildi (1.4 M -> L, 3.2 S -> M).

ÇÜRÜTME DENEMELERİNİN SONUCU
- VAR denenler (1.1, 1.5): ikisi de uçtan uca çalışıyor (uç var, ekran çağırıyor, rota ve yetki tanımlı). 1.1 için tek engel yapılandırma: varsayılan planda 25 araç sınırı var ve sayım dorseleri de kapsar (PlanLimitService.count tüm vehicle satırlarını sayar); 75 çekici + dorse yaklaşık 150 kayıt eder. 1.5 için koşul: yalnız filo ekranı ve projenin kendi CSV biçimi hesaba girer; CSV'de km zorunlu, sürücü uygulamasından girilen yakıt hiç girmez.
- EKSIK denenler: başka ad ve modüllerde arandı (zimmet, demirbas, asset, equipment, inventory, custody, envanter; tüm controller'larda vehicleId parametresi; istemci tarafı dışa aktarım). Yalnız 3.6'da karşılık bulundu: Faz 12.1 Borç/Alacak belgesi sürücünün personel carisine ceza/kesinti belgesi yazabiliyor.
- KISMI denenlerde eksik listeleri abartılı değil; birkaç ek bulundu (aşağıda).

ÖNCEKİ DENETİMDE DÜZELTİLEN YA DA EKLENEN NOKTALAR
- 1.11: 'yeniden atamada önceki atama saklanmıyor' tespiti yalnız yola çıkmadan önce geçerli. DispatchService.lockEditable atamayı yalnız QUOTED/PLANNED durumunda değiştirir; tamamlanan sefer kaydı bozulmaz. Asıl risk ters yönde: yolda araç/sürücü değişimi kaydedilemiyor.
- 1.4: 'Gider bağla' diyaloğunda sefer gider türünü kullanıcı seçiyor ve araç giderinin türü listede görünmüyor; sefer yakıtı sorgusu trip_cost.kind'a güvenmemeli. Kapanmış sefere gider bağlanamıyor; ay sonu yakıt ekstresi kapanan seferlere düşmez. Dorse giderleri bağlanamıyor.
- 1.5: aynı km'de iki fiş girilirse araç detayındaki ortalama ikinci fişin litresini saymıyor; dönem raporu sayıyor.
- 1.6: araç formunda km alanı olmadığı için devralınan 75 aracın güncel km'si yalnız gider kaydıyla girilebilir; yanlış yüksek km geri alınamaz ve bakım km hatırlatmasını bozar.
- 1.3: sefer listesi satırında araç/sürücü hiç görünmüyor; kârlılık raporunun araç kırılımı dorseyi saymıyor; çıkış/varış serbest metin; GPS'te araç bazında güzergâh geçmişi yok.
- 1.12: frontend'de hazır istemci tarafı Excel üretici var (zto/export/excel.ts); yalnız Excel yeterliyse backend'e dokunmadan kullanılabilir.

ZİMMET TASARIMI (ürün sahibi kuralına göre)
- Önceki öneri tek sahipli satırdı (holder_type + holder_id). Kural 'araç zimmeti aynı anda teslim alan şoför adına da kayıtlı' olduğundan satır iki kolon taşımalı: vehicle_id (boş olabilir) + driver_id (zorunlu). Kişisel zimmet = yalnız driver_id; araç zimmeti = ikisi birden. Tek satır hem araç hem sürücü listesini besler; çift kayıt ve tutarsızlık oluşmaz.
- Bu kural, aracın sorumlu sürücüsünün sistemde bilinmesini gerektirir; bugün araç–sürücü ilişkisi yalnız sefer etabında. Bu yüzden kalıcı araç–sürücü eşlemesi (1.13; devreye alma planında DA-1 madde 1.4 olarak zaten var) zimmetin ön koşulu oldu.
- Sürücü değişiminde devir-teslim (3.7): açık satırlar kapanır, yeni sürücü adına yeniden açılır, tek tutanak üretilir. Geçici sürücü, çift şoför ve dorse kuralları açık soru.
- Borçlandırma için ayrı defter yolu açmak yerine mevcut AccountDocumentService kullanılmalı (tek finans motoru kuralı).
- Faz 12.9'daki Z28 personnel_asset ile ikinci bir tablo doğmaması için tek model önerilir; 04_UYARLAMA_KARAR_MATRISI §4'e yeni Z-kimlikleri eklenmeli. Son tenant göçü V41.
- Depo modülü zimmet için uygun değil (stok müşteri carisine bağlı). Bugünkü tek geçici yol imzalı formu araç/sürücü kartındaki Dosyalar bölümüne yüklemek.

MİMARİ GÖZLEMLER
- Araç masrafı üç modelde: vehicle_expense, expense (araç bağlamı), trip_cost. Geçiş ücreti yalnız sefere yazılıyor; araç maliyet raporu trip_cost'u hiç saymadığı için TL/km düşük çıkar.
- Yakıtın üç giriş yolundan yalnız ikisi tüketim hesabına giriyor.
- Araç ve sürücü tablolarında company_id yok (yalnız isteğe bağlı branch_id); demirbaşın ve zimmet borcunun şirketi ayrıca tutulmalı.

YENİDEN KULLANILABİLECEKLER
- shipment_leg araç/dorse/sürücü indeksleri; ShipmentLegRepository.billableAt.
- trip_cost.vehicle_expense_id + benzersiz indeks; LinkableExpenseService; ExpenseImportService.autoMatch.
- FleetInsightService.per100/costRow; ReportService 'legs' CTE'si.
- TableExporter, ExportButtons, PeriodFilter; zto/export/excel.ts; ShipmentPdf.
- FleetController'ın /{subject}/{id}/... deseni; FilesSection; document_series (tutanak numarası).
- AccountDocumentService + driver.account_id (zimmet borçlandırma).
- Sürücü uygulamasının driver_client_op deseni (km girişi, zimmet onayı).
- GpsService.distanceMeters + vehicle_position (GPS km'si).

RİSKLER
- Sefer başına yakıt ve km, müşterinin saha uygulamasına bağlı; kural netleşmeden yazılırsa yeniden yapılır.
- Zimmet, kalıcı araç–sürücü eşlemesine ve sürücü değişim kurallarına bağlı; bu kararlar alınmadan şema dondurulmamalı.
- Ekran düzenleri ayrı ön yüz tasarım planında seçilecek (ürün sahibi kararı); buradaki ekran önerileri içerik düzeyindedir. Finans MUI ekranları olduğu gibi kalır.
- CI eşikleri (satır %93, dal %76) her yeni servisin IT ile gelmesini gerektirir; döküm sorgusu native UNION olduğundan üretimdeki PostgreSQL 15'te de denenmeli.

TOPLAM BÜYÜKLÜK (yaklaşık): Madde 1 (döküm, sefer listeleri, km/yakıt, kalıcı eşleme, dışa aktarım) 3–4 hafta; Madde 3 (demirbaş, atama, iade, devir-teslim, liste, tutanak, borçlandırma) 2,5–3 hafta. 1.3 ve 1.11 Madde 2 ile aynı sorguları paylaşır.

Bu inceleme salt okunurdur; hiçbir dosya değiştirilmedi, derleme ya da test çalıştırılmadı. Bulgular kod okumasına dayanır.
