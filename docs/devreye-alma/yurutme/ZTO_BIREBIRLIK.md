# ZTO birebirlik denetimi (P8-Q2, 11.29) — statik karşılaştırma

Kapsam: `FE/zto/finans/navItems.ts` içinde `implemented: true` olan her ZTO sayfası. Kullanıcı yerel ZTO Fabrika adresi vermedi (08 karar 7), bu yüzden karşılaştırma kaynak dosyalar üzerinden yapıldı. Hiçbir kod değiştirilmedi. Hangi farkların düzeltileceğini kullanıcı seçer (Paket 13).

`ZF` = `ZtoFabrika2026\ZtoFabrika\Views\…`, `FE` = `frontend/src/…`.

## Yöntem ve sınır

1. ZF `.cshtml` dosyalarından (satır içi JS dahil) görünür Türkçe metinler çıkarıldı: `<th>`/etiket/düğme/başlık metinleri, `placeholder`/`title`, `Localizer["…"]`/`L("…")`, `Swal`/`toastr`/`alert` iletileri.
2. Her metin, `FE/zto/**` (bileşen + mantık) ve `FE/locales/tr/**` içinde aksan ve büyük/küçük harf farkı yok sayılarak aranmıştır. Bulunamayanlar aşağıda "fark" olarak listelenir.
3. Kasıtlı çıkarmalar `docs/zto-finans/analiz/04_UYARLAMA_KARAR_MATRISI.md` ile eşlendi. Bunlar "kasıtlı" etiketiyle yazıldı ve düzeltme listesine girmez.
4. Sınır: bu denetim METİN ve YAPI eşlemesidir. Düzen/CSS, JS davranış sırası (odak, tuş, otomatik doldurma) ve veri değerleri koşturulmadı; bunlar tarayıcıda görsel karşılaştırma ister (`docs/zto-finans/TARAYICI_TEST_REHBERI.md`). Dinamik JS birleştirmeleriyle (`'…' + x + '…'`) üretilen metinler elendi. Bir metnin FE'de başka sözcüklerle verilmiş olması "fark" olarak görünebilir; bu durumda ciddiyet yanında "doğrula" yazıldı.
5. ZF dosya:satır numaraları aşağıdadır. FE tarafında eksik olan şey için FE dosyası sayfa düzeyinde verilir (eksik olduğu için satırı yoktur).

Ciddiyet: **işlev** = ZF'de olan bir yetenek/adım/alan FE'de yok. **görünüm** = bölüm başlığı, sütun, sekme, bilgi kutusu, etiket yok. **metin** = ileti, ipucu, yer tutucu farkı.

## Özet

| Sayfa | İşlev | Görünüm | Metin | Not |
|---|---|---|---|---|
| Tüm Hareketler | 1 | 0 | 1 | Devir İşlemi |
| Hızlı Cari İşlemi | 4 | 6 | 3 | İlaç/malzeme detay, kesinti türleri |
| Cari Kartlar | 9 | 6 | 10 | Haftalık yoğunluk, plan modalları, hatırlatıcı |
| Cari Kart Ekle/Düzenle | 0 | 1 | 4 | |
| Banka Hesapları (cari) | 0 | 2 | 2 | |
| Bankalar | 3 | 1 | 6 | Plan oluştur, manuel IBAN |
| Kasalar | 0 | 2 | 1 | Erişim bilgisi |
| Banka Hareketleri | 4 | 2 | 10 | Talimat akışı |
| Kasa Hareketleri | 0 | 3 | 2 | |
| Transfer Merkezi | 3 | 0 | 3 | |
| Ödemeler | 1 | 2 | 2 | çapraz kur/bahçe kasıtlı |
| Tahsilatlar | 1 | 1 | 1 | sipariş tahsisi kasıtlı |
| Çekler + Çek Defterleri | 3 | 6 | 8 | |
| Senetler | 2 | 3 | 5 | |
| Ödeme Onay | 1 | 0 | 4 | |
| Bilanço | 1 | 3 | 3 | stok modalı kasıtlı |
| Finans Raporları | 0 | 0 | 0 | |
| Cari Hesap Raporları | 0 | 0 | 1 | |
| Kur Farkı | 0 | 0 | 1 | |
| Nakit Akışı | 0 | 0 | 0 | |
| Sevk Nakliye Masrafları | 0 | 4 | 3 | |
| Genel Masraflar | 1 | 3 | 5 | |
| Masraf Türleri / Kalemleri / İş Yerleri / Para Birimleri | 0 | 0 | 7 | erişim iletileri |

Sayılar yukarıdaki listelerin yuvarlak özetidir; kesin kayıt aşağıdaki sayfa tablolarıdır.

## Tüm sayfalarda ortak (kasıtlı, listelenmez)

- ZF yan menü ve üst çubuk öğeleri (Özel Raporlar, Canlı İzleme, Parti Maliyetleri, Hazır Stoklar, Depo Durumları, Bahçe İncelemeleri, Eksper Raporları, Kesim Çavuşları, Analiz/Servis Firmaları, Şoförler) üretim/tarım modülleridir; 04 §3 ÇIKAR.
- "ZTO Fabrika'ya tekrar hoş geldin!" karşılama iletisi (ZF `AllTransactions.cshtml:1194`, `CustomerAccounts/Index.cshtml:3946`, `ProductionExpenses/IndexExpenses.cshtml:802`) ürün adı gereği taşınmaz.
- Çapraz kur modu (`Payments.cshtml:1187–1368`, `Checks.cshtml:2011–2192`, `Bills.cshtml:1361–1542`, `_CollectionModalsPartial.cshtml:638–313`), "Diğer Ödeme Yöntemleri" (`Payments.cshtml:787–794`, `Checks.cshtml:1941–1948`, `Bills.cshtml:961–968`), tedarikçi bahçe ödemeleri ve bahçe ödeme geçmişi (`Payments.cshtml:1392–1626`, `Checks.cshtml:2546–2811`, `Bills.cshtml:1566–1837`; "Satınalım/Avans/Kapora Ödemesi", "Kalan borcu doldur", "Bu Bahçeye Ödenecek Tutar"): 04 §4 satır "Diğer ve çapraz kur ÇIKAR", "bahçe paylaştırması ÇIKAR".
- Siparişe tahsis (`_CollectionModalsPartial.cshtml:768–828`): 04 "siparişe tahsis → fatura eşleştirme".
- Stok, ilaç, hammadde, hazır stok, üretim çavuşu, harita ve bahçe blokları: 04 satır 62, 67, 78.
- "Excel export … yakında/SheetJS" iletileri (`CustomerAccounts/Index.cshtml:8326`, `CustomerAccountReport/Reports.cshtml:664`) ZF'in eksik iletileri; FE'de gerçek dışa aktarım var.

## Sayfa başına farklar

### 1. Tüm Hareketler — `AccountTransaction/AllTransactions` ↔ `FE/zto/finans/pages/allTransactions/AllTransactionsPage.tsx`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Devir İşlemi" işlem türü/etiketi FE metinlerinde yok (devir satırı başka adla gösteriliyor olabilir, doğrula) | işlev | `AllTransactions.cshtml:1388` | `allTransactions.ts` (yok) |

### 2. Hızlı Cari İşlemi (modal) — `AccountTransaction/_TransactionsPartial` ↔ `FE/zto/finans/QuickCariModal.tsx`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Son 30 Hareket - Bakiye Grafiği" bölümü | görünüm | `_TransactionsPartial.cshtml:665` | `QuickCariModal.tsx` (yok) |
| "Belge No/İrsaliye No" alan etiketi | metin | `:812` | yok |
| Belge türleri "Proforma Fatura", "Ön Tahsilat Fişi", "Serbest Meslek Makbuzu", "Yurt Dışı Fatura", "Gider Pusulası" | işlev | `:839–840`, `:1128–1134` | `transactions.ts` türleri yok |
| Kesinti türleri (Kalite Kesintisi, Fire, Geç/Eksik Teslimat Cezası, Hasar Bedeli, Masraf Yansıtması, Diğer Kesintiler) | işlev | `:1111–1117` | yok |
| Müstahsil makbuzu kesintileri (gelir vergisi stopajı, mera fonu, SGK prim, borsa tescil, komisyon; oran + tutar alanları) | işlev | `:1232–1303` | yok |
| Fatura/malzeme detay tabloları: "İlaç Detayları/İlaç Adı", "Malzeme Detayları", "Alınan Miktar", "KDV Hariç/Dahil Toplam", "Tevkifat Tutarı" | görünüm | `:1928–1943`, `:2081–2097` | yok (ilaç/malzeme kasıtlı, tevkifat doğrula) |
| Silme onay iletileri ("Bu satış faturasını/faturayı silmek istediğinizden emin misiniz?", "Silinecek Fatura:") | metin | `:2375`, `:2391`, `:2453` | silme akışı ortak iletiyle |
| Yüklenme iletileri ("Borç detayları yükleniyor…", "Harita yükleniyor…") | metin | `:1468`, `:1587`, `:1782` | ortak "Yükleniyor" |

### 3. Cari Kartlar — `CustomerAccounts/Index`, `_AccountsTableBody` ↔ `FE/zto/finans/pages/accounts/CustomerAccountsPage.tsx`, `AccountsMenu.tsx`, `TreasuryModal.tsx`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Haftalık" görünüm ve "Haftalık Toplam Göster", haftalık kart ("Ödeme Sayısı", "Bu haftada ödeme planı yok") | işlev | `Index.cshtml:4808`, `:4821`, `:9943`, `:9967` | yok |
| "Yoğunluk Ayarları" modalı: "Ödeme Yoğunluğu Eşik Değerleri", kaydet, sıralama doğrulaması ("Eşik değerleri sıralı olmalıdır…") | işlev | `:4923–4950`, `:11237`, `:11426` | yok |
| Yoğunluk ısı haritasında kaynak süzgeçleri (Manuel/Çek/Kredi/Maaş, "Talimatlı", "Filtre aktif") ve "Renk yoğunluğu…" notu | işlev | `:5486–5517` | yok |
| "Yıllık ödeme dağılımı ve yoğunluk analizi", "EN YOĞUN GÜN", "TCMB güncel kur bilgisi", "Kaynak: TCMB Günlük Kurları" | görünüm | `:5336`, `:5350`, `:5420`, `:11849` | yok |
| Ödeme planı modalları: "Önce şube seçiniz", zorunlu alan, "Kaydedilecek en az bir Manuel plan satırı…", "Bu planlamayı onaya göndermek…", "Lütfen en az bir plan seçin." | işlev | `:5947`, `:7023`, `:7039`, `:7059`, `:7226` | yok (kasıtlı: eski `ZT_PaymentPlans` ÇIKAR, plan `payment_plan` ile; modal içi metinler doğrula) |
| Hatırlatıcı ("GECİKMİŞ PLANLAMALAR", "Yaklaşan (3 Gün)", "Bir Daha Gösterme", "Tekrar Hatırlat", "Çıkış yapana ya da 24 saat geçene kadar…") | görünüm | `:4708–4748` | `accounts.ts` hatırlatıcı var; bu alt metinler yok |
| "Ertele", "Çekleri İncele", "Yeni tarih:", "Lütfen yeni bir tarih seçiniz." (hatırlatıcı eylemleri) | işlev | `:8608–8653` | yok |
| "Talimatlı Plan", "Aylık Ödeme Yoğunluğu" başlığı, "Orta Yoğunluk" | metin | `:8590`, `:4799`, `:4836` | yok |
| "Borçsuzları Göster", "Tüm Tahsilatlar", "Tamamlanan planlar listelenmemektedir.", "Cari Hareketlerini İncele" | işlev/metin | `:6587`, `:4034`, `:4664–4666` | yok |
| Kart eylem menüsü: "İşlem Ekle" altında Hammadde Alışı, Malzeme/İlaç Alış Faturası, Masraf Faturası, Üretim/Kesim Çavuş Gideri, Analiz Faturası, İş Yeri/Personel Gideri, Sevk Nakliye/Nakliye Faturası, Maaş Ekle, Diğer Gider | görünüm | `_AccountsTableBody.cshtml:64–142` | menü sadeleşti (kasıtlı: üretim/tarım ÇIKAR; Nakliye/Maaş/Masraf için doğrula) |
| "Planlanan ödeme yok", "Borç/Alacak kaydı yok", "Tüm planlar tamamlanmış.", "(filtreli)", "Müşteri ödemeleri de planlanmış." | metin | `:11675`, `:11697`, `:13015`, `:9504`, `:11408` | yok |

### 4. Cari Kart Ekle/Düzenle — `CustomerAccounts/Add`, `Edit` ↔ `FE/zto/finans/pages/accounts/AccountFormPage.tsx`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Referans Hesap nedir?" yardım metni | metin | `Add.cshtml:215` | yok |
| "Şube bölgesi seçiniz", "Şube Belirtilmemiş", "Önce hesap grubu seçin", "Yeni kayıt oluşturulacak" yer tutucu/ipuçları | metin | `:202`, `:239`, `:222`, `:636` | yok |
| "Bu tanıtıma bağlı aktif cari sayısı" | görünüm | `:724` | yok |

### 5. Cari Banka Hesapları — `BankAccounts/Index|Add|Edit` ↔ `FE/zto/finans/pages/accounts/BankAccountsPage.tsx`, `BankAccountFormPage.tsx`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Referans Bilgisi" bölümü ve "Banka hesabı ile ilgili notlar…" not alanı/ipucu | görünüm | `Add.cshtml:182`, `:204–208` | yok |
| "Referans ID bulunamadı!…" hata iletileri | metin | `Add.cshtml:296`, `Edit.cshtml:291` | yok |

### 6. Bankalar — `BankIntroduction/Index|Details|Add|Edit` ↔ `FE/zto/finans/pages/funds/BanksPage.tsx`, `BankDetailPage.tsx`, `FundForm.tsx`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Banka Ödeme Planı Oluştur" modalı ("Genel Açıklama (Opsiyonel)", "Ödeme Planı Oluştur (Onay Bekleyecek)", bakiye eksiye düşer uyarısı) | işlev | `Index.cshtml:1249–1340`, `:3109` | yok (plan akışı ÖdemeOnay/Cari Kartlar tarafında; doğrula) |
| "Manuel IBAN"/"Manuel IBAN Bilgileri", "Kaynak Banka Para Birimi", "Önce cari seçiniz", "Hesap sahibinin adı", "Mükerrer IBAN:", IBAN doğrulama iletileri | işlev | `:2639–2683`, `:2985–2991`, `:3135` | yok |
| "Kredi Sözleşmesi:" satırı (detay) | görünüm | `Details.cshtml:418` | yok |
| "Bu hesabı silmek istediğinize emin misiniz?" | metin | `Details.cshtml:517` | `FundDeleteModal.tsx` farklı metin |

### 7. Kasalar — `CashIntroduction/*` ↔ `FE/zto/finans/pages/funds/CashesPage.tsx`, `CashDetailModal.tsx`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| Detayda "İlk erişim", "Erişim Sayısı" (denetim bilgisi) | görünüm | `_CashDetailPartial.cshtml:101`, `:133` | `RecordTrail` ile oluşturan/güncelleyen var, erişim sayısı yok (kasıtlı olabilir) |
| Liste yenileme hata iletileri | metin | `Index.cshtml:1977–1985` | ortak hata iletisi |

### 8. Banka Hareketleri — `BankTransactions/Index`, `ActivityReport` ↔ `FE/zto/finans/pages/fundTransactions/FundTransactionsPage.tsx`, `FundActivityReportPage.tsx`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Talimattan Gelen Ödeme Bilgileri" paneli, "Yatay kaydırma yapabilirsiniz", "Şimdi Değil", "Talimat sisteminden gelen tüm ödeme bilgileri başarıyla kaydedildi." | işlev | `Index.cshtml:166–169`, `:500–508` | yok (talimat sistemi ÇIKAR; ödeme onayında benzeri var, doğrula) |
| "Ödeme Planlarını Yönet", "Tüm Ödemeler Tamamlandı!", "Bu cariye ait tüm ödeme işlemleri başarıyla kaydedildi." | işlev | `:676–701` | yok |
| "Tahsilatı Düzenle" | işlev | `:566` | yok |
| "Sonra Kaydedilecek", "Lütfen en az bir ödeme seçin.", "Seçili ödemeler başarıyla ertelendi/kaydedildi!", "Henüz talimat ödemesi bulunmuyor." | işlev | `:1712`, `:1858`, `:1959`, `:2069`, `:2234` | yok (erteleme akışı yok) |
| "Bu hareket bir cari ödeme ile bağlantılı değil.", modal yüklenemedi iletileri | metin | `:3947`, `:1241`, `:1314`, `:1495` | yok |
| "0 işlem" sayacı metni | metin | `:309` | doğrula |

### 9. Kasa Hareketleri — `CashTransactions/*` ↔ `FE/zto/finans/pages/fundTransactions/*`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| Detayda "Belge Yolu", "Şube/Bölge", "Kasa Hakkında", "İşlem Açıklaması" | görünüm | `Index.cshtml:769`, `:807`, `:840`, `:852` | `FundTransactionDetailModal.tsx` farklı alan seti, doğrula |
| "Tüm tahsilatlar" süzgeç etiketi | görünüm | `:1136` | yok |
| Ekstre: "Bu kasada vadesi henüz gelmemiş…", "ilk vade:" | görünüm | `CashExtract.cshtml:542`, `:548` | `FundExtractPage.tsx` yok |
| "Bu hareket bir cari ödeme ile bağlantılı değil." | metin | `:524` | yok |

### 10. Transfer Merkezi — `BankStatement/Index`, `BankExtract` ↔ `FE/zto/finans/pages/fundTransactions/*`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Mükerrer cari kayıtları temizle", "Tüm Transferleri İş Yeri Carilerine Yansıt" ve bekleme iletisi | işlev | `Index.cshtml:1174–1218` | yok (kasıtlı: cari onarım uçları ÇIKAR, 04 satır 65) |
| "Yeniden Yönlendir (banka/kasa/iş yeri değiştir)" | işlev | `:2436`, `:2638` | yok |
| "Kur 2", "Toplam Bozulacak:", "Tahsilat seçin" | işlev/görünüm | `:1717`, `:1987`, `:1588` | doğrula (döviz bozum paneli) |
| Banka ekstresinde "ilk vade:" | görünüm | `BankExtract.cshtml:699` | yok |

### 11. Ödemeler — `CustomerAccountPayment/Payments`, `DailyPaymentReport` ↔ `FE/zto/finans/pages/settlements/*`, `settlementModals/*`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Çek İle Eşleştir" paneli ("Belge numarasıyla eşleşen ve aktif olan çekler listelenmektedir.", "Tür / Durum", "Listeden bir çek seçin.") | işlev | `Payments.cshtml:543–581` | yok (doğrula: `CheckFields.tsx`) |
| "Maksimum 7 haneli sayısal değer" alan ipucu | metin | `:1016` | yok |
| "(Genel Toplama dahil değildir)" günlük rapor notu | görünüm | `DailyPaymentReport.cshtml:1319` | yok |
| "Örn: 36.2569" kur yer tutucusu | metin | `:1336` | kasıtlı (çapraz kur ÇIKAR) |

### 12. Tahsilatlar — `CustomerAccountCollection/*` ↔ `FE/zto/finans/pages/settlements/*`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| Özet kartları "Ortalama Tahsilat" / "Kayıt başına ortalama", "Farklı yöntem", "Filtrelenmiş kayıtlar" | görünüm | `Collections.cshtml:388–417` | `CollectionsPage.tsx` farklı kart seti |
| "Maksimum 7 haneli sayısal değer" | metin | `_CollectionModalsPartial.cshtml:480` | yok |
| "(Genel Toplama dahil değildir)" | görünüm | `DailyCollectionReport.cshtml:1227` | yok |

### 13. Çekler, Çek Detaylı Rapor, Çek Belgeleri, Çek Düzenle, Çek Defterleri — `Checks/*`, `CheckBooks/Index` ↔ `FE/zto/finans/pages/instruments/*`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| Özet kart alt metinleri: "Kasada tutulan", "Hazır çekler", "Bankada bekleyen", "İade edilen", "N Geçen" | görünüm | `Checks.cshtml:232`, `:398–462` | `ChecksPage.tsx` farklı alt başlıklar |
| Satır eylemleri: "Ciro Hareketini Görüntüle", "Kullanıldı Olarak İşaretle", "Bekliyor Durumuna Al", "Yeniden Aktif Et" | işlev | `:831`, `:891`, `:929`, `:1031` | yok (04: "Bekliyor ve geri sarma geçişleri ÇIKAR") |
| Durum değiştirme modalındaki sonuç açıklamaları ("koçan serbest bırakılacak/kullanımda olacak…") | metin | `:4049–4074` | `CheckStatusModal.tsx` yok |
| "Yeni Çek Ekle"/"Yeni Ödeme Çeki Ekle" başlıkları, "CARİ BORÇ BİLGİLERİ" bloğu ve "Bu bilgiler seçili cari hesaba aittir…" | görünüm | `:1405`, `:1741`, `:1424–1461` | `ChecksPage.tsx` (ekleme modalı ayrı kayıt/ÖdemeModal ile yapılıyor, doğrula) |
| "Cari Hesap (Lehdar)", "Çekin ödeneceği cari hesap", "Çekin düzenlendiği iş yeri/şube", "Fatura/Ödeme No (Opsiyonel)", "Önce banka seçiniz veya manuel girin" | metin | `:1471–1719` | yok |
| "Bu çeki silmek istediğinize emin misiniz? Bu işlem geri alınamaz!", "Lütfen keşideci ve lehdar seçiniz!" | metin | `:3972`, `EditCheck.cshtml:488` | yok |
| "Bu iş yerine ait banka hesabı yok" | metin | `:4856` | yok |
| Çek defteri boş durumu ("Henüz çek koçanı bulunmuyor", "Yeni çek defteri eklemek için yukarıdaki "Yeni Defter" butonuna tıklayın.") | görünüm | `CheckBooks/Index.cshtml:893–894` | `CheckBooksPage.tsx` farklı boş durum |

### 14. Senetler — `Bills/Bills`, `EditBill` ↔ `FE/zto/finans/pages/instruments/BillsPage.tsx`, `EditInstrumentPage.tsx`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Yeniden Aktif Et" eylemi | işlev | `Bills.cshtml:3373` | yok (geri sarma ÇIKAR) |
| "Yeni Senet Ekle"/"Yeni Ödeme Senedi Ekle" ve "CARİ BORÇ BİLGİLERİ" bloğu | görünüm | `:493`, `:776`, `:512–550` | `BillsPage.tsx` (doğrula) |
| "Senedi ödeyecek olan cari hesap", "Senedi düzenleyen iş yeri/şube (Keşideci ve Lehdar)", "İş Yeri Seçiniz (Keşideci)", "SENET-2024-001", "Benzersiz senet numarası" | görünüm/metin | `:575–642` | yok |
| DataTable altlığı "_TOTAL_ kayıttan _START_ - _END_ arası kayıtlar", "%d kayıt seçildi" | metin | `:3189`, `:3702–3704` | ortak ZtoDataTable metni farklı olabilir |
| "Bu senedi silmek istediğinize emin misiniz?…", "Tüm taraf bilgilerini eksiksiz doldurunuz!" | metin | `EditBill.cshtml:263`, `:302` | yok |

### 15. Ödeme Onay — `PaymentApproval/Index` ↔ `FE/zto/finans/pages/paymentApproval/*`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Ctrl tuşu ile birden fazla cari seçebilirsiniz" ipucu | metin | `Index.cshtml:1051` | yok |
| Onay modalındaki "İşlemi onaylıyor musunuz?", "…ödeme girişi…/ekstre dökümü" açıklama blokları | metin | `:1615`, `:1660`, `:1683` | farklı açıklama |
| "Dropdown'a geri dön" (manuel IBAN girişinden dönüş) | işlev | `:3664` | yok |
| "Bu para biriminde…" banka yok iletisi | metin | `:3740` | yok |

### 16. Bilanço — `FinancialBalanceSheet/Index` ↔ `FE/zto/finans/pages/reports/BalanceSheetPage.tsx`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Stok Değeri (TL)" sütunu, "Stoklar ve Kaynaklar", "Stoklar (Para Birimi Bazlı)", FIFO notu | görünüm | `Index.cshtml:566`, `:781–827`, `:1270` | yok (kasıtlı: stok ve iş yerleri arası ticaret modalları ÇIKAR) |
| "İş Yerleri Arasında Ticari Borçlar" / "İş Yerleri Arası Ticari Hesap" blokları | işlev | `:763–772`, `:896`, `:1137` | yok (kasıtlı) |
| "Parti no, müşteri, ürün, cins, plaka, tedarikçi, iş yeri ara..." arama yer tutucusu | metin | `:966` | yok |
| "Genel Toplam (TL Karşılığı)" | görünüm | `:1237` | doğrula |

### 17. Finans Raporları, Cari Hesap Raporları, Kur Farkı, Nakit Akışı
`FinanceReport/Index` ↔ `FinanceReportPage.tsx`; `CustomerAccountReport/Reports` ↔ `CustomerAccountReportPage.tsx`; `RecipeFinance/FxReport`, `CashFlow` ↔ `FxDifferenceReportPage.tsx`, `CashFlowPage.tsx`. Metin taramasında fark yok. Yalnız `FxReport.cshtml:231` "Önce güncel kurları getirin." iletisi FE'de yok (metin). Düzen karşılaştırması tarayıcıda yapılmalı.

### 18. Sevk Nakliye Masrafları — `SalesTruckExpenses/Index`, `CompanySalesDetails` ↔ `FE/zto/finans/pages/expenses/*`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| Detay modalı bölümleri: "Satış Türü", "Yük Bilgileri" (Palet/Kasa Sayısı), "Lokasyon Bilgileri", "Miktar Bilgileri" (Net/Brüt Miktar), "Analiz Fiyatı" | görünüm | `CompanySalesDetails.cshtml:1809–2011` | yok (kasıtlı: satış/analiz alanları, nakliye karşılığı için doğrula) |
| "Firma Bilgileri", "Satış Detayları" bölüm başlıkları | görünüm | `Index.cshtml:457`, `:500` | yok |
| Belge türleri "Serbest Meslek Makbuzu", "Yurt Dışı Fatura", "Proforma Fatura", "Gider Pusulası" | işlev | `CompanySalesDetails.cshtml:935–941` | yok |
| "Lütfen bir nakliye firması/iş yeri seçiniz!", "Detay bulunamadı.", "Geçersiz kayıt" | metin | `:1337`, `:1357`, `:1575`, `:1448` | yok |

### 19. Genel Masraflar (liste, ekle, düzenle, grup detayı, takvim) — `ProductionExpenses/*` ↔ `FE/zto/finans/pages/expenses/*`
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| Departman seçenekleri "Kalite Kontrol", "İdari İşler", "Bilgi Teknolojileri", "İnsan Kaynakları", "Dış Kantar" | işlev | `Add.cshtml:509–521` | yok (departman listesi sade; kasıtlı olabilir) |
| "Sipariş Seçiniz", "Hat Seçiniz", "Malzeme Fire Seçimi", "Lütfen fire seçiniz", "Kayıp Miktar" bağlam alanları | görünüm | `Add.cshtml:559–586` | yok (üretim bağlamı ÇIKAR) |
| Belge türleri "Serbest Meslek Makbuzu", "Yurt Dışı Fatura", "Proforma Fatura", "Hizmet Faturası", "Gider Pusulası" | işlev | `Add.cshtml:851–857` | yok |
| "Masraf Raporu", "Rapor Tarih Aralığı:", "Başlangıç - Bitiş Tarihi Seçin", "Lütfen bir tarih aralığı seçin." (rapor modalı) | görünüm | `Index.cshtml:1057–1067`, `:1420` | yok |
| Silme iletileri: "Bu masrafı silmek istediğinizden emin misiniz?", "Silinen masraflar listede görünmez…", "…cari borç kaydından da otomatik olarak silinecektir." | metin | `IndexExpenses.cshtml:1314–1317`, `ExpenseGroupDetails.cshtml:698` | farklı metin |
| "Masraf türünü seçtiğinizde cariler güncellenecektir." | metin | `Add.cshtml:421`, `Edit.cshtml:449` | yok |
| "Fatura Bilgileri:" | görünüm | `Index.cshtml:861` | doğrula |

### 20. Masraf Türleri, Masraf Kalemleri, İş Yerleri, Para Birimleri
Sütun/etiket farkı çıkmadı. Yalnız ileti/başlık farkları:
| Fark | Ciddiyet | ZF | FE |
|---|---|---|---|
| "Masraf Türü Düzenle/Güncelle/Güncelleniyor" başlık-düğme metinleri; ad mükerrerliği iletileri | metin | `ExpenseTypes/Edit.cshtml:4`, `:28`, `:45`, `:403`, `:424`, `:498`; `Add.cshtml:442` | `ExpenseTypeFormPage.tsx` farklı |
| "Bu masraf adı kullanılabilir.", mükerrer ad iletisi | metin | `ExpenseItems/Add.cshtml:43`, `Edit.cshtml:41` | `ExpenseItemFormPage.tsx` yok |
| "Admin kullanıcısı olmadığınız için bu sayfaya erişiminiz yoktur!" | metin | `ExpenseTypes/Index.cshtml:80`, `ExpenseItems/Index.cshtml:93`, `WorkPlace/Index.cshtml:79` | `FE` izin kapısı ortak "erişim yok" |
| "Yeni Para Birimi" başlıkları, "Aynı sembol ve kur bilgisi içeren para birimi kaydedemezsiniz!", "Kur bilgileri şu anda mevcut değil." | metin | `Currency/Add.cshtml:4`, `:23`, `:65`, `:75`, `:105` | `CurrenciesPage.tsx` farklı |
| İş yeri detayında "İlk erişim", "Erişim sayısı" | görünüm | `DefinitionDetails/_Details.cshtml:12`, `:142` | `ZtoDefinitionDetailsModal.tsx` yok |

## Taranan ama ayrı karşılığı olmayan ZTO sayfaları

`FE/zto/finans/pages/ShowcasePage.tsx` yalnız geliştirme vitrini (ZF karşılığı yok). `WorkPlace/*` ve `Currency/*` ZF görünümlerinde `Localizer` metinleri FE ile eşleşti (0 fark; yalnız yukarıdaki ileti farkları).

## Paket 13 için önerilen sıra (karar kullanıcıda)

1. İşlev: Cari Kartlar'da haftalık yoğunluk + Yoğunluk Ayarları modalı + kaynak süzgeçleri; Banka Hareketleri'nde "Sonra Kaydedilecek"/erteleme akışı; Çekler'de satır eylemleri ve çek eşleştirme; belge/kesinti türleri (Hızlı Cari, Masraf, Nakliye).
2. Görünüm: Çek/Senet "Cari Borç Bilgileri" bloğu, özet kart alt metinleri, çek defteri boş durumu, detay modalı alanları, bilanço arama kutusu.
3. Metin: ileti ve ipucu farkları tek tek (toplu düzeltme).

Kasıtlı çıkarmalar (çapraz kur, bahçe, siparişe tahsis, stok/ilaç/hammadde, talimat sistemi, cari onarım, geri sarma) düzeltme listesine alınmamalıdır.
