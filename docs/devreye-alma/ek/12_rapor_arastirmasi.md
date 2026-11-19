# Ek 12 — Rapor araştırması

> 2026-11-19. Beş adımlı inceleme: ZTO Fabrika süzgeç yapısı, mevcut rapor envanteri, nakliye sektörü rapor kataloğu, plan, plana karşı eleştirel denetim. Rapor tablosunun düzeltilmiş hali [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md) DA-R bölümündedir; aşağıdaki "Plan" bölümü düzeltilmemiş ilk taslaktır, "Denetim" bölümü düzeltmeleri gösterir.

## 1. ZTO Fabrika süzgeç yapısı

### Mekanizma

ÖZET: ZTO Fabrika'da sütun başlığında açılan Excel tarzı süzgeç YOK. "Süzgeç yapısı" denen şey, rapor kitindeki üç katmandır. Hepsi kendi yazılmış kod (jQuery'siz düz JS); DataTables'ın süzgeç eklentileri kullanılmamış.

1) Izgara: jQuery DataTables
- Ana _Layout (Views/Shared/_Layout.cshtml:1636-1656): DataTables 1.10.20 + bootstrap4 teması + Buttons 2.2.2 (html5, print). CDN'den yükleniyor.
- Views/Shared/_DataTablesScriptsPartial.cshtml: DataTables 1.13.7 + Responsive 2.5.0 + Buttons 2.4.2 + JSZip 3.10.1 + pdfmake 0.2.7.
- wwwroot/lib/datatables altında yalnız dataTables.bootstrap4.min.css var. Excel için ayrıca wwwroot/lib/xlsx/xlsx.full.min.js (SheetJS) duruyor.
- Görünümlerde aranıp bulunamayanlar (0 sonuç): SearchPanes, SearchBuilder, columnFilter, daterangepicker, ag-grid, tabulator. select2 yalnız formlarda kullanılıyor, ızgarada değil.
- serverSide yalnız Stock/Index.cshtml:1385'te geçiyor, o da "false". Yani bütün listeler istemci tarafında süzülüyor.
- Eski sayfalarda sütun süzgeci elle yapılmış: sayfadaki select'ler table.column(n).search() ve $.fn.dataTable.ext.search ile bağlanmış. Örnek: wwwroot/js/zt/accounttransaction/transactions.js:11491-11582 (fatura listesinde Belge Türü ve Yansıma Evet/Hayır).

2) Kartlı hızlı filtre: asıl ZTO süzgeci (istemci tarafı)
- Dosyalar: Views/Shared/_StatFilterCards.cshtml (kabuk), wwwroot/js/stat-filter.js (496 satır), wwwroot/css/stat-filter.css.
- Model: StatFilterCardsModel / StatFilterCard(Key, Title, IconClass, Theme, ValuesDescending).
- Her kart bir sütundur. Kartın içinde o sütunun değer listesi ve her değerin yanında kayıt sayısı görünür (Excel'in değer listesine benzer).
- Seçim kuralları:
  - Varsayılan: kart başına tek seçim.
  - multi:true: bir kartta birden çok değer seçilir; kart içinde VEYA, kartlar arasında VE.
  - Seçili değere yeniden tıklamak seçimi kaldırır.
- Sayılar ve sıralama:
  - Sayılar fasetli: bir kartın sayıları kendi seçimini saymaz, diğer kartların seçimini uygular.
  - Sayısı 0 olan değer soluklaşır ve seçilemez.
  - Boş değerler "Atanmadı" kovasında toplanır.
  - Sıra çoktan aza; data-order="value-desc" verilirse değere göre azalan (yyyy-MM aylarda en yeni üstte).
- Altta "{0} / {1} kayıt gösteriliyor" metni ve "Filtreleri Temizle" düğmesi var.
- Üç kip:
  - Tablo kipi: DataTables ext.search'e tek bir koşul eklenir.
  - Öğe kipi: seçilmeyen öğeye stat-filter-hidden sınıfı verilir.
  - Veri kipi: kartlar sayfanın veri dizisinden kurulur; seçim onChange içinde active() ve test() ile uygulanır.
- Değerler satırların data-<anahtar> niteliklerinden okunur. Sunucuya gidilmez.

3) Rapor kiti (yeni rapor sayfaları)
- Views/Shared/_ReportLayout.cshtml: jQuery, Bootstrap ve DataTables yok. report-page.css, SheetJS ve report-page.js yükler.
- _ReportHeader: logo, bilgi çipleri, Excel ve Yazdır/PDF düğmeleri.
- _ReportFilterBar.cshtml (sunucu tarafı GET formu):
  - Dönem çipleri: Bugün / Son 7 Gün / Son 30 Gün / Tüm Zamanlar.
  - Başlangıç ve bitiş tarihi, N adet açılır seçim (customerid, productid…), Filtrele ve Sıfırla.
  - Tarihler Models/Report/ReportDateRange.Parse ile çözülür.
- Views/Report/_ScopeFilter.cshtml: Şube ve İş Yeri için onay kutulu açılır menüler ("Tüm Şubeler" + liste; Excel değer listesine benzer). Seçenekler sayfadaki .rs-row satırlarından kurulur; istemci tarafı.
- Sayfa içinde ayrıca: serbest metin arama kutusu (rp-search), aç/kapa süzgeçler ("Yalnız kalanlar"), görünüm seçimi (Liste / Tedarikçiye göre gruplu), başlığa tıklayınca sıralama (finance-report.js).
- Özet kutuları, tablo altı toplam satırı ve grup toplamları görünen satırlardan yeniden hesaplanır.

Dışa aktarım
- ztReportPage.xlsx (wwwroot/js/report-page.js) çok sayfalı Excel üretir: yalnız görünen satırlar, sayılar data-v niteliğinden alınır. Yazdırma window.print ile.
- DataTables'lı listelerde Buttons (copy, excel, pdf, print) kullanılıyor.

Kaydedilmiş süzgeç ve görünüm
- Kaydedilmiş süzgeç ya da adlandırılmış görünüm YOK.
- Kalıcılık yalnız birkaç operasyon listesinde DataTables stateSave ile (sıralama, arama, sayfa): Lines, Sales, Stock, WorkOrder, PurchaseCurrentAccount.
- Rapor süzgeç çubuğunun durumu URL sorgusunda kalır. Kart seçimi saklanmaz.
- Sütun gizleme: yalnız ExpertReport/AllReports.cshtml:6070'te "colvis" dil etiketi var; düğmenin gerçekten kullanılıp kullanılmadığı doğrulanamadı.

Tasarım belgesi ve sınır
- Tasarım belgesi: ZtoFabrika2026/docs/superpowers/specs/2026-09-29-patron-rapor-filtre-design.md (dönem/müşteri/ürün süzgeç çubuğu + kartlar, en çok 60.000 satır).

### Örnek ekranlar

Hepsi ZtoFabrika/Views altında. Süzgeç türleri: KART = kartlı fasetli değer listesi; ÇUBUK = sunucu GET süzgeç çubuğu; KAPSAM = Şube/İş Yeri onay kutulu menü.

1. Report/RemainingAmountTruckReport.cshtml (Hammadde Stok Raporu, rapor kiti)
- ÇUBUK: dönem çipleri (Bugün / 7 / 30 / Tümü) + başlangıç/bitiş + Ürün seçimi.
- KART (multi, öğe kipi): Tedarikçi, Ürün, Cins, Plaka, Depo.
- KAPSAM: Şube / İş Yeri.
- Ayrıca: serbest arama (plaka, tedarikçi, ürün, depo), "Yalnız kalanlar" düğmesi, Liste / Tedarikçiye göre gruplu görünüm, 8 özet kutusu, tablo altında Kalan Palet / Net toplamı, Excel ve Yazdır.

2. FinanceReport/Index.cshtml + wwwroot/js/finance-report.js (Patron Finans Raporu)
- KART (multi): Cari/Müşteri, Grup, Para birimi, Durum, Son kapanış tarihi.
- Ayrıca: cari arama, başlığa tıklayınca sıralama.
- "Toplamlar" tablosu görünen satırlardan para birimi başına yeniden toplanır.
- data-fr-sheet işaretli tablolardan çok sayfalı Excel.

3. ShipmentAnalysisReport/Index.cshtml (DataTables + kart, tablo kipi, tek seçim)
- KART: KK Sonucu, Müşteri, Çıkış Ayı (yyyy-MM, en yeni üstte).
- DataTables: sayfa 25 kayıt, sayfa uzunlukları 10/25/50/Tümü, genel arama, son sütun sıralanmaz.

4. Report/ShippingReport.cshtml
- KART: Ürün, Müşteri, Satıcı, Nakliye Firması.

5. Report/OrdersReport.cshtml
- KART: Müşteri, Ürün, Ürün Cinsi, Satış Personeli, Sipariş Durumu, İş Yeri.

6. Report/MaterialTracking.cshtml
- KART: Tedarikçi, Eksper, Ürün, Cins, Araç Durumu, Palet/Kasa Farkı.

7. Report/ContainerTypeReport.cshtml
- KART: Şube, İş Yeri, Malzeme Türü, Malzeme Adı, Durum, Son Depo.

8. Eski tip örnek: wwwroot/js/zt/accounttransaction/transactions.js:11491
- Fatura listesinde açılır seçimden sütun araması: Belge Türü → column(2).search; Yansıma Evet/Hayır → column(5) regex araması; tarih koşulu ext.search ile.

Kartlı süzgeç toplam 17 dosyada kullanılıyor (_StatFilterCards / ztStatFilter.init araması). Bunlar arasında QualityAndAnalys (Weighbridge, ExpertReport, Materials, Production), WarehouseSituation ve ColdWarehouseRecords da var.

### Bizdeki ZTO ekranları

Kısmen taşınmış. Kartlı süzgeç React'e birebir yazılmış ama yalnız tek ekranda kullanılıyor; sütun bazlı süzgeç ise yok.

Taşınanlar
- frontend/src/zto/finans/pages/reports/statFilterLogic.ts: stat-filter.js içindeki saf işlevlerin birebir karşılığı (cleanValue, passes, matches, facetCounts, orderValues, pruneActive, toggleMember, toggleMulti, rebuildActive, formatResult, cardItems).
  - Yalnız çoklu kip var; tek seçim kipi taşınmamış.
- frontend/src/zto/finans/pages/reports/ZtoStatFilterCards.tsx: _StatFilterCards kabuğu ile aynı DOM ve sınıflar; klavye ve aria desteği var.
  - Tek kullanıcısı FinanceReportList.tsx (kartlar: cari, grup, pb, durum, son). Bileşenin kendi açıklaması da "Yalnız FE-2 FinanceReport liste kipi kullanır" diyor.
  - Stat-filter CSS sınıfları zto/styles/pages/scoped/*.css içinde var.
  - Dosya finans/reports klasöründe; ortak bileşen değil.
- frontend/src/zto/components/ZtoDataTable.tsx + dataTableLogic.ts: @tanstack/react-table 8.21.3 üzerine kurulu, DataTables 1.10 DOM'unun kopyası.
  - Var olanlar: genel akıllı arama (Türkçe), çok sütunlu sıralama, sayfalama ve sayfa uzunluğu, bilgi satırı, footer ve tfoot, pageDecorator.
  - Dışa aktarım düğmeleri (copy / excel / pdf / print) süzülmüş satırları verir. Excel exceljs 4.4.0 ile, düğmeye basılınca yüklenir (zto/export/excel.ts).
  - Sunucu kipi: manualPagination + recordsTotal/Filtered + onStateChange → toPageRequest (page, size, sort, q). Bu kip 4 ekranda kullanılıyor: FundTransactionsPage, TransfersTab, FundStatementTab, SettlementListPage.
  - ZtoDataTable toplam 24 dosyada kullanılıyor.
- ZtoGroupStatChips.tsx: tek seçimli iş yeri çipleri (BankIntroduction kopyası).
- ZtoBranchMultiSelect.tsx: şirket / grup / şube ağacından çoklu seçim. _ScopeFilter'a işlev olarak benziyor, ama seçenekleri satırlardan değil şube ağacından kuruyor.

Eksikler
- Sütun bazlı süzgeç (columnFilters) yok; sütun başlığında açılır değer listesi yok.
- Sütun gizleme yok; kaydedilmiş görünüm veya durum yok.
- Kartlı süzgeç ZtoDataTable'a bağlı değil.
- _ReportFilterBar karşılığı yok (dönem çipleri + tarih + seçim kutuları).
- Görünen satırlardan yeniden hesaplanan genel bir toplam satırı yok.
- Sunucu kipinde fasetli sayı desteği yok.

### MUI tabloları

frontend/src/pages/finance/common.tsx:565-632
- Sütun tanımı yalnız { header, align?, render }; erişimci, tip, sıralama veya süzgeç tanımı yok.
- DataTable<T>: çıplak TableContainer + Table size="small" + hover; boşsa EmptyState("finance.empty").
- Sayfalama isteğe bağlı: MUI TablePagination (20/50/100), sayfa durumu usePaging() ile (page, size; aktif şirket değişince ilk sayfaya döner).
- Sayfalama sunucu tarafı: sayfalar ?page&size ve kendi süzgeç parametrelerini (ör. ShipmentsPage'de status, search) Spring Pageable uçlarına gönderiyor; backend'de "Pageable pageable" 46 dosyada geçiyor.

Bugün olmayanlar
- Sütun sıralaması, sütun süzgeci, değer listesi.
- Toplam satırı, yapışkan başlık.
- Tablo düzeyinde dışa aktarım, sütun gizleme, kaydedilmiş görünüm.
- Arama ve süzgeçler her sayfada tablonun üstünde elle yazılmış TextField / select (ek/04: 63 dosya).

Raporlar (pages/reports)
- components.tsx'te PeriodFilter (başlangıç/bitiş + iş yeri seçimi) ve ExportButtons var.
- ExportButtons: backend /reports/export ucundan XLSX/PDF indirir (reporting/web/ReportController.java), yani dışa aktarım sunucuda üretilir.

Kullanım yaygınlığı: <DataTable 94 kullanım / 56 dosya (ek/04 §6.5 ile aynı; grep ile doğrulandı).

### Hedef özellik listesi

- Sütun başlığında Excel tarzı süzgeç düğmesi: sütunun değer listesi, her değerin yanında kayıt sayısı, liste içinde arama, 'Tümünü seç / temizle', çoklu onay kutusu; boş değerler 'Belirtilmedi' kovasında; süzülen sütunda simge vurgulu
- Fasetli sayılar (ZTO stat-filter kuralı): bir sütunun sayıları kendi seçimini saymaz, diğer süzgeçleri uygular; sayısı 0 olan değer soluk ve seçilemez; veri değişince geçersiz seçimler düşer
- Kartlı hızlı süzgeç şeridi (ZTO _StatFilterCards): önemli 4-6 boyut kart olarak; kart içinde VEYA, kartlar arasında VE; tek veya çoklu seçim; 'N / M kayıt gösteriliyor' ve 'Süzgeçleri temizle'
- Sütun tipine göre koşul süzgeci: metin (içerir / başlar / eşittir / boş), sayı ve tutar (=, <, >, arası), tarih (aralık + Bugün / Bu hafta / Bu ay / Geçen ay hazır seçimleri), durum veya enum (değer listesi), evet/hayır
- Rapor süzgeç çubuğu (ZTO _ReportFilterBar karşılığı): dönem çipleri (Bugün / Son 7 / Son 30 / Bu ay / Tümü) + başlangıç-bitiş + şirket / şube / iş yeri + rapora özel seçim kutuları; Uygula ve Sıfırla; durum URL sorgusunda
- Şube / İş yeri kapsam süzgeci (ZTO _ScopeFilter): onay kutulu açılır menüler, şirket → şube → iş yeri hiyerarşisi (mevcut ZtoBranchMultiSelect ile)
- Genel serbest arama: Türkçe karakter ve aksan duyarsız, çok sözcüklü (mevcut smartSearchTerms / matchesSearch)
- Etkin süzgeç çipleri: tablonun üstünde 'Müşteri: A, B ×' biçiminde; tek tıkla kaldırma
- Sıralama: başlığa tıklayınca artan/azalan, Shift ile çok sütunlu; Türkçe harf sırası
- Sütun göster/gizle ve sütun sırası; dar ekranda sütun öncelikleri
- Toplam satırı ve özet kutuları süzülmüş satırlardan yeniden hesaplanır (tutar, adet, km, kg); para birimine göre ayrı toplam; isteğe bağlı gruplu görünüm ve grup alt toplamları (ZTO 'Tedarikçiye göre' kipi)
- Dışa aktarım: Excel (görünen sütunlar ve süzülmüş satırlar; sayılar sayı olarak; çok sayfalı), PDF, Yazdır (A4 yatay, süzgeç alanı gizli), Kopyala (TSV); süzgeç özeti dosya başlığında
- Kaydedilmiş görünüm (ZTO'da yok, yeni): kullanıcı başına adlandırılmış süzgeç + sıralama + sütun seti; varsayılan görünüm; ekip ile paylaşım
- Sayfalama: istemci kipinde 10/25/50/100/Tümü; sunucu kipinde Spring Page ile; bilgi satırı 'x–y / toplam (süzülmüş, toplam N)'
- İki veri kipi: istemci (rapor dönemi sınırlı, satır üst sınırı; ZTO 60.000) ve sunucu (uzun operasyon listeleri; süzgeç parametreleri ve fasetli sayılar backend'den)
- Erişilebilirlik ve klavye: aria-pressed / aria-sort, Enter/Space ile seçim, sonuç metni aria-live (ZtoStatFilterCards'ta zaten var)

### Yeniden kullanım yolu

ÖNERİ: Mevcut MUI DataTable'ın içini genişletmek yerine, iki tablonun ortak çekirdeğini tek ızgaraya toplamak. Kısaca: tek bir TanStack tabanlı ızgara, iki görünüm (ZTO ve MUI). Var olan mantık dosyaları tekrar yazılmaz; yalnız ortak yere taşınıp genişletilir.

Neden olduğu gibi yeniden kullanılmıyor
- ZtoDataTable'ın görünümü DataTables/.zto-finans sınıflarına bağlı; MUI ekranlarına doğrudan konamaz.
- MUI DataTable'ın Column tipinde yalnız render var. Değer erişimcisi olmadığı için sıralama, süzgeç ve dışa aktarım genel olarak yapılamaz.
- Buna karşılık mantık katmanı arayüzden bağımsız ve yeniden kullanılabilir: statFilterLogic.ts, dataTableLogic.ts (arama, sıralama, sayfa, toPageRequest), zto/export (excel/pdf/print/copy), zto/finans/reports/reportDates.ts.

En az işle yol
1. statFilterLogic.ts zto/finans/pages/reports'tan ortak bir yere taşınır (ör. frontend/src/components/grid/facetLogic.ts). Tek seçim kipi eklenir. FinanceReportList yeni yolu içe aktarır.
2. Ortak ızgara çekirdeği (ör. useGridModel) @tanstack/react-table üzerine kurulur:
   - getFilteredRowModel + getFacetedUniqueValues (veya facetCounts)
   - columnFilters + columnVisibility + sıralama
   - süzülmüş satırlardan toplam hesaplayan bir footer yardımcısı
   - durumun dışa verilmesi (URL veya kayıtlı görünüm için)
3. İki görünüm:
   - ZtoDataTable'a 'columnFilters' ve 'statCards' prop'ları eklenir; başlıkta süzgeç düğmesi açılır (ZTO sınıflarıyla).
   - MUI DataTable'a geriye uyumlu, isteğe bağlı alanlar eklenir: Column'a accessor?, kind?: 'text'|'number'|'money'|'date'|'enum', filter?: true, total?: 'sum'. DataTable'a filterMode?: 'client'|'server', toolbar ve export prop'ları.
   - accessor verilmeyen sütun bugünkü gibi çalışır; 94 çağrı yeri kırılmaz. Böylece ek/04 §6.5'teki (sayı tipi, toplam satırı, sıralama) ve DA-T T3'teki ortak katman işiyle aynı değişiklik olur.
4. Başlık açılır menüsü MUI Popover + Checkbox listesi + arama + koşul alanları ile yazılır. Kart şeridi ZtoStatFilterCards'ın MUI görünümlü kardeşi olarak, aynı mantıkla yazılır.
5. ReportFilterBar bileşeni yazılır: dönem çipleri + tarih + şube/iş yeri + seçim kutuları. pages/reports/components.tsx PeriodFilter'ın yerini alır. Seçili şubeler için ZtoBranchMultiSelect'in mantık dosyası kullanılır.

Sunucu tarafı sayfalamayla ilişkisi
- ZTO modeli tamamen istemci tarafı: bütün satırlar gelir, fasetler tarayıcıda hesaplanır.
- Raporlarda öneri istemci kipi: dönem, şirket ve şube süzgeci sunucuda uygulanır (çubuk); dönen satırlar tek seferde gelir, üst sınır konur (ZTO 60.000). Kart ve sütun süzgeçleri, toplamlar ve Excel istemcide hesaplanır. 75 araçlık firmada bir rapor döneminin kaç satır tuttuğu doğrulanamadı; üst sınır ölçümle belirlenmeli.
- Uzun operasyon listelerinde (sefer, fatura, hareket) sunucu kipi gerekir:
  - toPageRequest ve usePaging bir filters haritasıyla genişletilmeli (ör. f.status=A,B&f.customerId=..&amount.gte=..).
  - Backend'de her listeye ortak bir süzgeç ayrıştırıcı ve Specification veya sorgu oluşturucu gerekir; bugün her uç kendi @RequestParam'larını tek tek okuyor.
  - Değer listesindeki sayılar için ayrı bir facets ucu gerekir: her sütun için GROUP BY sayısı, diğer süzgeçler uygulanmış olarak. Bu backend işi; şu an hiçbir uçta yok.
  - Sunucu kipinde Excel, aynı süzgeç parametreleriyle backend'deki /reports/export benzeri bir uçtan alınmalı; istemcideki exceljs yalnız o sayfadaki satırları verir.
- Kaydedilmiş görünüm: ZTO'da karşılığı yok. Önce kişisel tercih olarak localStorage; ekiple paylaşılacaksa tenant şemasına bir tablo ve migration (Z kimliği o anda alınır).

Sıra önerisi: DA-T T3 ortak katman → ızgara çekirdeği ve MUI görünümü → istemci kipli DA-R raporları → sunucu kipi ve facets ucu → kaydedilmiş görünüm.

## 2. Mevcut raporlar

| Rapor | Yer | İçerik | Süzgeç | Dışa aktarım | Sınırlar |
|---|---|---|---|---|---|
| Kârlılık (MUI Raporlar > Kârlılık) | Ekran: /reports (index) — frontend/src/pages/reports/ProfitabilityReportPage.tsx (sekme kabuğu ReportsLayout.tsx, ortak süzgeç/düğme components.tsx). Uç: GET /api/v1/reports/profitability — backend/src/main/java/org/ece/blackrose/reporting/web/ReportController.java, service/ReportService.java#profitability | Kırılım ekseni SHIPMENT / CUSTOMER / ROUTE / VEHICLE / OWNERSHIP (öz filo–taşeron). Kolonlar: kırılım etiketi, sefer sayısı, gelir TL, gider TL, kâr TL, kâr %. Üstte 4 özet kutucuğu (gelir, gider, kâr, kâr %). Gelir = ISSUED navlun faturasının net_tl'si; gider = trip_cost.tl_amount + sefer bağlamlı POSTED masrafın net × kur (KDV hariç). | Kırılım, başlangıç/bitiş (planned_pickup; varsayılan bugün −30/+30 gün), iş yeri (branchId; LIMITED kullanıcıda izinli iş yerleri). Sunucu sayfalı: page/size (en çok 200). | Var: Excel ve PDF düğmeleri → GET /api/v1/reports/export?report=PROFITABILITY&format=XLSX/PDF (TableExporter, Apache POI / OpenPDF). En çok 10.000 satır + 'Toplam' satırı; başlık + dönem alt başlığı. | Yalnız INVOICED/CLOSED seferler (faturası kesilmemiş sefer hiç girmez). VEHICLE/OWNERSHIP'te gelir-gider etap sayısına eşit bölünür; dorse kırılımı yok. Güzergâh serbest metin origin–destination çiftiyle gruplanır (yazım duyarlı). Sefere bağlanmamış araç giderleri, maaş, amortisman, sigorta/MTV girmez. Tonaj kolonu yok. Sıralama sabit (gelir azalan), kullanıcı sıralaması ve sütun süzgeci yok. Dönem en çok 5 yıl. |
| Operasyon göstergeleri (MUI Raporlar > Operasyon) | Ekran: /reports/operations — frontend/src/pages/reports/OperationsReportPage.tsx. Uç: GET /api/v1/reports/kpi — ReportService#kpi | Tek satır özet kutucukları: sefer (iptal hariç), teslim, zamanında % (POD delivered_at ≤ planned_delivery; adet ipucu), iptal, ortalama navlun TL (faturalı seferler), ortalama doluluk % (yük kg / ilk etap aracının capacity_ton). | Başlangıç/bitiş (planned_pickup), iş yeri. | Yok. | Liste/kırılım yok, yalnız toplamlar. ReportDtos.KpiReport yorumu: boş km, bekleme süresi ve eksiksiz teslim için veri tutulmuyor. Doluluk yalnız ilk etap ve yalnız ağırlık. Gecikme süresi yok, yalnız zamanında/değil. |
| Sürücü performansı (MUI Raporlar > Filo) | Ekran: /reports/fleet — frontend/src/pages/reports/FleetReportPage.tsx. Uç: GET /api/v1/reports/drivers — ReportService#drivers | Sürücü, sefer, teslim, zamanında adet, zamanında %. Sayfada 'Araç maliyetleri' bağlantısı /fleet/reports'a gider. | Başlangıç/bitiş, iş yeri. | Var: Excel/PDF (report=DRIVERS) — sunucu tarafı TableExporter. | Km, yakıt, masraf, avans, ceza, kazanç kolonu yok. Sayfasız. Çok etaplı seferde her etabın sürücüsüne aynı sonuç yazılır (ek/02 2.10). İptal hariç tüm seferler; sıralama sabit (sefer sayısı azalan). |
| Döviz pozisyonu (MUI Raporlar > Finans) | Ekran: /reports/finance — frontend/src/pages/reports/FinanceReportPage.tsx (1. kart). Uç: GET /api/v1/reports/position — ReportService#position (FinanceReportRepositories.currencyPosition, ZTO currency-position ile aynı SQL) | Para birimi, banka ve kasa, alacak, borç, net. Netleşme cari × şirket × para birimi; konsolidede grup şirketi carileri dışlanır. | Aktif şirket (üst çubuktaki şirket seçimi). byCompany (şirket kırılımı) yalnız API'de; ekranda yok. | Var: Excel/PDF (report=POSITION). | LIMITED (iş yeri kısıtlı) kullanıcıya kapalı (scope.requireAll). Ekranda şirket sütunu yok. Anlık; tarih seçilemez. |
| Nakit öngörüsü — 12 hafta (MUI Raporlar > Finans) | Ekran: /reports/finance (2. kart) — FinanceReportPage.tsx. Uç: GET /api/v1/reports/forecast — ReportService#forecast + ForecastCalculator | Hafta (ya da 'vadesi geçmiş'), para birimi, beklenen giriş (açık navlun/depo/açılış faturaları, cari bakiyesiyle sınırlanmış açık alacak), planlı çıkış (DRAFT/PENDING/APPROVED ödeme planları), net. | Aktif şirket. | Var: Excel/PDF (report=FORECAST). | Çek/senet, maaş, kredi/leasing, vergi, ödeme planı olmayan tedarikçi borcu (yakıt-bakım araç giderleri, taşeron, harcırah) ve açılış nakdi yok; kümülatif bakiye yok. ZTO 'Nakit Akış Projeksiyonu' ile birleşmez (ek/05 7.18). LIMITED kullanıcıya kapalı. |
| Tahsilat/ödeme performansı — para birimi toplamı (MUI Raporlar > Finans) | Ekran: /reports/finance (3. kart) — FinanceReportPage.tsx. Uç: GET /api/v1/reports/settlement-performance — ReportService#settlementPerformance | Para birimi başına tahsil edilen tutar (adet) ve ödenen tutar (adet); kaynak POSTED settlement. | Başlangıç/bitiş, aktif şirket. | Yok (ExportReport enum'unda yok). | Yalnız para birimi kırılımı; cari kırılımı yok (o ZTO 'Ödeme Performansı'nda). LIMITED kullanıcıya kapalı. |
| Ana sayfa gösterge kutuları | Ekran: /dashboard (HomePage) — frontend/src/pages/reports/DashboardWidgets.tsx. Uç: GET /api/v1/reports/dashboard — ReportController#dashboard (DashboardCache önbellekli) | Yetkiye göre bölümler: operasyon (son 30 gün KPI, yoldaki sefer, DELIVERED durumundaki sefer = 'fatura bekleyen'), finans (vadesi geçmiş ve bu hafta vadeli plan toplamları, onay bekleyen plan, döviz pozisyonu), filo (geçmiş/yaklaşan belge hatırlatması sayısı), gümrük (açık ve süresi geçmiş transit). | Yok (son 30 gün sabit). | Yok. | Grafik ve zaman serisi yok (ek/04 6.13). Geciken sefer göstergesi yok. LIMITED kullanıcıda döviz pozisyonu boş. |
| Günlük özet e-postası | backend/src/main/java/org/ece/blackrose/notification/DailyDigestMailer.java, DigestSection.java (modüller bölüm katar) | Alıcının iş yeri kapsamıyla modül bölümleri (başlık, madde satırları, ekran yolu); konular NotificationTopic'te (filo hatırlatma, ödeme vadesi, onaylar vb.). | Alıcı tercihleri ve kapsamı; kullanıcı süzgeci yok. | E-posta gövdesi. | Sefer/gecikme bölümü yok (ek/07). Üretimde giden posta engeli çözülmeden çalışmaz (01 madde 6, DA-0 0.5). |
| Günlük ödeme/tahsilat raporu (MUI) | Ekran: /finance/reports (üst bölüm) — frontend/src/pages/finance/ReportsPage.tsx#DailySection. Uç: GET /api/v1/finance/reports/daily — finance/web/FinanceController.java (SettlementQueryService.daily) | İş yeri × para birimi toplamları (adet, tutar); satırlar: iş yeri, cari (personel carisi maskeli), yöntem (kredi kartı/senet ayrımı), açıklama, tutar, 'sonradan iptal' rozeti. | Ekran: tür (ödeme/tahsilat), tarih, iş yeri onay kutuları, aktif şirket. API ayrıca fon hesapları, para birimi, yöntem, sıralama alır. | Yok (MUI). | Tek gün. Sunucuda en çok 5.000 satır (422 RESULT_TOO_LARGE). |
| Yaşlandırma (MUI) | Ekran: /finance/reports (alt bölüm) — ReportsPage.tsx#AgingSection. Uç: GET /api/v1/finance/reports/aging — finance/web/FinanceReportController.java, finance/service/FinanceReportService.java#aging | Cari, 0–30, 31–60, 61–90, 90+ gün, toplam (para birimiyle). Konsolidede şirket kırılımlı FIFO. | Ekran: yön (müşteri/tedarikçi), tarih, aktif şirket. API ayrıca basis (TRANSACTION/DUE), accountId, subGroups, branchIds, excludeIntercompany alır (bunlar ZTO ekranında kullanılıyor). | Yok (MUI). | Sayfasız; sıralama ve sütun süzgeci yok. |
| Finans panosu ve ödeme planı ısı haritası (MUI) | Ekran: /finance (FinanceDashboardPage.tsx), /finance/plans (PlansPage.tsx ısı haritası bölümü). Uç: GET /api/v1/finance/dashboard, GET /api/v1/finance/payment-plans/heatmap (FinanceController) | Vadesi geçmiş / bugün / bu hafta plan toplamları (para birimi), onay bekleyen sayısı, yaklaşan planlar listesi; gün/ay ısı haritası. | Tarih (today), şirket; ısı haritasında from/to ve DAY/MONTH dönemi. | Yok. | Yalnız ödeme planı kayıtları; plan oluşmayan borçlar (araç gideri tedarikçi borcu, ZTO taşeron borcu, ZTO masraf, verilen çek/senet) görünmez (ek/05 7.17). |
| Araç maliyet raporu | Ekran: /fleet/reports — frontend/src/pages/fleet/FleetReportsPage.tsx. Uç: GET /api/v1/fleet/reports/vehicle-costs — fleet/service/FleetInsightService.java#vehicleCosts | Plaka, yakıt TL, genel masraf TL (araç bağlamlı ZTO masrafı, KDV hariç net), bakım, onarım, lastik, toplam TL, L/100 km, TL/km. | Başlangıç/bitiş (gider tarihi). LIMITED kapsam sunucuda uygulanır. | Yok. | İş yeri/araç türü/sahiplik süzgeci yok. Km yakıt alımlarının sayaç farkıdır (dönemde iki yakıt kaydı yoksa L/100 ve TL/km boş); depo-dolu varsayımı. Sefer üzerinden yazılan giderler (geçiş, harcırah, sınır) girmez; TL/L, yalnız-yakıt TL/km, sefer sayısı, gelir, sürücü kolonu yok. Yalnız gideri olan araçlar listelenir; sayfasız. |
| Araç yakıt tüketimi | Ekran: araç detayı — frontend/src/pages/fleet/VehiclesPage.tsx (fuel-consumption sorgusu). Uç: GET /api/v1/fleet/vehicles/{id}/fuel-consumption — FleetInsightService#fuelConsumption | Ortalama L/100 km; satır: tarih, km, litre, mesafe, L/100 km, anomali (ortalamanın %25 üstü). | Yok (araç sabit). | Yok. | Tüm zamanlar; tarih aralığı yok. Sürücü uygulamasından girilen yakıt hesaba girmez; aynı km'deki iki fişte ekranlar farklı sonuç verebilir (ek/01 1.5). |
| Belge hatırlatmaları ve uygunluk (filo) | Ekran: /fleet (FleetDashboardPage.tsx), /fleet/availability (AvailabilityPage). Uç: GET /api/v1/fleet/reminders?days, GET /api/v1/fleet/availability — FleetInsightService | Araç/sürücü belge bitişleri (geçmiş/yaklaşan); uygunluk listesi (tür, dönem, en az ton). | Gün eşiği; uygunlukta tür, from/to, minTon. | Yok. | Belge türü listesi kodda sabit; kasko, K belgesi, U-ETT, egzoz izlenmiyor (DA-1 1.7). |
| Sefer kâr listesi (Operasyon > Kâr) | Ekran: /operations/profit — frontend/src/pages/operations/ProfitPage.tsx. Uç: GET /api/v1/shipment/reports/profit (ve sefer detayı için GET /api/v1/shipment/shipments/{id}/profit) — shipment/service/TripFinanceService.java#profitBetween | Sefer no, müşteri, durum, gelir TL, gider TL, kâr TL, kâr %, faturalı mı. İptal hariç tüm seferler (faturasızlar dahil). | Başlangıç/bitiş (planned_pickup). LIMITED kapsam sunucuda. | Yok. | İş yeri, müşteri, araç süzgeci yok; sayfasız; toplam satırı yok. Faturasız seferde gelirin nasıl tahmin edildiği bu incelemede doğrulanamadı (01 belgesi 'tahmini kâr faturadan önce görünür' diyor). |
| Finans Raporları (ZTO) — genel bakış, liste, cari ekstre | Ekran: /zto-finans/finans-raporlari — frontend/src/zto/finans/pages/reports/FinanceReportPage.tsx (+ FinanceReportOverview.tsx, FinanceReportList.tsx, FinanceReportStatement.tsx, ZtoStatFilterCards.tsx, financeReportLogic.ts). Uç: GET /api/v1/finance/reports/ledger-summary, /ledger-accounts, /account-methods (FinanceReportController) ve GET /api/v1/finance/accounts/{id}/statement | Genel bakış: rapor türü × para birimi borcumuz, alacağımız, net, açık cari, 'Rapor dışı' satırı. Liste: kod, cari, şirket, grup, PB, devir, satış/alış, ceza, diğer borç, tahsilat/ödeme, iade, kalan, son tahsilat/ödeme tarihi ve tutarı, son hareket, pasif rozeti; görünen satırlardan özet kutucukları ve 'Toplamlar'. Ekstre: tarih, belge no, tür, açıklama, yöntem, iş yeri, borç, alacak, yürüyen bakiye; para birimi başına devir ve dönem toplamı; ödeme/tahsilat yöntem kırılımı. | Süzgeç çubuğu: hazır tarih aralıkları, başlangıç/bitiş, rapor türü (SALES, SUPPLIERS, MATERIAL, LABOR, OTHER, PERSONNEL), cari, para birimi, iş yeri grubu, iş yeri, şirket (konsolide). Liste kipinde ZTO kartlı hızlı süzgeç (ZtoStatFilterCards): cari, grup, para birimi, durum (bize borçlu/borçluyuz/kapalı), son tahsilat/ödeme yaşı (30 gün, 31–90, 90+, yok) — kart içi VEYA, kartlar arası VE, sayaçlı; cari araması (200 ms); başlığa tıklamalı sıralama. | İstemci Excel (exceljs, exportExcelWorkbook, çok sayfa: liste/ekstre/yöntemler) ve yazdır (window.print). | Ekstre en çok 2.000 × 30 = 60.000 satır çekilir. Para birimleri birbirine çevrilmez. Sütun başlığından açılan Excel tarzı değer süzgeci yok; hızlı süzgeç yalnız sabit 5 kart alanında. Personel türü izin ister. |
| Cari Hesap Raporları (ZTO) — Cari Yaşlandırma sekmesi | Ekran: /zto-finans/cari-raporlari?tab=aging — frontend/src/zto/finans/pages/reports/CustomerAccountReportPage.tsx#AgingPane. Uç: GET /api/v1/finance/reports/aging | Hesap kodu, hesap adı, telefon, güncel ve gün kovaları, toplam; yaşlandırma raporu başlığı. | Yön (alacaklarımız/borçlarımız), taban (işlem tarihi/vade tarihi), şirket, hesap grubu, rapor tarihi, cari. 'Raporu Getir' ile ilk istek. | İstemci Excel (exportExcel). | Sayfa açılışında yüklenmez. Sütun süzgeci yok. |
| Cari Hesap Raporları (ZTO) — Çek Vadesi ve Senet Vadesi sekmeleri | Ekran: /zto-finans/cari-raporlari?tab=checks/bills — CustomerAccountReportPage.tsx#InstrumentPane (customerAccountReportLogic.ts). Veri: çek/senet listesi kancası (12.3) | Vade kovaları (vadesi geçmiş, bu hafta, bu ay, ileri tarih), özet kartları (toplam tutar, bu hafta vadesi gelen, vadesi geçen), satırlar: vade tarihi, cari, tutar, durum vb. | Başlangıç/bitiş, durum, cari, şirket. | İstemci Excel. | En çok 5.000 kayıt çekilir ('İlk 5000 kayıt gösteriliyor' uyarısı). |
| Cari Hesap Raporları (ZTO) — Ödeme Performansı sekmesi | Ekran: /zto-finans/cari-raporlari?tab=performance — CustomerAccountReportPage.tsx#PerformancePane. Uç: GET /api/v1/finance/reports/account-performance — FinanceReportService#accountPerformance | Cari kod/ad, grup, para birimi, ödeme ve tahsilat adet/tutar, ortalama gecikme günü (eşleşme başına), geç/zamanında/eşleşmesiz adet, puan. | Başlangıç/bitiş (zorunlu, ≤5 yıl), cari, hesap grubu, şirket; API'de iş yeri. | İstemci Excel. | Gecikme yalnız fatura eşleşmesi (allocation) olan kayıtlarda ölçülür; eşleşmesiz kayıt ayrı sayılır. |
| Cari Hesap Raporları (ZTO) — Döviz Pozisyonu sekmesi | Ekran: /zto-finans/cari-raporlari?tab=position — CustomerAccountReportPage.tsx#PositionPane. Uç: GET /api/v1/finance/reports/currency-position | Para birimi, (şirket kırılımında şirket), banka+kasa, alacak, borç, net. | Şirket; byCompany. | Yok (bu sekmede Excel çağrısı yok). | Anlık; tarih seçilemez. LIMITED kullanıcıya kendi kapsamında açık (MUI karşılığı kapalı). |
| Finansal Varlıklar & Bilanço (ZTO) | Ekran: /zto-finans/bilanco — frontend/src/zto/finans/pages/reports/BalanceSheetPage.tsx. Uç: GET /api/v1/finance/reports/balance-sheet — FinanceReportService#balanceSheet | Genel aktif/pasif/net TL (şirket düzeyi brüt), şirket özetleri, iş yeri kartları (para birimi blokları: borç, ödeme, alacak, tahsilat, banka, kasa, alınan/verilen çek ve senet adet-tutar, cari alacak/borç, KMH, kur farkı düzeltmesi, net, TL karşılıkları), iş yeri cari satırları (personel maskeli), grup şirketi bakiyeleri, kullanılan ve eksik kurlar. | Şirket, tarih (asOf); API'de iş yeri. | Yok (yalnız tarayıcı yazdırma; Excel çağrısı yok). | Stok ve iş yerleri arası ticari borç kartları yok; kredi/mevduat modülü yok (creditDepositPending). Kur asOf tarihinin tek kuru. |
| Nakit Akış Projeksiyonu (ZTO) | Ekran: /zto-finans/nakit-akis — frontend/src/zto/finans/pages/reports/CashFlowPage.tsx (ZtoRcpTable). Uç: GET /api/v1/finance/reports/cash-flow — FinanceReportService#cashFlow | Hafta, başlangıç–bitiş, vadeli cari alacak (FIFO açık kalan), alınan çekler, verilen çekler, senet (bilgi, net'e girmez), net, kümülatif. | Şirket, para birimi (boş = TL karşılığı); API weeks 1–26 (ekran 8 hafta). Tabloda 'sayfada göster' + metin araması. | Yok. | Borç vadeleri (payableDue) yalnız API'de, ekranda ve net'te yok; ödeme planları dışarıda (planExcluded). Maaş, kredi, açılış nakdi yok; kümülatif sıfırdan başlar (ek/05 7.18). |
| Kur Farkı Raporu (ZTO) | Ekran: /zto-finans/kur-farki-raporu — frontend/src/zto/finans/pages/reports/FxDifferenceReportPage.tsx. Uç: GET /api/v1/finance/reports/fx-differences, kesim POST /api/v1/finance/fx-differences — FxDifferenceService | Dövizli cari kaynak hareketleri; işlem kuru, güncel kur, TL (güncel), fark, kazanç/kayıp, kesim durumu; satırdan elle onaylı 'Kes' belgesi. | Şirket, cari, para birimi, kesim durumu (tümü/açık/kesilmiş), değerleme tarihi; API'de from/to ve iş yeri. 'Güncel Kurları Getir' TCMB yenilemesi. | Yok. | Sayfa başına en çok 2.000 satır. Kurlar istenmeden fark sütunları boş. |
| Hızlı Bakiye Özeti (ZTO hazine modalı) | Ekran: ZTO menüsünden açılan modal — frontend/src/zto/finans/TreasuryModal.tsx. Uç: GET /api/v1/finance/reports/treasury — FinanceReportService#treasury | Banka ve kasa hesapları (iş yeri, IBAN, bakiye, 30 gün giriş/çıkış, çek/senet adedi), bekleyen çek ve senetler (vade, kalan gün), para birimi kartları, TL toplamları, son 30 gün günlük giriş/çıkış grafiği, önümüzdeki 6 ay vade dağılımı. | Şirket; API'de iş yeri. | İstemci Excel (çok sayfalı çalışma kitabı). | Kredi/mevduat yok; anlık. |
| Günlük Ödeme / Tahsilat Raporu (ZTO) | Ekran: /zto-finans/odemeler/gunluk-rapor ve /zto-finans/tahsilatlar/gunluk-rapor — frontend/src/zto/finans/pages/settlements/DailySettlementReportPage.tsx (dailyReportLogic.ts). Uç: GET /api/v1/finance/reports/daily | Gruplu/düz görünüm, özet kartları, fon bakiyeleri, banka/kasaya yansıyan çek hareketleri, toplamlar, 'sonradan iptal' rozeti. | Rapor tarihi, iş yeri çoklu seçim, fon hesapları, para birimi, yöntem, sıralama (URL'de saklanır); rapor içi arama. | Yazdır (window.print). Excel yok. | Tek gün; en çok 5.000 satır. |
| FIFO Faaliyet Raporu (banka/kasa) | Ekran: /zto-finans-yazdir/faaliyet-raporu/:id (kabuksuz) — frontend/src/zto/finans/pages/fundTransactions/FundActivityReportPage.tsx. Uç: GET /api/v1/finance/funds/{id}/activity-report — FundController | Hesabın giriş/çıkış hareketlerinin FIFO eşleştirmesi (sunucuda), tablolar. | Hesap, başlangıç/bitiş. | CSV indirme (downloadBlob) ve yazdır. | Aralık ≤ 366 gün, hareket ≤ 10.000. |
| Banka / kasa hareketleri listesi ve ekstreleri (ZTO) | Ekran: /zto-finans/banka-hareketleri, /zto-finans/kasa-hareketleri (FundTransactionsPage.tsx); yazdır /zto-finans-yazdir/banka-ekstre/:id, kasa-ekstre/:id (FundExtractPage.tsx). Uç: GET /api/v1/finance/funds/transactions, /funds/transactions/export, /funds/summary (FundController); GET /api/v1/finance/funds/{id}/statement (FinanceController) | Hareket satırları (tarih, hesap, yön, muhasebe türü, tutar, açıklama, cari vb.), şirket × tür × hesap türü × PB özet kartları; ekstrede yürüyen bakiye. | Şirket, tür, hesap(lar), iş yeri(leri), hesap türü, yön, muhasebe türü, para birimi, from/to, metin araması, sıralama. | CSV (aynı süzgeçle sayfasız, en çok 10.000 satır; 422 RESULT_TOO_LARGE); ekstrede yazdır. | Kasa/hesap bazlı alt toplam ve PDF yok (DA-11 11.12). |
| Cari Hesap Ekstresi (yazdırma sayfası) | Ekran: /zto-finans-yazdir/cari-ekstre/:id — frontend/src/zto/finans/pages/transactions/AccountStatementPage.tsx. Uç: GET /api/v1/finance/accounts/{id}/statement | Para birimi başına devir, hareketler, yürüyen bakiye; şirket adı/logosu başlıkta. | Para birimi, from/to, şirket, iş yeri, tarih tabanı (işlem/belge tarihi). | Yazdır. | Sunucu sayfa boyutu üst sınırlı (AccountService.STATEMENT_PAGE_MAX); ekstrede sefer satırı yok, sefer no yalnız açıklamada (ek/02). |
| Detaylı Çek Raporu | Ekran: /zto-finans-yazdir/cek-raporu — frontend/src/zto/finans/pages/instruments/CheckDetailedReportPage.tsx (checkReportLogic.ts). Veri: çek listesi (istemci kipi) | Kendi çeklerimizin vade aralığına göre gruplu listesi; iş yeri/banka/para birimi özet kartları; aç-kapa grup başlıkları. | Vade aralığı, iş yeri, banka, para birimi, sıralama (istemcide). | Yazdır. | Yalnız kendi çekimiz, iptal hariç; özet kartları ilk 10 öğe. |
| Döviz Bozum & Tahsilat İzlenebilirliği | Ekran: /zto-finans/transfer-merkezi/doviz-bozum-raporu — frontend/src/zto/finans/pages/transferCenter/ExchangeBreakReportPage.tsx. Uç: GET /api/v1/finance/funds/transfers/fx-report (+ /funds/transfers/summary) — FundTransferController | Döviz bozumları ve beslendikleri tahsilatlar tablosu, kaynak rozetleri, istatistik kartları. | Şirket, from/to; tablo içi arama ve sayfalama. | Yazdır. | Aralık ≤ 366 gün; SVG ağaç (grafik) görünümü pasif (12.2b). |
| ZTO finans listeleri (dışa aktarımlı) | Ekran: /zto-finans/odemeler, /tahsilatlar (SettlementListPage.tsx), /cekler (ChecksPage.tsx), /senetler (BillsPage.tsx), /cekler/kocanlar (CheckBooksPage.tsx), /cari-hareketler (AllTransactionsPage.tsx), cari hareketleri (TransactionTables.tsx) | İşlem listeleri; ZtoDataTable (DataTables karşılığı) ile global arama, başlık sıralaması, sayfalama. | Ekran başına üst süzgeçler + tek kutulu global arama; cari kartlarında hızlı süzgeçler (accountsListLogic.ts QuickFilters). | Ödeme/tahsilat, çek, senet, koçan: istemci Excel düğmesi. Cari hareketlerde dışa aktarım düğmesi yok. | ZtoDataTable'da sütun başına süzgeç yok (yalnız global arama); ZtoStatFilterCards yalnız Finans Raporları listesinde kullanılıyor. |
| Sevk Nakliye Masrafları (taşeron gideri) | Ekran: /zto-finans/sevk-nakliye-masraflari ve /firma/:accountId — frontend/src/zto/finans/pages/subcontract/SubcontractCostsPage.tsx, SubcontractCarrierDetailPage.tsx. Uç: GET /api/v1/shipment/subcontract-costs/summary, /subcontract-costs — ShipmentController | Taşeron firma bazlı özet ve firma detayında sefer/etap taşeron bedelleri. | Gün (varsayılan sabit), şirket, iş yeri. | ZtoDataTable düğmeleri: kopyala, Excel, PDF, yazdır. | Tarih aralığı yerine 'son N gün'. |
| Genel Masraflar — kalem özeti, takvim, kalem faturaları | Ekran: /zto-finans/genel-masraflar, /genel-masraflar/takvim, /genel-masraflar/kalem/:itemId — frontend/src/zto/finans/pages/expenses/GeneralExpensesPage.tsx, ExpenseItemInvoicesPage.tsx. Uç: GET /api/v1/finance/expenses/summary, /expenses/calendar, /expenses — FinanceController | Masraf kalemi bazlı tutar özeti (para birimi), aylık takvim, kalem altındaki kayıtlar. | Tarih, şirket, iş yeri, kalem, para birimi; takvimde yıl/ay. | ZtoDataTable düğmeleri: kopyala, Excel, PDF, yazdır. | Genel masraf listesinde araç süzgeci yok (ek/01 1.9); ceza/sigorta yalnız kalem olarak, ihlal verisi yok. |
| Depo stok bakiyesi ve stok hareketleri | Ekran: /warehouse (StockPage.tsx), /warehouse/movements (MovementsPage.tsx). Uç: GET /api/v1/warehouse/balances, GET /api/v1/warehouse/movements — warehouse/web/WarehouseController.java | Bakiye: sahip cari, SKU/ürün, raf, lot, son kullanma, gümrük durumu, miktar. Hareket: tarih, tür, sahip, SKU, raf, lot, miktar, referans, oluşturan. | Bakiye: depo, cari, son kullanma tarihine kadar; hareket: depo, cari, ürün. Sunucu sayfalı. | Yok. | Müşteri malı içindir; firma stoğu (yedek parça, lastik) için kullanılamaz (DA-7 7.19). Dönem giren/çıkan/kalan raporu yok. |
| Gümrük transit listesi | Ekran: /customs/transits — frontend/src/pages/customs/TransitsPage.tsx. Uç: GET /api/v1/customs/transits — customs/web/CustomsController.java | Tür, belge no, sefer, güzergâh, teminat, son tarih, durum. | Yok. | Yok. | Süre/teminat uyarısı yok (DA-5 5.9). |
| CRM panosu | Ekran: /crm (index) — frontend/src/pages/crm/CrmDashboardPage.tsx. Uç: GET /api/v1/crm/dashboard?today — crm/web/CrmController.java | Fırsat hunisi, kazanma oranı %, sorumlu bazında performans, yaklaşan aktiviteler. | Tarih (today). | Yok. | Dönem seçimi yok; teklif→sefer dönüşüm oranı yok (dönüşüm eylemi yok, DA-1 1.5). |

### Raporlar için tutulmayan veri

Ortak altyapı sınırları (rapor planını doğrudan etkiler):
- Sunucu dışa aktarımı yalnız 4 raporda (PROFITABILITY, DRIVERS, POSITION, FORECAST; ReportDtos.ExportReport). Diğer MUI raporlarında Excel/PDF yok; logolu PDF başlığı yok → DA-7 7.10, DA-13 13.2, 13.8.
- MUI DataTable (pages/finance/common.tsx) yalnız rows/columns/pagination alır: sıralama, sütun süzgeci ve alt toplam satırı yok. ZTO tarafında ZtoDataTable global arama ve sıralama yapar, sütun başına süzgeç yapmaz; kartlı hızlı süzgeç (ZtoStatFilterCards) yalnız Finans Raporları listesinde var. "Excel tarzı sütun süzgeci" bugün hiçbir tabloda yok → DA-R, DA-T (tablo bileşeni), DA-13 13.8.
- Rapor uçları zaman serisi döndürmüyor (yalnız haftalık nakit öngörüsü); MUI'de grafik yok → DA-7 7.18 (ek/04 6.13).

Sistemde tutulmayan ya da raporlanamayan veri:
1. Gerçekleşen km: etapta başlangıç/bitiş sayacı yok; sefer km'si planlanan mesafe ve boş kalabilir; araç kartından km girilemez, km geçmişi ayrı kayıt değil (yalnız gider satırındaki odometer_km); GPS'ten km türetilmiyor → DA-2 2.2, DA-5 5.8, DA-10 10.9 (ek/01 1.6, ek/02 2.4).
2. Boş km, boş dönüş, atıl km; seferi olmayan hareket (servise gidiş, boş dönüş) hiç kaydedilmiyor → DA-7 7.11, 7.16.
3. Bekleme süresi ve eksiksiz/hasarlı teslim: tutulmuyor (ReportDtos.KpiReport yorumu); teslimde hasarlı/eksik işareti yok (ek/07) → DA-7 7.11; teslim işareti için 02'de ayrı satır doğrulanamadı.
4. Gerçek kalkış/varış zamanı etapta yok; gecikme süresi yok (yalnız zamanında/değil, POD'a göre); ETA ve varış koordinatı yok (çıkış/varış VARCHAR serbest metin) → DA-5 5.5, 5.6; DA-1 1.17, 1.18.
5. Ceza (ihlal tarihi/yeri/türü, araç+sürücü+sefer birlikte), hasar/kaza, arıza olayı, müşteri şikâyeti: yapısal kayıt yok; ceza yalnız genel masraf kalemi ya da cari belgesi → DA-7 7.8, DA-4 4.7.
6. Yakıtın sürücüye atfı: vehicle_expense.driver_id yok; sürücü uygulamasından girilen yakıtta litre/km yok; trip_cost.leg_id sürücü/yakıt/geçiş giderlerinde boş; sefer başına litre hiçbir DTO'da yok; kapanmış sefere yakıt/geçiş bağlanamaz → DA-7 7.3, 7.7; DA-10 10.14.
7. Kalıcı araç–sürücü ve çekici–dorse eşlemesi yok (sefer dışı yakıt/masraf/zimmet sürücüye atfedilemez) → DA-2 2.1.
8. Sefer listesinde araç/sürücü alanı yok; araç tipi/kasa/kapasite alanları eksik → DA-2 2.5, 2.7; DA-1 1.14.
9. Sürücü ücreti: sabit maaş, sefer primi kuralı, harcırah tarifesi, avans türü (sefer/maaş) ve sürücünün tüzel kişisi tutulmuyor; ödenen ücret raporlanamaz → DA-9 9.1–9.4, 9.8; maaş performansı raporu DA-9 9.5.
10. Öz filo kârına sürücü maaşı/SGK, bakım payı, amortisman, sigorta/MTV/muayene, kredi-leasing taksiti girmiyor; kredi/leasing modülü yok → DA-9 9.6, DA-7 7.15, DA-11 11.6.
11. Kırılımlı kârlılık yalnız faturalı seferi sayar; dorse kırılımı yok; tonaj kolonu ve yükleme/teslim noktası kırılımı yok; gider türü kırılımı ve net/KDV ayrımı yok → DA-1 1.6, 1.20, 1.27, 1.18.
12. Güzergâh ve il/ilçe yapısal değil (serbest metin, yazım duyarlı gruplanır) → DA-1 1.15, 1.17, 1.18.
13. Sefer düzeltmesi yok (fiyat/müşteri/tarih); bekleme ücreti, ek durak gibi sonradan oluşan farklar gelire yansımıyor; tek sefer = tek fatura → DA-1 1.1, 1.11, 1.23.
14. Geçiş ücreti seferi yoksa yazılamaz; aynı fatura araç gideri ve genel masraf olarak çift sayılabilir → DA-1 1.13, DA-11 11.8.
15. Bakım planı, servis geçmişi, lastik envanteri, firma stoğu (yedek parça/sarf), poliçe ve MTV ayrıntısı yok → DA-7 7.9, 7.13, 7.14, 7.19.
16. Araç dökümü ve şoför dökümü (tek kronolojik liste) uçları yok; masraf üç modelde dağınık (vehicle_expense, expense, trip_cost) → DA-7 7.1, 7.2, 7.5, 7.6.
17. Nakit: iki ayrı öngörü (MUI forecast, ZTO cash-flow) birleşmiyor; maaş, kredi, plansız tedarikçi borcu (yakıt/bakım araç giderleri, taşeron, harcırah), açılış nakdi ve teslim edilip faturalanmamış sefer geliri hiçbirinde yok → DA-11 11.4.
18. Zimmet verisi yok → DA-8 (8.5 liste/tutanak çıktısı).
19. Kasa/hesap bazlı alt toplamlı hareket raporu ve PDF yok → DA-11 11.12. Cari mutabakat formu yok → DA-11 11.11. Müşteri sefer icmali/mutabakat PDF'i yok → DA-1 1.24.
20. Rakip kaynaklı rapor talepleri için veri/uç yok: birleşik araç kârlılık raporu (gider türü kolonları), rota-yük listesi, gönderici/alıcı bazlı tonaj, sürücü kırılımlı kârlılık, akaryakıt alım raporu (istasyon), tedarikçi ekstresinde plaka → DA-7 7.15, 7.17.
21. Performans puanı için gerekli ceza, hasar, gerçekleşen km, gecikme süresi, hız ihlali (vehicle_position.speed_kmh saklanıyor ama işlenmiyor) yok → DA-4 4.5–4.7.

Doğrulanamadı: Sefer kâr listesinde (/shipment/reports/profit) faturasız seferin gelirinin nasıl hesaplandığı; FinanceReportService currency-position SQL'inin çek/senedi kapsayıp kapsamadığı; ekranların tarayıcıdaki gerçek davranışı (yalnız kod okundu).

## 3. Sektör rapor kataloğu

**Kaynaklar:**
- docs/devreye-alma/ek/10_filojistik_ozellikleri.md (FJ: Filojistik F01–F95; F77–F83 rapor listesi)
- docs/devreye-alma/02_DEVREYE_ALMA_FAZLARI.md (DA-R, 1.27, 7.15, 7.17, 9.5, 11.12, 13.8)
- https://blog.blueinktech.com/blog/the-trucking-kpis-every-growing-fleet-should-be-tracking (boş km %, km başı maliyet, operating ratio; arama özeti)
- https://www.freightwaves.com/news/the-kpi-breakdown-every-dispatcher-should-know (RPM, deadhead %, on-time %, dwell, loaded utilization, turn time, haftalık araç başı gelir; sayfa okundu)
- https://www.freightwaves.com/news/what-every-owner-op-should-know-about-kpis (başabaş navlun; arama özeti)
- https://www.sage.com/en-us/blog/trucking-kpis/ (gelir/maliyet per mile birlikte okunur; arama özeti)
- https://www.mcleodsoftware.com/mcleod-iq-truckload-carriers/ (on-time %, cost per load, RPM, driver utilization, empty mile %, claims ratio, DSO; arama özeti)
- https://help.portpro.io/support/solutions/articles/154000231081-carrier-solution-reports (Load Master: müşteri/güzergâh geliri, yük bazlı kârlılık; arama özeti)
- https://pcssoft.com/products/tms/carrier/reporting-analytics (yük, araç, sürücü bazlı kârlılık; arama özeti)
- https://www.webfleet.com/en_ae/webfleet/products/webfleet/reporting (trip, yakıt tüketim referans/eşik, bakım, sipariş zamanında/gecikmeli, çalışma saati istisna raporu; sayfa okundu)
- https://verizonconnect.com/features/fleet-dashboards-reports (Utilization, Fuel Efficiency, Harsh Driving, Daily/Detailed; sayfa okundu)
- https://www.geotab.com/blog/fleet-management-reporting/ (Driver Safety Scorecard, yakıt, rölanti; arama özeti)
- https://www.arvento.com/help/help.pdf (Rölanti Süreleri, Hız Aşım Raporu, Mesafe Bilgileri, Dorse Takip Bilgileri, Canbus/OBD; PDF metni kısmen çıkarılabildi, Türkçe karakterli başlıkların çoğu okunamadı)
- https://mobiliz.com.tr/wp-content/uploads/2024/09/mobiliz-fleethings-tr-1.pdf (Sürücümetre skor, CANbus yakıt/depo seviyesi, bakım-kaza-ceza-vergi; arama özeti)
- https://heavyvehicleinspection.com/article/fleet-maintenance-kpis ve https://oxmaint.com/industries/fleet-management/fleet-maintenance-kpis-essential-metrics-fleet-managers (PM uyumu, MTBF, MTTR, downtime, planlı/plansız; lastik km başı maliyet, diş derinliği; arama özeti)
- https://www.fleetx.io/tyre-management (lastik envanter/pozisyon; arama özeti)
- https://us.fitgap.com/stack-guides/creating-lane-level-carrier-scorecards-to-pick-the-right-partners ve https://www.supplychainbrain.com/blogs/1-think-tank/post/44057-building-a-carrier-scorecard-that-actually-changes-behavior (taşıyıcı karnesi: teklif kabul, OT yükleme/teslim, hasar oranı, fatura doğruluğu, ağırlıklandırma; arama özeti)
- https://und.org.tr/files/2024/08/tehlikeli-madde-tasimaciligi-yapan-firmalarin-u-etds-bildirim-zorunlulugu-hakkinda-bilgilendirme.pdf (tehlikeli madde U-ETDS zorunluluğu 01.01.2024; arama özeti)
- https://uetds.uab.gov.tr/uploads/pages/teknik-dokuman/uetds-esya-tasimaciligi-kurum-entegrasyonu-teknik-tasarim-dokumani-v3-6.pdf (erişilemedi: ECONNREFUSED; alanlar doğrulanamadı)
- https://faturaport.com/blog/vergi/nakliye-tevkifat-siniri-2026-guncel-tutar-hesaplama-ve-uygulama-rehberi ve https://kobitime.com/nakliye-tevkifat-orani-ve-tevkifat-kodu-2026/ (yük taşımacılığı 2/10, 2026 sınırı 12.000 TL KDV dahil; ikincil kaynak)
- https://csgb.gov.tr/cgm/tr/haberler/27-07-2021/ (sürücü günlük 9 saat, haftada iki kez 10 saat; arama özeti)
- https://www.ela.europa.eu/sites/default/files/2026-08/Driving%20light%20commercial%20vehicles_TR.pdf (AB haftalık 56 saat; TR'de geçerliliği doğrulanamadı)
- https://www.hesapkurdu.com/tasit-kredisi/rehber/gecis-ihlali (HGS ihlalli geçiş 15 gün cezasız ödeme; ceza katı kaynaklar arasında çelişkili)
- https://www.hesapkurdu.com/tasit-kredisi/rehber/arac-muayenesi (ticari kamyon/çekici yıllık muayene; ikincil kaynak)
- https://gib.gov.tr/sites/default/files/fileadmin/beyannamerehberi/2025/2025_MTV_TPC.pdf (MTV; taksit dönemleri aramada doğrulanamadı)
- https://www.teltonika-gps.com/tr/use-cases/logistics-and-delivery-services/digital-tachograph-monitoring (takograf uzaktan izleme; arama özeti)

### 0. Ortak rapor altyapısı (her rapora uygulanır)

**Ortak süzgeç, kolon ve çıktı seti** — Tüm raporların aynı davranması; aşağıdaki raporlarda 'Ortak süzgeç' bu seti anlatır. Kullanıcı: herkes.
- Kolonlar: Kolon göster/gizle, sürükle-sırala, sabitle; satır gruplama ve grup alt toplamı; genel toplam; tutar kolonlarında belge dövizi + TL karşılığı; satırdan kaynak belgeye (sefer, fatura, araç, cari) geçiş.
- Süzgeçler: Şirket (çoklu), şube, iş yeri; tarih aralığı (bugün/hafta/ay/çeyrek/yıl/özel) ve hangi tarihe göre (belge/yükleme/teslim/vade); para birimi. Her kolon başlığında Excel tarzı hızlı süzgeç: değer listesi + arama kutusu, metin (içerir/başlar/eşittir/boş), sayı ve tarih (arasında, büyük/küçük), çoklu kolon birlikte. Kayıtlı görünüm (süzgeç+kolon+sıralama) kullanıcı/rol bazında. Mali veri izni yoksa fiyat/maliyet/kâr kolonları sunucuda gizli (DA 1.25).
- Göstergeler: Yok (altyapı). Alt toplamlar: adet, tonaj, km, tutar, ortalama.
- Kaynak: FJ F82 (filtre, çoklu sıralama, alt toplam, Excel/PDF/yazdır, logolu çıktı), F87; ürün sahibi kararı (ZTO Fabrika süzgeç yapısı); Geotab özel rapor süzgeçleri

### 1. Yönetim özeti

**Yönetim KPI panosu (aylık/haftalık)** — Patron ve genel müdür: işletme bu ay para kazandı mı, filo verimli mi, nakit nerede. Şirket kırılımlı ve konsolide.
- Kolonlar: KPI adı, bu dönem, önceki dönem, geçen yıl aynı dönem, hedef, fark %, 13 dönemlik mini trend; şirket 1/2/3 ve toplam kolonları.
- Süzgeçler: Ortak süzgeç; dönem tipi (hafta/ay); öz filo / taşeron / tümü; yurt içi / uluslararası.
- Göstergeler: Ciro; brüt kâr ve marj %; operating ratio = işletme gideri / gelir; km başı gelir (yüklü km ve tüm km ayrı); km başı maliyet; boş km % = boş km / toplam km; araç başı haftalık/aylık gelir; filo kullanım %; zamanında teslim %; DSO; vadesi geçmiş alacak; nakit + banka bakiyesi.
- Kaynak: BlueInk (operating ratio, boş km, km maliyeti), FreightWaves (RPM, araç başı haftalık gelir, loaded utilization), McLeod (on-time, DSO), FJ F83 (toplam sefer, doluluk %, net kâr %, aylık K/Z grafiği)

**Şirket karşılaştırmalı yönetim gelir tablosu** — Hangi tüzel kişi, hangi faaliyet kolu kâr ediyor; şirketler arası hizmet faturaları ayıklanmış konsolide sonuç. Kullanıcı: yönetim, mali işler.
- Kolonlar: Satır: gelir türleri (öz filo navlun, taşeron navlun, bekleme/ek hizmet, depolama, diğer), gider kalemleri (yakıt, sürücü ücret+SGK, harcırah, otoyol/köprü, bakım-onarım, lastik, sigorta-kasko, MTV-muayene, kira/leasing/amortisman, taşeron bedeli, komisyon, genel gider), brüt kâr, faaliyet kârı. Kolon: şirket 1..3, şirketler arası eliminasyon, konsolide, önceki dönem, fark %.
- Süzgeçler: Ortak süzgeç; eliminasyon açık/kapalı; masraf merkezi; aylık dağıtılmış giderler dahil/hariç.
- Göstergeler: Brüt marj %, faaliyet marjı %, gider kalemi / ciro %, gider kalemi / km.
- Kaynak: FJ F22 (sefer gideri / genel gider ayrımı), F62 (gider kolonları, aylık maliyete dağıtım); Sage (gelir-maliyet birlikte okunur). Şirketler arası eliminasyon: kaynakta görülmedi, çok şirketli yapı gereği.

**Başabaş ve sabit/değişken maliyet raporu** — Bir aracın ayda kaç km yüklü gitmesi ve km başı en az hangi navlunla çalışması gerektiği; fiyat teklifinde taban. Kullanıcı: yönetim, satış.
- Kolonlar: Araç / araç tipi, aylık sabit gider (sigorta, kasko, MTV, muayene, finansman, sürücü sabit ücreti, takip cihazı), km başı değişken gider (yakıt, lastik, bakım, otoyol ortalaması), fiili km, fiili yüklü km, başabaş km, başabaş navlun/km, fiili navlun/km, fark.
- Süzgeçler: Ortak süzgeç; araç tipi (çekici, kamyon, kamyonet), model yılı aralığı, sahiplik (öz/leasing/kiralık).
- Göstergeler: Başabaş navlun = (dönem sabit + değişken gider) / yüklü km; güvenlik marjı % = (fiili − başabaş) / fiili.
- Kaynak: FreightWaves (break-even rate = haftalık sabit+değişken / yüklü mil), World Insurance (cost/revenue per mile, break-even; arama özeti)

**İstisna (uyarı) özeti** — Sabah toplantısı listesi: hemen müdahale gereken kayıtlar tek ekranda. Kullanıcı: yönetim, operasyon şefi, muhasebe şefi.
- Kolonlar: Uyarı türü, kayıt (sefer/araç/sürücü/cari), şirket, eşik, gerçekleşen, kaç gündür açık, sorumlu kullanıcı.
- Süzgeçler: Ortak süzgeç; uyarı türü; önem; sorumlu.
- Göstergeler: Uyarı türlerine göre açık adet: zararına sefer, teslim edildiği hâlde faturalanmamış sefer, süresi dolan/dolacak belge, vadesi 90+ gün geçmiş alacak, L/100 km sapması eşik üstü, HGS ihlalli geçiş son ödeme günü yaklaşan, U-ETDS bildirimi eksik sefer.
- Kaynak: Webfleet (eşik aşımı vurgusu), FJ F59 (x gün kaldı / süresi doldu), F27; diğer satırlar bu katalogdaki raporlardan türetildi

### 2. Sefer ve operasyon

**Sefer dökümü (ana sefer tablosu)** — Tüm seferlerin tek tabloda süzülüp dökülmesi; diğer sefer raporlarının kaynağı. Kullanıcı: operasyon, muhasebe, yönetim.
- Kolonlar: Sefer no, şirket, şube, durum, sipariş/plan tarihi, yükleme plan/fiili, teslim plan/fiili, araç, dorse, sürücü, öz/taşeron, taşeron firma, müşteri (borçlu cari), gönderen, alıcı, çıkış il/ilçe, varış il/ilçe, durak sayısı, ürün, tonaj/adet/palet/desi, yüklü km, boş km, navlun, ek ücretler, para birimi/kur, fatura no ve durumu, e-irsaliye no, U-ETDS durumu, belge sayısı, direkt maliyet, marj, notlar.
- Süzgeçler: Ortak süzgeç; durum (açık/planlandı/yolda/tamamlandı/iptal); yurt içi/yurt dışı; araç, dorse, sürücü, müşteri, gönderen, alıcı, çıkış/varış ili, ürün; faturalı/faturasız; belge eksik; taşıma modeli.
- Göstergeler: Sefer sayısı, toplam tonaj, toplam km, toplam navlun, ortalama marj %.
- Kaynak: FJ F11 (sefer listesi, durum sekmeleri, satır içi muhasebe), F77 (Sefer Emirleri Listesi, Detaylı Taşıma Dökümü, Araç/Şoför Bazlı Nakliye Dökümü)

**Sefer kârlılık (sefer bazlı K/Z)** — Her seferin para kazandırıp kazandırmadığı; zararına sefer ve neden. Kullanıcı: operasyon şefi, yönetim.
- Kolonlar: Sefer no, tarih, müşteri, güzergâh, araç, sürücü, öz/taşeron; gelir (navlun, ek ücret, bekleme); direkt gider (yakıt payı, otoyol/köprü, harcırah, sürücü sefer primi, taşeron bedeli, komisyon, ceza, diğer); katkı payı; araç sabit gider payı (km'ye göre dağıtılmış); tam maliyetli kâr; marj %; km başı kâr.
- Süzgeçler: Ortak süzgeç; marj aralığı (ör. <0); müşteri, güzergâh, araç, sürücü, taşeron; yakıt payı yöntemi (fiş eşleşmesi / L/100 km × km).
- Göstergeler: Katkı payı marjı %, tam maliyetli marj %, zararına sefer adedi ve oranı, km başı kâr.
- Kaynak: FJ F23 (sefer bazlı kâr-zarar), F07 (öz mal / piyasa marj görünümü); PortPro (yük bazlı kârlılık), PCS (yük/araç/sürücü bazlı kârlılık)

**Güzergâh (lane) analizi** — Hangi il→il hattı kârlı, hangi hatta fiyat düşük ya da dönüş yükü bulunamıyor. Kullanıcı: satış, yönetim.
- Kolonlar: Çıkış ili → varış ili (isteğe bağlı ilçe/yükleme noktası), sefer sayısı, tonaj, ortalama navlun, ton başı ve km başı navlun, ortalama maliyet, ortalama marj %, ortalama transit süre, zamanında teslim %, dönüş yükü bulma oranı, öz filo / taşeron payı.
- Süzgeçler: Ortak süzgeç; çıkış/varış ili ve bölge; müşteri; araç tipi; yükleme/teslim noktası (fabrika/tesis).
- Göstergeler: Hat başı marj %, km başı navlun, dönüş yükü oranı, transit süre.
- Kaynak: FJ F53 (fabrika/tesis ve rota bazlı ciro, tonaj, K/Z), F77 (Rota-Yük Listesi, Rota ve Muhasebe); PortPro Load Master (şehir bazlı güzergâh geliri); FitGap (güzergâh düzeyinde karne)

**Boş km ve dönüş yükü raporu** — Boş giden kilometre ve maliyeti; dönüş yükü planlamasının başarısı. Kullanıcı: operasyon, yönetim.
- Kolonlar: Araç, sürücü, dönem toplam km, yüklü km, boş km, boş km %, boş dönen sefer sayısı, yük alarak dönen sefer sayısı, boş km maliyeti (boş km × km başı değişken maliyet), en çok boş dönülen varış ili.
- Süzgeçler: Ortak süzgeç; araç, araç tipi, sürücü, varış bölgesi; yurt içi/dışı.
- Göstergeler: Boş km % (kaynaklarda hedef %12–15 altı; ABD verisi, TR için doğrulanamadı), boş km maliyeti, dönüş yükü bulma oranı.
- Kaynak: FJ F08 (boş döndü / yük alarak döndü, atıl km maliyeti); BlueInk ve FreightWaves (deadhead % formülü ve eşiği)

**Zamanında yükleme ve teslim (OTIF)** — Söz verilen saatte yüklüyor ve teslim ediyor muyuz; gecikmenin kaynağı kim. Kullanıcı: operasyon, müşteri temsilcisi.
- Kolonlar: Sefer/durak, müşteri, yükleme plan/fiili, teslim plan/fiili, gecikme dakika, tolerans içinde mi, gecikme nedeni kodu, sorumlu (müşteri/biz/taşeron/trafik-gümrük), eksik/hasarlı teslim, teslim belgesi (POD) yüklendi mi.
- Süzgeçler: Ortak süzgeç; müşteri, güzergâh, araç, sürücü, taşeron; gecikme nedeni; tolerans dakikası (ayar); durak bazlı / sefer bazlı.
- Göstergeler: Zamanında yükleme %, zamanında teslim %, OTIF % (zamanında ve eksiksiz), ortalama gecikme, gecikme nedeni dağılımı.
- Kaynak: Webfleet Order overview (zamanında/gecikmeli, gecikme eşiği), McLeod (on-time %), FreightWaves (on-time % hedef %98), FJ F15–F16 (durak statüsü)

**Bekleme (dwell) ve demuraj raporu** — Yükleme/boşaltma noktalarında boşa geçen araç süresi ve müşteriye yansıtılabilecek bekleme ücreti. Kullanıcı: operasyon, satış, muhasebe.
- Kolonlar: Sefer, durak, nokta (fabrika/depo/gümrük), müşteri, varış saati, giriş, çıkış, bekleme süresi, ücretsiz süre, faturalanabilir süre, bekleme ücreti, faturaya eklendi mi.
- Süzgeçler: Ortak süzgeç; nokta, müşteri, nokta türü; bekleme süresi eşiği; faturalanmış/faturalanmamış.
- Göstergeler: Ortalama bekleme süresi (kaynakta hedef 2 saat altı), noktaya göre ortalama, faturalanan bekleme / faturalanabilir bekleme %.
- Kaynak: FreightWaves (dwell time, driver turn time). Saat verisi sürücü uygulaması veya telematikten; kaynakta Türk ürününde görülmedi.

**Açık ve geciken seferler (anlık)** — Şu an yolda olan ve planından sapan seferler. Kullanıcı: operasyon/dispeçer.
- Kolonlar: Sefer, araç, sürücü telefon, son durum ve zamanı, son konum, kalan km, tahmini varış, plan teslim, sapma, son güncellemeden bu yana geçen süre.
- Süzgeçler: Durum; sapma eşiği; son güncelleme yaşı; bölge; müşteri.
- Göstergeler: Yoldaki sefer adedi, geciken adet, bugün tamamlanan, bugünkü toplam km.
- Kaynak: FJ F12 (canlı takip paneli, yalnız illüstrasyon), F16, F40; Webfleet trip raporları

**Faturalanmamış ve belgesi eksik seferler** — Teslim edilmiş ama paraya dönüşmemiş işler; ay sonu kapanışında kaçak gelirin önlenmesi. Kullanıcı: muhasebe, operasyon.
- Kolonlar: Sefer, teslim tarihi, müşteri, navlun, teslimden bu yana gün, fatura var mı, e-irsaliye var mı, teslim evrakı/POD, kantar fişi, CMR (yurt dışı), eksik belge listesi, sorumlu.
- Süzgeçler: Ortak süzgeç; müşteri; eksik belge türü; gün aralığı; şirket (fatura kesecek tüzel kişi).
- Göstergeler: Faturalanmamış navlun tutarı, ortalama teslim→fatura süresi (gün), belgesi eksik sefer adedi.
- Kaynak: FJ F26–F27 (dönemin faturalanmamış seferleri, mükerrer engeli), F24–F25 (belge tipleri: teslim evrakı, kantar fişi)

**Gönderici / alıcı / ürün bazlı tonaj ve navlun** — Kimin ne kadar yük verdiği ve hangi üründe ne kazandığı. Kullanıcı: satış, operasyon.
- Kolonlar: Gönderici veya alıcı veya ürün (seçilen kırılım), sefer sayısı, tonaj, adet/palet, km, navlun, ton başı navlun, marj.
- Süzgeçler: Ortak süzgeç; kırılım seçimi; gönderici, alıcı, ürün, yükleme/teslim noktası.
- Göstergeler: Tonaj payı %, ton başı navlun, marj %.
- Kaynak: FJ F77 (Gönderici/Alıcı Bazlı Nakliye (Tonaj), Gönderici/Alıcı Nakliye (Tonaj+Fiyat)), F72 (ürün bazlı lojistik raporu)

**Dorse kullanım ve eşleşme raporu** — Dorselerin hangi çekiciyle, ne kadar çalıştığı ve nerede boşta beklediği. Kullanıcı: filo, operasyon.
- Kolonlar: Dorse plaka, tip (tenteli, frigo, damper, lowbed), şirket, dönemdeki çekici eşleşmeleri, sefer sayısı, km, yüklü gün, boşta gün, son konum/son sefer varış yeri, belge bitişleri.
- Süzgeçler: Ortak süzgeç; dorse tipi; boşta gün eşiği; son bulunduğu il.
- Göstergeler: Dorse kullanım % = yüklü gün / takvim günü; dorse/çekici oranı.
- Kaynak: Arvento (Dorse Takip Bilgileri başlığı); FJ F44/F58 (dorse plakası kartta). Kolonlar sektör ihtiyacından; kaynakta ayrıntı görülmedi.

**Uluslararası sefer dökümü** — Yurt dışı seferlerin belge, sınır ve döviz takibi. Kullanıcı: uluslararası operasyon, muhasebe.
- Kolonlar: Sefer, ülke güzergâhı, sınır kapısı, çıkış/giriş tarihi, gümrük bekleme süresi, CMR no, TIR karnesi no, transit belge, dövizli navlun ve kur, yurt dışı harcırah, geçiş belgesi kullanımı, TL karşılığı marj.
- Süzgeçler: Ortak süzgeç; ülke, sınır kapısı, para birimi, müşteri.
- Göstergeler: Sınırda ortalama bekleme, döviz bazında marj, sefer başı yurt dışı harcırah.
- Kaynak: FJ F13 (dövizli sefer), F59 (Tır karnesi belge tipi), F64 (pasaport, vize). Sınır/CMR kolonları kaynakta rapor olarak görülmedi.

### 3. Müşteri ve satış

**Müşteri kârlılık raporu** — Hangi müşteri gerçekten kazandırıyor (ciro değil marj ve tahsilat süresiyle). Kullanıcı: yönetim, satış.
- Kolonlar: Müşteri, şirket, sefer sayısı, tonaj, km, ciro, direkt maliyet, katkı payı, marj %, km başı navlun, ortalama sözleşme vadesi, fiili tahsil süresi, açık bakiye, faturalanan bekleme ücreti.
- Süzgeçler: Ortak süzgeç; müşteri grubu/sektörü, temsilci, bölge; öz filo / taşeron.
- Göstergeler: Müşteri marjı %, km başı navlun, müşteri DSO, ciro payı %.
- Kaynak: FJ F23 (müşteri bazlı kârlılık); PCS, PortPro (müşteri/yük kârlılığı); McLeod (DSO)

**Müşteri ciro trendi ve ABC (Pareto)** — Ciroyu taşıyan müşteriler, büyüyen ve kaybedilen müşteriler. Kullanıcı: satış, yönetim.
- Kolonlar: Müşteri, 12 ay aylık ciro, önceki yıl aynı ay, değişim %, ciro payı %, kümülatif pay %, ABC sınıfı, son sefer tarihi, son sefere göre gün.
- Süzgeçler: Ortak süzgeç; temsilci; ABC sınıfı; değişim % eşiği; 'X gündür sefer vermeyen'.
- Göstergeler: İlk 10 müşteri payı %, düşen müşteri adedi, yeni müşteri cirosu.
- Kaynak: Kaynakta görülmedi; FJ F83 (6 aylık ciro) genişletildi. Sektör pratiği.

**Teklif dönüşüm raporu** — Verilen fiyatların ne kadarı işe döndü, neden kaybedildi, teklif ile gerçekleşen navlun farkı. Kullanıcı: satış.
- Kolonlar: Teklif no, tarih, müşteri, güzergâh, araç tipi, teklif fiyatı, durum (kabul/red/bekliyor/süresi doldu), red nedeni, bağlı seferler, gerçekleşen ortalama navlun, fark, temsilci.
- Süzgeçler: Ortak süzgeç; temsilci, müşteri, güzergâh, durum, red nedeni.
- Göstergeler: Dönüşüm % = kabul / sonuçlanan teklif; ortalama yanıt süresi; teklif−gerçekleşen fiyat farkı.
- Kaynak: Port TMS (quoting raporları; arama özeti); DA ek 06 teklif akışı

**Sözleşme fiyatı uyumu ve fiyat sapması** — Faturalanan navlunun anlaşmalı tarife/çarpana uyup uymadığı; yakıt farkı yansıtıldı mı. Kullanıcı: satış, muhasebe.
- Kolonlar: Sefer/fatura, müşteri, güzergâh, tarife fiyatı (ton/km/sefer), müşteri çarpanı, faturalanan fiyat, fark, iskonto, yakıt fiyat farkı uygulandı mı, onaylayan.
- Süzgeçler: Ortak süzgeç; müşteri, güzergâh, fark eşiği.
- Göstergeler: Tarifeden sapan sefer %, sapma tutarı toplamı.
- Kaynak: FJ F06 (ton/km/elle navlun, müşteri fiyat çarpanı, ürün satış fiyatı önerisi). Yakıt farkı kolonu kaynakta görülmedi.

**Müşteri hizmet seviyesi (SLA) karnesi** — Müşteriye dönemsel sunulacak performans özeti; müşteri görüşmesine girdi. Kullanıcı: müşteri temsilcisi, yönetim.
- Kolonlar: Müşteri, sefer sayısı, zamanında yükleme %, zamanında teslim %, hasar/eksik adedi ve tutarı, ortalama bekleme süresi, POD teslim süresi, talep edilen/karşılanan araç, şikayet adedi.
- Süzgeçler: Ortak süzgeç; müşteri; dönem.
- Göstergeler: OTIF %, hasar oranı (hasar tutarı / navlun), talep karşılama %.
- Kaynak: Taşıyıcı karnesi mantığının müşteriye uyarlanması: FitGap, SupplyChainBrain (on-time, claims); FJ F88 (müşteri araç talebi)

**Müşteri araç talebi karşılama** — Gelen yük taleplerinin ne kadarı karşılandı, kaçırılan iş ve nedeni (araç yok, fiyat). Kullanıcı: operasyon, satış.
- Kolonlar: Talep no, tarih, müşteri, güzergâh, istenen araç tipi, istenen yükleme tarihi, durum (karşılandı öz filo/taşeron, reddedildi, iptal), red nedeni, talep→araç atama süresi.
- Süzgeçler: Ortak süzgeç; müşteri, araç tipi, red nedeni.
- Göstergeler: Talep karşılama %, taşerona devredilen talep %, ortalama atama süresi.
- Kaynak: FJ F88 (fabrika/tesis kullanıcısının araç talebi); FitGap (tender acceptance karşılığı)

### 4. Araç ve filo

**Araç kârlılık raporu (birleşik)** — Her aracın dönemde ne getirdiği ve ne götürdüğü. Kullanıcı: yönetim, filo.
- Kolonlar: Araç, şirket (ruhsat sahibi), şube, araç tipi, sahiplik, sürücü(ler), sefer sayısı, yakıt alım sayısı, ilk/son km, yapılan km, nakliye geliri, gider kolonları (yakıt tutarı, bakım/sanayi, lastik, sürücü maaşı, harcırah, HGS/otoyol, ceza, kasko, trafik sigortası, MTV, muayene, egzoz, finansman/kira, diğer), toplam gider, net kâr, yakıt litre, L/100 km, yakıt/ciro %.
- Süzgeçler: Ortak süzgeç; araç tipi, sahiplik, sürücü; aylık dağıtılmış giderler dahil/hariç.
- Göstergeler: Araç başı net kâr, km başı gelir, km başı maliyet, yakıt oranı %.
- Kaynak: FJ F62 ve F80 (Gelir-Gider Kârlılık Raporu, kolonlar birebir), DA 7.15

**Filo kullanım (utilization) raporu** — Araçların ne kadar çalıştığı, ne kadar boşta/serviste beklediği. Kullanıcı: filo, operasyon, yönetim.
- Kolonlar: Araç, takvim günü, seferde gün, yüklü gün, boşta gün, serviste/arızalı gün, sürücüsüz gün, km, motor çalışma saati, sürüş saati, rölanti saati (telematik).
- Süzgeçler: Ortak süzgeç; araç tipi, şube; boşta gün eşiği.
- Göstergeler: Kullanım % = seferde gün / kullanılabilir gün; yüklü kullanım % (kaynakta hedef %80+); rölanti / motor çalışma %; araç başı ortalama günlük km.
- Kaynak: Verizon Connect Utilization Report (sürücü, hareket süresi, mesafe, rölanti, motor çalışma süresi), FreightWaves (loaded utilization), McLeod (driver utilization), Arvento (Rölanti Süreleri, Mesafe Bilgileri)

**Km başı maliyet (CPK) karşılaştırması** — Araçların, araç tiplerinin, model yıllarının km maliyetini filo ortalamasıyla karşılaştırmak; pahalı aracı bulmak. Kullanıcı: filo, yönetim.
- Kolonlar: Araç / araç tipi / marka-model / model yılı (kırılım), km, maliyet kalemleri ÷ km (yakıt, lastik, bakım, sigorta, finansman, sürücü), toplam km maliyeti, filo ortalaması, sapma %.
- Süzgeçler: Ortak süzgeç; kırılım; araç tipi; km alt sınırı (az çalışan araçları dışlamak için).
- Göstergeler: Km başı toplam maliyet, kalem bazında km maliyeti, ortalamadan sapma %.
- Kaynak: BlueInk, Sage (cost per mile), World Insurance (ATRI karşılaştırması)

**Araç envanteri ve sahiplik listesi** — Filonun tam dökümü: hangi şirkete kayıtlı, nasıl finanse edilmiş, kime zimmetli. Kullanıcı: filo, mali işler, denetim.
- Kolonlar: Plaka, şirket (ruhsat sahibi), şube, sahiplik (öz/leasing/kredili/kiralık/taşeron), marka-model, model yılı, şasi no, motor no, km, kapasite/tonaj, Euro normu, araç tipi, ADR/frigo özelliği, bağlı dorse, zimmetli sürücü, takip cihazı, finansman bitiş tarihi ve kalan taksit, aktif/pasif.
- Süzgeçler: Ortak süzgeç; sahiplik, araç tipi, model yılı, aktif/pasif.
- Göstergeler: Araç sayısı (şirket/tip/sahiplik kırılımı), ortalama filo yaşı.
- Kaynak: FJ F58, F44 (araç kartı alanları), F80 (Öz Mal Araç Listesi, Piyasa Araçları Listesi)

**Araç yaşlandırma ve toplam sahip olma maliyeti (TCO)** — Hangi aracın yenilenme zamanı geldi. Kullanıcı: yönetim, filo.
- Kolonlar: Araç, yaş, km, alış bedeli, birikmiş amortisman, finansman faizi, kümülatif bakım+lastik, son 12 ay bakım/km, son 12 ay arıza sayısı ve duruş günü, km başı TCO.
- Süzgeçler: Ortak süzgeç; araç tipi, yaş aralığı, km aralığı.
- Göstergeler: Km başı TCO, son 12 ay bakım/km artış eğilimi, MTBF eğilimi.
- Kaynak: OxMaint/HVI (düşen MTBF yaşlanan filoya işaret eder; arama özeti). TCO kolonları kaynakta rapor olarak görülmedi.

**Arıza ve duruş (downtime) raporu** — Araçların arızadan ötürü çalışamadığı süre ve kayıp. Kullanıcı: filo, bakım.
- Kolonlar: Araç, arıza tarihi, yer (yolda/tesiste), arıza grubu, servis girişi/çıkışı, duruş gün/saat, yolda kalma (çekici/kurtarıcı), onarım bedeli, iptal/devredilen sefer, tahmini kayıp gelir.
- Süzgeçler: Ortak süzgeç; araç, araç tipi, arıza grubu, servis cari.
- Göstergeler: Duruş % = duruş süresi / takvim süresi; MTBF = çalışma süresi / arıza sayısı; MTTR = toplam onarım süresi / onarım sayısı; yolda arıza adedi.
- Kaynak: HVI, OxMaint (downtime %, MTBF, MTTR; arama özeti); FJ F16 (durak statüsü 'Araç Arızalandı'), F25 (belge tipi Araç Arızası)

**Telematik ihlal dökümü (hız, rölanti, mesai dışı, bölge)** — Takip cihazından gelen olayların araç bazında dökümü; sürücü karnesine girdi. Kullanıcı: filo, İSG.
- Kolonlar: Araç, sürücü (kimlik kartı/atama), olay türü (hız aşımı, rölanti eşiği, ani fren, ani hızlanma, sert dönüş, mesai dışı kontak, izinsiz bölge giriş/çıkış), başlangıç-bitiş, süre, konum, hız/limit, sefer.
- Süzgeçler: Ortak süzgeç; olay türü, araç, sürücü, süre/hız eşiği, saat aralığı.
- Göstergeler: 100 km başı ihlal, toplam rölanti saati, hız aşım süresi, mesai dışı km.
- Kaynak: Arvento (Rölanti Süreleri, Hız Aşım Raporu, Hız İhlal Süresi), Verizon (Harsh Driving Incident Report), Mobiliz Sürücümetre (aşırı hız, ani hızlanma/frenleme/dönüş, rölanti). Telematik entegrasyonu gerekir.

### 5. Yakıt

**Yakıt alım dökümü** — Tüm akaryakıt alımlarının fiş düzeyinde listesi ve km zinciri. Kullanıcı: filo, muhasebe.
- Kolonlar: Tarih-saat, şirket, araç, sürücü, istasyon/dağıtıcı cari, il, fiş no, ürün (motorin/AdBlue), litre, birim fiyat, tutar, KDV, ödeme şekli (taşıt tanıma/kart/nakit/cari), araç km, önceki alımdan bu yana km, bu dolumun L/100 km'si, depo kapasitesi, bağlı sefer, kaynak (ofis/sürücü uygulaması/kart içe aktarma), onay durumu.
- Süzgeçler: Ortak süzgeç; araç, sürücü, istasyon, dağıtıcı, ödeme şekli, onaylı/taslak, seferli/seferşiz.
- Göstergeler: Toplam litre, toplam tutar, ortalama litre fiyatı, alım adedi.
- Kaynak: FJ F80 (Akaryakıt Alımları I-II-III), F42 (sürücüden taslak fiş, operasyon onayı), F02; Geotab (dolum yeri ve sıklığı)

**Yakıt tüketim ve verim raporu** — Araç ve sürücü bazında tüketimin normale göre durumu. Kullanıcı: filo, yönetim.
- Kolonlar: Araç, araç tipi, sürücü, km, litre, L/100 km, araç tipi referans değeri, sapma % , filo ortalaması, yüklü/boş km ayrımı, ton-km başı litre, rölanti yakıtı (telematik), AdBlue litre.
- Süzgeçler: Ortak süzgeç; araç tipi, sürücü, güzergâh, sapma eşiği.
- Göstergeler: L/100 km, referansa göre sapma %, ton-km başı yakıt, yakıt tutarı / km.
- Kaynak: Webfleet Fuel consumption report (100 km başı, referans değer, eşik aşımı), Geotab (MPG, rölantinin etkisi), FJ F62 (100 km tüketim)

**Şüpheli yakıt alımı (anomali) raporu** — Yakıt kaçağı ve kart kötüye kullanımının bulunması. Kullanıcı: filo, iç denetim.
- Kolonlar: Fiş, araç, sürücü, kural adı, beklenen değer, gerçekleşen: depo kapasitesi üstü litre, aynı gün birden çok alım, iki alım arası km çok düşük, km geriye gitmiş, güzergâh dışı il, mesai dışı/hafta sonu alım, telematik depo seviyesi artışı ile fiş litresi farkı.
- Süzgeçler: Ortak süzgeç; kural türü, araç, sürücü, istasyon, tutar eşiği.
- Göstergeler: Şüpheli fiş adedi ve litre, depo sensörü−fiş farkı litre.
- Kaynak: Mobiliz (CANbus ile depo seviyesi), Verizon (fuel card use panosu). Kural seti kaynakta tek tek görülmedi.

**Yakıt fiyat ve maliyet payı analizi** — Yakıta ödenen birim fiyat ve yakıtın maliyetteki payı; anlaşmalı istasyon indiriminin gerçekten alınıp alınmadığı. Kullanıcı: satın alma, yönetim.
- Kolonlar: Dağıtıcı/istasyon, il, litre, ortalama birim fiyat, anlaşmalı indirim oranı, beklenen fiyat, fark tutarı; dönem yakıt / ciro %, yakıt / km TL.
- Süzgeçler: Ortak süzgeç; dağıtıcı, il, ödeme şekli.
- Göstergeler: Yakıt / ciro %, ortalama litre fiyatı, anlaşma dışı alım %.
- Kaynak: FJ F62 (yakıt oranı %); anlaşma fiyatı karşılaştırması kaynakta görülmedi.

**Akaryakıt cari mutabakatı (fatura ↔ fiş)** — Dağıtıcıdan gelen toplu faturanın sistemdeki fişlerle tutması. Kullanıcı: muhasebe.
- Kolonlar: Dağıtıcı, fatura no/tarih, faturadaki litre ve tutar, sistemdeki fiş litre ve tutar, fark, eşleşmeyen fişler (faturada var sistemde yok / tersi), plaka bazlı fark.
- Süzgeçler: Ortak süzgeç; dağıtıcı, fatura, eşleşme durumu.
- Göstergeler: Eşleşme %, fark tutarı.
- Kaynak: FJ F35 (gelen e-fatura cari eşleşmesi), F19; Odoo filo (yakıt kartı ekstresi içe aktarma; arama özeti). DA 7.17 (tedarikçi ekstresinde plaka kolonu).

### 6. Bakım, lastik, stok

**Periyodik bakım planı ve uyumu** — Hangi aracın bakımı geldi/geçti; bakım disiplini. Kullanıcı: bakım, filo.
- Kolonlar: Araç, bakım türü (yağ, filtre, fren, şanzıman, takograf kalibrasyonu), son bakım tarih/km, aralık (gün/km), sonraki tarih/km, kalan gün/km, durum (zamanı gelmedi/yaklaştı/gecikti/yapıldı), servis.
- Süzgeçler: Ortak süzgeç; bakım türü, durum, araç tipi, kalan km/gün eşiği.
- Göstergeler: PM uyumu % = zamanında yapılan / planlanan bakım; geciken bakım adedi.
- Kaynak: Webfleet Maintenance report (gecikmiş/yaklaşan/tamamlanan, kalan süre/km), HVI (PM compliance)

**Bakım-onarım gider dökümü** — Araç başına bakım-onarım harcaması ve planlı/plansız ayrımı. Kullanıcı: bakım, muhasebe.
- Kolonlar: İş emri/fiş no, tarih, araç, km, servis/sanayi cari, arıza/işlem grubu, parça kodu-adı, miktar, parça tutarı, işçilik, toplam, garanti bitiş, planlı/plansız, iç atölye/dış servis.
- Süzgeçler: Ortak süzgeç; araç, servis cari, işlem grubu, planlı/plansız, parça.
- Göstergeler: Km başı bakım maliyeti, planlı/plansız oranı, araç başı bakım tutarı.
- Kaynak: FJ F61 ('Araç Bazında Gider-Sarfiyat Listesi'), F80 (Sarfiyat ve Bakım Giderleri); HVI (planned vs unplanned)

**Tekrarlayan arıza ve garanti takibi** — Aynı arızanın kısa sürede tekrarlaması ve garantiden alınması gereken bedeller. Kullanıcı: bakım.
- Kolonlar: Araç, arıza grubu, ilk onarım tarih/km, tekrar tarih/km, aradaki gün/km, servis, garanti kapsamında mı, garantiden talep edilen/alınan tutar.
- Süzgeçler: Ortak süzgeç; tekrar penceresi (gün/km), servis, arıza grubu.
- Göstergeler: Tekrar oranı %, servis bazında tekrar, garanti geri kazanımı.
- Kaynak: FJ F61 (garanti tarihi alanı). Rapor kaynakta görülmedi; sektör ihtiyacı.

**Lastik envanteri ve pozisyon raporu** — Her lastiğin nerede, hangi durumda olduğu. Kullanıcı: bakım/lastik sorumlusu.
- Kolonlar: Lastik seri no, marka-model-ebat, tür (yeni/kaplama), alış tarihi ve bedeli, şu an araç + pozisyon veya depo, takılma tarihi/km, son diş derinliği ölçümü (iç/orta/dış), ölçüm tarihi, basınç, durum, rotasyon geçmişi.
- Süzgeçler: Ortak süzgeç; araç, marka, ebat, durum, diş derinliği eşiği.
- Göstergeler: Diş derinliği eşik altı lastik adedi, depoda bekleyen lastik, rotasyon uyumu.
- Kaynak: FleetX (lastik operasyon ve envanter), OxMaint (diş derinliğinin pozisyon bazında 3 noktadan ölçülmesi; arama özeti). FJ'de lastik modülü yok (yalnız gider kolonu).

**Lastik maliyet / km raporu** — Hangi marka-model lastiğin km başı ucuza geldiği; erken hurdanın nedeni. Kullanıcı: bakım, satın alma.
- Kolonlar: Marka-model-ebat, adet, toplam km ömrü, ortalama km ömrü, toplam maliyet (alış+kaplama+tamir), km başı maliyet, kaplama sayısı, hurda nedeni dağılımı (patlak, düzensiz aşınma, darbe).
- Süzgeçler: Ortak süzgeç; marka, ebat, pozisyon tipi (çeker/yönlendirme/dorse), araç tipi.
- Göstergeler: Lastik km başı maliyet, ortalama ömür km, erken hurda %.
- Kaynak: Advanced Fleet Management Consulting ve OxMaint (lastik maliyeti / mesafe ana gösterge, marka-model karşılaştırması; arama özeti)

**Firma stoğu (yedek parça, yağ, lastik, sarf) bakiye ve hareket** — Atölye stoğunun giren-çıkan-kalanı ve kritik seviye. Kullanıcı: depo, bakım, muhasebe.
- Kolonlar: Stok kodu/barkod, ad, grup, depo, birim, dönem başı, giren, çıkan, kalan, ortalama maliyet, stok değeri, en az stok, kritik mi, son hareket; çıkışlarda araç plakası.
- Süzgeçler: Ortak süzgeç; depo, grup, ürün tipi, kritik seviye altı.
- Göstergeler: Stok değeri, kritik seviye altı kalem adedi, devir hızı.
- Kaynak: FJ F71–F72, F81 (Stok Durum Raporu, Depo Bazında Stok Durumu), DA 7.19

### 7. Sürücü ve İK

**Sürücü performans karnesi** — Sürücülerin tek puanla ve bileşenleriyle karşılaştırılması; prim ve eğitim kararı. Kullanıcı: filo, İK, yönetim.
- Kolonlar: Sürücü, şirket, araç(lar), sefer sayısı, km, ciro, marj, zamanında teslim %, L/100 km ve araç tipi ortalamasına göre sapma, telematik sürüş puanı (hız, ani fren/hızlanma, rölanti), kaza/hasar adedi ve tutarı, trafik cezası adedi, belge eksiği, ağırlıklı toplam puan, sıra.
- Süzgeçler: Ortak süzgeç; şube, araç tipi, puan aralığı; bileşen ağırlıkları (ayar).
- Göstergeler: Toplam puan, 100 km başı ihlal, yakıt sapması %, hasar tutarı / km.
- Kaynak: Geotab Driver Safety Scorecard, Mobiliz Sürücümetre, Webfleet OptiDrive 360, GPSTab scorecard (arama özeti)

**Sürücü çalışma ve dinlenme süreleri** — Sürüş/dinlenme ihlallerinin yakalanması (ceza ve İSG riski). Kullanıcı: operasyon, İK.
- Kolonlar: Sürücü, gün, günlük sürüş süresi, en uzun kesintisiz sürüş, mola toplamı, günlük dinlenme, haftalık sürüş, iki haftalık sürüş, ihlal türü ve aşım süresi, kaynak (takograf indirme/telematik/sürücü uygulaması).
- Süzgeçler: Ortak süzgeç; sürücü, ihlal türü, yurt içi/AETR seferi.
- Göstergeler: İhlal adedi, ihlalli sürücü %, haftada 10 saate uzatılan gün sayısı. Eşikler: günlük 9 saat, haftada iki kez 10 saat (ÇSGB kaynağıyla doğrulandı); 4,5 saat kesintisiz sürüş, 11 saat günlük dinlenme, haftalık 56 saat doğrulanamadı (AB/eski metin), ayar olarak tutulmalı.
- Kaynak: ÇSGB 27.07.2021 duyurusu, ELA kılavuzu (AB 56 saat), Webfleet Driver working hours exception report (4/6/8/10/12/16/20 saat eşikleri), Teltonika (dijital takograf izleme)

**Sürücü maliyeti ve maaş performansı** — Sürücüye ödenen toplam ile ürettiği işin karşılaştırılması. Kullanıcı: yönetim, İK.
- Kolonlar: Sürücü, maaş, sefer primi, mesai, harcırah, SGK işveren payı, toplam maliyet, sefer sayısı, km, ciro, marj; ücret/sefer, ücret/km, ücret/ciro %.
- Süzgeçler: Ortak süzgeç; şube, araç tipi, ücret tipi.
- Göstergeler: Ücret / km, ücret / ciro %, sürücü başı katkı payı.
- Kaynak: DA 9.5 (maaş performansı raporu); FJ F51 (şoför hakediş), F66

**Harcırah ve avans mahsup raporu** — Sürücüye verilen yol avanslarının kapatılıp kapatılmadığı. Kullanıcı: muhasebe, operasyon.
- Kolonlar: Sürücü, sefer, avans tarihi ve tutarı (kasa/banka), para birimi, harcırah hakkı (gün × tarife, yurt içi/dışı), belgeli harcama (otoyol, yemek, park, tamir), mahsup edilen, iade/ek ödeme, açık bakiye, açık gün.
- Süzgeçler: Ortak süzgeç; sürücü, sefer durumu, açık bakiyeli, para birimi.
- Göstergeler: Açık avans toplamı, ortalama mahsup süresi (gün).
- Kaynak: FJ F02/F20 (sefer harcırahı, personel carisine işlenir), F67 (avans)

**Puantaj ve izin özeti** — Aylık çalışma günleri, izinler ve bakiye; maaş tahakkukuna girdi. Kullanıcı: İK.
- Kolonlar: Personel, şirket, ay, gün kodlarına göre sayılar (çalıştı, seferde/yol, hafta tatili, resmi tatil, yıllık izin, rapor, ücretsiz izin, devamsız), hak ediş günü, mesai saati; izin bakiyesi (hak, devir, kullanılan, bekleyen, kalan).
- Süzgeçler: Ortak süzgeç; bölüm, sürücü/diğer, çalışma yeri, izin türü.
- Göstergeler: Devamsızlık %, kalan izin günü toplamı, mesai saati.
- Kaynak: FJ F65 (puantaj kodları), F68 (yıllık izin 14/20/26 gün, bakiye tablosu)

**Kaza, hasar ve trafik cezası raporu** — Kaza/hasar maliyeti ve cezaların sürücü-araç bazında takibi, rücu ve indirimli ödeme süresi. Kullanıcı: filo, İK, muhasebe.
- Kolonlar: Olay türü (kaza, yük hasarı, trafik cezası, idari ceza), tarih, araç, sürücü, sefer, yer, kusur oranı, hasar tutarı, sigortadan alınan, sürücüye rücu, ceza maddesi/tutarı, tebliğ tarihi, indirimli ödeme son günü, ödendi mi.
- Süzgeçler: Ortak süzgeç; olay türü, sürücü, araç, ödeme durumu, rücu var/yok.
- Göstergeler: Kaza adedi / 1 milyon km, net hasar maliyeti, ceza tutarı / sürücü, zamanında (indirimli) ödenen ceza %.
- Kaynak: FJ F20 (trafik cezası sefere/araca), F95 (Trafik Cezası takibi); Mobiliz FLEETHINGS (kaza, ceza); McLeod (claims ratio). İndirimli ödeme süresi mevzuattan doğrulanamadı.

**Personel devir ve kadro raporu** — Sürücü bulma/tutma sorunu: giren-çıkan, kıdem, çıkış nedenleri; şirket bazlı kadro. Kullanıcı: İK, yönetim.
- Kolonlar: Şirket, bölüm, görev, dönem başı kadro, işe giren, çıkan, dönem sonu, çıkış nedeni, ortalama kıdem, boş araç (sürücüsüz) gün.
- Süzgeçler: Ortak süzgeç; görev (sürücü/ofis/atölye), çıkış nedeni.
- Göstergeler: Devir % = çıkan / ortalama kadro; sürücü başı araç oranı.
- Kaynak: FJ F63 (işe giriş/çıkış, çıkış nedeni alanları). Rapor kaynakta görülmedi.

**Bordro ve SGK icmali (şirket bazlı)** — Her tüzel kişinin aylık bordro yükü ve ödenecek vergi/SGK. Kullanıcı: İK, muhasebe.
- Kolonlar: Şirket, şube/iş yeri (SGK sicil), personel sayısı, brüt ücret, SGK işçi/işveren, işsizlik, gelir vergisi, damga vergisi, teşvik indirimi, net ödenen, avans/icra kesintileri, işveren toplam maliyeti.
- Süzgeçler: Ortak süzgeç; ay, SGK iş yeri, bölüm.
- Göstergeler: Personel başı işveren maliyeti, teşvik tutarı.
- Kaynak: Faz 12 kapsamı (personel/bordro yasal kurallarla); FJ F66 yasal bordro yapmıyor. Dış kaynakta incelenmedi.

### 8. Taşeron

**Taşeron performans karnesi** — Hangi taşerona iş verilmeli, hangisi düzeltici işlem almalı. Kullanıcı: operasyon, satın alma.
- Kolonlar: Taşeron, sefer sayısı, teklif edilen/kabul edilen iş, zamanında yükleme %, zamanında teslim %, hasar/eksik adedi ve tutarı, belge (POD) teslim süresi, fatura doğruluğu (tutar farkı olan fatura %), ortalama km maliyeti, ağırlıklı puan.
- Süzgeçler: Ortak süzgeç; taşeron, güzergâh, araç tipi, puan aralığı; ağırlıklar (ayar).
- Göstergeler: İş kabul %, OT teslim %, hasar oranı = hasar tutarı / taşeron bedeli, fatura doğruluğu %, toplam puan.
- Kaynak: FitGap (güzergâh bazlı karne, ağırlık örneği %40 OT/%20 kabul/%20 maliyet/%10 hasar/%10 süre), SupplyChainBrain, McLeod (claims ratio)

**Taşeron sefer marjı ve öz filo karşılaştırması** — Taşeronla yapılan işin komisyon/marjı ve aynı hatta öz filonun maliyetine göre hangisinin ucuz olduğu. Kullanıcı: yönetim, operasyon.
- Kolonlar: Sefer, müşteri, güzergâh, taşeron, satış navlunu, taşeron bedeli, komisyon, sigorta/diğer, marj, marj %; aynı güzergâhta öz filo ortalama km maliyeti ve fark.
- Süzgeçler: Ortak süzgeç; taşeron, güzergâh, müşteri, iş modeli (faturalı alış-satış / komisyon).
- Göstergeler: Taşeron marjı %, öz filo−taşeron maliyet farkı, taşeron payı (ciro %).
- Kaynak: FJ F07 (öz mal / piyasa seferi marj karşılaştırması), F49–F50 (alış-satış-komisyon, kâr farkı), F77 (Taşıyıcı Bazlı Sefer/Muhasebe)

**Taşeron hakediş ve ödeme durumu** — Dönem sonunda her taşerona ne borçluyuz, ne kesildi, ne ödendi. Kullanıcı: muhasebe.
- Kolonlar: Taşeron, dönem, sefer sayısı, hakediş, kesintiler (hasar, ceza, avans, yakıt, komisyon), alış faturası geldi mi/no, KDV, tevkifat, net ödenecek, ödenen, kalan, vade, ödeme durumu (onayda/ödendi).
- Süzgeçler: Ortak süzgeç; taşeron, fatura durumu, vade aralığı, ödeme durumu.
- Göstergeler: Ödenecek toplam, faturası gelmemiş hakediş, vadesi geçen taşeron borcu.
- Kaynak: FJ F51 (şoför komisyon, hakediş kapanışı, veresiye/nakit), F07 (hakediş & ödemeler listesi, Ödendi/Onayda)

**Taşeron belge uygunluğu** — Belgesi geçersiz taşerona/araca iş verilmesini önlemek. Kullanıcı: operasyon, uyumluluk.
- Kolonlar: Taşeron, araç plakası, sürücü, yetki belgesi türü/no/bitiş, taşımacı mali sorumluluk/CMR sigortası bitiş, ruhsat, muayene, sürücü SRC/psikoteknik bitiş, eksik belge, belgesi geçersizken atanan sefer.
- Süzgeçler: Taşeron, belge türü, durum (geçerli/yaklaşıyor/doldu/eksik).
- Göstergeler: Belgesi eksik taşeron araç %, geçersiz belgeyle yapılan sefer adedi.
- Kaynak: FJ F59 ve F64 belge tiplerinin taşerona uygulanması; ayrı rapor kaynakta görülmedi.

### 9. Finans ve cari

**Alacak yaşlandırma** — Kim ne kadar zamandır ödemiyor; tahsilat önceliği. Kullanıcı: muhasebe, finans, satış.
- Kolonlar: Müşteri, şirket, temsilci, vadesi gelmemiş, 0–30, 31–60, 61–90, 90+ gün, toplam açık, portföydeki çek/senet, risk limiti, limit kullanımı %, son tahsilat tarihi ve tutarı.
- Süzgeçler: Ortak süzgeç; temsilci, müşteri grubu, vade dilimi, döviz; fatura tarihine/vadeye göre yaşlandırma.
- Göstergeler: Vadesi geçen alacak %, 90+ alacak, limit aşan müşteri adedi.
- Kaynak: McLeod (DSO), FJ F79 (Borç-Alacak Bakiye)

**Tahsilat performansı ve DSO** — Müşterilerin vadeye uyumu ve ortalama tahsil süresi. Kullanıcı: finans, yönetim.
- Kolonlar: Müşteri, dönem faturası, dönem tahsilatı, sözleşme vadesi, ağırlıklı fiili tahsil günü, gecikme günü, tahsilat aracı (havale/çek/senet/mahsup).
- Süzgeçler: Ortak süzgeç; müşteri, temsilci.
- Göstergeler: DSO = alacak bakiyesi / dönem satışı × gün; vadeye uyum %; ortalama gecikme günü.
- Kaynak: McLeod (Days Sales Outstanding)

**Borç yaşlandırma ve ödeme takvimi** — Tedarikçi (yakıt, servis, taşeron, leasing) borçlarının vadeye göre dağılımı ve haftalık ödeme yükü. Kullanıcı: finans.
- Kolonlar: Tedarikçi, şirket, tür, vadesi gelmemiş, haftalık vade kovaları, vadesi geçmiş, verilen çek/senet, planlanan ödeme, onay durumu.
- Süzgeçler: Ortak süzgeç; tedarikçi türü, vade aralığı, onay durumu.
- Göstergeler: Önümüzdeki 4 hafta ödenecek, vadesi geçmiş borç.
- Kaynak: FJ F79 (Borç-Alacak Bakiye); proje Faz 12 plan/onay

**Nakit akış projeksiyonu (13 hafta)** — Önümüzdeki haftalarda nakit açığı olup olmayacağı. Kullanıcı: patron, finans.
- Kolonlar: Hafta, açılış nakdi, beklenen tahsilat (fatura vadesi + alınan çek vadesi), ödemeler (tedarikçi, taşeron, yakıt, verilen çek, kredi taksiti, leasing, maaş, SGK, KDV/muhtasar, MTV/sigorta), kapanış nakdi; şirket ve para birimi kırılımı.
- Süzgeçler: Ortak süzgeç; şirket, para birimi, senaryo (tahsilat gecikmeli).
- Göstergeler: Haftalık kapanış nakdi, en düşük nakit haftası, kredi limiti kullanılabilir.
- Kaynak: Kaynakta rapor olarak görülmedi; proje Faz 12 (plan, kredi, çek modülleri)

**Cari ekstre ve mutabakat** — Bir carinin dönem hareketleri, devirli bakiye ve mutabakat belgesi. Kullanıcı: muhasebe.
- Kolonlar: Tarih, belge türü/no, sefer no, plaka, açıklama, borç, alacak, bakiye, döviz tutarı ve kur, vade; devir satırı; şirket kırılımlı bakiye.
- Süzgeçler: Ortak süzgeç; cari, cari tipi (müşteri, tedarikçi, sürücü, personel, taşeron), devirli/devirsiz, belge türü.
- Göstergeler: Dönem sonu bakiye (şirket bazlı ve toplam).
- Kaynak: FJ F57, F79 (Cari Ekstre Özet, Devirli, Cari Ekstresi: Araç Giderleri), F29 (logolu mutabakat/icmal PDF), DA 7.17 (plaka kolonu)

**Banka/kasa hareket ve bakiye raporu** — Hesap bazında giriş-çıkış ve bakiye; şirket ve döviz kırılımı. Kullanıcı: finans.
- Kolonlar: Şirket, hesap/kasa, para birimi, tarih, işlem türü, cari, sefer no'lu açıklama, giriş, çıkış, bakiye; hesap alt toplamı, TL karşılığı genel toplam.
- Süzgeçler: Ortak süzgeç; hesap, işlem türü, cari, para birimi.
- Göstergeler: Hesap bakiyeleri, dönem net nakit hareketi.
- Kaynak: FJ F75, F81 (Kasa Giriş-Çıkış, Kasa Bazlı Alt Toplam), DA 11.12

**Çek/senet portföy ve vade raporu** — Alınan ve verilen kıymetli evrakın durumu ve vade takvimi. Kullanıcı: finans.
- Kolonlar: Evrak no, tür (alınan/verilen, çek/senet), şirket, keşideci/cari, banka, vade, tutar, döviz, durum (portföyde, ciro edildi, bankada tahsilde, teminatta, karşılıksız, ödendi), son hareket.
- Süzgeçler: Ortak süzgeç; durum, vade aralığı, cari, banka.
- Göstergeler: Portföy toplamı, bu ay vadesi gelen, karşılıksız oranı.
- Kaynak: FJ F76 (Çek & Senet Takibi); proje Faz 12.3

**Kredi ve leasing taksit takvimi (araç bağlantılı)** — Finansman yükü ve hangi aracın borcu ne zaman bitiyor. Kullanıcı: finans, yönetim.
- Kolonlar: Sözleşme, şirket, banka/leasing firması, bağlı araç(lar), para birimi, taksit tarihi, anapara, faiz, BSMV/KDV, kalan anapara, son taksit tarihi.
- Süzgeçler: Ortak süzgeç; banka, araç, para birimi, dönem.
- Göstergeler: Aylık taksit yükü, kalan anapara, taksit / ciro %.
- Kaynak: Proje Faz 12 (kredi modülü). Araç bağlantısı kaynakta görülmedi.

**Genel gider ve masraf merkezi raporu** — Sefere/araca bağlanmayan giderlerin dağılımı. Kullanıcı: mali işler.
- Kolonlar: Masraf merkezi, gider türü, şirket, şube, tutar, KDV, önceki dönem, fark %, ciroya oranı.
- Süzgeçler: Ortak süzgeç; masraf merkezi, gider türü.
- Göstergeler: Genel gider / ciro %, araç başı genel gider payı.
- Kaynak: FJ F22 (genel giderler ayrı raporlanır)

**Şirketler arası (intercompany) mutabakat** — Bir tüzel kişinin aracı/personeliyle diğerinin işinin yapılması sonucu oluşan karşılıklı borç-alacak ve faturaların tutması. Kullanıcı: mali işler.
- Kolonlar: Şirket A, şirket B, A'nın kayıtlarında B bakiyesi, B'nin kayıtlarında A bakiyesi, fark, faturalanmamış şirketler arası seferler/hizmetler, son mutabakat tarihi.
- Süzgeçler: Şirket çifti, dönem, para birimi.
- Göstergeler: Mutabakat farkı, faturalanmamış şirketler arası hizmet tutarı.
- Kaynak: Kaynakta görülmedi; kiracının 2–3 tüzel kişi ile çalışması (MX5) gereği

### 10. Vergi ve e-belge

**Satış KDV ve tevkifat dökümü** — Beyanname öncesi kesilen faturalardaki KDV ve yük taşımacılığı tevkifatının kontrolü. Kullanıcı: muhasebe, mali müşavir.
- Kolonlar: Şirket, fatura no/tarih, belge türü (e-Fatura/e-Arşiv), müşteri, VKN, matrah, KDV oranı, hesaplanan KDV, tevkifat kodu, tevkifat oranı, tevkif edilen KDV, tahsil edilecek KDV, KDV dahil tutar, sınır altı nedeniyle tevkifatsız işareti, istisna kodu (yurt dışı taşıma).
- Süzgeçler: Ortak süzgeç; şirket, KDV oranı, tevkifat kodu, tevkifatlı/tevkifatsız, müşteri.
- Göstergeler: Toplam matrah, hesaplanan KDV, tevkif edilen KDV. Kural: yük taşımacılığı 2/10 (KDVGUT I/C-2.1.3.2.11, ikincil kaynakla); 2026 sınırı 12.000 TL KDV dahil ikincil kaynakta, resmî metinle doğrulanamadı; tevkifat kodu (624) doğrulanamadı. Oran/sınır ayar tablosundan okunmalı.
- Kaynak: FJ F28 (GİB kodlarıyla tevkifat, yük taşımacılığı 2/10); Faturaport, KOBİTime, Paraşüt (arama özeti)

**Alış KDV ve sorumlu sıfatıyla tevkifat dökümü** — Taşeron ve diğer alışlarda kesilen tevkifatın (2 No.lu KDV beyannamesine girdi) ve indirilecek KDV'nin kontrolü. Kullanıcı: muhasebe.
- Kolonlar: Şirket, alış faturası no/tarih, tedarikçi, VKN, gider türü, matrah, KDV, tevkifat kodu/oranı, tevkif edilen KDV, indirilecek KDV, bağlı sefer/araç.
- Süzgeçler: Ortak süzgeç; tedarikçi, gider türü, tevkifatlı/tevkifatsız.
- Göstergeler: Sorumlu sıfatıyla beyan edilecek KDV, indirilecek KDV toplamı.
- Kaynak: FJ F35 (gelen e-faturada tevkifat taşınır); Muhasebenews (alt yükleniciye devirde tevkifat; arama özeti)

**e-Fatura / e-Arşiv gönderim durumu** — Kesilen e-belgelerin entegratör ve GİB durumunun izlenmesi. Kullanıcı: muhasebe.
- Kolonlar: Şirket, fatura no/tarih, e-belge no, cari, VKN/TCKN, senaryo (temel/ticari), tip (satış/tevkifat/istisna), toplam brüt, gönderim aşaması (taslak/entegratöre gitti/GİB kabul/red/hata), hata mesajı, alıcı e-posta, PDF/XML.
- Süzgeçler: Ortak süzgeç; şirket, senaryo, tip, durum, cari.
- Göstergeler: Hatalı/bekleyen belge adedi, ortalama kabul süresi.
- Kaynak: FJ F33 (durum takibi, filtreler, Durumları Güncelle), F38 (çok firmalı e-Fatura)

**e-İrsaliye ↔ sefer ↔ fatura eşleşme listesi** — Her seferin irsaliyesi ve faturası var mı; irsaliyesi olup faturası olmayan. Kullanıcı: muhasebe, operasyon.
- Kolonlar: Şirket, sefer, e-irsaliye no/tarih/durum, araç, dorse, sürücü, sevk tarihi, fatura no, eşleşme durumu (irsaliyesiz sefer, faturasız irsaliye, tutarlı).
- Süzgeçler: Ortak süzgeç; eşleşme durumu, müşteri.
- Göstergeler: İrsaliyesiz sefer adedi, faturasız irsaliye adedi.
- Kaynak: FJ F34 (sevkiyattan/seferden otomatik e-İrsaliye), F09

**Gelen e-fatura işleme listesi** — Gelen faturaların cari ile eşleşip alış faturasına dönüştürülmesi ve kabul/red süresinin kaçırılmaması. Kullanıcı: muhasebe.
- Kolonlar: Alıcı şirket (VKN ile ayrıştırılmış), gönderen, VKN, fatura no/tarih, senaryo, tutar, KDV, tevkifat, eşleşen cari, alış faturasına dönüştü mü, kabul/red durumu, kalan yanıt süresi.
- Süzgeçler: Ortak süzgeç; durum, gönderen, senaryo.
- Göstergeler: İşlenmemiş fatura adedi ve tutarı, yanıt süresi dolmak üzere olanlar (ticari fatura yanıt süresi doğrulanamadı, ayar).
- Kaynak: FJ F35 (otomatik karşılama, cari eşleşme, dönüştürme, yanıt), F38 (alıcı VKN'ye göre firma ayrışması)

**BA/BS ön kontrol** — Aylık Form BA/BS bildirimine girecek cari toplamlarının beyandan önce kontrolü. Kullanıcı: muhasebe, mali müşavir.
- Kolonlar: Şirket, cari, VKN, belge sayısı, KDV hariç toplam, form türü (BA/BS), sınırı aşıyor mu, karşı tarafın mutabakatı.
- Süzgeçler: Şirket, ay, form türü.
- Göstergeler: Bildirime girecek cari adedi. Sınır tutarı bu araştırmada doğrulanamadı, ayar olmalı.
- Kaynak: Kaynakta görülmedi; Türkiye yasal yükümlülüğü

### 11. Uyumluluk ve belge takvimi

**Araç belge ve vade takvimi** — Aracın yolda durdurulmasına/cezaya yol açacak süreli belge ve ödemelerin önceden görülmesi. Kullanıcı: filo, uyumluluk.
- Kolonlar: Araç, şirket, belge/ödeme türü (muayene, egzoz emisyon, trafik sigortası, kasko, MTV taksidi, takograf kalibrasyonu, ADR uygunluk, yetki belgesine kayıt, taşımacı mali sorumluluk/CMR sigortası, TIR karnesi), belge no, başlangıç, bitiş, kalan gün, durum (geçerli/yaklaşıyor/doldu/eksik), tutar, dosya var mı.
- Süzgeçler: Ortak süzgeç; belge türü, durum, kalan gün eşiği (30/60/90), araç tipi.
- Göstergeler: 30 gün içinde dolacak belge adedi, süresi dolmuş belgeyle aktif araç adedi. Not: ağır vasıta yıllık muayene ikincil kaynakta; MTV taksit ayları ve takograf kalibrasyon aralığı doğrulanamadı, ayar tablosundan gelmeli.
- Kaynak: FJ F59 (belge tipleri, x gün kaldı), F60 (sigorta/kasko/muayene/egzoz/MTV), F80 (Sigorta-Kasko-Muayene-Egzoz-Vergi Takip), F44; Hesapkurdu (yıllık muayene), GİB MTV rehberi

**Sürücü belge ve vade takvimi** — Sürücünün yasal olarak araç kullanabilmesi için gereken belgelerin takibi. Kullanıcı: İK, operasyon.
- Kolonlar: Sürücü, şirket, belge türü (sürücü belgesi, SRC, psikoteknik, takograf sürücü kartı, sağlık raporu, ADR, pasaport, vize, İSG eğitimi), no, düzenleme, bitiş, kalan gün, zorunlu mu, durum, dosya.
- Süzgeçler: Ortak süzgeç; belge türü, durum, kalan gün eşiği, yalnız sürücüler.
- Göstergeler: Zorunlu belgesi eksik sürücü adedi, 30 gün içinde dolacak belge.
- Kaynak: FJ F43 ve F64 (belge tipleri, 30/60/90 gün uyarı, eksik rozeti)

**Firma yetki belgesi ve kurumsal belge takvimi** — Şirket düzeyindeki belgelerin (her tüzel kişi için ayrı) süresi ve kapsamı. Kullanıcı: yönetim, uyumluluk.
- Kolonlar: Şirket, belge (K1/K3/C2/C3 yetki belgesi, faaliyet belgesi, imza sirküleri, taşımacı mali sorumluluk sigortası, ADR güvenlik danışmanı), no, bitiş, kalan gün, yetki belgesine kayıtlı araç sayısı.
- Süzgeçler: Şirket, belge türü, durum.
- Göstergeler: Dolmak üzere kurumsal belge adedi. Yetki belgesi özmal taşıt/kapasite şartları doğrulanamadı.
- Kaynak: FJ F56, F59 (K1, C2 yetki belgesi, TİO); hukukcularevi (U-ETDS kapsamındaki belge grupları; ikincil kaynak)

**U-ETDS bildirim durumu** — Bildirim zorunlu seferlerin U-ETDS'ye bildirilip bildirilmediği. Kullanıcı: operasyon, uyumluluk.
- Kolonlar: Şirket (yetki belgesi), sefer, plaka, dorse, sürücü, yükleme ve boşaltma il/ilçe, yük cinsi, miktar/birim, tehlikeli madde (UN no), bildirim zorunlu mu, bildirim zamanı, U-ETDS referans no, durum (bildirildi/bekliyor/hata/iptal edildi), hata mesajı.
- Süzgeçler: Ortak süzgeç; durum, tehlikeli madde var/yok, araç.
- Göstergeler: Bildirilmemiş zorunlu sefer adedi, hata oranı. Tehlikeli madde için zorunluluk 01.01.2024 (UND duyurusu); genel eşya taşımasında kapsam ve servis alanları doğrulanamadı (teknik doküman erişilemedi).
- Kaynak: UND tehlikeli madde U-ETDS duyurusu, e-Devlet Yük Taşıma Kaydı Bildirimi (arama özeti); FJ'de U-ETDS geçmiyor

**HGS/OGS geçiş ve ihlalli geçiş raporu** — Otoyol/köprü geçişlerinin sefere/araca bağlanması ve ihlalli geçişin cezaya dönmeden ödenmesi. Kullanıcı: filo, muhasebe.
- Kolonlar: Araç, etiket no, geçiş tarihi-saat, giriş/çıkış gişesi, otoyol/köprü, araç sınıfı, tutar, bağlı sefer, sürücü, ihlalli mi, cezasız son ödeme günü (geçişi izleyen 15 gün), ödendi mi, ceza tutarı, sürücüye rücu.
- Süzgeçler: Ortak süzgeç; araç, otoyol, ihlalli/normal, ödeme durumu, sefere bağlı/bağsız.
- Göstergeler: Km başı otoyol gideri, ihlalli geçiş adedi, ceza ödenen tutar, seferle eşleşmeyen geçiş tutarı. Ceza katı kaynaklarda çelişkili (1 kat / 4 kat), doğrulanamadı.
- Kaynak: FJ F20 (HGS gideri sefere/araca), F62 (HGS kolonu), F95; Hesapkurdu (15 gün cezasız ödeme). Geçiş verisi banka/HGS dökümünden içe aktarılmalı.

### 12. Entegrasyon ve veri kalitesi

**Entegrasyon durum ve hata günlüğü** — Dış sistemlerle veri alışverişinin aksayıp aksamadığı. Kullanıcı: sistem yöneticisi, muhasebe.
- Kolonlar: Entegrasyon (e-belge entegratörü, U-ETDS, telematik, HGS dökümü, yakıt kartı dökümü, banka ekstresi, ZTO Fabrika), şirket, son başarılı çalışma, bekleyen kayıt, hatalı kayıt, hata mesajı, ilgili belge, yeniden deneme sayısı.
- Süzgeçler: Entegrasyon, şirket, durum, tarih.
- Göstergeler: Hatalı kayıt adedi, son başarılı senkrondan bu yana geçen süre.
- Kaynak: FJ F33 (Durumları Güncelle), F37 (kontör); proje Faz 12 (Uyumsoft, ZTO Fabrika entegrasyonu)

**Telematik ↔ sefer ↔ fiş tutarlılık raporu** — Elle girilen km ve yakıtın cihaz verisiyle tutması; kâr raporlarının güvenilirliği. Kullanıcı: filo, iç denetim.
- Kolonlar: Araç, sefer, sefer km (elle), GPS km, fark %, kilometre sayacı sırası bozuk fiş/sefer, telematik yakıt tüketimi, fiş litre, fark; seferde olmadığı hâlde hareket eden araç.
- Süzgeçler: Ortak süzgeç; fark eşiği, araç, sürücü.
- Göstergeler: Km fark %, yakıt fark %, tutarsız kayıt adedi.
- Kaynak: Arvento (Mesafe Bilgileri, Canbus/OBD), Mobiliz (CANbus yakıt); FJ F41 (çıkış/dönüş km). Rapor olarak kaynakta görülmedi.

**Eksik ve hatalı ana veri raporu** — Raporları bozan eksik kayıtların bulunması (devreye almada özellikle). Kullanıcı: sistem yöneticisi, ilgili birim.
- Kolonlar: Kayıt türü, kayıt, eksik/hatalı alan, kural (VKN/TCKN yok, araçsız/sürücüsüz sefer, km girilmemiş sefer, müşterisiz fatura, KDV/tevkifat kodu yok, şirketi atanmamış araç, belge tipi zorunlu ama yok), oluşturan kullanıcı, tarih.
- Süzgeçler: Ortak süzgeç; kayıt türü, kural, kullanıcı.
- Göstergeler: Kural başına hatalı kayıt adedi, devreye alma veri tamlık %.
- Kaynak: FJ F31 (VKN/TCKN yoksa uyarı), F43/F64 (zorunlu belge eksik), F91 (denetim kaydı). Rapor olarak kaynakta görülmedi.

## 4. Plan (ilk taslak)

### Izgara tanımı

Bileşen adı (öneri): ReportGrid. Tek mantık çekirdeği (useGridModel, @tanstack/react-table 8.21.3) + iki görünüm: MUI/AdminLTE (pages/finance/common.tsx DataTable'ın geriye uyumlu genişlemesi) ve ZTO (ZtoDataTable). Mevcut mantık dosyaları taşınır, yeniden yazılmaz: statFilterLogic.ts -> components/grid/facetLogic.ts (tek seçim kipi eklenir), dataTableLogic.ts (Türkçe arama, sıralama, toPageRequest), zto/export (excel/pdf/print/copy), zto/finans/reports/reportDates.ts.

1) Sütun tanımı (isteğe bağlı alanlar; accessor verilmeyen sütun bugünkü gibi çalışır, 94 çağrı kırılmaz)
id, header, accessor(row), kind: text | number | money | qty | date | enum | bool | ref; filter: values | condition | both | false; card: true (kart şeridinde göster); total: sum | avg | count | none; currencyOf (money için para birimi alanı); priority (dar ekranda gizlenme sırası); hidden (varsayılan gizli); sensitive: financial (DA-1 1.25).

2) Süzgeç türleri (sütun başlığındaki huni düğmesi, MUI Popover; ZTO görünümünde .zto-finans sınıfları)
- Değer listesi (her tür): sütunun ayrık değerleri, yanında kayıt sayısı, liste içi arama, Tümünü seç / Temizle, çoklu onay kutusu, boşlar "Belirtilmedi" kovasında. Sıra: çoktan aza; tarih/ay sütununda değere göre azalan.
- Fasetli sayı (ZTO stat-filter kuralı): bir sütunun sayıları kendi seçimini saymaz, diğer süzgeçleri uygular; sayısı 0 olan değer soluk ve seçilemez; veri değişince geçersiz seçim düşer (pruneActive).
- Metin koşulu: içerir, ile başlar, eşittir, boş, dolu. Türkçe harf ve aksan duyarsız (smartSearchTerms).
- Sayı/tutar/miktar koşulu: =, ≠, <, ≤, >, ≥, arasında (iki uç dahil), boş. Tutarda koşul belge dövizi üzerinden; TL karşılığı ayrı sütunsa o sütunda.
- Tarih aralığı: başlangıç-bitiş + hazır seçimler (Bugün, Dün, Bu hafta, Geçen hafta, Bu ay, Geçen ay, Son 30 gün, Bu yıl); ayrıca ay değer listesi (yyyy-MM).
- Enum/durum ve evet-hayır: değer listesi, etiketler sözlükten.
- Birleştirme: bir sütunda ya değer listesi ya koşul (Excel davranışı); sütun içinde VEYA, sütunlar arasında VE. Genel arama kutusu bunlarla VE.
- Kart şeridi (ZTO _StatFilterCards): card:true sütunlar en çok 6 kart; kart ile başlık süzgeci aynı süzgeç durumunu paylaşır (bir yerde seçilen öbüründe işaretli). "N / M kayıt gösteriliyor" ve "Süzgeçleri temizle".
- Etkin süzgeç çipleri: tablonun üstünde "Müşteri: A, B ×"; süzülen sütunun hunisi vurgulu.

3) Sıralama, sütun yönetimi
- Başlığa tıklama artan/azalan/kapalı, Shift ile çok sütunlu, Türkçe harf sırası (localeCompare 'tr').
- Sütun menüsü: göster/gizle onay kutuları, sırayı yukarı/aşağı düğmesi (sürükle-bırak isteğe bağlı; klavyeyle erişilebilir olan düğmedir), ilk sütunu sabitle, varsayılana dön.

4) Toplam satırı ve özet
- tfoot: total tanımlı sütunlarda süzülmüş satırlardan toplam/ortalama/adet; money sütunlarında para birimi başına ayrı toplam satırı (birbirine çevrilmez; TL karşılığı sütunu varsa onun tek toplamı).
- Özet kutuları aynı süzülmüş kümeden hesaplanır (ZTO rapor kiti kuralı).
- İsteğe bağlı gruplu görünüm: bir sütuna göre grup başlığı + alt toplam, aç/kapa (ZTO "Tedarikçiye göre" kipi).

5) Dışa aktarım
- İstemci: Excel (exceljs, düğmeye basınca yüklenir; yalnız görünen sütunlar ve süzülmüş satırlar; sayılar sayı, tarihler tarih hücresi; 1. satırda rapor adı, 2. satırda süzgeç özeti; çok sayfa: veri + özet), CSV, Kopyala (TSV), Yazdır (A4 yatay, süzgeç alanı @media print ile gizli).
- Sunucu: aynı süzgeç parametreleriyle /export ucu (mevcut TableExporter, XLSX/PDF, şirket logolu başlık DA-13 13.8). Sunucu kipindeki listelerde Excel her zaman sunucudan alınır (istemci yalnız o sayfayı görür).
- sensitive:financial sütunlar izinsiz kullanıcıda süzgeç, toplam ve dışa aktarımdan çıkar; sunucu zaten boş döndürür (1.25).

6) Kaydedilmiş görünüm (ZTO'da yok, yeni)
- Durum nesnesi: { v, gridId, columns:[id, visible, order], sort, filters, search, groupBy, pageSize }. Sürüm alanı; artık olmayan sütun kimlikleri yüklemede atılır.
- 1. adım: kişisel, tarayıcıda (localStorage, anahtar grid:{gridId}:{userId}; erişim try/catch) + rapor süzgeç çubuğu durumu URL sorgusunda (paylaşılabilir bağlantı).
- 2. adım: adlandırılmış görünüm, varsayılan işareti, paylaşım KİŞİSEL / ROL / FİRMA; tenant tablosu grid_view(id, grid_id, owner_user_id, name, is_default, share_scope, state jsonb, version, created/updated). Migration Z kimliği yazıldığı anda alınır. Uç: GET/POST/PUT/DELETE /api/v1/grid-views?gridId=.

7) Veri kipleri ve süzgeç sözleşmesi (API)
- İstemci kipi (raporlar): rapor süzgeç çubuğu (dönem, tarih tabanı, şirket/şube/iş yeri, rapora özel seçim) sunucuda uygulanır; dönen satırların tamamı gelir; başlık/kart süzgeci, faset, toplam, Excel tarayıcıda.
- Sunucu kipi (sefer, fatura, hareket gibi uzun listeler):
  GET /api/v1/{kaynak}?page=0&size=50&sort=plannedPickup,desc&q=metin&f=status:in:PLANNED,IN_TRANSIT&f=customerId:in:12,15&f=freightTl:between:1000,5000&f=plannedPickup:between:2026-11-01,2026-11-30&f=note:contains:acil&f=invoiceNo:empty
  İşleçler: in, nin, eq, ne, lt, lte, gt, gte, between, contains, starts, empty, notempty. Değerlerdeki virgül ve iki nokta yüzde kodlanır.
  Yanıt: Spring Page (content, totalElements, number, size) + isteğe bağlı totals { sütun: { TRY: x, EUR: y } } (süzülmüş kümenin tamamı üzerinden).
  GET /api/v1/{kaynak}/facets?col=customerId&limit=200&fq=arama&<aynı f= süzgeçleri, col'un kendi süzgeci hariç> -> { values:[{value,label,count}], nullCount, truncated }.
  GET /api/v1/{kaynak}/export?format=XLSX|PDF&cols=id1,id2&<aynı süzgeçler>.
- Backend ortak parçası: GridQuery ayrıştırıcı + kaynak başına beyaz liste (sütun id -> SQL ifadesi, tür, süzülebilir mi, mali mi). Kapsam (company_id, LIMITED iş yeri) her zaman sunucuda ve süzgeçten önce; beyaz listede olmayan alan 400. Bugün her uç kendi @RequestParam'ını okuyor (46 dosyada Pageable); Specification mı yerel SQL mi kullanılacağı uç başına doğrulanmalı.
- Ön yüz: usePaging/toPageRequest bir filters haritasıyla genişler; başlık süzgeci sunucu kipinde istek atar (300 ms gecikmeli).

8) Performans sınırları (ölçümle kesinleşecek; 75 araçlık firmada dönem hacmi doğrulanamadı)
- İstemci kipi üst sınırı: 60.000 satır (ZTO tasarım belgesi ve mevcut ekstre sınırı). Aşılırsa sunucu 422 RESULT_TOO_LARGE döner, ekranda "dönemi daraltın" uyarısı.
- Faset ve toplam hesabı süzgeç değişiminde gecikmeli (150–200 ms), bellekte sütun başına bir kez dizinlenir; hedef 60.000 satır × 6 süzgeçli sütunda 200 ms altı (doğrulanamadı).
- DOM'a yalnız sayfa basılır (10/25/50/100); "Tümü" seçeneği 2.000 satırla sınırlı ya da sanal kaydırma.
- Değer listesi en çok 500 değer gösterir, fazlası için arama.
- Sunucu kipi: size en çok 200 (mevcut kârlılık sınırı), facets limit 200, export 10.000 satır (mevcut TableExporter); facets ve liste için hedef 1 sn altı, süzülen sütunlara dizin.

9) Erişilebilirlik: aria-sort, huni düğmesinde aria-haspopup ve aria-pressed, Enter/Space seçim, sonuç metni aria-live (ZtoStatFilterCards'taki gibi), açılır menüde odak tuzağı ve Esc.

### Yayılım

Sıra (her adım bir öncekine dayanır):

G0 — Çekirdek (DA-T T3 ile aynı iş, E1'den önce): T3'ün "tablo yüzeyi" ortak bileşeni bu ızgaranın MUI/AdminLTE görünümü olarak yazılır; ayrı bir tablo işi açılmaz. statFilterLogic.ts ortak klasöre taşınır (FinanceReportList yalnız içe aktarma yolunu değiştirir), useGridModel, başlık süzgeci, kart şeridi, toplam satırı, istemci Excel, ReportFilterBar (pages/reports/components.tsx PeriodFilter'ın yerine). T3 pilotundaki "kârlılık raporu" ekranı ızgaranın ilk kullanıcısıdır ve onaya bu haliyle sunulur.

G1 — E1 (istemci kipi, eldeki veriyle): Kârlılık (R.12 kırılımları), Sefer kâr listesi (R.11), Faturalanmamış seferler (R.17), Araç envanteri (R.27), Belge takvimi (R.63), MUI yaşlandırma (R.50), Günlük ödeme/tahsilat (R.54), Yakıt alım dökümü (R.31), Eksik ana veri (R.68). Sefer listesi (DA-1 1.14) bu adımda mevcut sunucu süzgeçleriyle ve yeni sütun/alt toplamla çıkar; değer listesi sayıları sunucu kipine kalır. Kişisel görünüm (localStorage) ve URL durumu bu adımda.

G2 — E2 (sunucu kipi): GridQuery ayrıştırıcı, facets ve export uçları; önce Sefer dökümü (R.10), sonra fatura listesi, e-belge listesi (R.61), banka/kasa hareketleri (FundTransactionsPage zaten sunucu kipinde, yalnız f= ve facets eklenir). ExportReport enum'u genel export ucuna dönüşür; logolu PDF başlığı (13.8).

G3 — E3: DA-7, DA-8, DA-9, DA-11 ile gelen raporlar doğrudan ızgarayla yazılır (R.24–R.26, R.31–R.44, R.48–R.60). Adlandırılmış ve paylaşılan görünüm (tenant tablosu) bu adımda.

G4 — E4 (DA-T T4 ile): kalan MUI listeleri (56 dosya, 94 DataTable çağrısı) T4'ün sayfa kümeleriyle birlikte; her ekranda sütunlara accessor/kind/total eklenir, elle yazılmış üst süzgeçler (63 dosya) ReportFilterBar'a ya da başlık süzgecine taşınır. Bir ekran bir kez elden geçer.

ZTO finans ekranlarıyla ilişki
- ZtoDataTable aynı çekirdeği kullanır; DOM ve .zto-finans sınıfları değişmez. 24 ZtoDataTable kullanıcısı ve 4 sunucu kipli ekran geriye uyumlu kalır.
- ZTO Fabrika'da sütun başlığı süzgeci yok; ZTO'nun süzgeç yapısı kart şeridi + rapor süzgeç çubuğu + kapsam menüsüdür. "Birebir görünüm" kuralı gereği ZTO ekranlarında varsayılan olarak yalnız ZTO'da karşılığı olan kart şeridi açılır (ZtoStatFilterCards aynı mantıkla); başlık süzgeci ZTO ekranlarında prop ile kapalı gelir, açılması ürün sahibi kararına bağlı (açık soru 1).
- ZTO kapsam menüsü (_ScopeFilter) karşılığı ZtoBranchMultiSelect'tir; ReportFilterBar'ın şube/iş yeri parçası onun mantık dosyasını kullanır.
- ZTO Finans Raporları listesi (tek kart kullanıcısı) taşımadan sonra ilk regresyon testidir; ZTO finans uçtan uca testleri G0 sonunda koşulur.

DA-T ile ilişki
- DA-R, DA-T T3'e bağlı (02 tablosundaki "Önce gereken"). Izgara T3'ün içinde yazılırsa T4'ün "Rapor sayfaları: süzgeç kutusu, özet sırası, tablo kutusu" kümesi doğrudan ReportFilterBar + özet kutuları + kutulu ReportGrid olur.
- T2 sonrası yazılan her yeni rapor AdminLTE diliyle ve bu ızgarayla yazılır; eski MUI rapor ekranları G1'de bir kez dönüşür.

### Mevcut plan satırlarıyla birleşme

Kural: veri işi kendi fazında kalır (alan, kayıt, hesap); rapor ekranı, sütunlar, süzgeç ve çıktı DA-R'ye geçer. 02'deki satırlara "rapor: DA-R R.x" notu düşülür, satırlar silinmez.

- 1.6 (faturasız sefer tahmini, araç kırılımında dorse): hesap DA-1'de kalır; ekranı R.11 sefer kârlılık, R.12 kırılımlı kârlılık, R.24 araç kârlılık, R.18 dorse kullanım.
- 1.24 (müşteri sefer icmali / mutabakat PDF'i): R.53 cari ekstre, mutabakat ve sefer icmali; logolu başlık R.3.
- 1.27 (tonaj kolonu, yükleme/teslim noktası kırılımı): R.12; nokta kartı verisi 1.18'de kalır.
- 7.10 (dökümler, maliyet ve yakıt raporlarının Excel/PDF'i): R.1 istemci Excel + R.3 sunucu Excel/PDF; ayrı iş olarak kapanır, R.24, R.25, R.31, R.32, R.39 bu altyapıyla çıkar.
- 7.15 (birleşik araç kârlılık): R.24; mevcut araç maliyet raporu (/fleet/reports) ve kârlılık VEHICLE/OWNERSHIP kırılımı bunun içine alınır.
- 7.16 (boş dönüş oranı, atıl km maliyeti): veri DA-7'de; rapor R.13.
- 7.17 (rakip sefer raporları): rota-yük listesi -> R.10 görünümü; gönderici/alıcı tonaj ve tonaj × fiyat -> R.12; sürücü kırılımlı kârlılık -> R.41; akaryakıt alım raporu -> R.31; tedarikçi ekstresinde plaka -> R.53 (ve R.34 mutabakat).
- 7.18 (ana pano grafikleri): R.6 yönetim KPI panosu; zaman serisi uçları bu satırla yazılır.
- 9.5 (maaş performansı raporu): R.41; veri 9.2–9.4, 9.8'de kalır.
- 11.12 (kasa bazlı alt toplam, PDF/Excel): R.54; alt toplam R.1'in gruplu görünümüyle, PDF R.3 ile.
- 13.2 (Excel/PDF'in tüm rapor ve listelere yayılması): R.3 + rollout G2/G4; ExportReport enum'u genel export ucuna dönüşür.
- 13.8 (logolu PDF başlığı, MUI raporlarında ortak süzgeç seti ve alt toplam): logolu başlık R.3, ortak süzgeç R.2, alt toplam R.1.

Ayrıca birleşenler: 1.14'ün süzgeç ve alt toplam kısmı R.1/R.10 ile aynı bileşenle yazılır (sefer listesi = R.10'un sunucu kipli görünümü). Operasyon göstergeleri (/reports/operations) R.6 ve R.14'e, sürücü performansı (/reports/fleet) R.40'a, MUI ve ZTO iki yaşlandırma R.50'ye, MUI forecast ve ZTO cash-flow R.52'ye (11.4), MUI ve ZTO günlük rapor R.54'e, gümrük transit listesi R.19'a, CRM kazanma oranı R.21'e katılır.

### Açık sorular

- ZTO finans ekranlarına (ZTO Fabrika'da sütun başlığı süzgeci yok) Excel tarzı başlık süzgeci eklensin mi, yoksa 'birebir görünüm' kuralı gereği ZTO ekranlarında yalnız ZTO'daki kart şeridi mi kullanılsın?
- Kaydedilmiş görünüm kişisel (tarayıcıda) yeterli mi, yoksa rol/firma ile paylaşılan görünüm (tenant tablosu ve migration) E3'te mi gerekli?
- Müşterinin aylık hacmi nedir (sefer, yakıt fişi, cari hareket satırı)? İstemci kipinin üst sınırı (ZTO 60.000) ve hangi listelerin sunucu kipinde olacağı buna göre kesinleşir.
- Müşteri uluslararası sefer ve müşteri malı depolama yapıyor mu? R.19 ve R.69'un önceliği (E4/E6) buna göre değişir.
- Arvento API'si hangi verileri veriyor (rölanti, hız ihlali, CANbus yakıt/depo seviyesi, takograf süreleri)? R.26, R.30, R.33, R.45, R.67'nin kapsamı buna bağlı.
- Yönetim gelir tablosu ve km maliyetinde sabit giderler (sigorta, MTV, amortisman, genel gider) araçlara ve aylara nasıl dağıtılsın: km'ye göre mi, eşit mi; masraf merkezi kavramı istenir mi?

## 5. Denetim

**Sonuç:** Plan kapsam olarak güçlü: katalogdaki rapor gruplarının neredeyse tamamı R.1–R.69'a girmiş. Revizyonla onaylanabilir, ama bu haliyle yürütülmemeli. (1) Durumlar: 9 satır EKSIK işaretli ama kodda kısmen var: R.8, R.25, R.30, R.35, R.39, R.42 ve R.61 kesin, R.66 kısmen, R.34 sınırda. R.56 VAR değil KISMI. R.5 için 'sunucu zaten boş döndürür' yanlış; 1.25 hiç yok. Birçok bağımlılık notu da var olan veriyi görmüyor: trailer_id, border_crossing, road_permit, tariff, geofence_event, import_row, account_document_tax. (2) Öncelik: E1 ve E2 satırlarının çoğu E3/E4 fazlarına bağlı; R.1'in T3 bağımlılığı E1'e girmiyor. Satırlar 'eldeki veriyle' ve 'sonraki eşik' diye bölünmeli. (3) Eksik raporlar: müşteri talep karşılama, zimmet listesi, araç × sürücü listesi, lane analizi, yakıt anlaşma fiyatı, günlük araç durumu, backlog ve iptal, tonaj/fire farkı, denetim günlüğü, şube kârlılığı, geçiş belgesi kotası, banka ekstresi eşleşmesi, hedef/bütçe. merge_existing'de 2.7, 6.10, 7.1, 7.2, 7.6, 7.14, 8.5, 9.10 ve 11.8 eksik. (4) Izgara tanımı ZTO'dan dört noktada sapıyor: kart varsayılanı tek seçim; tıklamada diğer kartların seçimini silme; sayıların aramadan bağımsız olması; sıranın kurulumda donması. İstemci kipi bugünkü 200'lük sayfa sınırıyla çalışmaz. Sunucu kipi için dört konu çözülmeli: f= kodlama hatası, mali sütunlara süzgeç, sıralama ve faset ile sızıntı, Türkçe arama ve sıralamada kipler arası tutarsızlık, toplu facets ucu. 60.000 sınırı ZTO'da 422 değil kesme davranışıdır. Kanıtlar: backend/src/main/java/org/ece/blackrose/reporting/web/ReportController.java, reporting/service/ReportService.java, fleet/service/FleetInsightService.java, fleet/web/FleetDtos.java, integration/web/IntegrationController.java, resources/application.yml, db/migration/tenant/V7, V9, V10, V13, V28; frontend/src/zto/finans/pages/reports/statFilterLogic.ts, ZtoStatFilterCards.tsx, frontend/src/zto/components/dataTableLogic.ts, frontend/src/pages/finance/common.tsx; ZtoFabrika wwwroot/js/stat-filter.js, Views/Shared/_StatFilterCards.cshtml.

### Eksik raporlar (DA-R'ye eklendi)

- Müşteri araç talebi karşılama (katalog grup 3): talep, istenen araç tipi ve tarihi, karşılandı mı (öz filo/taşeron/red), red nedeni, atama süresi. Planda yalnız R.23 içinde bir yüzde olarak geçiyor. Veri DA-12 12.3 (gelen talep kutusu) ile gelir; F88 müşteri portalı ise 02'de 'Seçilmedi'.
- Zimmet listesi ve raporu (DA 8.5: araç, sürücü, kategori, durum süzgeci, tutanak ve liste çıktısı): zimmet planda yalnız R.25 ve R.39'da bir sütun. 8.5 merge_existing'de de yok.
- Araca göre sefer listesi ve araç × sürücü kırılımı (DA 7.2): ne bir R satırı ne de merge_existing'de var. R.10'un görünümü olarak açıkça yazılmalı.
- Güzergâh (lane) analizi (katalog grup 2): R.12'de güzergâh yalnız bir kırılım. Hat başına ortalama transit süre, zamanında %, dönüş yükü bulma oranı ve öz filo/taşeron payı yok.
- Yakıt fiyatı ve anlaşmalı istasyon uyumu (katalog grup 5): anlaşmalı indirim, beklenen birim fiyat, fark tutarı, anlaşma dışı alım %. R.32'de yalnız TL/L var.
- Müşteri kârlılığı (katalog grup 3): R.12'nin müşteri kırılımında ortalama vade, fiili tahsil süresi, açık bakiye ve faturalanan bekleme ücreti yok. R.51 ile birleşik bir görünüm gerekir.
- Geçiş belgesi (road permit) kota ve kullanım raporu: veri zaten var (V9 road_permit.quota, permit_usage) ama R.19'da yalnız 'transit belge' yazıyor. Uluslararası taşımada kota bitişi seferi durdurur.
- Günlük araç durumu / boştaki araçlar (dispeçerin sabah listesi): araç, sürücü, son konum, boş/yüklü/serviste, kaç saattir boşta, sonraki yük. R.16 yalnız yoldaki seferleri, R.26 yalnız dönem toplamını veriyor.
- Planlanmamış yük ve iptal raporu: araç atanmamış sipariş ve seferler (backlog), iptal edilen sefer ve talepler ile nedenleri. KpiReport'ta yalnız cancelled sayısı var.
- Yükleme ve boşaltma tonaj farkı (fire/kantar farkı): yükleme kantarı ile teslim kantarı farkı, tolerans, müşteriye yansıtılan tutar. Dökme yük taşıyan filoda zorunludur; müşterinin yük tipi doğrulanamadı.
- Kullanıcı işlem/denetim günlüğü raporu (FJ F91; audit_log tablosu var): fiyat ve tutar değişiklikleri, ters kayıtlar, silmeler; kim, ne zaman, eski ve yeni değer. R.22'deki 'onaylayan' sütunu bu kaynağa dayanır.
- Şube/iş yeri kârlılığı: kiracıda Şirket → Şube → İş yeri yapısı var ama R.7 yalnız şirket kolonlu, R.12 kırılımlarında da şube yok. Kârlılık sorgusu bugün de yalnız branchId süzüyor.
- Banka ekstresi eşleşmemiş satırlar (mutabakat): bank_statement_line UNMATCHED/MATCHED/IGNORED var. Hiçbir R satırında, R.66 dahil, açıkça yok.
- Hedef/bütçe karşılaştırması: katalogdaki KPI panosunda 'hedef' kolonu var. R.6'da da yok, hedef tanım tablosu için de plan satırı yok.

### Yanlış durum ve bağımlılıklar (DA-R'de düzeltildi)

- R.8 EKSIK → KISMI. Kanıt: GET /fleet/reports/vehicle-costs araç başına bakım, onarım, lastik, yakıt, genel masraf, L/100 km ve costPerKmTl döndürüyor (backend/src/main/java/org/ece/blackrose/fleet/web/FleetDtos.java:174-186, FleetInsightService.vehicleCosts; ekran pages/fleet/FleetReportsPage.tsx:23). Eksik olanlar: başabaş, sabit/değişken ayrımı, filo ortalamasından sapma.
- R.35 EKSIK → KISMI. Kanıt: VehicleExpense nextDueDate/nextDueKm alanları ve /fleet/reminders, MAINTENANCE_DATE ve MAINTENANCE_KM hatırlatmalarını gecikti işaretiyle üretiyor (FleetInsightService.java:133-181, FleetTypes.ReminderType). Eksik olanlar: bakım türü kataloğu ve PM uyum yüzdesi.
- R.61 EKSIK → KISMI. Kanıt: edocument tablosu (V10; status SENT/ACCEPTED/REJECTED/CANCELLED, message), GET /integration/e-documents, refresh/cancel uçları, EDocumentStatusJob ve ön yüzde pages/integrations/EDocumentsPage.tsx var. Eksik olanlar: gelen e-fatura ve e-irsaliye eşleşmesi.
- R.30 EKSIK → KISMI. Kanıt: geofence_event (ENTER/EXIT; vehicle_id, shipment_id), GET /integration/gps/events ve pages/integrations/GpsPage.tsx ile 'bölge giriş-çıkış' dökümü var. Hız, rölanti ve ani fren yok.
- R.66 EKSIK → KISMI. Kanıt: her entegrasyonun durumu kendi tablosunda tutuluyor: edocument.status/message, import_row.status/message (V10), bank_statement_line UNMATCHED/MATCHED/IGNORED. Ekranları EDocumentsPage, ImportsPage ve banka satırları. Tek birleşik günlük yok.
- R.42 EKSIK → KISMI. Kanıt: POST /fleet/drivers/{id}/advances (DriverAdvanceService), trip_cost PER_DIEM (ShipmentTypes.CostKind), driver_expense (V13) ve pages/operations/DriverExpenseReviewPage.tsx var. Mahsup ve açık bakiye raporu yok.
- R.39 EKSIK → KISMI (sınırda). Kanıt: sürücünün cari hesabı var (FleetDtos.DriverResponse.accountId), avans ve masraf bu cariye yazılıyor ve cari ekstresinden görülebiliyor. driver_expense sefere bağlı. Tek kronolojik liste yok.
- R.25 EKSIK → KISMI (sınırda). Kanıt: /fleet/expenses?vehicleId= ve /fleet/vehicles/{id}/fuel-consumption (km zinciri, L/100 km, anomali) VehiclesPage.tsx:229'da gösteriliyor. Sefer, geçiş ve zimmet ile birleşik döküm yok.
- R.56 VAR → KISMI. Kanıt: BalanceSheetPage, CashFlowPage ve FxDifferenceReportPage'de dışa aktarım yok; zto/finans/pages altında export kullanan dosyalar arasında bu üçü yok. Satırın kendi metni de 'Excel'i olmayanlara eklenir' diyor, yani iş kalmış.
- R.55 VAR kalabilir, ancak 'bu ay vadesi gelen' ve 'portföy toplamı' göstergesi doğrulanamadı. Çek ve senet ayrı ekranlarda (ChecksPage, BillsPage); alınan, verilen, çek ve senet tek portföyde birleşmiyor.
- R.5 EKSIK doğru, ama grid_spec'teki 'sunucu zaten boş döndürür (1.25)' yanlış. Backend'de mali alan gizleme izni hiç yok (FINANCIAL/PRICE/COST izni yok; ReportDtos.ProfitRow revenue/cost/margin'i koşulsuz döndürüyor).
- R.18 bağımlılığı: 'DA-1 1.6 (dorse kırılımı)' gerekmiyor. shipment_leg.trailer_id (V7) ve VehicleKind.TRAILER zaten var; çekici-dorse eşleşmesi bugünkü veriden çıkar.
- R.19 bağımlılık notu kısmen yanlış: 'CMR/sınır alanları için plan satırı yok' deniyor ama border_crossing (gate, direction, crossed_on, trip_cost_id), road_permit ve permit_usage (V9) var, CostKind.BORDER_FEE de var. Gerçekten eksik olanlar yalnız CMR ve TIR karnesi no.
- R.15 bağımlılığı eksik yazılmış: tariff.waiting_hourly_fee ve extra_stop_fee, geofence_event ENTER/EXIT ve driver_event (occurred_at, konum) var. Bekleme süresi ve ücreti kısmen bugünkü veriden hesaplanabilir.
- R.22 bağımlılığı: tariff ve tariff_line (unit_price, vehicle_type, fuel_surcharge_percent, min_amount) ile pages/crm/TariffsPage.tsx var. Tarife tarafı hazır, eksik olan sefer ve fatura ile karşılaştırma.
- R.31 ve R.65 bağımlılığı: kart içe aktarımı zaten var (ExpenseImportService: FUEL kaydı vehicle_expense, TOLL kaydı trip_cost TOLL; import_row plate/liters/odometer/vehicle_id/shipment_id/status). DA-13 13.5 yalnız sağlayıcı biçimine uyarlama; bu satırlar için önkoşul değil.
- R.34 EKSIK → sınırda KISMI. Fiş tarafı import_row'da plaka, litre, tutar, eşleşme ve mükerrer sayısıyla duruyor (V10 import_batch.duplicates). Dağıtıcı faturasıyla eşleşme yok.
- R.60 EKSIK doğru, ama veri hazır: account_document_tax (vat_rate, vat_amount, withholding_amount) ve tax_rate tablosu var. Yalnız rapor ekranı eksik; DA-6 6.14'e bağımlılık doğrulanamadı.
- R.12 KISMI doğru, kapsamı daha dar: /reports/profitability yalnız INVOICED/CLOSED seferleri planned_pickup tarihine göre ve yalnız branchId ile süzüyor (ReportService.java:53-69, ReportController.java:103-114). companyId ve tarih tabanı seçimi yok, gönderen, alıcı ve ürün kırılımı da yok.
- R.47: 'komisyon' kolonu ve iş modeli, 02'deki 'Piyasa aracı / komisyon modeli — Seçilmedi (F49, F51, F78)' kararıyla çelişiyor. Kolon çıkarılmalı ya da karar yeniden açılmalı.
- Öncelik ve bağımlılık uyumsuzluğu (E1): E1 satırları sonraki eşiklerin fazlarına bağlı. R.1 DA-T T3'e bağlı ama E1 yalnız T1–T2 istiyor (04 §T3 'paralel'). R.27 DA-11 11.6'ya (E3), R.31 DA-7 ve DA-10 10.14'e (E3/E5), R.50 ve R.54 DA-11'e (E3), R.53 DA-11 11.11 ve DA-7 7.17'ye (E3), R.63 DA-7 7.12/7.13 ve DA-11 11.10'a (E3), R.17 DA-6 6.11'e (E2) bağlı. Bu satırlar 'E1 = eldeki veriyle kısım' ve 'kalan = sonraki eşik' olarak ikiye bölünmeli.
- Öncelik ve bağımlılık uyumsuzluğu (E2/E3): R.9, R.11, R.40 ve R.47 E2'de ama DA-7 ya da DA-9'a (E3) bağlı. R.23 E3'te ama DA-12 12.3'e (E4), R.65 E3'te ama DA-13 13.5'e (E4) bağlı.
- merge_existing eksik: 2.7 (sefer listesinde araç ve sürücü süzgeci), 6.10 (e-belge listesinde süzgeç ve sütunlar), 7.1 (araç dökümü → R.25), 7.2, 7.6 (şoför dökümü → R.39), 7.14 (gider-sarfiyat listesi → R.36), 8.5 (zimmet listesi), 9.10 (puantaj Excel dökümü → R.43) ve 11.8 (büyük liste performansı → grid §8) DA-R'ye bağlanmamış.

### Izgara tanımındaki sorunlar

- ZTO kartlarında varsayılan kip TEK seçimdir; çoklu seçim yalnız multi: true verilince açılır (ZtoFabrika wwwroot/js/stat-filter.js:228-229). Plan başlık süzgecini her zaman çoklu onay kutusu, kartı ise aynı süzgeç durumu olarak tanımlıyor. Tek seçimli kart ile çoklu başlık aynı sütunda çelişir; kip sütun tanımında olmalı ve iki görünüm aynı kipi kullanmalı.
- ZTO'da çoklu kipte bir değere tıklamak, sayısı 0'a inen DİĞER kartların seçimlerini sessizce siler (statFilterLogic.ts toggleMulti → pruneActive; stat-filter.js:398, 426). Plan yalnız 'veri değişince geçersiz seçim düşer' diyor. Tıklamadaki bu silme koşul süzgeçlerine uygulanamaz. Sunucu kipinde de her tıklamada süzülen her sütun için ayrı bir facets isteği gerektirir. Davranış açıkça seçilmeli; öneri: sunucu kipinde silmek yerine seçili ve 0 sayılı değeri göstermek.
- ZTO faset sayıları arama kutusundan bağımsızdır (ZtoStatFilterCards.tsx:37; stat-filter.js sayıyı allRows üzerinden hesaplar, search:'applied' yalnız sonuç metninde). Plan aramayı süzgeçlerle VE bağlıyor ama sayılara girip girmediğini söylemiyor. Başka sütundaki koşul süzgeçlerinin (içerir, arasında) sayıları daraltıp daraltmadığı da tanımsız; ZTO'da koşul süzgeci yok.
- ZTO kart sırası kurulumda bir kez hesaplanır, sayılar değiştikçe değerlerin yeri değişmez (statFilterLogic.ts:85-88). Planda yalnız 'çoktan aza' yazıyor, sıranın veri yüklenince donduğu belirtilmeli. Ayrıca ZTO kartında ikon ve renk teması var (StatFilterCard(key, label, icon, tone, ValuesDescending)). Sütun tanımında karşılığı yok; card:true yetmez, cardIcon, cardTone ve valuesDescending gerekir.
- 'En çok 6 kart' ZTO kuralı değil: _StatFilterCards.cshtml'de sınır yok, OrdersReport'ta 6 kart olması yalnız kullanımdan. Kart ve başlık süzgecinin ortak durumu da StatActive biçiminde (Record<anahtar, değer[]>) yalnız değer listesi taşıyor. Sütunda bir koşul süzgeci etkinken kartın nasıl görüneceği (kapalı mı, belirsiz mi) tanımsız.
- Değer listesi 'her tür' için öneriliyor. ZTO değerleri metne çevirip boşlukları sadeleştirerek anahtar yapar (cleanValue). Tutar ve miktar sütunlarında neredeyse her değer ayrıdır; bu yüzden sunucu facets limit 200 ile anlamsız ve truncated olur. Faset yalnız düşük kardinaliteli türlerde (enum, ref, bool, ay kovası) açılmalı. Sınırlar da tutarsız: istemcide 500 değer, sunucuda limit 200.
- Tarih sütununda hem ay değer listesi hem tarih aralığı öneriliyor; bu, planın kendi 'bir sütunda ya değer listesi ya koşul' kuralıyla çelişiyor. Tutar koşulu 'belge dövizi üzerinden' dendiği için tek sütunda TRY ve EUR satırları karışınca '> 1000' anlamsız olur. Para birimi süzgeci zorunlu tutulmalı ya da koşul para birimi başına uygulanmalı.
- İstemci kipi ile mevcut uçlar uyuşmuyor: Spring genelinde max-page-size 200 (backend/src/main/resources/application.yml:38), /reports/profitability MAX_PAGE_SIZE 200 ile sunucuda sayfalıyor (ReportController.java:65, 113), /fleet/expenses ve /fleet/vehicles Pageable ve tarih süzgeçsiz. G1'deki 'eldeki veriyle istemci kipi' R.11, R.12, R.27 ve R.31 için yeni sayfasız uçlar olmadan çalışmaz.
- toPageRequest 'Tümü' (-1) seçeneğini 1000'e çeviriyor (zto/components/dataTableLogic.ts:419) ama Spring bunu sessizce 200'e kırpıyor; bugün de var olan bir hata. Plandaki 'Tümü 2.000 satır' sunucu kipinde mümkün değil.
- 60.000 satır ZTO'da 422 değil, kesme davranışıdır: FrWarehouse.MaxStatementRows aşılınca Truncated döner ve 'Ekstre {0} satırla sınırlandı' uyarısı çıkar (financeReportLogic.ts:52, 804). Bu sınır da yalnız ekstreye özgü. Projede iki davranış birlikte var: günlük rapor 422 RESULT_TOO_LARGE, FinanceReport kesme. Izgara için biri seçilmeli; '60.000 = ZTO tasarım değeri' gerekçesi ekstre dışına genellenemez.
- Sıralama ve arama iki kipte farklı sonuç verir. İstemci localeCompare('tr') ve smartSearchTerms ile Türkçe harf ve aksan duyarsız çalışıyor; backend aramaları ise düz lower()/ilike (AccountRepositories.java:87, ExpenseRepositories.java:280). Türkçe İ/ı dönüşümü ve unaccent yok, veritabanı collation ayarı doğrulanamadı. Sunucu tarafında contains/starts ve sort için normalleştirme kuralı tanımlanmalı.
- f= biçiminde 'değerdeki virgül ve iki nokta yüzde kodlanır' çalışmaz: Spring parametreyi bir kez çözer, %2C virgüle döner ve ayrıştırıcıda bölünür. Ya çift kodlama ya kaçış karakteri ya da JSON/tekrarlanan parametre gerekir. Örnekteki 'customerId:in:12,15' da yanıltıcı; kimlikler UUID.
- Güvenlik açığı: mali sütun yalnız yanıtta boşaltılırsa yetmez. İzinsiz kullanıcı f=freightTl:between, sort=freightTl, facets?col=freightTl veya totals ile değeri ikili aramayla çıkarabilir. Beyaz listede mali sütunlarda süzgeç, sıralama, faset ve toplam izinsiz kullanıcı için 403/400 olmalı. 1.25 için bugün hiçbir mekanizma yok.
- Sunucu kipinde kart şeridi (6 sütun) her süzgeç değişiminde 6 ayrı /facets isteği demek; toplu bir cols=a,b,c ucu tanımlanmalı. Gruplu görünüm ve grup alt toplamı sunucu kipinde sayfalar arası toplam ister. Plan bunu yalnız istemci kipinde ya da totals'te tanımlıyor, sunucu kipinde gruplamanın yasak mı yoksa ayrı bir uç mu olduğu belirsiz.
- Mevcut Column<T> yalnız header, align ve render taşıyor (pages/finance/common.tsx:565-569), id yok; başlıklar da t() ile çevrilmiş metin. Gizle/sırala, kaydedilmiş görünüm ve URL durumu kararlı bir id ister. 94 çağrı (56 dosya, doğrulandı) id verilmeden bu özelliklere katılamaz; 'kırılmaz' ancak bu özellikler kapalıyken doğru.
- Sunucu dışa aktarımı plandaki sözleşmeyi karşılamıyor: TableExporter sütun seçimi (cols=) almıyor, tarihi metin yazıyor, tek sayfa ('Rapor') üretiyor, para birimi başına toplam ve süzgeç özeti satırı yok. 10.000 sınırı TableExporter'da değil ReportController.EXPORT_LIMIT'te ve kesilme kullanıcıya bildirilmiyor (ReportController.java:66, 248-254).
- Kapsam süzgeci: plan şirket/şube/iş yeri diyor ama shipment tablosunda company_id yok (V7); şirket süzgeci branch → company birleşimiyle yazılmalı. Kârlılık ve KPI uçları yalnız tek branchId alıyor; tarih tabanı sabit planned_pickup (ReportService.java:69, 222).
- G0'da statFilterLogic.ts'yi taşıyıp FinanceReportList'in içe aktarma yolunu değiştirmek, 04 §T3'teki 'sayfaların içe aktarma satırları değişmez' kuralıyla çelişiyor; eski yolda yeniden dışa aktarım bırakılmalı. Izgaranın tamamını T3'e koymak T3'ün 1,5–2 haftalık tahminini ve E1 bağımlılığını büyütür.
- localStorage anahtarı grid:{gridId}:{userId} kiracı kodu içermiyor; aynı tarayıcıda iki kiracıya giren kullanıcı için çakışma riski düşük ama sıfır değil. Doğrulanamayan sayımlar: '63 dosya elle yazılmış üst süzgeç' doğrulanamadı. Doğrulananlar: 46 Pageable dosyası, 24 ZtoDataTable kullanıcısı, 4 sunucu kipli ZTO ekranı (manualPagination: FundTransactionsPage, SettlementListPage, FundStatementTab, TransfersTab), tek kart kullanıcısı FinanceReportList.
