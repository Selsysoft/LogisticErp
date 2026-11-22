# Geçiş Rehberi (Taslak) — İlk Müşteri Kiracısı

Durum: TASLAK (P5-K1). Ekran görüntüsü ve elle deneme paket sonundaki tarayıcı turuna bırakıldı. Alan ve menü adları `frontend/src/pages/saas/**`, `frontend/src/locales/tr/saas.ts` ve `backend/.../saas/**` kaynaklarından alındı.

## 1. Müşteri planı ve kiracı sınırları (0.1)

| Sınır | Değer | Konsol alanı (Sınırlar penceresi) | Kaynak (`LimitedResource`) |
| --- | --- | --- | --- |
| Araç kaydı | 200 | Araç | `VEHICLES` (`maxVehicles`) |
| Kullanıcı | 120 | Kullanıcı | `USERS` (`maxUsers`) |
| Şirket | 3 | Şirket | `COMPANIES` (`maxCompanies`) |
| Aylık sefer | 400 | Aylık sefer | `SHIPMENTS_MONTH` (`maxShipmentsMonth`) |
| İş yeri | planın değeri (boş bırak) | İş yeri | `BRANCHES` (`maxBranches`) |

Notlar (koddan doğrulandı):
- "Araç kaydı" sayımı `vehicle` tablosundaki silinmemiş tüm kayıtlardır (`PlanLimitService.count`); dorse (`TRAILER`) de araç kaydıdır ve 200'e dahildir. Gerekirse 200 değeri bu hesaba göre gözden geçirilir.
- Kullanıcı sayımı: silinmemiş ve `DISABLED` olmayan kullanıcılar. Şirket ve iş yeri: yalnız etkin olanlar. Aylık sefer: kiracı saat diliminde ayın başından beri açılan seferler.
- Etkin sınır = kiracıya özel değer doluysa o, boşsa planın değeri, o da boşsa sınırsız (`PlanLimitService.effectiveLimit`). Kiracı sınırı planı ezer; boş bırakılan alan plana döner.
- Sınır aşımında yeni kayıt HTTP 409 + `code = PLAN_LIMIT_EXCEEDED` ile reddedilir; mevcut kayıtlar kalır. Eşzamanlı son kayıtta bir iki kayıt aşılabilir (kabul edilmiş davranış, `PlanLimitService` sınıf yorumu).
- Sınır kontrolü çağrı noktaları: araç `FleetRegistryService`, kullanıcı `UserService`, şirket `CompanyService`, iş yeri `BranchService`, sefer `ShipmentService`.

### 1.1 SaaS konsolunda adımlar

1. `/saas` adresinde SaaS yöneticisi olarak giriş yap (2 adımlı doğrulama istenebilir).
2. Sekmeler: Firmalar, Planlar, Faturalar, Sistem sağlığı, Denetim günlüğü. **Firmalar** sekmesinde "Yeni firma" düğmesine bas; alanlar: Firma kodu, Ad, Yönetici e-postası, Yönetici adı, Plan (plan kodu, boşsa `DENEME` planı), Deneme süresi (gün; boşsa 14).
3. Kiracı oluşunca abonelik **Deneme (TRIAL)** başlar. Hedef durum Etkin olduğundan satırdaki **"Aboneliği başlat"** düğmesine bas (`POST /api/v1/admin/tenants/{id}/activate`). Sonuç: abonelik durumu "Etkin" (ACTIVE), firma durumu "Etkin". Deneme durumunda kalmamalı; satırda "Deneme" yazıyorsa adım tamamlanmamıştır.
4. Satırdaki **"Sınırlar"** düğmesi "Kiracıya özel sınırlar: {firma adı}" penceresini açar. Alanları gir: Kullanıcı 120, Araç 200, Aylık sefer 400, Şirket 3; İş yeri boş. Her alanın altında "Plan: ..." ipucu görünür. Alan en az 1 olmalıdır (boş = planın değeri). **Kaydet** → `PUT /api/v1/admin/tenants/{id}/limits`, "Sınırlar kaydedildi." iletisi.
5. Firmalar listesindeki "Kullanım / sınır" sütununda her kaynak için `kullanım / sınır` görünür ve kiracıya özel sınırların yanında "(özel)" yazar. Beş satırın değerlerini kontrol et.
6. Değişiklik denetim günlüğüne `TENANT_LIMITS_CHANGED` olayıyla yazılır (Denetim günlüğü sekmesinden doğrula).
7. Plan değiştirmek gerekirse "Plan değiştir": mevcut kullanım yeni planın sınırını aşıyorsa 409 `PLAN_USAGE_EXCEEDED` ile reddedilir.

### 1.2 201. araçta 409 — hangi test kanıtlıyor

- `backend/src/test/java/org/ece/blackrose/saas/TenantLimitOverrideIT.java`:
  - `kiraciSiniriPlaniEzerKullanimAltinaInerseYalnizYeniKaydiEngellerKaldirilincaPlanaDoner`: sınıra ulaşınca `POST /api/v1/fleet/vehicles` 409 (`PLAN_LIMIT_EXCEEDED`) döner; kiracı sınırı yükselince yeni araç 201, yine sınırda 409; sınır kullanımın altına indirilince mevcut kayıtlar kalır, yeni kayıt engellenir; sınır boşaltılınca plana dönülür; üç değişiklik için `TENANT_LIMITS_CHANGED` denetim kaydı sayılır.
  - `plansizKiracidaDaKiraciSiniriGecerli`: planı olmayan kiracıda da kiracı sınırı geçerlidir.
  - `yetkisizVeGecersizIstekReddedilir`: firma kullanıcısının token'ı konsolda 401; sınır 0 ise 400; bilinmeyen kiracı 404 `TENANT_NOT_FOUND`.
- Birim: `EffectiveLimitTest` (kiracı değeri > plan değeri > sınırsız kuralı).
- Önemli: bu testler sınırı küçük değerle (1 ve 2) kanıtlar; "tam 200. kayıt kabul, 201. kayıt 409" senaryosunu birebir koşan ayrı bir test yoktur. Davranış aynı kod yolundan (`usedOf(...) >= limit`) geçtiği için kanıt geçerlidir. İsteniyorsa canlı doğrulama paket sonu tarayıcı turunda yapılır (bu taslakta test koşulmadı).

## 2. Kapı-1 ana veri girişi sırası

Sıra bağımlılıklara göre belirlenmiştir; her adımın bitiminde sayım kontrol edilir.

1. **Şirketler** (en çok 3; 2 ayrı vergi numarası): Tanımlar > Şirketler (`/tanimlar/sirketler`, "yeni" ile ekleme). Her şirket kendi vergi numarasıyla açılır.
2. **İş yeri** (her şirkete en az bir): Tanımlar > İş yerleri (`/tanimlar/is-yerleri`). İş yeri kapsamı sunucuda uygulanır; kullanıcılara iş yeri atamak bu adımdan sonra mümkündür.
3. **Kullanıcılar / roller** (en çok 120): Kullanıcılar (`/users`). Rol ve iş yeri kapsamını ata; sınıra yaklaşınca kullanım %80'de uyarı verir.
4. **Araç ve dorse** (filo içe aktarma): Filo > Araçlar > içe aktarma (`/vehicles/import`, `FleetImportPage`). Dorseler de araç kaydıdır (toplam 200'e dahil).
5. **Sürücüler**: Filo > Sürücüler (`/drivers`).
6. **Personel — sürücülerden personel üret**: UYGULAMA HENÜZ DOĞRULANAMADI. Bu çalışma ağacında ön yüz yönlendirmesinde personel ekranı ya da "sürücülerden üret" uç noktası bulunamadı (`App.tsx`, `AppShell.tsx` ve `backend/**/web/*Controller.java` tarandı). Personel/bordro kartı tamamlanınca bu adımın menü yolu yazılacak. Karar: maaş dışarıda hesaplanır; resmi ve elden iki net tutar girilir (CLAUDE.md, 2026-11-20).
7. **Cariler** (CSV şablonu): Cari kartlar (`/cari-kartlar`) ve içe aktarma; şablon dosyaları `docs/ornekler/acilis-bakiyesi.csv` (alanlar: Kod;Ad;Tür;Para birimi;Bakiye;Kur;Vergi no) ve `docs/ornekler/acik-faturalar.csv`. Aynı içerik pencerelerdeki "Örnek dosya" ile aynıdır (`frontend/src/pages/importSamples.ts`). Cari ortak kullanılır, bakiye şirket kırılımlıdır.
8. **Banka/kasa açılışı — elle**: Bankalar (`/bankalar`), Kasalar (`/kasalar`); açılış tutarı her hesap için elle girilir. Hareket yalnız banka/kasa hareket motoru üzerinden yazılır; açılış sonradan düzeltilecekse ters kayıt kullanılır, kayıt silinmez.

## 3. Açık noktalar
- Ekran görüntüleri ve canlı 200/201 denemesi: paket sonu tarayıcı turu.
- Adım 2.6 (personel) menü yolu: personel kartından sonra güncellenecek.
- Konsol menüsünde "Yeni firma" sonrası planın otomatik `DENEME` olması: hedef plan kodu müşteri planı için ayrı tanımlanacaksa "Planlar" sekmesinde "Yeni plan" ile açılıp kiracı oluştururken Plan alanına yazılmalıdır (karar bekliyor).
