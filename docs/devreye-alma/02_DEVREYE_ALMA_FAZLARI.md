# 02 — Devreye Alma Fazları

**Tarih:** 2026-11-19 · **Sürüm:** 3 (2026-11-20: 03'teki 15 sorunun yanıtları işlendi — kararlar 15–29)
**Hedef:** 75 araçlı nakliye firmasının ZTO TMS'yi (zto-tms.com) günlük işinde kullanması.
**Dayanak:** [01_FAZ_DENETIM_RAPORU.md](01_FAZ_DENETIM_RAPORU.md) (Faz 0–12 denetimi), [03_MUSTERI_TALEPLERI.md](03_MUSTERI_TALEPLERI.md) (11 müşteri maddesi), [04_TASARIM_PLANI.md](04_TASARIM_PLANI.md), rakip karşılaştırması [ek/11_filojistik_karsilastirma.md](ek/11_filojistik_karsilastirma.md), önceki plan belgelerinin kapsam denetimi [ek/13_kapsam_denetimi.md](ek/13_kapsam_denetimi.md), ayrıntılar [ek/](ek/).

"Kaynak" sütunundaki "Kapsam: …" satırları `docs/fazlar`, backlog ve `docs/zto-finans` belgelerinde açık kalıp bu plana alınan işlerdir. "Rakip F##" satırları Filojistik özellik karşılaştırmasından (2026-11-19) gelir; karar gerektiren rakip özellikleri seçenek olarak ayrıca sorulur ve kabul edilenler ilgili faza eklenir.

Mevcut Faz 0–12 dosyaları değişmez. Devreye Alma (DA) fazları, o fazlardan kalan eksikleri ve müşteri taleplerini ihtiyaç sırasına göre dizer. Faz 12 kuralları aynen geçerlidir: tek finans motoru (`LedgerService`, `FundLedgerService`), `source_type/source_id` ile tekrar önleme, silme yerine ters kayıt, `company_id`, migration'da sıradaki boş `V` numarası.

## Kararlar (ürün sahibi, 2026-11-19)

1. **Zimmet** hem araca hem sürücüye yapılır; araca zimmetlenen kalem teslim alan şoförün adına da araç plakası ile  kayıtlıdır.
2. **Tasarım:** derinlik ve ayrışma; yalnız MUI ekranları ve sürücü uygulaması. ZTO finans ekranlarının içeriği olduğu gibi kalır. Yön seçildi: AdminLTE klasik düzeni, renkler ZTO finans paletinden; kabuk (yan menü, üst çubuk) finans ekranlarını da sarar. Tek yön beş ekranlık pilotla onaya sunulur.
3. **Sürücü ücreti:** sabit maaş + sefer primi + harcırah. *(2026-11-20: karar 15–18 ile ayrıntılandı; maaş şimdilik dışarıda hesaplanır.)*
4. **Araç takip:** firma başına birden çok sağlayıcı ayarı (kullanıcı adı, şifre, API adresi); araç kartında sağlayıcı seçimi (tek sağlayıcı varsa seçili gelir) ve cihaz seri numarası. Müşteri Arvento kullanıyor.
5. **Madde 10 mutlaka yapılır:** uygun araç, dorse ve sürücü yeni seferde otomatik önerilir; araç ve sürücü performans puanıyla sıralanır.
6. **Entegrasyon:** ZTO Fabrika, ZTO TMS ve ZTO-Hal birbiriyle haberleşir. Müşteri, ZTO Fabrika kullanan bir firmanın nakliyecisidir ve ürünleri ZTO-Hal kullanan bir müşteriye taşır.
7. **Sürücü uygulaması** yalnız şoförler içindir.
8. **Sürücü işlemlerinin tamamı PWA üzerinden yapılır; native iOS/Android uygulaması ve mağaza yayını yapılmaz.** PWA fazı (DA-10), web sürümünün tüm verisi ve arayüzü tamamlandıktan sonra yapılır. O zamana kadar mevcut sürücü uygulaması bugünkü haliyle (sefer durumu, imza ve fotoğrafla teslim, masraf girişi) çalışmaya devam eder.
9. **Raporlar** ayrı bir araştırmayla planlanır: sektöre özel tüm raporlar ve ZTO Fabrika'daki gibi Excel tarzı hızlı sütun süzgeçli tablolar.
10. **Teminat senedi** cariye normal senet gibi işlenir (11.23).
11. **e-İrsaliye:** ZTO Fabrika e-İrsaliyeyi kesmişse TMS aynı sefer için kesmez, fabrikanın belgesini sefere bağlar (6.11, DA-12).
12. **Finans ekleri:** vadeli mevduat (11.9) ve cari döviz çevirme belgesi gerekli; kredi kartı borç takibi ve yatırım portföyü sonraya bırakıldı.
13. **ZTO Fabrika deposundaki işlerin tamamı** (entegrasyon tarafı ve iki güvenlik açığı: gömülü Uyumsoft şifreleme anahtarı, kısıtlanmamış Google Maps API anahtarı) DA-12 sırasında yapılır.
14. **Önerilen seçenekle kapatılanlar:** banka ekstresiyle eşleşmiş ödeme iptal edilmeden önce eşleşme çözülür (13.11); Faz 12 otonom kararları pilot öncesi toplu onaya sunulur (DA-3); çok etaplı seferde gelir ve gider etap km oranında dağıtılır (R.87); self-servis firma kaydı sonraya bırakıldı.

## Kararlar (ürün sahibi, 2026-11-20 — 03 "Yanıt bekleyen sorular")

Kaynak: [03_MUSTERI_TALEPLERI.md](03_MUSTERI_TALEPLERI.md) soru 1–15. Önceki kararlarla çelişen yerde bunlar geçerlidir.

15. **Maaş dışarıda hesaplanır (S1).** Bordro şimdilik bu sistemde hesaplanmaz; aylık **ödenecek net tutar** girilir. 04 §6.2 (2026-11-13) "bordro bu sistemde yasal kurallara göre" kararı ertelendi; yasal bordro satırları "Sonraya" taşındı (DA-9).
16. **Maaş iki parçalıdır (S1):** *resmi* (bordrolu, asgari ücret düzeyi) ve *elden* (özel ödeme). Maaş tanımında iki ayrı tutar girilir; ödeme sonrası her parçanın durumu ayrı görünür ("resmi ödendi, elden kaldı").
17. **Prim ve harcırah (S2, S3):** zorunlu sefer primi kuralı yok; prim isteğe bağlıdır ve **ödeme sırasında** tutar olarak yazılır. Harcırah gün başı, sefer başı, yurt içi ve yurt dışı tarifelerinin tümünü destekler.
18. **Kesinti yönü (S4, S9):** avans ve sürücüye yansıtılan borç (kaza, kayıp, trafik cezası, araç masrafı) **resmi maaştan düşülmez, elden maaştan düşülür.** Elden maaş tam ödenebilir; açık sürücü borcu varsa maaş tanımı ve ödeme ekranında uyarı görünür ve borç kapanana dek her ay tekrar eder.
19. **Sefer km'si (S5):** kaynak **operasyon biriminin yazdığı km**dir. Sağlayıcı (Arvento) ve sürücü km'si yalnız karşılaştırma ve öneri olarak gösterilir, operasyon değerini ezmez.
20. **Yakıt alımı (S6):** ödeme şekli seçilir — sürücü ödedi (nakit), şirket kasası/bankası, UTTS, anlaşmalı istasyon (hangi istasyon). Anlaşmalı istasyonların tanımı ve carisi vardır.
21. **Zimmet sürücüsü (S7):** araca zimmet verirken sürücü açılır listeden **isteğe bağlı** seçilir; seçilirse kalem sürücüye de yazılır ve sonradan düzenlenebilir. İkinci sürücü açıklamaya elle yazılır. Karar 1'deki "araca zimmet = sürücüye de" kuralı yalnız sürücü seçildiğinde işler.
22. **Zimmet tutanağı (S8):** indirilebilir PDF; PWA'da sürücü kendi tutanağını görür.
23. **Sürücüye yaz (S9):** kaza, kayıp, trafik cezası ve araç masrafı girişlerinde "sürücüye yaz" seçeneği; sürücü ve yansıtılacak tutar (masraf tutarından küçük ya da eşit; ör. 1.000.000 TL masrafın 200.000 TL'si) girilir.
24. **Kullanıcı yönetimi (S10):** sürücülerin e-postası var. Yönetici sayfasından **tüm kullanıcılar** için şifre tanımlama, şifre değiştirme, devre dışı bırakma/yeniden etkinleştirme yapılır.
25. **PWA (S11):** sonra yapılır; temel kurulumdan sonra gerçek cihazda denenir (karar 8 aynen).
26. **Plan seçenekleri (S12):** tüm plan seçenekleri (kullanıcı sayısı, **ayrı sürücü sayısı** vb.) bizim SaaS konsolumuzdan kiracı bazında düzenlenebilir. Mevcut müşteri sistemde "demo" görünüyor ama gerçek müşteridir; demo ifadeleri sonra düzenlenecek.
27. **Atama sırası ve puan gösterimi (S13):** öneride önce aracın **sabit sürücüsü** gelir. Her sürücünün ve aracın adının yanında puanı parantez içinde her zaman görünür; araç puanı yaş/yenilik, fiziki durum ve yakıt tasarrufu gibi verilerden hesaplanır.
28. **Puan sürücüye gösterilmez (S14);** ileride değerlendirilebilir.
29. **Takip sağlayıcıları (S15):** Arvento API belgesi verildi (`ARVENTO Vehicle Tracking Reports Web Services_v1_5`, docs/devreye-alma altında); diğer sağlayıcıların belgeleri DA-5 başlarken istenir.

İkinci tur yanıtlar (2026-11-20, GUNLUK S-2):

30. **Avans:** finans yetkisi + firma tutar eşiğiyle onay; sefer avansı masrafla mahsup edilir, kalanı elden maaştan düşer.
31. **Masrafın sahibi:** her masrafta "müşteriye yansıtılacak / bize ait" seçeneği. Müşteriye yansıtılacak masrafı finans geçici olarak ödediyse sefer kapanışında ve araç bilgilerinde mutlaka uyarı çıkar; tutar "müşteriden tahsil edilecekler" listesinde belirgin görünür.
32. **Yakıt paylaştırma:** bir depo birden çok sefere yayılırsa etap km oranında dağıtılır.
33. **UTTS ve yakıt girişi:** UTTS ödemelerini finans toplu yapar; araç yakıt girişi isteğe bağlıdır (aracı seçip yakıt alımı + ödemeyi kim yaptı: sürücü nakit / UTTS / şirket doğrudan). Şirket doğrudan ödediyse ödemeler ile yakıt girişi karşılaştırılır; eşi olmayan taraf "yapılması gereken ödemeler" alanında uyarı olur.
34. **Elden maaşı görenler:** finans, yönetici ve sürücünün kendisi (web ve PWA). Sürücünün web'de kişisel menüsü yakın zamanda yapılır, PWA'yı (DA-10) beklemez.
35. **Sürücüye yansıtma araç maliyetinden düşmez:** masrafın tamamı araçta görünmeye devam eder; sürücüden tahsil edilen kısım ayrıca "sürücüden tahsil" olarak görünür.
36. **Harcırah:** tüm tarife türleri desteklenir (karar 17 teyit).
37. **Elden ödeme:** muhasebe aktarımı ve mutabakat dışında tutulur; mali müşavir sorusu gerekmez (ürün sahibi: "sorun yok").
38. **Sürücü "Hesabım":** geçmiş ve atanmış gelecek seferler de görünür; sefer ayrıntısında yükleme ve indirme yerinin koordinatı bulunur.
39. **İzin kesintisi:** ücretli/ücretsiz izin ve gelinmeyen gün sayısından kesinti hesaplanır, **elden** maaştan düşer; ödeme ekranında değiştirilebilir; onaylanınca personel carisine yazılır ve ekstrede görünür. Örnek ve hesap 9.28 ile DA-9 kabulünde.
40. **Elden maaşı aşan kesinti:** elden ödeme 0 olur, aşan kısım sonraki aya sürücü borcu olarak geçer; kesinti tavanlanmaz (2026-11-20).
41. **Yoldaki sefer iptali (D-15):** kısmi bedelle iptal. Gerçekleşen giderler onaylanıp tedarikçi carisine yazılır, sefer bu giderle "iptal zararı" gösterir (gelir yoksa zarar doğrudur); iptal müşteriden kaynaklıysa isteğe bağlı müşteri iptal bedeli faturası kesilir; masraf "müşteriye yansıtılacak" ise 1.40 listesine düşer.
42. **ZTO onay penceresi takılması (D-9):** `src/zto` kök neden düzeltmesi onaylandı (ekran içeriği ve görünümü değişmez).
43. **Ruhsat** zorunlu belge türlerine eklenir (1.7).

## Fazlar ve sıra

| Faz | Konu | Müşteri maddesi | Önce gereken |
|---|---|---|---|
| DA-0 | Canlı ortam güvencesi | — | — |
| DA-1 | Sefer çekirdeği ve satış akışı düzeltmeleri | 7, 8 | — |
| DA-2 | Filo temel verisi | 1, 2, 3, 10 | — |
| DA-3 | Veri aktarımı, eğitim, pilot | — | DA-0, DA-1, DA-2 |
| DA-4 | Akıllı atama ve performans puanı | 10 | DA-2 |
| DA-5 | Araç takip, harita, varış uyarısı | 10 | DA-2 |
| DA-6 | Yasal e-belge (Faz 12.10) | 7, 8 | entegratör hesabı |
| DA-7 | Araç ve şoför izlenebilirliği | 1, 2 | DA-2 |
| DA-8 | Zimmet | 3 | DA-2 |
| DA-9 | Sürücü finansı | 2, 5 | DA-2 |
| DA-10 | Sürücü uygulaması (PWA) — web sürümünden sonra | 4, 5 | DA-1…DA-9, DA-11…DA-13, DA-T |
| DA-11 | Ödeme onayı ve finans tamamlayıcıları (Faz 12.4, 12.5) | 9 | — |
| DA-12 | ZTO Fabrika – TMS – ZTO-Hal entegrasyonu (Faz 12.11) | 11 | DA-1, DA-5 |
| DA-13 | Muhasebe ve banka aktarımı | — | DA-6 |
| DA-14 | Ticari SaaS hazırlığı | — | — |
| DA-R | Raporlar: ortak süzgeçli ızgara ve 83 raporluk sektör kataloğu; satırlar eşiklere dağılır | 1, 2, 7 | DA-T (tablo bileşeni) |
| DA-T | Tasarım yenileme ([04](04_TASARIM_PLANI.md)) | 6 | — (paralel) |

### Eşikler

| Eşik | Anlamı | Gereken |
|---|---|---|
| **E1 — Pilot** | Firma birkaç araç ve gerçek seferle dener; yasal belge eski yoldan kesilir. | DA-0, DA-1, DA-2, DA-3; DA-T'nin tema ve kabuk adımları |
| **E2 — Söz verilenler** | Sunumda anlatılan atama, harita, gecikme uyarısı ve yasal belge çalışır; tüm filo sistemde. | DA-4, DA-5, DA-6 |
| **E3 — Tam kullanım (web)** | İzlenebilirlik, zimmet, sürücü finansı ve finans tamamlayıcıları web'de devrede. | DA-7, DA-8, DA-9, DA-11 |
| **E4 — Bağlı sistemler** | Üç uygulama haberleşir; muhasebe aktarımı çalışır; web sürümü tamam. | DA-12, DA-13, DA-T |
| **E5 — Sürücü uygulaması** | Sürücü işlemlerinin tamamı PWA'da. | DA-10 |
| **E6 — Ticari SaaS** | Sonraki müşteriler için hazır. | DA-14 |

Sıralamanın gerekçeleri:

- **DA-2 her şeyin temeli.** Kalıcı araç–sürücü–dorse eşlemesi olmadan zimmet kimin adına yazılacağı bilinemez, öneride takım hazır gelemez, sefer dışı yakıt sürücüye atfedilemez. Km kaydı olmadan izlenebilirlik ve puan eksik kalır.
- **Tema ve kabuk erken yapılır.** DA-4'ten itibaren yazılacak yeni ekranlar (öneri, harita, döküm, zimmet) yeni görsel dille yazılmalı; yoksa iki kez elden geçer.
- **Başvuru süreci olan işler hemen başlatılır:** entegratör hesabı (DA-6) ve Arvento API erişimi (DA-5) beklemeye yol açar.
- **E1 öncesine çekilenler (2026-11-20):** kullanıcı yönetimi (3.14; ofis kullanıcılarına davet e-postası beklemeden şifre, 0.5 posta riskine karşı) ve kiracıya özel plan sınırı (3.15'in ilk yarısı, 0.1 ile birlikte). Sürücü sınırı ve demo metinleri E1 için gerekmez (sürücü hesapları PWA ile, karar 8/25).
- **DA-9'un başı DA-7/DA-8'den önce:** 7.8, 7.22 ve 8.6 sürücü carisine yazar; bu yüzden 9.12, 9.14 ve 9.26 DA-9'un ilk işidir ve o satırlardan önce biter.
- **DA-4 iki aşamalıdır:** puan önce eldeki veriyle çalışır; ceza, hasar ve gerçekleşen km geldikçe (DA-7, DA-9) zenginleşir.
- **DA-10 en sona alındı (karar 8).** Diğer fazlarda "sürücü uygulamasından" yapılacağı yazılan parçalar (durak güncellemesi, sefer km'si, yakıtta litre, belge yükleme, avans talebi) önce web'de ofis tarafından girilebilir olarak yazılır; sürücünün kendi telefonundan girmesi DA-10'da eklenir.

---

## DA-0 — Canlı ortam güvencesi

> **Uygulama Notu (koşu Paket 1, 2026-11-19):** 0.9 kilit açma uçları (kiracı kullanıcısı 2FA sıfırlama, SaaS yöneticisi ekleme/şifre/2FA sıfırlama, kendi şifresini değiştirme, son kullanma tarihli kurtarma değişkeni, `retry-provisioning`, açılışta yarım kurulum süpürmesi; oturum iptali `tokenVersion` ile) — talimat `yurutme/KILIT_ACMA.md`. 0.10 test görüntüsü `-Dit.postgres.image` ile seçilir, `.github/workflows/pg15.yml`; seçili IT'ler PG15'te yeşil, tam koşu bekliyor (🟦). 0.2–0.3 `ops/backup/` PowerShell betikleri + `yurutme/YEDEK_GERI_YUKLEME.md`; yerel PG15 provası yapıldı, sunucuda kurulum ve dış kopya hedefi bekliyor (🟦). 0.12 kurulum belgesindeki yapıştırılmış metin ve parolalar kaldırıldı, kök boş IT dosyaları silindi, `.gitattributes`. Migration: admin V9 (`saas_admin.token_version`), V10 (kiracı kurulum planı). Ayrıntı ve sapmalar: `yurutme/GUNLUK.md`.

> **Uygulama Notu (koşu Paket 5, 2026-11-22):** Paket 5 (temel çatı) — migration tenant V60 (mali veri/maaş/personel izinleri), V61 (günlük elle kur; giderde saklı kur ve kaynağı), V62 (personel kartı), V63 (eksik durum kural ayarı). Geliştirme/test/CI PostgreSQL 15'e indi (P5-B0, 0.10 kapandı). ✅ 0.17 ayrı `PII_ENCRYPTION_KEY`, yeniden şifreleme çalıştırıcısı ve döndürme yordamı (arama hash'i TOTP anahtarında kaldı). 🟦 0.1 konsol adımları `10_GECIS_REHBERI_TASLAK.md`'de; kiracı açılınca uygulanır. ✅ 1.21/1.32 kur önceliği satır > günlük elle > TCMB, kur giderde saklanır. 🟦 1.10 gider onayda cariye düşer (`/shipment/costs/{id}/approve|reverse`), ekrandaki Onayla/Ters kayıt düğmeleri Paket 6'da. 🟦 1.12 teslimde isteğe bağlı belge + sarı uyarı; fotoğraf zorunluluğu ayarı yok. 🟦 1.25/R.5 FINANCIAL_VIEW maskesi sefer, fatura, gider, araç masrafı ve raporlarda; teklif/tarife Paket 6. ✅ 2.11 sürücünün şirketi iş yerinden türetilir, avans/ödeme o şirketin personel carisine. ✅ 3.7 müşteri kartı ve tarife .csv şablonu (karar: CSV) önizlemeli. ✅ 9.12/9.14 personel kartı, sürücülerden üretim. 🟦 9.23 PAYROLL_VIEW/MANAGE korumalı izin (yalnız sahip verir); elden tutar ayrı izni maaş paketinde (P8). ✅ R.68 + 🟦 R.17 eksik durum çatısı ve "Eksikler" raporu (20 kural; 7 kural şemada karşılığı olmadığı için atlandı). T3 ortak katman + beş ekran ve 4.3-T "İş Yeri" terimi: DA-T notuna bakın. Ayrıntı: `yurutme/GUNLUK.md` O-40…O-48, D-22.

> **Uygulama Notu (koşu Paket 6 ve 7, 2026-11-23):** Paket 6 (`DA-6`, V64–V70): toplu fatura (cariye tek borç, kalıcı liste ve iptal), sefer belge türleri + önizleme + kayıt izi, sefer hareketleri ve tahsilat, etap taşıma bilgileri, birleşik onay kutusu + dekont (payment_evidence; eşik ve ikinci onay ayarı, eski uçlar ikinci onayda kutuya yönlenir), ödeme uyarıları + tam dışa aktarım, taşeron yakıt avansı, takım öneri ucu (🟦 4.1 puan sıralaması P10), araç operasyon durumu, ZTO Ödeme Onay ve 🟦 11.32 Masraf Türleri (yalnız listele/ekle). Paket 7 (`DA-7`, V71–V75): yakıt istasyonu/ekstre (iptal dahil)/depo kapasitesi/kısmi dolum/km geçmişi, km oranlı yakıt paylaştırma ve sürücü tüketimi (yalnız seferlerden), araç ve şoför dökümü, 🟦 9.26 ceza/hasar (sürücüye yaz; maaştan kesinti yarısı P8), servis/parça/garanti/lastik/arıza-duruş, poliçe ve aylara dağıtım (kârlılığa bağlantı P8-B5), demirbaş ve zimmet (🟦 8.5 yalnız liste; tutanak PDF P2). Doğrulama düzeni O-52 (orta kapı). Ayrıntı: `yurutme/GUNLUK.md` Paket 6–7, D-23.

> **Uygulama Notu (koşu Paket 8, 2026-11-26):** Paket 8 (`DA-8`, V76–V78): maaş tanımı (Ana/Ek ödeme, geçerlilik tarihli, toplu giriş), maaş hesapla/tahakkuk/ödeme (izin kesintisi ve borç devri, avans mahsubu yalnız eşleşme, prim; ödeme geri alma), harcırah tarifesi ve sefer hak edişi (çapraz kurla ödeme, geri alma), sürücü özet kartları ve web Hesabım sekmeleri (🟦 9.27: PWA ekranı DA-10), kârlılık tabanı ProfitBasis (faturalı/tahmini, dorse, poliçe; harcırah gideri), sefer/müşteri/araç/yakıt/bakım/finans raporları. 🟦 9.1: sefer/maaş avansı ayrımı maaş mahsubunda; avans listesi ayrımı sonra. 🟦 3.12: karar listesi `11_KARAR_LISTESI.md` hazır, ürün sahibi onayı bekliyor. 🟦 11.29: statik birebirlik denetimi `yurutme/ZTO_BIREBIRLIK.md`; ekran görüntüsü karşılaştırması Paket 13. 3.4/3.9 tarayıcı turları Paket 13. Ayrıntı: `yurutme/GUNLUK.md` Paket 8, O-56, D-25.

> **Uygulama Notu (koşu Paket 9, 2026-11-26):** Paket 9 (`DA-9`, tenant V79–V84, admin V12–V13): silme denetimi ve araç/sürücü/tarife değişiklik günlüğü (kişisel alan değeri yazılmaz), durak masrafı ve bekleme (tarifede bekleme fiyatlanmışsa ayrı bekleme 409), giderde net/KDV ve komisyon, müşteri fiyat çarpanı, faturalı/kapanmış sefere ek gider (yalnız iptal seferde 409; müşteriye yansıtma eski kuralla 422), mükerrer sefer uyarısı, kullanıcı kodu/cep, kiracı türü, cari döviz çevirme ve tahsilatta otomatik eşleştirme/"ödendi", zamanlanmış iş kilidi (admin V13), çek/kredi özeti, icmal PDF ve tonaj/nokta kırılımı, transit hatırlatması (5.9, Paket 10'dan öne alındı), görünen ad "ZTO Lojistik", ZTO cari eksikleri ve Müşteri Alacakları. 🟦 1.24: ön yüzde icmal PDF girişi ve kur yoksa 0 görünmesi açık. 🟦 11.5: FX çevirmeyle kapanan dövizli fatura açık kalemde açık görünüyor. 🟦 1.36: CRM dashboard toplamları iş yerine göre süzülmüyor. Ayrıntı: `yurutme/GUNLUK.md` Paket 9.

| # | İş | Tür |
|---|---|---|
| 🟦 0.1 | Müşteriye uygun plan tanımla ve ata. Araç sayacı dorseleri de sayar (75–80 çekici + dorseler ≈ 160 kayıt); sürücü hesapları bugün kullanıcı sınırına sayılır (80 sürücü + ofis; 3.15 sonrası ayrı sürücü sınırına); kiracı TRIAL durumundaysa ACTIVE yapılır (süresi dolan TRIAL `BillingService` tarafından askıya alınır); aylık sefer sınırı en az 300 (günde ~10 çıkış), artış payıyla 400. | Yapılandırma |
| 🟦 0.2 | Günlük veritabanı yedeği, yüklenen dosyaların yedeği, sunucu dışı kopya. | İşletme |
| 🟦 0.3 | Geri yükleme prosedürü; bir kez prova. | İşletme |
| 0.4 | `TOTP_ENCRYPTION_KEY` ve sırların ayrı yerde yedeği. | İşletme |
| 0.5 | Giden e-posta engelini çöz; davet ve şifre sıfırlamayı uçtan uca dene. | İşletme |
| 0.6 | Ters vekil başlıkları (`X-Forwarded-For`, `FORWARD_HEADERS_STRATEGY`). | İşletme |
| 0.7 | İzleme ve alarm: dış erişim denetimi, disk, yedek başarısızlığı. | İşletme |
| 0.8 | Güncelleme prosedürü: yedek → göç → `FAILED` kiracı denetimi. | İşletme |
| ✅ 0.9 | Kilit açma uçları: kullanıcı 2FA sıfırlama, SaaS yöneticisi şifre/2FA sıfırlama, ikinci SaaS yöneticisi, takılan kiracı kurulumu. | Geliştirme |
| ✅ 0.10 | Testleri PostgreSQL 15 üzerinde koş. | Geliştirme |
| 0.11 | Dosya taraması kararı (ClamAV ya da yazılı kabul). | Karar |
| ✅ 0.12 | Depo temizliği: `docs/URETIM_KURULUM.md` içindeki yapıştırılmış bölüm, kökteki iki test dosyası, `.gitattributes`; kurulum belgesini gerçek ortama göre yeniden yaz. | Geliştirme |
| 0.13 | HTTPS ve içerik güvenlik başlıklarının denetimi. (PWA'ya özel sunucu ayarları DA-10.15'e taşındı.) | İşletme |
| 0.14 | Metrik toplama: Prometheus ucu yalnız iç ağdan ya da yetkili kazıyıcıyla okunur; JVM belleği, veritabanı havuzu ve 5xx oranı için alarm (0.7 eki). | Kapsam: FAZ_01 Açık konular |
| ✅ 0.15 | Zamanlanmış işler: havuz 4 iş parçacığı, dış HTTP/SOAP çağrılarına ayrı sınırlı yürütücü, iş başına süre ölçümü ve kiracı başına zaman aşımı; ShedLock (JDBC, admin şeması) ile çift çalışma önlenir. | Kapsam: MX9 D.2 m1-3, D-S1, D-S2; 03_BACKLOG I1; FAZ_12 12.10; 04 §8 |
| 0.16 | Dosya ve yedek güvenliği: mevcut dosyaların geriye dönük ClamAV taraması; yedekler ile çek ve masraf faturası görüntüsü gibi kişisel/hesap verisi taşıyan dosyalar şifreli saklanır. | Kapsam: 03_BACKLOG X1; KVKK satır 17-18, Açık #4; FAZ_12 Ert. 12.3, 12.7 |
| ✅ 0.17 | Anahtar ayrımı ve döndürme: PII için TOTP'tan ayrı anahtar; şifreli alanları eski anahtarla çözüp yenisiyle yazan ve hash'leri yenileyen betik ve prosedür, bir kez prova (0.4 eki). | Kapsam: KVKK Anahtar döndürme; 12.1 R-6, OK-14; FAZ_12 12.1 Göç |
| 0.18 | İçerik güvenliği: nginx imajındaki CSP ve HSTS başlıkları IIS üretiminde birebir uygulanır; stillerde 'unsafe-inline' yerine nonce değerlendirilir (0.13 eki). | Kapsam: GUVENLIK Açık #1, #4 |
| 0.19 | Migration güvencesi: her DA fazındaki migration (Z17–Z39, ZA2–ZA3 karşılıkları) boş ve veri dolu kiracıda göç IT'siyle sınanır; sürüm öncesi ve sonrası FAILED kiracı denetimi. | Kapsam: 04 §4; FAZ_12 Kabul (Z01–Z39 temiz/dolu şema) |
| 0.20 | Hız sınırı: /settlements/check (LIMITED ikili arama kâhini), çek, masraf ve /finance/reports/* uçlarında kullanıcı başı sınır; ağır rapor uçlarında kota. | Kapsam: FAZ_12 Ert. 12.3, 12.7, 12.8; 12.2 R-13, OK-12.2-31; 12.2a R-11 |
| 0.21 | Dışa aktarımda formül enjeksiyonu önlemi: =, +, -, @ ile başlayan metin hücrelerine önek; CSV, Excel ve firma verisi ZIP'i dahil. | Kapsam: FAZ_11 Kararlar; TenantDataExporter.csv() |
| 0.22 | Bağımlılık temizliği: kullanılmayan postcss-prefix-selector kaldırılır, typescript-eslint güncellenir (minimatch uyarısı); OpenAPI null'lanabilirlik denetimi tüm DTO'lara yayılır. | Kapsam: GUVENLIK Açık #2; 12.1 Rev 2 U-22; 12.2a OK-12.2a-15 |
| 0.23 | Test süresi: test sınıfı başına paylaşılan firma şeması ya da paralel JVM; hedef tam doğrulama 10 dakikanın altı, DA migration'ları arttıkça izlenir. | Kapsam: 03_BACKLOG X8 |

**Kabul:** yedekten boş veritabanına geri yükleme yapıldı ve uygulama açıldı; davet postası dış adrese ulaştı; sunucu durdurulunca uyarı geldi; 150 araç kaydı ve 90 kullanıcı plan sınırına takılmadı.

## DA-1 — Sefer çekirdeği ve satış akışı düzeltmeleri

Sunumda anlatılan akışın eksik halkaları ve günlük operasyonun kaldıramadığı değişiklikler.

> **Uygulama Notu (koşu Paket 3, 2026-11-20):** Migration tenant V48 (yük kaleminde brüt/dara, fiş ve kantar no), V49 (`shipment_change_log`), V50 (`quote_delivery`, sefer `quote_id` ve teklif satırı başına tek sefer kısmi tekil indeksi), V51 (`fleet_settings.document_policy` engelle/uyar ve zorunlu belge kümeleri; `block_on_expired` kaldırıldı — yayın öncesi yedek şart). Uçlar: `PATCH /shipments/{id}` (FULL: teklif/planlı, RESTRICTED: yüklü/yolda — alıcı, teslim tarihi, not, fiyat; NOTES_ONLY sonrası; fiyat faturasız her durumda düzeltilir), yük kalemi ekle/güncelle/sil, `GET /change-log`, `GET /next-steps` (tek kural tablosu `ShipmentTransitions`), `POST /legs/{id}/swap` (yolda değişim etabı böler, gecikmiş etapta tahmini varış zorunlu), yolda iptal (neden zorunlu; cariye bağlı açık gider varsa 409), `POST /quotes/{id}/email` (PDF ekli, alıcı başına sonuç, `quote_delivery`), `POST /quotes/{id}/shipments` (satır başına sefer, satır ikinci kez dönmez), zorunlu belge politikası (belge engeli 422 DOCUMENTS_INVALID), `GET /shipments` çoklu süzgeç + `GET /shipments/facets` (kaskad adet, `facet=plate&q=`). Ekranlar: sefer listesi durum çipleri (Planlandı, Yolda, Teslim edilmedi, Teslim edildi, İptal) ve aramalı dinamik süzgeç kartları (`components/filters/FacetFilterBar`), süzgeç adreste; satırda sonraki adım düğmesi ve pasif nedeni; sağ çekmece (genel, etaplar ve km, yük, belgeler, günlük); sade yeni sefer formu; teklif ekranında e-posta ve sefere dönüştür. Kısmi (🟦): 1.7 ruhsat enum'da yok, takograf personel belge tipi üzerinden; 1.9 yalnız sefer günlüğü (araç, sürücü, tarife ve denetim ekranı süzgeci yok); 1.14 açan kullanıcı süzgeci, fatura/irsaliye no araması, gelir-gider-marj alt toplamı, araç tipi kolonu yok. Ayrıntı: `yurutme/GUNLUK.md`.

> **Uygulama Notu (koşu Paket 4, 2026-11-21):** Migration tenant V52 (`freight_invoice.kind` FREIGHT | CANCELLATION_FEE), V53 (`shipment_stop`, `location_point` — isteğe bağlı iş yeri), V54 (gider/araç masrafında masrafın sahibi ve yansıtılacak cari, `freight_invoice_line`), V55 (`must_change_password`); admin V11 (kiracıya özel sınırlar). Uçlar: `POST /shipments/{id}/cancel-with-costs` (kısmi bedelle iptal — açık giderler onaylanır/düzeltilir ya da reddedilir, onaylanan `close()` ile aynı yoldan tedarikçi carisine, isteğe bağlı iptal bedeli faturası; kârlılıkta "iptal zararı"), sefer durakları (sıra, alım/teslim, nokta kartından seçim; durak varken çıkış/varış duraklardan türetilir), yükleme/teslim noktası kartı + süzgeç, `GET /shipment/rebill-costs` (müşteriden tahsil edilecekler; faturaya ek kalem, cariye tek kayıt, faturalanmış gider düzeltme/ters kayıtta 409), yönetici şifre tanımlama/sıfırlama ve ilk girişte zorunlu değişim (sunucu kapısı), devre dışı/etkin, SaaS konsolundan kiracı sınırı ve kiracı kullanıcısı şifre sıfırlama (aynı güvenli yoldan), masraf/teklif/alış faturası/cari listelerinde sunucu süzgeç parametreleri. Ekranlar: iptal diyaloğu, ruhsat (süresiz bitiş), sefer listesinde açan kullanıcı/fatura-irsaliye no/araç tipi/taşeron plakası süzgeci ve gelir-gider-marj alt toplamı, çekmecede Duraklar ve Teslim sekmesi, Noktalar ve Müşteriden tahsil edilecekler listeleri, gider formunda masrafın sahibi, fatura diyaloğunda ek kalem, kapanış/araç uyarısı; teklif, fatura, masraf, cari, araç, sürücü ve kullanıcı listelerinde aramalı süzgeç kartları (≤ 200 kayıtta istemci, üstünde sunucu süzgeci ve sayfalama); araç ve sürücü kartı sağ çekmecede tek ekran; D-9 (ZTO onay penceresi) düzeldi. Kısmi (🟦): 1.17 durak durumu/rengi sürücü uygulamasından güncellenmiyor, durak başına teslim kanıtı yok, yeni sefer penceresinde durak girişi yok; 1.40 kısmi faturalanan seferde kalan yansıtma kalemi listede kalır (1.11 ya da "bize ait"e çevirme), araç çekmecesinde masraf sekmesi yok; 3.15 ikinci yarı (DA-10 öncesi) bekliyor. Ayrıntı: `yurutme/GUNLUK.md`.

> **Uygulama Notu (koşu Paket 4b, 2026-11-22):** Migration tenant V56 (`driver_advance_request` + olaylar, `driver_payment`, şirket avans eşiği), V57 (`driver_leave_request`; DRIVER rolünün açılışı `/hesabim`), V58 (araç masrafında ödeyen SUPPLIER/FUND/DRIVER, sürücü, sefer, fiş no, KDV; yeni sistem kalemleri WASH/PARKING/VEHICLE_OTHER), V59 (`cost_share` — masrafın müşteri/taşeron/sürücü/bize ait paylara bölünmesi, yansıtma faturası, taşeronda DEDUCT/SEPARATE; yeni belge tipi). Uçlar: iptal bedeli faturasını yeniden kesme ve sefer fatura geçmişi; denetim günlüğü süzgeci + facet; avans talebi (sürücü web ve ofis kanalı PHONE/OFFICE, yönetici → finans onayı, eşik üstü doğrudan ödeme, ödeyen adı açıklamada), sürücüye maaş/prim/harcırah basit ödemesi + aynı tutarda tahakkuk; izin talebi (onay/ret/iptal; "izinde" türetilir, atamada uyarı DRIVER_ON_LEAVE); sürücü listesi verisi (aktivite, aylık sürüş günü, bekleyen talepler); sürücü self uçları `/driver/me`, `/driver/trips/list|{id}/detail`, avans/izin (yalnız kendi kaydı, başkasınınki 404); masraf paylaşımı `PUT /costs/shares`, yansıtma faturası kes/iptal. Ekranlar: sol menüde Sürücüler ve Araçlar; sürücü listesi (aramalı dinamik süzgeç, talep simgeleri, satır menüsü) ve sürücü işlem sayfası; ofis avans/izin talepleri; sürücü web "Hesabım" (`/hesabim`, yalın kabuk; kurulu PWA'da açılış `/driver`, PWA kodu değişmedi); masraf ekleme (araç + sürücü + sefer tek kayıt, mükerrer uyarısı) ve pay düzenleyici; operasyon, CRM, finans, rapor, depo, gümrük, entegrasyon listelerinde boş durumda ekleme düğmesi ve süzgeç; tarih alanları DateField; ZTO dar ekran taşması (yalnız kabuk eki) ve TOPLAM satırı. Kısmi (🟦): 10.5 PWA avans ekranı DA-10; 9.27 maaş/izin kesintisi/zimmet dilimleri DA-9; 9.11 gün hesabı, hak ve bakiye yok (asgari talep); 9.26 yalnız masraf payı yolu (kaza/kayıp/ceza formları yok). Ayrıntı: `yurutme/GUNLUK.md`.

| # | İş | Kaynak |
|---|---|---|
| ✅ 1.1 | Sefer düzenleme: tarih, adres, yük, fiyat, müşteri; duruma göre kural, denetim kaydı. | 7.23, 8.14 |
| ✅ 1.2 | Yoldaki seferde araç, dorse, sürücü değişimi ve yoldaki seferin iptali. | Faz 4 |
| ✅ 1.3 | Sefer ekranında birden çok yük kalemi. | Faz 4 |
| ✅ 1.4 | Teklif PDF'inin müşteriye e-postayla gönderilmesi. | 8.2 |
| ✅ 1.5 | Tekliften tek eylemle sefer: satır(lar)dan sefer üretme. | 8.3 |
| ✅ 1.6 | Kırılımlı kârlılıkta faturası kesilmemiş seferlerin tahmini olarak gösterilmesi; araç kırılımında dorse. | 7.4, 7.5 |
| ✅ 1.7 | Zorunlu belge kümesinin firma ayarı olması (engelle / uyar): kasko, K belgesi, U-ETT, egzoz, ruhsat, takograf. | 7.14 |
| ✅ 1.8 | Yumuşak silmelerde denetim olayı; mesafe satırının yumuşak silmeye çevrilmesi. | 7.19 |
| ✅ 1.9 | Sefer, araç, sürücü, tarife değişikliklerinde alan düzeyinde değişiklik günlüğü; denetim ekranında süzgeç. | 7.21 |
| 🟦 1.10 | Faturasız kapanış: giderlerin fatura beklemeden cariye düşmesi. | Faz 4 |
| ✅ 1.11 | Dönemsel / çok seferli fatura. | Faz 4 |
| 🟦 1.12 | Web tarafında teslimde imzalı belge; fotoğraf zorunluluğunun firma ayarı olması. | 8.7 |
| 1.13 | HGS/OGS içe aktarımında seferi bulunmayan geçişin araç gideri olarak kaydı. | 7.11 |
| ✅ 1.14 | Sefer listesi: durum sekmeleri ve sayıları; satır işlem menüsü (düzenle, fatura, gider, ödeme/tahsilat, belge yükle); araç tipi, yük ve tonaj kolonu; tarih, müşteri, yükleme yeri, güzergâh, açan kullanıcı süzgeci; fatura/irsaliye no araması; gelir, gider, marj ve alt toplam satırı. | Rakip F11, F52 |
| ✅ 1.15 | Sade yeni sefer formu: gelişmiş alanlar katlanır, il/ilçe seçimi, form içinden hızlı araç, cari ve sürücü tanımı. | Rakip F03 |
| ✅ 1.16 | Yük kaleminde fiş/kantar no; sefer tonajının kalemlerden hesaplanması. | Rakip F04 |
| ✅ 1.17 | Sefer durakları: sıra, alım/teslim tipi, gönderen/alıcı cari, il/ilçe, adres, konum, planlanan tarih, yük; durak durumu ve rengi (sürücü uygulamasından güncellenir); durak başına teslim kanıtı ve belge; sefer detayında rota özeti (durak sayısı, teslim edilen/bekleyen, toplam km). | Rakip F15–F18 |
| ✅ 1.18 | Yükleme/teslim noktası (fabrika, tesis) kartı: ad, adres, il/ilçe, enlem/boylam (isteğe bağlı; 9.27 için), bağlı cari, irtibat; seferde çıkış ve varış bu karttan seçilir, raporlarda süzgeç olur. | Rakip F54 |
| ✅ 1.19 | Sefer ekranından gider ve tahsilat: alış faturasını ya da masrafı sefere bağlama; yakıt, harcırah ve geçiş giderinde isteğe bağlı ödeme kasası/bankası; sefer tahsilatı; sefere bağlı tüm hareketler tek listede, düzeltme ters kayıtla. | Rakip F19, F20, F21, F74 |
| ✅ 1.20 | Sefer giderinde net/KDV ayrımı; ceza ve komisyon gider türleri; harcırahta etap sürücüsünün carisi kendiliğinden gelir; sefer kâr kartında gider türü kırılımı. | Rakip F07, F20, F23 |
| ✅ 1.21 | Sefer giderlerinde elle kur alanı (boşsa TCMB); döviz tutar ve TL karşılığı birlikte gösterilir. | Rakip F13 |
| ✅ 1.22 | Tanımlanabilir sefer belge tipleri (kantar fişi, teslim evrakı, arıza, fatura-fiş, diğer), belge no ve açıklama; sefer dosyalarında önizleme. | Rakip F24, F25 |
| ✅ 1.23 | Toplu faturanın ayrıntısı (1.11): müşteri ve tarih aralığıyla sefer seçimi, araç ve sürücü süzgeci; sefer başına kalem ya da tek kalem; sefer başına tek etkin fatura, faturalanmış sefer seçilemez. | Rakip F26, F27 |
| 🟦 1.24 | Müşteri ve dönem için logolu sefer icmali / mutabakat PDF'i (tarih, güzergâh, plaka, tutar, faturalı/faturasız). | Rakip F29 |
| 🟦 1.25 | Mali veri görme izni: izni olmayan kullanıcıya sefer, teklif, araç ve rapor yanıtlarında fiyat, maliyet ve kâr alanları sunucuda gizlenir. | Rakip F87 |
| ✅ 1.26 | Detay ekranlarında oluşturan ve son güncelleyen kişi ile tarih bilgisi. | Rakip F91 |
| ✅ 1.27 | Kârlılık raporuna tonaj kolonu ve yükleme/teslim noktası kırılımı. | Rakip F53 |
| 1.28 | Sefer belgelerinde küçük resimli galeri; sevk fişi PDF'ini süreli bağlantıyla WhatsApp'tan şoföre ya da müşteriye gönderme düğmesi. | Rakip F10 |
| ✅ 1.29 | Müşteri kartında fiyat çarpanı (%): genel tarife fiyatına otomatik uygulanır; yük türü seçilince tarife satırından fiyat önerilir. | Rakip F06 |
| ✅ 1.30 | Hata: ZTO tablolarında "Tümü" 1000 satır istiyor, sunucunun sayfa sınırı 200 (`application.yml` `max-page-size`, `dataTableLogic.ts` `toPageRequest`); 200'den fazla kayıt sessizce kesiliyor olabilir. Tarayıcıda doğrula, düzelt; kesilme varsa kullanıcıya uyarı göster. | Rapor denetimi |
| ✅ 1.31 | Kapanmış seferde düzeltme: sefer yeniden açılmadan ek gider/gelir ve sonradan gelen sürücü masrafı onaylanıp ters kayıt düzeniyle cariye yazılır, kârlılığa yansır; navlun faturasında taslak ve önizleme. | Kapsam: FAZ_04 Sapmalar; FAZ_10 Kararlar (kapanmış sefere masraf) |
| ✅ 1.32 | Dövizli sefer giderinde finans kaydı ve kârlılık aynı kuru kullanır (giriş günü ya da 1.21'deki elle kur); fark kalırsa kârlılıkta işaretlenir. | Kapsam: FAZ_04 Sapmalar (kapanış/giriş kuru) |
| 1.33 | Teslimde eksik/hasarlı işareti, eksik adet, hasar notu ve fotoğrafı, teslim edilen miktar ve teslim kantar tonajı durak bazında; R.14 OTIF in-full, R.79 fire ve R.23 karnesine girdi. | Kapsam: FAZ_09 Kabul eksikleri; 03_BACKLOG J2; 02 R.14, R.79 |
| 1.34 | Çok etaplı seferde durum etap bazlı tutulur; sürücü yalnız kendi etabının durumunu ve duraklarını güncelleyebilir. | Kapsam: FAZ_10 Kararlar |
| ✅ 1.35 | Sefer ve araç maliyetinde tek KDV tabanı: yakıt KDV hariç toplanır; MUI sefer kartı Gider toplamı maliyet tablosuyla aynı kalemlerden hesaplanır. | Kapsam: FAZ_12 Ert. 12.8 B4; SMK-12.8-01, SMK-12.8-02; B4-R9-04 |
| 🟦 1.36 | İş yeri kapsamı tamamlama: denetim günlüğü, teklif/sözleşme dışı CRM, route_distance, road_permit ve stock_item uçlarında LIMITED kullanıcıya kapsam süzgeci ya da yazılı kabul. | Kapsam: FAZ_12 12.1 OK-19; 04 §10 |
| ✅ 1.37 | Şirkete bağlı cari kartıyla başka şirketin iş yerinden teklif ya da sefer açılınca 422 COMPANY_MISMATCH ya da onaylı uyarı (MX5 D6, 12.1 OK-28). | Kapsam: FAZ_12 12.1 Açık kalanlar; 12.1 OK-28 |
| ✅ 1.38 | MUI etap atama formunda taşıma şekli (transportMode) seçimi; API zaten kabul ediyor. | Kapsam: 12.7 §0.3 |
| 1.39 | Uluslararası tamamlayıcılar: CMR resmi alanları ve hukuk onayı, transit teminatının finansa yazımı, GTİP, ülke ve gümrük idaresi kod doğrulaması, ADR muafiyet kuralı; BİLGE/NCTS kararı. | Kapsam: FAZ_04 Sapmalar; FAZ_07 Sapmalar; 02 DA-R karar 4 |
| ✅ 1.40 | Masrafın sahibi (karar 31): sefer ve araç masraflarında (yakıt, geçiş, harcırah, liman/gümrük, bekleme vb.) "müşteriye yansıtılacak / bize ait" seçeneği ve yansıtılacak müşteri (varsayılan: seferin müşterisi). Yansıtılacak masraf faturalanana dek "müşteriden tahsil edilecekler" listesinde (müşteri, sefer, tutar, bizim ödediğimiz tarih, gün) belirgin görünür; sefer kapanışında ve araç detayında faturalanmamış yansıtılacak masraf için uyarı; navlun ya da toplu faturaya (1.11) ek kalem olarak bağlanır (kaynak masraf id, bir masraf tek fatura; cariye fatura ile yazılır, masraf kaydında müşteri carisine ayrı yazım yapılmaz). Kârlılıkta yansıtılan masraf gider + gelir olarak iki yönlü görünür, faturalanmamışsa "tahmini". | 03 S-2 yanıt 1 |

**Kabul:** planlanmış seferin tarihi ve fiyatı değişti, günlükte eski ve yeni değer görünüyor; kabul edilmiş tekliften tek eylemle sefer açıldı ve teklif e-postası müşteriye ulaştı; faturası kesilmemiş sefer araç ve müşteri kârlılığında "tahmini" olarak göründü; K belgesi dolmuş araç atanamadı.

**Not:** 1.10 ve 1.11 finans motoruna dokunur; tekrar önleme ve ters kayıt düzeni korunur.

## DA-2 — Filo temel verisi

Sonraki fazların dayandığı veri modeli.

> **Uygulama Notu (koşu Paket 2, 2026-11-20):** Migration tenant V42 (araç–sürücü, çekici–dorse eşlemesi, geçerlilik tarihli), V43 (km geçmişi; etapta başlangıç/bitiş/gerçek km), V44 (araç ayrıntıları, `tracking_provider` asgari tablo), V45 (personel belge tipi + `driver_document`), V46 (sürücü işe giriş, uyruk, T.C. no/adres şifreli+hash+maskeli; `branch_id` en eski etkin iş yerine atanıp NOT NULL — iş yeri hiç yoksa varsayılan iş yeri açılır), V47 (taşeron etabı plaka/dorse/şoför). Uçlar: eşleme ata/değiştir/iptal + geçmiş, km gir/iptal, belge tipi CRUD, araç/sürücü kart alanları, `/fleet/import` (.xlsx şablon, önizleme, ya-hep-ya-hiç). Ekranlar: araç detay (eşleme geçmişi, km, cihaz/belgeler), sürücü formu, belge tipleri, araç tür/durum süzgeci, sefer listesinde araç/sürücü kolonu ve süzgeci. Kısmi (🟦): 2.2 etap km girişi ve gider km'sinin geçmişe yazılması ekranı yok (P3-UI); 2.6 sürücü belgeleri ve takip cihazı içe aktarmada yok, plan sınırı yalnız kayıtta denetlenir; 2.10 ortak/UBL paylaşım izni (Z39) yok; 2.11 avans/maaş şirket türetmesine dokunulmadı; 2.12 taşeron plaka/şoför giriş ekranı yok (P3-UI). Sürücü ücreti yazılmadı (DA-9). Ayrıntı: `yurutme/GUNLUK.md`.

| # | İş | Kaynak |
|---|---|---|
| ✅ 2.1 | Kalıcı araç–sürücü eşlemesi (geçerlilik tarihli, geçmişi saklı) ve çekici–dorse eşlemesi; atamada varsayılan gelir. | 1.13, 2.13, 10.19 |
| ✅ 2.2 | Km kaydı: araç kartından km girişi, km geçmişi, etapta başlangıç/bitiş sayaç değeri ve gerçekleşen km. | 1.6, 2.4 |
| ✅ 2.3 | Araç kartında takip sağlayıcısı seçimi ve cihaz seri numarası. | 10.18 |
| ✅ 2.4 | Araç kartına şasi/motor no, ruhsat bilgisi; sürücü kartına T.C. no, işe giriş, adres (ücret DA-9 personel kartında). | Faz 5 |
| ✅ 2.5 | Araç tipi ve donanım alanları (kasa tipi, soğutma, kapasite) — uygunluk süzgeci için. | 10.4 |
| ✅ 2.6 | Araç, dorse, sürücü, belge bitiş tarihleri ve güncel km için toplu içe aktarma (şablon + önizleme). | — |
| ✅ 2.7 | Araç listesinde tür ve durum süzgeci; sefer listesinde araç ve sürücü kolonu ile süzgeci. | 1.3, 2.3 |
| ✅ 2.8 | Araç kartına açıklama; piyasa (kiralık) aracında nakliye firması carisi ve şoför adı/telefonu, atamada bu bilgilerle gelmesi. | Rakip F58 |
| ✅ 2.9 | Personel belge tipi tanımı (süreli/süresiz, uyarı günü, zorunlu, yalnız sürücü): takograf kartı, adli sicil, iş sözleşmesi, SGK girişi; listede eksik belge rozeti. | Rakip F64 |
| 🟦 2.10 | Sürücü T.C. kimlik no ve adresi PersonalDataProtector ile şifreli, hash'li ve maskeli; uyruk alanı; ortağa ve e-İrsaliye UBL'ine yalnız paylaşım izni açıkken gider (2.4 eki, Z39). | Kapsam: KVKK Teknik önlemler; MX9 A.3, A.11 V2xS5; 04 Z39 |
| ✅ 2.11 | driver.branch_id zorunlu: boş sürücüler içe aktarımda iş yerine atanır; sürücünün şirketi iş yerinden türetilir, avans ve maaş doğru şirkete yazılır (MX5 D15). | Kapsam: MX5 §3.2 D15; 12.1a §1.2; V6__create_fleet.sql |
| 🟦 2.12 | Taşeron etabında plaka, dorse, şoför adı ve telefonu saklanır (assignCarrier boşaltmaz); Sevk Nakliye Masrafları detay sütunları dolar. | Kapsam: 12.7 §0.3 |

**Kabul:** her aracın sorumlu sürücüsü ve dorsesi tanımlı, sürücü değişimi geçmişte görünüyor; 75 araç ve sürücü Excel'den içe alındı; sefer listesi araca ve sürücüye göre süzülüyor.

## DA-3 — Veri aktarımı, eğitim, pilot

| # | İş |
|---|---|
| 3.1 | Cari, açılış bakiyesi ve açık fatura aktarımı (müşteri verisiyle prova). |
| 3.2 | Güzergâh/mesafe tablosu ve tarifelerin ilk yüklemesi. |
| 3.3 | Rol ve kullanıcı kurulumu; iş yeri kapsamları. |
| 3.4 | Tarayıcıda uçtan uca deneme: teklif → sefer → atama → teslim → fatura → tahsilat. |
| 3.5 | Kullanıcı eğitimi ve kısa kılavuz (operasyon, muhasebe, filo, sürücü). |
| 3.6 | Pilot: sınırlı sayıda araçla gerçek seferler; bulguların kaydı. |
| ✅ 3.7 | İçe aktarımlarda .xlsx dosyasının doğrudan kabulü ve indirilebilir şablon; müşteri kartı ve tarife satırları için önizlemeli toplu içe aktarım (rakip F92). |
| ✅ 3.8 | Kullanıcı kartına kullanıcı kodu ve cep telefonu alanı (rakip F84). |
| 3.9 | Faz 0–11 notlarında tarayıcıda denenmedi yazılan ekranların turu: 2FA, rol, çek/senet, transfer, taşeron, çok etap, depo, gümrük, e-belge iptali, avans, plan formu, SaaS formları, PDF'ler. (kaynak: FAZ_01–FAZ_11 Uygulama Notları) |
| 3.10 | Geçişte banka/kasa açılış bakiyesi ile portföydeki ve verilmiş çek/senetlerin önizlemeli .xlsx içe aktarımı (şirket, vade, keşideci, banka). (kaynak: GECIS_REHBERI §3) |
| 3.11 | GECIS_REHBERI.md yenilenir: şirket/şube/iş yeri kurulumu, fon açılışı, araç/sürücü/zimmet içe aktarımı, .xlsx şablonları, ZTO finans menü yolları. (kaynak: GECIS_REHBERI tümü) |
| 🟦 3.12 | Faz 12 otonom kararlarının (12.1a K-2…K-5, OK-1…52, OK-12.2-*, 12.2a, 12.3, 12.7, 12.8) ürün sahibiyle toplu onayı; muhasebe etkili olanlar mali müşavire, değişenler ilgili DA fazına. (kaynak: FAZ_12 Kararlar/sapmalar 12.1–12.8; 12.1a §9.1) |
| 3.13 | Pilot öncesi üretim sunucusunda gerçekçi veriyle (≈160 araç ve dorse, 3 yıllık ~11.000 sefer) pano, sefer ve rapor uçlarında yük ve yanıt süresi ölçümü; yavaş uçların listesi. (kaynak: 03_BACKLOG X7) |
| ✅ 3.14 | Kullanıcı yönetimi (karar 24): yönetici her kullanıcıya (sürücü dahil) davet e-postası beklemeden şifre tanımlar ya da sıfırlar, isteğe bağlı "ilk girişte değiştir"; kullanıcı kendi şifresini değiştirir; devre dışı bırakma ve yeniden etkinleştirme (oturumlar düşer); hepsi denetim kaydında. Mevcut `IdentityAdminController` uçlarına eklenir. (kaynak: 03 S10) |
| 🟦 3.15 | Kiracı bazında plan sınırları (karar 26): SaaS konsolunda kiracıya özel sınır (kullanıcı, araç, şirket, şube, aylık sefer) planın değerini ezer (admin migration, yedek V11) — E1 öncesi. İkinci yarı (DA-10'dan önce): `LimitedResource.DRIVERS`, sürücü hesapları kullanıcı sınırına değil sürücü sınırına sayılır (GUNLUK D-12). (kaynak: 03 S12) |
| ✅ 3.16 | Kiracının "demo" işareti ve ekranlardaki demo ifadeleri: gerçek müşteri demo görünmez; konsolda kiracı türü (demo/deneme/gerçek) düzenlenir. Ürün sahibi metinleri sonra verecek; E1 için gerekmez (DA-14 ile birlikte yapılabilir). (kaynak: 03 S12) |

**Kabul:** müşterinin gerçek araç ve cari listesi sistemde; pilot seferler baştan sona sistemde yürüdü; bulgular sınıflandı.

## DA-4 — Akıllı atama ve performans puanı

| # | İş | Kaynak |
|---|---|---|
| 🟦 4.1 | Öneri ucu: sefer kaydedilmeden, güzergâh, tarih ve yük bilgisiyle çalışır; sıralı takım önerisi (çekici + dorsesi + sürücüsü) döner. | 10.14 |
| ✅ 4.2 | Yeni sefer formunda öneri paneli: uygun takımlar kendiliğinden listelenir, tek eylemle atanır. | 10.14 |
| ✅ 4.3 | Yolda gelen kaynaklar: hangi seferde, nerede ve ne zaman boşalacağı; yeni yükleme yerine uzaklık. | 10.5 |
| 4.4 | Uygunluk süzgeci: araç tipi, kapasite, soğutma, ADR; uygun olmayanın nedeni gösterilir. | 10.4 |
| 4.5 | Performans puanı, 1. aşama (eldeki veriyle). Sürücü: zamanında teslim, sefer sayısı, uzun yol ve uluslararası deneyim, masraf ret oranı, belge durumu. Araç: yaş/yenilik, fiziki durum (araç kartında elle 1–5 değerlendirme ve tarihi), yakıt tasarrufu (tüketim sapması), onarım gideri/km, belge durumu (karar 27). | 2.12, 10.15 |
| 4.6 | Puan ağırlıklarının firma ayarı olması; puanın nasıl oluştuğunun ekranda görünmesi. | 10.15 |
| 4.7 | Performans puanı, 2. aşama: ceza, hasar/kaza, gerçekleşen km, gecikme uyarıları (DA-5, DA-7, DA-9 verisiyle). | 10.16 |
| 4.8 | Sıralama ve gösterim (karar 27, 28): öneride önce aracın sabit sürücüsü (2.1 eşlemesi), sonra puan sırası; sürücü ve araç adı her seçim listesinde, öneride ve atama satırında "Ad (puan)" biçiminde; puan sürücü uygulamasında gösterilmez. | 03 S13, S14 |

**Kabul:** yeni sefer formunda güzergâh ve tarih girilince uygun takımlar puan sırasıyla listelendi; yoldaki bir araç "şu tarihte şurada boşalır" bilgisiyle göründü; belgesi dolan ve çakışan kaynaklar nedeni yazılarak ayrıldı.

**Karar (2026-11-20, karar 27):** aracın sabit sürücüsü önceliklidir; puan her zaman parantez içinde görünür.

## DA-5 — Araç takip, harita, varış uyarısı

| # | İş | Kaynak |
|---|---|---|
| 5.1 | Takip sağlayıcı ayarları: firma yönetim sayfasında şirket başına birden çok sağlayıcı (ad, tür, API adresi, kullanıcı adı; Arvento için PIN1 ve PIN2 — "şifre" alanı yok; gizli alanlar şifreli saklanır); "bağlantıyı sına" Arvento'da `GetLocalDateTime` çağırır. `tracking_provider`'a `company_id` ve bağlantı kolonları eklenir (yeni tenant migration). Mevcut şirket e-belge ayarı yapısı örnek alınır. | 10.17 |
| 5.2 | Sağlayıcı arayüzü ve Arvento bağlayıcısı (ASP.NET `.asmx`, XML; belge v1.5 s.1): `GetVehicleStatusV2` ile tüm filo tek çağrıda, varsayılan dakikada bir (ayarlanabilir); `Compress=0` sabit (sıkıştırılmış yanıt .NET BinaryFormatter, Java'da okunamaz). Tanımlayıcı Node (cihaz no): araç kartındaki alan "Cihaz no (Arvento Node)"; `GetLicensePlateNodeMappings` ile plakadan otomatik eşleme önerisi. İkinci sağlayıcı aynı arayüzle. | 10.8 |
| 5.3 | Konum saklama ve temizleme kuralı; `vehicle_position`'a yön, odometre ve sağlayıcı kolonları; zaman GMT'den `timestamptz` (belgedeki "tr = UTC+2" bilgisi güncel değil, saat dilimi testle doğrulanır); boştaki aracın konumu da gelir. | 10.8 |
| 5.4 | Harita ekranı: filo konumu, sefer güzergâhı, araç bazında güzergâh geçmişi; geçmiş kendi kaydımızdan, eksik aralık `GeneralReport(chkLocation=1)` ile araç bazında doldurulur. | 10.7 |
| 5.5 | Tahmini varış hesabı ve seferde gösterimi; güzergâh mesafesinin otomatik hesaplanması. | 10.9 |
| 5.6 | Varış gecikme uyarısı: planlanan varışa yetişemeyecek sefer için pano göstergesi ve bildirim. | 10.9 |
| 5.7 | Müşteri takip sayfasında konum ve tahmini varış. | 10.11 |
| 5.8 | Sağlayıcı km'si: etap için `VehicleDistanceReport(Node, etap başı, etap sonu)`; bu GPS odometresidir (gösterge km'si yalnız CAN/OBD'li araçta `CanBusOBDOdometerInfoReport`), bu yüzden araç sayacını ve geriye gitmeme kuralını etkilemez, km geçmişine `PROVIDER` kaynağıyla yazılır. Etapta operasyonun girdiği km esas kalır, sağlayıcı km'si ayrı kolonda karşılaştırma ve fark işareti olarak görünür (karar 19; V43'teki tek `actual_km` yetmez, yeni tenant migration). | 1.6 |
| ✅ 5.9 | Transit süresi ve teminat hatırlatması; açık transit belgesi sefer kapanışını uyarır (müşteri uluslararası sefer yapıyor). | Faz 7 |
| 5.10 | SMS sağlayıcısı: müşteri ve sürücü bildirimi, belge hatırlatması. | Faz 8 |
| 5.12 | Arvento'dan konum dışı veriler: yakıt seviyesi (yalnız CAN bus'lı araçta: `CanBusFuelInfo`, `FuelConsumptionReport`), kontak ve hareket durumu (`VehicleLastStateReport2`), günlük kontak/rölanti/duraklama süreleri (`VehicleOperatingReport`, `IgnitionDurationReport`), alarmlar (`GetVehicleAlarmStatusV2`: hız, ani ivme/fren, bölge, kapı, sıcaklık), sürücü kartı (`GetDriverInfo`, `GetDriverNodeMappings`); saklama ve araca/sürücüye/sefere bağlama. **Bu API'de yok:** arıza kodu ve takograf (sürüş-dinlenme) — Arvento'ya ayrı servis sorulur, yoksa elle girilir. | Karar (DA-R) |
| 5.11 | Operasyon panosunda bugün tamamlanan sefer ve bugünkü km; seçili seferde ilerleme %, kalan mesafe, tahmini varış ve "son konum x dk önce". | Rakip F12 |

**Kabul:** 75 aracın konumu Arvento'dan otomatik geliyor ve haritada görünüyor; ikinci bir sağlayıcı ayarı eklenip araçlara atanabildi; planlanan varışa yetişemeyecek sefer panoda uyarı verdi; müşteri bağlantısında araç konumu ve tahmini varış göründü.

**Bağımlılık:** Arvento rapor web servisi belgesi v1.5 alındı (karar 29); diğer sağlayıcıların belgeleri DA-5 başlarken istenir; harita sağlayıcısı seçimi (lisans ve maliyet).

**Arvento'ya / ürün sahibine sorulacaklar (DA-5 başlamadan):** PIN1 ve PIN2 kim verir, hesapta web servis ve rapor servisleri lisanslı mı; sunucu `ws.arvento.com` mu müşteriye özel IP mi, `https` var mı, IP beyaz listesi isteniyor mu; çağrı sıklığı sınırı ve test hesabı; 75 araçta CAN bus, sürücü tanıma ünitesi ve takograf bağlantısı var mı; arıza ve takograf için ayrı servis var mı; güncel WSDL (belge tarihsiz, `GetVehicleStatusV3` alanları yazılmamış).

## DA-6 — Yasal e-belge (Faz 12.10)

| # | İş |
|---|---|
| 6.1 | Uyumsoft gerçek sağlayıcısı: e-Fatura, e-Arşiv, e-İrsaliye; şirket başına saklanan ayarın kullanılması. |
| 6.2 | UBL'nin GİB şemasıyla doğrulanması; GİB biçiminde belge numarası. |
| 6.3 | Durum sorgulama, iptal, ret, yeniden gönderim. |
| 6.4 | Gelen e-fatura kutusu; alış faturasına dönüştürme. |
| 6.5 | Alış faturasında tevkifat ve satır kırılımı. |
| 6.6 | Depo faturasının e-belge olarak gönderilmesi (bu müşteride depo hizmeti yok; ticari SaaS için, DA-14 sonrasına kadar ertelenebilir). |
| 6.7 | Eski `edocument_settings` tablosunun kaldırılması (Z40). |
| 6.8 | Navlun faturasında kalem tablosu: kalem bazında KDV, GİB kodlu tevkifat, iskonto, döviz ve TL karşılığı, canlı toplam; UBL'de çok kalem (rakip F28). |
| 6.9 | Gönderim diyaloğu: entegratörden mükellef sorgusu ile e-Fatura/e-Arşiv otomatik seçimi, senaryo ve tip, şirket serisi, açıklamaya sefer no ve plaka; navlun faturasından tek tıkla gönderim; VKN/TCKN eksik uyarısı (rakip F31, F32). |
| 6.10 | e-Belge listesinde süzgeç ve sütunlar, toplu durum güncelleme, XML indirme, entegratör PDF'i (rakip F33). |
| 6.11 | Seferden tek adımda e-İrsaliye; UBL'de sürücü adı ve TCKN, çekici ve dorse plakası, sevk tarihi, teslim adresi (rakip F34). ZTO Fabrika'dan gelen ve fabrika e-İrsaliyesi bağlı seferde TMS ayrıca e-İrsaliye kesmez; fabrikanın ETTN'si sefere bağlanır (karar 11). |
| 6.12 | Gelen e-faturada gönderen VKN ile cari eşleşmesi (yoksa cari açma önerisi), ticari faturaya kabul/ret yanıtı, gelen kutusunun şirkete göre ayrışması; taşeron giderinin gelen faturayla eşleşmesi (rakip F35, F38, F50). |
| 6.13 | e-Belgesi gönderilmiş seferin iptal edilememesi; önce e-belge iptali istenir (rakip F09). |
| 6.14 | Ürün/hizmet kartı (kod, ad, birim, KDV oranı, tevkifat kodu, alış/satış fiyatı) ve seferden bağımsız serbest satış faturası: çok kalem, iskonto, taslak/tamamlandı, yazdırma, e-belgeye gönderim; fatura satırında kart seçilince KDV ve tevkifat kendiliğinden gelir (rakip F30, F70). |
| 6.15 | e-Belge gönderimi işlem dışında: önce PENDING yazılır, sağlayıcı çağrısı sonra, sonuç ayrı işlemde; FAILED yeniden denenir; belirsiz durumu sorgulayan uzlaştırma; durum sorgusu belge başına, parti parti. (kaynak: FAZ_08 Kararlar; FAZ_12 12.10; MX9 B.3 m2, B.7, D.1; 04 §8, Z31) |
| 6.16 | Şirket e-belge ayarı: Bağlantıyı sına ve mükellef sorgusu, gönderici/alıcı etiketi, ayrı e-Arşiv serisi, GİB yıllık numara sıfırlaması, kimlik hatası uyarısı; ayar yalnız süper kullanıcıya görünür. (kaynak: 12.1a §1.2, §9.2; MX9 B.2-B.3, B-S2; FAZ_12 12.10) |
| 6.17 | e-Belge işlem günlüğü (işlem, sonuç, HTTP kodu, yanıt özeti; kimlik bilgisi yazılmaz) ve İşlem Takibi panosu: sayaçlar, hazırlık eksikleri; kayıtlı SOAP yanıtlarıyla sözleşme testi. (kaynak: MX9 B.2 ZT_UyumsoftLog, B.3 m5, B.6, D.2 m4) |
| 6.18 | Alış tarafında tekillik: purchase_invoice.ettn tekil (Z33); elle girilmiş alış faturasının gelen e-faturaya tekli ve toplu eşleşmesi (ETTN, yoksa no + VKN); ZTO listesinde e-belge rozeti ve Aktar modalı. (kaynak: MX9 B.2, B.6 V2xS8; 04 Z33; FAZ_12 12.10 Kabul) |
| 6.19 | Borç/Alacak belgesindeki Satış Faturası, e-Fatura, e-Arşiv türleri şirket serisine ve e-belge gönderimine bağlanır; aynı cari, tür, no ve tarih için mükerrer kayıt uyarısı. (kaynak: 12.1 §0.3.2, R-18, OK-5) |
| 6.20 | Kur farkı faturası: mali müşavir onayıyla Kur Farkı Raporu'ndaki KUR_FARKI belgesinden KDV'li e-Fatura/e-Arşiv üretimi ve gönderimi. (kaynak: FAZ_12 12.8 Açık kalanlar; OK-12.8-16) |
| 6.21 | Gelen e-faturanın türüne göre alış faturası yerine masraf ya da araç giderine (yakıt, servis, bakım) dönüşmesi; araç ve gider kalemi seçimi, tek finans motoru üzerinden. (kaynak: MX9 B.8 B-S4(b)) |
| 6.22 | 6.7 eki: Z40 kapsamında freight_invoice_number_seq ve warehouse_invoice_number_seq de kaldırılır; entegratörü beklemez, 12.1a ve 12.1 üretimde doğrulanınca yapılır. (kaynak: MX5 §3.3 V22f; 04 §4 Z40) |

**Kabul:** test ortamında bir navlun faturası ve bir irsaliye gönderildi, kabul edildi, durumu sisteme döndü; gelen bir fatura alış faturasına dönüştü; mali müşavir örnek belgeleri onayladı.

## DA-7 — Araç ve şoför izlenebilirliği

| # | İş | Kaynak |
|---|---|---|
| ✅ 7.1 | Araç dökümü: sefer, yakıt, bakım/onarım/lastik, genel masraf, geçiş, zimmet tek kronolojik listede; başlıkta özet (sefer, km, litre, L/100 km, TL/L, TL/km, toplam masraf). | 1.2 |
| ✅ 7.2 | Araca göre sefer listesi; araç×sürücü kırılımı ("bu aracı kullanan sürücüler"). | 1.3, 1.11 |
| ✅ 7.3 | Sefer başına yakıt: filo ekranından yakıt girerken sefer seçimi; sürücü uygulamasında litre ve km; kapanmış sefere sonradan gelen yakıtın işlenmesi; sefer L/100 km. | 1.4 |
| ✅ 7.4 | Ortalama yakıt birim fiyatı (TL/L), yalnız yakıt TL/km; sefer üzerinden yazılan giderlerin araç maliyetine girmesi. | 1.7, 1.8 |
| ✅ 7.5 | Araç detayında giderler bölümü; gider ekranında araç süzgeci. | 1.9 |
| ✅ 7.6 | Şoför dökümü: sefer, masraf, avans, harcırah, prim tek listede; sürücü kartından cari ekstresine geçiş. | 2.1, 2.3 |
| ✅ 7.7 | Sürücü başına toplam/ortalama km, atfedilen yakıt tüketimi, sefer başına ortalama masraf. | 2.4, 2.5, 2.6 |
| ✅ 7.8 | Ceza ve hasar/kaza kaydı: araç ve sürücü eşlemesi; sürücüye yansıtma 9.26 "sürücüye yaz" ile (kısmi tutar). | 2.11 |
| ✅ 7.9 | Bakım planı (süre/km), servis geçmişi; lastik envanteri. | Faz 5 |
| 7.10 | Dökümlerin, maliyet ve yakıt raporlarının Excel/PDF çıktısı. | 1.12 |
| 7.11 | Boş km ve bekleme süresi verisi; operasyon göstergelerine eklenmesi. | Faz 9 |
| 7.12 | Belge satırına dosya ekleme ve görüntüleme, "x gün kaldı" gösterimi, eksik zorunlu belge işareti; araç belge takip çizelgesi (araç × belge türü, kalan gün). | Rakip F59, F80 |
| ✅ 7.13 | Araç gider fişinde poliçe no, başlangıç/bitiş, sigorta şirketi; kayıtla ilgili belge bitişinin güncellenmesi; MTV türü ve taksitleri; yıllık giderin aylara dağıtılması (DA-R kararı 5: süreli giderler kendi aracına ve günlere, genel giderler aktif araçlara km oranında). | Rakip F60, F80 |
| ✅ 7.14 | Bakım/onarım kaydında garanti bitişi ve parça satırları; araç bazında gider-sarfiyat listesi. | Rakip F61 |
| ✅ 7.15 | Birleşik araç kârlılık raporu: sefer ve yakıt alım sayısı, km, gelir, gider türü kolonları (bakım, maaş, kasko, sigorta, MTV, HGS, muayene, lastik), L/100 km, net kâr; dönem, şube, araç türü, sahiplik süzgeci. | Rakip F62, F80 |
| 7.16 | Dönüş durumu (boş/yüklü) ve dönüş seferine bağlantı; araç bazında boş dönüş oranı ve atıl km maliyeti (7.11'in ayrıntısı). | Rakip F08 |
| ✅ 7.17 | Sefer raporları: rota-yük listesi, gönderici/alıcı bazlı tonaj ve tonaj × fiyat, sürücü kırılımlı kârlılık; akaryakıt alım raporu (araç, istasyon, dönem); tedarikçi ekstresinde plaka kolonu. | Rakip F77, F79, F80 |
| 7.18 | Ana panoya grafikler: aylık kâr-zarar, 6 aylık ciro, gelir dağılımı, net kâr %, doluluk %. | Rakip F83 |
| 7.19 | Firma stoğu (yedek parça, lastik, yağ, sarf): stok kartı, alış faturası ve araç gideriyle giriş-çıkış, depo bazında kalan, en az stok uyarısı, barkodla arama, dönem giren/çıkan/kalan raporu. Lastik envanteri (7.9) bunun üzerine kurulur. Müşteri malı için olan mevcut depo modülünden ayrıdır. | Rakip F71, F72 |
| ✅ 7.20 | Arıza ve duruş kaydı: arıza zamanı ve türü (elle; Arvento rapor servisinde arıza kodu yok — 5.12), yolda/tesiste, servise giriş-çıkış, duruş süresi, onarım bedeli, etkilenen sefer (iptal/devir). | DA-R R.29 |
| ✅ 7.21 | Yakıt tüketiminde kısmi dolum işareti (her alımda depo dolu varsayımı yerine) ve tüketim anomali eşiğinin (bugün sabit %25) firma ayarı olması. | Kapsam: FAZ_05 Sapmalar |
| ✅ 7.22 | Yakıt ödeme şekli (karar 20, 33): araç yakıt girişi isteğe bağlıdır; ödemeyi kim yaptı seçilir. Sürücü ödedi (nakit) → sürücü personel carisine alacak; şirket doğrudan (kasa/banka) → mevcut `fundAccountId` yolu (FundLedgerService); yakıt kartı → kart sağlayıcı carisine borç; anlaşmalı istasyon → istasyon carisine borç; UTTS → yalnız tüketim kaydı, cari yazımı yok (finans UTTS'yi toplu öder, istasyon/dağıtıcı faturasıyla). **Karşılaştırma uyarısı:** "şirket doğrudan" yakıt girişinin ödemesi yoksa ya da araca bağlı yakıt ödemesinin o tarihte yakıt girişi yoksa "yapılması gereken ödemeler" alanında uyarı. Tek yakıt kaydı tek yazım (`VEHICLE_EXPENSE/id`). **Tek kaynak kuralı:** istasyonun dönem faturası ya da gelen e-fatura yakıt kayıtlarına eşlenir, cariye yeniden yazmaz; aynı fişin sürücü masrafı (10.14) ve ofis kaydı olarak iki kez girişi fiş no + istasyon + tarih ile engellenir. Yakıt listesinde ödeme şekli ve istasyon süzgeci. Pilotta yakıt girilecekse yalnız alanlar (ödeme şekli, istasyon) öne alınabilir; cari yazımı DA-7'de. | 03 S6 |
| ✅ 7.23 | Anlaşmalı istasyon tanımı: ad, marka, il/ilçe, bağlı cari (tedarikçi), anlaşma notu, etkin/pasif; yakıt girişinde aramalı açılır liste; istasyon bazında alım raporu (7.17 ile). | 03 S6 |

**Kabul:** bir aracın bir aylık dökümü tek ekranda ve Excel'de; sefer satırında litre ve tutar var; bir şoförün dökümünde seferleri, masrafları ve avansları birlikte görünüyor; ceza kaydı sürücü dökümüne düştü.

**Karar (2026-11-20):** sefer km'si operasyonun girdiği km'dir (karar 19); yakıt alım ve ödeme şekilleri 7.22–7.23 (karar 20). Bir deponun birden çok sefere paylaştırılması etap km oranındadır (karar 32).

## DA-8 — Zimmet

| # | İş | Kaynak |
|---|---|---|
| ✅ 8.1 | Demirbaş kartı: ad, kategori, seri no ya da adet, değer, sahibi şirket, süreli kalemlerde bitiş tarihi. | 3.1 |
| ✅ 8.2 | Zimmet verme: araca ya da doğrudan sürücüye. Araca verirken sürücü açılır listeden isteğe bağlı seçilir (aracın sabit sürücüsü önerilir), seçilirse kalem sürücüye de yazılır ve sonradan düzenlenebilir; ikinci sürücü açıklamaya elle yazılır; araçta sürücü yoksa yalnız araca yazılır (karar 21). | 3.2, 3.3, 3.7 |
| ✅ 8.3 | İade, kayıp, hurda; kayıt silinmez, kapanır. | 3.4 |
| 8.4 | Devir-teslim: aracın sabit sürücüsü değişince sürücüye de yazılmış açık kalemler için devir önerisi; onaylanınca tek işlemde yeni sürücüye geçer; tutanak. | 3.7 |
| 🟦 8.5 | Zimmet listesi ekranı (araç, sürücü, kategori, durum süzgeci), araç ve sürücü detayında zimmet bölümü; zimmet ve devir tutanağı indirilebilir PDF, liste çıktısı; tutanak PWA'da sürücüye görünür (10.7, karar 22). | 1.10, 3.5 |
| 8.6 | Kayıp/hasar bedelinin zimmet kaydından "sürücüye yaz" (9.26) ile kısmi ya da tam tutar olarak sürücü carisine borç yazılması; elden maaştan mahsup edilir (karar 18). | 3.6 |
| 8.7 | Süreli kalem hatırlatması (yangın tüpü, takograf kartı). | — |
| 8.8 | Mevcut zimmetlerin Excel'den içe aktarımı. | — |

**Kabul:** bir araca sürücü seçilerek verilen kalem hem aracın hem o sürücünün zimmet listesinde, sürücü seçilmeden verilen yalnız aracın listesinde; tutanak PDF indirildi; sürücü değişince kalemler devir tutanağıyla yeni sürücüye geçti; kayıp kalem sürücü carisine borç yazdı.

**Not:** Faz 12.9'daki personel zimmeti (Z28) ile tek model olarak kurulur.

## DA-9 — Sürücü finansı

| # | İş | Kaynak |
|---|---|---|
| 🟦 9.1 | Avans: sefer avansı ve maaş avansı ayrımı (avans hareketine tür etiketi; bugünkü avans türsüz PAYMENT), sefere bağlama, avans listesi, sefer kapanışında masrafla mahsup; onay finans yetkisi + firma tutar eşiğiyle (karar 30). Maaş avansı ve mahsup edilmeyen sefer avansı **elden maaştan** düşülür, resmi maaştan düşülmez (karar 18). | 2.7 |
| ✅ 9.2 | Harcırah tarifesi: gün başı ve sefer başı, yurt içi ve yurt dışı — tümü desteklenir (karar 17); otomatik hesap, elle düzeltme. | 2.7 |
| ✅ 9.3 | Sefer primi isteğe bağlı (karar 17): kural motoru yok; sürücüye yapılan **her ödemede** (maaş, harcırah, avans ekranı) prim satırı tutarla eklenebilir (aynı personel + dönem + sefer için ikinci primde uyarı), isteğe bağlı sefer/dönem açıklaması; sürücü carisine alacak (kaynak prim satırı, idempotent). Kurala dayalı prim (güzergâh, km bandı, koşul) sonraya. | 2.14 |
| ✅ 9.4 | Maaş tanımı (karar 15, 16): ücretin tek kaynağı (9.13 ücret geçmişi bununla birleşir); personel kartında (9.12) geçerlilik tarihli iki tutar — **resmi** ve **elden** aylık net ödenecek tutar (dışarıda hesaplanmış); sürücü kartına yazılmaz, sürücü personel kartına 9.14 ile bağlanır. Elden tutar girilirken açık sürücü borcu bilgisi altta görünür (karar 18). | 2.8 |
| 9.5 | Maaş performansı raporu: sürücü başına sefer, km, ciro, kâr ↔ maaş + prim + harcırah; ücret/sefer, ücret/km, ücret/ciro. | 2.9 |
| 9.6 | Öz filo kârlılığına sürücü ücreti, bakım payı ve amortismanın girmesi. | 7.6 |
| 9.7 | **Sonraya (karar 15).** Yasal bordro (Faz 12.9): SGK, vergi, kesinti, bordro pusulası. | 2.8 |
| ✅ 9.8 | Aylık maaş tahakkuku ve ödemesi (asıl yol, karar 15; ödeme ekranı satırları: resmi, elden, izin kesintisi 9.28, avans ve borç mahsubu, prim 9.3 — her satır değiştirilebilir, alt toplamda bankadan/kasadan ödenecek ve elden kalan ayrı): her ay resmi ve elden tutar tanımdan önerilir, o ay için değiştirilebilir (borç uyarısı bu aylık girişte çıkar); `salary_accrual` satırı (şirket, personel, dönem, parça tekil), personel carisine alacak LedgerService ile kaynak `SALARY_ACCRUAL/satır.id`, değişiklik `reverseSource` + yeni satır; ödemede parça seçilir (resmi/elden), prim satırı eklenebilir (9.3); elden parçaya avans ve sürücü borcu mahsubu önerilir ama zorunlu değildir; kasa/banka ödemesi FundLedgerService ile, seçilenlere toplu. Elden kalan = elden tahakkuk − izin kesintisi − eşleşmeler (avans, borç) + prim. Ayın elden tutarı tanımdan düşük girilmişse izin kesintisi ayrıca önerilmez, uyarı çıkar (çift kesinti). Avans önerisi brüt değil, masraf mahsubundan sonra açık kalan tutardır; avans ile tahakkuk farklı şirketteyse 422. `settlement_allocation` (V36) bugün yalnız fatura/belge hedefli: maaş tahakkuku satırı hedefi eklenir (yeni tenant migration). Ödeme SettlementService üzerinden; durum parça bazında ("resmi ödendi, elden kaldı") saklanmaz, ödeme↔tahakkuk eşleşmesinden hesaplanır. Mahsupta defter/fon hareketi yazılmaz, yalnız eşleşme kaydı; avans ve borç RESMI satıra bağlanamaz. Açık sürücü borcu varsa uyarı, borç kapanana dek her ay. | Rakip F66; 03 S1, S9 |
| 9.9 | **Sonraya (karar 15):** sürekli kesinti hesabı (dışarıda hesaplanan resmi net zaten kesinti sonrasıdır, çift kesinti olur). Şimdilik yalnız bilgi kaydı: tür (icra, nafaka, BES), aylık tutar, toplam borç, dosya no. | Rakip F67 |
| 9.10 | Aylık puantaj: günlük kodlar (çalıştı, hafta tatili, resmi tatil, yıllık izin, rapor, ücretsiz izin, seferde; yarım gün), boş günleri doldurma, Excel dökümü; müşavire çıktı olarak gider, harcıraha (9.2) girdi olur; maaş tahakkukunu hesaplamaz (karar 15). | Rakip F65, F95 |
| 🟦 9.11 | İzin yönetimi: tür, tarih aralığı, gün hesabı (pazar ve resmi tatil düşülür, yarım gün), onay; kıdeme göre yıllık izin hakkı ve bakiye; onaylı izin puantaja işlenir ve sürücüyü atamada engeller. | Rakip F68 |
| ✅ 9.12 | Personel kartı (Z22): ofis personeli dahil, departman; TCKN, IBAN, adres şifreli, hash'li, maskeli; 2.4'teki sürücü kimlik ve ücret alanları bu karta bağlanır. | Kapsam: MX6 §5.1 V2xP1; 04 Z22; FAZ_12 12.9 |
| 9.13 | İstihdam dönemi (Z23): şirket, iş yeri, departman, SGK statüsü, giriş/çıkış ve çıkış kodu, farklı şirkette eşzamanlı istihdam; ücret 9.4'te tek yerde tutulur (burada tekrar edilmez); dövizli ücret dönem kuruyla TL'ye. | Kapsam: MX6 §5.2 V2xP2, §7 S5; 04 Z23 |
| ✅ 9.14 | Sürücü-personel bağı (Z30): driver.personnel_id, şirkete bağlı tek personel carisi, mevcut sürücülerden personel üretimi; sürücü avansı personel avans servisine devredilir. | Kapsam: MX6 §4.1, §7 S4; 04 Z30; 12.1a D15 |
| 9.15 | **Sonraya (karar 15).** Bordro parametreleri (ZA2): GV dilimleri, SGK oran, taban ve tavan, asgari ücret, istisnalar admin şemasında yıllık; SaaS konsolundan yayınlanmadan o yılın bordrosu kesinleşmez. | Kapsam: MX6 §5.3, §7 S6; 04 ZA2 |
| 9.16 | **Sonraya (karar 15).** Bordro akışı: hesaplandı, gönderildi, onaylandı, kesinleşti; hazırlayan onaylayamaz, ödeme yalnız kesinleşmiş bordroda; düzeltme fark bordrosu ya da iptal ve ters kayıtla. | Kapsam: MX6 §5.4, §4 Onay; FAZ_12 Kabul (onaysız bordro ödenemez) |
| 9.17 | **Sonraya (karar 15).** Bordro defter kaydı: net ücret personel carisine, SGK/GV/DV şirketin kamu carilerine, icra ve BES alacaklı carisine LedgerService ile; ödemeleri SettlementService ile. | Kapsam: MX6 §5.6; FAZ_12 tablo 12.9 |
| 9.18 | **Sonraya (karar 15).** Bordro kabulü: resmî örneklerle (kümülatif matrah, asgari ücret istisnası, SGK tavanı, işveren payı) birebir; ilk ay müşavir bordrosuyla paralel; SGK sicili önce iş yerinden, boşsa şirketten. | Kapsam: FAZ_12 Kabul (bordro); 04 §10; MX6 §5.4, §8; MX5 D15 |
| 9.19 | Maaş avansı taksitli olabilir; her ay elden parçadan mahsup önerilir (karar 18), kesinti eşleşmesi tutulur, kalan hesaplanır (Z25); ZTO avans ve zimmet borcu yönü canlı veriyle doğrulanır. | Kapsam: MX6 §5.5 V2xP5; 04 Z25, §10 |
| 9.20 | **Sonraya (karar 15).** Ek ödeme türü tanımı (prim, ikramiye, yemek, yol; SGK/GV/DV tabiliği, istisna limiti); ek ödeme onaylanır, yalnız bordroyla ödenir, girişte kasa çıkışı olmaz (Z26). | Kapsam: MX6 §5.5 V2xP6; 04 Z26 |
| 9.21 | **Sonraya (karar 15).** Eksik günde SGK eksik gün nedeni kodu; rapor/hastalık nedeni yalnız kodla, belgesi hassas izinli; ay sınırını aşan izin günlere bölünür (Z27, 9.10 ve 9.11 eki). | Kapsam: MX6 §5.5 V2xP7, §6.1; 04 Z27 |
| 9.22 | **Sonraya (karar 15).** SGK bildirim takibi (Z29): işe giriş, çıkış ve ücret değişikliğinde otomatik bekleyen kayıt, gönderildi/onaylandı, belge no ve ek; sonra APHB ve e-Bildirge dosya üretimi (web servis yok). | Kapsam: MX6 §3, §5.5 V2xP9, §7 S2; 04 Z29, §6.2 Y9 |
| 🟦 9.23 | İK ve maaş izinleri (HR_VIEW, HR_MANAGE, HR_SENSITIVE_VIEW, PAYROLL_VIEW, ayrıca **elden tutarı görme** izni — finans ve yönetici rollerinde tohumlanır, karar 34) en dar tohumla; PAYROLL_PREPARE/APPROVE sonraya (karar 15); maaş hareketleri izinsiz kullanıcıda ***; Net Maaş hareket türü. Sürücü yalnız kendi tutarlarını görür. | Kapsam: MX6 §6.2; MX2 §2.3; 12.2 §0.4, S-17 |
| 9.24 | Brüt-net hesaplayıcı (bordro motoruyla aynı kurallar, işveren maliyeti) ve personel panosu: aktif, izinde, açık avans, ek ödeme, departman, bekleyen SGK bildirimi, son bordro özeti. **Sonraya (karar 15):** hesaplayıcı ve SGK/bordro kartları; pano şimdilik aktif, izinde, açık avans, açık sürücü borcu ve son ödemeyle yapılır. | Kapsam: MX6 §4, §1.8 PersonnelDashboard |
| ✅ 9.25 | Sürücü cari kartında özet kartlar (karar 16, 17): seçilen tarih aralığında (varsayılan son 3 ay) toplam maaş tahakkuku (resmi/elden), toplam harcırah, toplam prim, kalan maaş ödemesi (resmi/elden ayrı), toplam yapılan ödeme, açık avans, açık sürücü borcu; kartlar ekstreye süzgeç olarak bağlanır. | 03 S2 |
| 🟦 9.26 | "Sürücüye yaz" (karar 23): kaza/hasar, kayıp (zimmet), trafik cezası ve araç masrafı giriş formlarında seçenek; sürücü (o tarihteki sabit sürücü önerilir) ve yansıtılan tutar (≤ masraf tutarı) girilir; ayrı `driver_charge` satırı, personel carisine borç LedgerService ile kaynak `DRIVER_CHARGE/charge.id` (masrafın kendi id'si tedarikçi yazımında kullanılır), Σ yansıtma ≤ masraf, tutar değişimi ters kayıt + yeni satır; masrafın şirketi ile sürücünün şirketi farklıysa 422; yansıtma araç maliyetini düşürmez, masrafın tamamı araçta kalır; sürücüden tahsil edilen kısım araçta ve sürücüde ayrıca "sürücüden tahsil" olarak görünür (karar 35); elden maaştan mahsup edilir. | 03 S9 |
| 🟦 9.27 | Sürücünün kişisel menüsü (karar 34, 38; DA-10'u beklemez): mevcut sürücü alanında (web, PWA ile aynı uygulama) "Hesabım": maaş (resmi/elden, ödenen/kalan), izin kesintisi, harcırah, prim, avans, açık borç ve "sürücüden tahsil" kalemleri, zimmet listesi ve tutanak PDF'i; **geçmiş seferleri (sayfalı) ve kendisine atanmış gelecek seferler** (plan durumu beklemeden; bugünkü `DriverAppService.trips()` yalnız PLANNED/LOADED/IN_TRANSIT ve son 7 günün teslimini sayfasız döndürüyor). Sefer ayrıntısında yükleme ve indirme yerinin adresi ve **koordinatı** (harita uygulamasında açma bağlantısı): koordinat 1.17 durak ve 1.18 nokta kartındaki enlem/boylamdan; yoksa adres metniyle harita bağlantısı (sunucuda geocoding yok, müşteri adresi dış servise gönderilmez). Bugün sefer ve etapta yalnız serbest metin adres var; koordinat için 1.17/1.18 önce gelir. Güvenlik/KVKK: uçlar sürücü kimliği parametresi almaz, oturumdaki sürücüye kilitli; salt okunur; irtibat kişisi/telefonu yalnız aktif ve gelecek seferde; navlun/fiyat alanı yok; finansın serbest açıklaması ve izin/rapor nedeni gösterilmez; maaş verisi PWA çevrimdışı önbelleğine girmez. Puan gösterilmez (karar 28). DA-10.4/10.6/10.7 bu sayfanın mobil düzenidir. | 03 S-2 yanıt 4 |
| ✅ 9.28 | İzin kesintisi (karar 39): 9.11 izin kaydında tür **ücretli / ücretsiz** ve gelmediği gün (devamsızlık) kaydı. Gün sayısı tek kaynaktan, tarih bazında tekil: 9.10 puantajı varsa o, yoksa izin + devamsızlık. Kesinti = gün × (resmi + elden) / 30 (bölen sabit 30). Resmi net dışarıda eksik gün düşülerek girildiyse (o ayın resmi tutarı tanımdan düşük) öneri elden / 30 × gün olur. Kesinti **elden** parçadan düşer (resmi parçaya dokunmaz, karar 18); maaş ödeme ekranında gün ve tutar önerilir, kullanıcı tutarı değiştirebilir. Onaylanınca kendi satırı olarak personel carisine borç, LedgerService ile kaynak `SALARY_DEDUCTION/kesinti.id` (şirket + personel + dönem tekil; tahakkuk ters kaydında birlikte ters); sürücü/personel ekstresinde ve 9.25, 9.27 kartlarında görünür. Kesinti ve mahsuplar eldeni aşarsa elden ödenecek 0 olur, aşan kısım cari borç olarak sonraki aya "açık sürücü borcu" diye geçer (ayrı devir kaydı yok); onayda uyarı ve "elden tutarına indir" seçeneği. Aşan kısım borç olarak devreder (karar 40). | 03 S-2 ek (2026-11-20) |

**Not:** elden parça muhasebe aktarımı (13.1, 13.10) ve cari mutabakat (11.11) dışında tutulur, yine gerçek bir kasa fonundan ödenir; ekranda etiket olarak "ana ödeme / ek ödeme" kullanılabilir (ürün sahibinin sözü). Ürün sahibi müşavir sorusunu gerekli görmedi (karar 37).

**Kabul örneği (ürün sahibi, karar 39):** sürücü Mehmet Ali — resmi 15.000 TL, elden 15.000 TL; 2 gün ücretsiz izin → kesinti 2.000 TL (30.000/30 × 2); bir seferin avansı 5.000 TL; ödenecek 23.000 TL + 3.000 TL prim = 26.000 TL. Banka ödemesi 15.000 TL (resmi, tam), elden ödenecek kalan 11.000 TL (15.000 − 2.000 − 5.000 + 3.000). Cari ekstrede tahakkuk 30.000 alacak, prim 3.000 alacak, kesinti 2.000 borç, ödemeler 15.000 + 11.000 borç; avans verildiği tarihli 5.000 borç satırıyla görünür, mahsup yeni satır yazmaz (yalnız eşleşme); bakiye sıfırlanır.

**Kabul:** bir sürücüye resmi ve elden maaş tanımlandı; ay ödemesinde resmi parça ödendi ve kart "elden kaldı" gösterdi; ödeme sırasında prim satırı eklendi; 1.000.000 TL hasarın 200.000 TL'si sürücüye yazıldı, elden maaş ekranında borç uyarısı çıktı, maaş yine tam ödenebildi ve uyarı sonraki ay tekrarladı; avans resmi parçaya dokunmadan elden parçadan düştü; sürücü cari kartında son 3 ayın özet kartları doğru toplandı; maaş performansı raporu sürücü başına ödenen ücreti ve ürettiği ciroyu yan yana gösterdi.

**Karar (2026-11-20, karar 15–18):** maaş dışarıda hesaplanır, sisteme resmi ve elden iki net tutar girilir; 9.8 asıl yoldur. "Sonraya" işaretli yasal bordro satırları (9.7, 9.15–9.18, 9.20–9.22, 9.24'ün bordro kısmı) yeniden istenene dek yapılmaz; personel veri modeli (9.12–9.14) bordroya ileride genişleyebilecek biçimde kurulur. Eski karar (04 §6.2, 2026-11-13: bordro bu sistemde yasal kurallara göre) bu tarihte ertelendi.

## DA-10 — Sürücü uygulaması (PWA)

**Sıra:** web sürümünün tüm verisi ve arayüzü tamamlandıktan sonra (karar 8). Yalnız PWA; native iOS/Android uygulaması ve mağaza yayını yapılmaz.

| # | İş | Kaynak |
|---|---|---|
| 10.1 | PWA altyapısı: PNG ve maskable ikonlar, iOS ana ekran etiketleri ve güvenli alan, service worker'ın ana paketi önbelleğe alması ve güncelleme akışı, kuyrukta takılan işlemin atlanabilmesi, kalıcı depolama isteği. | 4.1–4.5 |
| 10.2 | Gerçek cihaz denemesi: iOS ve Android'de kurulum, kamera, parmakla imza, çevrimdışı teslim; PWA temel kurulumu (10.1) bittikten sonra (karar 25). | 4.6 |
| 10.3 | Sürücü hesabı: filo yöneticisinin açabilmesi, e-postayla giriş ve yöneticinin şifre tanımlaması (3.14; sürücülerin e-postası var, karar 24), toplu hesap açma, sürücü rolünün yalnız sürücü alanına kilitlenmesi. | 5.1, 5.2, 5.13 |
| 10.4 | Seferlerim: atanmış gelecek seferler (plan durumu beklemeden), geçmiş seferler; adres, irtibat, dorse, sefer notu. | 5.4, 5.5 |
| 🟦 10.5 | Avans: bakiye ve hareketler; avans talebi (tutar, neden), durum ve ret nedeni; ofiste onay ekranı. | 5.6, 5.7 |
| 10.6 | Kazançlarım: 9.27 sayfasının mobil düzeni, 9.25 kartlarının sürücü görünümü — maaş (resmi/elden, ödenen/kalan), harcırah, prim, avans ve açık borç; performans puanı gösterilmez (karar 28). | 5.8, 5.9, 5.10 |
| 10.7 | Zimmetim: adına kayıtlı kalemler (karar 21) ve zimmet tutanağı PDF'i (karar 22); teslim alma onayı. | 5.11 |
| 10.8 | Push bildirimi: yeni sefer, avans yanıtı; iOS için ana ekrana kurulum yönlendirmesi. | 4.7, 5.12 |
| 10.9 | Sefer başı/sonu km ve yakıtta litre girişi; sürücü km'si operasyon km'sini ezmez, karşılaştırma olarak görünür (karar 19). | 1.4, 2.4 |
| 10.10 | Mobil düzen ve büyük dokunma hedefleri; seçilen görsel dilin uygulanması. | 5.15, 6 |
| 10.11 | Çok dil (gerekirse). | 5.14 |
| 10.12 | Seferlerim kartında plaka, ürün, tonaj, il/ilçe; durum süzgeci; alt gezinme çubuğu. | Rakip F39 |
| 10.13 | Sefere ve durum olayına açıklama; tür seçerek çoklu fotoğrafla belge yükleme (kantar fişi, irsaliye, CMR), çevrimdışı kuyruk; ofiste türüyle görünür. | Rakip F40, F41, F47 |
| 10.14 | Yakıt girişinde istasyon, litre, birim fiyat, KDV dahil tutar ve araç; onayda araç yakıt kaydı oluşur. | Rakip F42 |
| 10.15 | PWA için sunucu yapılandırması: `sw.js` önbelleksiz, manifest MIME türü, kamera ve konum izin başlıkları (DA-0 0.13'ten taşındı). | — |
| 10.16 | Diğer fazlarda ofis tarafından girilen sürücü verilerinin (durak durumu, sefer km'si, yakıt litresi, belge, avans talebi, puantaj/izin görüntüleme) sürücünün kendi telefonundan girilmesi. | Karar 8 |
| 10.17 | Push bildirimine sefer güncellemesi eklenir: rota, durak, tarih, araç/dorse değişikliği ve iptal (1.1, 1.2) sürücüye gider. | Kapsam: FAZ_10 sınırlar |
| 10.18 | Çevrimdışı kuyrukta fotoğraf sıkıştırma ve toplam boyut sınırı; kuyruk ve sefer önbelleği cihazda şifrelenir ya da süreli temizlenir. | Kapsam: FAZ_10 sınırlar |
| 10.19 | Sürücü olay zamanı sunucu alış zamanı ve önceki olaylarla karşılaştırılır; makul olmayan geçmiş zaman işaretlenir, ofiste uyarı olarak görünür. | Kapsam: FAZ_10 Kararlar |

**Kabul:** bir sürücü kendi telefonuna (iOS ve Android) uygulamayı kurdu; gelecek seferini, avans bakiyesini, primini ve zimmetini gördü; avans talebi girdi ve ofis onayladı; yeni sefer atanınca bildirim aldı.

**Platform sınırı:** telefon kilitliyken konum gönderilemez; canlı konum DA-5'teki cihazdan gelir.

## DA-11 — Ödeme onayı ve finans tamamlayıcıları

| # | İş | Kaynak |
|---|---|---|
| ✅ 11.1 | Onay kapsamı: firma ayarıyla plan zorunluluğu, tutar eşiği, plandan çek/senetle ödeme, isteğe bağlı ikinci onay düzeyi. | 9.1, 9.2 |
| ✅ 11.2 | ZTO ödeme onay panosu, "Tüm Planlar", banka talimatı (Faz 12.4). | 9.6 |
| ✅ 11.3 | Fazla ödeme uyarısı ve eksik fatura tutarının tüm ödeme ekranlarında aynı davranması. | 9.4, 9.5 |
| 11.4 | Tek birleşik nakit akış öngörüsü: fatura, ödeme planı, çek, senet, maaş (9.8 tahakkukundan), kredi. | 7.18 |
| 🟦 11.5 | MUI tahsilat ekranında otomatik fatura eşleştirme; faturanın "ödendi" durumu. | 8.11 |
| 11.6 | Kredi ve leasing takibi (Faz 12.5). | — |
| 11.7 | Kredi/risk limitinin işlem engeli ya da onay tetikleyicisi olması. | — |
| 11.8 | Ertelenmiş finans kontrolleri: dönem kilidi, büyük liste performansı, çift sayım riski. | Faz 12 |
| 11.9 | Vadeli mevduat (Faz 12.6): açma, faiz, stopaj, vade sonu tahsil ve yenileme, bilanço ve nakit akışında görünme (karar 12). | — |
| 11.10 | ZTO cari kartında evrak sekmesi: belge adı ve türü, açıklama, yükleme, görüntüleme. | Rakip F56 |
| 11.11 | Cari mutabakat formu: şirket bazlı bakiye, PDF ve e-postayla gönderim, yanıtın kaydı. | Rakip F57 |
| ✅ 11.12 | Kasa/banka hareket raporunda kasa bazlı alt toplam ve genel toplam; PDF ve Excel. | Rakip F75 |
| 11.13 | Ödeme planı araçları: 4 eşik ve 5 seviye yoğunluk (ZTO ve MUI ısı haritası), ısı haritasına hafta, cari, para birimi ve açık verilen çekler; plan düzenleme, toplu kaydet, hatırlatmada gün/adet. | Kapsam: FAZ_12 12.4; 04 §6.1 K4; MX1 §2.4 #4-#10, §3 #13; MX3 §2.7 |
| 11.14 | Ödeme planının kaynak belgeye kesin bağı (Z19), cari taşımadaki sezgisel TRIP_COST eşleşmesi yerine; plan tabanlı gecikme performansı; onaylı planın bir kısmı ödenince kalan yeni plan olur. | Kapsam: FAZ_12 12.1 R-20, OK-25; MX3 §3 #14; 04 Z19 |
| 11.15 | Maaş tahakkuku (9.8), şirket ayarı açıksa maaş ödemesi için ödeme planı satırları üretir (source_type SALARY_ACCRUAL); onay ve nakit akış öngörüsü bunları okur. SGK ve muhtasar satırları yasal bordroyla birlikte sonraya (karar 15). | Kapsam: MX6 §4 Ödeme planı |
| 11.16 | 11.6 eki: Z18 sözleşme ve taksitleri; eşit taksit, eşit anapara, balon, rotatif tablo BSMV/KKDF ile örnekle doğrulanır; gecikme faizi ve KKDF/BSMV varsayılanları mali müşavirle. | Kapsam: FAZ_12 12.5, Kabul; 04 Z18, §7 #4; MX3 §2.6, §3 #21 |
| 11.17 | 11.6 eki: kredi ödemesi origin_*, çek/senedin krediye teminat bağı; bilanço ve Hızlı Bakiye'de kredi borcu ve mevduat kartları, nakit akışında taksit, günlük raporda Kredi Ödemeleri; creditDepositPending kalkar. | Kapsam: 12.2a §0.3; 12.3 §0.3; 12.8 §0.3 |
| 11.18 | Mevcut kredi ve leasing sözleşmelerinin aktarımı: kalan anapara banka carisine açılış kaydı (açılış günü kuru), credit_contract.used_amount ve kalan taksitler. | Kapsam: MX7 §5 KrediBankaCari; FAZ_12 12.5 |
| ✅ 11.19 | Taşeron yakıt avansı: Sevk Nakliye Masrafları'nda Avans(Yakıt) ve Avans Öde; kasa/bankadan gerçek ödeme settlement.origin_* ile etaba bağlanır, hakedişten mahsup edilir. | Kapsam: 12.7 §0.3, OK-12.7-7; 04 §6.2 Y9 |
| 11.20 | Döviz Bozum Raporu'nda ZTO SVG ağaç görünümü (yakınlaştırma, ızgara); pasif 'Faz 12.2b' düğmesi açılır; ödeme listesindeki Boz bağlantısı kaynak ödemeyi ön seçili getirir. | Kapsam: 12.2 OK-12.2-20; MX2 §2.4 BS-1; 12.2a OK-12.2a-23 |
| 11.21 | TCMB döviz satış kuru: kur tablosuna satış kolonu; borç değerlemesi, kur farkı, bilanço ve nakit akışında kullanımı mali müşavirin 13.7 kararına göre. | Kapsam: 12.8 §0.3, OK-12.8-4, R-4, R-5 |
| 11.22 | (Sonraya bırakıldı: kredi kartı borç takibi — karar 12; numara korunur.) | — |
| 11.23 | Teminatlı senet cariye normal senet gibi borç/alacak olarak işlenir, iade ya da tahsilde ters kayıt/kapama yapılır; ZTO senet formunda Teminat Durumu alanı açılır (is_collateral); raporlarda teminat ayrı işaretle görünür (karar 10). | Kapsam: 12.3 §0.3, OK-12.3-7 |
| 11.24 | 12.8 rapor düzeltmeleri: konsolide nakit akışı grup çek/senedini dışlar, in30/out30 açılış ve iç transferi saymaz, bilanço çek/senedi asOf durumundan, companyName UUID değil, weeks 1–26. | Kapsam: FAZ_12 Ert. 12.8 B3; 12.8 R-13; 12.8 Rev 4 B3-NUM-03/04, F4 |
| ✅ 11.25 | Finans arka uç düzeltmeleri: Türkçe İ/ı kalem adı karşılaştırması, cari taşıma geri alma tarihi denetimi, çek önizlemesinde araç zorunluluğu kalkar, kur farkı N+1, eşzamanlı Idempotency-Key yanıtı. | Kapsam: FAZ_12 Ert. 12.7, 12.8; 12.1 Rev 2; F-12.2-R4 |
| ✅ 11.26 | Finans veri tutarlılığı: etap başına tek etkin taşeron satırı (temizlik ve kısmi tekil indeks), FX_SETTLEMENT taşıma kaynağı, cari taşıma sonrası eşleşme gösterimi, eşzamanlı onaysız ödemede cari kilidi. | Kapsam: 12.7 R2; 12.2a R-7; 12.2 R-6; SMK-12.8-03 |
| 11.27 | Faz 12 test borcu: düzeltmede kur IT'si, pasif fonda plan ödemesi, taşıma ile çek kilitlenme, candidates null, ExchangeRateServiceTest, kur ve personel dalları, ShipmentDtos null, TCMB'siz kur farkı e2e. | Kapsam: FAZ_12 Açık/Ertelenen 12.1–12.8; 12.1 Rev 2 K-F6, K-F7; 12.2a goc-defter:F1 |
| 11.28 | Finans ön yüz borcu: MUI SettlementsPage çek no 7 hane ve Ters çevir'in reversible bayrağına bağlanması, blob URL bırakma, EXPENSE kaydında masrafa rota, ZtoMenuButton kaydırmada kapanma, ölü kod. | Kapsam: 12.3 Rev 2; 12.2a FE-3; 12.7 §11 Rev 1; 12.7 Ert.; 12.8 Rev 3-4 |
| 🟦 11.29 | ZTO birebirlik kapanışı: sayfa başına Playwright ile ZTO ekran görüntüsü karşılaştırması; Excel/Yazdır/PDF biçimi, sütun genişlikleri, köşe ve dolgu, çek yaprağı eğimi, keyframes, hover ve klavye. | Kapsam: FAZ_12 Kabul #1; Ert. 12.3, 12.7, 12.8; MX4 §B.3 adım 7 |
| ✅ 11.30 | ZTO cari eksikleri: Son 30 Hareket bakiye grafiği, sezon başına devir öncesi bakiye, Detaylı ekstrede İndirim ve Diğer vergiler, taşınan satırda kaynak cari kodu. | Kapsam: 12.1 Rev 2 U-28, U-29; FAZ_12 12.1 Açık kalanlar |
| ✅ 11.31 | ZTO Müşteri Alacakları ekranı (bugün menüde pasif): müşteri bazlı alacak, tahsilat, net, kayıt sayısı, ilk-son tarih, detay ve ters kayıt ile yeni kayıt düzeltmesi. | Kapsam: MX3 §2.5 AccountCredits |
| 🟦 11.32 | ZTO Masraf Türleri ekranı (liste, ekle, düzenle, pasifleştir); ödeme ve tahsilat kaydına dekont/belge eki, ZTO ödeme modallarında ve hareket detayında gösterim. | Kapsam: 12.7 OK-12.7-20; MX2 §2.6 |
| 11.33 | 11.7 eki: risk limiti tüm şirketlerin toplam bakiyesiyle denetlenir; gerekirse şirket bazlı limit (account_company_limit). | Kapsam: MX5 §3.2 D7 |
| ✅ 11.34 | Bildirimler: günlük özete çek/senet vadesi ve kredi taksiti bölümleri; anlık e-postanın avans, zimmet, sefer ataması, e-belge reddi ve belge bitişine yayılması, kullanıcı tercihiyle. | Kapsam: MX9 D.1; 03_BACKLOG X2 |
| ✅ 11.35 | Cari döviz çevirme belgesi: bir carinin dövizli bakiyesini seçilen kurla başka para birimine çeviren belge; iki bacaklı kayıt LedgerService ile, kur farkı raporuna girer (karar 12). | Kapsam: MX7 §7-S2(b) |

**Kabul:** eşiğin üstündeki doğrudan ödeme onaya düştü; onay ZTO finans ekranından verildi; nakit akış ekranı çek ve ödeme planını aynı net tutarda gösterdi.

## DA-12 — ZTO Fabrika – ZTO TMS – ZTO-Hal entegrasyonu (Faz 12.11)

TMS'te tek ortak entegrasyon katmanı; üç uygulama aynı sözleşmeyle konuşur.

| # | İş | Kaynak |
|---|---|---|
| 12.1 | Partner sistem tanımı; kiracı, cari ve şirket eşlemesi; makineler arası kimlik doğrulama. | 11.3 |
| 12.2 | Gelen taşıma talebi ucu; dış referans ve tekrar önleme. | 11.1, 11.4 |
| 12.3 | Gelen talep kutusu ekranı; kabul edilince sefere dönüşme. | 11.2 |
| 12.4 | Talep güncelleme ve iptalinin sefere yansıması. | 11.11 |
| 12.5 | Giden olay kuyruğu, imzalı webhook, yeniden deneme, izleme. | 11.6 |
| 12.6 | Giden olaylar: atama (plaka, dorse, sürücü), yola çıkış, teslim, teslim belgesi. | 11.5, 11.9, 11.10 |
| 12.7 | Konum ve tahmini varışın partnere sunulması. | 11.7, 11.8 |
| 12.8 | Sefer servislerinin kullanıcısız çağrıda doğru kapsam, denetim izi ve plan sınırıyla çalışması. | 11.14 |
| 12.9 | ZTO Fabrika tarafı: bağlantı ayarı, sevk kaydına dış referans ve TMS durum alanları, talep gönderme, olay alma. | 11.13 |
| 12.10 | ZTO-Hal tarafı: teslim bildiriminin alınması; kapsam ayrıca planlanacak. | 11.12 |
| 12.11 | Ortağa tanımlı araç listesi (partner_vehicle: çekici, dorse, sürücü, geçerlilik; Z38); değişince olay; ZTO Fabrika tarafında rozetli araç ve şoför süzgeci. | Kapsam: MX9 A.2 U10, A.11 V2xS4; 04 Z38 |
| 12.12 | Gelen yükleme tamamlandı olayı (brüt/net kg, palet): ortak ayarındaki auto_load ile PLANNED'dan LOADED'a; plaka uyuşmazlığında 409; sözleşmede plaka normalizasyonu. | Kapsam: MX9 A.2 U6, A.9, A.14 risk 2, 5 |
| 12.13 | Navlun faturası olayları (no, tutar, ETTN) ile fabrikada çift borç engeli; fabrikanın e-İrsaliye ETTN'si sefere bağlanır, bağlı seferde TMS e-İrsaliye kesmez (6.11 ile uyumlanır). | Kapsam: MX9 A.2 U11, U13, A.14 risk 1, B.5, B-S1; 04 Z33 |
| 12.14 | Olay kurtarma ucu (GET /events?after=) ve sefer başına artan olay sürümü; outbox satırları SKIP LOCKED ile alınır; eski sürümlü olay uygulanmaz. | Kapsam: MX9 A.4 B14, A.8, D.2 m2 |
| 12.15 | Üç taraflı sözleşme testleri: ortak altın JSON örnekleri, HMAC imza, tekrar ve zaman toleransı, dakikada 120 istekle yük testi. | Kapsam: MX9 A.13 E6, A.12 m12 |
| 12.16 | ZTO Fabrika güvenlik düzeltmesi: UyumsoftController'daki gömülü şifreleme anahtarı kaldırılır, WorkPlace görünümlerindeki Google Maps API anahtarı kısıtlanır ya da sunucuya taşınır. | Kapsam: 04 §7 #12, #13 |

**Kabul:** ZTO Fabrika'da açılan sevk kaydı TMS'te talep olarak düştü; atanan plaka, dorse ve sürücü fabrikadaki kayda yazıldı; fabrika konumu ve tahmini varışı izledi; teslim ve teslim belgesi fabrikada ve ZTO-Hal'de göründü.

**Not:** ZTO Fabrika ve ZTO-Hal depolarındaki işlerin ayrıntılı planı ayrıca yapılacak. Sözleşme (uçlar, olaylar, kimlik doğrulama) üç taraf için tek belgede yazılmalı.

## DA-13 — Muhasebe ve banka aktarımı

| # | İş |
|---|---|
| 13.1 | Mali müşavirin kullandığı muhasebe programına aktarım. |
| 13.2 | Excel/PDF dışa aktarımın tüm rapor ve listelere yayılması. |
| 13.3 | Banka ekstresi: müşterinin bankalarının gerçek dosya biçimleri; eşleşmeyen hareketten kayıt önerisi. |
| 13.4 | Toplu ödeme talimatı dosyası. |
| 13.5 | HGS/OGS ve yakıt kartı içe aktarımının sağlayıcı dosya biçimlerine uyarlanması; kart/etiket no ↔ araç eşlemesi. |
| 13.6 | UETDS bildirimi (yükümlülük netleşirse). |
| 13.7 | Mali müşavir onayı bekleyen varsayımlar: alış kuru kullanımı, açılış faturalarında KDV. |
| 13.8 | Rapor PDF'lerinde şirket logolu başlık; MUI raporlarında ortak süzgeç seti ve alt toplam (rakip F82). |
| 13.9 | 13.7 eki: mali müşavir doğrulaması KDV ve GİB tevkifat oran/kod tablosunu ve taşıma irsaliyesi ile e-İrsaliye belge türü ayrımını da kapsar. (kaynak: FAZ_02 Açık Sorular; FAZ_03 Sapmalar; FAZ_04 Açık Sorular; FAZ_08) |
| 13.10 | Muhasebe aktarımı için hesap planı eşlemesi ve yevmiye fişi üretimi; sistemde defter-i kebir tutulmayacağı kararı yazılır. (kaynak: 03 §5 (FAZ_02:76)) |
| 13.11 | Ekstreyle eşleşmiş fon hareketine bağlı ödeme/tahsilatın iptali ya da düzeltmesi: önce eşleşme çözülür, ekstre satırı yeniden eşleşme bekleyene düşer. (kaynak: FAZ_12 12.2a Açık kalanlar; 12.2a R-14; MX2 mutabakat) |
| 13.12 | Ekstre satırından talimatlı ödeme planını seçip ödeme kaydı oluşturma ve satırı aynı işlemde eşleştirme; talimatlı planlar öneri listesinde önce gelir. (kaynak: MX7 §7-S5(b)) |
| ✅ 13.13 | ZTO finans tablolarında Excel, CSV ve yazdır çıktısı süzgeçli tüm satırları verir (sunucu dışa aktarım ucu), yalnız geçerli sayfayı değil. (kaynak: 12.1 OK-20, S-12; 12.2 §0.4) |

## DA-14 — Ticari SaaS hazırlığı

| # | İş |
|---|---|
| 14.1 | Ücretli plan yapısı (sürücü lisansı ayrı sınır olarak, 3.15 üzerine), gerçek ödeme sağlayıcısı, resmi SaaS faturası. |
| 14.2 | KVKK: saklama süresi, silme/anonimleştirme, ilgili kişi başvurusu, sürücü konumu için aydınlatma ve açık rıza; hukukçu onayı. |
| 14.3 | Sahip davetini konsoldan yeniden gönderme; kiracı bazında hata ve geçmiş. |
| 14.4 | Sızma testi; denetim günlüğünde saklama süresi. |
| 14.5 | Kullanım sözleşmesi ve hizmet düzeyi taahhüdü. |
| 14.6 | Müşteri portalı (girişli) — talep olursa. |
| 14.7 | Çok sunucu hazırlığı: tenant kaydı önbelleği ve çevrimiçi kullanıcı sayacı paylaşılan depoya taşınır; günlük işler DA-0'daki dağıtık kilitle çok örnekte bir kez çalışır. (kaynak: FAZ_00 Uygulama Notu; FAZ_11 Bilinen sınırlar; MX9 D-S1) |
| 14.8 | Spring Boot 4 / Spring 7 yükseltmesi ve .trivyignore'daki iki istisnanın kaldırılması. (kaynak: GUVENLIK Bağımlılık taraması) |
| 14.9 | İkinci dil (EN): dil seçici ve kullanıcı tercihi, hata kodu çevirisi (errors.<KOD>, yoksa sunucu mesajı), eksik anahtar testi CI'da; önce takip sayfası, e-posta, PDF; MUI ve ZTO finans metinleri. (kaynak: 03_BACKLOG X3; 04 §6.2 Y9, §3.3; 12.1 OK-24; MX9 C.2-C.3, C-S1, C-S4) |
| 14.10 | 14.2 eki: KVKK kaydının hukukçuyla tamamlanması; VERBİS, veri işleyen sözleşmesi, yurt dışı aktarım (e-posta sağlayıcısı, yedek) değerlendirmesi. (kaynak: KVKK Durum notu, Açık #6) |
| 14.11 | Her DA fazı sonunda KVKK kaydına yeni veri grupları (takograf, sürücü performansı, zimmet, puantaj, izin, sağlık, bordro, ceza) işlenir; firma dışa aktarımında personel hassas alanları şifreli ya da hariç. (kaynak: KVKK satır 20-27; MX6 §6.1) |
| 14.12 | Kabul edilmiş riskler (fon IBAN düz, IBAN_TAKEN, şirket TCKN düz, LIMITED ikili arama, eşzamanlı onaysız ödeme) sızma testi ve KVKK incelemesinde yeniden onaylanır; gerekirse fon IBAN şifrelenir. (kaynak: KVKK satır 14; OK-12.2-18; SEC-12; R-6; R-13; OK-12.2-31) |
| 14.13 | Erişilebilirlik ve yazdırma denetimi: klavye, odak, ekran okuyucu, yüksek kontrast, takvimde ok tuşu, yazdırma görünümü (MUI ve ZTO); CSS sızma e2e testi yeni MUI sayfalarına genişler. (kaynak: FAZ_12 Ert. 12.3, 12.7, 12.8 (MWG/a11y)) |
| 14.14 | Üçüncü taraf varlık lisans kaydı: ZTO'dan kopyalanan animate.css ve masraf ekranı GIF'leri dahil tüm CSS, font ve görseller. (kaynak: FAZ_12 Açık sorular) |
| 14.15 | ZTO Fabrika finans verisinden göç aracı: cari, banka/kasa, çek/senet durum normalizasyonu, CurrencyID'den ISO koda, hareket yönü türetme, saklı bakiye yok sayılır, kredi taksitleri aynen; prova ve fark raporu. (kaynak: MX3 §2.2, §3 #4, #21; MX1 §3 #6; MX2 §3 C1, C14; 04 §8) |
| 14.16 | Depo hizmeti veren kiracı için (R.69, E6): barkod/el terminali, gözler arası transfer, otomatik aylık 3PL faturası, antrepo kurallarının gümrük müşaviriyle doğrulanması. (kaynak: FAZ_06 Kararlar ve Sapmalar; 03 §5 (FAZ_06:31)) |

## DA-R — Raporlar

**Kaynak:** [ek/12_rapor_arastirmasi.md](ek/12_rapor_arastirmasi.md) — ZTO Fabrika süzgeç yapısı, mevcut rapor envanteri, sektör rapor kataloğu (rakip ve sektör kaynakları), plan ve eleştirel denetim. Aşağıdaki tablo denetimin düzeltmeleri uygulanmış haldir.

### ZTO Fabrika'daki süzgeç yapısı

ZTO Fabrika'da sütun başlığında açılan Excel tarzı süzgeç **yoktur**. Oradaki "süzgeç yapısı" iki parçadır, ikisi de istemci tarafında çalışır:

1. **Kartlı hızlı süzgeç:** her kart bir sütundur; içinde o sütunun değerleri ve her değerin kayıt sayısı görünür (Excel'in değer listesine benzer). Sayılar diğer kartların seçimine göre güncellenir, sayısı 0 olan değer seçilemez, boşlar "Atanmadı" kovasında toplanır. Varsayılan tek seçim, istenirse çoklu seçim. Altta "N / M kayıt" ve "Süzgeçleri temizle".
2. **Rapor süzgeç çubuğu:** dönem çipleri (Bugün, Son 7 gün, Son 30 gün, Tümü), tarih aralığı, rapora özel seçimler, şube/iş yeri onay kutulu menüsü; özet kutuları ve toplam satırı görünen satırlardan yeniden hesaplanır; görünen satırlar Excel'e aktarılır.

Kartlı süzgeç React'e birebir taşınmış durumda, ama yalnız bir finans raporu ekranında kullanılıyor.

### Izgara yaklaşımı (R.1–R.5)

- **Tek ortak ızgara, yalnız MUI:** mevcut mantık dosyaları (tablo kütüphanesi, ZTO'dan taşınmış kart süzgeci, Türkçe arama, sıralama, dışa aktarım) ortak yere taşınır ve AdminLTE/MUI görünümüyle kullanılır. **ZTO finans ekranlarına başlık süzgeci eklenmez** (karar); onlar bugünkü haliyle kalır. Tasarım planındaki ortak tablo bileşeni (DA-T T3) bu ızgaradır; ayrı bir tablo işi açılmaz.
- **Süzgeçler:** ZTO kart şeridi + Excel tarzı sütun başlığı süzgeci (değer listesi ve sayıları, metin, sayı/tutar aralığı, tarih aralığı); ikisi aynı süzgeç durumunu paylaşır. Etkin süzgeçler tablonun üstünde çip olarak görünür.
- **İki kip:** müşterinin hacmi düşük (günde ~10 sefer, ayda ~300, yılda ~3.600). Bu yüzden ekranların çoğu istemci tarafında süzülür. Sunucu tarafı süzgeç ve değer sayısı yalnız yıllar boyunca büyüyen listelerde (cari ve banka hareketleri, fatura, sefer arşivi) gerekir ve E2 sonrasına kalır.

Denetimden gelen ve uygulamada uyulacak kurallar:

- **Güvenlik:** mali sütunlar (fiyat, maliyet, kâr) izni olmayan kullanıcıda yalnız yanıttan boşaltılmakla kalmaz; bu sütunlarda süzgeç, sıralama, değer listesi ve toplam da sunucuda reddedilir. Aksi halde değer aralık süzgeciyle tahmin edilebilir. Bugün böyle bir izin hiç yok (DA-1 1.25).
- **ZTO kart davranışı korunur:** varsayılan tek seçim; çoklu kipte bir seçim diğer kartlardaki geçersiz kalan seçimleri düşürür; kart sırası veri yüklenince sabitlenir; kart sayıları arama kutusundan etkilenmez.
- **Sütun kimliği:** gizle/sırala, kaydedilmiş görünüm ve adres çubuğundaki süzgeç durumu için her sütuna kararlı bir kimlik eklenir. Mevcut 94 tablo kullanımı bu alan olmadan da çalışmaya devam eder.
- **Sunucu kipi:** süzgeç parametresi virgül/iki nokta içeren değerlerde bozulmayacak bir biçimde tanımlanır; kart şeridi için tek istekte birden çok sütunun değer sayıları dönen toplu uç; Türkçe harf ve aksan duyarsız arama sunucuda da aynı sonucu verir.
- **Şirket süzgeci:** sefer tablosunda şirket alanı yok; şirket süzgeci şube üzerinden yazılır.
- **Dışa aktarım:** sunucu tarafı Excel'e sütun seçimi, gerçek tarih hücresi, para birimi başına toplam ve süzgeç özeti satırı eklenir.
- **Mevcut hata:** ZTO tablolarında "Tümü" seçildiğinde 1000 satır isteniyor, sunucunun sayfa sınırı 200; bu ekranlar 200'den fazla kaydı muhtemelen sessizce kesiyor (DA-1 1.30).

### Rapor kataloğu

"İlk sürüm": raporun eldeki veriyle çıkabileceği eşik. "Tam sürüm": veri bağımlılıkları tamamlandığında ulaştığı eşik. Eşikler: E1 pilot, E2 söz verilenler, E3 tam kullanım (web), E4 bağlı sistemler, E5 sürücü uygulaması, E6 ticari SaaS. R.70–R.83 denetimde eksik bulunup eklenen raporlardır.

| No | Grup | Rapor | Durum | Veri bağımlılığı | İlk sürüm | Tam sürüm |
|---|---|---|---|---|---|---|
| R.1 | Altyapı | Ortak ızgara: Excel tarzı başlık süzgeci, fasetli değer listesi, ZTO kart şeridi, sıralama, sütun gizle/sırala, toplam satırı, istemci Excel/yazdır; yalnız MUI lojistik ekranları ve raporlar (ZTO finans ekranlarına uygulanmaz) | KISMİ | DA-T T3 | E1 | E1 |
| R.2 | Altyapı | Rapor süzgeç çubuğu: dönem çipleri, tarih tabanı (belge/yükleme/teslim/vade), şirket/şube/iş yeri kapsamı, rapora özel seçimler, durum URL'de; PeriodFilter'ın yerine | KISMİ | — | E1 | E1 |
| R.3 | Altyapı | Sunucu kipi: ortak süzgeç sözleşmesi, facets ucu, aynı süzgeçle sunucu Excel/PDF ve logolu PDF başlığı; dışa aktarım 4 rapordan tüm rapor ve listelere | KISMİ | DA-13 13.2, 13.8 | E2 | E4 |
| R.4 | Altyapı | Kaydedilmiş kişisel görünüm (tarayıcıda): süzgeç, sıralama ve sütun seti; adlandırılmış ve varsayılan görünüm; paylaşılan görünüm yok (karar) | EKSİK | — | E3 | E3 |
| 🟦 R.5 | Altyapı | Mali veri izni: izinsiz kullanıcıda fiyat, maliyet, kâr sütunları sunucuda boş; ızgara bunları süzgeç, toplam ve dışa aktarımdan çıkarır | EKSİK | DA-1 1.25 | E1 | E1 |
| R.6 | Yönetim | Yönetim KPI panosu: ciro, marj, operating ratio, km başı gelir/maliyet, boş km %, araç başı gelir, kullanım %, zamanında %, DSO, nakit; önceki dönem, 13 dönem trend, grafikler, şirket kolonları | KISMİ | DA-7 7.11, 7.18; DA-2 2.2; DA-11 11.4 | E3 | E3 |
| R.7 | Yönetim | Şirket karşılaştırmalı yönetim gelir tablosu: gelir türü ve gider kalemi satırları, şirket 1..3, şirketler arası eliminasyon, konsolide, önceki dönem farkı | EKSİK | DA-1 1.20; DA-7 7.13; DA-9 9.6; DA-11 11.6 | E3 | E3 |
| R.8 | Yönetim | Km başı maliyet ve başabaş: araç, araç tipi, model yılı kırılımında sabit ve değişken gider / km, filo ortalamasından sapma, başabaş navlun/km, güvenlik marjı | KISMİ | DA-2 2.2, 2.5; DA-7 7.4, 7.13; DA-9 9.6 | E3 | E3 |
| R.9 | Yönetim | İstisna özeti: zararına sefer, faturalanmamış teslim, geciken sefer, dolan belge, 90+ alacak, tüketim sapması, ihlalli geçiş; tür, kayıt, eşik, açık gün, sorumlu | KISMİ | DA-5 5.6; DA-7 7.12; DA-1 1.13 | E2 | E3 |
| R.81 | Yönetim | Şube ve iş yeri kârlılığı: şirket → şube → iş yeri kırılımında sefer, ciro, gider, marj | EKSİK | shipment tablosunda company_id yok, şube üzerinden; DA-1 1.6 | E2 | E2 |
| R.83 | Yönetim | Hedef ve bütçe karşılaştırması: ciro, marj, km, sefer hedefi ile gerçekleşen, sapma %; hedef tanım ekranı | EKSİK | hedef tanım tablosu için plan satırı yok | E3 | E3 |
| R.10 | Sefer ve operasyon | Sefer dökümü: araç, dorse, sürücü, gönderen, alıcı, il/ilçe, durak, ürün, tonaj, km, navlun, fatura/irsaliye no, belge tek ızgarada; rota-yük ve araç/şoför dökümleri bunun görünümü | KISMİ | DA-1 1.14, 1.16, 1.17, 1.18; DA-2 2.2, 2.7 | E1 | E1 |
| R.11 | Sefer ve operasyon | Sefer kârlılık: gelir, gider türü kırılımı, katkı payı, tam maliyetli kâr, marj, km başı kâr; faturasız sefer tahmini işaretli; zararına sefer süzgeci | KISMİ | DA-1 1.6, 1.20; DA-7 7.3; DA-9 9.6 | E2 | E3 |
| R.12 | Sefer ve operasyon | Kırılımlı kârlılık ve tonaj: müşteri, gönderici, alıcı, ürün, güzergâh, yükleme/teslim noktası, öz filo/taşeron; sefer, tonaj, km, navlun, ton ve km başı navlun, gider, marj | KISMİ | DA-1 1.6, 1.15, 1.18, 1.27 | E2 | E2 |
| R.13 | Sefer ve operasyon | Boş km ve dönüş yükü: araç/sürücü başı toplam, yüklü, boş km ve boş km %, boş ve yüklü dönen sefer, boş km maliyeti, en çok boş dönülen il | EKSİK | DA-2 2.2; DA-7 7.11, 7.16; DA-5 5.8 | E3 | E3 |
| R.14 | Sefer ve operasyon | Zamanında yükleme ve teslim (OTIF): durak/sefer plan ve fiili, gecikme dakikası, tolerans, gecikme nedeni ve sorumlu, POD; müşteri ve güzergâh kırılımı | KISMİ | DA-1 1.17; DA-5 5.5, 5.6; eksik/hasarlı teslim işareti için plan satırı yok | E2 | E2 |
| R.15 | Sefer ve operasyon | Bekleme (dwell) ve demuraj: nokta başı varış, giriş, çıkış, bekleme, ücretsiz süre, faturalanabilir süre, bekleme ücreti faturaya eklendi mi | EKSİK | tariff bekleme ücreti, geofence_event, driver_event bugün var; DA-7 7.11; DA-1 1.1, 1.17 | E3 | E3 |
| R.16 | Sefer ve operasyon | Açık ve geciken seferler (anlık): yoldaki sefer, son durum ve konum, kalan km, tahmini varış, sapma, son güncellemeden geçen süre | KISMİ | DA-5 5.4, 5.5, 5.6, 5.11 | E2 | E2 |
| 🟦 R.17 | Sefer ve operasyon | Faturalanmamış ve belgesi eksik seferler: teslim tarihi, müşteri, navlun, geçen gün, fatura, e-irsaliye, POD, kantar fişi, eksik belge listesi; faturalanmamış navlun toplamı | KISMİ | DA-1 1.22, 1.23; DA-6 6.11 (e-irsaliye kolonu) | E1 | E2 |
| R.18 | Sefer ve operasyon | Dorse kullanım ve eşleşme: dorse tipi, dönemdeki çekiciler, sefer, km, yüklü ve boşta gün, son varış yeri, belge bitişleri | EKSİK | — (shipment_leg.trailer_id bugün var); DA-2 2.1, 2.5 | E3 | E3 |
| R.19 | Sefer ve operasyon | Uluslararası sefer ve transit: ülke güzergâhı, sınır kapısı, transit belge, teminat ve süre, CMR/TIR no, dövizli navlun ve kur, yurt dışı harcırah, TL marj | KISMİ | border_crossing, road_permit, permit_usage bugün var; DA-5 5.9; DA-9 9.2 | E1 | E3 |
| R.73 | Sefer ve operasyon | Güzergâh (lane) analizi: hat başına sefer, ortalama transit süre, zamanında %, dönüş yükü bulma oranı, öz filo/taşeron payı, km başı navlun | EKSİK | DA-1 1.18; DA-7 7.16; DA-5 5.5 | E3 | E3 |
| R.76 | Sefer ve operasyon | Geçiş belgesi (izin) kota ve kullanım: belge türü, ülke, kota, kullanılan, kalan, geçerlilik bitişi; kota bitmek üzere uyarısı | KISMİ | — (road_permit ve permit_usage bugün var) | E1 | E1 |
| R.77 | Sefer ve operasyon | Günlük araç durumu (dispeçerin sabah listesi): araç, sürücü, son konum, boş/yüklü/serviste, kaç saattir boşta, sonraki yük | EKSİK | DA-2 2.1; DA-5 5.2, 5.4 | E2 | E2 |
| R.78 | Sefer ve operasyon | Planlanmamış yük ve iptal: araç atanmamış seferler (bekleyen iş), iptal edilen sefer ve talepler, iptal nedeni ve sorumlu | KISMİ | iptal nedeni alanı için plan satırı yok | E1 | E1 |
| R.79 | Sefer ve operasyon | Yükleme ve boşaltma tonaj farkı (fire, kantar farkı): yükleme kantarı, teslim kantarı, fark, tolerans, müşteriye yansıtılan tutar | EKSİK | DA-1 1.16, 1.17; teslim tonajı için plan satırı yok | E3 | E3 |
| R.20 | Müşteri ve satış | Müşteri ciro trendi ve ABC: 12 ay aylık ciro, geçen yıl aynı ay, değişim %, pay ve kümülatif pay, ABC sınıfı, son sefer tarihi, X gündür sefer vermeyen | EKSİK | — | E3 | E3 |
| R.21 | Müşteri ve satış | Teklif dönüşüm: teklif, güzergâh, araç tipi, fiyat, durum, red nedeni, bağlı seferler, gerçekleşen navlun farkı, temsilci; dönüşüm %, yanıt süresi | KISMİ | DA-1 1.4, 1.5 | E3 | E3 |
| R.22 | Müşteri ve satış | Fiyat uyumu ve sapma: faturalanan navlunun tarife ve müşteri çarpanına göre farkı, iskonto, sonradan değişen fiyat ve onaylayan | EKSİK | tarife bugün var; DA-1 1.1, 1.29; DA-6 6.8 | E3 | E3 |
| R.23 | Müşteri ve satış | Müşteri hizmet karnesi (SLA): müşteri başı OTIF %, hasar/eksik adet ve tutar, ortalama bekleme, POD teslim süresi, talep karşılama %; müşteriye PDF | EKSİK | DA-5 5.6; DA-7 7.8, 7.11; DA-12 12.3 (talep karşılama) | E3 | E4 |
| R.70 | Müşteri ve satış | Araç talebi karşılama: talep, istenen araç tipi ve tarih, karşılandı mı (öz filo/taşeron/ret), ret nedeni, atama süresi; karşılama % | EKSİK | DA-12 12.3; DA-14 (müşteri portalı seçilmedi) | E4 | E6 |
| R.75 | Müşteri ve satış | Müşteri kârlılığı ve tahsil davranışı: müşteri başı ciro, marj, ortalama vade, fiili tahsil süresi, açık bakiye, faturalanan bekleme ücreti (R.12 + R.51 birleşik görünüm) | KISMİ | DA-1 1.6; DA-11 11.1 | E3 | E3 |
| R.24 | Araç ve filo | Birleşik araç kârlılık: sefer ve yakıt alım sayısı, km, gelir, gider türü kolonları (yakıt, bakım, lastik, maaş, HGS, ceza, kasko, sigorta, MTV, muayene, finansman), net kâr, L/100 km | KISMİ | DA-7 7.4, 7.13, 7.15; DA-9 9.6; DA-1 1.6 | E3 | E3 |
| R.25 | Araç ve filo | Araç dökümü: sefer, yakıt, bakım, lastik, masraf, geçiş, zimmet tek kronolojik listede; başlıkta sefer, km, litre, L/100 km, TL/L, TL/km, toplam masraf | KISMİ | DA-7 7.1, 7.5; DA-8 8.2 | E3 | E3 |
| R.26 | Araç ve filo | Filo kullanım: takvim günü, seferde, yüklü, boşta, serviste, sürücüsüz gün, km, motor çalışma saati (Arvento); kullanım %, günlük ortalama km | EKSİK | DA-2 2.1, 2.2; DA-7 7.9; DA-5 5.12 (çalışma saati) | E3 | E3 |
| R.27 | Araç ve filo | Araç envanteri ve sahiplik: plaka, ruhsat sahibi şirket, şube, sahiplik, marka-model-yıl, şasi/motor no, tip, kapasite, donanım, dorse, sürücü, takip cihazı, finansman bitişi | KISMİ | DA-2 2.1, 2.3, 2.4, 2.5; DA-11 11.6 (finansman) | E1 | E3 |
| R.28 | Araç ve filo | Araç yaşlandırma ve TCO: yaş, km, alış bedeli, amortisman, finansman faizi, kümülatif bakım ve lastik, son 12 ay bakım/km, arıza ve duruş, km başı TCO | EKSİK | DA-11 11.6; DA-7 7.9, 7.14; DA-9 9.6 (amortisman) | E4 | E4 |
| R.29 | Araç ve filo | Arıza ve duruş: arıza tarihi ve telematik arıza bilgisi, yolda/tesiste, grup, servis giriş-çıkış, duruş süresi, onarım bedeli, iptal/devredilen sefer; duruş %, MTBF, MTTR | EKSİK | DA-7 7.9, 7.14; DA-5 5.12 (Arvento arıza bilgisi); DA-7 7.20 (arıza ve duruş kaydı) | E4 | E4 |
| R.30 | Araç ve filo | Telematik hareket ve arıza dökümü: hareket halinde/duruyor süreleri, mesai dışı hareket, arıza bildirimleri, bölge giriş-çıkış (hız ve ani fren verisi Arvento listesinde yok); araç, sürücü, süre, konum, sefer; 100 km başı ihlal | KISMİ | DA-5 5.2, 5.3, 5.12; DA-2 2.1 (sürücü atfı) | E4 | E4 |
| R.72 | Araç ve filo | Araca göre sefer listesi ve araç × sürücü kırılımı ("bu aracı kullanan sürücüler": sefer, km, ilk/son tarih) — R.10 sefer dökümünün görünümü | KISMİ | DA-7 7.2; DA-2 2.1 | E1 | E3 |
| R.31 | Yakıt | Yakıt alım dökümü: tarih, şirket, araç, sürücü, istasyon/dağıtıcı, il, litre, birim fiyat, tutar, KDV, ödeme şekli, km, dolum L/100 km, bağlı sefer, kaynak, onay | KISMİ | yakıt kartı içe aktarımı bugün var; DA-7 7.3, 7.17; DA-13 13.5 (sağlayıcı biçimleri) | E1 | E4 |
| R.32 | Yakıt | Yakıt tüketim, verim ve fiyat: araç ve sürücü başı km, litre, L/100 km, araç tipi referansından sapma, ton-km başı litre, TL/L, yakıt/km, yakıt/ciro % | KISMİ | DA-7 7.3, 7.4, 7.7; DA-2 2.1, 2.5 | E3 | E3 |
| R.33 | Yakıt | Şüpheli yakıt alımı: depo kapasitesi üstü litre, aynı gün çoklu alım, düşük km aralığı, geri giden km, güzergâh dışı il, mesai dışı alım, yakıt seviyesi sensörü ile fiş litresi farkı | KISMİ | DA-7 7.3; DA-2 2.5 (depo kapasitesi); DA-5 5.12 (yakıt seviyesi) | E3 | E3 |
| R.34 | Yakıt | Akaryakıt cari mutabakatı: dağıtıcı faturası ile sistem fişlerinin litre ve tutar karşılaştırması, eşleşmeyen fişler, plaka bazlı fark | KISMİ | DA-13 13.5; DA-6 6.4, 6.12; DA-7 7.17 | E4 | E4 |
| R.74 | Yakıt | Yakıt anlaşma fiyatı uyumu: anlaşmalı istasyon ve indirim, beklenen birim fiyat, fark tutarı, anlaşma dışı alım % | EKSİK | DA-13 13.5; anlaşma tanımı için plan satırı yok | E4 | E4 |
| R.35 | Bakım, lastik, stok | Periyodik bakım planı ve uyumu: bakım türü, son bakım tarih/km, aralık, sonraki tarih/km, kalan, durum; PM uyumu %, geciken bakım | KISMİ | DA-7 7.9 | E3 | E3 |
| R.36 | Bakım, lastik, stok | Bakım-onarım gider dökümü ve tekrarlayan arıza: iş emri, araç, km, servis, işlem grubu, parça, işçilik, planlı/plansız, garanti bitişi, tekrar aralığı; km başı bakım | KISMİ | DA-7 7.5, 7.14 | E3 | E3 |
| R.37 | Bakım, lastik, stok | Lastik envanteri ve km maliyeti: seri no, marka-ebat, araç ve pozisyon ya da depo, takılma km, diş derinliği, rotasyon; marka-model başı ömür km ve km başı maliyet | EKSİK | DA-7 7.9, 7.19 | E4 | E4 |
| R.38 | Bakım, lastik, stok | Firma stoğu: stok kodu, depo, dönem başı, giren, çıkan, kalan, ortalama maliyet, değer, en az stok ve kritik işareti; çıkışta araç plakası | EKSİK | DA-7 7.19 | E3 | E3 |
| R.39 | Sürücü ve İK | Şoför dökümü: sefer, masraf, avans, harcırah, prim, ceza, zimmet tek listede; km, sefer başı masraf, atfedilen yakıt özeti; cari ekstreye geçiş | KISMİ | DA-7 7.6, 7.7, 7.8; DA-9 9.1, 9.3 | E3 | E3 |
| R.40 | Sürücü ve İK | Sürücü performans karnesi: sefer, km, zamanında %, yakıt sapması, telematik puanı, ceza ve hasar, belge eksiği, ağırlıklı puan, sıra ve bileşenleri | KISMİ | DA-4 4.5, 4.6, 4.7; DA-7 7.7, 7.8; DA-5 5.2 | E2 | E3 |
| R.41 | Sürücü ve İK | Sürücü maliyeti, maaş performansı ve sürücü kârlılığı: maaş, prim, harcırah, SGK ile sefer, km, ciro, marj yan yana; ücret/sefer, ücret/km, ücret/ciro | EKSİK | DA-9 9.2, 9.3, 9.4, 9.5, 9.8; DA-7 7.17 | E3 | E3 |
| R.42 | Sürücü ve İK | Harcırah ve avans mahsup: sürücü, sefer, avans tarihi ve tutarı, harcırah hakkı, belgeli harcama, mahsup, iade, açık bakiye ve açık gün | KISMİ | DA-9 9.1, 9.2 | E3 | E3 |
| R.43 | Sürücü ve İK | Puantaj ve izin özeti: personel başı gün kodu sayıları, hak ediş günü, mesai, izin bakiyesi (hak, devir, kullanılan, kalan) | EKSİK | DA-9 9.10, 9.11 | E3 | E3 |
| R.44 | Sürücü ve İK | Kaza, hasar ve trafik cezası: olay türü, tarih, araç, sürücü, sefer, yer, kusur, hasar, sigortadan alınan, rücu, ceza tutarı, indirimli ödeme son günü, ödendi mi | EKSİK | DA-7 7.8 | E3 | E3 |
| R.45 | Sürücü ve İK | Sürücü çalışma ve dinlenme süreleri: günlük ve haftalık sürüş, kesintisiz sürüş, mola, dinlenme, ihlal türü ve aşım; eşikler ayar tablosundan | EKSİK | DA-5 5.12 (Arvento takograf süreleri) | E4 | E4 |
| R.46 | Sürücü ve İK | Kadro, devir ve bordro icmali: şirket ve SGK iş yeri başı kadro, giren, çıkan, çıkış nedeni; brüt, SGK, vergi, kesinti, net, işveren maliyeti | EKSİK | DA-9 9.7, 9.8; DA-2 2.4; çıkış nedeni için plan satırı yok | E4 | E4 |
| R.71 | Sürücü ve İK | Zimmet listesi ve raporu: araç, sürücü, kategori, durum süzgeci; açık zimmetler, iade ve kayıp; tutanak ve liste çıktısı | EKSİK | DA-8 8.5 | E3 | E3 |
| R.47 | Taşeron | Taşeron marjı ve öz filo karşılaştırması: sefer, müşteri, güzergâh, taşeron, satış navlunu, taşeron bedeli, marj; aynı güzergâhta öz filo km maliyeti ve fark | KISMİ | DA-1 1.6, 1.20; DA-9 9.6 | E2 | E3 |
| R.48 | Taşeron | Taşeron hakediş ve ödeme durumu: dönem sefer sayısı, hakediş, kesintiler, alış faturası geldi mi, KDV, tevkifat, net, ödenen, kalan, vade, onay durumu | KISMİ | DA-6 6.5, 6.12; DA-11 11.1, 11.2 | E3 | E3 |
| R.49 | Taşeron | Taşeron karnesi ve belge uygunluğu: iş kabul %, zamanında %, hasar oranı, POD süresi, fatura doğruluğu, puan; yetki, sigorta, ruhsat, SRC bitişleri, geçersiz belgeyle sefer | EKSİK | DA-2 2.8, 2.9; DA-1 1.7, 1.17; DA-5 5.6; DA-7 7.8 | E3 | E3 |
| R.50 | Finans ve cari | Alacak ve borç yaşlandırma, ödeme takvimi: cari, şirket, temsilci, vade kovaları, portföy çek/senet, risk limiti ve kullanımı, son tahsilat; haftalık borç vadesi ve plan durumu | KISMİ | DA-11 11.1, 11.7 | E1 | E3 |
| R.51 | Finans ve cari | Tahsilat performansı ve DSO: müşteri başı dönem fatura ve tahsilat, sözleşme vadesi, ağırlıklı fiili tahsil günü, gecikme, tahsilat aracı; DSO, vadeye uyum % | KISMİ | — | E3 | E3 |
| R.52 | Finans ve cari | Birleşik nakit akış (13 hafta): açılış nakdi, tahsilat, çek/senet, plan, plansız tedarikçi borcu, maaş, kredi, vergi, kapanış; şirket ve para birimi; iki mevcut öngörünün yerine | KISMİ | DA-11 11.4, 11.6; DA-9 9.8 | E3 | E3 |
| R.53 | Finans ve cari | Cari ekstre, mutabakat ve müşteri sefer icmali: harekette sefer no ve plaka kolonu, şirket bazlı bakiye, logolu mutabakat formu ve dönem sefer icmali PDF'i | KISMİ | DA-1 1.24; DA-11 11.11; DA-7 7.17 | E1 | E3 |
| R.54 | Finans ve cari | Günlük ödeme/tahsilat ve banka/kasa hareket raporu: hesap bazlı alt toplam, TL karşılığı genel toplam, sefer no'lu açıklama; Excel ve PDF | KISMİ | DA-11 11.12 | E1 | E3 |
| R.55 | Finans ve cari | Çek/senet portföy ve vade: alınan/verilen, durum, keşideci, banka, vade, tutar, döviz, son hareket; portföy toplamı, bu ay vadesi gelen | VAR | — | E3 | E3 |
| R.56 | Finans ve cari | Finansal durum raporları: döviz pozisyonu, bilanço, kur farkı, hızlı bakiye özeti; mevcut ZTO ekranları korunur, Excel'i olmayanlara eklenir | KISMİ | — | E3 | E3 |
| R.57 | Finans ve cari | Kredi ve leasing taksit takvimi: sözleşme, şirket, banka, bağlı araçlar, taksit tarihi, anapara, faiz, BSMV/KDV, kalan anapara; aylık taksit yükü | EKSİK | DA-11 11.6 | E3 | E3 |
| R.58 | Finans ve cari | Genel gider ve masraf merkezi: masraf kalemi, şirket, şube, tutar, KDV, önceki dönem farkı, ciroya oranı, araç başı pay | KISMİ | DA-7 7.13 (aylara dağıtım); masraf merkezi alanı için plan satırı yok | E3 | E3 |
| R.59 | Finans ve cari | Şirketler arası mutabakat: şirket çifti başı karşılıklı bakiye, fark, faturalanmamış şirketler arası sefer/hizmet, son mutabakat tarihi | KISMİ | — | E3 | E3 |
| R.82 | Finans ve cari | Banka ekstresi mutabakatı: eşleşmemiş, eşleşmiş ve yok sayılan ekstre satırları, fark tutarı, bekleyen gün | KISMİ | — (bank_statement_line bugün var); DA-13 13.3 | E1 | E4 |
| R.60 | Vergi ve e-belge | Satış ve alış KDV, tevkifat dökümü: belge, cari, VKN, matrah, KDV oranı, hesaplanan/indirilecek KDV, tevkifat kodu ve oranı, sınır altı işareti, istisna; oranlar ayar tablosundan | EKSİK | account_document_tax ve tax_rate bugün var; DA-6 6.5, 6.8 | E3 | E3 |
| R.61 | Vergi ve e-belge | e-Belge izleme: giden e-Fatura/e-Arşiv durum ve hata, gelen e-fatura işleme ve yanıt süresi, e-irsaliye ile sefer ve fatura eşleşmesi | KISMİ | DA-6 6.3, 6.4, 6.10, 6.11, 6.12 | E2 | E2 |
| R.62 | Vergi ve e-belge | BA/BS ön kontrol: şirket, cari, VKN, belge sayısı, KDV hariç toplam, form türü, sınırı aşıyor mu; sınır ayar tablosundan | EKSİK | DA-6 6.4; DA-13 13.1 | E4 | E4 |
| R.63 | Uyumluluk | Araç, sürücü ve firma belge takvimi: araç ve sürücü × belge türü çizelgesi, kalan gün, eksik zorunlu belge, poliçe ve MTV taksitleri, şirket yetki belgeleri | KISMİ | DA-1 1.7; DA-2 2.9; DA-7 7.12, 7.13; DA-11 11.10 | E1 | E3 |
| R.64 | Uyumluluk | U-ETDS bildirim durumu: sefer, plaka, dorse, sürücü, yükleme/boşaltma il-ilçe, yük, tehlikeli madde, zorunlu mu, referans no, durum, hata | EKSİK | DA-13 13.6; DA-1 1.17 | E4 | E4 |
| R.65 | Uyumluluk | HGS/OGS geçiş ve ihlalli geçiş: araç, etiket, tarih, gişe, tutar, bağlı sefer, sürücü, ihlalli mi, cezasız son gün, ödendi mi; seferle eşleşmeyen geçiş | KISMİ | HGS içe aktarımı bugün var; DA-1 1.13; DA-13 13.5 (sağlayıcı biçimleri) | E3 | E4 |
| R.66 | Entegrasyon ve veri kalitesi | Entegrasyon durum ve hata günlüğü: e-belge, U-ETDS, araç takip, HGS ve yakıt kartı, banka ekstresi, ZTO Fabrika/ZTO-Hal; son başarılı çalışma, bekleyen, hatalı, yeniden deneme | KISMİ | DA-12 12.5; DA-6 6.3; DA-5 5.2; DA-13 13.3 | E4 | E4 |
| R.67 | Entegrasyon ve veri kalitesi | Telematik, sefer ve fiş tutarlılığı: sefer km ile GPS km farkı, sayaç sırası bozuk kayıt, yakıt seviyesi sensörü ile fiş litresi farkı, seferde değilken hareket eden araç | EKSİK | DA-5 5.8, 5.12; DA-2 2.2; DA-7 7.3 | E4 | E4 |
| ✅ R.68 | Entegrasyon ve veri kalitesi | Eksik ve hatalı ana veri: VKN yok, araçsız/sürücüsüz sefer, km girilmemiş sefer, şirketsiz araç, KDV/tevkifat kodu yok, zorunlu belge yok; kural başına adet (devreye almada) | EKSİK | — | E1 | E1 |
| R.69 | Entegrasyon ve veri kalitesi | Müşteri malı depo: bakiye, hareket, dönem giren-çıkan-kalan — müşteri depo hizmeti vermiyor; bu müşteri için gerekmez | KISMİ | — | E6 | E6 |
| R.80 | Entegrasyon ve veri kalitesi | Kullanıcı işlem ve denetim günlüğü raporu: fiyat ve tutar değişiklikleri, ters kayıtlar, silmeler; kim, ne zaman, eski ve yeni değer; süzgeçli ve dışa aktarılabilir | KISMİ | DA-1 1.8, 1.9 | E1 | E1 |

**Kapsam denetiminden gelen rapor işleri:**

| No | İş | Kaynak |
|---|---|---|
| R.84 | Rapor performansı: 3 yıllık hacimle yük testi; yaşlandırma SQL'e taşınır; nakit öngörüsü, pozisyon ve sürücü raporunda sayfalama ve süre hedefi (11.8 ile birlikte). | Kapsam: FAZ_02 Sapmalar; FAZ_09 Kabul eksikleri |
| R.85 | Ana pano kişiselleştirmesi: rol bölümleri ve widget'ların kullanıcıca gizlenip sıralanması, R.4 kişisel görünüm altyapısıyla tarayıcıda saklanır. | Kapsam: FAZ_09 Kabul eksikleri; 03_BACKLOG J4 |
| R.86 | Zamanlanmış rapor e-postası: seçili rapor ve süzgeç için günlük, haftalık, aylık gönderim; Excel/PDF eki; alıcının izni denetlenir (R.5 mali sütunlar dahil). | Kapsam: FAZ_09 Kabul eksikleri, Kapsam 5; 03_BACKLOG J4 |
| R.87 | Çok etaplı seferde gelir ve gider etap km oranında (varsayılan; firma ayarıyla eşit), km 2.2'den; doluluk tüm etaplar ve hacim/palet ile hesaplanır. | Kapsam: FAZ_09 Kararlar |
| R.88 | Finans tutarlılık denetimi (yönetici): kaynağı silinmiş ya da ters kaydı eksik cari/fon hareketi, plan-ödeme ve şirket-şube uyuşmazlığı; kural başına adet (R.68 eki). | Kapsam: MX8 §4.2 Not |
| R.89 | R.81 notu: çapraz bölge kırılımı gerekirse iş yeri ile şube grubu arasında N-N bağ (branch_group_member); varsayılan katı ağaç kalır. | Kapsam: MX5 §3.2 D3, §6 S2 |

**Mevcut plan satırlarıyla ilişki:** veri işi kendi fazında kalır (alan, kayıt, hesap); rapor ekranı, sütunlar, süzgeç ve çıktı DA-R'ye geçer. Rapor niteliğindeki satırlar (1.6, 1.24, 1.27, 2.7, 6.10, 7.1, 7.2, 7.6, 7.10, 7.14–7.18, 8.5, 9.5, 11.12, 13.2, 13.8) silinmez; uygulanırken ilgili R satırının ızgara ve süzgeç altyapısıyla yazılır.

**Kararlar (2026-11-19):**

1. Excel tarzı başlık süzgeci yalnız MUI lojistik ekranlarında ve raporlarda; ZTO finans ekranlarına uygulanmaz.
2. Kaydedilmiş görünüm kişisel (tarayıcıda) yeterli.
3. Hacim: günde ~10 araç yola çıkar, ortalama gidiş-dönüş 8 gün, filoda 75–80 araç. Ayda ~300 sefer; herhangi bir anda filonun çoğu yolda. Bu, istemci tarafı süzgeci çoğu ekran için yeterli kılar ve DA-0 0.1 plan sınırını etkiler (ayda en az 300 sefer).
4. Müşteri uluslararası sefer yapıyor: dövizli navlun ve giderler (1.21), çok dilli CMR, sınır geçişi, transit belge ve teminat, geçiş belgesi kotası (R.76), yurt dışı harcırahı (9.2) pilottan itibaren kullanılır.
5. Arvento'dan alınacak veriler: yakıt seviyesi, arıza bilgisi, motor çalışma saati, aracın hareket halinde olup olmadığı, takograf süreleri (DA-5 5.12). Hız aşımı ve ani fren verisi bu listede yok.
6. Sabit giderlerin dağıtımı (karar devredildi, öneri uygulandı): araca ait süreli giderler (sigorta, kasko, MTV, muayene, amortisman, kredi faizi) kendi aracına yazılır ve geçerlilik süresine göre günlere, oradan aylara dağıtılır; araca ait olmayan genel giderler o ay aktif araçlara km oranında dağıtılır (ayardan "eşit" seçilebilir). Ayrı masraf merkezi açılmaz; kırılım şirket → şube → iş yeri ile yapılır.

Açık soru kalmadı. Müşteri yalnız nakliye yapıyor, müşteri malı depolamıyor: R.69 yalnız ticari SaaS (E6) için kalır; mevcut depo modülü bu müşteride menüden kapatılabilir.

## Sonraya bırakılanlar ve yapılmayacaklar

| Konu | Karar | Kaynak |
|---|---|---|
| Sefer, navlun faturası, yakıt ve harcırahı tek formda kaydetme | Sonra yapılacak; not alındı. Mevcut adım adım akışı ve "fatura teslimden sonra" kuralını değiştirir, finans motoruna dokunur. | Rakip F02 |
| Piyasa aracı / komisyon modeli | Seçilmedi | Rakip F49, F51, F78 |
| Entegratör kontör bakiyesi uyarısı | Seçilmedi | Rakip F37 |
| e-SMM ve e-MM | Seçilmedi | Rakip F36 |
| SMS kodlu şifresiz sürücü girişi | Seçilmedi | Rakip F46 |
| Sürücüde "Belgelerim / Aracım" görünümü | Seçilmedi; DA-10 sırasında yeniden değerlendirilebilir | Rakip F43, F44 |
| Müşteri portalı, paket/modül hakları, sefer şablonu ve özel alanlar, rapor tasarlayıcı | Seçilmedi; raporlar DA-R'de ayrıca planlanıyor | Rakip F01, F05, F14, F88, F89, F93, F94 |
| Native iOS/Android uygulaması, Google Play / App Store yayını | **Yapılmayacak** (karar 8) | Rakip F48 |
| SSO, taşeron portalı, teklif e-imzası, rota optimizasyonu, intermodal taşıma, gömülü BI | Önceki fazlarda kapsam dışı bırakıldı; bu planda da yok | 03 §5 (FAZ_01, 03, 04, 05, 09); FAZ_11 Açık Sorular |
| Kullanıcı ekranının canlı izlenmesi | Hukuki görüş alınmadan yapılmaz | 03 §5 (FAZ_01, 03, 04, 05, 09); FAZ_11 Açık Sorular |
| Kredi kartı borç takibi (kart fon türü, hesap kesim, taksitli harcama) | Sonraya bırakıldı (karar 12); satır metni: Kredi kartı takibi: kart fon türü, hesap kesim ve son ödeme günü, kartla ödemenin karta borç yazılması, karta ödeme, taksitli harcamanın nak… | Kapsam: MX7 §7-S4(b) |
| Yatırım portföyü | Sonraya bırakıldı (karar 12) | Kapsam: MX4 §A.6 |
| Yasal bordro motoru (SGK, GV/DV, parametreler, bordro akışı, SGK bildirimi, brüt-net) — 9.7, 9.15–9.18, 9.20–9.22, 9.24'ün bordro kısmı | Sonraya bırakıldı (karar 15); maaş dışarıda hesaplanıp iki net tutar girilir | 03 S1 |
| Kurala dayalı sefer primi (güzergâh, km bandı, koşul) | Sonraya bırakıldı (karar 17); prim ödeme sırasında elle yazılır | 03 S2 |
| Sürücüye performans puanı gösterimi | Şimdilik yok (karar 28) | 03 S14 |
| Self-servis firma kaydı (e-posta doğrulama, bot koruması, deneme planı) | Sonraya bırakıldı (karar 14); ikinci müşteriden önce yeniden değerlendirilir | Kapsam: FAZ_11 |

## DA-T — Tasarım yenileme

Ayrıntı: [04_TASARIM_PLANI.md](04_TASARIM_PLANI.md). Yön: AdminLTE klasik düzeni, ZTO finans paletiyle. Adımlar: T0 hazırlık, T1 tema, T2 kabuk (ikisi E1'den önce), T3 ortak katman ve beş ekranlık pilot onayı, T4 sayfalara yayılım. T2 sonrası yazılan her yeni ekran bu dille yazılır.

> **Uygulama Notu (koşu Paket 1, 2026-11-19):** ✅ T0 taban görüntüleri (`yurutme/gorseller/once` ve `sonra`, 9 ekran × geniş/dar; `e2e/visual-baseline.spec.ts`, yalnız `VISUAL_SNAPSHOT_DIR` ile koşar). ✅ T1 tema (`theme.ts`: ZTO paleti, Open Sans 14 px, köşe 4, gradyan yok, açık zeminde birincil metin `#0062cc`, sürücü uygulamasına yerel tema ile 48 px dokunma hedefi). ✅ T2 kabuk (56 px üst çubuk, logo kutusu, 5 bölümlü koyu yan menü, 56 px ikon rayı, "İçeriğe atla", kullanıcı menüsünde sürüm). T3/T4 sonraki koşu.

> **Uygulama Notu (koşu Paket 5, 2026-11-22):** 🟦 T3: ortak katman (`SectionBox`, `PageHeader` + kırıntı, `TableSurface`, `MissingStatusIcon`) ve beş ekran (ana sayfa, sefer listesi, sefer detayı sekmeli, yeni sefer formu, kârlılık) yeni katmanda; önce/sonra görüntüleri ve onayınız Paket 13'te. 4.3-T: MUI ekranlarında iş yeri kaydının adı "İş yeri" (yalnız i18n değeri; ZTO metinleri değişmedi, tarama testi).

## Faz 0–12'den kalan işlerin yeri

| Kalan iş | Yeni yeri |
|---|---|
| Faz 4: sefer düzenleme, dönemsel fatura, faturasız kapanış | DA-1 |
| Faz 5: kalıcı eşleme, ceza, takograf/ruhsat, bakım planı, lastik | DA-1, DA-2, DA-7 |
| Faz 8: araç takip, harita, banka, muhasebe | DA-5, DA-6, DA-13 |
| Faz 9: dışa aktarım, boş km, bekleme süresi | DA-7, DA-13 |
| Faz 10: gerçek cihaz, push | DA-10 |
| Faz 11: plan, ödeme sağlayıcısı, KVKK | DA-0, DA-14 |
| Faz 12.4 plan/onay | DA-11 |
| Faz 12.5 kredi | DA-11 |
| Faz 12.6 mevduat | DA-11 (talep olursa) |
| Faz 12.9 personel/bordro | DA-9 (yasal bordro sonraya, karar 15) |
| Faz 12.10 Uyumsoft | DA-6 |
| Faz 12.11 ZTO Fabrika entegrasyonu | DA-12 |
