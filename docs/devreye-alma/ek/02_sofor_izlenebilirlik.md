# Ek 2 — Madde 2: Şoför izlenebilirliği

> Ham doğrulama kaydı (2026-11-19). İki geçişli incelemeden çıkmıştır: ilk denetçi kodu okuyup bulgu yazdı, ikinci denetçi her bulguyu çürütmeye çalıştı. Metinlerdeki "önceki denetçi" ifadesi ilk geçişi kasteder. Ekranlar tarayıcıda denenmedi, test çalıştırılmadı. Özet ve plan için: [03_MUSTERI_TALEPLERI.md](../03_MUSTERI_TALEPLERI.md), [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md).

Büyüklük: S = 1 güne kadar, M = birkaç gün, L = 1–2 hafta, XL = daha büyük. Yollar depo köküne göredir.

## Özet tablo

| No | Durum | Büyüklük | Alt iddia |
|---|---|---|---|
| 2.1 | KISMİ | M | Sürücü detay ekranı vardır ve sürücünün hareketleri (sefer, masraf, avans, harcırah) cari hesap gibi tek kronolojik listede izlenir. |
| 2.2 | VAR | — | Sürücünün bir dönemde kaç sefere gittiği görülür. |
| 2.3 | EKSİK | S | Sürücünün gittiği seferlerin listesi (nereye, hangi araç ve dorseyle, ne zaman) ofis tarafında görülür. |
| 2.4 | EKSİK | M | Sürücü başına toplam ve ortalama km görülür. |
| 2.5 | EKSİK | M | Sürücüye atfedilen yakıt tüketimi (sürdüğü seferlerdeki yakıt, L/100 km) görülür. |
| 2.6 | KISMİ | S | Sürücünün sefer sonrası masrafları ve sefer başına ortalaması görülür. |
| 2.7 | KISMİ | L | Sürücü avansı, harcırah, sürücünün personel carisi ve ekstresi vardır; avans masrafla mahsup edilir. |
| 2.8 | EKSİK | XL | Sürücünün sabit maaşı ve bordro verisi sistemde tutulur (ücret modeli: sabit maaş + sefer primi + harcırah). |
| 2.9 | EKSİK | M | Maaş performansı görülür: sürücüye ödenen toplam ücret (maaş + sefer primi + harcırah) ile ürettiği sefer, km ve ciro karşılaştırılır. |
| 2.10 | VAR | — | Sürücü performans göstergesi olarak zamanında teslim oranı vardır. |
| 2.11 | EKSİK | L | Sürücü performansında trafik cezası, hasar/kaza ve yakıt verimi göstergeleri vardır. |
| 2.12 | EKSİK | M | Sürücü ve araç için performans puanı vardır; yeni sefer planlanırken atama adayları bu puana göre (uzun yola uygunluk, sorunsuz şoför) sıralanır. |
| 2.13 | EKSİK | S | Araç ile onu kullanan sürücü arasında kalıcı eşleme (aracın varsayılan sürücüsü) vardır; sefersiz dönemdeki yakıt ve giderler bu sürücüye atfedilebilir. |
| 2.14 | EKSİK | M | Sefer primi kurala göre hesaplanır ve sürücünün hakedişine (carisine) yazılır. |

## Ayrıntı

### 2.1 — Sürücü detay ekranı vardır ve sürücünün hareketleri (sefer, masraf, avans, harcırah) cari hesap gibi tek kronolojik listede izlenir.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Önceki denetçinin bulgusu kodda doğrulandı. Sürücü kartında sefer, masraf, avans, harcırah, bakiye ya da özet gösterge yok. Sürücü için birleşik döküm üreten uç yok. Parasal hareketler yalnız finans modülündeki cari ekstresinde; karttan oraya bağlantı yok ve ekstre FINANCE_VIEW + FINANCE_EMPLOYEE_VIEW ister. Ekstrede sefer satırı yoktur (yalnız açıklamada sefer numarası geçer); masraf sefer kapanana kadar cariye düşmez. Ek tespit: sefer giderlerinde trip_cost.leg_id sürücü/yakıt/geçiş giderlerinde hep boş kalıyor (ekran legId göndermiyor, DriverExpenseReviewService.approve null geçiyor); dökümde sürücü eşlemesi trip_cost.account_id = driver.account_id ya da driver_expense.driver_id üzerinden yapılmalı, leg_id üzerinden yapılamaz.

**Yapılacak:** Backend: DriverTimelineService + GET /api/v1/fleet/drivers/{id}/timeline?from&to&page&size. Native UNION ALL: shipment_leg+shipment (sefer no, güzergâh, plaka, dorse, planlanan ve gerçekleşen tarih, durum), driver_expense (beyan, durum), trip_cost (account_id = driver.account_id; OPEN dahil), account_transaction (account_id = driver.account_id; avans ve ödemeler), expense (driver_id). Parasal satırlar FINANCE_EMPLOYEE_VIEW yoksa maskelenir; iş yeri kapsamı BranchScopeService. Özet uç GET /fleet/drivers/{id}/summary (sefer, km, masraf, açık avans). Frontend: DriverDetailPage'e 'Hareketler' sekmesi (DataTable, PeriodFilter, ExportButtons yeniden kullanılır) ve cari ekstresine bağlantı. Yeni tablo gerekmez.

**Bağımlılık:** Madde 1 (araç dökümü) ile aynı bileşen ve sorgu deseni; birlikte tasarlanmalı. Ön yüz tasarım kararı ayrı planlanacak (ürün sahibi).

**Kanıt:**
- FE/pages/fleet/DriversPage.tsx — DriverDetailPage (satır 232–284): yalnız başlık, DriverUserSection, AdvanceDialog, DocumentsSection, BlocksSection, FilesSection; tek veri çağrısı GET /fleet/drivers/{id}
- FE/App.tsx — satır 838 route fleet/drivers/:id (RequirePermission FLEET_VIEW)
- BE/fleet/web/FleetController.java — getDriver(): yalnız kart alanları; sürücü için timeline/summary/balance ucu yok

### 2.2 — Sürücünün bir dönemde kaç sefere gittiği görülür.

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Uçtan uca çalışıyor; @Profile ya da plan sınırı engeli yok. Çürütme denemesinde durum değişmedi, ama kullanım kusurları var: (1) 'Sefer' sütunu iptal dışındaki tüm durumları sayar (teklif ve planlanmış dahil); ekranın varsayılan dönemi bugünden 30 gün ileriyi kapsar (FleetReportPage satır 16–17), yani henüz gidilmemiş seferler de 'sefer' sayılır. Gerçekleşen sayı 'Teslim' sütunudur. (2) Dönemde seferi olmayan sürücü listede hiç görünmez (inner join). (3) Sayı sürücü kartında yok; rapor satırından sürücü kartına ya da sefer listesine geçiş yok (driverName düz metin). (4) Dönem ölçütü planlanan yükleme tarihidir, gerçek çıkış değil. (5) Taşeron etaplarının sürücüsü tutulmadığı için yalnız öz personel sayılır.

**Yapılacak:** Zorunlu iş yok. Önerilen küçük düzeltme (2.1/2.3 ile birlikte): varsayılan dönemi geçmiş 30 gün yapmak, rapor satırından sürücü kartına bağlantı, sürücü kartında aynı sayaç, seferi olmayan etkin sürücüleri sıfırla göstermek.

**Kanıt:**
- BE/reporting/service/ReportService.java — drivers() satır 238–274: shipment_leg.driver_id üzerinden count(distinct s.id), teslim ve zamanında sayımı; dönem ölçütü s.planned_pickup; s.status <> 'CANCELLED'
- BE/reporting/web/ReportController.java — satır 125 GET /api/v1/reports/drivers (REPORT_VIEW + FLEET_VIEW); satır 281 export DRIVERS (XLSX/PDF)
- FE/pages/reports/FleetReportPage.tsx — satır 21 /reports/drivers çağrısı; sütunlar sürücü, sefer, teslim, zamanında adet, zamanında %

### 2.3 — Sürücünün gittiği seferlerin listesi (nereye, hangi araç ve dorseyle, ne zaman) ofis tarafında görülür.

**Durum:** EKSİK · **Büyüklük:** S

**Eksik / çekince:** Başka ad ya da modülde karşılığı aranıp bulunamadı. Veri var (her etapta araç, dorse, sürücü kayıtlı ve indeksli) ama sürücüye göre geçmiş sefer listesi veren uç ve ekran yok. Bugün görülebilen: tek tek sefer detayındaki etap satırı ve planlama panosundaki devam eden etaplar (teslim edilen düşer, sürücüye göre süzülemez). Sefer listesi sürücü adıyla aranamaz. Not: etap ataması yalnız QUOTED/PLANNED durumunda değişebiliyor (DispatchService.lockEditable); yolda sürücü değişimi kaydedilemez, atama geçmişi tutulmaz.

**Yapılacak:** ShipmentRepository.search'e driverId ve vehicleId parametresi (exists shipment_leg alt sorgusu); ShipmentController.list'e aynı parametreler; ShipmentSummary'ye plaka ve sürücü adı. Frontend: sefer listesine sürücü/araç süzgeci; sürücü kartındaki 'Hareketler' sekmesinden sefer detayına bağlantı. 2.1 zaman çizelgesi yazılırsa bu liste onun sefer satırlarıdır.

**Bağımlılık:** 2.1 ile birlikte yapılabilir.

**Kanıt:**
- BE/shipment/repository/ShipmentRepositories.java — ShipmentRepository.search (satır 50–64): yalnız durum + numara/çıkış/varış; sürücü ya da araç süzgeci yok. visibleToDriver yalnız sürücü uygulaması için
- BE/shipment/web/ShipmentDtos.java — ShipmentSummary: plaka ve sürücü alanı yok
- BE/shipment/service/DispatchService.java — board() satır 416: legs.activeBetween → yalnız QUOTED/PLANNED/LOADED/IN_TRANSIT

### 2.4 — Sürücü başına toplam ve ortalama km görülür.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Hiçbir uç ya da ekran sürücü başına km vermiyor. Eldeki tek km, seferin planlanan mesafesi (elle ya da güzergâh tablosundan; boş kalabilir). Gerçekleşen km (sefer başı/sonu sayaç) tutulmuyor; çok etaplı seferde mesafe etaplara bölünmüyor; boş dönüş km'si yok. Araç sayacı (vehicle.odometer_km) yalnız araç gideri girişinde güncelleniyor ve sürücüyle ilişkili değil. Önceki denetçinin 'araç takip entegrasyonu yok' ifadesi eksik: genel konum alma ucu (POST /api/v1/integrations/gps/positions), sürücü uygulamasından konum bildirimi ve vehicle_position tablosu var; ancak sağlayıcıya özel bağlayıcı (Arvento vb. grep sonucu boş) ve konumdan km hesabı yok.

**Yapılacak:** Migration: shipment_leg'e distance_km, start_odometer_km, end_odometer_km (boş olabilir). DriverAppService.recordEvent ve deliver'da sayaç değeri (TripEventRequest.odometerKm); ofis için etap düzenleme alanı. Seçenek: araç takip sağlayıcısından gelen sayaç/konumla etap km'si (GpsService.distanceMeters ve vehicle_position yeniden kullanılır; Madde 10 kapsamındaki sağlayıcı bağlayıcısına bağlı). ReportService.drivers ve DriverRow'a totalKm, averageKmPerShipment (gerçek km varsa o, yoksa planlanan; kaynağı işaretli). FleetReportPage'e iki sütun. Yalnız planlanan km ile yetinilirse iş rapor sorgusuna iner (S).

**Bağımlılık:** Km kaynağı kararı (planlanan güzergâh / sürücü sayaç girişi / araç takip sağlayıcısı). Sağlayıcı bağlayıcısı Madde 10'da.

**Kanıt:**
- MIG/tenant/V7__create_shipment.sql — shipment.distance_km (sefer düzeyi, boş olabilir); shipment_leg'de km kolonu yok; sonraki migration'larda eklenmemiş (ALTER TABLE taraması: V39 yalnız transport_mode)
- BE/shipment/service/ShipmentService.java — satır 150–154: distance_km istekten ya da DistanceProvider güzergâh tablosundan
- FE/pages/operations/ShipmentsPage.tsx — satır 89 sefer açarken 'Mesafe (km)' alanı (isteğe bağlı)

### 2.5 — Sürücüye atfedilen yakıt tüketimi (sürdüğü seferlerdeki yakıt, L/100 km) görülür.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Sürücü bazında yakıt tüketimi veren uç ve ekran yok; yakıt yalnız araca yazılıyor. Önceki denetçinin 'sefer bağı elle kuruluyor' tespiti kısmen yanlış: yakıt kartı içe aktarımında yakıt, işlem anında aracı kullanan etabın seferine kendiliğinden bağlanıyor; elle bağlama yalnız ekrandan girilen araç yakıt giderinde gerekiyor (linkable-expenses). Yine de sürücüye atıf dolaylı ve eksik: (1) bağlanan trip_cost'ta leg_id boş, çok etaplı seferde hangi sürücü olduğu belirsiz; (2) eşleşme planlanan etap penceresine göre, gerçek sürüş zamanına göre değil; (3) sefer dışı zamanda alınan yakıt hiçbir sürücüye düşmez; kalıcı araç–sürücü eşlemesi olmadığı için varsayılan sürücü de yok (bkz. 2.13); (4) sürücünün uygulamadan girdiği FUEL masrafında litre yok; (5) mevcut tüketim hesabı depo dolu alım varsayar.

**Yapılacak:** Migration: vehicle_expense.driver_id (boş olabilir). VehicleExpenseService.create ve ExpenseImportService.postFuel, gider anında aracı kullanan etabın sürücüsünü (billableAt), yoksa aracın varsayılan sürücüsünü (2.13) yazar. driver_expense'e liters ve odometer_km (FUEL için zorunlu); onayda vehicle_expense üretimi ya da litre taşınması. FleetInsightService.driverFuel(from,to): sürücü başına litre, km, L/100 km, TL/km; GET /api/v1/fleet/reports/driver-fuel ya da /reports/drivers'a sütun. Frontend: FleetReportPage sütunları ve sürücü kartı özeti. fuelConsumption algoritması yeniden kullanılır.

**Bağımlılık:** 2.4 (km kaynağı), 2.13 (araç–sürücü eşlemesi). Yakıt kartı dosya biçimi gerçek sağlayıcı dosyasıyla denenmemiş.

**Kanıt:**
- MIG/tenant/V6__create_fleet.sql — vehicle_expense(vehicle_id, liters, odometer_km): sürücü kolonu yok; vehicle tablosunda sürücü kolonu yok
- BE/fleet/service/FleetInsightService.java — fuelConsumption(vehicleId) satır 373, vehicleCosts(from,to) satır 415: yalnız araç bazında
- BE/integration/service/ExpenseImportService.java — autoMatch() satır 147–164: yakıt kartı satırı plaka + zamanla ShipmentLegRepository.billableAt üzerinden sefere kendiliğinden eşlenir; postFuel() satır 238–265: vehicle_expense + sefere bağlı trip_cost (legId null, account null)

### 2.6 — Sürücünün sefer sonrası masrafları ve sefer başına ortalaması görülür.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Masrafın girilmesi, onayı ve sefer giderine dönüşmesi çalışıyor; sürücü bazında toplam ya da sefer başına ortalama hesaplayan uç ve ekran yok. Onay listesi sürücüye göre süzülemiyor. driver_expense'te TL karşılığı yok (TL onaydan sonra trip_cost'ta). Önceki denetçinin atladıkları: (1) 'Sefer sonrası' gelen fiş için açık kusur: sefer kapatıldıktan sonra bekleyen sürücü masrafı onaylanamaz (addCost 409 verir); yalnız reddedilebilir. Sürücü uygulaması ise teslimden sonra 7 gün masraf girmeye izin veriyor. (2) ZTO masraf ekranındaki sürücü bağlamlı masraf aynı anda sefere bağlanamıyor (bağlam tekil); bu yüzden sefer başına ortalamaya ve sefer kârlılığına girmez. (3) Ofisin elle girdiği sefer giderinde cari listesi tüm personel carilerini sunar; seçilen carinin o seferin sürücüsü olduğu denetlenmez.

**Yapılacak:** ReportService.drivers'a ek alanlar: expenseTl (trip_cost.account_id = driver.account_id, OPEN dahil; türe göre kırılım yakıt/geçiş/harcırah/diğer) + ayrı sütunda expense.driver_id toplamı, averageExpensePerShipmentTl, pendingExpenseCount. DriverRow, export tablosu ve FleetReportPage sütunları. GET /shipment/driver-expenses'e driverId ve tarih süzgeci; DriverExpenseReviewPage'e sürücü seçimi. ExpenseQueryRepository'ye contextType/driverId süzgeci. Kapanmış sefer masrafı için kural: kapanış öncesi bekleyen masraf uyarısı (TripFinanceService.close) ya da kapanmış sefere ek gider akışı. Yeni tablo gerekmez.

**Bağımlılık:** 'Sefer sonrası masraf' kapsamının tanımı (yakıt ve geçiş dahil mi).

**Kanıt:**
- BE/driverapp/service/DriverAppService.java — addExpense() satır 222 (FUEL, TOLL, PER_DIEM, OTHER; fiş fotoğrafı), myExpenses() son 30
- BE/driverapp/service/DriverExpenseReviewService.java — approve() satır 66: tripFinance.addCost(…legId=null, accountId=driver.accountId…)
- BE/shipment/service/TripFinanceService.java — addCost() satır 216–222: sefer CLOSED/CANCELLED ise 409 SHIPMENT_NOT_EDITABLE

### 2.7 — Sürücü avansı, harcırah, sürücünün personel carisi ve ekstresi vardır; avans masrafla mahsup edilir.

**Durum:** KISMİ · **Büyüklük:** L

**Eksik / çekince:** Avans verme ve cari kaydı çalışıyor; harcırah sefer gideri olarak elle (ofis) ya da sürücü beyanıyla girilebiliyor. Önceki denetçinin altı eksiği kodda doğrulandı: (1) harcırah otomatik hesaplanmıyor, tarife yok; (2) avans sefere bağlanmıyor, avans listesi yok; (3) açık mahsup yok: sefer kapanışında masrafın tamamı için taslak ödeme planı açılıyor, açık avans düşülmüyor; mahsup/avans netleştirme kodu hiçbir yerde yok (grep); (4) masraf sefer kapanana kadar cariye yazılmıyor; (5) sürücü kartında bakiye ve ekstre bağlantısı yok; (6) sürücüden avans talebi akışı yok. Ek tespitler: (7) avans ucu yalnız FLEET_EDIT ister; finans izni, onay ya da tutar sınırı olmadan kasa/bankadan para çıkışı yazar. (8) Avans yalnız finans tarafındaki tahsilat/ödeme ekranından ters çevrilebilir; filo ekranında iptal yok. (9) Avansın türü (sefer avansı / maaş avansı) ayırt edilmiyor; ücret modelinde maaştan kesilecek avans ile sefer avansı karışır.

**Yapılacak:** Migration: driver_advance (id, driver_id, shipment_id null, settlement_id, purpose TRIP/SALARY, amount, currency, status OPEN/SETTLED) ya da settlement'a shipment_id + amaç; per_diem_rate (kapsam yurt içi/yurt dışı/ülke, günlük tutar, para birimi, geçerlilik). Servis: DriverAdvanceService'e list(driverId), sefer bağlama ve iptal; TripFinanceService.close'ta sürücü carisinin açık sefer avansı kadar ödeme planını düşürme (kalan için plan; cari hareketi yine yalnız LedgerService); PerDiemService: gün sayısı (driver_event zamanları ya da etap planı) × tarife ile PER_DIEM trip_cost önerisi. Uçlar: GET /fleet/drivers/{id}/advances, GET /fleet/drivers/{id}/balance (FINANCE_EMPLOYEE_VIEW'e bağlı), POST /shipment/shipments/{id}/per-diem/suggest. Avans ucuna finans izni ya da onay eşiği. Ekran: sürücü kartında bakiye kutusu, avans listesi, ekstre bağlantısı; sefer detayında harcırah önerisi. AccountService.statement, SettlementService, PaymentPlanService yeniden kullanılır.

**Bağımlılık:** Mahsup ve harcırah kurallarının müşteriden netleşmesi. Avans talebi akışı Madde 5 (sürücü PWA) ile ortak. Maaş avansı 2.8'e bağlı.

**Kanıt:**
- BE/fleet/service/DriverAdvanceService.java — giveAdvance(): SettlementService.create(PAYMENT, accountId=driver.accountId) → cariye borç, banka/kasadan çıkış
- BE/fleet/web/FleetController.java — satır 163 POST /fleet/drivers/{id}/advances, yalnız FLEET_EDIT; Idempotency-Key
- FE/pages/fleet/DriversPage.tsx — AdvanceDialog satır 160–230 (iş yeri, hesap, tutar, tarih, açıklama)

### 2.8 — Sürücünün sabit maaşı ve bordro verisi sistemde tutulur (ücret modeli: sabit maaş + sefer primi + harcırah).

**Durum:** EKSİK · **Büyüklük:** XL

**Eksik / çekince:** Başka ad altında da karşılığı yok: maaş, bordro, ek ödeme için tablo, servis, uç ve ekran bulunmuyor. Sürücü kartında ücret bilgisi tutulmuyor. Bugün maaş ödemesi ancak sürücünün personel carisine elle ödeme ya da borç/alacak belgesi olarak işlenebilir; türü (maaş, prim, avans) ayırt edilemez, dolayısıyla 'ödenen ücret' raporlanamaz. Çoklu şirket açısından: sürücünün hangi tüzel kişinin personeli olduğu tutulmuyor (yalnız branch_id). Sefer primi kuralı ayrı alt iddia olarak 2.14'e alındı.

**Yapılacak:** Tam karşılık Faz 12.9: Z22–Z30 + ZA2 migration'ları, yasal kurallara göre bordro motoru, personel ekranları (ZTO görünümü), driver.personnel_id bağı. Madde 2 için yeterli daraltılmış seçenek (bordro dışarıda hesaplanıyorsa): sürücü/personel kartına aylık sabit ücret ve geçerlilik tarihi (driver_salary: driver_id, company_id, geçerlilik, brüt/net, para birimi) + aylık ödenen ücret kaydı (personnel_payment: driver_id, company_id, dönem, tür SALARY/BONUS/PER_DIEM/ADVANCE_DEDUCTION, tutar, settlement_id; cari hareketi LedgerService, kasa/banka FundLedgerService üzerinden) + giriş ekranı; bu yol L büyüklüğündedir.

**Bağımlılık:** Faz 12.9 (bağımlılıkları 12.1a ve 12.2 tamam). Bordronun sistem içinde mi dışında mı hesaplanacağı kararı; daraltılmış seçenekte L.

**Kanıt:**
- MIG/tenant/V6__create_fleet.sql — driver tablosu: code, full_name, phone, license_class, status, account_id, branch_id; ücret, işe giriş, TCKN yok (V13 yalnız user_id ekler)
- MIG/tenant — V1–V41 arasında salary/payroll/personnel/bordro tablosu yok (grep: yalnız V27'de 'PERSONNEL' cari grubu)
- BE/finance/domain/FinanceTypes.java — satır 349–350 FundAccountingType.NET_SALARY: '12.9'da veri üretir', bugün yalnız süzgeç seçeneği

### 2.9 — Maaş performansı görülür: sürücüye ödenen toplam ücret (maaş + sefer primi + harcırah) ile ürettiği sefer, km ve ciro karşılaştırılır.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Dört girdiden yalnız sefer sayısı hazır. Ödenen maaş ve prim verisi yok (2.8, 2.14); km yok (2.4); harcırah verisi var ama sürücü bazında toplanmıyor (2.6); sürücü başına ciro/kâr veriden hesaplanabilir ama rapor ekseni olarak yazılmamış. Kârlılık yalnız faturalanmış seferleri sayar; sürücü cirosu da bu gecikmeyle gelir. Çok etaplı seferde ciro etaplara eşit bölünür (km ağırlıklı değil).

**Yapılacak:** ReportService: legs CTE'ye l.driver_id eklenip ProfitGroup.DRIVER (VEHICLE grubunun deseni). Yeni uç GET /api/v1/reports/driver-pay-performance?from&to&branchId: sürücü başına sefer, km, ciro TL, kâr TL, ödenen ücret (maaş + prim + harcırah ayrı sütunlar), ücret/sefer, ücret/km, ücret/ciro %. ExportReport'a DRIVER_PAY. Frontend: FleetReportPage'de ikinci sekme ya da ayrı sayfa; sürücü kartı özeti. Ücret sütunları FINANCE_EMPLOYEE_VIEW ile korunur. Ara çözüm (ücret verisi gelmeden): yalnız sefer, ciro, kâr ve harcırah sütunlu sürücü üretkenlik raporu (S).

**Bağımlılık:** 2.8 (maaş verisi), 2.14 (prim), 2.4 (km), 2.6 (harcırah toplamı).

**Kanıt:**
- BE/reporting/web/ReportDtos.java — ProfitGroup: SHIPMENT, CUSTOMER, ROUTE, VEHICLE, OWNERSHIP; DRIVER yok; DriverRow'da ücret/ciro/km alanı yok
- BE/reporting/service/ReportService.java — BASE/legs CTE satır 53–76: legs CTE'de l.driver_id seçilmiyor; gelir ve gider etap sayısına bölünerek araca dağıtılıyor; yalnız INVOICED/CLOSED seferler
- FE/pages/reports/FleetReportPage.tsx — sürücü raporunda ücret, ciro, kâr sütunu yok

### 2.10 — Sürücü performans göstergesi olarak zamanında teslim oranı vardır.

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Uçtan uca çalışıyor; durum değişmedi. Sınırlar: ölçü sefer düzeyindedir (tek teslim tutanağı), çok etaplı seferde her etabın sürücüsüne aynı sonuç yazılır. Gecikme süresi tutulmuyor, yalnız zamanında/değil. Teslim anı sürücünün ya da ofisin girdiği değerdir; geriye tarih verilebilir, konumla doğrulanmaz. Gösterge yalnız rapor sayfasında; sürücü kartında ve atama aday listesinde yok.

**Yapılacak:** Zorunlu iş yok.

**Kanıt:**
- BE/reporting/service/ReportService.java — drivers() satır 247–248: proof_of_delivery.delivered_at <= shipment.planned_delivery sayımı; satır 271 yüzde
- FE/pages/reports/FleetReportPage.tsx — 'zamanında adet' ve 'zamanında %' sütunları; ExportButtons report=DRIVERS
- BE/driverapp/service/DriverAppService.java — deliver() satır 180–218: teslim anı sürücü cihazından gelir (notInFuture: yalnız ileri tarih kırpılır)

### 2.11 — Sürücü performansında trafik cezası, hasar/kaza ve yakıt verimi göstergeleri vardır.

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Trafik cezası kaydı (plaka, tarih, tutanak no, sürücü eşleşmesi, rücu) ve hasar/kaza kaydı için tablo, uç, ekran yok. Bugünkü dolaylı yol: ceza sürücü bağlamlı genel masraf olarak girilebilir; sürücüye rücu, personel carisine 'Ceza / Kesinti (karşı tarafa kesilen)' türünde borç belgesiyle elle yazılabilir (bu yolun personel carisinde sorunsuz çalıştığı ekranda denenmedi). İkisi de sürücü bazında raporlanmıyor ve ihlal verisi (tarih, yer, tür) taşımıyor. Yakıt verimi sürücü bazında hesaplanmıyor (2.5). Hız verisi (vehicle_position.speed_kmh) saklanıyor ama hız ihlali göstergesi üretilmiyor.

**Yapılacak:** Migration: traffic_fine (vehicle_id, driver_id, shipment_id null, violation_at, notice_no, amount, due_date, discount_until, status, charged_to_driver, expense_id) ve incident (driver_id, vehicle_id, shipment_id, occurred_at, type DAMAGE/ACCIDENT/CARGO_CLAIM, amount, fault, description, dosya). Servis: TrafficFineService (ihlal anında aracı süren etabın sürücüsünü billableAt ile bulur; ödemede ExpenseService, rücuda sürücü carisine borç LedgerService ile), IncidentService. Uçlar: /api/v1/fleet/fines, /api/v1/fleet/incidents. Ekran: filo menüsünde iki liste + sürücü ve araç kartında sekme. ReportService.drivers'a fineCount, fineTl, incidentCount, litersPer100Km sütunları.

**Bağımlılık:** 2.5 (yakıt verimi). Cezaların sürücüye rücu edilip edilmediği kararı; rücu maaştan kesilecekse 2.8.

**Kanıt:**
- MIG/tenant/V40__expense.sql — satır 16: expense_item 'FINE' yalnız sistem masraf kalemi
- MIG/tenant/V28__account_document.sql — satır 42, 48, 50, 62: 'CEZA_KARSI_TARAF', 'GEC_TESLIMAT_CEZASI', 'HASAR_BEDELI', 'CEZA_BIZE' yalnız cari belge türleri; sürücü, araç ya da seferle yapısal bağ yok
- BE/reporting/web/ReportDtos.java — DriverRow'da ceza/hasar/yakıt alanı yok; KpiReport yorumu: boş km, bekleme süresi, eksiksiz teslim için veri tutulmuyor

### 2.12 — Sürücü ve araç için performans puanı vardır; yeni sefer planlanırken atama adayları bu puana göre (uzun yola uygunluk, sorunsuz şoför) sıralanır.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Puan kavramı kodda hiç yok. Puan için BUGÜN VAR olan veriler — Sürücü: sefer ve teslim sayısı, zamanında teslim oranı (ReportService.drivers); zorunlu belgelerin geçerliliği ve kalan süresi (compliance_document: ehliyet, SRC, psikoteknik, ADR, sağlık); izin/kapatma günleri (resource_block); gittiği güzergâhlar, planlanan mesafe ve ülke bilgisi (shipment.distance_km, origin_country/destination_country) üzerinden uzun yol ve uluslararası deneyim; beyan ettiği masrafların onay/ret sayısı (driver_expense.status); saha olay zamanları (driver_event: yükleme, yola çıkış, mola, teslim). Araç: model yılı, kapasite, sayaç, bakım/onarım/lastik/yakıt giderleri ve araç bazında L/100 km ile TL/km (FleetInsightService), belge geçerliliği, bakım hatırlatması, araç bazında kârlılık (ProfitGroup.VEHICLE). YOK olan veriler: gerçekleşen km; sürücüye atfedilen yakıt verimi; trafik cezası; hasar/kaza; müşteri şikâyeti ya da teslim kalitesi (eksik/hasarlı teslim); gecikme süresi; hız ve sert fren ihlali (konum hızı saklanıyor ama işlenmiyor, sağlayıcı verisi yok); araç arıza/yolda kalma kaydı (onarım gideri var, arıza olayı yok); sürücünün işe giriş tarihi/kıdemi; sürücünün vize/pasaport gibi uluslararası belgeleri (belge türü listesinde yok); kalıcı araç–sürücü eşlemesi.

**Yapılacak:** 1. aşama (yalnız mevcut veriyle): PerformanceScoreService — sürücü puanı = zamanında teslim, teslim sayısı, uzun yol deneyimi (distance_km eşiği üstü ve uluslararası sefer sayısı), masraf ret oranı, belge durumu; araç puanı = L/100 km sapması, onarım gideri/km, yaş, belge durumu. Ağırlıklar kiracı ayarında (fleet_settings'e JSON ya da score_weight tablosu). Puan gece işiyle driver_score/vehicle_score tablosuna (dönem, bileşen kırılımı, puan) yazılır; saklı bakiye kuralı parasal olmadığı için engel değil. DispatchService.candidates: uygunluk sonrası ikinci sıralama puana göre; seferin mesafesi uzun yol eşiğini aşıyorsa uzun yol bileşeni öne alınır; AvailabilityResponse'a score ve bileşen açıklaması. Ekran: LegsSection aday listesinde puan ve rozet, sürücü/araç kartında puan kutusu, FleetReportPage'de puan sütunu. 2. aşama: ceza, hasar, km, yakıt verimi geldikçe (2.4, 2.5, 2.11) bileşen olarak eklenir.

**Bağımlılık:** Ölçüt ve ağırlıkların ürün sahibi/müşteriyle belirlenmesi. Tam ölçüt seti için 2.4, 2.5, 2.11. Aday listesinin kendiliğinden öne düşmesi Madde 10 ile ortak.

**Kanıt:**
- BE/shipment/service/DispatchService.java — candidates() satır 377–413: adaylar yalnız uygunluk durumuna göre sıralanır (Comparator.comparing(AvailabilityResponse::availability)); puan yok
- BE/fleet/web/FleetDtos.java — AvailabilityResponse(type, id, name, availability, issues): puan alanı yok
- FE/pages/operations/LegsSection.tsx — satır 76–81: sürücü seçimi candidates.data.drivers listesinden; ek gösterge yok

### 2.13 — Araç ile onu kullanan sürücü arasında kalıcı eşleme (aracın varsayılan sürücüsü) vardır; sefersiz dönemdeki yakıt ve giderler bu sürücüye atfedilebilir.

**Durum:** EKSİK · **Büyüklük:** S

**Eksik / çekince:** Önceki denetçi bunu yalnız mimari not olarak geçmişti; ürün sahibinin '1 aracı genelde bir personel kullanır' bilgisiyle ayrı iş kalemi oluyor. Eşleme olmadığı için: sefer penceresi dışındaki yakıt hiçbir sürücüye düşmez (2.5), atama formunda sürücü önerilemez, araca zimmetlenen malzemenin sürücüye yansıması için dayanak yok (Madde 3).

**Yapılacak:** Migration: vehicle_driver_assignment (vehicle_id, driver_id, valid_from, valid_to; aynı araçta çakışmayan dönem kısıtı) ya da en azından vehicle.default_driver_id. FleetRegistryService'e atama/devir metodu; uçlar PUT /fleet/vehicles/{id}/driver, GET /fleet/vehicles/{id}/driver-history. DispatchService.candidates: aracın güncel sürücüsü aday listesinde ilk sıraya. Ekran: araç kartında 'Sürücü' alanı ve geçmişi, sürücü kartında 'Kullandığı araç'.

**Bağımlılık:** Madde 3 (zimmet) ile ortak tasarım.

**Kanıt:**
- MIG/tenant/V6__create_fleet.sql — vehicle tablosunda sürücü kolonu yok; sonraki migration'larda ALTER TABLE vehicle yok
- BE/shipment/service/DispatchService.java — assignOwnFleet() satır 167: araç ve sürücü her etapta ayrı ayrı seçilir
- FE/pages/operations/LegsSection.tsx — atama formunda araç seçilince sürücü kendiliğinden gelmez

### 2.14 — Sefer primi kurala göre hesaplanır ve sürücünün hakedişine (carisine) yazılır.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Sefer primi için kural, hesap, tahakkuk ve ekran yok. Bugün prim ancak sefer gideri 'Diğer' türüyle sürücü carisine elle yazılabilir; prim olarak ayırt edilemez ve raporlanamaz. Önceki denetçi bunu 2.8'in içinde saymıştı; ücret modeli netleştiği için bordrodan bağımsız, daha küçük bir iş olarak ayrıldı.

**Yapılacak:** Migration: driver_bonus_rule (kapsam: güzergâh / yurt içi–yurt dışı / km bandı / sabit sefer başı; tutar ve para birimi; geçerlilik; koşul: zamanında teslim, hasarsız) ve CostKind'e BONUS. Servis: TripBonusService — sefer DELIVERED olduğunda etabın sürücüsü için kurala göre BONUS trip_cost önerir (onaylı); cariye yazım mevcut TripFinanceService.close akışıyla (LedgerService) olur. Uçlar: /api/v1/fleet/bonus-rules CRUD, POST /shipment/shipments/{id}/bonus/suggest. Ekran: filo ayarlarında prim kuralları, sefer detayında prim satırı, sürücü kartında dönem prim toplamı. ReportService.drivers'a bonusTl sütunu.

**Bağımlılık:** Prim kuralının müşteriden alınması. Çok etaplı/çift sürücülü seferde paylaşım kuralı. Primin maaşla birlikte ödenmesi isteniyorsa 2.8.

**Kanıt:**
- BE/shipment/domain/ShipmentTypes.java — CostKind (TripFinanceService.costLabel satır 350–358): FUEL, TOLL, PER_DIEM, SUBCONTRACTOR, BORDER_FEE, OTHER; prim türü yok
- BE/driverapp/service/DriverAppService.java — DRIVER_COST_KINDS satır 70–71: FUEL, TOLL, PER_DIEM, OTHER
- MIG/tenant — prim/bonus/hakediş kural tablosu yok (grep)

## Açık sorular

- Bordro bu sistemde mi hesaplanacak (Faz 12.9, yasal bordro motoru, XL) yoksa dışarıda hesaplanıp buraya yalnız aylık sabit ücret ve ödenen tutar mı girilecek? İkinci seçenek maaş performansını aylar öne çeker.
- Sefer primi nasıl belirleniyor: sefer başı sabit tutar mı, güzergâha/km bandına/yurt içi–yurt dışına göre mi değişiyor? Zamanında ve hasarsız teslim şartına bağlı mı? Prim maaşla birlikte mi, sefer sonunda mı ödeniyor?
- Harcırah nasıl belirleniyor: sabit günlük tutar mı (yurt içi/yurt dışı ya da ülke bazlı), sefer başı sabit mi? Sistem gün sayısından otomatik hesaplamalı mı?
- Avans türleri: sefer avansı ve maaş avansı ayrı mı tutulacak? Sefer kapanışında açık sefer avansı masraftan otomatik düşülsün mü; artan/eksilen tutar maaşa mı yansıyor?
- Sürücü avansını kim verebilmeli? Bugün filo düzenleme yetkisi olan herkes finans onayı olmadan kasa/bankadan avans çıkarabiliyor; onay ya da tutar sınırı isteniyor mu?
- Km kaynağı ne olacak: güzergâh tablosundaki planlanan mesafe, sürücünün sefer başı/sonu girdiği sayaç değeri, yoksa araç takip sağlayıcısının km'si mi? Boş dönüş km'si sürücüye yazılacak mı?
- Yakıt kartı araca mı sürücüye mi tanımlı? Sefer dışı zamanda alınan yakıt aracın varsayılan sürücüsüne mi yazılsın? Depo her alımda dolduruluyor mu?
- 'Sefer sonrası masraf' kapsamı: yalnız sürücünün beyan ettiği masraflar mı, yakıt ve köprü/otoyol geçişleri de dahil mi? Sefer kapandıktan sonra gelen fiş nasıl işlensin (ek gider mi, bir sonraki sefere mi)?
- Performans puanı hangi ölçütlerden ve hangi ağırlıklarla oluşacak? 'Uzun yola uygunluk' nasıl tanımlanıyor (km eşiği, uluslararası sefer, vize/pasaport, ADR)? 'Sorunsuz şoför' için ceza, hasar, gecikme, şikâyet verisi kim tarafından girilecek?
- Puan kime görünecek: yalnız planlamacı ve yönetim mi, sürücünün kendisi de (mobil uygulamada) görecek mi? Puan hangi dönem üzerinden hesaplanacak (son 3/6/12 ay)?
- Aday sıralamasında aracın sabit sürücüsü mü öncelikli olacak, yoksa puanı en yüksek uygun sürücü mü?
- Trafik cezaları sürücüye rücu ediliyor mu (maaştan kesinti)? Hasar ve kaza kaydı puana girecek mi?
- Sürücüler hangi şirketin (tüzel kişinin) personeli? Maaş ve prim hangi şirketten ödeniyor; bir sürücü birden fazla şirketin seferine çıkıyor mu?
- Sürücünün cari bakiyesini, avanslarını, maaş ve primini kim görebilmeli: filo ve operasyon kullanıcıları mı, yalnız finans mı?
- Çift sürücülü seferler var mı? Bugün bir etaba tek sürücü atanabiliyor; varsa sefer sayısı, km ve prim nasıl paylaştırılacak?
- Dönem ölçütü ne olmalı: planlanan yükleme tarihi mi (bugünkü davranış), teslim tarihi mi? 'Kaç sefere gitti' sayısına yalnız teslim edilen seferler mi girmeli?
- Kiralık/taşeron araçların sürücüleri de izlenecek ve puanlanacak mı, yoksa yalnız firmanın kendi personeli mi?

## Denetçi notları

ÖZET: Önceki denetçinin 11 alt iddiasının durumu, kod yeniden okunarak sınandı; hiçbirinin durumu değişmedi. İki VAR (2.2 sefer sayısı, 2.10 zamanında teslim) uçtan uca gerçekten çalışıyor: uç, ekran çağrısı, rota, yetki ve test var; @Profile ya da plan sınırı engeli yok. EKSIK denenlerin hiçbiri başka ad ya da modülde bulunmadı. Üç yeni alt iddia eklendi: 2.12 performans puanı, 2.13 araç–sürücü kalıcı eşlemesi, 2.14 sefer primi.

DURUM DEĞİŞMEDEN YAPILAN DÜZELTMELER
- 2.5: 'yakıt–sefer bağı elle kuruluyor' ifadesi kısmen yanlış. Yakıt kartı içe aktarımı yakıtı işlem anındaki sefere kendiliğinden bağlıyor (ExpenseImportService.autoMatch/postFuel). Elle bağlama yalnız ekrandan girilen araç giderinde.
- 2.4: 'araç takip entegrasyonu yok' ifadesi eksik. Genel konum alma ucu, sürücü uygulamasından konum bildirimi, vehicle_position tablosu ve bölge olayları var. Olmayan: sağlayıcıya özel bağlayıcı ve konumdan km hesabı.
- Yeniden kullanım listesindeki 'trip_cost.leg_id' yanıltıcı: öz filo giderlerinde leg_id hep boş (yalnız taşeron gideri dolduruyor). Sürücü eşlemesi account_id ya da driver_expense.driver_id ile yapılmalı.
- 2.7 büyüklüğü M'den L'ye çıkarıldı: iki migration, sefer kapanışındaki finans akışına mahsup, harcırah servisi, üç uç, iki ekran ve %93 satır kapsama eşiği birkaç güne sığmaz.
- 2.8 daraltıldı (sabit maaş + bordro); sefer primi 2.14'e ayrıldı. 2.9 ürün sahibinin tanımına göre yeniden yazıldı.

ÖNCEKİ DENETÇİNİN ATLADIĞI KUSURLAR
- Kapanmış sefere ait bekleyen sürücü masrafı onaylanamıyor (TripFinanceService.addCost 409 verir); sürücü uygulaması teslimden sonra 7 gün masraf girişine izin veriyor. Müşterinin 'sefer sonrası masraf' beklentisiyle doğrudan çelişir.
- Sürücü avansı ucu yalnız FLEET_EDIT ister; finans izni, onay ya da tutar sınırı olmadan kasa/bankadan çıkış yazar.
- ZTO masraf ekranındaki sürücü bağlamlı masraf aynı anda sefere bağlanamıyor (bağlam tekil), sefer başına ortalamaya girmez.
- Ofisin elle girdiği sefer giderinde seçilen personel carisinin o seferin sürücüsü olduğu denetlenmiyor.
- Sürücünün hangi şirketin (tüzel kişi) personeli olduğu tutulmuyor; çoklu şirket kuralı maaş ve prim tablolarında company_id gerektirir.

MİMARİ GÖZLEMLER
- Sürücü–sefer–araç ilişkisi shipment_leg'de eksiksiz ve indeksli; dökümün omurgası hazır. Etapta tek sürücü var; atama yalnız QUOTED/PLANNED durumunda değişir, geçmişi tutulmaz.
- Para tarafı tek motor kuralına uygun: avans SettlementService(PAYMENT) ile EMPLOYEE carisine borç, masraf/harcırah sefer kapanışında LedgerService ile alacak + taslak ödeme planı. Prim ve maaş kayıtları da aynı yoldan yazılmalı.
- Giderler sefer faturalanıp kapanmadan cariye düşmüyor; sürücü masraf raporu trip_cost'tan (OPEN dahil) hesaplanmalı.
- Personel carileri FINANCE_EMPLOYEE_VIEW ile korunuyor; sürücü kartına bakiye, ücret, prim taşınırsa aynı maskeleme gerekir.
- Atama aday listesi (DispatchService.candidates) puan sıralaması için hazır bağlantı noktası.

RİSKLER
- Sefer kapanışında sürücü masrafının tamamı için ödeme planı açılıyor, açık avans düşülmüyor; çift ödeme kullanıcı dikkatine bağlı.
- shipment.distance_km boş kalabiliyor; buna dayanan km ortalaması ve uzun yol puanı yanıltıcı olur.
- /reports/drivers 'Sefer' sütunu planlanmış ve teklif durumundaki seferleri de sayıyor; ekranın varsayılan dönemi 30 gün ileriyi kapsıyor.
- Zamanında teslim, girilen teslim anına dayanıyor; puana girerse geriye tarihleme teşviki doğar.
- Bordro motoru (12.9) XL; maaş performansı ona bağlanırsa Madde 2 en geç biten madde olur. Daraltılmış ücret kaydı + 2.14 ile bağımlılık L + M'ye iner.

YENİDEN KULLANILABİLECEKLER
- ReportService BASE/legs CTE (ProfitGroup.DRIVER küçük iş), TableExporter, FleetInsightService.fuelConsumption/costRow, ShipmentLegRepository.billableAt, GpsService.distanceMeters + vehicle_position, AccountService.statement, DriverAdvanceService, SettlementService, PaymentPlanService, DispatchService.candidates, frontend DataTable/PeriodFilter/ExportButtons/FilesSection.
- Planlı Z30 driver_personnel_link ve Z28 personnel_asset: Madde 3 ve Madde 5 ile ortak temel.

ÖNERİLEN SIRA: (1) 2.3 + 2.1 sürücü dökümü, 2.6 masraf sütunları ve kapanmış sefer kusuru, 2.13 araç–sürücü eşlemesi; (2) 2.12 puanın ilk aşaması (mevcut veriyle) ve aday sıralaması; (3) 2.4 km + 2.5 yakıt atfı; (4) 2.7 avans/harcırah/mahsup, 2.14 sefer primi; (5) 2.11 ceza ve hasar; (6) 2.8 ücret kaydı, ardından 2.9 maaş performansı.

SINIR: İnceleme yalnız kod okumasıyla yapıldı; ekranlar tarayıcıda çalıştırılmadı, test koşulmadı. 2.11'deki 'personel carisine ceza belgesi' dolaylı yolu ekranda denenmedi.
