# Ek 8 — Madde 11: ztofabrika.com ↔ zto-tms.com eşleşmesi

> Ham doğrulama kaydı (2026-11-19). İki geçişli incelemeden çıkmıştır: ilk denetçi kodu okuyup bulgu yazdı, ikinci denetçi her bulguyu çürütmeye çalıştı. Metinlerdeki "önceki denetçi" ifadesi ilk geçişi kasteder. Ekranlar tarayıcıda denenmedi, test çalıştırılmadı. Özet ve plan için: [03_MUSTERI_TALEPLERI.md](../03_MUSTERI_TALEPLERI.md), [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md).

Büyüklük: S = 1 güne kadar, M = birkaç gün, L = 1–2 hafta, XL = daha büyük. Yollar depo köküne göredir.

## Özet tablo

| No | Durum | Büyüklük | Alt iddia |
|---|---|---|---|
| 11.1 | EKSİK | L | ZTO Fabrika'da sevk aracı kaydı açılınca taşıma talebi makineler arası bir API ile zto-tms'e ulaşır (dış sistemden talep kabul eden uç). |
| 11.2 | EKSİK | L | Gelen taşıma talebi nakliyecinin ekranına düşer (gelen kutusu) ve operasyon kullanıcısı kabul edince sefere dönüşür. |
| 11.3 | EKSİK | L | Partner sistem tanımı, kiracı/cari/şirket eşlemesi ve makineler arası kimlik doğrulama (API anahtarı ya da client credentials) mevcut. |
| 11.4 | EKSİK | S | Sefer bir dış sistem referansı (external_ref) taşıyabilir ve aynı talep iki kez gelirse ikinci sefer üretilmez. |
| 11.5 | KISMİ | M | zto-tms'in atadığı plaka, dorse ve sürücü fabrikanın sevk kaydına yazılır. |
| 11.6 | EKSİK | L | TMS'te giden olay kuyruğu (transactional outbox), imzalı webhook göndericisi, yeniden deneme ve izleme altyapısı var. |
| 11.7 | KISMİ | M | ZTO Fabrika aracın konumunu kendi ekranından izler (TMS konumu partnere sunar). |
| 11.8 | EKSİK | M | ZTO Fabrika tahmini varış zamanını (ETA) izler. |
| 11.9 | KISMİ | S | Yola çıkış ve teslim durumu ZTO Fabrika'da anında görünür. |
| 11.10 | KISMİ | M | Teslim belgesi (POD: teslim alan, imza, fotoğraf) ZTO Fabrika'da görünür. |
| 11.11 | EKSİK | M | Talep fabrikada güncellenir ya da iptal edilirse TMS'teki sefer buna göre güncellenir/iptal edilir. |
| 11.12 | EKSİK | M | Üç uygulama (ZTO Fabrika, ZTO TMS, ZTO-Hal) TMS'te tek ortak entegrasyon katmanı üzerinden haberleşir; TMS teslimi ZTO-Hal'e de bildirir. |
| 11.13 | EKSİK | XL | ZTO Fabrika tarafı bugün zto-tms'e taşıma talebi gönderebilir ve zto-tms'ten atama/durum/POD/konum alabilir. |
| 11.14 | KISMİ | S | Mevcut sefer servisleri kullanıcısız (makine jetonlu ya da zamanlanmış) çağrıda doğru kapsam, denetim izi ve plan sınırıyla çalışır (entegrasyonun servis katmanı önkoşulu). |

## Ayrıntı

### 11.1 — ZTO Fabrika'da sevk aracı kaydı açılınca taşıma talebi makineler arası bir API ile zto-tms'e ulaşır (dış sistemden talep kabul eden uç).

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Dış sistemden taşıma talebi kabul eden uç, DTO ya da tablo yok; başka ad altında da bulunamadı (CRM teklif/fırsat tabloları iç satış sürecidir, makine girişi yok). Planlanan PUT /api/v1/integrations/zto/transport-requests/{externalRef} yalnız belgede.

**Yapılacak:** TMS tarafı, sırayla: (1) Tenant migration: partner_transport_request (id, partner_id, external_ref, request_version, record_type, status RECEIVED/ACCEPTED/REJECTED/CANCELLED, payload JSONB, shipment_id UNIQUE FK, reject_reason, received_at, decided_by/at, UNIQUE(partner_id, external_ref)) + partner_idempotency (partner_id, key, request_hash, response). MX9'daki zto_ öneki yerine partner-nötr ad (ZTO-Hal de aynı kutuyu kullanacak). (2) Yeni paket integration/partner: PartnerRequestService (upsert, requestVersion denetimi, iptal) ve PartnerApiController: PUT/GET /api/v1/integrations/partner/transport-requests/{externalRef}, POST .../cancel, GET liste (updatedSince). (3) SecurityConfig, TenantFilter.shouldNotFilter ve AuthRateLimitFilter.group içine /api/v1/integrations/** yolu (bkz. 11.3). (4) Sözleşme (OpenAPI + altın JSON) ve Testcontainers IT: aynı externalRef iki sefer üretmez. Yeniden kullanılacak: ApiErrorWriter/BusinessException hata gövdesi; Idempotency-Key deseni (finance/web/AccountLedgerController, FundTransferController, FinanceController); driver_client_op 'insert ... on conflict do nothing' tekilleştirme deseni (DriverAppService.claim); CsvRows.plate plaka normalizasyonu.

**Bağımlılık:** 11.3 (partner tanımı + makine kimlik doğrulaması), 11.14 (kullanıcısız çağrının servis katmanından geçişi); ZTO Fabrika tarafında giden kuyruk (11.13)

**Kanıt:**
- BE/identity/security/SecurityConfig.java — securityFilterChain: oturumsuz yollar yalnız auth, GET /api/v1/public/tracking/**, POST /api/v1/webhooks/**; /api/v1/integrations/** yok (dosya okundu)
- BE/integration/web/IntegrationController.java — @RequestMapping("/api/v1/integration"): e-belge, CSV içe aktarım, GPS, banka, mesafe; tüm uçlar @PreAuthorize ile kullanıcı izni ister (dosyanın tamamı okundu)
- Backend src/main genelinde Grep (external_ref|externalRef|source_system|transport_request|partner|outbox|client_credentials|api_key|X-Api-Key, büyük/küçük harf duyarsız): yalnız BulkMailClient/MailConfig/application.yml içindeki e-posta sağlayıcı anahtarı eşleşti

### 11.2 — Gelen taşıma talebi nakliyecinin ekranına düşer (gelen kutusu) ve operasyon kullanıcısı kabul edince sefere dönüşür.

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Ayrı bir taşıma talebi varlığı, talep kutusu ekranı, kabul/red akışı yok. Ayrıca sistemde uygulama içi bildirim ve anlık itme (SSE/WebSocket) altyapısı hiç yok; 'ekrana düşer' ancak periyodik sorgulanan rozet ya da e-posta ile karşılanabilir. Önceki denetçi bu ikinci eksikliği belirtmemişti.

**Yapılacak:** (1) İç uçlar: GET /api/v1/integration/partner-requests?status=, GET /count (rozet), POST /{id}/accept {branchId, tariffId?, manualNet?}, POST /{id}/reject {reason}; izin SHIPMENT_VIEW / SHIPMENT_DISPATCH. Kabul, payload'dan CreateShipmentRequest kurup ShipmentService.create çağırır (shipperName/Address, consigneeName/Address, origin, destination, plannedPickup/Delivery, cargo[], manualNet+currency alanları hazır); partner.auto_accept açıksa otomatik. (2) React: pages/operations altında 'Gelen Talepler' sayfası (liste + ayrıntı + kabul/red diyaloğu), OperationsLayout menü öğesi, React Query refetchInterval ile okunmamış sayısı rozeti (30–60 sn). (3) Yeni talepte e-posta: NotificationTopic'e yeni konu + InstantMail. (4) Taşınamayan alanlar (parti no, konteyner, soğutma derecesi, koordinat) için shipment.external_meta JSONB (11.4). (5) Plan sınırı aşımında talep kutuda bekler, hata partnere 409 olarak dönmez (kabul anında kullanıcıya gösterilir).

**Bağımlılık:** 11.1; ürün kararı: otomatik kabul mü, onaylı kutu mu (MX9 A-S2 önerisi: kutu + ortak bazında otomatik kabul); tasarım planlaması (kullanıcı kararı 2: ön yüz için ayrı tasarım seçimi)

**Kanıt:**
- MIG/tenant/V7__create_shipment.sql — shipment doğrudan sefer; sipariş/talep tablosu yok; tek ön nesne quote_line_id (CRM teklifi)
- BE/shipment/service/ShipmentService.java — create(CreateShipmentRequest): plan sınırı (SHIPMENTS_MONTH) + fiyatlama + ilk etap + QUOTED olayı; yalnız ShipmentController.create (oturumlu, SHIPMENT_DISPATCH) çağırır
- FE/pages/operations/ (BoardPage, ShipmentsPage, ShipmentDetailPage, LegsSection, DriverExpenseReviewPage, ProfitPage) ve pages/integrations/ (Bank, Distances, EDocuments, Gps, Imports) — gelen talep ekranı yok (klasör listesi alındı)

### 11.3 — Partner sistem tanımı, kiracı/cari/şirket eşlemesi ve makineler arası kimlik doğrulama (API anahtarı ya da client credentials) mevcut.

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Partner kaydı, istemci kimliği, jeton ucu, kapsam (scope) denetimi, sır döndürme ve yönetim ekranı yok. Plan yalnız ZTO Fabrika'ya göre adlandırılmış; sistem türü/rol alanı yok. Kiracı eşlemesi (bir fabrika ↔ çok nakliyeci, bir nakliyeci ↔ çok fabrika; kiracı çifti başına bir partner satırı) yalnız belgede.

**Yapılacak:** (1) Admin migration (bugün sıradaki boş numara V9): integration_client (client_id UNIQUE, tenant_id, partner_id, secret_hash, secret_next_hash, secret_next_expires_at, scopes, status, last_used_at). (2) Tenant migration: partner_system (id, code UNIQUE, system_kind ZTO_FABRIKA/ZTO_HAL/OTHER, role SHIPPER/CONSIGNEE, name, account_id FK account, company_id + default_branch_id bileşik FK, partner_tax_number, partner_tenant_ref, status, auto_accept, auto_load, share_driver_identity, share_positions, webhook_url, webhook_secret_enc, webhook_secret_next_enc, webhook_enabled) + partner_workplace; izin INTEGRATION_PARTNER_MANAGE tohumu. (3) POST /api/v1/integrations/oauth/token (client_credentials → 15 dk JWT; tenant + partner + scope claim); TokenService'e TYPE_INTEGRATION ve issueIntegrationToken; JwtPrincipalConverter'a kullanıcısız makine kimliği (partner durumu her istekte veritabanından okunur, iptal anında etkili olur); TenantFilter.shouldNotFilter ve SecurityConfig'e jeton ucu istisnası; AuthRateLimitFilter'a integration-token (IP) ve integration (client_id) grupları. (4) GET /ping (şirket unvanı/VKN). (5) İç uçlar /api/v1/integration/partners (CRUD, credentials üret/döndür/iptal, webhook adresi + sır döndür + test). (6) React: 'Partner Sistemler' ekranı; Madde 5'teki takip sağlayıcı ayarlarıyla aynı 'Entegrasyon ayarları' alanında; sır yalnız bir kez gösterilir. Yeniden kullanılacak: saas_revoked_token deseni (admin V6), Encryptors.delux/BCrypt, CompanyResolver, BranchScopeService.

**Bağımlılık:** Y7 kararı alınmış. 11.14 ile birlikte tasarlanmalı (makine kimliğinin kapsamı).

**Kanıt:**
- MIG/admin/ — V1..V8 (Glob ile listelendi); integration_client yok
- MIG/tenant/ — V1..V41; partner/zto_partner tablosu yok
- BE/identity/security/JwtPrincipalConverter.java — convert(): yalnız TYPE_SAAS ve TYPE_TENANT; tenantAuthentication() kullanıcıyı app_user'dan okur ve tokenVersion ister; makine jetonu 'Geçersiz token' ile reddedilir

### 11.4 — Sefer bir dış sistem referansı (external_ref) taşıyabilir ve aynı talep iki kez gelirse ikinci sefer üretilmez.

**Durum:** EKSİK · **Büyüklük:** S

**Eksik / çekince:** Seferde dış referans kolonu ve tekillik kısıtı yok; liste/detayda 'kaynak: ZTO Fabrika' gösterimi yok. Elle açılan seferde aynı sevk aracının iki kez girilmesini engelleyen hiçbir şey yok.

**Yapılacak:** (1) Talep tablosunda UNIQUE(partner_id, external_ref) + shipment_id UNIQUE (11.1). (2) shipment'a external_meta JSONB NULL; partner bağı için shipment_partner_link (shipment_id, partner_id, role, external_ref; UNIQUE(partner_id, external_ref)) — bir sefer hem gönderici fabrikaya hem alıcı hale bağlanabilsin (11.12). (3) ShipmentViews/ShipmentDtos'a kaynak partner ve dış referans; ShipmentsPage filtresi ve arama (dış referansla bulma), ShipmentDetailPage rozeti. externalRef biçimi: Fabrika'nın Hal'e bugün gönderdiği 'ZTF:{db}:{truckId}' ile MX9'un önerdiği 'ZTF:{db}:ST:{id}' farklı; üç tarafta tek biçim seçilmeli.

**Bağımlılık:** 11.1, 11.3

**Kanıt:**
- MIG/tenant/V7__create_shipment.sql satır 6–36 — shipment kolonları: external_ref/source_system/partner yok; serbest metin için yalnız notes VARCHAR(1000)
- Tenant migration'larında Grep ('ALTER TABLE shipment', shipment_leg): shipment_leg'e yalnız V39'da transport_mode eklenmiş; shipment'a dış referans ekleyen migration yok
- MIG/tenant/V10__create_integration.sql — external_key yalnız import_row ve bank_statement_line'da

### 11.5 — zto-tms'in atadığı plaka, dorse ve sürücü fabrikanın sevk kaydına yazılır.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** TMS içi atama uçtan uca çalışıyor; atamanın partnere iletilmesi (yapılandırılmış olay + gönderim) yok. Ek eksikler: (a) taşeron etabında plaka/sürücü hiç tutulmuyor; (b) atama yalnız QUOTED/PLANNED'da değişir — yüklendikten sonra arıza/aktarma nedeniyle araç ya da sürücü değişimi TMS'te yapılamaz, dolayısıyla fabrikaya düzeltilmiş plaka da gidemez; (c) dorse zorunlu değil, sürücü telefonu boş olabilir; (d) sefer çok etaplı olabilir, fabrikanın sevk aracı kaydında tek plaka alanı var — hangi etabın yazılacağı tanımsız; (e) sürücü TCKN/uyruk yok.

**Yapılacak:** (1) DispatchService.assign içinde, sefer partnere bağlıysa aynı işlemde outbox'a 'transport_request.assignment_changed' (legs: seq, vehicle{plate,kind,brand}, trailer{plate}, driver{fullName,phone}, subcontractor{title,taxNumber}); partnere yazılacak 'ana etap' kuralı (yükleme noktasından çıkan ilk karayolu etabı). (2) GET /integrations/partner/transport-requests/{externalRef} yanıtında assignment bloğu. (3) shipment_leg'e carrier_plate, carrier_trailer_plate, carrier_driver_name, carrier_driver_phone + LegsSection'da alanlar. (4) Yüklendikten sonra kaynak değişimi için ayrı 'araç/sürücü değiştir' işlemi (gerekçeli, çakışma denetimli, olay üretir) — denetim raporundaki canlı engeli 3 ile ortak. (5) İsteğe bağlı (Z39): driver.national_id_enc, nationality; yalnız partner.share_driver_identity açıkken. (6) partner_vehicle (Z38) ve GET /vehicles — ilk sürümde ertelenebilir.

**Bağımlılık:** 11.6 (outbox); Madde 1/10'daki kalıcı araç–sürücü eşlemesi atamayı hızlandırır ama önkoşul değil

**Kanıt:**
- BE/shipment/service/DispatchService.java — assign(): araç+sürücü zorunlu, dorse isteğe bağlı (assignOwnFleet) ya da taşeron (assignCarrier: yalnız carrier_account_id + maliyet); shipment_event'e yalnız 'Etap N atandı' metinli NOTE; dış bildirim yok. EDITABLE = {QUOTED, PLANNED}: lockEditable başka durumda 409 SHIPMENT_NOT_EDITABLE
- BE/shipment/web/ShipmentController.java — POST /api/v1/shipment/legs/{id}/assign, GET /legs/{id}/candidates
- FE/pages/operations/LegsSection.tsx satır 41, 88, 146 — candidates ve assign uçlarını çağırıyor

### 11.6 — TMS'te giden olay kuyruğu (transactional outbox), imzalı webhook göndericisi, yeniden deneme ve izleme altyapısı var.

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Outbox tablosu, gönderici iş, geri çekilme, DEAD durumu, izleme ekranı ve sıralı olay akışı ucu yok. Mevcut webhook altyapısı yalnız gelen yönde ve tek sağlayıcıya özel. Zamanlayıcı varsayılan tek iş parçacığında; dağıtık kilit kütüphanesi yok. 'Anında' sözcüğü için ek not: yalnız zamanlanmış sorgulamayla gönderim, gecikmeyi sorgu aralığı kadar yapar.

**Yapılacak:** (1) Tenant migration: integration_outbox (id UUID = webhook-id, partner_id, event_type, aggregate_type, aggregate_id, event_version, payload JSONB, status PENDING/SENDING/SENT/DEAD, attempts, next_attempt_at, last_http_status, last_error, created_at, sent_at; indeks (status, next_attempt_at), (partner_id, created_at)). (2) PartnerEventPublisher.publish(shipment, type, data): iş kaydıyla aynı işlemde satır yazar; sefer başına artan eventVersion; sefer birden çok partnere bağlıysa role göre her partnere ayrı satır. (3) 'Anında' için: işlem commit olunca (AFTER_COMMIT, ayrı yürütücü) ilk gönderim hemen denenir; başarısızlar için IntegrationOutboxDispatcher (@Scheduled 30–60 sn + TenantJobs.forEachActiveTenant, SELECT ... FOR UPDATE SKIP LOCKED) devralır. RestClient POST, WebhookSignature.signatureOf imzası (döndürmede iki imza), 10 sn zaman aşımı, 1 dk→6 sa geri çekilme, 12 denemede DEAD, 410'da webhook kapatma. (4) GET /integrations/partner/events?after= (kaçan olayları çekme). (5) İç uçlar GET /integration/outbox, POST /{id}/retry + React izleme ekranı. (6) spring.task.scheduling.pool.size ve dış çağrılar için ayrı yürütücü; SKIP LOCKED tek başına çift gönderimi önler, ShedLock yalnız çok örnekli kurulum planlanıyorsa. WebhookSignature'ı notification.mail'den common pakete taşı.

**Bağımlılık:** 11.3 (partner.webhook_url ve sır); üretim sunucusundan partner adreslerine giden HTTPS'in açık olması (denetim raporu sunucuda giden posta engelinden söz ediyor; HTTPS çıkışı koddan doğrulanamaz)

**Kanıt:**
- BE/notification/mail/WebhookSignature.java — verify() (5 dk tolerans, çoklu imza) ve signatureOf() ('Testlerde ve gelecekte gönderen tarafta kullanılır'); sınıf public, paket notification.mail
- BE/notification/mail/BulkMailWebhookController.java — yalnız GELEN webhook (POST /api/v1/webhooks/bulkmail), tek global sır (app.mail.bulkmail.webhook-secret), kiracı bağlamı yok, sır yoksa 404
- BE/identity/service/BulkMailClient.java satır 24, 122–142 — giden HTTP: Idempotency-Key + 429/5xx için en çok iki yeniden deneme, istek iş parçacığında (kalıcı kuyruk değil)

### 11.7 — ZTO Fabrika aracın konumunu kendi ekranından izler (TMS konumu partnere sunar).

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Var olan kısım yalnız TMS içi: konum saklama ve oturumlu kullanıcıya son konum. Partnere dönük kısım tümüyle yok: makine jetonlu konum/iz ucu yok, herkese açık takip bağlantısı konumu vermiyor. Gerçek takip sağlayıcısı bağlı değil; konum yalnız elle POST ya da sürücü PWA'sı açıkken gelir. İz sorgusu yok. Taşeron etabında araç kaydı olmadığı için konum hiç oluşmaz. Paylaşım bayrağı/rıza kaydı yok.

**Yapılacak:** (1) GET /integrations/partner/transport-requests/{externalRef}/positions?since=&limit= (scope positions.read): last + track (en çok 500 nokta, 7 gün) + destination; yalnız partner.share_positions açıkken ve sefer LOADED/IN_TRANSIT iken; yalnız o seferin etabına atanmış aracın, etap zaman aralığındaki konumları. (2) VehiclePositionRepository'ye araç + zaman aralığı sorgusu. (3) Paylaşım için denetim kaydı, konum saklama süresi ve temizleme işi (KVKK). (4) Harita Fabrika ekranında çizilir; TMS'in kendi haritası bu madde için önkoşul değil.

**Bağımlılık:** Madde 5 (takip sağlayıcı bağlantısı, araçta cihaz markası + seri no) — gerçek konum akışı olmadan uç boş ya da bayat veri döner; 11.3

**Kanıt:**
- MIG/tenant/V10__create_integration.sql satır 80–114 — vehicle_position (vehicle_id, recorded_at, lat, lng, speed), geofence, geofence_event
- BE/integration/service/GpsService.java — ingest(): plakayla eşler, saklar, geofence giriş/çıkışını sefer zaman çizelgesine NOTE olarak yazar
- BE/integration/web/IntegrationController.java satır 265–312 — POST /gps/positions (FLEET_EDIT, oturumlu), GET /gps/positions, GET /gps/shipments/{id} (yalnız araç başına son konum)

### 11.8 — ZTO Fabrika tahmini varış zamanını (ETA) izler.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** ETA hesaplayan kod, varış koordinatı, rota sağlayıcısı yok. Bugün partnere verilebilecek tek değer planlanan teslim tarihi.

**Yapılacak:** (1) shipment'a dest_lat, dest_lng, origin_lat, origin_lng; partner talebindeki koordinat buraya yazılır, elle seferde adres/geofence'ten seçilir. (2) İlk adım (ucuz): varış noktası için otomatik geofence + mevcut GpsService.detectEvents ile 'varış bölgesine girdi' olayı → outbox 'transport_request.arriving'. (3) EtaService: son konum + varış koordinatı → kalan mesafe (büyük daire × yol katsayısı) ve route_distance.minutes/ortalama hız oranıyla etaAt; sonra rota sağlayıcısı (OSRM/Google/HERE) DistanceProvider benzeri port arkasında. (4) shipment'a eta_at, eta_updated_at; konum alımında aktif seferin ETA'sı güncellenir. (5) ETA 15 dk'dan sık olmamak üzere değişince outbox 'transport_request.eta_changed'; positions yanıtında etaAt. (6) ShipmentDetailPage'de ETA. Kaba hesap için M; rota sağlayıcısı eklenirse L.

**Bağımlılık:** 11.7 ve Madde 5 (gerçek konum akışı); rota sağlayıcısı seçimi (ürün kararı)

**Kanıt:**
- Backend src/main + frontend src Grep (/beta/b|etaAt|estimatedArrival|'tahmini var', büyük/küçük harf duyarsız): eşleşme yok
- BE/shipment/service/ShipmentService.java satır 149–155 — DistanceProvider yalnız fiyatlama mesafesi için (Route::distanceKm); minutes kullanılmıyor
- MIG/tenant/V10__create_integration.sql satır 135–147 — route_distance elle doldurulan tablo (origin, destination, distance_km, minutes)

### 11.9 — Yola çıkış ve teslim durumu ZTO Fabrika'da anında görünür.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Olaylar TMS'te tek noktada üretiliyor ve müşteri kişisine e-posta + takip bağlantısı olarak gidiyor; fabrikanın sevk kaydına yazacak makine bildirimi yok. 'ZTO Fabrika'da anında görünür' bugün karşılanmıyor; yalnız fabrikadaki bir kişinin e-posta alması düzeyinde.

**Yapılacak:** (1) ShipmentService.move() içinde sefer partnere bağlıysa outbox'a 'transport_request.status_changed' {from,to,at,message} (IN_TRANSIT → Fabrika DepartureDate; DELIVERED → DeliveryStatus='Teslim Edildi'; CANCELLED → 'İptal'); fatura/kapanış geçişleri partnere gönderilmez. (2) GET transport-requests/{externalRef} yanıtında shipment.status + eventVersion. (3) Kod yazmadan ara çözüm: fabrika carisinin ilgili kişisine yola çıkış/teslim bildirimi işaretlenir (V19, V20); e-posta + takip bağlantısı bugün çalışır.

**Bağımlılık:** 11.6 (outbox); 11.4

**Kanıt:**
- BE/shipment/service/ShipmentService.java — TRANSITIONS (LOADED→IN_TRANSIT, IN_TRANSIT→DELIVERED; POD yoksa 409 POD_REQUIRED), move(): shipment_event STATUS + denetim kaydı; IN_TRANSIT/DELIVERED'da deliveryNotifier.prepare
- BE/shipment/service/DeliveryNotifier.java — yalnız müşteri carisinin notify_departures/notify_deliveries işaretli kişilerine takip bağlantılı e-posta; işaretli kişi yoksa hiçbir şey yapmaz
- BE/driverapp/service/DriverAppService.java recordEvent()/deliver() — sürücü PWA'sı LOADED, IN_TRANSIT ve DELIVERED geçişlerini aynı changeStatus yolundan yapar

### 11.10 — Teslim belgesi (POD: teslim alan, imza, fotoğraf) ZTO Fabrika'da görünür.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** POD kaydı, imza ve fotoğraf TMS'te tutuluyor; partnerin POD verisini ve dosyalarını alabileceği uç ve 'pod_recorded' olayı yok. İmza/fotoğraf POD kaydına bağlı değil: yalnız dosya adındaki önekle ('imza-', 'teslim-foto-') ayırt ediliyor; partnere hangi dosyaların POD olduğu güvenilir biçimde süzülemez. Teslim tutanağı PDF'i yok. Ofis ekranından POD girilirse imza/fotoğraf zorunlu değil. POD kaydı ile DELIVERED geçişi ofis akışında iki ayrı adım.

**Yapılacak:** (1) stored_file'a tür/etiket (POD_SIGNATURE, POD_PHOTO) ya da proof_of_delivery'ye signature_file_id, photo_file_id; DriverAppService.storeImage bunu doldurur. (2) savePod ve DriverAppService.deliver sonrasında outbox 'transport_request.pod_recorded' {recipientName, deliveredAt, lat, lng, note, files[{id,name,contentType}]}. (3) GET /integrations/partner/transport-requests/{externalRef}/pod ve /pod/files/{fileId} (dosya yalnız o partnerin seferine ait POD dosyasıysa). (4) GET .../documents ve /documents/{id}/pdf (ShipmentDocumentService.pdf yeniden kullanılır). (5) İsteğe bağlı: ShipmentPdf'e imza görüntüsü gömülü teslim tutanağı. (6) KVKK: teslim alan adı ve imza partner bayrağıyla paylaşılır.

**Bağımlılık:** 11.6, 11.3; sürücü PWA'sının sahada kullanılması (imza/fotoğraf oradan geliyor)

**Kanıt:**
- MIG/tenant/V7__create_shipment.sql satır 96–109 — proof_of_delivery (recipient_name, delivered_at, lat, lng, note); dosya bağı kolonu yok
- BE/shipment/service/ShipmentDocumentService.java — savePod(): yalnız LOADED/IN_TRANSIT; durumu değiştirmez; pdf(): CMR/irsaliye
- BE/driverapp/service/DriverAppService.java deliver()/storeImage() — imza zorunlu, fotoğraf isteğe bağlı; dosyalar files.storeSubmitted('SHIPMENT', shipmentId, 'imza-xxxx.png' / 'teslim-foto-xxxx.jpg') ile genel sefer dosyası olarak saklanır

### 11.11 — Talep fabrikada güncellenir ya da iptal edilirse TMS'teki sefer buna göre güncellenir/iptal edilir.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** Dış tetik hiç yok ve sefer alanlarını güncelleyen servis metodu TMS içinde bile yok; fabrikadaki düzenleme sefere yansıtılamaz (iptal edip yeniden açmak gerekir). Var olan tek parça, kullanıcının elle yaptığı iptal geçişidir; bu bir yapı taşıdır, iddianın bir kısmını karşılamaz. Bu yüzden durum KISMI'dan EKSIK'e çekildi.

**Yapılacak:** (1) ShipmentService.updatePlan(id, request): planned_pickup/delivery, yük satırları, adresler, not — LOADED öncesi serbest, sonrası 409 TRANSPORT_REQUEST_LOCKED; etap tarihleri ve atama çakışması yeniden denetlenir; fiyat yeniden hesaplanır ya da korunur (karar). PUT /api/v1/shipment/shipments/{id} + ShipmentDetailPage düzenleme formu (denetim raporundaki canlı engeli 3'ü de kapatır). (2) Partner PUT upsert'i kabul edilmiş talepte bu metodu çağırır; requestVersion küçükse 409 STALE_REQUEST_VERSION. (3) Partner cancel ucu → changeStatus(CANCELLED); IN_TRANSIT ve sonrası 409 CANCEL_NOT_ALLOWED; COST_POSTED durumunda talep 'iptal istendi' olarak kutuya düşer. (4) İsteğe bağlı: loading-completed ucu (fabrikada tartım bitti → olay + partner.auto_load ise PLANNED→LOADED, plaka uyuşmazlığında 409).

**Bağımlılık:** 11.1, 11.2

**Kanıt:**
- BE/shipment/web/ShipmentController.java — sefer için yalnız POST /status ve PUT /international; tarih, adres, yük, fiyat güncelleme ucu yok (dosyanın tamamı okundu)
- BE/shipment/domain/Shipment.java — değiştirici metotlar yalnız updateInternational, fillDistance, moveTo
- BE/shipment/service/ShipmentService.java — TRANSITIONS: QUOTED/PLANNED/LOADED → CANCELLED (yalnız oturumlu kullanıcı tetikler); IN_TRANSIT'ten iptal yok; cariye işlenmiş taşeron gideri varsa 409 COST_POSTED

### 11.12 — Üç uygulama (ZTO Fabrika, ZTO TMS, ZTO-Hal) TMS'te tek ortak entegrasyon katmanı üzerinden haberleşir; TMS teslimi ZTO-Hal'e de bildirir.

**Durum:** EKSİK · **Büyüklük:** M

**Eksik / çekince:** TMS'te partner-nötr bir katman yok; mevcut plan tek partner türü varsayıyor. Hal'in TMS'ten ne beklediği ve TMS'e ne göndereceği tanımlı değil. Fabrika sevk aracını (plaka dahil) zaten doğrudan Hal'e itiyor; TMS plakayı Fabrika'ya yazarsa bu bilgi mevcut Fabrika→Hal itmesiyle Hal'e ulaşabilir — TMS↔Hal doğrudan bağının hangi veriler için gerektiği (ETA, yolda, teslim onayı) netleşmeli. Üç tarafın ortak anahtarı tanımsız (Fabrika→Hal 'ZTF:{db}:{truckId}', TMS planı 'ZTF:{db}:ST:{id}').

**Yapılacak:** 11.1–11.11'deki tablo ve uçlar partner-nötr adlarla: partner_system.system_kind + role (SHIPPER = talep gönderir, CONSIGNEE = teslim alır); shipment_partner_link (shipment_id, partner_id, role, external_ref) ile bir sefer iki partnere bağlanır; outbox olayları role göre süzülür (gönderici: tüm olaylar; alıcı Hal: atama, yola çıkış, ETA, teslim). Gelen kutusu tek, olay zarfı tek (id, type, occurredAt, partner, externalRef, shipmentNumber, eventVersion, data), kimlik doğrulama tek (client credentials + HMAC). Alıcı partnerin seferle eşlenmesi: talepteki delivery.customer VKN'si → partner_system.partner_tax_number. Hal'den 'teslim alındı/boşaltıldı' için POST .../delivery-confirmed → shipment_event NOTE (POD'un yerini almaz). Sözleşme (OpenAPI + altın JSON) üç depoda ortak. Fabrika→Hal mevcut itmesi korunur; ortak anahtar Fabrika externalRef'i.

**Bağımlılık:** ZTO-Hal'in beklentilerinin tanımı (ürün sahibi); 11.3, 11.6. Efor yalnız TMS tarafındaki genelleştirme ve Hal rolü içindir; Hal deposundaki iş ayrı.

**Kanıt:**
- docs/zto-finans/analiz/matris/MX9_entegrasyon_edonusum_dil.md §A.1, §A.4, §A.11 — plan yalnız ZTO Fabrika'ya özgü (zto_partner, zto_transport_request, /api/v1/integrations/zto); Hal ↔ TMS senaryosu yok
- f:/visual studio zto/ZtoFabrika2026/ZtoFabrika/Services/ZtoHalIntegrationService.cs satır 20, 584, 594 — Fabrika → Hal doğrudan itme; externalRef 'ZTF:{databaseName}:{truckId}'; X-Factory-ApiKey başlığı; adres/anahtar ZTO_ADMIN Customers.WebUrl/FactoryApiKey
- f:/visual studio zto/ZtoFabrika2026/ZtoFabrika/Controllers/SalesProductLogisticController.cs satır 5223 — PushSalesTruckAsync çağrısı (sevk aracını Hal'e gönderme)

### 11.13 — ZTO Fabrika tarafı bugün zto-tms'e taşıma talebi gönderebilir ve zto-tms'ten atama/durum/POD/konum alabilir.

**Durum:** EKSİK · **Büyüklük:** XL

**Eksik / çekince:** Fabrika'da zto-tms'e yönelik bağlantı kaydı, giden kuyruk ya da gelen webhook ucu yok; plaka/dorse/şoför bugün elle giriliyor. Önceki denetçinin 'dışarıdan API kabul eden yapı yalnız AdminPanelApi' tespiti eksikti: depoda sorgu dizgesinde kiracı anahtarı (CustomerKey) taşıyan 42 denetleyicilik api/* katmanı da var. Bu katman kiracıyı database + anahtar ile çözme desenini gösterir; ancak anahtar URL'de gittiği ve imza/tekrar koruması olmadığı için TMS webhook'u için olduğu gibi kullanılmamalı. Bu api/* uçlarının hangi istemciye hizmet ettiği incelenmedi.

**Yapılacak:** ZTO Fabrika tarafı (ayrı iş, ayrıntılı plan sonraya bırakıldı; MX9 §A.12 özeti): (1) bağlantı tablosu + ayar ekranı + 'Bağlantıyı Sına'; (2) TransportCompany'ye TMS bağlantısı ve rozet; (3) ZT_SalesTruck (ve ZT_RecipeShipment) üzerine ExternalRef, RequestVersion, TMS durum/sefer no/olay sürümü kolonları; (4) giden kuyruk + worker (HksBildirimQueueWorker deseni), tetik: sevk aracı ekle/düzenle/sil; (5) gelen imzalı webhook ucu + inbox tekilleştirme + işleyici (atama → Plate/DorsePlate/Chauffeur*; durum → DepartureDate/DeliveryStatus; POD bağlantısı); (6) plaka normalizasyonu; (7) bağlı firmada plaka/şoför alanlarını salt okunur yapma; (8) TruckTracking haritasında TMS konumu + ETA; (9) jeton önbelleği + HMAC doğrulayıcı; (10) sözleşme testleri. TMS tarafında bu alt iddia için iş yok.

**Bağımlılık:** TMS sözleşmesinin (11.1–11.6) donması; ZTO Fabrika deposunda ayrı faz kararı

**Kanıt:**
- f:/visual studio zto/ZtoFabrika2026/ZtoFabrika/Models/ZT/SalesTruck.cs — sevk aracı varlığı: ChauffeurID (14), Plate (17), DepartureDate (22), DorsePlate (33), Location (35), SpyTruckNo (41), TransportCompanyID (51), ChauffeurNameOther (74), ChauffeurPhone (75), DeliveryStatus (92); dış referans/TMS alanı yok
- f:/visual studio zto/ZtoFabrika2026/ZtoFabrika/Controllers/SalesProductController.cs satır 1621 (GET SalesTruckAdd), 2238 (POST SalesTruckAdd); ekranlar Views/SalesProduct/SalesTruck.cshtml, SalesTruckAdd.cshtml, SalesTruckEdit.cshtml, TruckTracking.cshtml
- f:/visual studio zto/ZtoFabrika2026/ZtoFabrika/Program.cs satır 108 (HttpClient 'ZtoHal'), 116 (UyumsoftInboxWorker), 138 (yalnız çerez kimlik doğrulaması), 200 (HksBildirimQueueWorker)

### 11.14 — Mevcut sefer servisleri kullanıcısız (makine jetonlu ya da zamanlanmış) çağrıda doğru kapsam, denetim izi ve plan sınırıyla çalışır (entegrasyonun servis katmanı önkoşulu).

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Servisler kullanıcısız çağrıda teknik olarak çalışır, ancak: (a) makine çağrısı bütün iş yerlerini ve bütün carilerin seferlerini görür — partnerin yalnız kendi cari/şirketine ait seferlere erişmesini sağlayan denetim yok, her partner ucunda ayrıca yazılmalı; (b) denetim izi 'system' olur, hangi partnerin yaptığı görünmez; (c) aktif iş yeri/şirket denetimi denetleyicide kaldığı için servis doğrudan çağrılınca atlanır; (d) partner talepleri aylık sefer sınırını tüketir, sınır dolunca kabul reddedilir. Önceki denetçi bu önkoşulu ayrı ele almamıştı.

**Yapılacak:** (1) Makine kimliği için IntegrationPrincipal (partnerId, accountId, companyId, scopes); AuditConfig'te auditor = 'integration:{partnerCode}'. (2) PartnerAccessGuard: her partner ucunda sefer → shipment_partner_link eşleşmesi zorunlu; eşleşmeyen kayıt 404 (varlık sızdırılmaz). (3) scope.requireNew denetimini ShipmentService.create içine taşı ya da kabul servisinde yinele. (4) AuditService kayıtlarında partner kodu. (5) Plan: 75 araçlı müşteri için uygun plan tanımı (araç ve aylık sefer sınırı) — canlı engeli 1 ile ortak; isteğe bağlı olarak plana 'partner entegrasyonu' özelliği.

**Bağımlılık:** 11.3 (makine jetonu); canlıya geçiş planındaki plan/limit işi

**Kanıt:**
- BE/organization/BranchScopeService.java satır 45–48, 82–87 — allowedOrNull(): oturum yoksa null = tüm iş yerleri; requireVisible bu durumda hiçbir şeyi engellemez
- BE/common/audit/AuditConfig.java satır 15–18 — kullanıcı yoksa created_by/updated_by = 'system'
- BE/shipment/service/ShipmentService.java satır 138–139, 248–252 — create() plan sınırı (SHIPMENTS_MONTH) ister; lock()/get() yalnız iş yeri kapsamına bakar, cari/partner sahipliğine bakmaz

## Açık sorular

- Gelen talep doğrudan sefere mi dönüşsün, yoksa nakliyeci operasyonu kutudan kabul/red mi etsin (partner bazında otomatik kabul seçeneğiyle)? MX9 önerisi kutu + otomatik kabul bayrağı.
- Fabrika sevk aracını zaten doğrudan ZTO-Hal'e itiyor. TMS ile Hal arasında doğrudan bağ gerçekten gerekli mi, yoksa TMS → Fabrika → Hal zinciri (plaka/durum Fabrika üzerinden) yeterli mi? Doğrudan bağ gerekiyorsa Hal TMS'ten tam olarak ne bekliyor (yolda, ETA, teslim) ve TMS'e ne gönderecek (teslim alındı/boşaltıldı onayı; bu onay POD yerine geçecek mi)?
- Fabrika → Hal sevkiyatında taşıma talebini kim açar: fabrika mı, hal mi, nakliyeci elle mi? Üç tarafın ortak anahtarı hangisi olacak: Fabrika'nın bugün Hal'e gönderdiği 'ZTF:{db}:{truckId}' mi, MX9'daki 'ZTF:{db}:ST:{id}' mi?
- Bu nakliye müşterisi TMS'te kaç tüzel kişiyle (şirket) çalışacak ve fabrikaya hangi şirket fatura kesecek? Partner kaydı tek şirkete mi bağlanacak?
- İlk canlıda tek fabrika – tek nakliyeci – tek hal mi olacak, yoksa fabrika birden çok nakliyeciyle, nakliyeci birden çok fabrikayla mı çalışacak (kiracı çifti modeli baştan mı kurulmalı)?
- Navlun fiyatını kim belirler: fabrika talepte 'anlaşılan navlun' gönderir mi, yoksa TMS kendi tarifesinden mi fiyatlar? Uyuşmazlıkta hangisi geçerli?
- Fabrika plaka/şoförü kendi ekranından değiştirmek isterse ne olacak: alanlar salt okunur mu, yoksa 'istenen plaka' olarak TMS'e mi dönecek?
- Sefer yüklendikten sonra araç ya da sürücü değişirse (arıza, aktarma) TMS'te bu değişiklik yapılabilmeli ve fabrikaya yeni plaka gitmeli mi? Bugün TMS buna izin vermiyor.
- Çok etaplı ya da aktarmalı seferde fabrikanın tek plakalı sevk aracı kaydına hangi etabın aracı yazılacak?
- Taşeron araçla yapılan seferlerde fabrikaya hangi plaka/sürücü yazılacak; TMS'te taşeron plakası ve sürücüsü zorunlu alan olsun mu?
- Konum paylaşımı: fabrika (ve hal) aracın konumunu yalnız sefer yüklü/yolda iken mi görecek? Sürücü konumu için aydınlatma/açık rıza kimde? Konum geçmişi ne kadar saklanacak?
- ETA için kaba hesap (kuş uçuşu × katsayı / ortalama hız, varış bölgesine giriş olayı) ilk sürümde yeterli mi, yoksa rota sağlayıcısı (OSRM, Google, HERE) şart mı? Sağlayıcı maliyeti kimde?
- 'Anında' için kabul edilebilir gecikme nedir (saniyeler mi, bir dakika mı)? Fabrika kapalıyken biriken olaylar açılınca sırayla işlenmeli mi?
- Sürücü TCKN ve uyruk bilgisi fabrikaya (e-İrsaliye için) gönderilecek mi? Gönderilecekse KVKK dayanağı ve partner bazında izin nasıl alınacak?
- POD için fabrika ne görmek istiyor: yalnız 'teslim edildi + tarih + teslim alan', imza/fotoğraf dosyaları, yoksa tek sayfalık imzalı teslim tutanağı PDF'i mi?
- Fabrikada yükleme/tartım tamamlandığında TMS seferi otomatik LOADED olsun mu (auto_load), yoksa nakliyeci/sürücü mü işaretlesin?
- Müşteri hangi SaaS planında olacak? Partner talepleri aylık sefer sınırını tüketir; sınır dolduğunda gelen talepler nasıl ele alınacak?
- ZTO Fabrika deposundaki değişiklikler hangi fazda ve kim tarafından yapılacak? TMS sözleşmesi ne zaman dondurulacak? Fabrika tarafında mevcut api/* (CustomerKey) katmanı mı genişletilecek, yoksa yeni imzalı webhook ucu mu yazılacak?
- Üretim tek örnek mi çalışacak (kendi VDS, IIS + Java)? Sunucudan ztofabrika.com ve hal adreslerine giden HTTPS açık mı? ZTO Fabrika, TMS ve Hal aynı sunucuda mı barınıyor?
- 12.11, plandaki 12.10 (Uyumsoft) bağımlılığından ayrılıp talep/atama/durum/POD kısmı öne çekilsin mi? Navlun faturası olayı e-belgeye bağlı kalır.

## İkinci geçişte değişenler

- **11.11:** KISMI → EKSIK. İddianın öznesi partner tetiğiyle güncelleme/iptal. Dış tetik hiç yok; sefer alanlarını güncelleyen metot TMS içinde bile yok (ShipmentController'da yalnız POST /status ve PUT /international; Shipment.java'da değiştirici olarak yalnız updateInternational, fillDistance, moveTo). Var olan tek parça kullanıcının elle yaptığı iptal geçişidir (ShipmentService.TRANSITIONS); bu yeniden kullanılacak bir yapı taşıdır, iddianın bir kısmının karşılanması değildir. Efor (M) değişmedi.

## Denetçi notları

İKİNCİ DENETİM SONUCU: Önceki denetçinin ana tespiti kodda doğrulandı — Madde 11'in makineler arası entegrasyon kısmının hiçbir parçası yazılmamış; var olan yalnız TMS içi operasyon (sefer, etap ataması, durum makinesi, POD + imza/fotoğraf, konum saklama, müşteriye e-posta + takip bağlantısı). EKSIK denen hiçbir parça başka ad ya da modül altında bulunamadı (partner, external_ref, outbox, client credentials, API anahtarı, ETA, harita aramaları boş). Son tenant sürümü V41, son admin sürümü V8 doğru.

DÜZELTME VE EKLER (önceki rapora göre):
1. 11.11 KISMI → EKSIK: dış tetik yok, sefer güncelleme TMS içinde bile yok; yalnız elle iptal geçişi var.
2. 11.13 kanıt düzeltmesi (durum aynı): ZTO Fabrika'da dışarıdan çağrılabilen yapı yalnız AdminPanelApi değil; ApiController klasöründe sorgu dizgesinde database + token (Customers.CustomerKey) ile doğrulanan 42 denetleyicilik api/* katmanı var (Controllers/Methods.cs Authorize). Webhook için olduğu gibi uygun değil (anahtar URL'de, imza yok), ama kiracı çözme deseni mevcut.
3. Yeni alt iddia 11.14: kullanıcısız çağrıda BranchScopeService kapsamı 'tümü' olur ve denetim izi 'system' yazılır; partner sahipliği denetimi ve plan sınırı ayrıca ele alınmalı.
4. 11.2'ye ek: sistemde uygulama içi bildirim ve anlık itme (SSE/WebSocket) yok; 'ekrana düşer' rozet sorgulaması + e-posta ile karşılanır.
5. 11.5'e ek: atama yalnız QUOTED/PLANNED'da değişir (DispatchService.EDITABLE); yüklendikten sonra araç/sürücü değişimi yapılamaz. Dorse isteğe bağlı, sürücü telefonu boş olabilir, çok etaplı seferde fabrikaya yazılacak plaka tanımsız.
6. 11.6'ya ek: 'anında' için yalnız zamanlanmış gönderici yetmez; commit sonrası ilk deneme + zamanlanmış yeniden deneme gerekir. notification_digest_run tablosundaki veritabanıyla iş üstlenme deseni ve SKIP LOCKED, ShedLock olmadan tek/çok örnekte çift gönderimi önler.
7. 11.10'a ek: imza/fotoğraf POD kaydına bağlı değil, yalnız dosya adı önekiyle ayırt ediliyor.
8. 11.12'ye ek: Fabrika sevk aracını zaten doğrudan Hal'e itiyor (SalesProductLogisticController.cs:5223 → ZtoHalIntegrationService.PushSalesTruckAsync); TMS'in Fabrika'ya yazdığı plaka bu yolla Hal'e ulaşabilir.

PLANLANAN MODEL (MX9 Bölüm A, karar Y7): ZTO → TMS OAuth2 client credentials (15 dk JWT, kapsamlı), TMS → ZTO Standard Webhooks HMAC; externalRef ile idempotent PUT; transactional outbox; aşamalar E0–E6. Belgedeki kaba efor: TMS 25–30 iş günü, ZTO Fabrika 15–20 iş günü (yalnız Fabrika için; Hal rolü ve ETA hariç). Alt iddialardaki efor kovaları tek tek toplanırsa bundan büyük çıkar; kovalar örtüşüyor (ortak migration, ortak test altyapısı). Gerçekçi TMS toplamı, Hal rolü ve kaba ETA dahil, tek geliştiriciyle yaklaşık 6–8 hafta.

YENİDEN KULLANILABİLİR MEVCUT YAPI (doğrulandı): WebhookSignature.verify/signatureOf; BulkMailWebhookController + MailEventService (gelen webhook deseni); BulkMailClient (RestClient + Idempotency-Key + 429/5xx yeniden deneme); JwtClaimTenantResolver + SubdomainTenantResolver; TenantJobs.forEachActiveTenant; AuthRateLimitFilter grupları; Idempotency-Key deseni (AccountLedgerController, FundTransferController, FinanceController); driver_client_op tekilleştirme (DriverAppService.claim); CsvRows.plate; BCrypt / Encryptors.delux; olay yayın noktaları tek yerde: ShipmentService.create, ShipmentService.move, DispatchService.assign, ShipmentDocumentService.savePod, DriverAppService.deliver; GpsService.distanceMeters ve geofence olayları (kaba ETA/varış için).

RİSKLER:
1. Konum/ETA iddiası Madde 5'e bağlı; sağlayıcı bağlanmadan partner konum ucu boş ya da bayat döner. Seferde varış koordinatı yok.
2. Sefer düzenlenemiyor; fabrikadaki değişiklik yansıtılamaz. Ofis kullanımı için de engel; tek geliştirmeyle çözülür.
3. Zamanlayıcı tek iş parçacıklı (8 zamanlanmış iş aynı iş parçacığında); uzun HTTP çağrıları diğer işleri geciktirir.
4. Taşeron etabında plaka/sürücü ve konum yok.
5. KVKK: sürücü adı/telefonu, konum, teslim alan adı ve imzası partnerle paylaşılacak kişisel veri; partner bazında bayrak ve aydınlatma gerekir.
6. Makine çağrısı varsayılan olarak tüm iş yerlerini görür (11.14); partner sahipliği denetimi atlanırsa bir fabrika başka müşterinin seferini okuyabilir.
7. Plan sınırı: DENEME planı 25 araç / ayda 200 sefer; partner talepleri sınırı tüketir.
8. externalRef fabrikanın veritabanı adına bağlı; ad değişirse bağ kopar. İki farklı biçim dolaşımda.
9. Üretim PostgreSQL 15, testler 16; JSONB ve SKIP LOCKED 15'te sorunsuz, yeni migration'lar 15'te denenmeli.
10. Üretim sunucusundan dışarı HTTPS çıkışı koddan doğrulanamaz (denetim raporu giden posta engelinden söz ediyor).
11. Çift navlun kaydı riski (MX9 A.14-1) bu maddenin dışında, E5'te ve 12.10'a bağlı; talep/atama/durum/POD kısmı 12.10'dan bağımsız öne çekilebilir.

GEÇİCİ ÇÖZÜM (kod yazmadan): fabrika TMS'te CUSTOMER cari olarak açılır; ilgili kişisine yola çıkış ve teslim bildirimi işaretlenir; e-posta + takip bağlantısı bugün çalışır. Sefer elle açılır; plaka/sürücü fabrikaya telefon/e-postayla iletilir. 'Sevk kaydına otomatik yazılır' ve 'konum/ETA' kısımlarını karşılamaz.

ZTO-HAL: f:/visual studio zto/ZtoHal/ZtoHal/ZtoHal (ASP.NET Core, net8.0; ZtoHal.Tests ile). Ayrıca f:/visual studio zto/ZtoFabrikaHAL/ZtoFabrika (ZtoFabrika'nın bir kopyası). İkisinin de içine girilmedi.

DOĞRULAMA SINIRI: salt okunur inceleme; derleme/test çalıştırılmadı. Her alt iddiada en az bir kanıt dosyası açılıp okundu. ZTO Fabrika'da yalnız sevk aracı varlığı, ekran dosyaları, Program.cs kayıtları, Hal servisi ve API kimlik doğrulama yapıları tarandı; api/* katmanının hangi istemciye hizmet ettiği ve MX9'daki diğer satır numaraları doğrulanmadı.
