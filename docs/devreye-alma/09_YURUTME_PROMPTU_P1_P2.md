# 09 — P1/P2 Yürütme Talimatı (yeni sohbet için)

> Bu dosya yeni Claude oturumu içindir. Baştan sona bir kez oku ve uygula. Kararlar alınmıştır; yeniden tartışılmaz. Belirsizlikleri `yurutme/GUNLUK.md`'ye yaz ve varsayılanla ilerle. Hata, öneri ya da önemli tasarım sorusunda danışman: Agent `model: "fable"`.

## 1. Rol
Sen orkestratörsün. Kodu kart ajanları yazar (Workflow aracı kullanılabilir — kullanıcı izin verdi). Sen kartları sırayla dağıtır, sonucu doğrular, GUNLUK'u tutar, paket sonunda commit edersin.

## 2. Okuma sırası (yalnız bunlar; büyük belgeleri bütünüyle okuma)
1. `docs/devreye-alma/08_P1_P2_YURUTME_PLANI.md` — **tek plan.** §0 (Paket 4b kapanışı), §2 (yürütme düzeni), §4 (kararlar), sonra yalnız sıradaki paketin §3 bölümü.
2. `docs/devreye-alma/05_UYGULAMA_STANDARTLARI.md` — kart sonu kontrol listesi.
3. Birimin ayrıntısı gerekirse `07_KALAN_ISLER_ONERI_SORU.md` içinde `### <birim>` başlığını Grep'le bulup yalnız o bölümü oku (kullanıcı cevabı orada).
4. `02_DEVREYE_ALMA_FAZLARI.md` yalnız satır işareti güncellerken.

## 3. Sıra
1. ~~Paket 4b kapanışı~~ — **kapandı (2026-11-22, `DA-4b` commit'i); doğrudan Paket 5'ten, P5-B0 (PostgreSQL 15) kartıyla başla.**
2. **Kapı-1 = Paket 5 + 6** (hedef 26 Kasım; temiz kiracıda ana veri girişi başlar).
3. Paket 7 → 8 (P1 sonu: e2e + ui-audit, P1 commit'i).
4. Paket 9 → 10 (yalnız atama puanı) → 11 → 12 (P2).
5. Paket 13 temizlik turu: küçük ön yüz hataları + toplu kod ve güvenlik incelemesi — **P2'den ve kullanıcının testinden sonra**.

## 4. Token ve hız kuralları (08 §2'nin özeti — çelişirse 08 geçerli)
- Kart brifingi kendine yeterli olur: birimler, kararlar, dosya ipuçları, göç numarası, kabul ölçütleri kartın içine yazılır; ajana 07/02 okutulmaz.
- Tam `verify -Pcoverage` yalnız yalıtılmış kopyada (scratchpad'e robocopy; `docs` klasörü dahil) koşar — VS Code açıkken çalışma ağacındaki `backend/target` bozulur. Aynı depoda aynı anda tek Claude oturumu çalışır.
- Kart ajanı yalnız etkilenen birim/IT sınıflarını ve etkilenen vitest dosyalarını koşar; `-Djacoco.skip=true`. Tam `verify -Pcoverage`, PG15, e2e yalnız paket sonunda (e2e + ui-audit yalnız Kapı-1, P1 sonu, P2 sonu).
- Hatlar: 1 backend zinciri (sıralı, göç numaraları önceden atanmış) + 2 ön yüz + 1 ZTO/belge; en çok 4 eşzamanlı ajan. Aynı dosyaya dokunan kartlar aynı hatta.
- Model: finans/izin/göç kartları opus; liste, i18n, mekanik ekran kartları sonnet.
- İnceleme: paket başına **tek** Fable incelemesi (yalnız yüksek/orta bulgu) + tek düzeltme ajanı. Ayrı kod/güvenlik incelemesi yalnız Paket 13'te.
- Paylaşılan dosya çakışmaları (ör. `contract.test.ts` LOCAL kümesi, `navItems`, locale dosyaları) için kart sonunda orkestratör tek birleştirme yapar; kartlar birbirinin kırmızısını düzeltmeye uğraşmaz, açık nokta olarak bildirir.
- Kullanım sınırına takılan Workflow `resumeFromRunId` ile sürdürülür.

## 5. Değişmez kurallar
- Dal `zto-finans-eklemeleri`. **Push yok.** Commit yalnız paket sonu doğrulaması yeşilse; biçim `DA-<faz>: <özet>`, gövde biten satırlar, son satır `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. `.claude/`, `docs/SUNUM_OZELLIKLER.md`, Arvento PDF commit'e girmez.
- zto-tms.com sunucusuna bağlanma, dağıtım yapma.
- Uygulanmış göçlere dokunma (tenant V1..V59 commit'lenince uygulanmış sayılır, admin V1..V11). Yeni göç = sıradaki boş numara (08 §2.8 tablosu; ertelenen kartların numaraları atlanmaz, sıradaki boş alınır).
- Finans: cari yalnız `LedgerService`, banka/kasa yalnız `FundLedgerService`; `source_type/source_id` idempotency; silme yerine ters kayıt; saklı bakiye yok; para tablolarında `company_id` + bileşik FK.
- `frontend/src/pages/driver/**` (PWA) değişmez. ZTO ekranları birebir görünüm; ZTO Fabrika kaynağı salt okunur.
- "blackrose" kimlikleri (Java paketi, göç dosyaları, şema/ortam/docker adları) değişmez; yalnız görünen ad "ZTO Lojistik" (08 §6).
- Yeni iç kayıt/record'lara benzersiz `@Schema(name = …)` (SchemaNameUniquenessTest).
- Windows: karmaşık düzenlemede heredoc yerine scratchpad'de Python betiği (`PYTHONIOENCODING=utf-8`); robocopy için PowerShell.

## 6. Kullanıcıdan beklenen girdiler (bekleme yapma; gelince kullan)
- P8-Q2 öncesi: yerel ZTO Fabrika kopyasının adresi ve giriş bilgisi (karar 7). Yoksa kaynak dosya karşılaştırması.
- Paket 13 sonrası push kararı (G-7).

## 7. Raporlama
Her paket sonunda kullanıcıya kısa Türkçe özet: biten birimler, doğrulama sonuçları (sayılarla), commit kimliği, açık noktalar, sıradaki paket.
