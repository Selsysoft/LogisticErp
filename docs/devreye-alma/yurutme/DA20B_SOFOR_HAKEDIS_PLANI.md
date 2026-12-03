# DA-20b — Şoför hak ediş, avans, sabit gider ve tur–operasyon planı (2026-12-03)

## Kullanıcı kararları (2026-12-03)

1. **Sefere özel avans** gider değildir. Avans sefere bağlanır ve sefer tablosunda "verilen avans" olarak görünür. Seferin maliyeti, sefer ücreti ile masraflardır; avans bunlardan mahsup edilir.
2. **Şoför ücreti "her şey dahil"dir.**
   - Seferin maliyeti, sefer başı ücretin kendisidir (örnek: 3.000 $).
   - Ayın ilk seferinde bu ücret resmi maaş (500 $) ve elden ödeme (2.500 $) olarak ayrılır. Sonraki seferlerde ücretin tamamı eldendir.
   - Şoför o ay hiç sefere çıkmazsa resmi maaş, sefere bağlanmayan şoför gideri olarak kalır.
3. **Turdan sefer oluşturulur ve bağ iki yönlüdür.**
   - Turun içinden yeni sefer açılabilir.
   - Tur ekranında, tura bağlı seferler listelenir.
   - Operasyonda girilen yakıt (tur penceresindeki ayrıntıyla) ve km bilgisi hem tura hem sefere yansır.
4. **Sabit giderler sefer kârına girer ve tek kaynaktan gelir.**
   - Kaynak, çekici ve dorse kartlarındaki poliçe ve muayene kayıtlarıdır. Sabit gider ekranı bu kayıtlarla eşleşir.
   - Araç kârlılığı raporunda aynı gider iki kez sayılmamalıdır.

## Muhasebe modeli: sefer ücreti ve resmi maaş

- **Sefer ücreti kaydı:** Sefer teslim edildiğinde ücretin tamamı şoför carisine ALACAK yazılır (`TRIP_FEE`).
- **Resmi maaş mahsubu:**
  - O ay en az bir sefer varsa, ay için tek bir BORÇ satırı yazılır (`TRIP_FEE_OFFSET`).
  - Tutar, resmi maaş tahakkukunun tahakkuk günü kuruyla ücret para birimine çevrilmiş karşılığıdır.
  - Resmi maaş bordro tahakkukuyla zaten cariye yazıldığı için bu mahsup çift sayımı önler.
- **Örnek ay (iki sefer):** Elden alacak 3.000 + 3.000 − 500 = 5.500 $ olur. Resmi maaş ayrıca bankadan ödenir.
- **Şoför aylık hak edişi:** resmi maaş + elden sabit maaş + (Σ sefer ücreti − mahsup) + Σ onaylı şirket adına masraf − Σ şahsi kesinti.
- **Kalan:** hak ediş − ödemeler (banka + elden + maaş avansı).

## Paketler

| Paket | İçerik | Göç |
|---|---|---|
| P1 | Poliçe (kasko, trafik, CMR, MTV, muayene) → sabit gider tanımı eşleşmesi (`source=POLICY`); poliçeden gelen tanım salt okunur; aynı araç ve türde çakışan elle tanım 409 | V103 |
| P2 | Tur sabit payları gelir oranıyla seferlere bölünür ve `FIXED_SHARE` olarak sefer kârına girer; araç ve mülkiyet kırılımında `costTl − fixedTl` (poliçe aylık dağıtımıyla çift sayım yok) | — |
| P3 | Maaş tanımına `pay_model` (MONTHLY / TRIP_ALL_INCLUSIVE) ve `trip_fee` eklenir. **Varsayılan MONTHLY** (2026-12-03 kullanıcı kararı: her şoför sefer ücreti almaz, firmanın anlaşmasına bağlıdır): şoför kartında "Sefer ücreti" seçimi yapılmamışsa hesap bugünkü gibi resmi + elden maaştan yürür, sefer ücreti tahakkuku yazılmaz; yalnız seçili şoförde sefer başı ücret (ilk seferde resmi + elden bölünmesi) uygulanır; `trip_fee_accrual` ve `trip_fee_offset`; durum ve ekip değişikliği olayıyla yeniden eşleme; tur TRIP_FEE hak edişiyle çakışma koruması; örnek senaryo (net 20.350 $) testi | V104 |
| P4 | Avans türü zorunlu, sefer avansında sefer zorunlu; şirket adına harcamada sorumluluk seçimi (şirket / müşteri / şoför şahsi → pay tarafı); listede verilen avans; şoför aylık hak ediş kartı | V105 |
| P5 | Turdan sefer oluştur; turda bağlı seferler; operasyondan ayrıntılı yakıt girişi (ülke dahil) ve km | V106 |

Riskler ve dosya ayrıntısı, plan ajanının raporundadır; özeti `GUNLUK.md` içinde paket kayıtlarıyla tutulur.
