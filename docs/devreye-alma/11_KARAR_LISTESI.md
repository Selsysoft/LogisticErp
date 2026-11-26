# 11 — Faz 12.1–12.8 karar listesi (kullanıcıya sorulmadan alınanlar)

Kaynak: `docs/fazlar/FAZ_12_ZTO_Finans_Eklemeleri.md` içindeki "Uygulama Notu" bölümleri (12.0, 12.1a, 12.1, 12.2, 12.2a, 12.3, 12.7, 12.8). Taranan tek faz dosyası budur; Faz 12.4 (plan/onay), 12.5 (kredi), 12.6 (mevduat) kullanıcı kararıyla atlandığı için kararı yoktur. Ayrıntılı tablolar: `docs/zto-finans/uygulama/<faz>_TASARIM.md` (§9).

Bu liste yalnız "OTONOM KARARLAR" ve uygulamada kendiliğinden alınan seçimleri içerir. Kullanıcının açıkça verdiği kararlar (12.1a K-1…K-5, 12.2 K-12.2-1…6, OK-12.2-5, OK-12.2-18, OK-36, OK-7 onayları) listede yer almaz.

Son sütun boştur: karar sahibi "evet" (olduğu gibi kalsın), "hayır" (geri alınsın) ya da "değişsin" (not yazılır) diye doldurur. "Muhasebe" sütunundaki ✓ cari/kasa/banka defterini, bakiyeyi, vergiyi, kuru ya da kapanışı etkileyen kararı gösterir.

| No | Faz | Karar | Etkisi | Muhasebe | evet / hayır / değişsin |
|---|---|---|---|---|---|
| 1 | 12.0 | Excel dışa aktarımı için SheetJS yerine exceljs | SheetJS npm sürümünde bilinen güvenlik açıkları var; dışa aktarım exceljs ile | | |
| 2 | 12.0 | 04 §2'deki `@layer zto` emniyet katmanı uygulanmadı; sızmayı `.zto-finans` öneki önler | ZTO CSS'i MUI'yi ezmez; sızma e2e testiyle denetlenir | | |
| 3 | 12.0 | `@keyframes` adlarına önek verilmedi; çakışma `check:zto-css` ile yakalanır | CI adımı çakışmayı engeller | | |
| 4 | 12.0 | Bootstrap'ın global `@page { size: a3 }` kuralı paketten çıkarıldı | Yazdırma kağıdı boyutu MUI ekranlarını etkilemez | | |
| 5 | 12.0 | react-bootstrap 1.6 (Bootstrap 4 hattı) kullanıldı; React 19'da yeniden değerlendirilecek | Gelecekte yükseltme işi | | |
| 6 | 12.1a | Kapsam değişince `token_version` artırılmaz (izinler her istekte DB'den) | Yetki değişikliği anında geçerli, oturum düşmez | | |
| 7 | 12.1a | Logo yalnız PNG/JPEG, en çok 1 MB | Belge başlığında logo kısıtı | | |
| 8 | 12.1a | `branch_group_id` API'de isteğe bağlı (boşsa "Diğer"), yalnız ZTO formunda zorunlu | İş yeri grubu zorunluluğu ekrana göre değişir | | |
| 9 | 12.1a | Belge seri tohumu `year = NULL` (yıllık sıfırlama yok) | Fatura/belge numarası yıl başında sıfırlanmaz | ✓ | |
| 10 | 12.1a | Intercompany carisi yalnız ≥ 2 aktif şirkette oluşur; kendi grup carisine hareket 422 | Tek şirketli kiracıda grup carisi görünmez | ✓ | |
| 11 | 12.1a | Bilinmeyen `companyId` ALL kullanıcıda da 400 `COMPANY_NOT_FOUND`; kapsam dışı kayıt taşınamaz | Sınır denetimi sıkı | | |
| 12 | 12.1a | Varsayılan şirket göçle oluşur (ad kiracı adından, VKN/vergi dairesi eski e-belge ayarından) | Mevcut kiracıların verisi varsayılan şirkete bağlanır | ✓ | |
| 13 | 12.1a | Eski `/integration/e-document-settings` ucu korunur, varsayılan şirketi okur/yazar | Geriye uyumluluk | | |
| 14 | 12.1 | OK-14: Bireysel carinin TCKN'si şifreli + hash + maskeli; açık değer yalnız FINANCE_MANAGE detayında ve e-belgede (alternatif: düz bırakmak) | KVKK; mevcut veri geri doldurmayla şifrelenir | | |
| 15 | 12.1 | OK-28: Kart-şirket kimlik kuralı yalnız kullanıcı girişli yollarda; `LedgerService` türetilmiş akışları kesmez | Otomatik akışlar şirket kilidine takılmaz | ✓ | |
| 16 | 12.1 | OK-36: Açık ödeme planlı hareket taşınamaz (409 `TRANSACTION_HAS_OPEN_PLAN`) — sonradan kullanıcı onayladı | Hareket taşıma kısıtı | ✓ | |
| 17 | 12.1 | OK-37: Çeke bağlı tüm satırlar birlikte taşınır; taşımadan sonra işlem gören çekte geri alma yok | Taşıma/geri alma kuralı | ✓ | |
| 18 | 12.1 | OK-2/OK-3: Taşımada bağlı tüm çekler taşınır; orijinal satır değişmez, taşıma tarihli virman çifti yazılır | Şirketler arası taşıma izi ters/yeni çiftle | ✓ | |
| 19 | 12.1 | OK-29/OK-39: 366 gün sınırı yalnız çapraz listede; `accountId` ile sınırsız; Günlük Tüm Cari İşlemleri istemci modu ≤ 10.000 satır | Büyük listelerde kesme uyarısı | | |
| 20 | 12.1 | OK-35: Para belgesi denetim hedefi `ACCOUNT_DOCUMENT:<id>` / `ACCOUNT_TRANSFER:<id>`; kart geçmişi yalnız kart olayları | Denetim günlüğü kapsamı | | |
| 21 | 12.1 | OK-38: Açık adres yalnız FINANCE_MANAGE detayında (sonradan 12.2 K-12.2-4'te herkese açıldı) | Adres görünürlüğü | | |
| 22 | 12.1 | OK-40: Tek aktif sezon; aynı işlemde iki ifade ile güncelleme | Sezon geçişi | | |
| 23 | 12.1 | OK-41: `IBAN_TAKEN` genel ileti; "kayıtlı mı" riski KVKK kaydında kabul edildi | IBAN tekrarında bilgi sızdırmaz | | |
| 24 | 12.1 | OK-7: `FINANCE_EMPLOYEE_VIEW` finans cari + CRM müşteri uçlarında ve ACCOUNT dosyalarında süzülür; MUI seçicileri de etkilenir (sonradan onaylandı) | Personel carileri izinsiz görünmez | | |
| 25 | 12.1 | OK-21: `edocument_settings` + iki sequence silinmesi (Z40) ertelendi | Ölü tablolar bir süre kalır | | |
| 26 | 12.1 | OK-1: 14 hesap grubu, lojistik adlarıyla | Cari hesap grubu listesi | | |
| 27 | 12.1 | OK-8: Hareketli carinin türü değişmez | Tür kilidi | ✓ | |
| 28 | 12.1 | OK-15: Cari "Sil" = pasifleştir | Silme yerine pasif | ✓ | |
| 29 | 12.1 | OK-26: Cari kodu otomatik üretilir | Kod serisi | | |
| 30 | 12.1 | OK-30: Silme onayı metni "ters kayıt oluşturulur" | Silme = ters kayıt ilkesi görünür | ✓ | |
| 31 | 12.1 | OK-4, 5, 6, 10, 11, 13, 18, 19, 27 (ayrıntı 12.1 tasarım §9) | Cari ekran ve kural ayrıntıları | | |
| 32 | 12.1 | OK-42…OK-52: limit `PUT /limits` ile ve profilden önce; ekstre sınır tarihleri; geçmiş tarihli yaşlandırma; kapsam dışı şirket bağı çözülemez; personel adı e-postalarda gizli; `FOR SHARE` kart kilidi; eski reverse ucu personel hareketinde 404 | İnceleme düzeltmeleri | ✓ | |
| 33 | 12.1 | S-24: ZTO snackbar'ı (3 sn, kuyruk yok) + klavye odağında kapatma + canlı bölge | Bildirim davranışı | | |
| 34 | 12.1 | Taşıma kart kilidi `FOR NO KEY UPDATE` | Kilitlenme (deadlock) önlenir | ✓ | |
| 35 | 12.1 | CRM açık TCKN `CRM_EDIT` ile; `promoteLead` tür kilidini uygulamaz | CRM yetki ayrıntısı | | |
| 36 | 12.1 | ZTO "Son 30 Hareket" grafiği yapılmadı; ekstre başlangıç tarihi istemcide | ZTO'dan bilinçli sapma | | |
| 37 | 12.2 | OK-12.2-1: "Carinin A'ya borcu" = şirketin cariye borcu, şirket başına `max(0, alacak − borç)` | Şirket dağılımı uyarısının ölçütü | ✓ | |
| 38 | 12.2 | OK-12.2-3: Uyarı sunucu kuralı: 409 `CONFIRMATION_REQUIRED` + `confirmWarnings=true` + `/settlements/check` | Aşan ödemede onay penceresi sunucuda zorlanır | ✓ | |
| 39 | 12.2 | OK-12.2-4: Diğer şirkette borç yokken aşan ödeme de onay ister | Uyarı koşulu geniş | ✓ | |
| 40 | 12.2 | OK-12.2-2: Eksik fatura iki tarafta (PAYABLE + RECEIVABLE) bildirilir | Fatura kapsama kontrolü | ✓ | |
| 41 | 12.2 | OK-12.2-14: Açılış faturası fatura sayılır; OPENING bakiyesi eksik fatura hesabına girmez | Eksik fatura hesabı | ✓ | |
| 42 | 12.2 | OK-12.2-32: Eksik fatura tabanı carinin defter satırı (`t.amount`); yansıtılmayan belgede `net_payable` | Eksik fatura tutarı | ✓ | |
| 43 | 12.2 | OK-12.2-31: LIMITED kullanıcıda karar tam veriyle, tutarlar kapsamlı; ikili aramayla dolaylı çıkarım riski kabul | Artık risk (§8 R-13) | ✓ | |
| 44 | 12.2 | OK-12.2-6/7: Şirket başına tek `FUND_TRANSFER` serisi (VRM / `{KOD4}-VRM`), şirketler arası SVR; düzenlenen transfer yeni kod alır | Transfer belge numaraları | ✓ | |
| 45 | 12.2 | OK-12.2-8: Eski başlıksız `TRANSFER` çiftleri geri doldurulmaz, "Virman (eski)" | Eski veri başlıksız kalır | ✓ | |
| 46 | 12.2 | OK-12.2-10/17: Pasif fon türetilmiş akışlarda engellenmez; kullanıcı yolunda yalnız Vadesiz hesap | Pasif fona otomatik kayıt düşebilir | ✓ | |
| 47 | 12.2 | OK-12.2-11: LIMITED'de transfer/virman için iki fon da kapsamda olmalı | Kapsam denetimi | ✓ | |
| 48 | 12.2 | OK-12.2-12/13: Şirketler arası virmanda döviz yok, Virman türü yasak | Şirketler arası işlem kısıtı | ✓ | |
| 49 | 12.2 | OK-12.2-16: Döviz bozumu kur farkı otomatik `fin_income_expense` FX_DIFF bilgi kaydı | Kur farkı gelir/gider kaydı | ✓ | |
| 50 | 12.2 | OK-12.2-29/37: TCMB kuru yoksa TRY'li bozumda işlem kuru; iki taraf dövizse 422 `RATE_MISSING`; döviz fon açılışında istemci kuru (`openingRate`) | Kur yokluğunda davranış | ✓ | |
| 51 | 12.2 | OK-12.2-18: Fon hesap no şifreli + maskeli; mevcut fon IBAN'ı düz kalır (kullanıcı onaylı, KVKK kaydında) | Veri koruma | | |
| 52 | 12.2 | OK-12.2-19/20/22/24/35: contract null'lanabilirliği ertelendi; ağaç görünümü 12.2b'ye; "Yeni Ödeme/Tahsilat" yeni sekmede; ekstre 100 satır sayfa; `ZtoSearchableSelect` | Ekran ayrıntıları | | |
| 53 | 12.2 | OK-12.2-26/27/28: Transfer düzenlemesinde ters kayıt eski tarihle; ileri tarihli transfer izinli; açılış düzeltmede önce yeni açılış sonra eskisi ters | Defter tarih kuralı | ✓ | |
| 54 | 12.2 | OK-12.2-30/33/34/36: Döviz bozumunda iş yeri kısıtı yok; şirketler arası virman tahsilatı bozum kaynağı olabilir; `/funds/transactions` ≤ 500; şirketler arası settlement anahtarları sunucuda | Transfer kuralları | ✓ | |
| 55 | 12.2 | OK-12.2-9/15/21/23/25: pasifler gri listede; V34 tür listesi; "Yatırımlar" 0 veriyle; fon kodu kiracı geneli tekil; onay rozetleri plan sayımlarından | Ekran ayrıntıları | | |
| 56 | 12.2a | OK-12.2a-1/2/3: Eşleştirme şeması tür başına hedef kolonu + bileşik FK; iki yönlü; eşleşme satırları değişmez, geçerlilik sorguda | Tahsilat/ödeme eşleştirme modeli | ✓ | |
| 57 | 12.2a | OK-12.2a-4/5/16: Düzeltme yalnız POSTED CASH/BANK, carili, bağsız, aynı şirkette; eski kayıt kendi tarihiyle ters; salt metin düzenlemesi de düzeltme; isteğe bağlı gerekçe | Düzeltme = ters + yeni | ✓ | |
| 58 | 12.2a | OK-12.2a-6/18: Kullanıcı iptal tarihi `settlement_date ≤ tarih ≤ max(bugün, settlement_date)`; silme modalında iptal tarihi + gerekçe | Geriye dönük iptal sınırı | ✓ | |
| 59 | 12.2a | OK-12.2a-7/22/34: Araç giderine bağlı ödemenin iptali 409; kart satırında Düzenle gizli; taşınmış kayıt `TRANSFERRED` kilidi | Kaynağı başka modül yöneten kayıt kilitli | ✓ | |
| 60 | 12.2a | OK-12.2a-8: Personel carisi satırı görünür ama alanlar maskeli, detay/iptal/düzeltme 404 | Maaş/personel gizliliği | | |
| 61 | 12.2a | OK-12.2a-9: Kredi kartı = BANK + `CREDIT_CARD` kanalı, ayrı fon türü yok | Kart ödemesi banka hareketi | ✓ | |
| 62 | 12.2a | OK-12.2a-10/21: Çek/senet alanları çizilir, 12.3'e kalanlar devre dışı; çekli tahsilatta Düzenle/Sil 12.3'e kadar gizli | Geçici kısıt | | |
| 63 | 12.2a | OK-12.2a-11: Plan sonrası modal DRAFT plan açar (ödeyen şirkette kalan borç > 0, tür ≠ müşteri) | Ödeme planı tetiği | ✓ | |
| 64 | 12.2a | OK-12.2a-12: Liste varsayılanı bugün−7…bugün + POSTED + carili; ZTO tablosu 25 satır; "Tümü" yok | Liste kapsamı | | |
| 65 | 12.2a | OK-12.2a-13: Fon seçimi modalda iş yeri + tür + aktif; sunucuda şirket düzeyinde | Fon kapsamı | ✓ | |
| 66 | 12.2a | OK-12.2a-14: Cari banka hesabı yalnız FK, maskeli IBAN; personel carisinde cümle yok | IBAN gizliliği | | |
| 67 | 12.2a | OK-12.2a-15/32: Null'lanabilirlik OAS 3.1 biçiminde; para alanları ondalık metin (TS `string`) | API sözleşmesi, yuvarlama hatası önlenir | ✓ | |
| 68 | 12.2a | OK-12.2a-17/19/20/23/24/25: ÇAPRAZ KUR sütunu çizilmez; rapor içi S. No; Banka Hesabı İşlemleri paneli; "Boz" döviz sekmesine; "+" yeni cari yeni sekmede; günlük rapor kabuk içinde | Ekran ayrıntıları | | |
| 69 | 12.2a | OK-12.2a-26/28/30/31/33: İptaller listede yok; günlük rapor İş Yeri çoklu seçim; rapor o tarihteki durumu + "Sonradan iptal" rozeti; kapsam dışı fon sessizce atlanır; kapsam dışı eşleşme hedefi `outOfScope` | Günlük rapor ve kapsam | ✓ | |
| 70 | 12.2a | OK-12.2a-27/29/35: `InvoiceCoverageService.gaps()` silindi; plan ödemeleriyle kapanan faturanın eşleşen tutarı sorguda türetilir; `createByUser` fonu hedef kilidinden önce kilitler | Fatura kapsama ve kilit sırası | ✓ | |
| 71 | 12.3 | OK-12.3-1: Çekli kaydın iptali köken çeki CANCELLED (yaprak VOID) yapar; ciroda çek PORTFOLIO'ya döner; ilerlemişse 409 | Çek iptal kuralı | ✓ | |
| 72 | 12.3 | OK-12.3-2: Alınan çekte "İptal Et" = RETURNED (keşideciye iade, köken kayıt kalır) | İade semantiği | ✓ | |
| 73 | 12.3 | OK-12.3-3/7/22: Senette COLLATERAL ve PROTESTED açık; teminat senedi UI devre dışı; senette AT_BANK/COLLECTED_TO_CASH menüde | Senet durumları | ✓ | |
| 74 | 12.3 | OK-12.3-4: Tahsil edilmiş çek geri alınmaz (fon hareketi iptali + yeni işlem) | Tahsil sonrası düzeltme yolu | ✓ | |
| 75 | 12.3 | OK-12.3-5/6/8: CANCELLED/RETURNED numara tekilliği dışında; yaprak düz iptalde VOID, düzeltmede UNUSED; çekli her düzeltmede önce eski ters, sonra yeni | Numara ve yaprak yaşam döngüsü | ✓ | |
| 76 | 12.3 | OK-12.3-9/10/11: Keşideci düz metin, ayrı cari yok; Belge No = `settlement.document_no`; 7 hane yalnız yeni çekte ve PATCH'te, eski veri göç edilmez | Çek veri kuralları | | |
| 77 | 12.3 | OK-12.3-12/13/14/15: Yeni Ödeme Çeki/Senedi = 12.2a PaymentModal; Detaylı Çek Raporu liste ucu + istemci gruplama; vade açık durumlarda düzenlenebilir; listeler istemci kipi ≤ 5.000 | Çek ekranı davranışı | | |
| 78 | 12.3 | OK-12.3-16/17/18/20/21/25: PATCH/custody/belge `FINANCE_PAYMENT_CREATE`, koçan `FINANCE_MANAGE`; koçanda IBAN düz; personel carisi satırı maskeli; Çek Belgeleri düz liste; Bills "Portföydeki" kartı; düzenleme modalında beş yöntem | Yetki ve ekran ayrıntıları | | |
| 79 | 12.3 | OK-12.3-19/23/24: AT_BANK→PORTFOLIO kasası sunucuda isteğe bağlı, ZTO ekranında zorunlu; çekli düzeltme ön doğrulaması; iptal/düzeltmede cari hareketi çekten önce kilitlenir | Kilit sırası ve kasa kuralı | ✓ | |
| 80 | 12.3 | Sapma: `endorse` yalnız alınan çekte; Detaylı Çek Raporu yalnız kendi çeklerimiz; Düzenle'de tutar/taraf salt okunur | Çek kuralı ayrıntıları | ✓ | |
| 81 | 12.7 | OK-12.7-1: Taşeron gideri ZTO ekranından kaydedilince hemen cariye yazılır; MUI/dispatch satırı OPEN kalır, kapanışta yazılır | Taşeron borcu ne zaman doğar | ✓ | |
| 82 | 12.7 | OK-12.7-2: Hemen yazılan gider/masraf için ödeme planı açılmaz | Plan yok | ✓ | |
| 83 | 12.7 | OK-12.7-3: Cariye yazılan tutar = net + KDV − tevkifat − kesinti; `amount`/`tl_amount` net kalır | Cari borç tutarı | ✓ | |
| 84 | 12.7 | OK-12.7-4/17/25: Ters çevrilen satır REVERSED + deleted; düzeltme = tek işlemde ters + yeni; revise'da ters kayıt tarihi max(bugün, eski fatura tarihi) | Düzeltme zinciri | ✓ | |
| 85 | 12.7 | OK-12.7-6/23: Yazılmış gider varken etap yeniden atanamaz; POSTED taşeron gideri olan sefer iptal edilemez | Defter kaydı varken kısıt | ✓ | |
| 86 | 12.7 | OK-12.7-7: Avans(Yakıt) salt okunur 0, "Avans Öde" pasif (12.5'e) | Avans özelliği ertelendi | ✓ | |
| 87 | 12.7 | OK-12.7-8/12: Masraf ayna kaydı yok; okunarak sefer/araç maliyetine yansır (12.8'de karar) | Çift kayıt yok | ✓ | |
| 88 | 12.7 | OK-12.7-9/21/22: Masrafta zorunlu ödeme şekli Cari/Nakit/Banka; TRY dışında isteğe bağlı kur (boşsa sunucu kuru); Nakit/Banka settlement'ı Ödemeler'den iptal edilemez | Masraf ödeme/kur kuralı | ✓ | |
| 89 | 12.7 | OK-12.7-10/11/13/18/19/20: Kalem aktif/pasif, sistem kalemi korunur; belge türleri PAYABLE + selectable; belge no serbest metin; boş kod `MK-00001`; 10 lojistik departman; V40 GENERAL/OPERATION türleri | Masraf tanımları | | |
| 90 | 12.7 | OK-12.7-14: Diğer Vergiler toplama eklenir (ZTO hatası düzeltildi) | ZTO'dan bilinçli sapma | ✓ | |
| 91 | 12.7 | OK-12.7-15/16/24: Masraf okuma FINANCE_VIEW, yazma FINANCE_MANAGE (+ Nakit/Banka'da FINANCE_PAYMENT_CREATE); taşeron SHIPMENT_VIEW/SHIPMENT_INVOICE; OPEN taşeron gideri silinebilir | Yetki | | |
| 92 | 12.7 | OK-12.7-5/26: Modalda Nakliye Firması salt okunur; yeni yanıt adları | Ekran/şema | | |
| 93 | 12.7 | R-12.7-1/2: Tutarlar ondalık metin; pasif kalemli masraf aynı kalemle düzeltilebilir | Kapanış düzeltmeleri | ✓ | |
| 94 | 12.8 | OK-12.8-1/16: "Kur Farkı" belge türü seçilemez; yalnız rapordaki "Kes" ile yazılır, revize edilemez; iç cari belge (KDV/e-belge yok) | Kur farkı belgesi (elle onaylı) | ✓ | |
| 95 | 12.8 | OK-12.8-2/3: Aday = dövizli borç/alacak kaynakları; fark = tüm tutar × değerleme kuru − işlem günü TL; kapanmış kaynakta tarih en çok `closedOn`; kısmi kapanışta tam tutar + onay | Kur farkı hesabı | ✓ | |
| 96 | 12.8 | OK-12.8-4: Yalnız TCMB döviz alış kuru (satış kuru ayrı iş) | Kur kaynağı | ✓ | |
| 97 | 12.8 | OK-12.8-5/7: Kur ve tarih sunucuda; istemci yalnız `expectedDifference` (farkta 409); pasif cari / kart–şirket uyuşmazlığı 422 | Kesim güvenliği | ✓ | |
| 98 | 12.8 | OK-12.8-6/8/29: FX_DIFF aynı işlemde `fin_income_expense`'e, iptalde ters; açık kur farkı varken kaynak iptal/taşınamaz; KUR_FARKI belgesi taşınamaz | Kur farkı gelir/gider kaydı | ✓ | |
| 99 | 12.8 | OK-12.8-9/30: Nakit akışı ZTO 7 sütunu; alacak vadesi FIFO açık kalandan; senet bilgi; hazinede alınan + verilen bekleyen çek/senet | Nakit akışı kuralı | ✓ | |
| 100 | 12.8 | OK-12.8-10/24/25: Bilanço brüt (pozitif banka/kasa + portföy çek/senet + brüt cari alacak ↔ verilen çek/senet + brüt cari borç + `bankOverdraft`); toplam şirket düzeyi brütten; döviz bakiyeleri asOf kuruyla tek değerleme | Bilanço yöntemi | ✓ | |
| 101 | 12.8 | OK-12.8-11/36: "İş Yerleri Arası Bakiye" = grup şirketi carileri; kartın şirketiyle süzülür | Şirketler arası bakiye görünümü | ✓ | |
| 102 | 12.8 | OK-12.8-13: Para Birimleri salt okunur + "Kurları Yenile" (MANAGE) | Kur ekranı | ✓ | |
| 103 | 12.8 | OK-12.8-17/18: `/finance/reports/*` FINANCE_VIEW + kapsam; personel carisi satırları izinsiz gizli/maskeli, toplamlarda var | Rapor yetkisi | | |
| 104 | 12.8 | OK-12.8-19/20/28: Yaşlandırmada ikinci süzgeç satırı; ödeme performansı eşleşme başına gecikme; liste satırı cari × şirket × PB | Rapor yapısı | ✓ | |
| 105 | 12.8 | OK-12.8-26/31/38: FIFO kapanışı şirket geneli; TL çevirisi para birimi × kalem toplamında bir kez yuvarlanır; Hızlı Bakiye Özeti kart formülleri (Bekleyen = alınan − verilen vb.) | Toplam/yuvarlama kuralları | ✓ | |
| 106 | 12.8 | OK-12.8-27: Ekstre başlığında TCKN her kullanıcıda maskeli (ekran/yazdırma/Excel) | Veri koruma | | |
| 107 | 12.8 | OK-12.8-14/15/21/22/23/32/33/34/35/37/39/40: Finans Raporları kabuk içi; kırılım; iki seçici; sunucu `size ≤ 2000`; V41; `companyId=all`; sıralama; `useDeferredValue`; kart sayacı arama dahil; e2e kendi kiracısı; şube listesi; tarih iletileri | Rapor ekranı ayrıntıları | | |
| 108 | 12.8 | Sapma: Yaşlandırma v2 `FinanceReportService`'te; ön yüzde ZTO kazanır (kesim onayı `ZtoConfirmModal`, iletiler snackbar, Excel'e "Para Birimi" sütunu) | Yapısal ve ekran sapması | | |
| 109 | 12.4 / 12.5 / 12.6 | Plan/onay, kredi ve mevduat fazları kullanıcı kararıyla atlandı; raporlarda bu kalemler 0 + `creditDepositPending` notu | Bilanço/hazine bu verilerden yoksun | ✓ | |
