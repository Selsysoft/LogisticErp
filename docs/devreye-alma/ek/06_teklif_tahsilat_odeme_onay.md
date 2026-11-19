# Ek 6 — Madde 8 + 9: Tekliften tahsilata akış; ödeme takvimi ve onay

> Ham doğrulama kaydı (2026-11-19). İki geçişli incelemeden çıkmıştır: ilk denetçi kodu okuyup bulgu yazdı, ikinci denetçi her bulguyu çürütmeye çalıştı. Metinlerdeki "önceki denetçi" ifadesi ilk geçişi kasteder. Ekranlar tarayıcıda denenmedi, test çalıştırılmadı. Özet ve plan için: [03_MUSTERI_TALEPLERI.md](../03_MUSTERI_TALEPLERI.md), [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md).

Büyüklük: S = 1 güne kadar, M = birkaç gün, L = 1–2 hafta, XL = daha büyük. Yollar depo köküne göredir.

## Özet tablo

| No | Durum | Büyüklük | Alt iddia |
|---|---|---|---|
| 8.1 | VAR | — | Teklif: Tarifeden fiyat hesaplanır. |
| 8.2 | KISMİ | M | Teklif PDF olarak e-postayla gider. |
| 8.3 | KISMİ | M | Sefer: Teklif tek tıkla sefere döner. |
| 8.4 | VAR | — | Sefer: araç ve sürücü atanır (araç + dorse + sürücü). |
| 8.5 | VAR | — | Teslim: CMR sefere bağlıdır. |
| 8.6 | KISMİ | L | Teslim: irsaliye sefere bağlıdır. |
| 8.7 | KISMİ | M | Teslim imza ve fotoğrafla kaydedilir. |
| 8.8 | KISMİ | L | Fatura: Navlun faturası kesilir. |
| 8.9 | EKSİK | L | Navlun faturası yasal e-Fatura/e-Arşiv olarak kesilir (cümlenin müşteride bıraktığı beklenti). |
| 8.10 | VAR | — | Fatura: gelir cariye kendiliğinden işlenir. |
| 8.11 | KISMİ | M | Tahsilat: Ödeme faturayla eşleşir. |
| 8.12 | VAR | — | Tahsilat: banka, kasa ve cari birlikte güncellenir. |
| 8.13 | KISMİ | M | Tahsilat çek/senetle ve dövizle de yapılabilir. |
| 8.14 | EKSİK | M | (Akışın örtük önkoşulu) Açılmış seferin bilgileri — yük kalemleri, adresler, tarihler, fiyat — fatura/irsaliye öncesinde düzeltilebilir. |
| 9.1 | KISMİ | M | Ödemeler takvime bağlanır. |
| 9.2 | KISMİ | M | Ödemeler onaya gider. |
| 9.3 | VAR | S | Planı giren kişi kendi planını onaylayamaz. |
| 9.4 | KISMİ | M | Cariye borcundan fazla ödeme yapılırken sistem uyarır. |
| 9.5 | KISMİ | S | Sistem eksik fatura tutarını gösterir. |
| 9.6 | EKSİK | L | Plan ve onay ZTO finans arayüzünden ('Tüm Planlar', 'Ödeme Onay') yapılabilir. |

## Ayrıntı

### 8.1 — Teklif: Tarifeden fiyat hesaplanır.

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** İddia karşılanıyor. Sınırlar: tarifenin para birimi teklifin para birimiyle aynı olmalı; mesafe elle girilir ya da elle doldurulan mesafe tablosundan gelir (harita/rota hesabı yok); teklif satırında araç adedi/sefer adedi alanı yok (bir satır = bir taşıma fiyatı).

**Yapılacak:** İş yok. Canlı öncesi müşterinin tarifeleri (güzergâh/araç tipi/birim fiyat, yakıt farkı, bekleme ücreti) TariffsPage üzerinden girilmeli.

**Bağımlılık:** Müşterinin tarife verisinin girilmesi

**Kanıt:**
- BE/crm/service/PricingService.java — price() (satır 71–127): tarife + satır seçimi, taban/min tutar, yakıt farkı (sözleşme > tarife), bekleme, ek durak, ADR, sigorta, geçiş ücreti, vergi
- BE/crm/service/QuoteService.java — addLine() -> priceLine() -> pricing.price(); manualNet verilirse pricing.manual(); CURRENCY_MISMATCH denetimi
- BE/crm/web/CrmController.java — POST /api/v1/crm/quotes, POST /quotes/{id}/lines (CRM_EDIT), POST /pricing/calculate

### 8.2 — Teklif PDF olarak e-postayla gider.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** PDF üretimi ve arşivi var; e-posta gönderimi hiç yok. 'Gönder' yalnız durumu SENT yapar; kullanıcı PDF'i indirip kendi posta programından yollar. Posta altyapısının hiçbir yolunda ek dosya desteği yok. Alıcı, gönderim zamanı, teslim/hata kaydı tutulmuyor. Gönderim hatası yalnız loga yazılıyor (MailConfig), kullanıcıya dönmüyor.

**Yapılacak:** (1) AccountMailer'a ekli gönderim metodu (SMTP: MimeMessageHelper.addAttachment; BulkMail API'si ek desteklemiyorsa süreli/tokenlı indirme bağlantısı — ShipmentTrackingLink deseni). (2) QuoteService.send'e alıcı listesi (müşterinin Contact kayıtları + serbest adres), konu/ileti; DeliveryNotifier'daki AFTER_COMMIT + @Async deseni. (3) Tenant tablosu quote_delivery (quote_id, recipient, sent_at, sent_by, status, error) — admin.mail_event kiracı şemasında olmadığı için ayrı tablo. (4) Uçlar: POST /crm/quotes/{id}/send (recipients, subject, message), POST /crm/quotes/{id}/resend, GET /crm/quotes/{id}/deliveries. (5) QuotesPage'de 'E-postayla gönder' diyaloğu (alıcı seçimi), gönderim geçmişi; 'Gönderildi işaretle' ayrı eylem olarak kalır.

**Bağımlılık:** Üretim sunucusunda giden postanın çalışması; BulkMail API'sinin ek dosya desteği (kodda bilinmiyor)

**Kanıt:**
- BE/crm/service/QuoteService.java — send() (satır 194–211): yalnız QuotePdf.render + files.storeGenerated + durum SENT; sınıfta posta bağımlılığı yok
- FE/locales/tr/crm.ts satır 95 — send: "Gönderildi işaretle"
- FE/pages/crm/QuotesPage.tsx — 'send' düğmesi gövdesiz POST /crm/quotes/{id}/send; 'PDF' düğmesi apiDownload ile yalnız indirir

### 8.3 — Sefer: Teklif tek tıkla sefere döner.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Dönüştürme eylemi yok; var olan yalnız 'yeni sefer formunda kabul edilmiş teklif satırını seçip fiyatını taşıma'. Gerçek adımlar: Gönderildi işaretle -> Kabul (sözleşme tarihleri diyaloğu) -> Operasyon > Yeni Sefer -> müşteri, iş yeri, çıkış, varış, tarih, yük yeniden yazılır -> teklif satırı listeden seçilir. Satırdaki çıkış/varış/araç tipi/ağırlık/palet/mesafe kopyalanmaz (teklifte A-B, seferde C-D yazılsa bile teklif fiyatı uygulanır; tutarlılık denetimi yok). Çok satırlı teklifte her satır için ayrı sefer elle açılır; aynı satırdan sınırsız sefer açılabilir, sayısı izlenmez; teklif ekranında bağlı seferler görünmez. Açılır liste müşteriye göre süzülmez (yanlış müşteri seçilirse 400). Teklif geçerlilik tarihi sefer açılırken denetlenmez. options() tüm cari/teklif/tarifeleri belleğe çeker.

**Yapılacak:** (1) Uç: POST /crm/quotes/{id}/shipments (gövde: lineIds, branchId, plannedPickup, plannedDelivery) — QuoteLine alanlarından CreateShipmentRequest üretip ShipmentService.create'i yeniden kullanır; yanıt oluşturulan sefer kimlikleri. (2) QuoteDetailPage'de satır başına ve toplu 'Sefere dönüştür' (yalnız tarih + iş yeri soran küçük diyalog), oluşan sefere yönlendirme, 'bağlı seferler' listesi (shipment.quote_line_id üzerinden GET). (3) Spot iş için 'Kabul et ve sefer aç' birleşik eylemi; sözleşme oluşturmayı isteğe bağlı yapmak ürün kararı. (4) quote_line'a araç/sefer adedi. (5) options() için ACCEPTED + müşteri süzgeçli repository sorgusu.

**Bağımlılık:** Ürün kararı: her kabulde sözleşme oluşsun mu; satırda araç adedi; 8.14 (sefer düzenleme)

**Kanıt:**
- FE/pages/crm/QuotesPage.tsx — QuoteDetailPage düğmeleri: PDF, satır ekle, gönder, kabul, reddet, yeni sürüm; 'sefere dönüştür' eylemi yok
- FE/pages/operations/ShipmentsPage.tsx satır 47–134 — NewShipmentDialog ~30 alan; quoteLineId yalnız açılır liste (frontend genelinde quoteLineId başka hiçbir yerde kullanılmıyor)
- BE/shipment/service/ShipmentService.java — priceFromQuote() (satır 293–320): yalnız fiyat kırılımı taşınır; QUOTE_NOT_ACCEPTED, QUOTE_ACCOUNT_MISMATCH, COMPANY_MISMATCH; create() başında planLimits.require(SHIPMENTS_MONTH)

### 8.4 — Sefer: araç ve sürücü atanır (araç + dorse + sürücü).

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** İddia karşılanıyor. Sınırlar: atama etap bazında, üç seçim her seferde elle (kalıcı araç–sürücü / çekici–dorse eşlemesi yok); sefer yalnız QUOTED/PLANNED iken atama değişir (SHIPMENT_NOT_EDITABLE) — yolda araç arızasında araç/sürücü değişimi yapılamaz; adaylar yalnız uygunluk durumuna göre sıralanır, performans puanı yok. Sefer açma aylık plan sınırına tabi (bkz. notlar).

**Yapılacak:** Bu madde için iş yok. Kullanıcının 1. ve 6. kararları (zimmet/varsayılan sürücü, uygunluğun otomatik düşmesi, performans puanı) ayrı birimlerde; bağlanacak nokta candidates() ve AssignFleetDialog.

**Kanıt:**
- BE/shipment/service/DispatchService.java — assign()/assignOwnFleet(): araç+sürücü zorunlu, dorse isteğe bağlı; satır kilitleri; ASSIGNMENT_CONFLICT; RESOURCE_BLOCKED/uyarı; ADR; candidates(): tarih, kapasite, uygunluk
- BE/shipment/web/ShipmentController.java — POST /api/v1/shipment/legs/{id}/assign, GET /legs/{id}/candidates (SHIPMENT_DISPATCH)
- FE/pages/operations/LegsSection.tsx satır 39–92 — AssignFleetDialog: vehicleId, trailerId, driverId alanları candidates verisinden; POST /shipment/legs/{id}/assign

### 8.5 — Teslim: CMR sefere bağlıdır.

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** İddia karşılanıyor (uygulama içi PDF). Sınırlar: sefer başına tek CMR (çok etaplı seferde plaka/sürücüler tek belgede birleşir); tüm etaplar atanmadan üretilemez; numara kiracı geneli sıradan gelir (şirket bazlı değil); belge matbu CMR'nin yerine geçmez. Belge içeriği seferin yük bilgisinden gelir ve yük sefer açıldıktan sonra düzeltilemez (bkz. 8.14).

**Yapılacak:** İş yok. Etap/araç başına ayrı CMR istenirse UNIQUE (shipment_id, type) kısıtı leg_id ile genişletilir (S–M).

**Kanıt:**
- BE/shipment/service/ShipmentDocumentService.java — generate(shipmentId, CMR), issue(), pdf(); numara CMR-yyyy-nnnnnn; LEGS_NOT_ASSIGNED koşulu
- MIG/tenant/V7__create_shipment.sql satır 111–124 — shipment_document, UNIQUE (shipment_id, type)
- FE/pages/operations/ShipmentDetailPage.tsx satır 207–286 — DocumentsSection: 'CMR hazırla' (POST /documents/CMR), 'Yayımla', PDF indir

### 8.6 — Teslim: irsaliye sefere bağlıdır.

**Durum:** KISMİ · **Büyüklük:** L

**Eksik / çekince:** Sefere bağlı irsaliye uygulama içi PDF'tir; yasal e-İrsaliye değildir, üretimde GİB'e gönderilemez. Müşteriye söylenen cümle bu ayrımı gizliyor; ekran ise 'GİB'e gönderilmez' uyarısını sürekli gösteriyor. Numara yasal seri değil ve şirket bazlı değil. İrsaliye kalemleri seferin yükünden gelir: arayüz sefer açarken tek yük satırı alır, sonradan yük eklenemez/düzeltilemez (8.14).

**Yapılacak:** Faz 12.10: gerçek entegratör EDocumentProvider gerçeklemesi (send/status/cancel), şirket başına CompanyEDocumentSettings'in gönderimde kullanılması, e-İrsaliye UBL'inin entegratör şemasına uyarlanması (sürücü TCKN, plaka, dorse, sevk tarihi/saatı), şirket bazlı seri (DocumentNumberService), EDocumentsPage üzerinden gönder/iptal/durum. 8.9 ile aynı iş paketidir. Ayrıca çok kalemli yük girişi (8.14).

**Bağımlılık:** Entegratör test hesabı ve API belgeleri; Faz 12.10; 8.9 ile ortak

**Kanıt:**
- BE/shipment/service/ShipmentDocumentService.java — generate(shipmentId, WAYBILL); numara IRS-yyyy-nnnnnn (kiracı geneli sıra); sınıf yorumu 'gerçek GİB gönderimi Faz 8'dedir'
- FE/locales/tr/operations.ts satır 120 — notLegalWaybill: "İrsaliye GİB'e gönderilmez..."; ShipmentDetailPage.tsx satır 248–250'de her zaman gösterilir
- BE/integration/service/MockEDocumentProvider.java — @Profile("!prod") + app.integration.edocument.provider=mock; tek EDocumentProvider gerçeklemesi

### 8.7 — Teslim imza ve fotoğrafla kaydedilir.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Sürücü uygulamasında imza zorunlu, fotoğraf isteğe bağlı. Ofisten (web) teslimde ne imza ne fotoğraf istenir; ad + tarihle sefer teslim edilmiş sayılır (taşeron seferleri ve uygulamayı kullanmayan sürücüler bu yoldan geçer). Web'de imzalı belge yalnız genel 'Dosyalar' bölümüne elle yüklenebilir; zorunlu değil ve POD ile ilişkili değil. İmza/fotoğraf POD kaydına bağlı değil, seferin genel dosya listesine ad önekiyle düşer. İmzalı POD çıktısı (PDF) ve müşteriye imzalı teslim belgesi gönderimi yok (teslim e-postası yalnız takip bağlantısı içerir). Sürücü PWA'sının gerçek telefonda denenip denenmediği koddan doğrulanamaz.

**Yapılacak:** (1) Migration: proof_of_delivery'ye signature_file_id, photo_file_id (ya da pod_file tablosu). (2) DriverAppService.deliver dosya kimliklerini POD'a yazar. (3) Web PodSection diyaloğuna imzalı belge/fotoğraf yükleme (FileService) ve POD'da önizleme. (4) Kiracı ayarı: 'teslimde fotoğraf zorunlu', 'web tesliminde belge zorunlu'. (5) İsteğe bağlı: POD PDF'i (ShipmentPdf) ve teslim e-postası/izleme sayfasında imza görseli.

**Bağımlılık:** Sürücü PWA'sının sahada denenmesi

**Kanıt:**
- BE/driverapp/service/DriverAppService.java — deliver() (satır 179–218): RECIPIENT_REQUIRED, SIGNATURE_REQUIRED; fotoğraf isteğe bağlı; savePod + storeImage('imza' / 'teslim-foto') + DELIVERED aynı işlemde
- FE/pages/driver/DriverTripPage.tsx — SignaturePad (canvas, zorunlu), PhotoInput (capture=environment, isteğe bağlı)
- FE/pages/operations/ShipmentDetailPage.tsx satır 142–205 — web PodSection: yalnız recipientName, deliveredAt, note; satır 444 — genel FilesSection (ownerType=SHIPMENT) ile elle dosya yüklenebilir

### 8.8 — Fatura: Navlun faturası kesilir.

**Durum:** KISMİ · **Büyüklük:** L

**Eksik / çekince:** Sözcük anlamıyla uygulama içi navlun faturası sefer başına kesiliyor ve çalışıyor; KISMI denmesinin nedeni kullanım sınırları: (a) bir sefer = bir fatura; aynı müşteriye haftalık/aylık çok seferli fatura yok; (b) tutar sefer açılırken hesaplanan fiyattır, fatura anında düzenlenemez, sonradan doğan bekleme/ek durak eklenemez; (c) fatura satırı kavramı yok; (d) vade elle girilir (+30 gün varsayılan), sözleşmedeki paymentTermDays kullanılmıyor (yalnız crm paketinde geçiyor); (e) InvoiceSection'da tahsil edilen/kalan görünmez; (f) operasyon tarafında 'faturalanmayı bekleyen teslim edilmiş seferler' ya da navlun faturası listesi ekranı bulunamadı (fatura yalnız sefer detayında).

**Yapılacak:** (1) Tablo: freight_invoice_line (invoice_id, shipment_id, açıklama, net, KDV, tevkifat); freight_invoice.shipment_id boş bırakılabilir, tekillik satıra taşınır. (2) TripFinanceService.issueBatch(accountId, companyId, shipmentIds, tarih, vade): aynı müşteri + şirket + para birimi denetimi; tek LedgerService.post (FREIGHT_INVOICE); seferler INVOICED. (3) Uçlar: GET /shipment/invoiceable?accountId&from&to, POST /shipment/invoices. (4) Ekran: 'Faturalanacak Seferler' (müşteri/dönem süzgeci, çoklu seçim) + navlun faturası listesi. (5) Fatura öncesi ek kalem (bekleme, ek durak). (6) Vadenin aktif sözleşmeden önerilmesi. (7) ShipmentPdf.invoice, UblWriter, raporlar ve SettlementQueryRepository'deki freight_invoice.shipment_id join'leri çok satıra uyarlanır.

**Bağımlılık:** Müşterinin faturalama alışkanlığı (sefer başı mı dönemsel mi)

**Kanıt:**
- BE/shipment/service/TripFinanceService.java — issueInvoice() (satır 115–152): yalnız DELIVERED sefer (INVOICE_NOT_ALLOWED); tutar shipment.getNet()'ten; şirket bazlı numara; cancelInvoice() ters kayıt
- BE/shipment/web/ShipmentController.java — POST /shipments/{id}/invoice, POST /invoices/{id}/cancel, GET /invoices/{id}/pdf (SHIPMENT_INVOICE); sefer için güncelleme ucu yok
- MIG/tenant/V7__create_shipment.sql satır 126–148 — freight_invoice.shipment_id NOT NULL; freight_invoice_active_uq (shipment_id) WHERE status='ISSUED'

### 8.9 — Navlun faturası yasal e-Fatura/e-Arşiv olarak kesilir (cümlenin müşteride bıraktığı beklenti).

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Üretimde yasal e-Fatura/e-Arşiv gönderilemez; gerçek entegratör kodu yok (başka ad/modül altında da bulunamadı). Firma yasal faturayı ayrı programdan kesip bu sisteme ikinci kez girmek zorunda kalır; numaralar uyuşmaz. Gelen e-fatura kutusu da yok.

**Yapılacak:** Faz 12.10: EDocumentProvider gerçek entegratör gerçeklemesi (send/status/cancel), şirket başına kimlik (CompanyEDocumentSettings) ile sağlayıcı seçimi, mükellef sorgusu (e-Fatura / e-Arşiv ayrımı), tevkifat kodları ve navlun UBL alanları, hata/yeniden deneme, EDocumentsPage izleme; gönderilmiş belgede 'yasal değildir' ibaresinin kaldırılması. Mevcut EDocumentService, UblWriter, EDocumentStatusJob, InvoiceCancelGuard yeniden kullanılır. Entegratör sertifikasyon/test süreci nedeniyle süre L'nin üst sınırına ya da XL'e kayabilir.

**Bağımlılık:** Entegratör sözleşmesi ve test ortamı; Faz 12.10; 8.6 ile ortak

**Kanıt:**
- FE/locales/tr/operations.ts satır 119 — notLegalInvoice: "Bu fatura yasal e-Fatura değildir. GİB bağlantısı Faz 8'de eklenecek." (FinanceSections.tsx satır 70–72'de sürekli gösterilir)
- BE/integration/service/MockEDocumentProvider.java — @Profile("!prod"), tek gerçekleme
- BE/integration/service/UnconfiguredEDocumentProvider.java — üretimde EDOCUMENT_NOT_CONFIGURED

### 8.10 — Fatura: gelir cariye kendiliğinden işlenir.

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** İddia karşılanıyor: fatura kesme eylemi cari borç kaydını aynı işlemde yazar, iptal ters kayıtla geri alır. Notlar: fatura kendisi kendiliğinden oluşmaz (teslimden sonra kullanıcı 'Fatura kes'e basar); cariye yazılan tutar tahsil edilecek tutardır (net + KDV − tevkifat); cariye bağlı sefer giderleri yalnız sefer kapanışında (close) yazılır; genel muhasebe/gelir hesabı kaydı yoktur, 'gelir' cari hareket ve kârlılık raporu düzeyindedir.

**Yapılacak:** İş yok.

**Kanıt:**
- BE/shipment/service/TripFinanceService.java satır 139–149 — issueInvoice() içinde aynı @Transactional'da ledger.post(Posting(müşteri, DEBIT, invoice.getTotal(), SOURCE_INVOICE, invoice.getId())); satır 168 — cancelInvoice() -> ledger.reverseSource
- FE/pages/operations/FinanceSections.tsx — 'Fatura kes' tek diyalog; ayrı cari kaydı adımı yok; sonrasında ['finance'] sorguları yenilenir

### 8.11 — Tahsilat: Ödeme faturayla eşleşir.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Eşleştirme (kısmi, çoklu fatura, fazlası avans) yalnız ZTO finans modallarında var; MUI Tahsilat/Ödeme diyaloğunda yok. İsteğe bağlı ve elle başlatılır ('Faturaları Yükle'); ancak önceki denetimin 'otomatik öneri yok' tespiti eksik: 'Tümünü seç' açık faturaları vade sırasıyla (en eski önce) tutar bitene kadar doldurur — tek tıkla FIFO dağıtım ZTO modalında mevcut. Eşleştirme bilgi amaçlıdır: faturayı 'ödendi' yapmaz, yaşlandırmayı değiştirmez. Fatura ve tahsilat aynı para biriminde ve aynı şirkette olmalı. Sefer/fatura ekranında tahsil edilen ve kalan görünmez. Plan ödemesinde ve banka ekstresi eşlemesinden doğan kayıtlarda eşleştirme yazılmaz (ikincisi bu incelemede açılmadı).

**Yapılacak:** (1) Müşteri finansı MUI'den kullanacaksa SettlementsPage diyaloğuna aynı open-invoices verisiyle eşleştirme tablosu (allocationLogic.ts saf mantığı yeniden kullanılır). (2) Navlun faturası/sefer ekranında tahsil edilen–kalan sütunu (SettlementQueryRepository'deki allocated toplamı hazır). (3) İstenirse 'tahsilat girilince otomatik eşleştir' varsayılanı. (4) Yaşlandırmanın eşleştirmeye göre hesaplanması ayrı ve daha büyük bir karardır. Müşteri yalnız ZTO modallarını kullanacaksa iş (2)'ye iner (S).

**Bağımlılık:** Müşterinin tahsilatı hangi arayüzden (MUI / ZTO) gireceği

**Kanıt:**
- BE/finance/service/SettlementAllocationService.java — sınıf yorumu: 'bilgi amaçlı eşleştirme; defteri, yaşlandırmayı ve eksik fatura hesabını değiştirmez'; validate(): çoklu hedef, ALLOCATION_DUPLICATE_TARGET, Reason.CURRENCY/COMPANY/ACCOUNT
- BE/finance/service/SettlementService.java satır 170–173 — createByUser(): insert + allocations.save aynı işlemde; create() (plan ödemesi ve türetilmiş akışlar) eşleştirme yazmaz
- BE/finance/web/FinanceController.java satır 619 — GET /settlements/open-invoices

### 8.12 — Tahsilat: banka, kasa ve cari birlikte güncellenir.

**Durum:** VAR · **Büyüklük:** —

**Eksik / çekince:** İddia karşılanıyor: cari ve fon (banka ya da kasa) hareketi tek transaction'da yazılır; iptal/düzeltme ters kayıtla. Not: yöntem çek/senet ise cari hemen, banka/kasa çek tahsil edildiğinde güncellenir; fonun para birimi tahsilatın para birimiyle aynı olmalıdır.

**Yapılacak:** İş yok.

**Kanıt:**
- BE/finance/service/SettlementService.java satır 160–175 ve 324–380 — createByUser() @Transactional -> insert(): settlement + ledger.post (tahsilatta CREDIT) + fundLedger.post (IN), ikisi de SOURCE_SETTLEMENT / settlement.id
- BE/finance/web/FinanceController.java satır 564 — POST /api/v1/finance/collections (FINANCE_PAYMENT_CREATE)
- FE/App.tsx satır 498 — /finance/settlements -> SettlementsPage (MUI); FE/zto/finans/navItems.ts — 'tahsilatlar' implemented: true (ZTO)

### 8.13 — Tahsilat çek/senetle ve dövizle de yapılabilir.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Çek ve senetle tahsilat var. Dövizli tahsilat yalnız aynı para biriminde: EUR faturanın TL hesaba tahsili tek işlemde yapılamaz ve o faturayla eşleştirilemez; kullanıcı döviz bozumu / borç-alacak belgesiyle dolanır. Kur farkı rapor + elle onaylı belge (karar gereği).

**Yapılacak:** Müşteri dövizli fatura kesip TL tahsil ediyorsa: tahsilat diyaloğunda 'fatura para birimi ≠ tahsilat para birimi' kipi (kur girişi; cari satırı fatura para biriminde, fon satırı tahsilat para biriminde), SettlementAllocationService'te çapraz kur eşleştirme, IT. Kullanmıyorsa iş yok.

**Bağımlılık:** Müşterinin dövizli (uluslararası) iş hacmi

**Kanıt:**
- BE/finance/service/SettlementService.java — registerInstrument(), validateCheck() (INSTRUMENT_REQUIRED), validateInstrument(), validateCustody(); checkFund() satır 1075–1088: CURRENCY_MISMATCH
- BE/finance/service/SettlementAllocationService.java — Reason.CURRENCY (hedef fatura para birimi farklıysa ret)
- FE/zto/finans/navItems.ts — cekler / senetler implemented: true (12.3)

### 8.14 — (Akışın örtük önkoşulu) Açılmış seferin bilgileri — yük kalemleri, adresler, tarihler, fiyat — fatura/irsaliye öncesinde düzeltilebilir.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Önceki denetimde ayrı ele alınmamış. Sefer açıldıktan sonra müşteri, çıkış/varış, planlanan tarihler, gönderici/alıcı, yük kalemleri ve fiyat değiştirilemez; arayüz yalnız tek yük satırı alır. Yanlış girilen sefer iptal edilip yeniden açılmak zorunda; irsaliye/CMR içeriği ve fatura tutarı bu değişmez veriden üretilir. 75 araçlık günlük operasyonda (tarih kayması, tonaj farkı, bekleme ücreti) bu, tekliften faturaya zincirin en sık takılacağı noktadır.

**Yapılacak:** (1) Uç: PUT /shipment/shipments/{id} (QUOTED/PLANNED'da tüm alanlar; LOADED–DELIVERED'da yalnız yük/tonaj, alıcı, not) ve yük için POST/PUT/DELETE /shipments/{id}/cargo. (2) Fiyat düzeltme: DELIVERED'a kadar yeniden fiyatlama ya da ek kalem (bekleme, ek durak) — PricingService yeniden kullanılır; değişiklik ShipmentEvent + AuditService'e yazılır. (3) Etap tarihleri sefer tarihleriyle eşlenir, çakışma denetimi (DispatchService.ensureNoConflict) yeniden çalışır. (4) ShipmentDetailPage'de 'Düzenle' diyaloğu ve çok satırlı yük tablosu; NewShipmentDialog'da çoklu yük. (5) IT: durum bazlı düzenleme kuralları.

**Bağımlılık:** 8.3 ve 8.8 ile birlikte tasarlanmalı

**Kanıt:**
- BE/shipment/web/ShipmentController.java — sefer için yalnız POST /shipments, POST /shipments/{id}/status, PUT /shipments/{id}/international; shipment paketinde başka PUT/PATCH ya da yük (cargo) ucu yok
- BE/shipment/service/ShipmentService.java — create() dışında yük/fiyat/adres değiştiren metot yok (updateInternational hariç)
- FE/pages/operations/ShipmentDetailPage.tsx satır 418–436 — yük ve fiyat yalnız okunur tablo; ShipmentsPage.tsx satır 166–177 — açılışta tek yük satırı gönderilir

### 9.1 — Ödemeler takvime bağlanır.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Plan/vade yapısı ve yoğunluk haritası var. Ancak: ödemenin plana bağlanması zorunlu değil (MUI ve ZTO'dan plansız doğrudan ödeme yapılır); görünüm ay takvimi değil yoğunluk haritası + liste; takvim yalnız plan kayıtlarını içerir (verilen çeklerin vadeleri, kredi taksitleri, maaş ödemeleri görünmez); plan tek seferde tam tutarla ödenir (kısmi yok); ZTO 'Tüm Planlar' yazılmamış.

**Yapılacak:** (1) finance_settings'e 'cariye ödeme için onaylı plan zorunlu' (ya da eşik tutar) ayarı; SettlementService.createByUser'da PAYMENT + cari için denetim (türetilmiş akışlar hariç). (2) PlansPage'e ay takvimi görünümü (heatmap verisi hazır) ve verilen çek vadelerinin aynı görünüme eklenmesi. (3) Planın kısmi ödenmesi (payment_plan.paid_amount) isteğe bağlı.

**Bağımlılık:** Ürün kararı: plansız ödeme yasaklanacak mı, eşik mi

**Kanıt:**
- BE/finance/service/PaymentPlanService.java — createManual()/create() (vade tarihli plan), postpone(), heatmap() (yalnız payment_plan; gün/ay), dashboard()
- BE/finance/service/PurchaseInvoiceService.java satır 99 ve BE/shipment/service/TripFinanceService.java satır 339 — alış faturası ve sefer kapanışı plan açar
- FE/pages/finance/PlansPage.tsx — Heatmap bileşeni + vade sıralı liste; yeni plan, ertele

### 9.2 — Ödemeler onaya gider.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Onay yalnız plan üzerinden yapılan ödemede zorunlu. Doğrudan ödeme (POST /finance/payments) onaysız geçer; çekle ödeme plandan yapılamadığı için her zaman onay dışıdır; araç gideri, sürücü avansı, masraf ödemeleri onaya girmez. Tutar eşiği / kademeli onay yok; tek onay düzeyi. Erteleme onayı düşürmez. Onaylayan ile ödeyen aynı kişi olabilir.

**Yapılacak:** 9.1'deki 'plan zorunlu' ayarıyla birlikte: (1) onay eşiği (finance_settings.approval_threshold, para birimi başına); (2) plan ödemesinde çek/senet yöntemi (PayPlanRequest'e instrument; SettlementService çeki destekliyor); (3) isteğe bağlı ikinci onay düzeyi (payment_plan_event). Mevcut durum makinesi ve PlanDecision bildirimleri yeniden kullanılır.

**Bağımlılık:** Müşterinin onay politikası (kim, hangi tutardan sonra)

**Kanıt:**
- BE/finance/service/PaymentPlanService.java — submit() DRAFT/REJECTED->PENDING; approve()/reject() (REJECT_REASON_REQUIRED); pay(): PLAN_NOT_APPROVED, PLAN_METHOD_INVALID (çek); payment_plan_event
- BE/finance/web/FinanceController.java satır 720–755 — submit/pay/cancel/postpone FINANCE_PAYMENT_CREATE; approve/reject FINANCE_APPROVE
- FE/pages/finance/PlansPage.tsx — onaya gönder, onayla, toplu onay, reddet, ertele, öde, geçmiş (uçları gerçekten çağırıyor)

### 9.3 — Planı giren kişi kendi planını onaylayamaz.

**Durum:** VAR · **Büyüklük:** S

**Eksik / çekince:** Kural varsayılan ayarda sunucu tarafında çalışıyor, testi var, plan oluşturulduktan sonra tutar/cari değiştiren uç yok (onay sonrası oynama yolu kapalı). Atlatma yolları: (a) FINANCE_MANAGE yetkili kullanıcı kuralı ayardan kapatabilir; aynı kişide FINANCE_MANAGE + FINANCE_APPROVE varsa aç–onayla–kapat mümkün (denetim günlüğüne düşer). (b) Kural yalnız 'oluşturan'a bakar; planı onaya gönderen kişi onaylayabilir; alış faturası/sefer kapanışından türeyen planda oluşturan, faturayı giren ya da seferi kapatan kişidir. (c) Oturumsuz (system) oluşan plan olursa herkes onaylayabilir (bugün plan açan zamanlanmış iş bulunamadı). (d) Plansız doğrudan ödeme kuralın tümüyle dışında (9.2). (e) Karşılaştırma e-posta metniyle birebir yapılır; kullanıcının e-postası sonradan değişirse eşleşme bozulur (e-posta değişikliğinin mümkün olup olmadığı bu incelemede doğrulanmadı).

**Yapılacak:** Zorunlu iş yok. Sıkılaştırma: ayar değişikliğini ayrı izne bağlamak ya da ikinci kişi onayı; onaya gönderenin de onaylayamaması (payment_plan_event SUBMITTED.created_by); karşılaştırmayı kullanıcı kimliğiyle (created_by_user_id) yapmak. Rol tasarımında FINANCE_MANAGE ile FINANCE_APPROVE aynı kişide toplanmamalı.

**Kanıt:**
- BE/finance/service/PaymentPlanService.java satır 183–188 ve 379–388 — approve() -> ensureApproverAllowed(): AuthenticatedUser.email().equals(plan.getCreatedBy()) ve allowSelfApproval kapalıysa 403 PLAN_SELF_APPROVAL; rol/yönetici istisnası yok
- BE/common/audit/AuditConfig.java — createdBy = oturumdaki kullanıcının e-postası, oturum yoksa "system"
- TEST/finance/FinanceIT.java satır 642–655 — selfApprovalIsBlockedByDefaultAndAllowedWhenTurnedOn()

### 9.4 — Cariye borcundan fazla ödeme yapılırken sistem uyarır.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Doğrudan ödeme ekranlarında (MUI ve ZTO) çalışıyor; engel değil, onayla geçilen uyarı ve denetim günlüğüne düşer. Plan yolunda (maddenin anlattığı takvim + onay) hiç çalışmaz: plan oluşturulurken, onaylanırken ve ödenirken borç karşılaştırması yapılmaz. Karşılaştırma şirket ve para birimi bazında: borç TL iken dövizle ödeme her zaman 'aşım' sayılır; başka şirketteki borç ayrıca listelenir. Uyarıyı aşma yetkisi ayrı bir izne bağlı değil (FINANCE_PAYMENT_CREATE yeterli).

**Yapılacak:** (1) PaymentPlanService.pay'de SettlementWarningService.check; PayPlanRequest'e confirmWarnings; aynı 409 gövdesi ve denetim kaydı. (2) PlansPage 'Öde' ve 'Onayla' diyaloglarında /settlements/check önizlemesi (useSettlementCheck + SettlementNotice yeniden kullanılır). (3) createManual sırasında bilgi notu. (4) IT: plan ödemesinde aşım uyarısı. Finans motoruna dokunduğu için test yükü var.

**Kanıt:**
- BE/finance/service/SettlementWarningService.java — evaluate(): tutar − şirketin cariye borcu ≥ 0,01 ise COMPANY_ALLOCATION_EXCEEDED; ödemede CONFIRM, tahsilatta INFO; aynı para birimi ve şirket bazında
- BE/finance/service/SettlementService.java satır 204–249 — gate()/confirm(): onaysız 409 CONFIRMATION_REQUIRED; confirmWarnings=true ile geçer, SETTLEMENT_ALLOCATION_OVERRIDE denetimi; satır 309–321 create() kapıdan geçmez
- BE/finance/service/PaymentPlanService.java satır 240–273 — pay() -> settlements.create(...): uyarı denetimi yok

### 9.5 — Sistem eksik fatura tutarını gösterir.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Ödeme/tahsilat diyaloglarında (MUI ve ZTO) ve cari kartlarında gösteriliyor. Plan onay ve plan ödeme diyaloglarında gösterilmiyor; onaylayan kişi eksik faturayı görmeden onaylar. Yalnız bilgi amaçlı, ödemeyi durdurmaz.

**Yapılacak:** 9.4 ile aynı iş: PlansPage onay/ödeme diyaloğuna /settlements/check önizlemesi (invoiceGaps dahil); plan listesinde cari bazlı 'eksik fatura' rozeti için GET /accounts/invoice-gaps yeniden kullanılır.

**Bağımlılık:** 9.4

**Kanıt:**
- BE/finance/service/InvoiceCoverageService.java — missingFor(): cari × şirket × para birimi × taraf için defter − fatura farkı, tolerans 1 birim; listGaps()
- BE/finance/service/SettlementService.java satır 278–306 — check(): SettlementCheckResponse(warnings, invoiceGaps)
- BE/finance/web/FinanceController.java satır 580 — POST /finance/settlements/check

### 9.6 — Plan ve onay ZTO finans arayüzünden ('Tüm Planlar', 'Ödeme Onay') yapılabilir.

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** ZTO menüsünde iki öğe pasif; ZTO tarafında plan listesi, onay panosu ve banka talimatı yok. Müşteri bugün onayı yalnız MUI Finans > Ödeme Planı ekranından verebilir; ZTO ödeme modalından açılan taslak planlar onay için MUI ekranına geçişi gerektirir.

**Yapılacak:** İki seçenek: (a) pasif iki menü öğesini gizlemek ya da MUI /finance/plans'a yönlendirmek + eğitimde onay ekranının MUI olduğunu belirtmek (S). (b) Faz 12.4: ZTO plan paneli, Ödeme Onay panosu, banka talimatı; backend uçları hazır, ön yüz + banka talimatı çıktısı yazılır (L). Verilen effort (b) içindir.

**Bağımlılık:** Karar: 12.4 yazılacak mı, menü öğeleri gizlenecek mi

**Kanıt:**
- FE/zto/finans/navItems.ts satır 272–298 — allPlans ve paymentApproval: step "12.4", implemented: false
- FE/zto/finans/pages/settlementModals/PostPaymentPlanningModal.tsx — yalnız DRAFT plan oluşturur (POST /payment-plans) / iptal eder; onay yok
- FE/App.tsx satır 500 — çalışan plan/onay ekranı: MUI /finance/plans (PlansPage)

## Açık sorular

- Faturalama: müşteri navlun faturasını sefer başına mı, müşteri bazında haftalık/aylık toplu mu kesiyor? Toplu ise 8.8 (L) canlı öncesi zorunlu olur.
- e-Fatura / e-İrsaliye: hangi entegratör kullanılacak, test hesabı ne zaman hazır? Entegrasyon bitene kadar müşteri yasal belgeyi hangi programdan kesecek ve bu sisteme nasıl yansıtacak (çift kayıt, numara uyumu)?
- Müşteriye 'irsaliye' ve 'navlun faturası' derken bunların bugün yasal belge olmadığı söylendi mi? Ekran 'yasal değildir / GİB'e gönderilmez' uyarısı gösteriyor.
- Teklif e-postası: PDF ek olarak mı, süreli indirme bağlantısı mı? BulkMail API'si ek dosya destekliyor mu? Üretim sunucusunda giden posta çalışıyor mu?
- 'Tek tıkla sefer': her teklif kabulünde sözleşme oluşması isteniyor mu, yoksa spot işlerde 'kabul et ve sefer aç' tek adım mı olmalı? Çok araçlı teklifte satıra araç/sefer adedi girilecek mi?
- Açılmış sefer hangi duruma kadar ve kim tarafından düzeltilebilmeli (tarih, tonaj, alıcı, fiyat, ek bekleme ücreti)? Bugün hiçbiri düzeltilemiyor.
- Teslim kanıtı: fotoğraf zorunlu olsun mu? Ofisten girilen teslimde imzalı belge yüklemek zorunlu olsun mu? Taşeron seferlerinde teslim kanıtı nasıl alınacak?
- Onay politikası: tüm cari ödemeleri mi plan + onaydan geçecek, yoksa belirli tutarın üstü mü? Plansız doğrudan ödeme kimlere açık kalacak? Çekle ödeme onaya girecek mi? Kaç onay düzeyi gerekiyor?
- Borç aşımı uyarısı plan onayı ve plan ödemesi sırasında da çıkmalı mı? Uyarı mı kalsın, yetkisiz kullanıcıda engel mi olsun?
- Dört göz kuralı: planı onaya gönderen de onaylayamasın mı? Kuralı açıp kapatma yetkisi kimde olacak?
- Kullanıcının 3. kararı ('finans olduğu gibi kalsın. MUI ekranları için.') nasıl okunmalı: müşteri finansı MUI ekranlarından mı kullanacak, yoksa yalnız yeni tasarım çalışması finans ekranlarına dokunmayacak mı? Fatura eşleştirme yalnız ZTO modalında, plan onayı yalnız MUI'de; cevap 8.11 ve 9.6'nın kapsamını belirler.
- ZTO finans menüsündeki pasif 'Tüm Planlar' ve 'Ödeme Onay': gizlensin mi, MUI Ödeme Planı ekranına mı yönlensin, yoksa Faz 12.4 yazılsın mı?
- Müşteri dövizli navlun faturası kesip TL tahsilat yapıyor mu? Yapıyorsa çapraz kurlu tahsilat ve eşleştirme (8.13) gerekir.
- 'Ödeme faturayla eşleşir' ifadesinden müşteri faturanın 'ödendi' olarak kapanmasını ve yaşlandırmanın buna göre değişmesini mi bekliyor? Bugünkü eşleştirme bilgi amaçlıdır.
- Kiracı hangi abonelik planında açılacak? Tohum plan 25 araç / ayda 200 sefer sınırlı; 75 araç için sınırlar ne olacak?

## Denetçi notları

YÖNTEM: Yalnız kod okundu; mvn/npm/docker çalıştırılmadı, ekranlar tarayıcıda denenmedi, üretim yapılandırması görülmedi. Her alt iddiada en az bir kanıt dosyası açılıp okundu.

SONUÇ: Önceki denetçinin 19 alt iddiasının durumu çürütülemedi; hiçbir durum değişmedi (corrections boş). Kanıt olarak verilen dosya ve metotların tümü var ve söyleneni yapıyor. Düzeltilen/eklenen içerik:
1) 8.11 — 'otomatik öneri (en eski faturadan) yok' tespiti eksikti: ZTO modalında 'Tümünü seç' açık faturaları vade sırasıyla (open-invoices sorgusu due_date asc) tutar bitene kadar dolduruyor (allocationLogic.selectAll/autoFill). Eksik olan MUI ekranı ve faturanın 'ödendi' olarak kapanmaması.
2) 8.7 — web'de imzalı belge hiç yüklenemez değil: sefer detayındaki genel 'Dosyalar' bölümünden elle yüklenebilir; ama zorunlu değil ve POD ile ilişkili değil.
3) 8.14 (YENİ, EKSIK) — sefer açıldıktan sonra düzenlenemiyor: shipment paketinde create, status ve international dışında güncelleme ucu, yük (cargo) ucu yok; arayüz tek yük satırı alıyor. Fatura tutarı ve irsaliye/CMR içeriği bu değişmez veriden üretiliyor. Önceki denetim bunu yalnız 8.8'in içinde 'fiyat güncelleme ucu yok' diye geçmişti; zincirin tamamını etkilediği için ayrı kalem.
4) 8.8 — ek eksikler: vade sözleşmedeki paymentTermDays'ten gelmiyor (+30 gün sabit varsayılan); faturalanmayı bekleyen seferler / navlun faturası listesi ekranı bulunamadı.
5) 9.1 — takvim yalnız payment_plan kayıtlarını içeriyor; verilen çek vadeleri ve kredi taksitleri görünmüyor.
6) 9.4 — effort S yerine M: finans motoruna (PaymentPlanService.pay -> uyarı kapısı) dokunuyor, iki diyalog + IT gerekiyor.
7) 8.3 — açılır liste müşteriye göre süzülmüyor; teklif satırındaki güzergâh ile seferin güzergâhı arasında tutarlılık denetimi yok; teklif geçerlilik tarihi sefer açarken denetlenmiyor.

ÖNCEKİ DENETİMDE HİÇ GEÇMEYEN RİSK — ABONELİK PLANI SINIRI: ShipmentService.create() her sefer açılışında planLimits.require(SHIPMENTS_MONTH) çağırıyor; FleetRegistryService araç eklerken VEHICLES sınırını denetliyor. admin/V4__create_saas_billing.sql'deki tek tohum plan 'DENEME': 10 kullanıcı, 25 araç, ayda 200 sefer. 75 araçlı müşteri bu planda kalırsa 26. araçta ve ayın 201. seferinde PLAN_LIMIT_EXCEEDED (409) alır. Kod işi değil, devreye alma işi: yönetim konsolundan (PlansConsolePage) uygun sınırlarla plan tanımlanıp kiracıya atanmalı. Kiracının hangi planda olduğu koddan doğrulanamaz.

MİMARİ GÖZLEMLER
- SettlementService'te iki giriş: createByUser (kimlik kuralı, fon kilidi, eşleştirme, uyarı) ve create (plan ödemesi, araç gideri, sürücü avansı, şirketler arası virman). Uyarı ve eşleştirme yalnız ilkinde. Sonuç: plan yolunda uyarı yok, doğrudan yolda onay yok — iki kontrol birbirini tamamlamıyor.
- Tahsilat/ödeme, fatura kesme ve iptal işlemleri tek @Transactional içinde LedgerService + FundLedgerService ile yazılıyor; source_type/source_id tekilliği ve ters kayıt deseni tutarlı.
- freight_invoice sefere 1:1 (shipment_id NOT NULL + kısmi tekil indeks). Dönemsel fatura şema değişikliği ister ve SettlementQueryRepository, EDocumentService, raporlardaki join'lere dokunur.
- E-belge iskeleti hazır (EDocumentService, UblWriter, EDocumentStatusJob, InvoiceCancelGuard, CompanyEDocumentSettings); gerçek sağlayıcı yok. Mock sağlayıcı @Profile("!prod") + özellik koşullu; üretimde UnconfiguredEDocumentProvider 409 döner.
- Posta altyapısının üç gerçeklemesinde de ek dosya yok; admin.mail_event kiracı şemasında değil.
- Sefer durum makinesi elle ilerliyor (QUOTED -> PLANNED -> LOADED -> IN_TRANSIT -> POD -> DELIVERED -> fatura -> kapanış); müşteriye anlatılan beş adımın her biri birden çok tıklama ve ekran.

YENİDEN KULLANILABİLECEKLER: QuoteLine alanları + ShipmentService.create -> 'sefere dönüştür'; DeliveryNotifier deseni + Contact.email -> teklif e-postası; ShipmentTrackingLink deseni -> süreli PDF bağlantısı; useSettlementCheck + SettlementNotice -> plan onay/ödeme diyaloğu; allocationLogic.ts -> MUI eşleştirme; heatmap ucu -> takvim görünümü; DocumentNumberService -> şirket bazlı e-belge serisi; PricingService -> sefer yeniden fiyatlama.

MÜŞTERİYE SÖYLENEN CÜMLELERLE KOD ARASINDAKİ FARKLAR (özet): 'teklif e-postayla gider' — gitmiyor; 'tek tıkla sefere döner' — dönmüyor; 'irsaliye / navlun faturası' — yasal belge değil ve ekran bunu yazıyor; 'ödemeler onaya gider / fazla ödeme uyarısı' — onay yalnız plan yolunda, uyarı yalnız doğrudan yolda; 'teslim imza ve fotoğrafla' — yalnız sürücü uygulamasında ve fotoğraf isteğe bağlı.

KABA TOPLAM (bu birim): 8.2 M, 8.3 M, 8.14 M, 8.7 M, 8.8 L, 8.6+8.9 L (ortak; XL riski), 8.11 M (ZTO kullanılacaksa S), 8.13 M (koşullu), 9.1+9.2 M (ortak ayar), 9.3 S, 9.4+9.5 M (ortak), 9.6 S (gizle) ya da L (12.4).
