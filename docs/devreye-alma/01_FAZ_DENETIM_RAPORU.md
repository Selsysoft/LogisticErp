# 01 — Faz Denetim Raporu (Faz 0–12)

**Tarih:** 2026-11-19 · **Dal:** `zto-finans-eklemeleri` · **Son commit:** `ef9041b`
**Amaç:** 75 araçlı bir nakliye firması ZTO TMS'yi canlıda kullanmaya başlamadan önce, belgelerde "tamamlandı" denen işlerin kodda gerçekten var olup olmadığını ve neyin eksik kaldığını saptamak.

> Bu rapor fazların genel denetimidir. Müşteri görüşmesindeki 11 maddenin daha derin, iki geçişli doğrulaması [03_MUSTERI_TALEPLERI.md](03_MUSTERI_TALEPLERI.md) ve [ek/](ek/) içindedir; ikisi çelişirse o belgeler geçerlidir (örnek: sefer bazında tahmini kâr faturadan önce de görünür; yalnız müşteri, araç ve güzergâh kırılımları faturayı bekler).

## Yöntem ve sınırlar

- Her faz için faz dosyası (`docs/fazlar/`) ve backlog (`docs/03_YAPILACAKLAR_BACKLOG.md`) okundu; iddialar kodla karşılaştırıldı: migration, servis/controller, React sayfası, test dosyası.
- Durum işaretleri: **VAR** (kodda karşılığı var), **KISMİ** (çekirdek var, kapsamın bir bölümü yok), **EKSİK** (kodda karşılığı yok).
- Ekranlar tarayıcıda denenmedi; "VAR" ekranın çalıştığını değil, kodunun bulunduğunu gösterir.
- Üretim sunucusundaki gerçek yapılandırma (profil, e-posta, atanmış plan) bu denetimde görülmedi.
- Test sonuçları için bkz. [Doğrulama sonuçları](#doğrulama-sonuçları).

## Genel tablo

| Faz | Konu | Durum | Canlı kullanım için özet |
|---|---|---|---|
| 0 | Altyapı, çok kiracılık | VAR | Kiracı yalıtımı, göç, hata gövdesi, sağlık ucu yerinde. |
| 1 | Kimlik, rol, yetki | VAR | Giriş, 2FA, rol/izin, denetim günlüğü var. Kilitlenmelerde arayüzden çıkış yok. |
| 2 | Finans çekirdek | VAR | Cari, banka/kasa, çek, ödeme/tahsilat, plan, raporlar var. Alış faturasında tevkifat yok. |
| 3 | CRM, fiyat, teklif | VAR | Teklif "gönder" e-posta atmıyor; yalnız durumu işaretliyor. |
| 4 | Sevkiyat, CMR, irsaliye, POD | KISMİ | Akış çalışıyor. Sefer oluşturulduktan sonra düzenlenemiyor; bir sefere bir fatura. |
| 5 | Filo ve sürücü | KISMİ | Araç/sürücü kartı, belgeler, yakıt, avans var. Ceza, takograf, lastik envanteri, kalıcı eşleme yok. |
| 6 | Depo / 3PL | VAR | Kendi içinde tam. Barkod/el terminali yok. |
| 7 | Gümrük, ADR | VAR | Belge kaydı düzeyinde tam. Transit süresi için uyarı yok; BİLGE/NCTS yok. |
| 8 | Entegrasyonlar | KISMİ | Gerçek bağlantı yalnız TCMB kuru ve e-posta. Diğerleri elle CSV ya da sahte sağlayıcı. |
| 9 | Raporlama | VAR | Raporlar var; Excel/PDF yalnız 4 raporda. Boş km ve bekleme süresi tutulmuyor. |
| 10 | Mobil sürücü | KISMİ | PWA (native değil). Gerçek telefonda denenmemiş; push yok. |
| 11 | SaaS operasyon | KISMİ | Kiracı açma, plan, sınır, askı var. Gerçek ödeme sağlayıcısı ve resmi fatura yok. |
| 12 | ZTO finans eklemeleri | KISMİ | 12.0, 12.1a, 12.1, 12.2, 12.2a, 12.3, 12.7, 12.8 yazılmış. 12.4, 12.5, 12.6, 12.9, 12.10, 12.11 yazılmamış. |

## Faz 12 alt faz durumu

| Alt faz | Konu | Durum | Not |
|---|---|---|---|
| 12.0 | Ön yüz altyapısı | VAR | `frontend/src/zto/` |
| 12.1a | Şirket / şube / iş yeri | VAR | Tenant V22–V26, admin V8 |
| 12.1 | Cari | VAR | V27–V30. Kredi/risk limiti yalnız gösterim, işlemi engellemez. |
| 12.2 | Banka / kasa / transfer | VAR | V31–V34 |
| 12.2a | Ödeme / tahsilat | VAR | V35–V36 |
| 12.3 | Çek / senet / koçan | VAR | V37–V38 |
| 12.4 | ZTO plan / onay panosu, banka talimatı | EKSİK | Faz 2'nin MUI plan/onay akışı çalışıyor; ZTO menüsünde iki öğe pasif. |
| 12.5 | Kredi | EKSİK | Araç kredisi/leasing izlenemez; yakıt avansı ödemesi de buna bağlı. |
| 12.6 | Vadeli mevduat | EKSİK | Düşük öncelik. |
| 12.7 | Masraf + taşeron | VAR | V39–V40 |
| 12.8 | Raporlar + kur farkı | VAR | V41. Kur farkı rapor + elle onaylı belge. |
| 12.9 | Personel / bordro | EKSİK | Yalnız "personel" cari türü var. |
| 12.10 | Uyumsoft e-belge | EKSİK | Şirket başına ayar saklanıyor ama gönderimde kullanılmıyor. |
| 12.11 | ZTO Fabrika entegrasyonu | EKSİK | Yalnız ZTO ile bağlantılı çalışılacaksa gerekir. |

Yazılmamış Z-kimlikleri: Z17, Z18, Z19, Z22–Z30, Z31–Z34, Z35–Z39, Z40, ZA2, ZA3. Son tenant sürümü V41, son admin sürümü V8.

## Entegrasyonların gerçek durumu

| Entegrasyon | Durum | Tür |
|---|---|---|
| Döviz kuru (TCMB) | VAR | Gerçek bağlantı; yalnız döviz alış kuru. |
| E-posta | VAR | SMTP veya BulkMail. Sunucuda giden posta engeli çözülmeden çalışmaz. |
| e-Fatura / e-Arşiv / e-İrsaliye | KISMİ | UBL üretimi ve akış var; tek sağlayıcı sahte ve üretimde kapalı. Üretimde gönderim `EDOCUMENT_NOT_CONFIGURED` ile reddedilir. |
| Gelen e-fatura kutusu | EKSİK | — |
| Banka | KISMİ | Projenin kendi CSV biçimiyle elle ekstre yükleme ve karşılaştırma. API, MT940, toplu ödeme dosyası yok. |
| HGS / OGS, yakıt kartı | KISMİ | Projenin kendi CSV biçimi; yakıt satırında km zorunlu. Sağlayıcı dosyalarıyla denenmemiş. |
| GPS / araç takip | KISMİ | Konum alan uç ve geofence olayı var. Sağlayıcı bağlantısı, cihaz kimliği ve harita yok; ekran koordinat tablosu. |
| Harita / rota / ETA | EKSİK | Mesafe elle doldurulan güzergâh tablosundan gelir. |
| SMS | EKSİK | — |
| UETDS bildirimi | EKSİK | Firmanın yükümlülük kapsamı ayrıca netleştirilmeli. |
| Muhasebe programı aktarımı (Logo, Mikro, Luca, e-Defter) | EKSİK | — |
| BİLGE / NCTS | EKSİK | Faz 7 "Faz 8'de" diyor; Faz 8 kapsamında da yok. |

## Canlı kullanımı engelleyen eksikler

Önem sırasıyla. İlk altı madde çözülmeden firma sistemi günlük işinde kullanamaz.

1. **Plan sınırı.** Tek hazır plan `DENEME`: 10 kullanıcı, 25 araç, ayda 200 sefer, 14 gün deneme (`admin/V4__create_saas_billing.sql`). 26. araç reddedilir; deneme bitince firma askıya alınır.
2. **Yasal e-belge gönderilemiyor.** Navlun faturası ve irsaliye yasal olarak bu sistemden kesilemez. Fatura PDF'inde "yasal e-Fatura yerine geçmez" yazar.
3. **Sefer oluşturulduktan sonra düzenlenemiyor.** `ShipmentController` içinde tarih, adres, yük ve fiyat için güncelleme ucu yok; yalnız durum ve uluslararası alanlar değişir. Yola çıkmış sefer iptal edilemez; yüklendikten sonra araç ya da sürücü değiştirilemez.
4. **Faturalama modeli.** Bir sefere bir fatura; aynı müşteriye çok seferli dönemsel fatura kesilemez. Giderler, sefer faturalanıp kapanmadan cariye düşmez.
5. **Yedekleme ve geri yükleme yok.** Depoda yedek betiği, zamanlama ya da geri yükleme prosedürü yok. Yüklenen dosyalar ve `TOTP_ENCRYPTION_KEY` ayrıca yedeklenmeli; anahtar kaybı TCKN, IBAN ve 2FA verisini geri dönüşsüz kapatır.
6. **E-posta.** Kullanıcı daveti ve şifre sıfırlama yalnız e-postayla çalışır. Gönderim hatası kullanıcıya dönmez, yalnız loga yazılır.
7. **Sürücü hakediş, prim, bordro yok** (12.9). Harcırah elle girilir, otomatik hesap yok.
8. **Ceza takibi yok.**
9. **Takograf ve ruhsat belge türü yok.** Atamada araç için yalnız muayene ve trafik sigortası, sürücü için ehliyet, SRC ve psikoteknik engeller; kasko, K belgesi, U-ETT ve egzoz denetlenmez. Zorunlu belge listesi kodda sabit.
10. **Kalıcı araç–sürücü ve çekici–dorse eşlemesi yok.** Her seferde üç kaynak elle seçilir.
11. **Araç takip sağlayıcısı ve harita yok.**
12. **HGS, yakıt kartı ve banka içe aktarımı gerçek dosya biçimleriyle denenmemiş.**
13. **Muhasebe programına aktarım yok;** dışa aktarım 4 raporla sınırlı.
14. **Araç kredisi / leasing takibi yok** (12.5).
15. **Bakım ve lastik yalnız gider kaydı.** Bakım planı, iş emri, lastik envanteri yok.
16. **Mobil uygulama sahada denenmemiş;** push bildirimi yok, konum yalnız uygulama açıkken yazılır.
17. **Kilitlenmelerde arayüzden çıkış yok.** Kullanıcının 2FA sıfırlaması, SaaS yöneticisinin şifre/2FA sıfırlaması, ikinci SaaS yöneticisi ekleme ve kurulumda takılan kiracı elle SQL ister.
18. **İzleme ve alarm kurulu değil.** Sağlık konsolu geçmiş tutmaz, sunucu düşünce haber vermez.
19. **Sürüm güncellemesinde göç hatası firmayı kapatır.** Kurtarma yedekten yapılır.
20. **KVKK.** Silme/anonimleştirme, saklama süresi, ilgili kişi başvurusu yok; sürücü konumu için aydınlatma/açık rıza açık; kayıt belgesi taslak.
21. **SaaS faturalaması.** Gerçek ödeme sağlayıcısı ve resmi SaaS faturası yok; dış müşteride ödeme elle işlenir.
22. **Ertelenmiş finans kontrolleri.** 5.000 satır üstü liste performansı, geçmiş tarihli ters kayıt için dönem kilidi, aynı faturanın araç gideri ve masraf olarak çift sayılması riski.

## Belge ile kod arasındaki çelişkiler

Kod belgeden ileride (belge güncellenmeli):

- Faz 0, 1 ve 11 notları "SaaS yöneticisinde 2FA yok", "IP sınırı yok", "refresh token localStorage'da" diyor; kodda üçü de çözülmüş.
- Faz 4 notu "müşteri bilgilendirme yok" ve "CMR yalnız temel alanlar" diyor; teslim e-postası, takip bağlantısı ve üç dilli CMR yazılmış.
- Faz 9 notu "zamanlı e-posta özeti yok" ve "önbellek yok" diyor; günlük özet ve ana sayfa önbelleği var.
- Faz 2 notu kur farkı, dövizli transfer ve çek koçanı için "yok" diyor; 12.2, 12.3 ve 12.8 bunları ekledi.
- Faz 12 notları "commit yok" diyor; 12.1–12.8 commit edilmiş.
- Backlog X3 (i18n) ve X4 (audit standardı) açık görünüyor; ikisi de kısmen yapılmış.

Belge koddan ileride (iddia karşılanmıyor):

- Backlog F2 "bakım/onarım + lastik" ve F5 "atama + harcırah" tamamlandı işaretli; bakım planı, lastik takibi, kalıcı atama ve harcırah hesabı yok.
- Backlog D3 "teklif gönderimi" tamamlandı işaretli; e-posta gönderimi yok.
- Backlog E5 "e-İrsaliye" tamamlandı işaretli; belge uygulama içi taslaktır, yasal gönderim yok.
- `docs/SUNUM_OZELLIKLER.md` e-belgeyi ve banka mutabakatını "son aşamada", kredi/risk limitini var gibi gösteriyor; e-belge için gerçek entegratör kodu yok, limit işlemi engellemiyor.
- Faz 9, 10 ve 12 dosyalarındaki kabul kriteri kutuları işaretsiz; faz bütün olarak kabul edilmemiş.

Depoda temizlenecekler:

- `docs/URETIM_KURULUM.md` satır 184'ten sonrası yapıştırılmış bir sohbet yanıtıdır; yerel geliştirme şifreleri ve bir e-posta adresi içerir ve `origin/zto-finans-eklemeleri` dalındadır. Bölüm ayrıca Plesk ve PostgreSQL 16 anlatır; gerçek üretim ortamıyla (kendi VDS, IIS, PostgreSQL 15) uyuşmaz.
- Depo kökünde iki başıboş test dosyası commit edilmiş: `FundTransactionQueryIT.java`, `IntercompanyTransferIT.java`.
- Testler PostgreSQL 16 ile koşuyor, üretim 15. `V25__document_series.sql` içindeki `UNIQUE NULLS NOT DISTINCT` en az 15 ister; 15 üzerinde hiç test koşulmamış.

## Doğrulama sonuçları

2026-11-19 tarihinde bu makinede (Windows, JDK 21, Node 24, Docker Desktop) çalıştırıldı.

| Denetim | Sonuç | Not |
|---|---|---|
| Backend `mvn -B -f backend/pom.xml verify` | Geçti | 340 birim testi ve 462 entegrasyon testi; hata ve atlanan yok. |
| Backend kapsam eşikleri (satır %93, dal %76) | Ölçülmedi | Eşikler CI'da `-Pcoverage` profiliyle denetlenir; bu koşuda profil açık değildi. |
| Frontend `npm run lint` | Geçti | |
| Frontend `npm test` | 1908 testin 1907'si geçti | `SubcontractCostsPage.test.tsx` içindeki bir test, backend derlemesiyle aynı anda koşarken düştü; tek başına çalıştırıldığında geçti. Yük altında kırılgan test. |
| Frontend `npm run build` | Geçti | |
| Frontend `npm run format:check` | 193 dosyada hata | Tek neden satır sonları: bu makinede `core.autocrlf=true` dosyaları CRLF çıkarıyor, Prettier LF bekliyor. `--end-of-line auto` ile tüm dosyalar temiz. Linux'ta koşan CI etkilenmez; kalıcı çözüm depoya `.gitattributes` eklemek. |
| Playwright uçtan uca testleri | Çalıştırılmadı | |

Testler PostgreSQL 16 kapsayıcısında koştu; üretimdeki PostgreSQL 15 üzerinde koşu yapılmadı.
