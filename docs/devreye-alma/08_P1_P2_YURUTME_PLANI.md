# 08 — P1 ve P2 Yürütme Planı

**Tarih:** 2026-11-21 · **Kaynak:** 07 (öncelik ve cevaplar), 02 (kararlar 15–42), `yurutme/PLAN.md` (Paket 1–4b), `yurutme/GUNLUK.md`.
**Taban:** Paket 4b bitiyor (bu belgede yeniden planlanmaz). Son göç tenant V59, admin V11. Bu plan Paket 5'ten başlar.
**Kısaltmalar:** `BE` = `backend/src/main/java/org/ece/blackrose`, `FE` = `frontend/src`, `ZF` = `f:\visual studio zto\ZtoFabrika2026\ZtoFabrika` (salt okunur).

---

## 0. Yeni sohbette ilk iş — Paket 4b kapanışı

> **KAPANDI (2026-11-22):** Paket 4b doğrulandı ve `DA-4b` commit'iyle işlendi (`git log --grep "DA-4b"`). Yeni sohbet bu bölümü atlar ve **Paket 5'ten (P5-B0 PostgreSQL 15 kartıyla)** başlar. Ayrıntı: GUNLUK "Paket 4b".

Paket 4b iş akışı (13 kart + 3 inceleme + düzeltme) 2026-11-21 akşamı **bitti; henüz doğrulanmadı ve commit edilmedi**. Kart sonuçları: `C:\Users\mehme\.claude\projects\f--visual-studio-zto-LogisticErp\98a6a259-aeee-4216-ba70-f3698de2273d\subagents\workflows\wf_df9f3f42-301\journal.jsonl` (kart başına `open_points`).
1. **Bilinen kırmızı:** `frontend/src/api/contract.test.ts` 2 test — ön yüz yerel tipleri (customs/integrations/warehouse `ListEmpty`, operations `EmptyContent`, identity `AuditTarget`) LOCAL kümesine eklenir.
2. Açık noktalar (küçükler hemen, kalanı GUNLUK D-21): `CANCELLATION_FEE_ISSUED` ve `DRIVER_LEAVE_*` Türkçe denetim etiketleri; ZTO Sevk Nakliye detay TOPLAM satırı (K-1 kapsamı); `UserBranchScopeTab.test` zaman aşımı; karma listelerde sunucu süzgeci eksikleri (Fırsat/Sözleşme/depo hareketi → Paket 11 notu).
3. Doğrulama (bir kez): yalıtılmış `mvn -B -f backend/pom.xml verify -Pcoverage -Dopenapi.update=true` (openapi.json geri kopyalanır); PG15'te `MigrationIT` + V56–V59 IT'leri; frontend `lint`, `vitest`, `build`, `prettier --check --end-of-line auto`; e2e yığını + Playwright (yeni `fleet-drivers`, `driver-requests`, `driver-self` dahil) + ui-audit (taşma 0, boş durumda ekleme düğmesi).
4. 02 satır işaretleri + Uygulama Notu, GUNLUK "Paket 4b" bölümü; commit (push yok; `.claude/`, `docs/SUNUM_OZELLIKLER.md`, Arvento PDF hariç). 07 ve 08 belgeleri bu commit'e girer.
5. Sonra Paket 5 (§3). Kullanıcıya: yerel geliştirme backend'i yeniden başlatılmalı.

## 1. Özet

1. Plan **8 iş paketi + 1 temizlik turu**: P1 için Paket 5–8, P2 için Paket 9–12, sonra Paket 13 (küçük ön yüz hataları + toplu kod/güvenlik incelemesi). Toplam yaklaşık 110 kart (P1 ≈ 65, P2 ≈ 45).
2. Sıra: **5** temel çatı (izin, kur, eksik durum, personel kartı) → **6** sefer–fatura–onay → **7** filo izlenebilirliği ve zimmet → **8** maaş, harcırah, raporlar, P1 kapanışı → **9** sefer/satış/finans tamamlayıcıları → **10** atama puanı ve uygunluk (araç takip P3) → **11** filo/İK tamamlayıcıları, raporlar, dışa aktarım → **12** devreye alma hazırlığı → **13** temizlik.
3. **Süre tahmini** (ölçüm değil; Paket 4 ve 4b'deki günde ~11 kart hızından çıkarım, kullanım sınırı takılmaları hariç): P1 ≈ 7 gün, P2 ≈ 5–6 gün, temizlik 1 gün, sizin testiniz 2–3 gün.
4. **"5 gün sonra pilot" ile "pilot P2 ve testimden sonra" birlikte tutmuyor.** P1'in tamamı 5 günde yetişmez; P1 + P2 + test ≈ 17 gün (yaklaşık 8–10 Aralık).
5. **Pilot kapısı (Kapı-1) = Paket 5 + Paket 6** (34 kart; 5. güne yetişmesi beklenir, pay yok): izinler, günlük kur, eksik durum ikonu ve süzgeci, "İş Yeri" terimi, personel kartı, CSV içe aktarma, toplu fatura, sefer hareketleri ve belgeleri, etap taşıma bilgileri, onay akışı + dekont, ZTO Ödeme Onay panosu, araç durumu ("boşaltıldı – müsait", "boş dönüşte").
6. Önerim (karar 1): 5. günde temiz kiracıda **yalnız ana veri girişi** başlasın (araç, dorse, sürücü, cari, personel; 2 iş yeri). Sefer ve para kayıtları P1 bitince (≈ gün 8), P2 pilot sürerken günlük sürümle gelsin.
7. Kapı-1'de olmayanlar (Paket 7–8): araç/şoför dökümü, yakıt paylaştırma, bakım–lastik–arıza, zimmet, maaş tahakkuku, harcırah, raporların çoğu.
8. Hız ve token için değişen düzen: en çok 4 eşzamanlı ajan (1 backend zinciri + 2 ön yüz + 1 ZTO/belge), kart başına yalnız etkilenen testler, paket sonunda tek tam doğrulama, paket başına **tek** Fable incelemesi; kod ve güvenlik incelemesi yalnız Paket 13'te; e2e ve ekran denetimi yalnız P1 ve P2 sonunda.
9. Bağımlılık gereği **P1'e alınanlar:** 4.3-T, 0.17, 4.1, 1.12, 1.35, R.87, 2.2, 13.13. **Sonraya inenler:** 11.2'nin "Tüm Planlar" yarısı, R.16, 13.11, 13.12, 5.7, 8.8 (gerekçeler §3.0).
10. Maaş: 02 karar 15–18 geçerli kalır. "Maaş hesapla" = seçilen dönem ve personel için **tanımdaki resmi net + elden net tutardan tahakkuk üretmek**; brüt/SGK/vergi hesabı yok (karar 3).
11. Plana başlamadan yanıtı gereken 8 soru §4'te; yanıt gelmezse ilk seçenekle ilerlenir.

---

## 2. Yürütme düzeni (token ve hız)

### 2.1 Kart boyutu
- Bir kart = tek alan, **en çok bir göç**, kendi testleri. Hedef en çok ~600 satır net değişiklik; aşacaksa orkestratör kartı böler, ajan kendisi büyütmez.
- Kartın "Dosyalar" satırı sahipliktir. Dışına çıkmak gerekiyorsa ajan durur ve raporuna yazar.
- Her paket bir **iskelet kartıyla** (`F0`) başlar: yeni sayfaların boş bileşeni, rotası (`FE/App.tsx`), menü öğesi ve i18n ad alanı tek seferde açılır. Sonraki ön yüz kartları `App.tsx`, menü ve ortak `locales` dosyasına dokunmaz. Backend'de `Permission.java` yalnız P5-B1'de değişir.

### 2.2 Hatlar ve paralellik
| Hat | Ne koşar | Kural |
|---|---|---|
| **B** (backend) | Tüm backend kartları, tek zincir | Aynı anda tek `mvn`. Sıra = göç numarası sırası. |
| **F1, F2** (ön yüz) | MUI kartları, iki paralel hat | Dosya sahipliği ayrık; `F0` bittikten sonra başlar. Backend ucu hazır değilse kart sözleşmeden (kart metnindeki DTO) yazılır, uç gelince bağlanır. |
| **Z** | `FE/zto/**` kartları | Yalnız Z kartları `FE/zto/**`'a dokunur. ZTO içerik/görünüm kuralı geçerli. |
| **D** | Belge ve tarayıcı turu kartları | Kod değiştirmez; Z ile aynı anda koşabilir. |

En çok **4 eşzamanlı ajan** (1 B + F1 + F2 + Z ya da D). Paket 4'teki ~15 ajanlı koşu 5 saatlik kullanım sınırına takılmıştı; bu sınırın nedeni budur.

### 2.3 Model seçimi
| İş | Model |
|---|---|
| Para, defter, izin, göç, hesap (kur, kârlılık, tahakkuk), ZTO birebir port | **opus** |
| Liste, süzgeç, form alanı, i18n, rapor sütunu, dışa aktarım, belge, tarayıcı turu | **sonnet** |
| Paket planı teyidi ve paket sonu inceleme | **fable** (paket başına bir kez) |
| haiku | Kullanılmaz (hata düzeltme maliyeti tasarrufu aşıyor). |

Kartlarda model yazılıdır. Ayrı "keşif" ajanı açılmaz; dosya ipuçları kartta verilir.

### 2.4 Doğrulama sıklığı
- **Kart sonu (backend):** yalnız kartın birim testleri + kendi IT sınıfları + göçü varsa `*MigrationIT`. Örnek: `mvn -q -f backend/pom.xml -Dtest=<Birim> -Dit.test=<IT> -DfailIfNoTests=false verify`. Kartın yeni sınıflarında satır kapsamı ≥ %90 (paket sonu eşiği tutsun diye).
- **Kart sonu (ön yüz):** `npx vitest run <etkilenen dosyalar>` + `tsc --noEmit` + değişen dosyalarda eslint.
- **Paket sonu (bir kez):** `mvn -B -f backend/pom.xml verify -Pcoverage` (JaCoCo %93 / %76), ön yüz `lint + format:check + test + build`, PostgreSQL 15'te `*MigrationIT` + paketin yeni IT'leri.
- **e2e ve `ui-audit`:** yalnız **P1 sonu (Paket 8)** ve **P2 sonu (Paket 12)**. Kapı-1'de (Paket 6 sonu) 6 senaryoluk duman e2e.
- 0.19 kuralı sürer: her göç boş ve veri dolu kiracıda sınanır; Flyway `outOfOrder` kapalı; ilk canlı dağıtımdan sonra yalnız "en yüksek + 1".

### 2.5 İnceleme düzeni
- Paket sonunda **tek Fable incelemesi** (paket farkı üzerinden; yalnız yüksek ve orta bulgu; odak: defter yazımı, idempotency, izin, kiracı/iş yeri kapsamı, göç). Ardından **tek düzeltme ajanı** (opus).
- Paket başına ayrı kod incelemesi ve güvenlik incelemesi **yok**; ikisi Paket 13'te toplu yapılır (kararınız 3).
- Uyarı: Kademeli başlangıç seçildiği için (karar 1) gerçek veri güvenlik turundan önce sisteme girer. Bu yüzden Paket 5 ve 6'nın Fable incelemesinde izin ve kiracı sınırı kartları (P5-B1, P5-B4, P6-B5) öncelikli okunur.

### 2.6 Brifing kuralı
- Kart metni kendine yeterlidir. Ajan 07, 02, GUNLUK ya da PLAN okumaz; yalnız karttaki dosyaları okur (en çok ~6 "önce oku" dosyası).
- Orkestratör her karta aynı 25 satırlık ortak başlığı ekler: tek finans motoru (`LedgerService` / `FundLedgerService`, `source_type/source_id`, ters kayıt, saklı bakiye yok), `company_id` + bileşik FK, liste ilkesi, test düzeni, dokunulmayacak alanlar (`FE/pages/driver/**`, ZTO içerik).
- Ajan raporu en çok 15 satır: değişen dosyalar, koşulan komut ve sonucu, karttan sapmalar, devreden iş.
- Kullanım sınırına karşı: her kart bitince GUNLUK'a tek satır; koşu `resumeFromRunId` ile sürer.

### 2.7 Her karta uygulanan ortak kabul satırları (kartlarda tekrar yazılmadı)
1. Yeni her liste: aramalı dinamik süzgeç (`FE/components/filters/FacetFilterBar`), boş durum + ekleme düğmesi, 390 px'te taşma yok.
2. Yeni her liste ve çekmece: **eksik durum ikonu + tooltip + "Durum" süzgeci** (P5-B5 çatısı).
3. Fiyat, maliyet, kâr alanları `FINANCIAL_VIEW` yoksa sunucuda çıkar; maaş alanları `PAYROLL_VIEW` yoksa çıkar (P5-B1).
4. İş yeri/şirket kapsamı sunucuda uygulanır; para yazan her kayıt `company_id` taşır.
5. Para yazan her yol idempotent ve ters kayıtla geri alınır; IT'de çift gönderim ve ters kayıt sınanır.

### 2.8 Göç numaraları (önceden atandı)
Kullanılmayan numara iptal sayılır, sonradan doldurulmaz. P2 numaraları P1 bitince bir kez teyit edilir.

| No | Kart | İçerik |
|---|---|---|
| V60 | P5-B1 | Yeni izinler ve rol atamaları, korumalı izin işareti |
| V61 | P5-B2 | Günlük elle kur; giderde saklı kur ve kur kaynağı |
| V62 | P5-B4 | Personel kartı, sürücü–personel bağı |
| V63 | P5-B5 | Eksik durum kural ayarı |
| V64 | P6-B1 | Çok seferli fatura |
| V65 | P6-B2 | Sefer belge tipi |
| V66 | P6-B4 | Etap taşıma bilgileri |
| V67 | P6-B5 | Onay/ödeme izi ve dekont bağı, onay ayarı |
| V68 | P6-B6 | Tek etkin taşeron satırı ve finans düzeltmeleri |
| V69 | P6-B8 | Taşeron yakıt avansı |
| V70 | P6-B10 | Araç operasyon durumu |
| V71 | P7-B1 | Depo kapasitesi, kısmi dolum, istasyon kartı, tüketim eşiği |
| V72 | P7-B4 | Ceza/hasar olay kaydı |
| V73 | P7-B5 | Servis kaydı, parça satırı, lastik, arıza/duruş |
| V74 | P7-B6 | Poliçe ve aylara dağıtım |
| V75 | P7-B7 | Demirbaş ve zimmet |
| V76 | P8-B1 | Maaş tanımı |
| V77 | P8-B2 | Maaş tahakkuku ve ödeme satırları |
| V78 | P8-B3 | Harcırah tarifesi ve hak edişi |
| V79 | P9-B1 | Araç/sürücü/tarife değişiklik günlüğü |
| V80 | P9-B2 | Durak masrafı ve bekleme |
| V81 | P9-B3 | Sefer giderinde net/KDV, komisyon türü |
| V82 | P9-B4 | Müşteri fiyat çarpanı |
| V83 | P9-B6 | Kullanıcı kodu ve cep telefonu |
| admin V12 | P9-B6 | Kiracı türü (demo/deneme/gerçek) |
| V84 | P9-B7 | Cari döviz çevirme belgesi |
| V85 | P9-B8 | Zamanlanmış iş kilidi |
| V86 | P10-B1 | Takip sağlayıcı ayarı, araçta sağlayıcı/cihaz |
| V87 | P10-B2 | Konum kaydı ve günlük özet |
| V88 | P10-B4 | Boş km, bekleme, dönüş durumu |
| V89 | P10-B6 | Puan ve ağırlık ayarı |
| V90 | P11-B1 | Firma stoğu |
| V91 | P11-B3 | İstihdam dönemi |
| admin V13 | P12-B2 | Plan fiyatı, sürücü lisansı sınırı |

### 2.9 Ajan kadrosu (yeniden planlandı)
| Rol | Sayı | Not |
|---|---|---|
| Orkestratör (ana oturum) | 1 | Kartları sırayla verir, GUNLUK'u tutar, paket sonu doğrulamayı koşar. |
| Kart ajanı — backend | 1 (sıralı) | Kart başına yeni ajan; model kartta. |
| Kart ajanı — ön yüz | 2 (paralel) | F1 ve F2 hatları. |
| Kart ajanı — ZTO / belge | 1 | Z ve D kartları. |
| Paket inceleyici | 1 (fable) | Paket başına bir kez. |
| Düzeltme ajanı | 1 (opus) | İnceleme bulguları için. |
| Tur ajanı (Playwright) | 1 (sonnet) | Yalnız Kapı-1, P1 sonu, P2 sonu. |

Kaldırılanlar: paket başına kod incelemesi ajanı, paket başına güvenlik ajanı, çoklu denetim ajanları, keşif ajanları.

---

## 3. Paketler

### 3.0 Bağımlılık gereği öncelik değişiklikleri
| Birim | Değişiklik | Gerekçe (tek satır) |
|---|---|---|
| 4.3-T | P2 → P1 | İlk müşteri 2 iş yeri adına kayıt yapacak; terim baştan düzelirse yeni ekranlar iki kez yazılmaz. |
| 0.17 | P2 → P1 | Personel kartı (9.12, P1) T.C. no ve IBAN şifreliyor; anahtar ayrımı veri girilmeden önce yapılmalı. |
| 4.1 | P2 → P1 (yalın sürüm) | 4.2 öneri paneli (P1) bu ucu çağırır; puan sıralaması P2'de eklenir. |
| 1.12 | P2 → P1 | İsteğiniz 1.10'daki eksik belge uyarısının doğrudan parçası. |
| 1.35, R.87 | P2 → P1 | 1.6, 7.15 ve P1 kârlılık raporları aynı KDV tabanına ve etap dağıtımına dayanır; sonradan değişirse rakamlar oynar. |
| 2.2 | P2 → P1 | L/100 km, lastik km ve bakım km (P1) gider km'sinin km geçmişine düşmesine bağlı. |
| 13.13 | P2 → P1 | R.50, R.53, R.54'ün (P1) pilottaki tek eksiği tüm satırların dışa aktarımı. |
| 8.5 (liste yarısı) | P2 → P1 | Zimmet verme (8.2, P1) listesiz kullanılamaz; tutanak PDF'i P2'de kalır. |
| 11.2 "Tüm Planlar" | P1 → P3 | Ödeme planlarını kullanmayabileceğinizi yazdınız; yalnız "Ödeme Onay" panosu P1'de (karar 8). |
| R.16 | P1 → P2 | Araç takip verisine (DA-5, P2) bağlı. |
| 13.11, 13.12 | P2 → P3 | X işaretlediğiniz 13.3 (banka ekstresi) üzerine kurulu. |
| 5.7 | P2 → kapsam dışı | "Şimdilik veri paylaşılmayacak" yanıtınız. |
| 8.8, 3.10 | Kod yok | "Elle girilir" yanıtınız; yalnız geçiş rehberine adım yazılır. |
| 11.28 | P2 → Paket 13 | Küçük ön yüz kusurları; kararınız 3. |
| R.60, R.65, R.70, R.83 | P3 | "Sonra yapılabilir" / P3 birimlerine bağlı / hedef tanım ekranı gerekir. |

---
1
### Paket 5 — Temel çatı (P1, Kapı-1'in ilk yarısı)
**Kapsam:** 0.1, 0.17, 1.10, 1.12, 1.21, 1.25, 1.32, 2.11, 3.7, 9.12, 9.14, 9.23, R.5, R.17, R.68, T3, 4.3-T.
**Sıra:** B0 (PostgreSQL 15, her şeyden önce) → B1 → B2 → B3 → B4 → B5 → B6 → B7. Ön yüz: F0 → (F1 ‖ F2a) → (F3 ‖ F2b) → (F4 ‖ F5) → F6.
**Bağımlılık:** Paket 4b bitmiş olmalı. Bu paketteki izin, kur ve eksik durum çatısı sonraki tüm paketlerin ön koşulu.

**P5-B0 — Geliştirme ve testler PostgreSQL 15'e (karar 9; paketin ilk kartı, diğer kartlardan önce)** · göç yok · hat B · sonnet
- Üretim VDS'deki PostgreSQL 15'i ZTO Fabrika ve ZTO HAL de kullanıyor; üretim yükseltilmez, geliştirme üretime eşitlenir.
- `docker-compose.yml` ve `docker-compose.e2e.yml`: `postgres:16-alpine` → `postgres:15-alpine`. `backend/pom.xml` `it.postgres.image` varsayılanı ve `AbstractIntegrationTest` geri dönüş değeri `postgres:15-alpine`; yorumlar güncellenir. `.github/workflows/*` içindeki 16 imajları 15 olur; `pg15.yml` artık ana CI ile aynı işi yaptığı için kaldırılır ya da yalnız elle tetiklenen tam koşu olarak bırakılır (GUNLUK E-1 kapanır). `CLAUDE.md` ve `docs/YEREL_CALISTIRMA.md` "PostgreSQL 16" → "15".
- Yerel geliştirme veritabanı: 16'nın veri klasörünü 15 açamaz. Önce `docker exec logisticerp-postgres-1 pg_dumpall -U blackrose > <scratchpad>/dev-pg16-yedek.sql` ile yedek alınır, sonra birim (volume) silinip 15 ile yeniden kurulur; yedek geri yüklenir (geri yükleme hata verirse boş kurulum + GUNLUK notu; yedek dosyası silinmez). Kullanıcıya yerel backend'in yeniden başlatılması söylenir.
- Bundan sonra tüm doğrulamalar (kart testleri, tam `verify -Pcoverage`, e2e) doğrudan 15'te koşar; ayrı "PG15 koşusu" adımları (§0, paket kapanışları, P12-B1) bu tek koşuya dahil sayılır.
- Kabul: `docker compose up -d --wait` 15 ile açılır; `*MigrationIT` + `TenantProvisioningIT` 15'te yeşil; `select version()` 15.x döner.

**P5-K1 — Müşteri planı ve sınırlar** · 0.1 · göç yok · hat D · sonnet
- Kod yok. Konsol adımları belgeye yazılır (kiracı açılınca uygulanır): 200 araç kaydı, 120 kullanıcı, 3 şirket, ayda 400 sefer, durum ACTIVE.
- Kabul: adımlar `docs/devreye-alma` altındaki geçiş rehberi taslağında; yerel deneme kiracısında uygulanıp 201. araçta 409 alındığı ekran görüntüsüyle doğrulandı.

**P5-B1 — Mali veri ve maaş izinleri** · 1.25, R.5, 9.23 · V60 · hat B · opus
- Yeni izinler: `FINANCIAL_VIEW` (fiyat, maliyet, kâr), `PAYROLL_VIEW`, `PAYROLL_MANAGE`. Başlangıç: `FINANCIAL_VIEW` sürücü rolü dışındaki tüm rollerde açık; maaş izinleri yalnız sahip (patron) rolünde.
- **Korumalı izin:** maaş izinlerini yalnız sahip verebilir; `ROLE_MANAGE` tek başına yetmez. Rol kopyalamada korumalı izin kopyalanmaz.
- Sunucuda tek maskeleme noktası: izinsiz kullanıcıda mali alanlar yanıtta, süzgeçte, toplamda, sıralamada ve dışa aktarımda yok. Personel türü cari hareketleri mevcut `FINANCE_EMPLOYEE_VIEW` ile aynı kapıdan geçer.
- Kabul: (1) izinsiz kullanıcı sefer listesi, sefer detayı, kârlılık ve dışa aktarımda tutar almıyor (IT, alan adı taraması); (2) `ROLE_MANAGE` sahibi ama sahip olmayan kullanıcı maaş izni veremiyor (403); (3) mevcut roller göçten sonra aynı ekranları görüyor; (4) sürücü rolünde `FINANCIAL_VIEW` yok.
- Dosyalar: `BE/identity/domain/Permission.java`, `BE/identity/**`, `BE/shipment/service/ShipmentViews.java`, `BE/reporting/**`, `BE/common/**`.

**P5-B2 — Günlük kur ve giderde saklı kur** · 1.21, 1.32 · V61 · hat B · opus
- `daily_rate_override` (tarih, para birimi, kur, set eden, zaman). Tek çözümleyici: o gün için elle kur varsa **o günün tüm hesapları onunla**, yoksa TCMB. Elle kuru yalnız patron, yönetici ve finans yazar (`FINANCE_MANAGE`); TCMB kuru yanında görünür.
- Gider kaydında **giriş anındaki kur** ve kur kaynağı (TCMB / elle günlük / satırda elle) saklanır. Kârlılık ve finans kaydı aynı saklı kuru kullanır; sonradan günlük kur değişse eski kayıt değişmez.
- Uçlar: `GET/PUT /finance/exchange-rates/daily`, gider uçlarına `rate` (isteğe bağlı).
- Kabul: (1) elle günlük kur girilince o tarihli yeni gider onu kullanıyor; (2) elle kur yoksa TCMB; (3) kur değiştirildikten sonra önceki giderin TL karşılığı aynı; (4) sefer kârı ile cari hareketi aynı TL tutarı veriyor (IT); (5) elle kur değişikliği denetim günlüğünde.
- Dosyalar: `BE/finance/service/ExchangeRateService.java`, `RateSource.java`, `TcmbRateSource.java`, `BE/shipment/service/TripFinanceService.java`, `BE/fleet/service/VehicleExpenseService.java`.

**P5-B3 — Kişisel veri anahtarının ayrılması** · 0.17 · göç yok · hat B · opus
- Kişisel veri (T.C. no, adres, IBAN) için 2FA anahtarından ayrı anahtar; mevcut şifreli alanları yeni anahtarla yeniden şifreleyen tek seferlik çalıştırıcı ve anahtar değiştirme betiği.
- Dokunulmaz: `blackrose:pii-hash:v1` karma bağlamı (değişirse T.C. no araması bozulur).
- Kabul: (1) eski anahtarla şifrelenmiş kayıt çalıştırıcıdan sonra yeni anahtarla çözülüyor (IT); (2) çalıştırıcı ikinci kez koşunca değişiklik yok; (3) yeni anahtar tanımsızsa uygulama açık hata ile durur; (4) kurulum belgesine ortam değişkeni eklendi.
- Dosyalar: `BE/common/**` (şifreleme), `BE/fleet/**` (sürücü şifreli alanları), `docs/URETIM_KURULUM.md`.

**P5-B4 — Personel kartı ve sürücü–personel bağı** · 9.12, 9.14, 2.11 · V62 · hat B · opus
- Ofis personeli dahil tek personel kartı: ad, görev, şirket, iş yeri, işe giriş/çıkış, T.C. no, IBAN, adres (şifreli; P5-B3 anahtarı), bağlı kullanıcı. Her personelin şirketine bağlı tek personel carisi.
- Mevcut sürücülerden personel kartı ve cari üretimi (idempotent). Sürücünün şirketi iş yerinden türetilir; avans ve ödemeler bu şirkete yazılır.
- Uçlar: `/personnel` liste (facet), kart, oluştur/güncelle; `POST /personnel/from-drivers`.
- Kabul: (1) 2 şirketli kiracıda sürücü avansı sürücünün şirket carisine düşüyor (IT); (2) üretim iki kez koşunca çift kart yok; (3) liste yanıtında düz T.C. no / IBAN yok, yalnız maskeli; (4) başka şirketin seferine çıkan sürücünün carisi kendi şirketinde kalıyor.
- Dosyalar: yeni `BE/personnel/**`, `BE/fleet/service/DriverAdvanceService.java`, `DriverPaymentService.java`, `BE/finance/service/AccountService.java`.

**P5-B5 — Eksik durum çatısı** · 1.10, 1.12, R.68, R.17 · V63 · hat B · opus
- Kural kaydı: (kod, varlık, SQL koşulu, ciddiyet: sarı uyarı / kırmızı, varsayılan açık). Durum **saklanmaz, sorguda türetilir**. Liste yanıtına `missing: [kod]`, süzgece "Durum: eksik var / tam" ve "Eksik türü". Firma ayarı kuralı açar/kapatır (V63).
- İlk kurallar — **Sefer:** teslim edildi ama teslim belgesi yok; teslim edildi ama fatura kesilmedi; fatura kesildi ama fatura belgesi yüklenmedi; taşeron/gider belgesi yok; etapta araç ya da sürücü yok; km girilmedi; onay bekleyen masraf var. **Araç:** zorunlu belge eksik ya da süresi dolmuş (kırmızı); ruhsat görseli yok; km kaydı yok; depo kapasitesi boş; sabit sürücü yok. **Sürücü/personel:** zorunlu belge eksik/dolmuş; T.C. no, IBAN, iş yeri, personel kartı bağı yok. **Cari:** vergi no, vergi dairesi, adres, şirket bağı yok. **Masraf/ödeme:** fiş ya da dekont yok.
- Hiçbir kural işlemi engellemez (mevcut belge politikasındaki "engelle" ayarı ayrı kalır).
- Uçlar: mevcut liste uçlarına alan ve facet; `GET /reports/completeness` (R.68 ve R.17 tek ekran).
- Kabul: (1) teslim belgesi olmayan teslim edilmiş sefer `missing` içinde `POD_MISSING` taşıyor, belge yüklenince düşüyor; (2) "eksik var" süzgeci sunucu sayfalamasında doğru sayım veriyor; (3) kapatılan kural listede ve raporda görünmüyor; (4) 200 seferde liste sorgusu N+1'siz (sorgu sayısı testi).
- Dosyalar: yeni `BE/common/completeness/**`, `BE/shipment/service/ShipmentListService.java`, `BE/fleet/service/FleetInsightService.java`, `DriverOverviewService.java`, `BE/crm/**`, `BE/reporting/**`.

**P5-B6 — Giderin onay anında cariye düşmesi** · 1.10 · göç yok · hat B · opus
- Taşeron bedeli dahil tüm sefer giderleri onaylandığı anda tedarikçi/taşeron carisine yazılır; müşteri faturası beklenmez. Kapanış yalnız eksik denetimi yapar (P5-B5 kuralları), cariye yazımın koşulu olmaz.
- Kabul: (1) onaylanan taşeron bedeli sefer faturasız iken taşeron carisinde; (2) kapanışta aynı gider ikinci kez yazılmıyor (idempotency IT); (3) gider reddi/iptali ters kayıt üretiyor; (4) kapanış eksikleri listeliyor ama engellemiyor.
- Dosyalar: `BE/shipment/service/TripFinanceService.java`, `SubcontractCostService.java`, `ShipmentTransitions.java`.

**P5-B7 — Müşteri kartı ve tarife CSV içe aktarma** · 3.7 · göç yok · hat B · sonnet
- İndirilebilir **.csv şablon** (UTF-8 BOM, noktalı virgül ayraç — Türkçe Excel'de doğrudan açılır), doldurulmuş .csv'nin önizlemeli yüklenmesi; satır bazlı hata; "kod/vergi no eşleşirse güncelle" seçeneği.
- Kabul: (1) şablon indir → doldur → yükle turu IT'de; (2) hatalı satır diğerlerini engellemiyor, önizlemede nedeniyle görünüyor; (3) ikinci yükleme çift kayıt açmıyor; (4) Türkçe karakter ve ondalık virgül doğru okunuyor.
- Dosyalar: `BE/fleet/service/FleetImportService.java` (kalıp), `BE/crm/**`, `BE/shipment/**` (tarife), `FE/pages/importSamples.ts`.

**P5-F0 — İskelet** · hat F1 · sonnet
- Rotalar, menü öğeleri ve i18n ad alanları: Personel, Günlük Kur, Eksikler raporu, içe aktarma sayfaları. Boş sayfa bileşenleri. Kabul: rotalar açılıyor, izinle gizleniyor; mevcut testler yeşil.

**P5-F1 — "Şube" → "İş Yeri" terimi** · 4.3-T · hat F1 · sonnet
- MUI ekranlarında kaydın adı "İş Yeri"; "Şube" yalnız üst gruplama. Yalnız görünen metin (i18n değerleri) değişir; anahtar ve API alan adları değişmez. e2e ve vitest seçicileri güncellenir.
- Kabul: (1) `FE/locales` içinde iş yeri kaydını "Şube" diye anan değer kalmadı (tarama testi); (2) ZTO ekranları değişmedi; (3) etkilenen vitest dosyaları yeşil.

**P5-F2a — T3 ortak katman + durum ikonu** · T3 · hat F2 · opus
- Kutu (bölüm) bileşeni, sayfa başlığı + kırıntı yolu, tablo yüzeyi; `MissingStatusIcon` (sarı/kırmızı uyarı ikonu, tooltip'te eksiklerin listesi, klavye ile erişilebilir) ve ortak "Durum" süzgeç tanımı.
- Kabul: (1) bileşenler tema belirteçlerini kullanıyor, sabit renk yok; (2) ikon tooltip'i ekran okuyucuda okunuyor; (3) birim testleri; (4) mevcut görsel taban görüntüleri yalnız beklenen yerlerde değişti.
- Dosyalar: `FE/components/**`, `FE/theme.ts`.

**P5-F2b — T3 beş ekran** · T3 · hat F2 · opus
- Ana sayfa, sefer listesi, sefer detayı, yeni sefer formu, kârlılık raporu yeni katmana tam geçer. Önce/sonra ekran görüntüleri onayınıza sunulur; onay beklenmeden devam edilir, itirazlar Paket 13'te işlenir.
- Dosyalar: `FE/pages/HomePage.tsx`, `FE/pages/operations/ShipmentsPage.tsx`, `ShipmentDetailPage.tsx`, `NewShipmentDialog.tsx`, `FE/pages/reports/ProfitabilityReportPage.tsx`.

**P5-F3 — İzin ve günlük kur ekranları** · 1.25, 9.23, 1.21, 1.32 · hat F1 · sonnet
- Rol ekranında yeni izinler; korumalı izin sahip dışındakine kilitli görünür. Günlük Kur ekranı: tarih, TCMB kuru, "elle kur" alanı, kimin ne zaman set ettiği. Gider formlarında döviz seçilince kur alanı (boşsa günün kuru), döviz tutar ve TL karşılığı birlikte.
- Kabul: izinsiz kullanıcıda tutar sütunları hiç çizilmiyor; elle kur kaydedilince gider formunda o kur öneriliyor; vitest.

**P5-F4 — Eksik durum ikonunun listelere yayılımı** · 1.10, 1.12, R.68, R.17 · hat F2 · sonnet
- Sefer, araç, sürücü, personel ve cari listelerinde ikon sütunu + tooltip + "Durum" ve "Eksik türü" süzgeci; aynı ikon çekmece başlığında. "Eksikler" raporu: varlık türüne göre gruplu, satırdan ilgili karta gidiş.
- Teslim adımında **isteğe bağlı** belge yükleme alanı açılır; yüklenmezse teslim tamamlanır, sarı uyarı yanar (1.12).
- Kabul: (1) beş listede ikon ve süzgeç; (2) eksik giderilince ikon aynı oturumda kayboluyor; (3) belge yüklemeden teslim tamamlanıyor; (4) 390 px'te ikon sütunu taşmıyor.
- Dosyalar: `FE/pages/operations/ShipmentsPage.tsx`, `PodSection.tsx`, `FE/pages/fleet/VehiclesPage.tsx`, `DriversPage.tsx`, `FE/pages/crm/**`, `FE/pages/reports/**`.

**P5-F5 — Personel listesi ve kartı** · 9.12, 9.14 · hat F1 · sonnet
- Dinamik süzgeçli liste (şirket, iş yeri, görev, durum, sürücü mü), çekmecede kart; "Sürücülerden personel üret" düğmesi; T.C. no / IBAN maskeli, "göster" ayrı izinle.

**P5-F6 — İçe aktarma ekranı** · 3.7 · hat F2 · sonnet
- "Şablonu indir (.csv)" → dosya seç → önizleme (geçerli/hatalı satır sayısı, hata nedeni) → "Yükle". Müşteri kartı ve tarife için iki sekme. Kalıp: `FE/pages/fleet/FleetImportPage.tsx`.

---

### Paket 6 — Sefer, fatura, onay (P1, Kapı-1'in ikinci yarısı)
**Kapsam:** 1.11, 1.19, 1.22, 1.23, 1.26, 1.38, 1.40 (yansıtma kalanı), 4.1 (yalın), 4.2, 4.3, 11.1, 11.2 (Ödeme Onay), 11.3, 11.12, 11.19, 11.25, 11.26, 11.32, 13.13.
**Sıra:** B1 → B2 → B3 → B4 → B5 → B6 → B7 → B8 → B9 → B10. Ön yüz: F0 → (F1 ‖ F2 ‖ Z1) → (F3 ‖ F4 ‖ Z2) → Z3.
**Bağımlılık:** P5-B1 (izin), P5-B2 (kur), P5-B5 (eksik durum). Paket sonunda **Kapı-1 duman e2e** (6 senaryo).

**P6-B1 — Toplu (çok seferli) fatura** · 1.11, 1.23, 1.40 · V64 · hat B · opus
- Akış (ZF `Views/CustomerAccountPayment/Payments.cshtml`'deki "müşteri seçilince araçlar listelenir" düzeni): müşteri + şirket + para birimi seçilir → o müşterinin **faturası kesilmemiş** teslim edilmiş seferleri ve açık "müşteriden tahsil edilecek" kalemleri listelenir → seçilir → tek fatura (sefer başına bir kalem; plaka ve güzergâh açıklamada). Seçilen seferler "Faturalandı" olur, fatura no sefer satırına işlenir.
- Fatura no elle girilir (e-belge P3), fatura belgesi (PDF/görsel) yüklenebilir; yüklenmezse P5-B5 "fatura belgesi yok" uyarısı. Faturalanmış sefer listede seçilemez. İptalde tüm seferler eski durumuna döner (ters kayıt).
- Uçlar: `GET /shipments/uninvoiced?accountId&companyId&currency&from&to`, `POST /freight-invoices/bulk`, iptal.
- Kabul: (1) 3 seferli fatura cariye tek borç yazıyor, 3 sefer INVOICED; (2) farklı şirket ya da para birimindeki sefer aynı faturaya alınamıyor (409); (3) iptal 3 seferi DELIVERED'a döndürüyor ve ters kayıt yazıyor; (4) kısmi faturalanan seferin kalan yansıtma kalemi sonraki toplu faturada seçilebiliyor; (5) tek seferli mevcut fatura yolu bozulmadı.
- Dosyalar: `BE/shipment/service/TripFinanceService.java`, `RebillService.java`, `InvoiceCancelGuard.java`, `BE/shipment/domain/FreightInvoice*.java`.

**P6-B2 — Sefer belge tipleri, önizleme, kayıt izi** · 1.22, 1.26 · V65 · hat B · sonnet
- Sefer dosyasına tür (kantar fişi, teslim evrakı, arıza, fatura-fiş, diğer; firma ekleyebilir), belge no, açıklama. Önizleme için güvenli içerik ucu (görsel ve PDF). Detay yanıtlarına "oluşturan, son güncelleyen, zaman".
- Kabul: (1) beş hazır tür göçle geliyor; (2) tür P5-B5 kurallarına bağlanıyor (teslim evrakı yüklenince "teslim belgesi yok" düşer); (3) önizleme başka kiracının dosyasında 404; (4) kayıt izi sefer, araç, sürücü, cari detayında dolu.
- Dosyalar: `BE/shipment/service/ShipmentDocumentService.java`, `ShipmentFilePolicy.java`, `BE/files/**`, `BE/fleet/service/PersonnelDocumentTypeService.java` (kalıp).

**P6-B3 — Sefer hareketleri ve sefer tahsilatı** · 1.19 · göç yok · hat B · opus
- Sefere bağlı tüm para hareketleri (gider, alış faturası, navlun faturası, tahsilat, avans, paylar) tek kronolojik uçta. Sefer çekmecesinden tahsilat: mevcut tahsilat yolu sefer bağıyla çağrılır; düzeltme ters kayıtla.
- Kabul: (1) liste toplamı sefer kâr kartıyla aynı; (2) tahsilat `SettlementService` üzerinden, yeni defter yolu yok; (3) izinsiz kullanıcıda tutarlar yok; (4) ters kayıt listede eşleşmiş çift olarak görünüyor.
- Dosyalar: `BE/shipment/service/TripFinanceService.java`, `LinkableExpenseService.java`, `BE/finance/service/SettlementService.java`.

**P6-B4 — Etap taşıma bilgileri** · 1.38 · V66 · hat B · sonnet
- Etapta taşıma şekli (karayolu, denizyolu/Ro-Ro, demiryolu, havayolu) + ZF `Models/ZT/SalesTruck.cs` ve `Views/SalesProduct/SalesTruckAdd.cshtml`'deki araç bilgileri. Ajan önce mevcut alan eşlemesini çıkarır, **yalnız eksik olanı** ekler: konteyner no ve tipi, konşimento tipi, sigorta tipi, transit belge tipi, gümrük müdürlüğü, çıkış kapısı gümrük müdürlüğü, takip no / takip firması / takip bağlantısı, parti no, teslim no, boş ve dolu kantar ağırlığı + tarihleri, palet ve koli adedi, net/brüt kg, ikinci nakliye firması ve bedeli, gemi kalkış tarihi.
- Kabul: (1) eşleme tablosu raporda; (2) alanların tümü isteğe bağlı; (3) taşıma şekli sefer listesinde süzgeç; (4) gümrük modülündeki mevcut alanlar çoğaltılmadı.
- Dosyalar: `BE/shipment/domain/**`, `BE/shipment/service/DispatchService.java`, `BE/customs/**` (yalnız okuma).

**P6-B5 — Onay akışı, ödeme izi, dekont** · 11.1, 11.32 (dekont) · V67 · hat B · opus
- Senaryo: her kullanıcı (sürücü dahil) açıklamasıyla **talep** girer (avans, masraf, ödeme talebi) → patron ve finans (`FINANCE_APPROVE`) onay kutusunda görür → onaylar → ödemeyi yapar → **dekont yükler**. Her kayıtta "onaylayan" ve "ödemeyi giren" adı görünür. Patron ya da finans kendi girdiği ödemeyi doğrudan yapar (onaylayan = ödeyen).
- Yeni yazma modeli açılmaz: **birleşik onay kutusu sorgusu** mevcut kaynakları toplar (sürücü avans talebi, onay bekleyen masraf, ödeme planı satırı); onay/ödeme işlemi kaynağın kendi servisine gider. Ortak iz: `payment_evidence` (kaynak türü + kimliği, dekont dosyası, onaylayan, ödeyen). Firma ayarı: tutar eşiği (altı onaysız), ikinci onay düzeyi (yazılır, kapalı başlar).
- Durumlar ZF `PaymentApproval` ile aynı adlarla: Beklemede → Onay Bekliyor → Onaylandı → Talimat Verildi → Tamamlandı / Reddedildi.
- Kabul: (1) sürücünün avans talebi ve masrafı aynı kutuda; (2) onaysız ödeme denemesi 409, eşik altı doğrudan; (3) dekont olmadan ödeme tamamlanıyor ama "dekont yok" uyarısı (P5-B5) yanıyor; (4) ödeme açıklamasında ödeyen, kayıtta onaylayan adı; (5) eşzamanlı iki onay tek sonuç veriyor (IT).
- Dosyalar: `BE/finance/service/PaymentPlanService.java`, `PlanDecisionEvent.java`, `BE/fleet/service/DriverAdvanceRequestService.java`, `BE/driverapp/service/DriverExpenseReviewService.java`, `BE/files/**`.

**P6-B6 — Finans tutarlılığı ve arka uç düzeltmeleri** · 11.25, 11.26 · V68 · hat B · opus
- Etap başına tek etkin taşeron satırı (kısmi tekil dizin + veri denetimi); eşzamanlı ödemede cari kilidi; Türkçe İ/ı karşılaştırması; cari taşıma geri alma tarihi; çek önizlemesinde gereksiz zorunluluk; yavaş kur farkı sorgusu; eşzamanlı istek yanıtı (409, 500 değil).
- Kabul: her madde için ayrı test; göç veri dolu kiracıda çift etkin satır varsa açık hata ile durur ve satırları listeler.
- Dosyalar: `BE/shipment/service/SubcontractCostService.java`, `BE/finance/service/AccountTransferService.java`, `FxDifferenceService.java`, `InstrumentService.java`, `SettlementService.java`.

**P6-B7 — Ödeme uyarıları, alt toplam, tam dışa aktarım** · 11.3, 11.12, 13.13 · göç yok · hat B · sonnet
- Borçtan fazla ödeme ve eksik fatura uyarısı tüm ödeme yollarında aynı servisten (uyarı, engel değil; plan ödemesinde de). Kasa/banka hareket raporunda hesap bazlı alt toplam + genel toplam (PDF, Excel). ZTO tabloları için **süzgeçli tüm satırları** veren sunucu dışa aktarım ucu.
- Kabul: (1) üç ödeme yolu aynı uyarı kodunu dönüyor; (2) alt toplamlar genel toplama eşit (IT); (3) 500 satırlık ekstre tek dosyada tam; (4) dışa aktarım formül enjeksiyonuna karşı kaçışlı.
- Dosyalar: `BE/finance/service/SettlementWarningService.java`, `FundQueryService.java`, `FinanceReportService.java`, `BE/reporting/service/TableExporter.java`.

**P6-B8 — Taşeron yakıt avansı** · 11.19 · V69 · hat B · opus
- Taşerona verilen yakıt ya da nakit avansın etaba bağlanması; hakedişten mahsup Paket 4b'deki taşeron payı ("bakiyeden düş") yoluyla.
- Kabul: (1) avans taşeron carisinde borç, fon hareketi tek; (2) hakedişte mahsup sonrası bakiye doğru; (3) etap iptalinde avans açıkta kalıyor ve uyarı veriyor; (4) çift gönderim tek kayıt.
- Dosyalar: `BE/costshare/**`, `BE/shipment/service/SubcontractCostService.java`.

**P6-B9 — Takım öneri ucu (yalın)** · 4.1 · göç yok · hat B · sonnet
- Sefer kaydedilmeden güzergâh + tarih + yük ile sıralı öneri: önce aracın sabit sürücüsüyle hazır takım, sonra diğerleri. Mevcut çakışma ve belge denetimi yeniden kullanılır; uygun olmayan nedeniyle döner. Puan sıralaması P10-B6'da eklenir.
- Kabul: çakışan araç "uygun değil: seferde" ile altta; belgesi dolmuş sürücü nedeniyle işaretli; sonuç 80 araçta < 500 ms (yerel).
- Dosyalar: `BE/fleet/service/AssignmentService.java`, `ResourceBusyProvider.java`, `BE/shipment/service/DispatchService.java`.

**P6-B10 — Araç operasyon durumu** · 4.3 · V70 · hat B · sonnet
- Araç durumu = türetilmiş + elle üst yazım: `Yüklü yolda`, `Boşaltıldı – müsait` (konum: son teslim noktası), `Boş dönüşte` (hedef notu), `Garajda – müsait`, `Bakımda`, `Kullanım dışı`. Teslimde otomatik "Boşaltıldı – müsait". Yönetici/operasyon elle "Boş dönüşte" ya da "Garajda" seçer (not + zaman + kim). Yeni atamada elle durum sıfırlanır.
- Öneride "yolda gelen" araç: planlanan teslim saati ve yeriyle listelenir.
- Kabul: (1) teslimden sonra araç öneride "müsait (İzmir)" olarak çıkıyor; (2) elle "boş dönüşte" seçimi listede süzgeç; (3) yeni sefer atanınca durum "yüklü yolda"ya dönüyor; (4) durum değişikliği denetimde.
- Kısa öneri notu §3.9'da.

**P6-F0 — İskelet** · hat F1 · sonnet — Toplu Fatura, Onay kutusu (MUI yedeği), araç durumu rotaları ve menüleri.

**P6-F1 — Toplu fatura ekranı** · 1.11, 1.23 · hat F1 · opus
- Üstte müşteri, şirket, para birimi, tarih aralığı; altta faturasız seferler (seçim kutusu, "tümünü seç", seçili toplam), ayrı bölümde "müşteriden tahsil edilecekler"; sağda fatura no, tarih, vade, belge yükleme, önizleme; "Faturayı kes". Sefer listesinde "fatura durumu" sütunu ve süzgeci.
- Kabul: seçim değiştikçe toplam anında; faturalanmış sefer listede yok; belge yüklenmeden kesilince sarı uyarı; vitest akış testi.
- Dosyalar: yeni `FE/pages/operations/BulkInvoicePage.tsx`, `InvoiceDialogs.tsx`, `RebillablesPage.tsx`.

**P6-F2 — Sefer çekmecesi: Hareketler, belgeler, kayıt izi** · 1.19, 1.22, 1.26 · hat F2 · sonnet
- "Hareketler" sekmesi (tek liste, tür süzgeci, "Tahsilat ekle"); belge yüklemede tür + belge no + açıklama, görsel/PDF önizleme; tüm çekmecelerin altında "Oluşturan · Son güncelleyen · zaman" satırı (ortak bileşen).
- Dosyalar: `FE/pages/operations/ShipmentDrawer.tsx`, `FinanceSections.tsx`, `FE/components/**`.

**P6-F3 — Etap formu alanları** · 1.38 · hat F1 · sonnet
- Taşıma şekli seçimi görünür; diğer alanlar "Taşıma ayrıntıları" açılır bölümünde gruplu (konteyner, gümrük, kantar, takip). Uluslararası seferde bölüm açık gelir. Dosya: `FE/pages/operations/LegsSection.tsx`.

**P6-F4 — Öneri paneli ve araç durumu** · 4.2, 4.3 · hat F2 · sonnet
- Yeni sefer formunun sağında panel: ilk üç öneri, "tümünü göster", uygun olmayanlar nedeniyle altta, tek tıkla atama. Araç listesinde durum çipi + süzgeç; araç çekmecesinde "Durumu ayarla" (boş dönüşte / garajda + not).
- Dosyalar: `FE/pages/operations/NewShipmentDialog.tsx`, `FE/pages/fleet/VehiclesPage.tsx`, `VehicleDrawer.tsx`, `AvailabilityPage.tsx`.

**P6-Z1 — ZTO Ödeme Onay panosu (liste)** · 11.2 · hat Z · opus
- ZF `Views/PaymentApproval/Index.cshtml` (4.299 satır) birebir görünüm: süzgeçler (iş yeri, şube, durum, kayıt tipi, kaynak, tarih), tablo, durum sekmeleri, "Seçilenleri Onaya Gönder", Excel. Veri P6-B5 onay kutusundan. `navItems.ts`'te `odeme-onay` `implemented: true`.
- Kabul: (1) özgün ekranla yan yana ekran görüntüsü; (2) kayıt tipi sütununda avans, masraf, ödeme talebi ayrımı (plan satırı yok — karar 8); (3) onay izni olmayan kullanıcı düğmeleri görmüyor; (4) MUI "Ödeme Planı" menü öğesi gizli (karar 8).
- Dosyalar: yeni `FE/zto/finans/pages/paymentApproval/**`, `FE/zto/finans/navItems.ts`.

**P6-Z2 — ZTO Ödeme Onay modalları** · 11.2, 11.1 · hat Z · opus
- Onayla / Reddet, "Talimat Ver" (alıcı hesap, IBAN seçimi, "kendim girmek istiyorum"), "Ödemeyi Kaydet" (banka/kasa, tarih, tutar, açıklama, **dekont yükleme**), talimat detayı. Satırda onaylayan ve ödeyen adı.
- Kabul: uçtan uca: talep → onaya gönder → onayla → talimat → ödeme + dekont → "Tamamlandı"; her adım e2e duman senaryosunda.

**P6-Z3 — ZTO Masraf Türleri ekranı** · 11.32 · hat Z · sonnet
- ZF `Views/ExpenseTypes` görünümüyle tür ekleme/düzenleme/pasife alma; Paket 4b türleri (geçiş, ceza, yıkama, otopark) listede. Kullanılan tür silinemez, pasife alınır.

---

### Paket 7 — Filo izlenebilirliği ve zimmet (P1)
**Kapsam:** 2.2, 7.1–7.9, 7.13, 7.14, 7.20–7.23, 8.1–8.3, 8.5 (liste), 9.26 (ceza/hasar yarısı), 1.40 (araç masraf sekmesi).
**Sıra:** B1 → B2 → B3 → B4 → B5 → B6 → B7. Ön yüz: F0 → (F1 ‖ F2) → (F3 ‖ F4) → F5.
**Bağımlılık:** P5-B2 (kur), P5-B4 (personel), P6-B5 (dekont). B2, B1'e; B3, B2'ye bağlı.

**P7-B1 — Yakıt girişi: depo, istasyon, ekstre, km** · 7.21, 7.22, 7.23, 2.2 · V71 · hat B · opus
- Araçta **depo kapasitesi (L)**; yakıt alımında "depo dolmadı" işareti; anormal tüketim eşiği firma ayarı (bugün sabit %25). Kapasiteyi aşan litre girişi uyarı verir.
- **İstasyon kartı:** ad, marka, il/ilçe, bağlı tedarikçi carisi, **iskonto oranı (%)** ve anlaşma notu (fiyat anlaşması yok). Yakıt girişinde aramalı liste.
- **Ödeme:** şirket hesabından/veresiye → istasyon carisine alacak ( borçluyuz); sürücü nakit ödedi → sürücü carisine alacak (Paket 4b yolu). UTTS yalnız tüketim kaydı.
- **Yakıt ekstresi girişi:** istasyon + dönem seçilir, satırlar plaka + tarih + litre + tutar olarak tablo halinde girilir; her satır araca bağlanır, km isteğe bağlı. Aynı fiş/aynı satır ikinci kez girilemez.
- Gider girişindeki km, km geçmişine `EXPENSE` kaynağıyla düşer; aynı gün iki etabın sayaç sırası etap saatine göre kurulur (2.2).
- Kabul: (1) 20 satırlık ekstre tek işlemde 20 araç gideri ve istasyon carisinde tek toplam; (2) çift satır 409; (3) kısmi dolum tüketim hesabında bir sonraki tam doluma kadar birleşiyor; (4) gider km'si km geçmişinde, geriye giden km uyarı; (5) sürücü nakit ödemesi sürücü carisinde alacak.
- Dosyalar: `BE/fleet/service/VehicleExpenseService.java`, `ExpenseReceiptGuard.java`, `OdometerService.java`, `BE/fleet/domain/VehicleExpense.java`, `FleetTypes.java`.

**P7-B2 — Yakıt paylaştırma ve tüketim göstergeleri** · 7.2, 7.3, 7.4, 7.7 · göç yok · hat B · opus
- Bir deponun seferlere **km oranında** paylaştırılması (karar 32); sefer satırında litre, tutar, L/100 km; ortalama TL/L ve yakıt TL/km.
- **Sürücü tüketim ortalaması yalnız seferlerden** hesaplanır: sürücünün etaplarına paylaşan litre ÷ o etapların km'si. **Sefer dışı yakıt hiçbir sürücüye yazılmaz, araçta kalır** (yanıtınız 7.7). Aracın sefer listesinde her satırda sürücü ve sürücünün o araçtaki tüketim ortalaması.
- Kabul: (1) iki sefere yayılan depoda paylar km oranında ve toplamı depoya eşit; (2) sefersiz dönemin yakıtı sürücü ortalamasını değiştirmiyor; (3) araç toplam tüketimi sefer + sefer dışı; (4) hesap saklı değil, sorguda; 1 yıllık veride < 1 sn (yerel).
- Dosyalar: `BE/fleet/service/FleetInsightService.java`, `VehicleExpenseTripLink.java`, `BE/shipment/service/VehicleExpenseTripLinker.java`.

**P7-B3 — Araç ve şoför dökümü** · 7.1, 7.2, 7.5, 7.6 · göç yok · hat B · sonnet
- Araç dökümü: sefer, yakıt, bakım, masraf, geçiş, ceza, zimmet tek kronolojik uç; tür ve tarih süzgeci; başlıkta km, litre, L/100 km, TL/km, gelir, net kâr. "Yalnız giderler" görünümü aynı uç (7.5). Dorse seçilince aynı uç. Araç × sürücü kırılımı.
- Şoför dökümü: sefer, masraf, avans, harcırah, prim, ceza tek liste; başlıkta toplam/ortalama km, tüketim, sefer başına masraf.
- Kabul: başlık rakamları P7-B2 ile aynı; izinsiz kullanıcıda gelir/kâr yok; sayfalı; dorse için çalışıyor.
- Dosyalar: `BE/fleet/service/FleetInsightService.java`, `DriverOverviewService.java`, `BE/fleet/web/FleetController.java`.

**P7-B4 — Ceza ve hasar/kaza kaydı** · 7.8, 9.26 · V72 · hat B · opus
- Olay: tür (trafik cezası, HGS kaçak geçiş, kaza, hasar), tarih, yer, **araç (zorunlu)**, **sürücü (o tarihteki eşlemeden önerilir, değiştirilebilir)**, tutar, indirimli ödeme son günü, ödendi mi, belge. Finans tarafı Paket 4b masraf + pay yapısı; "Sürücüye yaz" kısmi ya da tam tutarla sürücü payı açar.
- Kabul: (1) olay masrafı ve payı tek kaynakla bağlı, ayrı defter yolu yok; (2) sürücü önerisi tarihe göre doğru eşlemeden; (3) indirimli ödeme günü yaklaşınca günlük özete düşüyor; (4) sürücü payı iptali ters kayıt.
- Dosyalar: `BE/fleet/**`, `BE/costshare/**`, `BE/notification/**`.

**P7-B5 — Servis, parça, garanti, lastik, arıza** · 7.9, 7.14, 7.20 · V73 · hat B · opus
- **Servis kaydı:** tarih, km, tür, servis, parça satırları, tutar (masrafa bağlı). **Garanti bitişi varsayılan +1 yıl**, giren değiştirir. "Önceki bakımdan bu yana km" hesaplanır; **sonraki bakım km** yazılır (boşsa önceki aralıktan önerilir); süre ya da km yaklaşınca hatırlatma.
- **Lastik:** alım gider olarak kalır; ek olarak lastik kaydı (marka/ebat, seri no isteğe bağlı, adet) ve **araca takma/sökme** (tarih, km, pozisyon isteğe bağlı). Lastiğin kat ettiği km = sökme km − takma km (takılıysa güncel km). Araç durumunda "lastik kullanım km".
- **Arıza/duruş:** zaman, tür, yolda/tesiste, servise giriş–çıkış, duruş süresi, etkilenen sefer.
- Kabul: (1) garanti bitişi boş gönderilince +1 yıl; (2) iki bakım arası km doğru, sonraki bakım km'si geçilince uyarı; (3) lastik km takma–sökme ile doğru, iki araca aynı anda takılamıyor; (4) duruş süresi araç müsaitliğine yansıyor.
- Dosyalar: yeni `BE/fleet/maintenance/**`, `BE/fleet/service/OdometerService.java`, `FleetDigestSection.java`.

**P7-B6 — Poliçe, MTV ve aylara dağıtım** · 7.13 · V74 · hat B · opus
- Sigorta/kasko/MTV kaydında poliçe no, şirket, başlangıç–bitiş; kayıtla ilgili belge bitişi güncellenir. Yıllık gider araç kârlılığında **gün oranıyla aylara dağıtılır**; cari/fon kaydı tek ve ödeme tarihinde.
- Kabul: 12 aya dağıtım toplamı gidere eşit; yıl ortası satılan araçta kalan dönem ayrı; belge bitişi güncelleniyor; defter kaydı değişmiyor.

**P7-B7 — Demirbaş ve zimmet** · 8.1, 8.2, 8.3 · V75 · hat B · opus
- Demirbaş kartı: ad, kategori, seri no ya da **adet (stok)**, değer, sahibi şirket, bitiş tarihi. Zimmet: araca, dorseye ya da sürücüye; araca verirken sürücü isteğe bağlı. Kapanış: iade, kayıp, hurda — **görsel/doküman yükleme ve açıklama alanı**; kayıp ve hurdada adet **stoktan düşer**, iadede geri gelir. Kayıt silinmez.
- Kabul: (1) 10 adetlik kalemden 3 zimmet → eldeki 7; kayıpta stok 9'a iner, iadede 10'a döner; (2) seri numaralı kalem iki yere zimmetlenemez; (3) zimmet araç ve sürücü dökümünde (P7-B3) görünüyor; (4) kapanış belgesi olmayan kayıtta eksik uyarısı.
- Dosyalar: yeni `BE/fleet/asset/**`, `BE/files/**`. Görünüm kaynağı: ZF `Views/PersonnelAsset`.

**P7-F0 — İskelet** · hat F1 · sonnet — İstasyonlar, Yakıt ekstresi, Bakım/Servis, Lastikler, Arızalar, Ceza/Hasar, Demirbaş, Zimmet rotaları.

**P7-F1 — Yakıt ekranları** · 7.21–7.23 · hat F1 · sonnet
- Araç kartında depo kapasitesi; yakıt formunda istasyon araması, "depo dolmadı", ödeme şekli; **ekstre girişi** (tablo: plaka araması, tarih, litre, tutar, km; satır ekle, toplam, yapıştırarak çok satır); istasyon listesi/kartı.

**P7-F2 — Araç çekmecesi: Döküm ve Giderler** · 7.1, 7.2, 7.4, 7.5, 1.40 · hat F2 · sonnet
- "Döküm" sekmesi (başlık özetleri, tür süzgeci, tarih), "Giderler" görünümü, seferler listesinde sürücü ve tüketim ortalaması, araç × sürücü kırılımı; masraf paylarının araçta görünümü.

**P7-F3 — Şoför dökümü ve liste sütunları** · 7.6, 7.7 · hat F1 · sonnet
- Sürücü çekmecesinde üç sekmenin tek "Döküm"de birleşmesi; sürücü listesinde km, tüketim ve sefer başına masraf sütunları.

**P7-F4 — Bakım, lastik, arıza, ceza/hasar ekranları** · 7.8, 7.9, 7.14, 7.20 · hat F2 · sonnet
- Servis formu (parça satırları, garanti bitişi +1 yıl dolu gelir, sonraki bakım km), lastik takma/sökme, araç kartında "lastik kullanım km" ve "sonraki bakıma kalan km"; arıza kaydı; ceza/hasar formu ("Sürücüye yaz" tutarı).

**P7-F5 — Poliçe ve zimmet ekranları** · 7.13, 8.1–8.3, 8.5 (liste) · hat F1 · sonnet
- Poliçe alanları ve aylık dağıtım önizlemesi; demirbaş listesi/kartı; "Zimmet ver" (araç ve sürücü çekmecesinden); kapanış diyaloğu (tür, açıklama, görsel/doküman); süzgeçli zimmet listesi.

---

### Paket 8 — Sürücü finansı, raporlar, P1 kapanışı (P1)
**Kapsam:** 1.6, 1.35, R.87, 7.15, 7.17, 9.1–9.4, 9.8, 9.25, 9.27, 9.28, 2.12, 3.4, 3.9, 3.12, 11.29, D-4 ve P1 raporları (R.10, R.12, R.14, R.21, R.24, R.25, R.27, R.31, R.32, R.35, R.36, R.50, R.53 ekstre, R.54, R.63, R.72, R.75, R.76, R.77, R.78, R.81).
**Sıra:** B1 → B2 → B3 → B4 → B5 → B6 → B7 → B8. Ön yüz: F0 → (F1 ‖ F5) → (F2 ‖ F6) → (F3 ‖ F4). Sonra D1, Q1, Q2 ve P1 tam doğrulaması.
**Bağımlılık:** P5-B1 (maaş izni), P5-B4 (personel), P6-B5 (onay), P7-B1/B2 (yakıt).

**P8-B1 — Maaş tanımı** · 9.4 · V76 · hat B · opus
- Personel başına geçerlilik tarihli iki tutar: **resmi aylık net** ve **elden aylık net** (dışarıda hesaplanmış, karar 15–16). Toplu giriş ucu (tablo). Elden tutar girilirken açık sürücü borcu bilgisi döner.
- Kabul: (1) geçerlilik tarihleri çakışmıyor; (2) `PAYROLL_VIEW` yoksa uçlar 403, diğer yanıtlarda tutar yok; (3) toplu girişte 80 satır tek işlemde; (4) değişiklik denetimde, tutar değeri günlükte maskeli.
- Dosyalar: `BE/personnel/**`.

**P8-B2 — Maaş hesapla, tahakkuk ve ödeme** · 9.8, 9.3, 9.28, 9.1 · V77 · hat B · opus
- **"Maaş hesapla":** dönem (ay) + seçili personel → her biri için tanımdaki resmi ve elden tutardan **tahakkuk** (personel carisine alacak; kaynak `SALARY_ACCRUAL/satır`). O ay için tutar değiştirilebilir; değişiklik ters kayıt + yeni satır. Aynı personel + dönem + parça ikinci kez üretilmez. **Brüt/SGK/vergi hesabı yok.**
- Ödeme satırları: resmi, elden, **izin kesintisi** (gün × (resmi + elden) ÷ 30; eldenden düşer, aşan kısım borç olarak devreder — karar 39–40), **avans ve borç mahsubu** (yalnız eşleşme kaydı, yeni defter satırı yok), **prim** (tutarla; aynı personel + dönem + sefer için ikincide uyarı). Durum: "resmi ödendi, elden kaldı".
- Ödeme ZTO ödeme ekranındaki yolla (`SettlementService`), çapraz kur destekli. Paket 4b'deki basit ödemenin maaş türleri kapanır; eski kayıtlar kalır.
- Kabul: (1) 02'deki "Mehmet Ali" örneği 26.000 TL veriyor; (2) iki kez "hesapla" çift tahakkuk üretmiyor; (3) kesinti eldeni aşınca elden 0, fark sonraki aya borç; (4) avans mahsubu açık avansı kapatıyor, cari bakiyesi değişmiyor; (5) tüm uçlar `PAYROLL_MANAGE` ister.
- Dosyalar: `BE/personnel/**`, `BE/fleet/service/DriverPaymentService.java`, `DriverAdvanceService.java`, `BE/finance/service/SettlementService.java`, `LedgerService.java` (yalnız çağrı).

**P8-B3 — Harcırah tarifesi** · 9.2 · V78 · hat B · opus
- Gün başı ve sefer başı, yurt içi ve yurt dışı tarifeler; yurt dışı **dövizle** (varsayılan USD; EUR ve RUB seçilebilir). Sefer teslim edilince öneri hesaplanır, elle düzeltilir, onaylanınca sürücü carisine dövizli alacak. Ödeme ZTO ödeme ekranından, **çapraz kur** ile; sefer avansıyla mahsup.
- Kabul: (1) 5 günlük yurt dışı seferde öneri = 5 × günlük tarife; (2) USD hak edişin TL ödemesi çapraz kurla kapanıyor; (3) aynı sefer için ikinci hak ediş üretilmiyor; (4) RUB para birimi listesinde ve TCMB kuru geliyor.
- Dosyalar: `BE/personnel/**`, `BE/shipment/service/ShipmentTransitions.java`, `BE/finance/service/ExchangeRateService.java`.

**P8-B4 — Sürücü özet kartları ve "Hesabım" verisi** · 9.25, 9.27 · göç yok · hat B · sonnet
- Seçili aralıkta (varsayılan son 3 ay) toplam maaş, harcırah, prim, kalan maaş (resmi/elden ayrı), yapılan ödeme, açık avans, açık borç. Sürücü uçları: "Kazançlarım", "Zimmetim"; sefer listesinde **geçmiş ve planlanan seferler gideceği adresle** (durak adı, adres, il/ilçe; fiyat ve cari yok).
- Kabul: sürücü yalnız kendi verisini görüyor (başkası 404); ofis ucunda maaş alanları `PAYROLL_VIEW` ister; kartlar ekstreyle aynı toplamı veriyor.
- Dosyalar: `BE/driverapp/**`, `BE/fleet/service/CurrentDriver.java`, `DriverOverviewService.java`.

**P8-B5 — Kârlılık hesap tabanı** · 1.6, 1.35, R.87 · göç yok · hat B · opus
- Faturası kesilmemiş seferler "tahmini" olarak (faturalı ve tahmini ayrı sütun, toplamda birlikte); araç kırılımında dorse. Tüm giderler **KDV hariç tek taban**; sefer kartı ile maliyet tablosu aynı rakam. Çok etaplı seferde gelir ve gider etaplara **km oranında** dağıtılır.
- Kabul: (1) aynı sefer için sefer kartı, araç kârlılığı ve müşteri kârlılığı aynı net kârı veriyor (IT); (2) etap payları toplamı sefer toplamına eşit; (3) tahmini sütun fatura kesilince faturalıya geçiyor; (4) iptal bedelli sefer kuralı (O-33) bozulmadı.
- Dosyalar: `BE/reporting/service/ReportService.java`, `ForecastCalculator.java`, `BE/shipment/service/TripFinanceService.java`.

**P8-B6 — Sefer ve müşteri raporları** · 7.17, R.10, R.12, R.14, R.21, R.75, R.76, R.77, R.78, R.81 · göç yok · hat B · sonnet
- R.10 sefer dökümü (ek sütunlar + Excel), R.12 kırılımlı kârlılık ve tonaj, R.14 zamanında yükleme/teslim, R.21 teklif dönüşüm, R.75 müşteri kârlılığı ve tahsil davranışı, R.76 geçiş belgesi kota, R.77 günlük araç durumu (sabah listesi; P6-B10 durumlarıyla), R.78 planlanmamış yük ve iptaller, R.81 şirket/şube/iş yeri kârlılığı.
- Kabul: her rapor için bir IT (bilinen veri → beklenen toplam); mali sütunlar izne bağlı; hepsi ortak süzgeç ve dışa aktarım sözleşmesinde.

**P8-B7 — Araç, yakıt, bakım raporları** · 7.15, R.24, R.25, R.27, R.31, R.32, R.35, R.36, R.72 · göç yok · hat B · sonnet
- R.24 birleşik araç kârlılık (gelir, gider türü sütunları, L/100 km, net kâr; P7-B6 dağıtımı dahil), R.25 araç dökümü, R.27 envanter, R.72 araca göre sefer ve araç × sürücü, R.31 yakıt alım dökümü (plaka, litre, tutar, istasyon, ödeme şekli), R.32 tüketim ve fiyat, R.35 bakım planı uyumu, R.36 bakım-onarım gider dökümü.
- Kabul: R.24 toplamı P8-B5 ile aynı; R.31 toplamı istasyon cari hareketleriyle aynı (IT).

**P8-B8 — Finans ve uyumluluk raporları** · R.50, R.53 (ekstre), R.54, R.63 · göç yok · hat B · sonnet
- Yaşlandırma ve ödeme takvimi, cari ekstre, günlük ödeme/tahsilat ve banka/kasa hareketi, belge takvimi (araç, sürücü, firma). Eksik sütun ve süzgeçler tamamlanır; tümü P6-B7 tam dışa aktarımını kullanır.

**P8-F0 — İskelet** · hat F1 · sonnet — Maaş tanımı, Maaş hesapla, Harcırah tarifesi, yeni rapor rotaları.

**P8-F1 — Maaş tanımı ekranı** · 9.4, 9.23 · hat F1 · sonnet
- **Dinamik süzgeçli** liste (şirket, iş yeri, görev, tanımı olan/olmayan), tabloda satır içi düzenleme (resmi, elden, geçerlilik), elden hücresinde açık borç notu. Yalnız `PAYROLL_VIEW` sahibine menüde görünür.

**P8-F2 — Maaş hesapla ve ödeme ekranı** · 9.8, 9.3, 9.28, 9.1 · hat F2 · opus
- Akış ZF `Views/PersonnelSalary/CreateBulk.cshtml` gibi: **"Maaş hesapla" düğmesi → dönem seçimi → personel satırlarında seçim kutuları + "Tümünü seç" → "Gönder"**. Sonuç listesi: personel, resmi, elden, kesinti, avans mahsubu, prim, ödenen, kalan, durum (brüt/SGK/vergi sütunları yok). Satırdan "Öde" → ödeme diyaloğu (parça seçimi, prim satırı, banka/kasa, dekont).
- Kabul: akış vitest'i; seçim sayısı ve toplam anında; çift gönderimde düğme kilitli; izinsiz kullanıcıda rota yok.

**P8-F3 — Harcırah ekranları** · 9.2 · hat F1 · sonnet — Tarife tanımı, sefer çekmecesinde harcırah önerisi ve onayı, döviz + TL karşılığı.

**P8-F4 — Sürücü özet kartları ve "Hesabım" sekmeleri** · 9.25, 9.27 · hat F2 · sonnet
- Sürücü çekmecesi "Ekstre" üstünde özet kartlar (karta tıklayınca ekstre süzülür). `/hesabim`: "Kazançlarım", "Zimmetim"; "Seferlerim"de planlanan ve geçmiş seferler **adresle**, koordinat varsa harita bağlantısı.
- Dosyalar: `FE/pages/fleet/DriverDrawer.tsx`, `FE/pages/selfservice/**`.

**P8-F5, P8-F6 — Rapor ekranları** · hat F1 ve F2 · sonnet
- F5: sefer ve müşteri raporları (P8-B6). F6: araç, yakıt, bakım, finans raporları (P8-B7, B8). Ortak süzgeç çubuğu, toplam satırı, Excel düğmesi. Dosyalar: `FE/pages/reports/**`, `FE/pages/fleet/FleetReportsPage.tsx`.

**P8-D1 — Karar listesi ve kurulum notu** · 3.12, D-4 · hat D · sonnet
- Faz 12.1–12.8'de size sorulmadan alınan kararların "evet / hayır / değişsin" listesi (muhasebeyi etkileyenler işaretli); kurulum belgesine sürüm numarası notu. Ajanın okuduğu tek kaynak: `docs/fazlar/FAZ_12_*.md` uygulama notları.

**P8-Q1 — Tarayıcı turları** · 3.4, 3.9, 2.12 · hat D · sonnet
- Uçtan uca: bir yurt içi, bir uluslararası, bir taşeronlu sefer (teklif → sefer → atama → teslim → toplu fatura → tahsilat). Denenmemiş ekranlar turu (2FA, rol, çek/senet, transfer, çok etap, gümrük, PDF'ler; depo hariç). Taşeron seferinde ZTO "Sevk Nakliye Masrafları" ayrıntı sütunlarının (plaka, dorse, şoför, telefon) dolduğu doğrulanır.
- Çıktı: bulgu listesi (yüksek/orta olanlar düzeltme ajanına, küçükler Paket 13'e).

**P8-Q2 — ZTO birebirlik denetimi** · 11.29 · hat Z · sonnet
- Her ZTO finans sayfası özgün ZF ekranıyla karşılaştırılır (karar 7'ye göre yan yana ekran görüntüsü ya da statik karşılaştırma). Çıktı: sayfa başına fark listesi; hangilerinin düzeltileceğini siz seçersiniz, düzeltmeler Paket 13'te.

**P1 kapanışı:** tam `verify -Pcoverage`, ön yüz tam doğrulama, PG15, tam e2e, `ui-audit`, Fable incelemesi, düzeltme ajanı.

---

### Paket 9 — Sefer, satış ve finans tamamlayıcıları (P2)
**Kapsam:** 0.15, 1.8, 1.9, 1.17, 1.20, 1.24, 1.27, 1.29, 1.31, 1.36, 1.37, 2.6, 3.8, 3.16, 11.5, 11.30, 11.31, 11.34, 11.35, D-14, R.15, G-8 (görünen ad).
**Sıra:** B1 → … → B9. Ön yüz: F0 → (F1 ‖ F2 ‖ Z1) → (F3 ‖ F4).

- **P9-F0 — Görünen ad "ZTO Lojistik" + iskelet** · G-8 · hat F1 · sonnet — §6'daki sınırlarla; "görünen metinde Blackrose geçmez" tarama testi.
- **P9-B1 — Silme denetimi ve değişiklik günlüğü** · 1.8, 1.9 · V79 · sonnet — Silinen etap, gider, belge denetim günlüğünde; mesafe satırı pasife alınır. Araç, sürücü, tarife için alan düzeyi günlük (kişisel alanda değer yazılmaz, yalnız "değişti"). Kabul: her silme yolu için olay; günlük sefer günlüğüyle aynı yapıda.
- **P9-B2 — Durak formu, durak masrafı, bekleme** · 1.17, R.15 · V80 · opus — Yeni sefer en çok 3 durakla açılır. Her durakta isteğe bağlı **müşteriye yazılacak masraf**. **Bekleme: saat + saat ücreti → tutar**; müşteri masraflarına ve **toplam sefer alacağına** eklenir, R.15'te saat ve ücretle görünür. Kabul: bekleme tutarı toplu faturada kalem; sefer alacağı = navlun + bekleme + yansıtılan masraflar.
- **P9-B3 — Sefer giderinde net/KDV ve komisyon** · 1.20 · V81 · opus — Net ve KDV ayrı, komisyon türü, harcırahta etap sürücüsünün carisi kendiliğinden, kâr kartında gider türü kırılımı. P8-B5 tabanını değiştirmez.
- **P9-B4 — Müşteri fiyat çarpanı** · 1.29 · V82 · opus — Müşteri kartında **sabit yüzde iskonto ya da zam**; tarife fiyatına otomatik uygulanır, teklif ve seferde "tarife – iskonto = fiyat" ayrı görünür. Kabul: %5 iskontolu müşteride öneri fiyat doğru; elle fiyat yazılırsa çarpan uygulanmaz; sözleşme fiyatı önceliklidir.
- **P9-B5 — Faturasız seferde ek kayıt, mükerrer uyarısı, iş yeri kapsamı** · 1.31, 1.37, 1.36 · göç yok · opus — **Faturası kesilmemiş tüm seferlere** (kapanmış olsa da) masraf/gider/gelir eklenebilir; fatura kesmeden önce önizleme. Yeni teklif/sefer kaydında **aynı gün + aynı müşteri + aynı çıkış ve varış şehri** başka iş yerinde varsa uyarı: "… iş yerinde aynı sefer tanımı var. Emin misiniz?" (onayla geçilir). Kısıtlı kullanıcı denetim günlüğü ve CRM'de yalnız kendi iş yerini görür.
- **P9-B6 — Kullanıcı alanları, içe aktarma ekleri, kiracı türü** · 3.8, 2.6, D-14, 3.16 · V83 + admin V12 · sonnet — Kullanıcı kodu ve cep telefonu; filo içe aktarmasında "eşleşirse güncelle" ve sürücü belgesi sütunları; araç liste yanıtından piyasa şoförü telefonu çıkar; konsolda kiracı türü, "gerçek" seçilince demo ibareleri gizlenir.
- **P9-B7 — Cari döviz çevirme ve otomatik eşleştirme** · 11.35, 11.5 · V84 · opus — Dövizli bakiyeyi seçilen kurla çeviren iki bacaklı belge. MUI tahsilatı açık faturalara en eski vadeden dağıtır, fatura "ödendi" olur (ZTO modalındaki mantık).
- **P9-B8 — Zamanlanmış iş güvencesi ve bildirimler** · 0.15, 11.34 · V85 · opus — İşler birbirini tıkamaz, iki kez çalışmaz (iş başına kilit + ayrı havuz + zaman aşımı). Günlük özete çek/senet vadesi bölümü. Paket 10'daki dış çağrılardan önce bitmiş olmalı.
- **P9-B9 — Müşteri sefer icmali ve kârlılık kırılımları** · 1.24, 1.27 · göç yok · sonnet — Logolu icmal/mutabakat PDF'i (tarih, güzergâh, plaka, tutar, faturalı/faturasız). Kârlılıkta tonaj, yükleme/teslim noktası kırılımı ve **km başına yakıt tüketimi**.
- **P9-F1** durak satırları, bekleme alanları (sonnet) · **P9-F2** "Günlük" sekmeleri, ek gider/gelir ve fatura önizleme (sonnet) · **P9-F3** müşteri kartında iskonto, mükerrer uyarı diyaloğu (sonnet) · **P9-F4** kullanıcı alanları, içe aktarma seçenekleri, döviz çevirme ekranı (sonnet).
- **P9-Z1 — ZTO cari eksikleri ve Müşteri Alacakları** · 11.30, 11.31 · hat Z · opus — Son 30 Hareket grafiği, sezon devri öncesi bakiye, ayrıntılı ekstrede indirim ve diğer vergiler, taşınan satırda kaynak cari kodu; `musteri-alacaklari` ekranı ZF görünümüyle.

### Paket 10 — Atama puanı ve uygunluk (P2; araç takip P3'e — karar 6)
**Kapsam:** 0.18, 4.3 (konumdan durum), 4.4, 4.5, 4.6, 4.8, 5.1–5.6, 5.8, 5.9, 5.11, 7.11, 7.16, R.16, R.26, R.30, R.40.
**Sıra:** B5 (konumdan bağımsız, önce) → B1 → B2 → B3 → B4 → B6. Ön yüz: F0 → (F1 ‖ F4) → (F2 ‖ F3).
**Bağımlılık:** P9-B8. **Karar 6:** bu pakette yalnız P10-B5, P10-B6 ve P10-F4 yapılır; P10-B1–B4 ve P10-F1–F3 (Arvento, konum, harita, tahmini varış, konumdan durum) **P3'e ertelendi** — aşağıda başvuru için duruyor; atanmış göç numaraları kullanılmaz, sıradaki boş numara alınır.

- **P10-B1 — Takip sağlayıcı ayarı** · 5.1 · V86 · opus — Şirket başına sağlayıcı ayarı (Arvento: kullanıcı adı, PIN1, PIN2; şifreli), "bağlantıyı sına". **Her araçta sağlayıcı ve cihaz seçimi; kiracıda tek sağlayıcı tanımlıysa araçta seçili gelir.** Ayarı yalnız yönetici görür.
- **P10-B2 — Arvento bağlayıcısı ve konum saklama** · 5.2, 5.3 · V87 · opus — Tüm filonun konumu dakikada bir tek çağrıyla; plakadan cihaz eşleme önerisi. Ayrıntılı iz **60 gün**, sonrası günlük özet (km, ilk–son konum). Kabul: dış servis yavaşken diğer işler çalışıyor; 60 günden eski iz temizleniyor, özet kalıyor.
- **P10-B3 — Tahmini varış, gecikme, sağlayıcı km** · 5.5, 5.6, 5.8, 5.11, R.16 · göç yok · opus — Kaba tahmini varış (kalan mesafe ÷ ortalama hız + mola). **60 dakikayı** aşan gecikme tahmini: panoda işaret + seferi açana e-posta (müşteriye bildirim yok). Etapta Arvento km'si operasyon km'sinin yanında; **operasyon km'si boşsa Arvento km'si önerilir**, fark %10'u aşarsa işaret. Pano: bugün tamamlanan sefer ve km, ilerleme %, "son konum x dk önce". R.16 açık ve geciken seferler.
- **P10-B4 — Konumdan araç durumu, boş km, dönüş** · 4.3, 7.11, 7.16 · V88 · opus — Garaj noktası çevresine (varsayılan 500 m) giren araç "Garajda – müsait" olur; teslimden sonra ataması olmayan ve garaja yaklaşan araç için "Boş dönüşte" **önerilir** (onayla). "Boş dönüş" boş etap olarak kaydedilir (km ve yakıt sayılır); sefere dönüş durumu (boş/yüklü) ve dönüş seferi bağı; araç bazında boş dönüş oranı; yükleme/boşaltmada bekleme süresi konumdan.
- **P10-B5 — Transit süresi ve teminat hatırlatması** · 5.9 · göç yok · sonnet — Açık transit belgesi dolmadan hatırlatma; açık transit varken kapanışta uyarı (P5-B5 kuralı olarak).
- **P10-B6 — Performans puanı ve uygunluk** · 4.4, 4.5, 4.6, 4.8, R.40 · V89 · opus — 0–100 puan, her gece yenilenir; dönem son 6 ay; yalnız firmanın kendi sürücü ve araçları. Ağırlıklar firma ayarı, puana tıklanınca bileşen dökümü. Uygunluk süzgeci (araç tipi, kapasite, soğutma, ADR). P6-B9 önerisi puan sırasına geçer. Sürücüye gösterilmez.
- **P10-F1** sağlayıcı ayar ekranı, araç kartında sağlayıcı/cihaz (sonnet) · **P10-F2 — Harita** · 5.4, 0.18 (opus): açık kaynak harita bileşeni + **ücretsiz OpenStreetMap karoları** (atıf zorunlu; karo adresi ayardan değişir), filo konumu, sefer güzergâhı, geçmiş iz; CSP harita kaynaklarına göre güncellenir ve IIS'e taşınacak başlık listesi belgeye yazılır · **P10-F3** pano göstergeleri, gecikme işareti, km karşılaştırması (sonnet) · **P10-F4** "Ad (puan)" gösterimi, puan dökümü, ağırlık ayarı (sonnet).

### Paket 11 — Filo ve İK tamamlayıcıları, raporlar, dışa aktarım (P2)
**Kapsam:** 7.10, 7.12, 7.18, 7.19, 8.5 (tutanak), 8.6, 8.7, 9.5, 9.13, 9.24, 13.2, 13.8, R.1, R.2, R.3, R.88, D-8 ve P2 raporları (R.11, R.18, R.19, R.20, R.22, R.23, R.28, R.29, R.34, R.39, R.42, R.44, R.51, R.56, R.58, R.59, R.74).
**Sıra:** B1 → … → B7. Ön yüz: F0 → (F1 ‖ F2 ‖ Z1) → (F3 ‖ F4) → (F5 ‖ F6).

- **P11-B1 — Firma stoğu** · 7.19 · V90 · opus — Yedek parça, lastik, yağ, sarf için stok kartı, giriş–çıkış, en az stok uyarısı. **Araçta kullanıldıkça** çıkış araca bağlanır ve araç giderine düşer. İlk liste devreye almada elle girilir.
- **P11-B2 — Zimmet tutanağı, kayıp bedeli, süreli kalem** · 8.5, 8.6, 8.7 · göç yok · sonnet — Zimmet ve devir tutanağı PDF'i. Kayıp/hasarda **"kesinti tutarı" satırı araç ve sürücü dökümünde görünür**; sürücü carisine borç yazmak isteğe bağlıdır (işaretlenirse Paket 4b pay yolu). Yangın tüpü, takograf kartı gibi tarihli kalemler mevcut hatırlatma işine eklenir.
- **P11-B3 — İstihdam dönemi, personel panosu, maaş performansı** · 9.13, 9.24, 9.5 · V91 · sonnet — Şirket, iş yeri, departman, giriş/çıkış, çıkış nedeni. Pano: aktif, izinde, **müsait personel**, açık avans, açık borç, son ödeme. R.41: sürücü başına sefer, km, ciro, kâr ile maaş + prim + harcırah yan yana.
- **P11-B4 — Sunucu dışa aktarım sözleşmesi ve logolu çıktı** · R.3, 13.2, 13.8 · göç yok · sonnet — Tüm liste ve raporlarda aynı süzgeçle sunucu Excel/PDF'i; PDF'te şirket logosu; alt toplam.
- **P11-B5 — Sefer ve müşteri raporları (P2)** · R.11, R.18, R.19, R.20, R.22, R.23 · göç yok · sonnet.
- **P11-B6 — Araç, yakıt, sürücü raporları (P2)** · R.28, R.29, R.34, R.39, R.42, R.44, R.74 · göç yok · sonnet — R.74: istasyon iskonto oranı ile ekstrede uygulanan iskontonun karşılaştırması. R.26 ve R.30 P10 verisiyle bu kartta.
- **P11-B7 — Finans raporları ve tutarlılık denetimi** · R.51, R.56, R.58, R.59, R.88 + birleşik "Tüm masraflar" · göç yok · opus — R.88: kaynağı silinmiş ya da ters kaydı eksik hareketleri sayan yönetici raporu.
- **P11-F1 — Ortak ızgara ve rapor süzgeç çubuğu** · R.1, R.2 (opus): toplam satırı, sütun gizle/sırala, sütun başlığı süzgeci, "görünenleri Excel'e aktar"; tarih tabanı seçimi ve kapsam menüsü; durum adreste saklanır · **P11-F2** döküm çıktıları, belge satırına dosya, araç × belge türü çizelgesi (7.10, 7.12; sonnet) · **P11-F3** ana pano grafikleri (7.18; sonnet; rakamlar P8-B5'ten) · **P11-F4** stok ve zimmet tutanağı ekranları (sonnet) · **P11-F5** personel panosu, istihdam dönemi (sonnet) · **P11-F6** rapor ekranları (sonnet).
- **P11-Z1 — ZTO stil paketinin bölünmesi** · D-8 · hat Z · opus — 1,2 MB stil sayfa bazında bölünür; görünüm değişmez (görsel taban görüntüleriyle kanıt).

### Paket 12 — Devreye alma hazırlığı ve P2 kapanışı (P2)
**Kapsam:** 0.6, 0.10, 0.18 (IIS), 3.1, 3.2, 3.3, 3.5, 3.10, 3.11, 3.13, 14.1.

- **P12-B1 — Ters vekil ve PG15 tam koşu** · 0.6, 0.10, 0.18 · göç yok · sonnet — `FORWARD_HEADERS_STRATEGY` ve IIS/ARR adımları, CSP/HSTS başlıklarının IIS karşılığı (belge + yapılandırma dosyası); tam test takımı bir kez PostgreSQL 15 kapsayıcısında.
- **P12-B2 — Plan fiyatı ve sürücü lisansı sınırı** · 14.1 · admin V13 · sonnet — Plan fiyat alanı, sürücü hesabı için ayrı sınır, konsolda elle "son ödeme" kaydı. Ödeme sağlayıcısı ve SaaS faturası yok.
- **P12-D1 — Veri aktarım provası ve geçiş rehberi** · 3.1, 3.2, 3.3, 3.10, 3.11 · hat D · sonnet — CSV şablonlarıyla yerel prova (cari, açılış bakiyesi, açık fatura, güzergâh, tarife); banka/kasa açılışı ve çek/senet **elle, tek tek** giriş adımları; rol ve iş yeri kapsamı kurulum adımları; `GECIS_REHBERI.md` yeniden yazılır.
- **P12-D2 — Kılavuzlar** · 3.5 · hat D · sonnet — Rol başına iki sayfalık resimli kılavuz (operasyon, muhasebe, filo, sürücü "Hesabım").
- **P12-Q1 — Yük ve yanıt süresi ölçümü** · 3.13 · hat D · sonnet — Yerelde üretilmiş veriyle (160 araç, üç yıllık sefer) pano, sefer ve rapor süreleri; yavaşlar listelenir. **Eşzamanlı kullanıcı sayısı 50** (kullanıcı, 2026-11-26; 200 gerekmez).
- **P2 kapanışı:** tam doğrulama, PG15, tam e2e, `ui-audit`, Fable incelemesi, düzeltme ajanı.

### Paket 13 — Temizlik turu (P2'den ve ilk testinizden sonra)
1. **Küçük ön yüz hataları (tek tur):** `ui-audit` bulguları, P8-Q1 ve P8-Q2 küçük bulguları, 11.28, T3 beş ekran itirazları, sizin test notlarınız. İki paralel ön yüz ajanı (sonnet), alan bazında bölünmüş.
2. **Toplu kod incelemesi:** Paket 5–12 farkı üzerinden; yalnız yüksek ve orta bulgu.
3. **Toplu güvenlik incelemesi:** izin ve maskeleme (P5-B1), kiracı ve iş yeri sınırı, dosya yükleme/önizleme, dışa aktarım, şifreli alanlar, yeni dış çağrılar (Arvento), sürücü öz hizmet uçları.
4. Tek düzeltme ajanı (opus) + tam doğrulama.
5. Ardından sırayla: temiz kiracı (G-2), sizin testiniz (G-4), push (G-5/G-7).

### 3.9 Kısa öneri notu — "boşaltma sonrası müsait, eve dönüş" (4.3)
- Genel sektör uygulaması (belirli bir ürünün belgesinden doğrulanmadı): araç teslimden sonra **"boş – müsait, son teslim noktasında"** sayılır. Planlamacı ya dönüş yükü atar ya da aracı garaja çağırır. "Eve dönüş" çoğu yazılımda ayrı bir durumdan çok **boş etap** olarak tutulur; böylece boş km ve boş dönüş oranı raporlanır.
- Bu planda: P1'de durum etiketi (teslimde otomatik "Boşaltıldı – müsait"; yönetici elle "Boş dönüşte" ya da "Garajda") — P6-B10. P2'de "boş dönüş" boş etap olur ve konumdan önerilir — P10-B4.
- **Arvento ile anlaşılabilir mi:** evet, konum verisi geldikten sonra bizim tarafımızda hesaplanır: araç garaj noktasının çevresine girince "Garajda"; teslimden sonra ataması yokken garaja doğru yol alıyorsa "Boş dönüşte" önerisi. Arvento'nun kendi bölge alarmına gerek yoktur. Web servisin verdiği alanlar (konum, hız, kontak) P10-B2'de erişim bilgisiyle doğrulanacak.

---

## 4. Kararlar (kullanıcı, 2026-11-21) — sorular yanıtlandı

1. **Pilot kademeli:** 26 Kasım'da Kapı-1 (Paket 5 + 6) biter, temiz kiracı açılır, müşteri yalnız ana veri girer (araç, dorse, sürücü, cari, personel; 2 iş yeri). Sefer ve para kayıtları P1 bitince (≈ 29–30 Kasım). P2 pilot sürerken günlük sürümle gelir.
2. **İki ayrı şirket** (ayrı vergi no), her birinin bir iş yeri.
3. **"Maaş hesapla" = tanımdan tahakkuk:** seçilen ay ve personel için kartta yazılı resmi net + elden net; izin kesintisi, avans/borç mahsubu, prim satırları. Brüt/SGK/vergi yok (02 karar 15–18 geçerli).
4. **Personel/maaş/zimmet: akış ZTO'dan, görünüm MUI** (dönem, seçim kutuları, tümünü seç, gönder, öde); ödeme adımı ZTO ödeme ekranı (çapraz kur).
5. **Yakıt ekstresi:** satır tutarı iskonto düşülmüş ödenecek tutardır; istasyon kartındaki iskonto oranı yalnız bilgi ve uyum raporu (R.74). Giriş tablo halinde elle + yapıştırma; CSV yükleme yok.
6. **Araç takip P3'e:** Arvento/harita/konum işleri (5.1–5.6, 5.8, 5.11, 0.18'in harita kısmı, 7.11/7.16'nın konumdan türetilen kısmı; P10-B1–B4, P10-F1–F3) pilot sonrasına kalır. Paket 10 yalnız **atama puanı ve uygunluk** (P10-B5, P10-B6, P10-F4). 4.3 araç durumu P1'deki elle/teslimden otomatik hâliyle kalır.
7. **ZTO birebirlik (11.29):** yerelde çalışan ZTO Fabrika kopyası + örnek veritabanı ile yan yana ekran görüntüsü. **Gerekli girdi:** P8-Q2 başlamadan kullanıcı yerel ZTO adresini ve giriş bilgisini verir; yoksa kart kaynak dosya karşılaştırmasıyla yürür ve GUNLUK'a yazılır.
8. **Ödeme planı hiç görünmesin:** Ödeme Onay panosu yalnız talepleri (avans, masraf, ödeme talebi) gösterir; MUI "Ödeme Planı" menüden kalkar (kod ve tablo silinmez, yalnız menü/rota gizlenir); "Tüm Planlar" yapılmaz (X).

9. **PostgreSQL sürümü (kullanıcı, 2026-11-22):** üretim VDS'de ZTO Fabrika ve ZTO HAL de PostgreSQL 15 kullandığı için üretim yükseltilmez. Geliştirme, test ve CI 15'e indirilir (P5-B0); bundan sonraki tüm testler 15'te koşar.

## 5. Varsayımlar

1. Paket 4b bu plan başlamadan tam doğrulamayla kapanır; V56–V59 kullanılmıştır.
2. Paket sonlarında yerel commit'i şimdiye kadarki gibi orkestratör atar; push P2 sonrasına kadar yok.
3. Fatura e-belge gelene kadar dışarıda kesilir; sistemde fatura no elle girilir, belge yüklenir. Belge yoksa sarı uyarı, işlem engellenmez.
4. Toplu faturada döküm sefer başına bir kalemdir; aynı faturaya yalnız aynı şirket ve para birimindeki seferler girer.
5. Eksik durum kuralları hiçbir işlemi engellemez; firma kuralı kapatabilir. Kullanıcının kendi kuralını tanımlaması P3.
6. Mali veri izni sürücü dışındaki tüm rollerde açık başlar; kaldırma yöneticide.
7. Maaş verisini yalnız patron görür; patron dilediği kişiye korumalı izni verir. Karar 34'teki "finans da görür" bu yanıtla daraldı.
8. Patron ve finans kendi girdiği ödemeyi doğrudan yapar; diğer rollerin talepleri onaya düşer. Tutar eşiği ve ikinci onay düzeyi ayar olarak yazılır, kapalı başlar.
9. Elle günlük kur o günün yeni kayıtlarını etkiler; geçmiş kayıtların saklı kuru değişmez.
10. Sefer dışı yakıt araçta kalır, sürücüye yazılmaz; sürücü tüketim ortalaması yalnız seferlerden.
11. Lastik alımı gider olarak kalır; takma/sökme kaydı km takibi içindir, diş derinliği ve zorunlu seri no yok.
12. Harcırah yurt dışında USD varsayılan; EUR ve RUB seçilebilir.
13. Ekran sözcükleri: "Ana ödeme / Ek ödeme" (resmi / elden yerine), 9.4'teki varsayılan.
14. Sürücü tek şirketin personelidir; başka şirketin seferine çıkabilir, ödemesi kendi şirketinden.
15. Taşeron araç ve şoför belgeleri izlenmez; kg/kapasite kontrolü yapılmaz (D-16).
16. Müşteri takip sayfasında konum paylaşılmaz (5.7); harita ücretsiz OpenStreetMap karolarıyla, konum yaklaşık bilgi sayılır.
17. Konum izi 60 gün; gecikme uyarı eşiği 60 dakika; puan dönemi son 6 ay; yeni sürücü/araç filo ortalamasıyla ve "yeni" etiketiyle sıralanır.
18. 80 araç ve dorse elle ya da mevcut filo içe aktarmasıyla girilir; müşteri kartı ve tarife CSV şablonuyla; banka/kasa açılışı ve çek/senet elle.
19. 3.13 yük ölçümü yerelde üretilmiş veriyle yapılır; üretim sunucusunda ölçüm sizin işiniz (ajanların sunucuya bağlantısı yok).
20. 14.1 yalnız plan fiyatı ve sürücü lisansı sınırıdır; ödeme sağlayıcısı ve SaaS faturası P3.
21. Hedef/bütçe raporu (R.83) "evet" yanıtınıza göre yapılacak ama P3'te (hedef tanım ekranı gerekir).
22. T3 beş ekran onayınız beklenmeden devam edilir; itirazlar Paket 13'te.
23. Sürücü uygulamasına (`FE/pages/driver/**`) bu planda dokunulmaz; sürücü talepleri `/hesabim` üzerinden.
24. MUI finans ekranları yedek olarak kalır; kaldırılmaz.
25. Süre tahminleri Paket 4 ve 4b hızına dayanır; kullanım sınırı takılmaları ve sizin onay beklemeleriniz süreyi uzatır.

---

## 6. G-8 — "Blackrose" → "ZTO Lojistik" önerisi

**Kısa yanıt: arama/değiştir ile toplu değişim yapmayın.** Küçük harfli 5.728 sonucun neredeyse tamamı görünen ad değil, **kimliktir**; değişirse uygulama derlenmez ya da canlı veri bozulur.

### Değişmeyecekler (kimlik)
| Ne | Neden |
|---|---|
| Java paketi `org.ece.blackrose`, `BlackroseApplication`, `pom.xml` kimlikleri | Tüm sınıf ve içe aktarma satırları; değişirse derleme ve Spring taraması kırılır. Kazancı yok. |
| Göç dosyaları (`db/migration/**`, ad ve içerik) | Flyway sağlama toplamı tutmaz; zto-tms.com'daki veritabanı açılmaz. |
| Veritabanı ve kullanıcı adı `blackrose`, şema adları, yedek adları (`blackrose-yedek`, `blackrose_files_`) | Sunucudaki kurulum, yedek betiği ve zamanlanmış görev bu adlara bağlı. |
| `blackrose:pii-hash:v1` | T.C. no karma bağlamı; değişirse arama ve tekillik denetimi bozulur. |
| Tarayıcı anahtarları (`blackrose.session`, `blackrose.refreshToken`, `blackrose.tenantCode`, `blackrose.activeCompany.*`) | Değişirse tüm oturumlar düşer, kayıtlı tercihler kaybolur. |
| Yapılandırma anahtarları (`blackrose.saas.*`, `blackrose.mail.*`, `blackrose.token-refresh`), ölçüm adları (`blackrose.dependency.up`) | Sunucudaki ortam dosyası ve izleme bu adlara bağlı. |
| Docker adları (`blackrose-backend`, `blackrose-frontend`, `blackrose-web`), Windows hizmet adı | Kurulum ve güncelleme betikleri. |
| Test verisi e-postaları (`@blackrose.test`), i18n **anahtarları**, PWA `id` ve `start_url` | Testler kırılır; PWA kimliği değişirse kurulu uygulama ayrı uygulama sayılır. |
| `FE/zto/**` içindeki 78 dosyada "Blackrose eki" yorumları ve test adları; `FinanceReportDtos.java` ve `types.ts` yorumları | Görünmez; dokunmak yalnız fark gürültüsü üretir. |

### Değişecekler (görünen ad)
- `FE/locales/**` içindeki **değerler** (20 dosya), `frontend/index.html` başlığı, `manifest.webmanifest` içinde `name` ve `short_name`.
- Logo bileşeni `FE/components/BrandLogo.tsx` (giriş ekranı ve kabuk başlığı buradan gelir).
- Arka uçta 4 dosya: `AuthService`, `SaasAuthService` (2FA yayıncı adı), `SaasAdminManagementService` (SaaS konsolu e-posta metinleri), `BulkMailClient` (gönderen görünen adı). PDF ve diğer şablonlarda ad geçiyorsa kart taramasında çıkar.
- 2FA uygulamasında görünen yayıncı adı yeni kayıtlarda "ZTO Lojistik" olur; mevcut kayıtlar eski adla görünür ama çalışır.
- Logo ve simgeler (dosya sizden gelirse).
- Belgeler ve kod yorumları: isteğe bağlı, işlevsel etkisi yok; yapılacaksa yalnız büyük harfli "Blackrose" ve yalnız `docs/**` içinde.

### Nasıl, ne zaman, kim
- **Kim:** ajan (kart **P9-F0**, sonnet). Elle arama/değiştir önerilmez.
- **Ne zaman:** P1 kapanışından hemen sonra, Paket 9'un ilk kartı (isteğiniz: "P1 tamamlandıktan sonra"). Kademeli başlangıç seçilirse müşteri 5. günde eski adı görür; bunu istemiyorsanız kart Paket 6'nın sonuna alınır (yaklaşık 2 saat).
- **Yöntem:** (1) görünen ad tek yerden okunur hâle getirilir (ön yüzde tek i18n değeri, arka uçta tek yapılandırma değeri); (2) yukarıdaki dosyalarda "Blackrose" → "ZTO Lojistik"; (3) tarama testi: görünen metin dosyalarında "Blackrose" geçmez; (4) etkilenen vitest ve e2e seçicileri güncellenir.
- **Kendiniz yapmakta kararlıysanız:** yalnız büyük harfli, tam sözcük "Blackrose"; yalnız `frontend/src/locales/**` ve e-posta/PDF şablonlarında; `db/migration/**`, `*.java` paket satırları, `ops/**` ve `docker-compose*` hariç. Küçük harfli `blackrose` için hiçbir toplu değişim yapmayın.
