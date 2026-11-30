# Yük ve yanıt süresi ölçümü (P12-Q1, 3.13)

Tarih: 2026-11-30. Yalnız ölçüm ve öneri; kodda değişiklik yapılmadı.

## 1. Düzen

- **Makine (eski bilgisayar):** i7-4700MQ (4 çekirdek / 8 iş parçacığı), 15,9 GB RAM. Backend (`-Xmx1g`, dev profili), PostgreSQL 15 (Docker) ve yük üretici (Node) aynı makinede çalıştı. Yani ölçümler üretim VDS'inden kötümserdir; asıl değer **oranlar ve sorgu sayılarıdır**.
- **Veri:** ayrı `loadtest` veritabanı, `tenant_yuk` kiracısı (geliştirme verisine dokunulmadı). 160 araç, 200 sürücü, 30.001 sefer (2023-12-01 → 2026-11-30; 24.325 faturalı, 3.078 kapalı, 2.392 teslim), 30.002 etap, 365 cari, 88.537 cari hareketi, 27.403 fatura, 44.903 sefer gideri, 6.001 araç gideri. `ANALYZE` yapılmış.
- **İstemci:** Node (`http`, keep-alive), tek kullanıcı: ısınma sonrası ardışık çağrı (hafif uçlar 10, ağır uçlar 3 tekrar). Eşzamanlı: 50 sanal kullanıcı, 150 sn, çağrılar arası 0,2–1 sn bekleme, istek zaman aşımı 60 sn (zaman aşımı = hata). k6 kurulu değildi.
- **Süzgeçler:** ağır raporlar 3 yıllık tam aralıkla (en kötü durum); R.11 ve finans "tüm masraflar" 12 aylık.
- Hikari havuzu varsayılan (10 bağlantı); `SET jit = off` açık.

## 2. Tek kullanıcı (p50 / p95, ms)

| Uç | p50 | p95 | Hata % | Not |
|---|---:|---:|---:|---|
| Pano `/reports/dashboard` | 31 | 37 | 0 | önbellekli; soğuk ilk çağrı 593 ms |
| Pano grafikleri `/reports/dashboard-charts` | 10.491 | 10.713 | 0 | **> 1 sn** |
| Sefer listesi, süzgeçsiz (50 satır) | 4.578 | 4.986 | 0 | **> 1 sn** |
| Sefer listesi, süzgeç: durum + tarih | 1.105 | 1.157 | 0 | **> 1 sn** |
| Sefer listesi, süzgeç: durum + tarih + arama ("ist") | > 120.000 | > 120.000 | 100 (zaman aşımı) | **kullanılamaz**; sorgular 2 dk+ sürdü, istemci vazgeçtikten sonra da DB'de çalışmaya devam etti (PG ~%600 CPU) |
| Araç listesi (50) | 84 | 124 | 0 | |
| Cari ekstre (hesap, 3 yıl, 100 satır) | 145 | 159 | 0 | |
| R.11 Sefer kârlılık (12 ay) | 15.162 | 15.294 | 0 | **> 1 sn**; 1,8 MB yanıt; 3 yıllık aralık 45 sn, 5,6 MB |
| R.39 Şoför dökümü (3 yıl) | 32.015 | 32.053 | 0 | **> 1 sn** |
| R.41 Personel performansı | 867 | 1.013 | 0 | sınırda |
| Kârlılık, müşteri kırılımı (3 yıl) | 11.909 | 12.171 | 0 | **> 1 sn** |
| Kârlılık, araç kırılımı (3 yıl) | 12.059 | 12.202 | 0 | **> 1 sn** |
| Finans analiz: tahsilat performansı | 180 | 185 | 0 | |
| Finans analiz: pozisyon özeti | 149 | 185 | 0 | |
| Finans analiz: gider dağılımı | 82 | 98 | 0 | |
| Finans analiz: tüm masraflar (12 ay) | 676 | 740 | 0 | 11,4 MB yanıt; 3 yılda 50.000 satır sınırı (422) |
| Finans analiz: tutarlılık | 548 | 581 | 0 | |

(3 tekrarlı ağır uçlarda p95 ≈ en büyük değerdir.)

## 3. Eşzamanlı 50 kullanıcı, 150 sn

### 3.1 Yalnız hafif/orta uçlar (ağır raporsuz) — 495 istek

| Uç | İstek | p50 | p95 | Hata % |
|---|---:|---:|---:|---:|
| Pano | 114 | 6.522 | 19.633 | 0 |
| Sefer listesi, süzgeçsiz | 87 | 36.711 | 57.160 | 2,3 (zaman aşımı) |
| Sefer listesi, süzgeçli | 75 | 25.103 | 49.786 | 0 |
| Araç listesi | 69 | 8.400 | 24.458 | 0 |
| Cari ekstre | 72 | 6.619 | 13.836 | 0 |
| Finans: tahsilat performansı | 19 | 7.563 | 22.796 | 0 |
| Finans: pozisyon özeti | 16 | 7.328 | 12.956 | 0 |
| Finans: gider dağılımı | 23 | 6.815 | 10.753 | 0 |
| Finans: tutarlılık | 5 | 7.754 | 11.082 | 0 |
| R.41 | 15 | 11.415 | 30.650 | 0 |

Sonuç: yalnız sefer listesi çağrıları bile 50 kullanıcıda sistemi doyuruyor; 31 ms'lik pano 6,5 sn'ye çıkıyor (sıra bekleme, CPU doygunluğu). Üretimdeki hedef olan 75 araç / birkaç eşzamanlı kullanıcı için bu "kuyruk" etkisi daha hafif olur, ama sefer listesi tek başına 4,5 sn'dir.

### 3.2 Karma (hafif uçlar + ağır raporlar, her biri ~%1 ağırlık) — 360 istek

| Uç | İstek | p50 | p95 | Hata % |
|---|---:|---:|---:|---:|
| Pano | 75 | 11.585 | 20.220 | 0 |
| Sefer listesi, süzgeçsiz | 60 | 49.288 | 60.004 | 5,0 |
| Sefer listesi, süzgeçli | 49 | 41.273 | 52.187 | 0 |
| Araç listesi | 64 | 16.180 | 24.472 | 0 |
| Cari ekstre | 50 | 11.897 | 19.385 | 0 |
| Finans: tahsilat / pozisyon / gider / tutarlılık | 5 / 7 / 13 / 6 | 16.718 / 12.861 / 11.249 / 5.226 | 21.999 / 19.348 / 21.230 / 15.891 | 0 |
| R.41 | 15 | 12.403 | 22.537 | 0 |
| Pano grafikleri | 3 | 41.558 | 44.271 | 0 |
| R.11 (12 ay) | 5 | 56.019 | 60.009 | 40 |
| R.39 | 3 | 60.014 | 60.016 | 100 |
| Kârlılık (müşteri) | 1 | 48.174 | 48.174 | 0 |
| Kârlılık (araç) | 4 | 44.660 | 46.129 | 0 |

Ağır raporlar eşzamanlı yükte 60 sn zaman aşımına düşüyor ve onlar çalışırken diğer uçlar da yavaşlıyor.

## 4. 1 sn'yi aşan uçlar, nedenleri

Genel bulgu: **veritabanı süresi çok küçük, çağrı sayısı çok büyük.** Aşağıdaki sayılar Postgres'in `log_min_duration_statement=0` kaydından alındı (tek çağrı için).

| Uç | Süre | SQL sayısı | Toplam DB süresi | Neden |
|---|---:|---:|---:|---|
| Sefer listesi (50 satır) | 4,6 sn | ~2.950 | ~1,45 sn | 50 satır için ~2.600 kez kiracı satırı sorgusu (`admin.tenant`, `findByCode`; satır başına ~52) + 1 yavaş eksiklik sorgusu (1,25–1,5 sn) |
| Pano grafikleri | 10,5 sn | ~9.150 | ~2,0 sn | satır başı yükleme (N+1) |
| Kârlılık (müşteri/araç, 3 yıl) | 12 sn | ~5.700 | ~3,3 sn | sefer, gider ve fatura varlıklarını tek tek yükleme (N+1) |
| R.11 (12 ay) | 15 sn | ~48.000 | ~6,2 sn | **~47.400 kiracı satırı sorgusu** + sefer/gider/fatura yükleme |
| R.39 (3 yıl) | 32 sn | ~27.100 | ~1,0 sn | **27.106 kiracı satırı sorgusu** (her satırda para yuvarlama ya da saat dilimi için); süre Java'da, DB'de değil |
| R.41 | 0,9 sn | ölçülmedi | ölçülmedi | büyük olasılıkla aynı kiracı sorgusu deseni (R.11 ile aynı servis yığını) |

Kiracı satırı sorgusunun olası kaynakları (kod okumasıyla, yığın izi alınmadı): `tenant/TenantClock` (`today()`, `zone()` her çağrıda `tenants.findByCode`) ve `finance/service/ExchangeRateService.rounding()` (her çağrıda `tenants.findByCode(...).moneyRounding()`; aynı sınıftaki `currentRounding()` yorumu çok satırlı raporların bunu bir kez alması gerektiğini söylüyor).

### EXPLAIN ile ilk 3 yavaş sorgu

1. **Sefer listesi arama süzgeci** (`count(*)` ve toplam sorguları; 5 sorgu birden): `s.status=… and (lower(translate(number…)) like '%ist%' or … or exists (select 1 from freight_invoice fi where (fi.shipment_id = s.id or exists (select 1 from freight_invoice_line fl …)) and lower(translate(fi.number…)) like …) or exists (shipment_document …) or exists (shipment_leg …))`. Plan: `Bitmap Heap Scan on shipment` (~4.700 satır) ve **her satır için `SubPlan 3 = Seq Scan on freight_invoice fi`** (27.403 satır, `lower(translate())` ile). `fi.shipment_id = s.id OR exists(...)` biçimi `freight_invoice_shipment_idx` indeksinin kullanılmasını engelliyor; 4.700 × 27.000 ≈ 130 milyon `translate` hesabı. `EXPLAIN ANALYZE` 60 sn sınırında iptal oldu (istemci 120 sn'de de bitiremedi). Aynı yüklem toplam kartları (net_tl, gider toplamı vb.) için de tekrarlandığından bir arama 5 uzun sorgu üretiyor.
2. **Sefer listesi eksiklik (completeness) sorgusu** (`select s.id, (… not exists (stored_file …)), …`, 50 id): `EXPLAIN ANALYZE` 1.386 ms. Neden: `cr_i.shipment_id = s.id or exists (freight_invoice_line …)` deseni, `Nested Loop Anti Join` ile **her sefer için `Seq Scan on freight_invoice` (13.702 satır) ve `freight_invoice_line` 1.370.150 kez** (50 × 27.403) yoklanıyor. Aynı OR deseni.
3. **R.11 / kârlılık / R.39 tabanındaki satır başı yüklemeler**: tek tek yavaş sorgu yok (her biri < 100 ms); yavaşlık `select … from tenant where code=?` (~27–47 bin kez, toplam 0,7–1,2 sn DB ama ~20 sn Java/gidiş-dönüş) ve gider/sefer/fatura toplu yükleme yerine tek tek yükleme. En büyük tek sorgu: `select s.id, s.number, … from shipment …` (pano grafikleri, 2 çağrı, toplam ~0,7 sn).

## 5. Öneriler (öncelik sırasıyla; hiçbiri uygulanmadı)

1. **Kiracı satırını istek başına bir kez al / önbelleğe al.** `TenantClock.zone()/today()` ve `ExchangeRateService.rounding()` için kiracı koduna göre küçük önbellek (örn. Caffeine, birkaç dakika) ya da istek içinde tek okuma. Beklenen: R.39 ve R.11'de on binlerce sorgu düşer; sefer listesi ~2.600 sorgu azalır. En ucuz ve en etkili kazanım.
2. **`freight_invoice.shipment_id = s.id OR exists(line)` desenini ikiye böl.** İki ayrı `exists` (biri `freight_invoice_shipment_idx` ile, diğeri `freight_invoice_line` üzerinden), ya da `union`/ayrı `exists` ile `OR`. `freight_invoice_line.shipment_id` için kısmi indeks (`where deleted = false`) ekle. Arama süzgeci ve eksiklik sorgusunun ikisi de bundan düzelir (2 dk+ → saniyenin altı beklenir).
3. **Arama için ayrı strateji:** `lower(translate(...)) like '%…%'` indekslenemez; `pg_trgm` GIN indeksi (aynı ifadeyle) ya da arama alanlarını normalize edilmiş bir sütuna (`search_text`) yazıp onu taramak. Ayrıca arama, fatura/belge/etap içinde yalnız seçilen çok az alanda yapılabilir.
4. **N+1'i topla:** R.11, R.39, kârlılık ve pano grafiklerinde sefer/gider/fatura/etap varlıklarını `in (…)` ile toplu yükle ya da doğrudan SQL toplamasına (group by) çevir; ağır raporlarda varlık yükleme yerine projeksiyon kullan.
5. **Toplam kartlarını tek sorguda ver** (sefer listesinde sayım + 3 toplam ayrı çalışıyor; yalnız arama/süzgeç varken her biri aynı yüklemi tekrar tarıyor). `GROUP BY ROLLUP`/koşullu toplama ile tek taramaya indir.
6. **Ağır raporları sınırla ve asenkron yap:** R.11 3 yılda 5,6 MB / 45 sn; sayfalama (sunucu tarafı), varsayılan aralık 3 ay, "tüm masraflar" için 50.000 satır sınırı zaten var (422) — bunu diğer raporlara da uygula. 30 sn'yi aşabilecek raporlar için arka plan üretimi (JobLock + sonuç dosyası) düşünülebilir.
7. **İstemci vazgeçince sorguyu iptal et:** zaman aşımına uğrayan isteklerin sorguları DB'de dakikalarca sürdü ve CPU'yu tuttu. `spring.jpa.properties.jakarta.persistence.query.timeout` / `statement_timeout` (örn. 60 sn) ve ağır raporlarda `@Transactional(timeout=…)` koyulmalı; böylece tek bir arama tüm sunucuyu kilitleyemez.
8. **Hikari havuzu ve eşzamanlılık:** 10 bağlantılık havuzda 50 kullanıcı kuyruğa giriyor (pano 31 ms → 6,5 sn). Üretim VDS'inde havuzu çekirdek sayısına göre (≈ 2×çekirdek+disk) ayarla; ağır rapor uçları için ayrı sınırlı havuz/semafor (aynı anda 2 ağır rapor) ekle ki kısa uçlar aç kalmasın.
9. **Pano grafikleri** (10 sn) için panodaki gibi kiracı başına kısa önbellek (60–120 sn) ekle; pano zaten önbellekli (31 ms).
10. Sefer listesi yanıtı süzgeçsizde 49 KB; kabul edilebilir. Araç listesi (84 ms) ve cari ekstre (145 ms) sorunsuz; kıyas noktası olarak korunmalı.

## 6. Sınırlar

- Ölçüm tek makinede ve yük üretici aynı CPU'yu paylaştığı için eşzamanlı sayılar üretimden kötümserdir; 75 araçlı müşteri verisi bu veri kümesinin yaklaşık yarısıdır (160 araç, 30 bin sefer). Düzeltmeler sonrası aynı betikle yeniden ölçülmelidir.
- k6 yok; betik: Node `http` ile ~50 satırlık ölçüm döngüsü (repoya eklenmedi).
- `log_min_duration_statement` ölçüm sonunda sıfırlandı; `loadtest` veritabanı silindi.
