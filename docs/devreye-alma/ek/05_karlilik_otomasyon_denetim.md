# Ek 5 — Madde 7: Kârlılık, tek giriş, hatırlatma, ters kayıt, denetim izi

> Ham doğrulama kaydı (2026-11-19). İki geçişli incelemeden çıkmıştır: ilk denetçi kodu okuyup bulgu yazdı, ikinci denetçi her bulguyu çürütmeye çalıştı. Metinlerdeki "önceki denetçi" ifadesi ilk geçişi kasteder. Ekranlar tarayıcıda denenmedi, test çalıştırılmadı. Özet ve plan için: [03_MUSTERI_TALEPLERI.md](../03_MUSTERI_TALEPLERI.md), [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md).

Büyüklük: S = 1 güne kadar, M = birkaç gün, L = 1–2 hafta, XL = daha büyük. Yollar depo köküne göredir.

## Özet tablo

| No | Durum | Büyüklük | Alt iddia |
|---|---|---|---|
| 7.1 | VAR | — | Her seferin kârı görünür (uç + ekran), yoldaki/faturalanmamış sefer dahil |
| 7.2 | VAR | — | Her müşterinin kârı görünür (uç + ekran) |
| 7.3 | VAR | S | Her güzergâhın kârı görünür (uç + ekran) |
| 7.4 | KISMİ | M | Her aracın kârı görünür (uç + ekran) |
| 7.5 | KISMİ | M | Kârlılık 'anında' görünür: müşteri/araç/güzergâh kırılımları faturası kesilmemiş seferleri de kapsar |
| 7.6 | KISMİ | L | Öz filoda kâr tüm maliyet kalemlerini içerir (yakıt, geçiş, harcırah, bakım payı, sürücü maaşı, amortisman) ve gelirle aynı KDV tabanındadır |
| 7.7 | VAR | — | Fatura kesilince müşteri carisine kendiliğinden işlenir |
| 7.8 | VAR | S | Yakıt gideri cariye kendiliğinden işlenir (elle kayıt ve yakıt kartı içe aktarımı) |
| 7.9 | KISMİ | M | Harcırah sürücü carisine kendiliğinden işlenir |
| 7.10 | VAR | S | Taşeron gideri taşeron carisine kendiliğinden işlenir |
| 7.11 | KISMİ | M | HGS/OGS geçiş ücreti içe aktarımı cariye kendiliğinden işlenir, çift sayılmaz |
| 7.12 | KISMİ | M | Bilgi bir kez girilir: aynı gider iki kez girilmek zorunda kalmaz ve iki kez sayılmaz |
| 7.13 | VAR | — | Süresi yaklaşan belge hatırlatılır (belge türleri, eşik, kanal) |
| 7.14 | KISMİ | M | Belgesi dolan araç (ve dorse) sefere atanamaz: muayene, trafik sigortası, kasko, K belgesi |
| 7.15 | VAR | — | Belgesi dolan sürücü sefere atanamaz: ehliyet, SRC, psikoteknik |
| 7.16 | VAR | — | Günlük özet e-postası vardır (içerik, alıcı, kapatılabilirlik) |
| 7.17 | KISMİ | M | Ödeme takvimi vardır |
| 7.18 | KISMİ | M | Nakit akış öngörüsü vardır |
| 7.19 | KISMİ | S | Kayıt silinmez (hiçbir kayıt fiziksel olarak ya da iz bırakmadan silinmez) |
| 7.20 | KISMİ | M | Finansal kayıtlar silinmez, ters kayıtla düzeltilir |
| 7.21 | KISMİ | L | Kimin neyi ne zaman değiştirdiği bellidir (denetim izi kapsamı, alan düzeyi eski/yeni değer, süzgeçli ekran) |
| 7.22 | KISMİ | L | Fatura bir kez girilir: sistemde kesilen navlun faturası yasal e-fatura/e-arşiv olarak da gider (ikinci sistemde yeniden girilmez) |
| 7.23 | EKSİK | M | Hatalı girilen sefer bilgisi (fiyat, müşteri, güzergâh, tarih) ve buna bağlı fatura tutarı sonradan düzeltilebilir |

## Ayrıntı

### 7.1 — Her seferin kârı görünür (uç + ekran), yoldaki/faturalanmamış sefer dahil

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Uçtan uca doğrulandı. Gelir fatura yoksa sefer net fiyatından tahminidir; gider o ana dek sefere girilmiş/bağlanmış giderdir, öz filo seferinde gider girilene kadar kâr = gelir görünür (kalem eksikleri 7.6'da). Liste sayfalamasızdır (dönemdeki tüm seferler tek yanıtta) ve Excel/PDF aktarımı yoktur. Sefer fiyatı oluşturulduktan sonra değiştirilemediği için (7.23) tahmini gelir ilk girilen fiyattır.

**Yapılacak:** Zorunlu iş yok. İsteğe bağlı: ProfitPage'e sayfalama + dışa aktarım ve 'gider henüz girilmedi' uyarısı.

**Kanıt:**
- BE/shipment/service/TripFinanceService.java — profit(), profitBetween() (CANCELLED dışı tüm durumlar), profitRows(), estimateRevenue() (fatura yoksa shipment.getNet() × kur, invoiced=false)
- BE/shipment/web/ShipmentController.java — GET /api/v1/shipment/shipments/{id}/profit, GET /api/v1/shipment/reports/profit (SHIPMENT_VIEW)
- FE/pages/operations/FinanceSections.tsx — CostsSection: /shipment/shipments/{id}/profit, '(tahmini)' etiketi

### 7.2 — Her müşterinin kârı görünür (uç + ekran)

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Yalnız INVOICED/CLOSED seferler sayılır (7.5). Gelir yalnız navlun faturasıdır; depo faturası vb. müşteri kârına girmez. Dönem planlanan yükleme tarihine göredir.

**Yapılacak:** Bkz. 7.5.

**Kanıt:**
- BE/reporting/service/ReportService.java — BASE + GROUPS[ProfitGroup.CUSTOMER], profitability()
- BE/reporting/web/ReportController.java — GET /api/v1/reports/profitability, GET /api/v1/reports/export (PROFITABILITY)
- FE/pages/reports/ProfitabilityReportPage.tsx — varsayılan kırılım CUSTOMER, /reports/profitability çağrısı, ExportButtons; rota /reports (App.tsx)

### 7.3 — Her güzergâhın kârı görünür (uç + ekran)

**Durum:** VAR · **Büyüklük:** S

**Eksik / çekince:** Kırılım çalışıyor ama güzergâh ana kaydı yok: sefer kartındaki serbest metin çıkış–varış çifti büyük/küçük harf ve yazım duyarlı gruplanır ('İzmir' / 'Izmir' / 'İzmir-Aliağa' ayrı satır). Yalnız faturalı seferler; dönüş (ters yön) ayrı güzergâhtır, boş dönüş hiçbir güzergâha yazılmaz. Birden çok sevk memuru yazdığında rapor parçalanır; disiplinli veri girişi şart.

**Yapılacak:** Sefer oluşturma formunda çıkış/varışı mevcut mesafe tablosundan (integration distances / TableDistanceProvider) ve önceki seferlerden öneren seçim alanı; raporda lower/trim normalizasyonu.

**Kanıt:**
- BE/reporting/service/ReportService.java — GROUPS[ProfitGroup.ROUTE]: group by b.origin, b.destination (birebir metin)
- FE/pages/reports/ProfitabilityReportPage.tsx — GROUPS içinde ROUTE
- FE/pages/operations/ShipmentsPage.tsx — origin/destination düz metin alanı (seçim listesi/öneri yok)

### 7.4 — Her aracın kârı görünür (uç + ekran)

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Önceki bulgu doğrulandı. Araç kırılımı 'aracın taşıdığı faturalı seferlerin katkısı'dır: (1) sefere bağlanmamış yakıt, bakım, lastik, sigorta/MTV, sürücü maaşı, kredi/amortisman girmez; (2) çok etaplı seferde gelir ve gider etap sayısına eşit bölünür, bu yüzden taşeron etabının bedeli öz aracın satırına da dağılır; (3) araç maliyet raporu ile kârlılık raporu iki ayrı ekrandır; (4) yalnız INVOICED/CLOSED seferler; (5) araç kartında kâr görünümü yok.

**Yapılacak:** ReportService'e araç dönem kâr-zarar sorgusu (faturalı + isteğe bağlı tahmini sefer geliri − sefere bağlı giderler − aynı dönemde sefere bağlanmamış vehicle_expense ve araç bağlamlı expense). Yeni uç GET /reports/vehicle-pnl ve ReportsLayout altında sekme; FleetInsightService.vehicleCosts ve BASE yeniden kullanılır. Etap bazlı gider ataması için trip_cost.leg_id kullanılmalı (zaten kolon var). Sabit gider dağıtımı 12.9/12.5 sonrası.

**Bağımlılık:** Maaş payı için Faz 12.9, kredi/leasing payı için Faz 12.5

**Kanıt:**
- BE/reporting/service/ReportService.java — legs CTE, GROUPS[ProfitGroup.VEHICLE]: sum(l.revenue / l.leg_count), sum(l.cost / l.leg_count)
- FE/pages/reports/ProfitabilityReportPage.tsx — VEHICLE/OWNERSHIP kırılımı ve legSplitNote
- BE/fleet/service/FleetInsightService.java — vehicleCosts() (gelirsiz araç maliyet raporu)

### 7.5 — Kârlılık 'anında' görünür: müşteri/araç/güzergâh kırılımları faturası kesilmemiş seferleri de kapsar

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Doğrulandı. Rapor önbelleksizdir (anlık hesap), ancak müşteri, araç, güzergâh ve öz filo/taşeron kırılımları yalnız faturalı seferleri görür; yoldaki ya da teslim edilip faturası bekleyen seferin tahmini kârı yalnız sefer listesinde (7.1). Fatura yalnız DELIVERED seferde kesilebildiği için kırılımlı kâr en erken teslim + fatura sonrası oluşur.

**Yapılacak:** ReportService.BASE'e includeEstimated seçeneği (CANCELLED dışı tüm seferler; fatura yoksa shipment net × kur; TripFinanceService.estimateRevenue mantığı SQL'e taşınır ve iki hesap tek kaynağa indirilir). ReportController.profitability/export parametresi; ProfitabilityReportPage'e anahtar ve 'tahmini' göstergesi.

**Kanıt:**
- BE/reporting/service/ReportService.java — BASE: where s.status in ('INVOICED','CLOSED'); sınıf yorumu 'Faturalanmamış sefer kârlılığa girmez'
- FE/locales/tr/reports.ts — profitNote: 'Yalnız faturası kesilmiş seferler sayılır'
- BE/shipment/service/TripFinanceService.java — profitBetween() tahmini geliri yalnız sefer bazında verir

### 7.6 — Öz filoda kâr tüm maliyet kalemlerini içerir (yakıt, geçiş, harcırah, bakım payı, sürücü maaşı, amortisman) ve gelirle aynı KDV tabanındadır

**Durum:** KISMİ · **Büyüklük:** L

**Eksik / çekince:** Doğrulandı. Kâra giren: sefere elle girilen yakıt/geçiş/harcırah/diğer, taşeron bedeli (net), sefere bağlanan araç gideri, sefer bağlamlı ZTO masrafı (net). Girmeyen: sürücü maaşı/SGK, amortisman/kredi-leasing, sigorta/MTV/muayene, sefere bağlanmamış bakım-lastik-yakıt, boş dönüş. Gelir KDV hariç iken yakıt (araç gideri) brüt, elle sefer gideri girildiği tutarla sayılır. Elle girilen yakıtın sefer kârına girmesi için ayrıca 'gider bağla' gerekir; yalnız yakıt kartı içe aktarımı otomatik bağlar ve o da planlanan etap saatlerine göre eşler (geciken seferde eşleşmez).

**Yapılacak:** (1) vehicle_expense ve trip_cost'a net/KDV ayrımı (yeni tenant migration; VehicleExpenseService, TripFinanceService.addAccountCost, ExpenseDialog ve AddCostDialog'a KDV alanı; raporlarda net). (2) Elle araç giderinde araç+tarihe göre sefer önerisi/otomatik bağlama (ExpenseImportService.autoMatch ve LinkableExpenseService yeniden kullanılır). (3) Araç başına gün/km sabit gider payı tablosu (vehicle_cost_rate) ve kârlılıkta çarpım. (4) Maaş ve kredi payı 12.9/12.5 sonrası.

**Bağımlılık:** Faz 12.9 (bordro), Faz 12.5 (kredi); km bazlı pay için sefer km verisi

**Kanıt:**
- BE/shipment/service/TripFinanceService.java — linkExpense(): TripCost tutarı = expense.getTlAmount() (tedarikçiye yazılan brüt); addAccountCost(): girilen tutar, KDV ayrımı yok
- BE/shipment/domain/TripCost.java — vatAmount yalnız taşeron akışında dolduruluyor; amount/tlAmount NET yorumu yalnız taşeron için
- BE/fleet/service/VehicleExpenseService.java — create(): tek tutar cariye yazılır

### 7.7 — Fatura kesilince müşteri carisine kendiliğinden işlenir

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Uçtan uca doğrulandı. Tetikleyici fatura kesmedir; yalnız DELIVERED sefer faturalanır (teslim kanıtı zorunlu), bir sefere bir fatura. Fatura tutarı sefer fiyatından gelir, faturada tutar düzeltilemez (IssueInvoiceRequest yalnız tarih + kur; bkz. 7.23). Kesilen belge yasal e-fatura değildir (bkz. 7.22).

**Yapılacak:** Bu alt iddia için iş yok.

**Kanıt:**
- BE/shipment/service/TripFinanceService.java — issueInvoice(): ledger.post(DEBIT, FREIGHT_INVOICE, invoice.getId()); cancelInvoice(): ledger.reverseSource
- BE/shipment/web/ShipmentController.java — POST /shipments/{id}/invoice, POST /invoices/{id}/cancel (SHIPMENT_INVOICE)
- FE/pages/operations/FinanceSections.tsx — InvoiceSection: POST /shipment/shipments/{id}/invoice, iptal ve kapat düğmeleri

### 7.8 — Yakıt gideri cariye kendiliğinden işlenir (elle kayıt ve yakıt kartı içe aktarımı)

**Durum:** VAR · **Büyüklük:** S

**Eksik / çekince:** Mekanizma uçtan uca doğrulandı: elle araç gideri kayıt anında, kart dosyası 'yaz' onayında cariye düşer; sefer kapanışını beklemez; aynı satır ikinci kez yazılmaz. Zayıf yanlar: (1) içe aktarım projenin kendi CSV düzenidir (plaka;tarih_saat;litre;tutar;km;istasyon;para_birimi;referans), km zorunlu; sağlayıcıya özel (Opet/Shell/PO vb.) Excel uyarlayıcısı yok, dosya elle dönüştürülmeli; (2) tedarikçi borcu için ödeme planı oluşmaz (7.17); (3) çoklu şirkette risk: autoMatch şirkete bakmaz, satır başka şirketin seferine eşleşirse postFuel içindeki linkExpense COMPANY_MISMATCH verir ve tüm dosya yazılamaz; AssignRowRequest.shipmentId @NotNull olduğu için eşleşme kaldırılamaz, yalnız başka sefere atanır ya da satır yoksayılır; (4) aynı yakıt tedarikçinin dönem faturası olarak da girilirse cari iki kez alacaklanır (7.12).

**Yapılacak:** Zorunlu iş yok. Önerilen: sağlayıcı dosya uyarlayıcıları (kolon eşleme şablonu, xlsx okuma) ve satırda 'sefer eşleşmesini kaldır' seçeneği + autoMatch'e şirket koşulu (S–M).

**Bağımlılık:** Müşterinin yakıt kartı sağlayıcısının dosya biçimi

**Kanıt:**
- BE/fleet/service/VehicleExpenseService.java — create(): tedarikçi seçiliyse ledger.post(CREDIT, VEHICLE_EXPENSE), değilse payDirectly(); reverse()
- BE/integration/service/ExpenseImportService.java — upload() (existsByKindAndExternalKey), autoMatch(), post() (tek işlem; bir satır reddedilirse tümü geri alınır), postFuel()
- FE/pages/fleet/ExpenseDialog.tsx — POST /fleet/vehicles/{id}/expenses (supplierAccountId | fundAccountId)

### 7.9 — Harcırah sürücü carisine kendiliğinden işlenir

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Doğrulandı. Harcırah bir kez girilir ama sürücü carisine ancak sefer teslim (POD) → fatura → kapanış zincirinden sonra yazılır; kapatılmayan seferin harcırahı cariye hiç düşmez. Avans anında yazıldığı için sürücü bakiyesi arada yanlış okunur. Kapanışta her harcırah satırı için ayrıca tam tutarlı taslak ödeme planı açılır; avansla mahsup edilmez (çift ödeme riski kullanıcı dikkatine kalır). Kapanış tarihi tüm giderlerin hareket tarihi olur (gider tarihi değil). Tutar elle girilir, kural/otomatik hesap yok. Yazılan harcırahın ters kaydı yok (7.20).

**Yapılacak:** Cariye bağlı sefer giderinde (PER_DIEM, TOLL, BORDER_FEE, OTHER) taşerondaki 'kaydet + cariye işle' desenini genelleştirmek: TripFinanceService.addAccountCost ve DriverExpenseReviewService.approve içinde anında ledger.post (kaynak TRIP_COST; close() POSTED satırı zaten atlıyor). Firma ayarı: 'sefer gideri cariye girişte / kapanışta yazılır'. Personel carisinde ödeme planı yerine avans mahsubu seçeneği. Otomatik harcırah hesabı ayrı maddede.

**Kanıt:**
- BE/shipment/service/TripFinanceService.java — addAccountCost() (yalnız OPEN trip_cost); close(): 'Yalnız faturalanmış sefer kapatılır', OPEN satırlar için ledger.post(CREDIT, TRIP_COST) + plans.create
- BE/driverapp/service/DriverExpenseReviewService.java — approve(): tripFinance.addCost(driver.getAccountId()); yorum 'sefer kapanışında yazılır'
- BE/shipment/service/ShipmentService.java — TRANSITIONS; DELIVERED için POD zorunlu

### 7.10 — Taşeron gideri taşeron carisine kendiliğinden işlenir

**Durum:** VAR · **Büyüklük:** S

**Eksik / çekince:** Uçtan uca var. Atamadaki bedel tek başına cariye yansımaz; iki yol var: (a) ZTO 'Sevk Nakliye Masrafları' ekranında KDV/tevkifat/belge no ile kaydedince hemen, (b) hiç dokunulmazsa sefer faturalanıp kapatılınca. (b) yolunda satırda KDV olmadığı için taşeron carisi yalnız atamada girilen tutar kadar (KDV'siz) alacaklanır; taşeron faturasıyla tutması için (a) adımı fiilen zorunludur. (a) yolunda ödeme planı oluşmaz, (b) yolunda oluşur. Kapanmış seferde de taşeron gideri ZTO ekranından düzeltilebilir/ters çevrilebilir (save yalnız CANCELLED seferi reddeder).

**Yapılacak:** Zorunlu iş yok. Önerilen: atama diyaloğuna KDV oranı/dahil-hariç seçimi ya da kapanışta KDV'siz taşeron satırı için uyarı; ZTO yazımında taslak ödeme planı (PaymentPlanService.create).

**Kanıt:**
- BE/shipment/service/DispatchService.java — assignCarrier(): carrierCost zorunlu, SUBCONTRACTOR trip_cost (OPEN, KDV=0) oluşur
- BE/shipment/service/SubcontractCostService.java — save() → post(): ledger.post(CREDIT, TRIP_COST), TRIP_COST_POSTED denetim olayı; reverse(); remove()
- BE/shipment/service/TripFinanceService.java — close(): OPEN taşeron satırını cost.payable() ile yazar

### 7.11 — HGS/OGS geçiş ücreti içe aktarımı cariye kendiliğinden işlenir, çift sayılmaz

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Doğrulandı. Geçiş satırı onaylanınca yalnız OPEN sefer gideri olur; HGS sağlayıcı carisine ancak sefer faturalanıp kapatılınca yazılır. Seferi olmayan geçiş (boş dönüş, servis) hiçbir yere yazılamaz. Eşleme planlanan etap saatlerine göredir; geciken seferin geçişi eşleşmez. Kapanmış sefere sonradan gelen geçiş eklenemez. Kapanışta her geçiş satırı için ayrı taslak ödeme planı oluşur. Aynı satırın ikinci dosyadan yazılması engellidir.

**Yapılacak:** FleetTypes.ExpenseKind'e TOLL eklemek ve geçişi yakıt gibi araç gideri olarak anında cariye yazmak (VehicleExpenseService.create; expenseItemId eşlemesine TOLL), seferi varsa yalnız kârlılık için bağlamak (postFuel deseni); sefersiz geçiş araç gideri kalır. Ödeme planı satır başına değil cari + dosya başına tek plan.

**Kanıt:**
- BE/integration/service/ExpenseImportService.java — autoMatch(): geçiş sefer ister; postToll(): tripFinance.addCost(TOLL, batch.getAccountId())
- BE/shipment/repository/ShipmentRepositories.java — billableAt(): CANCELLED/CLOSED dışı, plannedStart ≤ an ≤ plannedEnd
- BE/shipment/service/TripFinanceService.java — addCost(): 'Kapanmış sefere gider eklenemez'; close(): her OPEN satır için ayrı plans.create

### 7.12 — Bilgi bir kez girilir: aynı gider iki kez girilmek zorunda kalmaz ve iki kez sayılmaz

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Tek giriş ilkesi akışların içinde sağlanmış (fatura, araç gideri, taşeron gideri, sürücü masrafı ikinci finans girişi istemez; kaynak belge tekilliği tekrar yazımı önler). Açık kalan: aynı gerçek gider üç yoldan girilebilir (araç gideri, sefer gideri, ZTO masraf/alış faturası) ve sistem eşleştirmez/uyarmaz. Yakıt tedarikçisinin dönem faturası alış faturası olarak da girilirse cari iki kez alacaklanır; aynı gider hem sefer gideri hem sefer bağlamlı masraf girilirse kârlılıkta iki kez düşülür. Sürücünün mobilden girdiği yakıt ile ofisin girdiği araç gideri de çakışabilir.

**Yapılacak:** Alış faturası, masraf ve araç gideri kaydında aynı cari + belge no + tarih/tutar için mevcut vehicle_expense/trip_cost/expense/purchase_invoice kayıtlarını arayan uyarı (ortak sorgu; ExpenseService, PurchaseInvoiceService, VehicleExpenseService'te uyarı yanıtı; ekranlarda onay). Uzun vadede tedarikçi dönem faturasını önceden yazılmış araç giderleriyle eşleştirme ekranı.

**Kanıt:**
- BE/shipment/domain/TripCost.java — sınıf yorumu: araç giderine bağlı satır yalnız kârlılıkta sayılır
- BE/shipment/service/TripFinanceService.java — linkExpense(): EXPENSE_ALREADY_LINKED; close(): accountId boş satır cariye yazılmaz
- BE/reporting/service/ReportService.java — BASE: trip_cost toplamı + expense(shipment_id) toplamı birlikte gider

### 7.13 — Süresi yaklaşan belge hatırlatılır (belge türleri, eşik, kanal)

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Uçtan uca doğrulandı. 12 türün tümü hatırlatılır; eşik varsayılan 30 gün, firma ayarından değişir; kanallar filo ekranı listesi ve günlük e-posta (yalnız FLEET_EDIT yetkili kullanıcılara). Küçük boşluklar: hiç girilmemiş belge hatırlatılmaz (yalnız uygunluk ekranında MISSING görünür); eşik tüm türler için tek; tür listesi kodda sabit (takograf kalibrasyonu, ruhsat, yetki belgesi yok); hizmet dışı araç ve ayrılmış sürücünün belgeleri de listeye girer; SMS/push yok; sürücünün kendisine bildirim gitmez.

**Yapılacak:** Zorunlu iş yok. İsteğe bağlı: eksik zorunlu belgeyi hatırlatma listesine eklemek, pasif kaynakları süzmek, DocumentType'a tür eklemek (S).

**Bağımlılık:** Giden e-posta üretimde çalışmalı (e-posta kanalı için)

**Kanıt:**
- BE/fleet/domain/FleetTypes.java — DocumentType (12 tür)
- BE/fleet/service/FleetInsightService.java — reminders(): fleet_settings.reminder_days penceresi, overdue, bakım tarih/km
- BE/fleet/repository/FleetRepositories.java — latestExpiringBy(): tür başına en son belge, expires_on <= until

### 7.14 — Belgesi dolan araç (ve dorse) sefere atanamaz: muayene, trafik sigortası, kasko, K belgesi

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Doğrulandı. Engellenen: muayene ve trafik sigortası (belge etabın planlanan bitiş gününe kadar geçerli olmalı; hiç girilmemişse de engeller). Dorse aynı iki belgeyle denetlenir. ADR'li yükte araç ADR belgesi aranır. Atamada hiç bakılmayan (ne engel ne uyarı): kasko, K belgesi, U-ETT, egzoz. Engel firma ayarına bağlıdır (block_on_expired kapatılırsa uyarıya düşer; ayar değişikliği FLEET_EDIT yetkisiyle yapılır ve denetim günlüğüne yazılmaz). Atamadan sonra süre dolarsa ya da sefer gecikirse yola çıkışta yeniden denetim yok. Taşeron aracının belgeleri denetlenmez. Tek atama yolu DispatchService.assign'dır; denetimi atlayan başka uç bulunmadı.

**Yapılacak:** En küçük düzeltme (S): FleetTypes.requiredFor(VEHICLE)'a K_CERTIFICATE (ve istenirse KASKO) eklemek, DispatchService.documentName'e adları yazmak. Tam çözüm (M): zorunlu belge kümesini ayarlanabilir yapmak (yeni tablo fleet_required_document: subject_type, vehicle_kind, doc_type, mode BLOCK/WARN; FleetInsightService.evaluate bu tabloyu okur; FleetDashboardPage'e matris), ShipmentService.changeStatus LOADED geçişinde insights.check ile yeniden denetim, ayar değişikliğine denetim olayı.

**Kanıt:**
- BE/fleet/domain/FleetTypes.java — requiredFor(VEHICLE) = INSPECTION, TRAFFIC_INSURANCE; 'Diğerleri yalnız hatırlatılır'
- BE/fleet/service/FleetInsightService.java — evaluate(): MISSING/EXPIRED; blockOnExpired ise BLOCKED, değilse WARNING
- BE/shipment/service/DispatchService.java — assignOwnFleet(): collectCompliance() araç, sürücü, dorse; RESOURCE_BLOCKED; requireAdr(); assignCarrier() belge denetimi yapmaz

### 7.15 — Belgesi dolan sürücü sefere atanamaz: ehliyet, SRC, psikoteknik

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Varsayılan ayarda üç belge de engeller; izinli/ayrılmış ve takvimde kapalı sürücü de atanamaz. Sağlık raporu yalnız hatırlatılır. Engel aynı firma ayarına bağlıdır (kapatılırsa uyarıya düşer); yola çıkışta yeniden denetim yok. Küçük kusur: hata mesajında SRC için okunur ad eşlemesi yok (kod 'SRC' olarak görünür, anlaşılır).

**Yapılacak:** Zorunlu iş yok; 7.14'teki ayarlanabilir matris ve yola çıkış denetimi sürücüyü de kapsar.

**Kanıt:**
- BE/fleet/domain/FleetTypes.java — requiredFor(DRIVER) = LICENSE, SRC, PSYCHOTECHNIC
- BE/fleet/service/FleetInsightService.java — driverAvailability() (LEFT hariç, ON_LEAVE STATUS engeli), evaluate()
- BE/shipment/service/DispatchService.java — collectCompliance(SubjectType.DRIVER, …), requireAdr(DRIVER_ADR)

### 7.16 — Günlük özet e-postası vardır (içerik, alıcı, kapatılabilirlik)

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** Doğrulandı. İçerik dört bölüm: filo belge/bakım hatırlatmaları, onay bekleyen sürücü masrafları, onay bekleyen ödeme planları, 3 gün içinde vadesi gelen/gecikmiş onaylı ödemeler. Her etkin kullanıcıya yalnız yetkili olduğu bölümler kendi iş yeri kapsamıyla gider; kullanıcı Hesabım'dan konu bazında, firma filo ayarından filo bölümünü kapatabilir. Düz metin, günde bir kez; gönderim hatasında o gün yeniden denenmez. Bir 'yapılacaklar' özetidir: yoldaki/geciken seferler, günün cirosu/kârı, vadesi gelen müşteri alacağı, çek vadesi yoktur. Üretimde gönderim, giden posta yapılandırmasına bağlıdır (koddan doğrulanamaz).

**Yapılacak:** Zorunlu iş yok. İçerik genişletme istenirse yeni DigestSection uygulamaları (operasyon özeti, vadesi gelen alacak, çek vadesi) ve NotificationTopic değerleri; altyapı hazır (bölüm başına S).

**Bağımlılık:** Üretim sunucusunda giden e-posta (SMTP/BulkMail) çalışır olmalı

**Kanıt:**
- BE/notification/DailyDigestMailer.java — sendDue() (@Scheduled saatlik, firma saatiyle 07:00 sonrası), runs.claim(today), yetki + tercih süzgeci
- BE/tenant/AsyncConfig.java — @EnableScheduling (profil koşulu yok)
- BE/notification/NotificationTopic.java — FLEET_REMINDERS(FLEET_EDIT), DRIVER_EXPENSE_APPROVAL(SHIPMENT_DISPATCH), PAYMENT_APPROVAL(FINANCE_APPROVE), PAYMENT_DUE(FINANCE_PAYMENT_CREATE)

### 7.17 — Ödeme takvimi vardır

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** MUI finans ekranında ödeme planı listesi ve gün/ay ısı haritası var ve çalışıyor; günlük e-posta vadesi gelen onaylı planları hatırlatıyor. Takvim yalnız ödeme planı kayıtlarından oluşur. Plan otomatik oluşan kaynaklar: alış faturası, açılış faturası, sefer kapanışında yazılan sefer giderleri. Plan oluşmayan: araç giderinden doğan tedarikçi borcu (yakıt, bakım, lastik; filo firmasının en büyük borç kalemi), ZTO ekranından yazılan taşeron borcu, ZTO masraf kayıtları, verilen çek/senet vadeleri. Bunlar elle plan girilmedikçe takvimde görünmez. ZTO finans tarafındaki plan/onay ekranları yazılmadı (12.4).

**Yapılacak:** VehicleExpenseService.create (tedarikçili), SubcontractCostService.post ve ExpenseService'te vadeli borç için taslak ödeme planı (PaymentPlanService.create; cari kartındaki vade günü varsayılan; yakıt için satır başına değil cari + dönem başına tek plan seçeneği). Verilen çek/senet vadelerini heatmap'e ikinci kaynak olarak eklemek. ZTO plan/onay panosu 12.4 kapsamında.

**Bağımlılık:** ZTO görünümü için Faz 12.4

**Kanıt:**
- BE/finance/service/PaymentPlanService.java — heatmap(): açık planlar gün/ay kovası + yoğunluk eşiği
- FE/pages/finance/PlansPage.tsx — /finance/payment-plans listesi (vade sıralı), /finance/payment-plans/heatmap
- FE/zto/finans/navItems.ts — allPlans ve paymentApproval: step 12.4, implemented: false

### 7.18 — Nakit akış öngörüsü vardır

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Önceki denetçi ikinci öngörü ekranını atlamış: iki ayrı öngörü var ve birbirini tamamlıyor ama birleşmiyor. (A) MUI Raporlar > Finans 'Nakit öngörüsü (12 hafta)': giriş = açık navlun/depo/açılış faturaları, çıkış = ödeme planları; çek/senet yok, kümülatif yok. (B) ZTO Finans 'Nakit Akış Projeksiyonu': giriş = vadeli cari alacak (Borç/Alacak belgesi dahil) + alınan çekler, çıkış = yalnız verilen çekler, senet bilgi, net + kümülatif sütunu var; borç vadeleri (payableDue) yalnız API'de döner, ekranda ve net'te yok; ödeme planları dışarıda (planExcluded=true). İkisinde de olmayan: maaş/SGK (bordro yok), kredi/leasing taksiti (modül yok), vergi, vadesi/planı olmayan tedarikçi borçları (yakıt-bakım araç giderleri, taşeron ve harcırah TRIP_COST hareketleri), teslim edilmiş ama faturası kesilmemiş seferlerin geliri, açılış nakdi (B'de kümülatif sıfırdan başlar). Yani 'hangi hafta nakit açığı oluşur' tek tabloda okunmaz.

**Yapılacak:** İki öngörüyü tek hesapta birleştirmek: FinanceReportService.cashFlow'a ödeme planlarını ve payableDue'yu net'e katan seçenek (ya da ReportService.forecast'e pendingInstruments + kümülatif), açılış nakdi (FundLedger bakiyesi) ile yürüyen bakiye; CashFlowPage ve FinanceReportPage'de 'ödenecekler' sütunu. 7.17 çözülürse araç gideri borçları plan üzerinden girer. Maaş ve kredi taksiti 12.9 / 12.5 sonrası aynı desenle.

**Bağımlılık:** Maaş için Faz 12.9, kredi taksitleri için Faz 12.5; plan kapsamı için 7.17

**Kanıt:**
- BE/reporting/service/ReportService.java — forecast(): giriş = ISSUED freight/warehouse + açık opening_invoice; çıkış = payment_plan; 12 hafta
- FE/pages/reports/FinanceReportPage.tsx — /reports/forecast (rota /reports/finance)
- BE/finance/service/FinanceReportService.java — cashFlow(): vadeli açık alacak (FIFO) + alınan çek − verilen çek, senet bilgi, net ve kümülatif; 1–26 hafta

### 7.19 — Kayıt silinmez (hiçbir kayıt fiziksel olarak ya da iz bırakmadan silinmez)

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** deleteById/delete from taraması doğruladı: iş kayıtlarında fiziksel silinen tek tablo güzergâh mesafe satırıdır; diğer tüm DELETE uçları yumuşak silmedir (satır veritabanında kalır, updated_by/updated_at son işlemi gösterir). Araç, sürücü, sefer, fatura için silme ucu yok; sefer iptal durumuna alınır. Kullanıcı gözüyle ekrandan kaybolanlar finansa yazılmamış taslak/yardımcı kayıtlardır (etap, cariye yazılmamış sefer/taşeron gideri, araç/sürücü belgesi, takvim kapatması, kişi, tarife/teklif satırı, hareketsiz cari ve banka/kasa, çek yaprağı vb.). Gerçek boşluk bunların çoğunda denetim olayı yazılmaması ve silinenleri gösteren ekran olmamasıdır; özellikle süresi dolmuş belgenin silinip yenisinin girilmesi ve onaylı sürücü masrafına bağlı OPEN giderin silinmesi iz bırakmaz.

**Yapılacak:** Yumuşak silmelerde denetim olayı (etap, sefer gideri, filo belgesi, tarife/teklif satırı: AuditEvent'e *_DELETED değerleri ve ilgili servislerde audit.record). Mesafe satırını yumuşak silmeye çevirmek. İsteğe bağlı 'silinen kayıtlar' yönetici görünümü. 7.21'deki genel değişiklik günlüğü yapılırsa bu iş onun içinde çözülür.

**Kanıt:**
- BE/integration/web/IntegrationController.java — deleteDistance(): routes.deleteById(id) (iş kaydında tek fiziksel silme)
- BE/shipment/service/TripFinanceService.java — removeCost(): 'Finansa yazılmış gider silinemez', cost.markDeleted()
- BE/shipment/service/DispatchService.java — removeLeg(): leg.markDeleted() (yalnız QUOTED/PLANNED)

### 7.20 — Finansal kayıtlar silinmez, ters kayıtla düzeltilir

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Doğrulandı. Kural finans çekirdeğinde tam: cari ve banka/kasa hareketi, ödeme/tahsilat, çek, transfer, masraf, alış faturası, araç gideri, navlun faturası (sefer INVOICED iken) ve taşeron gideri (kapanmış seferde dahi) silinmez; ters kayıt/iptal ucu var. Gerçek boşluk kapanmış seferde: (1) navlun faturası iptal edilemez, (2) kapanışta cariye yazılan harcırah/geçiş/sınır/diğer giderlerin ters kayıt ucu yok (yalnız taşeron türü çevrilebilir), (3) cari ekstresinden ters kayıt da reddedilir (belgeye bağlı hareket), (4) sefer yeniden açılamaz. Bu durumda hata yalnız cariye elle karşı hareketle düzeltilir ve sefer kârlılığı yanlış kalır. Ayrıca fatura iptal edilip yeniden kesilse bile tutar değişmez (7.23). Geçmiş tarihli ters kayıt için dönem kilidi yok.

**Yapılacak:** SubcontractCostService.reverse/lockCost'u tüm cariye bağlı TripCost türlerine genelleştirmek (ya da TripFinanceService.reverseCost; kaynak TRIP_COST, requireNoOpenPlan mevcut) ve CostsSection'a 'ters kayıt' düğmesi. Kapanmış sefer için yetkili 'yeniden aç' (CLOSED → INVOICED, denetim olaylı) ya da iade/düzeltme faturası akışı. Dönem kilidi ayrı iş.

**Kanıt:**
- BE/finance/service/LedgerService.java — reverseSource(), reverse(): ALREADY_REVERSAL
- BE/fleet/service/VehicleExpenseService.java — reverse() (ters kayıt + gider raporlardan çıkar)
- BE/shipment/service/SubcontractCostService.java — reverse(); lockCost(): COST_NOT_REVERSIBLE 'Yalnız taşeron gideri bu ekrandan iptal edilir'

### 7.21 — Kimin neyi ne zaman değiştirdiği bellidir (denetim izi kapsamı, alan düzeyi eski/yeni değer, süzgeçli ekran)

**Durum:** KISMİ · **Büyüklük:** L

**Eksik / çekince:** Var olan: her kayıtta oluşturan ve son değiştiren + zaman; merkezi denetim günlüğü (kullanıcı, IP, zaman, olay, hedef) giriş/yetki, şirket/iş yeri, cari kartı, banka/kasa tanımı, transfer, çek güncelleme, masraf, taşeron gideri yazım/ters kayıt ve sefer durum geçişleri için; sefer zaman çizelgesi ve ödeme planı olay geçmişi; cari kartında 'Düzenleme Geçmişi'. Eksik: (1) hiçbir kayıtta alan düzeyinde eski/yeni değer yok; cari güncellemesinde yalnız alan adları; (2) araç, sürücü, belge, araç gideri, tarife, teklif, sefer oluşturma/etap/atama ayrıntısı, navlun faturası kesme/iptal (yalnız durum geçişi olarak), elle sefer gideri ekleme/silme, alış faturası ve ödeme/tahsilat OLUŞTURMA için denetim olayı yok (önceki bulgudaki 'ödeme/tahsilat kapsamda' ifadesi fazla geniş: yalnız ters kayıt ve düzeltme yazılıyor; oluşturan bilgisi kayıttaki created_by'dan okunur); filo ayarı (belge engeli aç/kapa) değişikliği de yazılmıyor; (3) denetim günlüğü ucunda ve ekranında süzgeç yok (kullanıcı, olay, kayıt, tarih), hedefler ham kimlikle gösterilir; (4) kayıt bazlı geçmiş yalnız cari kartında. Not: sefer kartının kendisi oluşturulduktan sonra düzenlenemediği için (7.23) seferde 'değişiklik' bugün yalnız durum, etap ve atamadan ibarettir; atamada hangi araç/sürücünün seçildiği ve önceki atama günlükte yazmaz.

**Yapılacak:** Genel değişiklik günlüğü: yeni tablo audit_change (entity_type, entity_id, field, old_value, new_value, actor, at, trace_id) + tenant migration; Hibernate olay dinleyicisi (ya da Envers) ile Vehicle, Driver, ComplianceDocument, FleetSettings, Shipment, ShipmentLeg, TripCost, FreightInvoice, Tariff, TariffLine, Quote, Account için otomatik doldurma (şifreli alanlar maskelenir). GET /identity/audit-logs'a eventType, actor, target, from, to süzgeçleri (Specification) ve AuditLogPage'e süzgeç çubuğu + okunur hedef adı. Araç, sürücü, sefer, tarife ekranlarına 'Geçmiş' sekmesi (AccountService.history deseni). Atama notuna plaka/sürücü adı (S).

**Kanıt:**
- BE/identity/domain/AuditEvent.java — olay listesi (araç, sürücü, tarife, teklif, fatura, araç gideri, ödeme/tahsilat oluşturma, alış faturası, filo ayarı için olay yok)
- BE/identity/service/AuditService.java — record(event, target, details): serbest metin, eski/yeni değer alanı yok
- BE/finance/service/AccountService.java — changedFields(): yalnız değişen alan adları; history()

### 7.22 — Fatura bir kez girilir: sistemde kesilen navlun faturası yasal e-fatura/e-arşiv olarak da gider (ikinci sistemde yeniden girilmez)

**Durum:** KISMİ · **Büyüklük:** L

**Eksik / çekince:** Önceki denetçinin atladığı alt iddia. Navlun faturası sistemde bir kez girilir ve cariye işlenir (7.7), ancak üretimde çalışan e-belge sağlayıcısı yoktur: EDocumentProvider'ın yalnız sahte (prod dışı) ve 'tanımsız' uygulamaları var. Yasal e-fatura/e-arşiv bugün başka bir portalda yeniden düzenlenmek zorundadır; 'bilgi bir kez girilir' sözü fatura için karşılanmaz. EDocumentService, UblWriter ve durum işi (EDocumentStatusJob) altyapı olarak hazır.

**Yapılacak:** Uyumsoft (ya da müşterinin entegratörü) için EDocumentProvider uygulaması, şirket bazlı e-belge ayarları (COMPANY_EDOCUMENT_SETTINGS mevcut), navlun faturasından UBL üretimi ve gönder/durum/iptal akışının InvoiceSection'a bağlanması; gelen e-faturadan alış faturası/masraf önerisi (çift girişi de azaltır).

**Bağımlılık:** Faz 12.10 Uyumsoft entegrasyonu; müşterinin entegratör hesabı ve test ortamı

**Kanıt:**
- BE/integration/service/MockEDocumentProvider.java — @Profile("!prod") + app.integration.edocument.provider=mock
- BE/integration/service/UnconfiguredEDocumentProvider.java — başka sağlayıcı yoksa gönderim 'tanımlı değil' hatası verir
- BE/integration/service/EDocumentProvider.java — arayüzün gerçek (üretim) uygulaması yok

### 7.23 — Hatalı girilen sefer bilgisi (fiyat, müşteri, güzergâh, tarih) ve buna bağlı fatura tutarı sonradan düzeltilebilir

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Önceki denetçinin atladığı alt iddia ('düzeltilir' sözünün operasyon tarafı). Sefer oluşturulduktan sonra fiyatı, müşterisi, çıkış/varışı ve tarihleri değiştiren uç ve ekran yoktur; etap tarihleri de değişmez. Fatura tutarı sefer fiyatından alınır ve fatura keserken düzeltilemez; fatura iptal edilip yeniden kesilse de aynı tutar çıkar. Tek yol seferi iptal edip yeniden açmaktır ve bu yalnız yola çıkmadan önce mümkündür. Bekleme ücreti, ek durak, fiyat pazarlığı gibi sonradan oluşan farklar ne gelire ne faturaya yansıtılabilir; sefer kârı (7.1) ve müşteri cari bakiyesi yanlış kalır ya da cariye elle Borç/Alacak belgesi girilir (kârlılığa girmez).

**Yapılacak:** PUT /shipment/shipments/{id}: duruma göre düzenlenebilir alanlar (QUOTED/PLANNED: tümü; LOADED–DELIVERED: fiyat/ek kalem, teslim tarihi; INVOICED sonrası kapalı), PricingService ile yeniden fiyatlama ya da elle net, eski/yeni değerin shipment_event + denetim olayına yazılması; etap tarih güncellemesi (çakışma ve belge denetimi yeniden çalışır). ShipmentDetailPage'e 'Düzenle' diyaloğu. Alternatif/ek: sefere ek gelir kalemi (bekleme, ek durak) ve fark faturası.

**Bağımlılık:** 7.21 (değişiklik izinin yazılacağı yer)

**Kanıt:**
- BE/shipment/web/ShipmentController.java — sefer için yalnız POST /shipments, POST /shipments/{id}/status, PUT /shipments/{id}/international; genel güncelleme ucu yok
- BE/shipment/domain/Shipment.java — değiştirici metotlar yalnız updateInternational, fillDistance, moveTo
- BE/shipment/domain/ShipmentLeg.java — yalnız assignOwnFleet, assignCarrier, changeTransportMode (tarih/yer güncellemesi yok)

## Açık sorular

- Sefer fiyatı sonradan nasıl düzeltilecek: sefer kartını düzenleme mi, ek gelir kalemi (bekleme, ek durak) mi, fark faturası mı? Hangi durumdan sonra fiyat kilitlenmeli?
- Yasal e-fatura/e-arşiv hangi entegratörle kesiliyor? Uyumsoft entegrasyonu (12.10) canlıya çıkış için ön koşul mu, yoksa ilk dönemde faturalar ayrı portalda mı kesilecek?
- 'Aracın kârı' müşteriye nasıl anlatıldı: aracın taşıdığı seferlerin katkısı mı, yoksa bakım, sigorta, sürücü maaşı ve kredi/amortisman dağıtılmış dönem kâr-zararı mı?
- Kırılımlı kârlılık raporlarına (müşteri/araç/güzergâh) faturası kesilmemiş seferler tahmini gelirle girsin mi?
- Kârlılıkta giderler KDV hariç mi sayılmalı? Firma yakıt ve bakım KDV'sini indiriyor mu?
- Harcırah ve HGS geçişleri cariye ne zaman düşmeli: girildiği/onaylandığı anda mı, sefer kapanışında mı? Firma seferleri düzenli kapatacak mı? Harcırah avansla mı mahsup ediliyor, ayrıca mı ödeniyor?
- Yakıt nasıl alınıyor: hangi kart sağlayıcısı, dosya biçimi ne, km bilgisi geliyor mu? Aylık toplu fatura ile araç gideri kaydının çift yazılması nasıl önlenecek?
- Taşeron bedeli atamada KDV dahil mi hariç mi konuşuluyor? Taşeron faturası her seferde ZTO 'Sevk Nakliye Masrafları' ekranından mı işlenecek?
- Sefersiz HGS geçişleri (boş dönüş, servise gidiş) hangi kayda yazılmalı?
- Atamayı hangi belgeler engellemeli? K belgesi, kasko, takograf kalibrasyonu, egzoz zorunlu sayılsın mı? Firma bu listeyi ve engel/uyarı ayarını kendisi değiştirebilmeli mi, kim değiştirebilmeli?
- Taşeron aracı ve sürücüsünün belgeleri de izlenecek mi?
- Müşteri birden çok tüzel kişiyle mi çalışacak? Araçlar ve yakıt kartı sözleşmesi hangi şirkette; bir şirketin aracı diğer şirketin seferini taşıyor mu?
- Günlük özet e-postasından beklenti nedir: yalnız hatırlatma ve onay bekleyenler mi, yoksa yoldaki/geciken seferler, günün cirosu ve vadesi gelen müşteri alacakları da mı?
- Nakit akış öngörüsü hangi ekrandan izlenecek (MUI Raporlar mı, ZTO Finans mı)? Tek tabloda alacak + çek − ödeme planı − maaş − kredi taksiti ve açılış nakdi bekleniyor mu?
- Kapanmış seferde hata nasıl düzeltilsin: seferi yeniden açma mı, iade/düzeltme faturası mı?
- Denetim izinde alan düzeyinde eski/yeni değer hangi kayıtlar için gerekli (sefer fiyatı, tarife, araç/sürücü kartı, cari limitleri)? Günlük ne kadar süre saklanacak?
- Kullanıcının sildiği operasyon kayıtları (etap, yazılmamış gider, belge) yöneticiye bir ekranda gösterilmeli mi?

## İkinci geçişte değişenler

- **7.18:** KISMI → KISMI. Durum aynı, içerik düzeltildi. Önceki bulgu 'çek/senet vadeleri öngörüye girmiyor, kümülatif bakiye yok' diyordu; ZTO Finans 'Nakit Akış Projeksiyonu' (frontend zto/finans/pages/reports/CashFlowPage.tsx, GET /finance/reports/cash-flow, FinanceReportService.cashFlow) alınan/verilen çek, senet ve kümülatif sütunu içeriyor. Gerçek boşluk iki öngörünün birleşmemesi, borç vadelerinin ve ödeme planlarının ZTO net'ine girmemesi, maaş/kredi/plansız tedarikçi borcu ve açılış nakdinin her ikisinde de olmamasıdır.
- **7.21:** KISMI → KISMI. Durum aynı, kapsam ifadesi düzeltildi. Denetim günlüğü ödeme/tahsilatın oluşturulmasını yazmıyor; SettlementService yalnız SETTLEMENT_REVERSED, SETTLEMENT_CORRECTED ve SETTLEMENT_ALLOCATION_OVERRIDE olaylarını kaydediyor. Alış faturası, araç gideri ve filo ayarı değişikliği için de olay yok.
- **7.10:** VAR → VAR. Durum aynı, çekince eklendi. DispatchService.assignCarrier'ın oluşturduğu satırda KDV yok; TripFinanceService.close bu satırı cost.payable() ile KDV'siz yazar. Taşeron carisinin faturayla tutması için ZTO ekranında kaydetme adımı fiilen gereklidir; effort YOK yerine S (atamada KDV seçimi ya da kapanış uyarısı) önerildi.
- **7.8:** VAR → VAR. Durum aynı, effort YOK → S. İçe aktarım yalnız projenin kendi CSV düzenini okuyor (km zorunlu) ve çoklu şirkette COMPANY_MISMATCH tüm dosyayı durdurabiliyor; satırın sefer eşleşmesi kaldırılamıyor (AssignRowRequest.shipmentId @NotNull). Sağlayıcı uyarlayıcısı ve eşleşme kaldırma küçük ama canlı kullanım için gerekli işlerdir.
- **7.22:** (yok) → KISMI. Yeni alt iddia. 'Bilgi bir kez girilir; fatura…' sözü yasal e-fatura için karşılanmıyor: EDocumentProvider'ın üretimde çalışan uygulaması yok (MockEDocumentProvider @Profile("!prod"), UnconfiguredEDocumentProvider hata verir).
- **7.23:** (yok) → EKSIK. Yeni alt iddia. Sefer için güncelleme ucu ve ekranı yok (ShipmentController'da yalnız /status ve /international; Shipment'ta fiyat/müşteri/güzergâh/tarih değiştiren metot yok); IssueInvoiceRequest tutar almıyor. 'Düzeltilir' sözü sefer fiyatı ve fatura tutarı için karşılıksız.

## Denetçi notları

GENEL SONUÇ (ikinci denetim): Önceki denetçinin 21 alt iddiasının hiçbirinde durum değişmedi; kanıt olarak verilen dosya ve metotlar açıldı ve söyleneni yapıyor. Ürün sahibinin 'büyük oranda var' değerlendirmesi doğru: 9 VAR, 12 KISMI. Buna karşılık üç içerik düzeltmesi ve iki yeni alt iddia var.

İÇERİK DÜZELTMELERİ:
1) 7.18 — Önceki bulgu ZTO Finans 'Nakit Akış Projeksiyonu' ekranını (/zto-finans/nakit-akis, GET /finance/reports/cash-flow, FinanceReportService.cashFlow) görmemiş. Bu ekranda alınan/verilen çek, senet ve kümülatif sütun var. Doğru tablo: iki ayrı öngörü var; MUI olanı fatura − ödeme planı, ZTO olanı vadeli alacak + alınan çek − verilen çek hesaplar; hiçbiri hepsini tek net'te toplamaz, borç vadeleri ZTO ekranında gösterilmez.
2) 7.21 — 'Ödeme/tahsilat denetim günlüğünde' ifadesi fazla geniş: yalnız ters kayıt, düzeltme ve eşleştirme aşımı yazılıyor; oluşturma olayı yok.
3) 7.10 — Kapanış yolunda taşeron carisi KDV'siz alacaklanır (atamada KDV alanı yok); doğru bakiye için ZTO ekranında kaydetme adımı fiilen gerekli.

YENİ ALT İDDİALAR: 7.22 (yasal e-fatura üretimde yok; fatura iki sistemde girilir) ve 7.23 (sefer fiyatı/müşterisi/güzergâhı/tarihi oluşturulduktan sonra düzeltilemez; fatura tutarı da düzeltilemez). 7.23 bu maddenin 'ters kayıtla düzeltilir' ve 'her seferin kârı' sözlerini doğrudan etkiler ve canlı kullanımda ilk haftada karşılaşılacak bir boşluktur.

KARŞILANAN SÖZCÜKLER: sefer/müşteri/güzergâh kârı, fatura → cari, yakıt → cari, taşeron → cari, belge hatırlatma, sürücü belge engeli, günlük özet e-postası, finans çekirdeğinde ters kayıt.
TAM KARŞILANMAYAN SÖZCÜKLER: 'aracın kârı', 'anında' (kırılımlar yalnız faturalı seferlerde), 'bilgi bir kez girilir' (yasal fatura ve çift gider kaydı), 'harcırah … kendiliğinden' (yalnız kapanışta), 'belgesi dolan araç' (kasko ve K belgesi denetlenmiyor), 'ödeme takvimi ve nakit akış öngörüsü' (yakıt/taşeron borçları plansız; maaş ve kredi yok; iki ayrı öngörü), 'ters kayıtla düzeltilir' (kapanmış sefer ve sefer fiyatı), 'kimin neyi değiştirdiği' (eski/yeni değer yok, operasyon/filo kapsam dışı, süzgeç yok).

MİMARİ GÖZLEMLER:
- İki kârlılık hesabı (TripFinanceService.profitRows Java; ReportService.BASE SQL) ve iki nakit öngörüsü (ReportService.forecast; FinanceReportService.cashFlow) yan yana; kural değişikliğinde birlikte güncellenmeli, tercihen tek kaynağa indirilmeli.
- Sefer gideri cariye yazımında iki desen: 'kapanışta toplu' (Faz 4) ve 'kaydedince hemen' (12.7 taşeron). Harcırah ve HGS için ikinci desenin genelleştirilmesi en az riskli yol; close() POSTED satırı zaten atlıyor.
- Kapanışta her OPEN gider satırı için ayrı taslak ödeme planı açılıyor (personel carisi dahil, avans mahsubu yok); çok geçişli seferde plan listesi şişer.
- Gelir KDV hariç, taşeron ve ZTO masrafı net, araç gideri ve elle sefer gideri brüt sayılıyor.
- Yakıt/HGS içe aktarımında eşleme planlanan etap saatlerine göre ve şirketten bağımsız; çoklu şirkette COMPANY_MISMATCH tüm dosyanın yazımını durdurabilir ve satırın sefer eşleşmesi kaldırılamaz.
- Belge engelinin tek kapısı DispatchService.assign; etap tarihleri sonradan değişmediği için atlatma yolu yok, ancak yola çıkışta yeniden denetim de yok.
- Yumuşak silme @SQLRestriction ile uygulanmış; silinen satır veritabanında kalır ama hiçbir ekranda görünmez.

YENİDEN KULLANILABİLECEKLER: LedgerService (source_type/source_id, reverseSource), SubcontractCostService.post/reverse deseni, PaymentPlanService.create, DigestSection arayüzü, ExpenseImportService.autoMatch, LinkableExpenseService, FinanceReportRepositories.OPEN_ITEMS ve pendingInstruments (öngörü birleştirme), ForecastCalculator, TableExporter, AccountService.history + ZTO 'Düzenleme Geçmişi', FleetInsightService.evaluate (zorunlu belge kümesi tek noktada), EDocumentService/UblWriter/EDocumentStatusJob (e-fatura altyapısı), PricingService (sefer yeniden fiyatlama).

RİSKLER: (1) Öz filo kârı eksik kalemler nedeniyle olduğundan yüksek görünür. (2) Yakıt tedarikçisi borcu ödeme takvimine ve her iki nakit öngörüsüne girmiyor. (3) Kapanmış seferde düzeltme yolu olmadığı için kullanıcılar seferi kapatmaktan kaçınabilir; bu durumda harcırah ve geçiş cariye hiç düşmez. (4) Sefer fiyatı düzeltilemediği için fark, cariye elle belgeyle işlenir ve kârlılık raporundan kopar. (5) block_on_expired kapatılırsa 'atanamaz' iddiası uyarıya düşer ve bu değişiklik günlüğe yazılmaz. (6) Günlük özet üretimde giden posta çalışmadan işlemez; hata gününde yeniden denenmez.

İNCELEME SINIRI: Salt okunur kod incelemesi; test, derleme ve tarayıcı denemesi yapılmadı. Üretim sunucusunun e-posta, e-belge ve filo ayarı görülmedi. Ana sayfa filo sayacı (ReportController.buildDashboard) ve dışa aktarım uçları ayrıca açılmadı; önceki denetçinin beyanı korundu.
