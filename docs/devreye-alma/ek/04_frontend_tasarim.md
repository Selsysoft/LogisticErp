# Ek 4 — Madde 6: Frontend görünümü (derinlik / ayrışma)

> Ham doğrulama kaydı (2026-11-19). İki geçişli incelemeden çıkmıştır: ilk denetçi kodu okuyup bulgu yazdı, ikinci denetçi her bulguyu çürütmeye çalıştı. Metinlerdeki "önceki denetçi" ifadesi ilk geçişi kasteder. Ekranlar tarayıcıda denenmedi, test çalıştırılmadı. Özet ve plan için: [03_MUSTERI_TALEPLERI.md](../03_MUSTERI_TALEPLERI.md), [02_DEVREYE_ALMA_FAZLARI.md](../02_DEVREYE_ALMA_FAZLARI.md).

Büyüklük: S = 1 güne kadar, M = birkaç gün, L = 1–2 hafta, XL = daha büyük. Yollar depo köküne göredir.

## Özet tablo

| No | Durum | Büyüklük | Alt iddia |
|---|---|---|---|
| 6.1 | KISMİ | M | Tema: MUI görünümü tek bir tema dosyasından merkezi olarak değiştirilebiliyor; renk, tipografi, gölge, köşe ve boşluk token'ları tanımlı; koyu tema var. |
| 6.2 | VAR | M | Uygulama kabuğu (üst çubuk + yan menü) tek ortak bileşen; kabuk değişikliği tek yerden yapılabiliyor. |
| 6.3 | KISMİ | S | Sayfa başlığı ve modül sekmeleri ortak bir bileşenden geliyor. |
| 6.4 | KISMİ | M | Kart/bölüm (section) yapısı ortak bileşen; bölümlerin yüzeyi ve başlık hiyerarşisi merkezi olarak değiştirilebiliyor. |
| 6.5 | KISMİ | M | Tablo sarmalayıcı ortak bileşen; tablo yoğunluğu, zemin ve sayı hizası merkezi olarak değiştirilebiliyor. |
| 6.6 | KISMİ | M | Form düzeni ortak bileşen; form görünümü merkezi olarak değiştirilebiliyor. |
| 6.7 | VAR | S | Boş durum, yükleme ve hata gösterimi ortak bileşen. |
| 6.8 | KISMİ | M | Sayısal veriler (tutar, KPI, bakiye) tipografik olarak öne çıkıyor ve bu merkezi olarak yönetiliyor. |
| 6.9 | KISMİ | — | Sayfa envanteri: MUI ve ZTO ekran sayıları, Paper/Card/Table'ın doğrudan ve satır içi sx ile kullanım yoğunluğu. |
| 6.10 | KISMİ | — | Müşterinin 'sayfalar çok düz, veriler birbirinden ayrışmıyor' gözlemi kodda karşılık buluyor. |
| 6.11 | KISMİ | S | ZTO finans ekranları kendi CSS'iyle ayrı bir görsel dilde duruyor; yeni MUI tasarımı bunlara dokunmadan uygulanabilir. |
| 6.12 | KISMİ | S | Sürücü PWA'sının görsel dili ayrı. |
| 6.13 | KISMİ | M | Grafik kütüphanesi, ikon seti ve yazı tipleri merkezi ve yerel (CDN'siz) yönetiliyor. |
| 6.14 | KISMİ | M | Görsel regresyon / e2e testleri yeniden tasarımı güvenceye alıyor ve tasarım değişikliğinden az etkileniyor. |
| 6.15 | EKSİK | L | Tasarım seçim süreci için altyapı var: aynı temsilî sayfalar birkaç görsel yönle çalışan prototip olarak yan yana gösterilebiliyor. |
| 6.16 | KISMİ | XL | Seçilen görsel yön tüm MUI sayfalarına tema + ortak bileşen katmanıyla, en az sayfa dokunuşuyla yayılabilir. |
| 6.17 | KISMİ | S | Müşterinin 'AI görünümü' dediği görsel imzalar kodda belirli ve merkezi olarak kaldırılabilir/değiştirilebilir. (Önceki denetçinin atladığı alt iddia: müşteri metnindeki "'AI görünümünden' uzak" koşulu.) |
| 6.18 | KISMİ | S | Durum göstergeleri (durum Chip'leri ve renkleri) merkezi bir durum-renk sözlüğünden geliyor; verilerin durumuna göre ayrışması tek yerden yönetiliyor. (Önceki denetçi 6.16 içinde bir satırla geçmişti; 'veriler ayrışmıyor' şikâyetinin doğrudan karşılığı olduğu için ayrı raporlandı.) |

## Ayrıntı

### 6.1 — Tema: MUI görünümü tek bir tema dosyasından merkezi olarak değiştirilebiliyor; renk, tipografi, gölge, köşe ve boşluk token'ları tanımlı; koyu tema var.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Tema merkezi ama çok ince: shadows ölçeği, MuiPaper/MuiCard/MuiTableContainer varsayılanları, h1–h4/subtitle/sayı tipografisi, spacing, secondary ve durum (success/warning/error/info) paleti tanımsız (MUI varsayılanı). Koyu tema yok. DÜZELTME (önceki denetçi abartmış): tema derinliği genel olarak 'kapatmıyor' — yalnız contained Button ve AppBar gölgesini kaldırıyor; Card/Dialog/Menu varsayılan gölgeleri duruyor. Düzlüğün asıl nedeni sayfalarda yüzey olmaması (0 Paper) ve 18 Card'ın 14'ünde elle variant="outlined" seçilmesi. 10 Card'da satır içi borderRadius: 3 tema yarıçapını eziyor; tema ile köşe değişikliği bunlara yansımaz. Koyu tema istenirse ZTO ekranları beyaz kalacağı için (bkz. 6.11) aynı kabukta açık/koyu karışımı oluşur.

**Yapılacak:** theme.ts → createAppTheme(variant) fabrikası: palette (zemin / yüzey / yükseltilmiş yüzey, secondary, durum renkleri), shadows[] (3–4 kademeli gerçek ölçek), typography (h4–h6, subtitle, overline; sayılar için tabular-nums), shape, components: MuiPaper (outlined varyantına da gölge/kenar kararı — 14 outlined Card sayfaya dokunmadan dönüşür), MuiCard, MuiTableContainer, MuiTableCell (alignRight → fontVariantNumeric: tabular-nums; 165 sağa hizalı sütun sayfaya dokunmadan hizalanır), MuiTabs, MuiChip, MuiTextField, MuiDrawer, MuiAppBar, MuiAlert, MuiDialog. Özel alanlar için module augmentation. BRAND dışa aktarımı korunur (6 dosya). Satır içi borderRadius: 3 kullanan 10 Card'dan sx temizlenir (mekanik). Yeni .ts dosyaları vitest kapsam eşiğine girer (vite.config.ts yalnız src/theme.ts'i dışlıyor; satır %75 / dal %85) — fabrika theme.ts içinde kalmalı ya da dışlama listesi güncellenmeli. Temaya CssBaseline/GlobalStyles ile YENİ genel kural eklenmemeli (ZTO'ya sızar, bkz. 6.11).

**Bağımlılık:** Görsel yön seçimi (6.15)

**Kanıt:**
- FE/theme.ts (72 satır, tek dosya) — BRAND sabiti (light/main/dark/ink/soft/softBorder/gradient/backdrop); palette yalnız primary + background.default #f4f7fc + text + divider; shape.borderRadius 10; typography yalnız fontFamily + h5/h6/button; components: MuiButton (contained boxShadow none + gradyan), MuiAppBar (gradyan, boxShadow none), MuiTab, MuiTableCell.head (#f8fafc), MuiDialog (radius 16), MuiListItemButton
- FE/main.tsx:43-54 — tek ThemeProvider + CssBaseline, tema sabit import; varyant/anahtar yok
- grep (src altında): colorSchemes | palette.mode | prefers-color-scheme | useColorScheme | mode: 'dark' → 0 eşleşme (koyu tema yok)

### 6.2 — Uygulama kabuğu (üst çubuk + yan menü) tek ortak bileşen; kabuk değişikliği tek yerden yapılabiliyor.

**Durum:** VAR · **Büyüklük:** M

**Eksik / çekince:** Kiracı uygulaması için kabuk gerçekten tek dosya (doğrulandı). Eksikler: (a) menü 15 öğelik düz liste; grup, daraltma (mini drawer), kullanıcı menüsü, kırıntı, arama yok; (b) sürücü ve SaaS kabukları ayrı (2 yer) — toplam 3 kabuk + CenteredCard; (c) ZTO yan menü CSS'i kabuk ölçülerine sabit değerle bağlı (bkz. 6.11); (d) ÖNCEKİ DENETÇİNİN ATLADIĞI: AppBar'daki ActiveCompanySwitcher ve BrandLogo(onDark) koyu/gradyan üst çubuğa göre yazılmış (color: inherit) — açık renkli üst çubuğa geçilirse ikisi de elden geçer; (e) önceki denetçinin önerdiği 'içerik alanına max genişlik' ZTO ekranlarını bozar: ZTO sayfalarında min-width: 1240px gibi kurallar var (zto/styles/pages/scoped/customer-accounts.css:36) — /zto-finans bu kısıttan muaf tutulmalı; (f) sürücü kabuğundaki ad bağlantısı /account'a gider ve o sayfa masaüstü AppShell içinde açılır.

**Yapılacak:** AppShell yeniden tasarlanır (menü grupları, seçili durum, üst çubuk/yan menü katman ayrımı). İçerik genişliği kısıtı eklenecekse rota bazında (ZTO hariç) uygulanır. Kabuk ölçüleri CSS değişkeni olarak yayımlanır (--app-bar-h, --app-main-pad) ve zt-sidebar.css 'Blackrose eki' bunları okur. ActiveCompanySwitcher + BrandLogo yeni üst çubuk zeminine uyarlanır. DriverLayout ve SaasLayout başlıkları ortak küçük bir TopBar'a alınır. AppShell.test.tsx (24px dolgu, Toolbar ara boşluğu, .MuiDrawer-docked) ve e2e gezinme seçicileri (getByRole('navigation') altında düz bağlantı) birlikte güncellenir.

**Bağımlılık:** 6.1, 6.15; kabuğun ZTO ekranlarını da sardığına dair ürün kararı

**Kanıt:**
- FE/components/AppShell.tsx — AppShell: AppBar (fixed) + Drawer (240px; md altında temporary) + main (p: xs 2 / md 3); MODULE_ITEMS 11 + ADMIN_ITEMS 4 düz liste, iki ayrı <List component="nav">
- FE/App.tsx:481-982 — <Route element={<AppShell />}> altında tüm kiracı modülleri (ZTO Finans, /users, /roles, /audit, /subscription, /account dahil)
- FE/pages/driver/DriverApp.tsx:141-166 — sürücü kabuğu ayrı ve elle (gradyan şerit)

### 6.3 — Sayfa başlığı ve modül sekmeleri ortak bir bileşenden geliyor.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Ortak PageHeader/ModuleLayout yok; kalıp 9 yerde kopya + 5 sayfada elle başlık. Önceki denetçinin atladığı: 12 detay sayfasında kaydın başlığı bölüm başlığıyla aynı kademede (h6) ve modül başlığının (h5) altında kalıyor — hangi kaydın açık olduğu görsel olarak öne çıkmıyor; geri bağlantısı/kırıntı yok. Tema ile h5 ve Tabs stili değişir ama başlık bandı (alt açıklama, aksiyon alanı, kırıntı) için dosyalara dokunmak gerekir.

**Yapılacak:** src/components/ui/ModuleLayout.tsx (props: title, tabs[]) ve PageHeader.tsx (başlık, alt başlık, kırıntı/geri, durum, aksiyonlar). 8 Layout + SaasLayout tek satıra iner; 5 elle başlık PageHeader'a çevrilir (≈14 dosya, mekanik). 12 detay sayfasının ilk SectionHeader'ı PageHeader'a çevrilir (6.16 detay kümesiyle birlikte). e2e'de başlık adına bakan 21 getByRole('heading') çağrısı var; başlık metinleri korunmalı.

**Bağımlılık:** 6.1

**Kanıt:**
- FE/pages/operations/OperationsLayout.tsx:18-41 — <Typography variant="h5" component="h1" sx={{mb:1}}> + <Tabs variant="scrollable" sx={{mb:3, borderBottom:1}}> + SuspenseOutlet; aynı kalıp Finance/Crm/Fleet/Warehouse/Customs/Integrations/Reports Layout dosyalarında (8 dosya) ve SaasConsole.tsx:176-191'de kopya
- grep '^export function /w+Layout' → 10 (8 modül + DriverLayout + SaasLayout); <Tabs 10 kullanım / 10 dosya
- elle h5 başlık: pages/identity/UsersPage.tsx:84, RolesPage.tsx:75, AuditLogPage.tsx:34, AccountPage.tsx:28, saas/SubscriptionPage.tsx:65

### 6.4 — Kart/bölüm (section) yapısı ortak bileşen; bölümlerin yüzeyi ve başlık hiyerarşisi merkezi olarak değiştirilebiliyor.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Bölüm başlığı ortak, bölümün kendisi (yüzey/kap) bileşen değil: SectionHeader, QueryState ve DataTable kardeş öğeler. DÜZELTME: önceki denetçinin 'DataTable kendi Paper'ını çizsin, liste sayfaları dokunulmadan kartlaşır' önerisi tek başına çalışmaz — DataTable 14 dosyada zaten Card ya da Dialog içinde kullanılıyor (FinanceReportPage, FinanceDashboardPage, CrmDashboardPage, AccountsPage, SubscriptionPage; OpeningBalance/OpeningInvoice/OpeningStock diyalogları, PlansPage, FundsPage, InstrumentsPage, QuotesPage, OpportunitiesPage, TenantsConsolePage); buralarda kart içinde kart oluşur. Ayrıca başlık + süzgeçler kartın DIŞINDA kalır ve boş tabloda (EmptyState) yüzey hiç çizilmez; yani liste sayfasında 'başlık + süzgeç + tablo tek kart' görünümü için sayfaya dokunmak ya da sarmalayıcı eklemek gerekir.

**Yapılacak:** src/components/ui/Section.tsx (yüzey + başlık + aksiyonlar + içerik) ve bir SurfaceContext: Section/Card/Dialog içindeki DataTable kendi yüzeyini çizmez, çıplak kullanılan çizer. İki yol: (A) en az dokunuş — DataTable yüzeyli, SectionHeader 'araç çubuğu' görünümünde; ~40 liste sayfası dokunulmadan dönüşür ama başlık kart dışında kalır; (B) tam görünüm — liste sayfalarında <SectionHeader>+<QueryState>+<DataTable> üçlüsü <Section> ile sarılır (54 dosya, mekanik; codemod ile yapılabilir). Yön seçimi (B)'yi gerektiriyorsa efor L'ye çıkar. Çok bölümlü 12 detay sayfası ve bölüm bileşenleri (LegsSection, FinanceSections, ResourceSections, FilesSection…) elle <Section>'a çevrilir. FinanceReportPage'deki CARD_SX kalıbı Section'ın ilk tüketicisi olur.

**Bağımlılık:** 6.1, 6.5; (A)/(B) kararı yön seçimine bağlı

**Kanıt:**
- FE/pages/finance/common.tsx:648-664 — SectionHeader (h6 + sağda aksiyon/süzgeç Stack'i); 102 kullanım / 54 dosya (doğrulandı)
- grep (pages+components, test dışı): <Paper 0; <Card 18 kullanım / 11 dosya (14'ü variant="outlined"; AccountPage.tsx:70/141/213 varyantsız = MUI varsayılan elevation 1; CenteredCard özel gölge); elevation= 0; <Divider 1; <Accordion 0; <CardHeader 0
- FE/pages/operations/ShipmentDetailPage.tsx:389-445 — <Stack spacing={4}> içinde 12 bölüm; her biri çıplak <Box> + SectionHeader + DataTable (bölümler ayrı bileşenler: LegsSection, PodSection, CostsSection, FilesSection…)

### 6.5 — Tablo sarmalayıcı ortak bileşen; tablo yoğunluğu, zemin ve sayı hizası merkezi olarak değiştirilebiliyor.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Yoğunluk (size="small" tek yerde) ve zemin merkezi; SAYI HİZASI MERKEZİ DEĞİL: Column'da sayı/para tipi yok, hizalama 165 çağrı yerinde elle ve tutarsız (bazı sayısal sütunlar hizasız), tutarlar string olarak geliyor (birim ve adet aynı hücrede birleşik). Ayrıca: tablo yüzeysiz, sıralama yok, toplam satırı yok, yapışkan başlık yok, yükleme durumu tablo dışında; 14 dosyada Card/Dialog içine gömülü (yüzey kararı bağlama göre değişmeli); 3 identity tablosu elle. Bu yüzden iddia tam karşılanmıyor.

**Yapılacak:** DataTable tek dosyada yeniden biçimlenir: yüzey (SurfaceContext'e bağlı), başlık bandı, zebra/hover, yoğunluk prop'u, yapışkan başlık, isteğe bağlı toplam satırı. Sayı tipografisi için çağrı yerlerine dokunmadan: tema MuiTableCell.alignRight → tabular-nums + ağırlık (165 sütun kendiliğinden). Tam çözüm için Column'a kind: 'number'|'money' + <Money> hücresi (birim küçük, negatif rengi); hizasız sayısal sütunlar ve birleşik metin hücreleri elle düzeltilir (tahminen 15–25 sütun; tam sayım yapılmadı). 3 identity tablosu DataTable'a geçirilir (RolesPage izin matrisi özel kalabilir, aynı stil kancalarını kullanır).

**Bağımlılık:** 6.1, 6.4 (yüzey bağlamı)

**Kanıt:**
- FE/pages/finance/common.tsx:565-632 — Column{header, align?, render}; DataTable<T>: çıplak <TableContainer> + <Table size="small"> + hover + TablePagination 20/50/100; boşsa EmptyState("finance.empty")
- grep <DataTable → 94 kullanım / 56 dosya (doğrulandı); elle <Table yalnız pages/identity/UsersPage.tsx:104, RolesPage.tsx:88 (stickyHeader), AuditLogPage.tsx:42
- grep 'align: "right"' → 165 kullanım / 52 dosya: sayı hizası her sütunda çağrı yerinde elle veriliyor

### 6.6 — Form düzeni ortak bileşen; form görünümü merkezi olarak değiştirilebiliyor.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Pencere formları büyük oranda merkezi (91 FormDialog). Ama FormDialog tek sütun, 'sm' genişlik, gruplama yok — 'Yeni sefer' ~29 alanı tek dar sütunda; süzgeç çubuğu ortak bileşen değil (63 dosyada elle TextField size="small"); 12–13 özel pencere elle; tam sayfa form hiç yok (tüm veri girişi modal). Araç tanımına takip cihazı markası/seri no gibi yeni alanlar eklenecek (müşteri madde 5) — uzun formlar daha da uzayacak.

**Yapılacak:** FormDialog'a FieldDef.group ve FieldDef.span (2–3 sütunlu ızgara, bölüm başlıkları; varsayılan tek sütun = geriye uyumlu) ve maxWidth prop'u; başlık/altlık bandı temadan. Uzun formlar (sefer, teklif, cari, araç, sürücü, müşteri) alan tanımlarına group eklenerek elle gruplanır (~6–8 dosya). src/components/ui/FilterBar.tsx; SectionHeader children alanı FilterBar görünümü alır (çağrı yerleri değişmez), isterse sayfa bazında ayrı satıra alınır. Özel pencereler DialogTitle/Content/Actions düzeyinde temayla uyar. 'Yeni sefer' için modal yerine tam sayfa/çekmece form kararı ürün sahibine sorulmalı.

**Bağımlılık:** 6.1

**Kanıt:**
- FE/pages/finance/common.tsx:196-207 (FieldDef: name, label, type, options, optionsFrom, required, helperText, defaultValue — grup/genişlik alanı yok) ve :284-466 (FormDialog: Dialog maxWidth="sm", tek sütun <Stack spacing={2}>)
- grep <FormDialog → 91 kullanım / 41 dosya; doğrudan <Dialog → 18 kullanım / 14 dosya (doğrulandı)
- alan sayıları (name: sayımı): pages/operations/ShipmentsPage.tsx 29 (tek FormDialog), crm/QuotesPage.tsx 27, finance/AccountsPage.tsx 16, crm/CustomersPage.tsx 15, fleet/VehiclesPage.tsx 12, fleet/DriversPage.tsx 11

### 6.7 — Boş durum, yükleme ve hata gösterimi ortak bileşen.

**Durum:** VAR · **Büyüklük:** S

**Eksik / çekince:** Merkezi (yaklaşık %90); önceki denetçinin saymadığı ~10 elle yazılmış yükleme/boş durum istisnası var (çoğu identity ve sürücü). İçerik yoksul: yükleme düz yazı, boş durum ikonsuz ve her modülde aynı 'finance.empty' metni. Dikkat: e2e'ler 'sayfa hazır' sinyali olarak role=progressbar sayısının 0 olmasını bekliyor (e2e/navigation.spec.ts, e2e/support.ts:205) — yeni tasarımda kalıcı LinearProgress/CircularProgress tabanlı görsel (ör. doluluk çubuğu) eklenirse bu testler takılır; Skeleton güvenlidir.

**Yapılacak:** Üç bileşen yerinde yeniden biçimlenir: EmptyState'e ikon + isteğe bağlı aksiyon + bağlama göre metin; QueryState'e tablo/kart iskeleti (Skeleton); ErrorState aynı. ~10 elle istisna ortak bileşene çevrilir. KPI/doluluk görselleri role=progressbar üretmeyecek şekilde yazılır ya da e2e bekleme koşulu daraltılır.

**Bağımlılık:** 6.1

**Kanıt:**
- FE/components/EmptyState.tsx — h6 başlık + açıklama; ikon/aksiyon yok; 6 kullanım + DataTable içinden
- FE/components/ErrorState.tsx — Alert tabanlı; 81 kullanım / 42 dosya
- FE/pages/finance/common.tsx:666-672 — QueryState (hata → ErrorState; yükleme → düz 'Yükleniyor' Typography); 96 kullanım / 55 dosya

### 6.8 — Sayısal veriler (tutar, KPI, bakiye) tipografik olarak öne çıkıyor ve bu merkezi olarak yönetiliyor.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** KPI değeri h6 (bölüm başlığıyla aynı boy); 3 ayrı dosyada kendi KPI kartı; tutarlar string (birim, adet, işaret ayrışmıyor), eşit genişlikli rakam yok, borç/alacak ya da artı/eksi rengi yok; detay sayfalarında etiket–değer ızgarası yok. StatTile değer alanı string olduğu için birimi küçültmek/ayırmak 34 çağrıda ya API değişikliği ya da ayrıştırma ister. Eğilim/karşılaştırma verisi (önceki dönem) arka uçtan gelmiyor (pages/reports/types.ts Dashboard/KpiReport'ta yok).

**Yapılacak:** src/components/ui: StatTile v2 (büyük sayı, küçük birim, aksan/ikon; value yanında isteğe bağlı unit prop'u — geriye uyumlu) — TotalCard, hesap bakiye kartları, CrmDashboard kartı StatTile'a çevrilir (3 dosya); <Money>/<Num> (tabular-nums, küçük birim, negatif rengi); <DetailList> (etiket/değer ızgarası) — 12 detay sayfasının üst bilgi bloğu elle çevrilir. Tablolarda görsel fark tema alignRight kuralıyla merkezi verilir (198 formatAmount çağrısı dokunulmaz). KPI'da eğilim oku istenirse /reports/dashboard'a önceki dönem alanları eklenmeli (backend; bu denetimde kapsam dışı, ayrıca doğrulanmadı).

**Bağımlılık:** 6.1, 6.5

**Kanıt:**
- FE/pages/reports/components.tsx:12-28 — StatTile (Card outlined, etiket body2, değer h6 fontWeight 700, değer string); 34 kullanım / 5 dosya
- ayrı yerel KPI kartları: pages/finance/FinanceDashboardPage.tsx:19-36 (TotalCard, h6) ve :65-72; pages/finance/AccountsPage.tsx:330-339 (bakiye, h6); pages/crm/CrmDashboardPage.tsx:32-39 (h5)
- FE/pages/finance/common.tsx:63-74 — formatAmount/formatMoney düz string; pages+components'te 198 kullanım / 46 dosya

### 6.9 — Sayfa envanteri: MUI ve ZTO ekran sayıları, Paper/Card/Table'ın doğrudan ve satır içi sx ile kullanım yoğunluğu.

**Durum:** KISMİ · **Büyüklük:** —

**Eksik / çekince:** Sayımlar doğrulandı (küçük sapmalar: sx 189 değil 205 — '{{' yerine '{' sayılınca; DriverTripPage en yoğun dosya; zto/components 22). MUI tarafı düşük satır içi stil yoğunluğuna ve dört ortak yapı taşına dayanıyor — yeniden tasarım için elverişli. Önceki envanterde eksik kalan iki ölçü: (1) DataTable 14 dosyada gömülü; (2) sayfalarda neredeyse hiç ikon yok (232 düğme metin-yalnız).

**Yapılacak:** Yeni geliştirme yok; envanter 6.16 yayılım planının girdisi.

**Kanıt:**
- pages/ altında test dışı 88 .tsx, 18.356 satır (yeniden sayıldı); dışa aktarılan *Page bileşeni 76: kök 6, finance 11, crm 10, fleet 8, saas 7, warehouse 7, integrations 6, operations 5, customs 5, identity 4, reports 4, driver 3 (grep '^export function /w+Page' ile doğrulandı); 10 Layout (8 modül + Driver + Saas)
- 12 detay bileşeni (grep 'export function /w+DetailPage'): Customer, Quote, Tariff, Declaration, Account, Fund, Driver, Vehicle, Import, Shipment, Contract, Count
- zto/ altında test dışı 161 .tsx (zto/finans 137); 48 *Page.tsx dosyası / 50 dışa aktarılan Page; 39 modal dosyası; zto/components'te 22 Zto*.tsx (önceki denetçi 24 demiş — küçük sapma)

### 6.10 — Müşterinin 'sayfalar çok düz, veriler birbirinden ayrışmıyor' gözlemi kodda karşılık buluyor.

**Durum:** KISMİ · **Büyüklük:** —

**Eksik / çekince:** Gözlem kodda doğrulanıyor (ekran görüntüsü alınmadı; bulgu kod okumasına dayanır). Düzlüğün kod karşılığı: (1) içerik yüzeysiz — 0 Paper, tablolar ve bölümler doğrudan zeminde; (2) 18 kartın 14'ü outlined; gölge yalnız Hesabım ve giriş ekranında (önceki denetçinin 'hiç gölge yok, tüm kartlar outlined' ifadesi düzeltildi); (3) üç başlık kademesi var ama detayda kayıt başlığı = bölüm başlığı (h6), KPI değeri de h6; (4) tüm tablolar small ve tek tip, sayılar string; (5) detay sayfaları tek kolon, 8–12 eş ağırlıklı bölüm; (6) MUI tarafında grafik yok; (7) ATLANAN: sayfalarda ikon yok — eylemler, durumlar ve boş durumlar yalnız metin; (8) ATLANAN: süzgeçler başlıkla aynı satırda, tablodan görsel olarak ayrışmıyor. (1)–(4) merkezi katmanda, (5)–(8) sayfa düzeyinde çözülür.

**Yapılacak:** Ayrı iş yok; çözüm 6.1, 6.4, 6.5, 6.8, 6.13 (ikon/grafik), 6.17 ve 6.16'daki detay/gösterge kümeleriyle gelir. Ana sayfadaki 'API durumu' Chip'i son kullanıcı ekranından kaldırılmalı (S içinde).

**Bağımlılık:** 6.1, 6.4, 6.5, 6.8, 6.13

**Kanıt:**
- Ana sayfa — FE/pages/HomePage.tsx:27-89: gradyan karşılama bandı (içinde son kullanıcıya 'API çalışıyor' Chip'i, :40-46) + DashboardWidgets (outlined StatTile, değer h6) + modül kartları <Card variant="outlined">
- Liste — pages/operations/ShipmentsPage.tsx:216-303: SectionHeader (h6 + süzgeçler) + QueryState + DataTable doğrudan sayfa zemininde; saran yüzey yok
- Detay — pages/operations/ShipmentDetailPage.tsx:389-445: tek kolon <Stack spacing={4}>, eş ağırlıkta 12 bölüm; kayıt başlığı h6; üst bilgi iki satır body2; sekme/özet/yan panel yok

### 6.11 — ZTO finans ekranları kendi CSS'iyle ayrı bir görsel dilde duruyor; yeni MUI tasarımı bunlara dokunmadan uygulanabilir.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** İki dil bugün: aynı MUI kabuğu (gradyan AppBar + beyaz Drawer) içinde, <main> dolgusunun ortasında beyaz zeminli Bootstrap 4 / SB Admin / Open Sans 14px / Font Awesome kökü; ZTO'nun ikinci bir yan menüsü var. Yalıtım ZTO → MUI yönünde derleme + e2e ile güvenceli ve ZTO kökü kendi zemin/renk/yazı tipini taşıdığı için tema token'ları içeri sızmaz. 'Dokunmadan' iddiası ise tam değil (bu yüzden KISMI): (1) kabuk ölçüsü değişirse zt-sidebar.css 'Blackrose eki' ve e2e sabitleri (64/56/24/16) güncellenmeli; (2) MUI → ZTO yönü güvencesiz: yeni tema CssBaseline/GlobalStyles ile genel kural (kaydırma çubuğu, a/başlık sıfırlama, ::selection, color-scheme) eklerse ZTO içine ulaşır ve bunu yakalayan test dar; (3) koyu tema ZTO'yu kapsayamaz; (4) içerik genişliği kısıtı ya da Drawer genişliği değişimi, min-width/100vh hesaplı ZTO sayfalarını (ör. customer-accounts.css:36 min-width 1240px; account-transactions.css:87-98) etkiler; (5) ZTO kökünü çevreleyen <main> zemini yeni temanın rengine döner — beyaz ZTO bloğu ile çevresi arasındaki kontrast değişir; (6) UserBranchScopePicker'da iki dil aynı diyalogda.

**Yapılacak:** ZTO ekranlarına ve ZTO'dan kopyalanan CSS'e dokunulmaz. Yapılacaklar: (1) kabuk ölçüleri CSS değişkenine alınır, zt-sidebar.css 'Blackrose eki' bunları okur; (2) yeni temada genel (global) stil eklememe kuralı; gerekiyorsa seçici :not(.zto-finans *) ile sınırlanır; (3) zto-overrides.css z-index sırası yeni kabukla doğrulanır; (4) /zto-finans rotası içerik genişliği kısıtından muaf tutulur; (5) 3–4 ZTO ekranı için Playwright ekran görüntüsü tabanı ('ZTO görünümü değişmedi' kanıtı) + 13 zto-*.spec.ts koşusu; (6) UserBranchScopePicker yeni diyalog stiliyle gözle kontrol; (7) e2e/zto-finans.spec.ts yan menü testi yeni AppBar yüksekliğine göre güncellenir.

**Bağımlılık:** 6.2; kabuğun ZTO'yu da sardığına dair ürün kararı

**Kanıt:**
- FE/zto/ZtoFinansRoot.tsx:19-31 — .zto-finans sb-nav-fixed kökü; grep: zto/ altında @mui ya da theme içe aktaran dosya 0 (doğrulandı)
- FE/zto/styles/prefixTransform.ts:23-39 — html/body/:root seçicileri kökün kendisine çevrilir; vendor/sb-admin-6.0.0-styles.css:61-70 body{color:#212529; background-color:#fff; font…} → ZTO kökü kendi zemin, renk ve yazı tipini taşır (MUI teması değişse de içi etkilenmez)
- FE/zto/styles/prefixTransform.ts:7-14 — yorum: CssBaseline'ın '*, *::before, *::after { box-sizing: inherit }' kuralı ZTO kökü içinde de geçerli; yani MUI'nin GENEL kuralları ZTO'ya ulaşıyor

### 6.12 — Sürücü PWA'sının görsel dili ayrı.

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Ayrı bir görsel dil yok: aynı tema + ayrı, elle yazılmış kabuk + dokunmatik ölçüler. Tema değişince renk/yazı tipi kendiliğinden gelir; kabuk şeridi, satır içi sx'li kartlar ve manifest/meta renkleri elle güncellenir. Boş durumlar elle (DriverApp.tsx:245, 283). Sürücü 'Hesabım'a geçince masaüstü kabuğa düşer. Gerçek telefonda görsel deneme yapılmamış (önceki denetim raporu; bu incelemede de çalıştırılmadı).

**Yapılacak:** Tema fabrikasına 'driver' yoğunluğu (büyük dokunma hedefleri: Button/TextField minHeight) eklenerek ACTIVE_TOUCH/TOUCH sabitleri kaldırılır; DriverLayout başlığı ortak TopBar'a; sürücü kartları ortak Section/Surface'e (2 dosya, ~33 sx); manifest.webmanifest + index.html theme-color ve ad yeni markaya çekilir (PNG ikon işi DA-6.5 ile birlikte). Sürücünün tasarım kapsamına girip girmediği ürün sahibine sorulmalı; girerse telefonda gözle kontrol şart.

**Bağımlılık:** 6.1, 6.15; kapsam kararı

**Kanıt:**
- FE/pages/driver/DriverApp.tsx:141-232 — DriverLayout AppShell dışında kendi kabuğu (BRAND.gradient şerit, maxWidth 640 tek kolon); aynı MUI teması, aynı Alert/Card/Button
- FE/pages/driver/DriverApp.tsx:35 (ACTIVE_TOUCH minHeight 48), DriverTripPage.tsx:25 (TOUCH minHeight 56); kartlar <Card variant="outlined" sx={{ borderRadius: 3 }}>; iki dosya uygulamanın en yoğun satır içi sx kullanıcıları (19 ve 14)
- frontend/public/manifest.webmanifest — name 'Blackrose Sürücü', theme_color #3a6ed1, background_color #f4f7fc, yalnız SVG ikon; frontend/index.html:6 theme-color #3a6ed1, başlık 'Blackrose Nakliye'

### 6.13 — Grafik kütüphanesi, ikon seti ve yazı tipleri merkezi ve yerel (CDN'siz) yönetiliyor.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Yazı tipi ve ikon paketleri yerel ve merkezi; dış kaynak yok. Eksikler: (1) MUI ekranlarında hiç grafik yok ve MUI temasına bağlı grafik sarmalayıcı yok; (2) ATLANAN: MUI sayfalarında ikon neredeyse hiç kullanılmıyor — ikon seti kurulu ama tüketilmiyor; ikon eklemek sayfa sayfa iştir (düğmeler sayfada tanımlı); (3) ATLANAN: mevcut rapor uçları zaman serisi döndürmüyor (yalnız haftalık nakit öngörüsü) — eğilim grafiği için yeni arka uç ucu gerekir; kategorik grafikler (müşteri/güzergâh kârlılığı, para birimine göre pozisyon, haftalık giriş/çıkış) mevcut veriyle çizilebilir; (4) BrandLogo marka adı ve fontu sabit. Şüphe: CSP nginx dosyasında tanımlı; üretim IIS üzerindeyse aynı başlığın orada uygulanıp uygulanmadığı koddan doğrulanamadı — yine de paket içi font düzeni korunmalı.

**Yapılacak:** Yeni yön farklı font isterse @fontsource paketi + main.tsx importu + theme.ts (tek yer). src/components/ui/Chart.tsx: chart.js'i yeniden kullanır, renk/ızgara/yazı tipini MUI temasından okur (zto/chart/registerCharts.ts kayıt mantığı örnek alınır; ZtoChart'a dokunulmaz). İlk aşamada mevcut veriyle 4–5 kategorik grafik (ana sayfa, kârlılık, finans raporu öngörü, operasyon KPI). Eğilim grafikleri için /reports altında aylık seri ucu (backend, ayrı iş: M). İkon geçişi: ortak katmanda (EmptyState, StatTile, PageHeader, durum Chip'i) merkezi; sayfa düğmelerinde birincil eylemlere (Yeni, Düzenle, Dışa aktar) elle startIcon — detay/gösterge kümeleriyle birlikte. BrandLogo ad ve fontu yapılandırmadan/temadan okur.

**Bağımlılık:** 6.1; marka adı kararı; eğilim grafiği istenirse backend seri ucu

**Kanıt:**
- frontend/package.json — chart.js 4.6.1 + react-chartjs-2 5.3.1; @mui/icons-material ^6.4.0; @fortawesome/fontawesome-free 5.15.4; @fontsource/plus-jakarta-sans, sora, open-sans; MUI X (DataGrid/Charts) yok
- Grafik yalnız ZTO'da: FE/zto/chart/ZtoChart.tsx, chartOptions.ts, registerCharts.ts; grep -i chart → src/pages ve src/components'te 0 dosya
- FE/main.tsx:2-9 — Plus Jakarta Sans 400–800, Sora 500–700 paketten; FE/zto/ZtoFinansRoot.tsx:3-4 Open Sans; Font Awesome yalnız zto-finans.css içinde (src/zto dışında fontawesome eşleşmesi 0)

### 6.14 — Görsel regresyon / e2e testleri yeniden tasarımı güvenceye alıyor ve tasarım değişikliğinden az etkileniyor.

**Durum:** KISMİ · **Büyüklük:** M

**Eksik / çekince:** Görsel regresyon testi hiç yok; MUI ekranlarının birim test kapsamı da çok düşük (12 dosya) — 76 sayfalık görünüm değişikliğini yakalayacak otomatik güvence bulunmuyor. Mevcut e2e'ler temaya büyük ölçüde dayanıklı; kırılma noktaları: (1) AppBar yüksekliği → zto-finans.spec.ts; (2) menü gruplanır/katlanırsa openModule + navigation.spec + sızma testi; (3) Alert varyantı → settlement-warnings.spec.ts:208, SettlementsPage.test.tsx:276; (4) kabuk DOM'u/dolgusu → AppShell.test.tsx; (5) ATLANAN: role=progressbar üreten kalıcı görsel eklenirse 'sayfa hazır' beklemeleri takılır; (6) ATLANAN: ekran görüntüsü tabanları platforma bağlıdır — geliştirme Windows, CI Linux; tabanlar CI'da ya da Playwright Docker imajında üretilmezse sürekli yanlış alarm verir; (7) ATLANAN: yeni .ts yardımcıları (tema fabrikası, varyant deposu) kapsam eşiğine girer. Bu incelemede test çalıştırılmadı.

**Yapılacak:** (1) Yeniden tasarımdan ÖNCE 5 temsilî MUI sayfası + kabuk için toHaveScreenshot tabanı (1280 ve 390 px), ayrı Playwright projesi olarak; tabanlar yalnız CI/Docker'da (Linux, sabit font) üretilir ve depoya öyle girer; hareketli içerik (tarih, sayaç) maskelenir, veri e2e/tenant.setup.ts ile sabitlenir. (2) Yön uygulandıktan sonra taban yenilenir, kalıcı regresyon testi olur. (3) 4 kırılgan nokta rol/aria tabanlı seçiciye çevrilir; AppShell.test.tsx yeni kabuğa göre yazılır. (4) ZTO'dan 3–4 ekran görüntüsü tabanı ('ZTO değişmedi' kanıtı). (5) Her sayfa kümesinden sonra tüm e2e paketi docker-compose.e2e.yml yığınında koşulur. (6) Yeni .ts dosyalarına birim test ya da kapsam dışlama.

**Bağımlılık:** e2e yığınının (docker-compose.e2e.yml) bu ortamda çalışır olması; CI'da taban üretme adımı

**Kanıt:**
- grep toHaveScreenshot | toMatchSnapshot | toMatchInlineSnapshot → e2e ve src'de 0; frontend/playwright.config.ts:19 screenshot: 'only-on-failure'; tek proje (Desktop Chrome)
- e2e: 28 spec (13'ü zto-*); MUI spec'leri rol/etiket tabanlı (e2e/navigation.spec.ts:19-28 getByRole('navigation') → link; getByRole('progressbar') toHaveCount(0))
- sınıfa/DOM'a bağlı noktalar: e2e/settlement-warnings.spec.ts:208 (.MuiAlert-outlinedError); FE/components/AppShell.test.tsx:88-109 (header.MuiAppBar-root, .MuiDrawer-docked, Toolbar ara boşluğu, md dolgusu tam 24px); src/pages/finance/SettlementsPage.test.tsx:276

### 6.15 — Tasarım seçim süreci için altyapı var: aynı temsilî sayfalar birkaç görsel yönle çalışan prototip olarak yan yana gösterilebiliyor.

**Durum:** EKSİK · **Büyüklük:** L

**Eksik / çekince:** Birden çok görsel yönü aynı sayfalarda gösterecek mekanizma yok; başka ad altında da bulunamadı. Ayrıca devreye alma planında (DA-0…DA-8) bu iş için faz/satır yok. Önceki denetçinin önerisine itiraz: üç yönü de GERÇEK 5 sayfa + tam ortak katman (theme.app.* bayraklarıyla dallanan bileşenler) üzerinde çalışır kurmak, ortak katmanın büyük kısmını seçimden önce üç kez yazmak demektir; L (1–2 hafta) bunu karşılamaz ve atılacak kod üretir. Yönler yalnız token değil yerleşim de değiştirir (detayda sekme mi yan panel mi, KPI biçimi, menü yapısı) — bunlar tema bayrağıyla ucuz ifade edilemez.

**Yapılacak:** İki aşamalı kurulum önerilir. AŞAMA 1 — yön seçimi (ucuz, atılabilir): uygulama içinde yalnız VITE_DESIGN_LAB=1 derlemesinde açılan /tasarim rotası (ZtoShowcasePage emsali; AppShell DIŞINDA, böylece her yön kendi kabuğunu gösterir). /tasarim/:yon/:sayfa → 3 yön × 5 temsilî ekran: ana sayfa, sefer listesi, sefer detayı, 'Yeni sefer' formu, kârlılık raporu. Her yön = iç içe ThemeProvider (createAppTheme(yon)) + o yöne özel küçük prototip bileşen seti (src/design-lab/<yon>/: Shell, Section, Table, StatTile, DetailList, Form). Veri: e2e kiracısından alınmış sabit JSON (gerçekçi 75 araç / sefer verisi), API ve oturum bağımlılığı yok — statik olarak herhangi bir yere konabilir. Üstte yön ve sayfa değiştirici; ayrıca 'yan yana' görünümü. Playwright betiği 5 sayfa × 3 yön × 2 genişlik görüntüsünü tek karşılaştırma sayfası/PDF olarak üretir (karar kaydı). Müşterinin 'AI görünümü' itirazı için her yönde gradyan/yuvarlaklık/font kararı açıkça farklılaştırılır (bkz. 6.17). AŞAMA 2 — seçilen yönün gerçek katmana taşınması: 6.1–6.8'deki tema v2 + src/components/ui yalnız SEÇİLEN yön için yazılır; kaybeden yönlerin lab kodu silinir, lab rotası seçilen yönün 'bileşen vitrini' olarak DEV'de kalabilir. Seçim öncesi, 5 gerçek sayfa lab'deki seçilen yönle birebir eşleşene kadar pilot olarak dönüştürülür ve ürün sahibine gerçek veriyle bir kez daha gösterilir. Storybook önerilmez (yeni bağımlılık zinciri, npm audit kapısı, sayfalar react-query + oturuma bağlı). Efor: Aşama 1 ≈ 1–1,5 hafta (3 yön); Aşama 2'nin pilot 5 sayfası 6.16'ya dahildir.

**Bağımlılık:** 2–3 yön adayının ve referans örneklerin ürün sahibiyle netleşmesi; design-lab derlemesinin yayımlanacağı bir adres (statik barındırma yeterli)

**Kanıt:**
- frontend/package.json — Storybook/Ladle/benzeri yok; grep (docs + frontend/src): storybook | ladle | design lab | tema seçici | theme switch | görsel yön | yeniden tasarım → ilgili sonuç yok
- FE/main.tsx:45 — tek sabit tema; grep import.meta.env → yalnız DEV, PROD, VITE_BASE_DOMAIN (tasarım bayrağı yok)
- Emsal: FE/App.tsx:375-378, 805 — ZtoShowcasePage yalnız import.meta.env.DEV'de yüklenen 'vitrin' rotası (yalnız ZTO bileşenleri için; MUI karşılığı yok)

### 6.16 — Seçilen görsel yön tüm MUI sayfalarına tema + ortak bileşen katmanıyla, en az sayfa dokunuşuyla yayılabilir.

**Durum:** KISMİ · **Büyüklük:** XL

**Eksik / çekince:** Liste ağırlıklı ~40 sayfa tema + DataTable/SectionHeader/QueryState değişikliğiyle büyük ölçüde dönüşür; ancak 'başlık + süzgeç + tablo tek kart' isteniyorsa 54 dosyaya mekanik dokunuş gerekir (6.4 B yolu). Elle elden geçecek kümeler önceki denetçinin listesiyle aynı; ek olarak: (g) 14 gömülü DataTable dosyası; (h) ikon geçişi (birincil düğmeler); (i) BoardPage ve AvailabilityPage bugün düz tablo — 'pano' görünümü (zaman çizelgesi/araç şeridi) giydirme değil yeni bileşen işidir ve müşteri madde 10 (uygunluk/planlama) ile birlikte ele alınmalı. Kaba toplamda prototip ile ortak katman işi kısmen çift sayılmış (6.15'in eski tarifi ortak katmanı da içeriyordu).

**Yapılacak:** Sıra: (1) ortak UI katmanı pages/finance/common.tsx'ten src/components/ui/'ye taşınır (DataTable, SectionHeader, FormDialog, ConfirmDialog, QueryState, StatTile, StatGrid + yeni PageHeader, ModuleLayout, Section, DetailList, FilterBar, Money, StatusChip, Chart); common.tsx yeniden dışa aktarır (içe aktarma satırları değişmez). (2) Tema v2 + bu bileşenlerin seçilen yöndeki görünümü → liste sayfaları dönüşür; SurfaceContext ile 14 gömülü kullanım korunur. (3) 8 Layout → ModuleLayout (S). (4) Pilot 5 sayfa (lab'deki yönle eşleştirme) ≈ 3–4 gün. (5) Elle kümeler: detay 12 sayfa ≈ 5–7 gün (PageHeader + DetailList + Section; sekme/iki kolon kararı varsa üst sınır); gösterge/rapor ≈ 4–5 gün (kategorik grafik dahil, yeni backend ucu hariç); identity ≈ 1–2 gün; özel pencereler + uzun form gruplama ≈ 2–3 gün; sürücü + SaaS + oturum dışı ≈ 2–3 gün; ikon geçişi ≈ 1–2 gün; isteğe bağlı liste sayfalarını Section'a sarma (codemod) ≈ 1–2 gün. (6) StatusChip ile 10 dağınık renk haritası tek durum-renk sözlüğüne bağlanır. (7) Her küme sonrası e2e + görsel taban yenilenir. Kaba toplam (Aşama 1 prototip hariç): ortak katman + tema ≈ 1,5–2 hafta; elle kümeler ≈ 3,5–4,5 hafta. Pano/uygunluk ekranlarının yeniden kurulması ve eğilim grafiği backend uçları bu toplamın dışındadır.

**Bağımlılık:** 6.15 (yön seçimi), 6.1–6.8, 6.14; kapsam kararları (MUI finans, sürücü, SaaS dahil mi)

**Kanıt:**
- Ortak katman: DataTable 94 / SectionHeader 102 / FormDialog 91 / QueryState 96 kullanım — FE/pages/finance/common.tsx (672 satır; veri kancaları + form + tablo aynı dosyada, tüm modüller buradan içe aktarıyor)
- Tema ile sayfaya dokunmadan dönüşecekler: 14 outlined Card (MuiPaper.outlined), 165 sağa hizalı sütun (MuiTableCell.alignRight), tüm Dialog/Tabs/Chip/Alert/Button
- Engeller: DataTable 14 dosyada Card/Dialog içinde; 10 Card'da satır içi borderRadius; SectionHeader–DataTable kardeş öğeler (ortak kap yok)

### 6.17 — Müşterinin 'AI görünümü' dediği görsel imzalar kodda belirli ve merkezi olarak kaldırılabilir/değiştirilebilir. (Önceki denetçinin atladığı alt iddia: müşteri metnindeki "'AI görünümünden' uzak" koşulu.)

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** 'AI görünümü' öznel bir ifade; müşterinin tam olarak neyi kastettiği koddan DOĞRULANAMAZ (sorulmalı). Kodda bu algıyı üretmesi muhtemel imzalar belirli: her yerde mavi-mor gradyan (üst çubuk, birincil düğmeler, karşılama bandı, ikon kutuları, sürücü/SaaS şeridi, giriş zemini), ışık lekeli giriş arka planı, büyük köşe yarıçapları, Plus Jakarta Sans/Sora ikilisi, 'hoş geldin' kahraman bandı + modül kartları ızgarası, tek tip pastel outlined kutular, ikon yokluğu. Bunların çoğu theme.ts'te (BRAND + components) merkezi; kalanları 6 dosyada 16 BRAND kullanımı ve 15 satır içi borderRadius — sınırlı elle iş. Ana sayfanın yapısı (karşılama + modül ızgarası) ise tema ile değişmez; operasyon odaklı yeniden kurulmalı.

**Yapılacak:** Yön adayları belirlenirken bu imzalar açık karar maddesi yapılır: düz (gradyansız) marka rengi, daha küçük/tutarlı yarıçap ölçeği, yazı tipi, giriş ekranı zemini. Uygulama: theme.ts BRAND + MuiButton/MuiAppBar override'ları (tek dosya); BRAND.gradient/backdrop kullanan 6 dosya yeni token'a geçirilir; satır içi borderRadius'lar temaya bırakılır; HomePage karşılama bandı + modül ızgarası yerine operasyon panosu (bugünkü seferler, uygun araçlar, vadesi gelenler, uyarılar) — bu 6.16 gösterge kümesi içinde. Müşteriye 2–3 beğendiği iş uygulaması referansı sorulur.

**Bağımlılık:** 6.15 (yön seçimi); müşteriden 'AI görünümü' ile neyi kastettiğinin örnekle alınması

**Kanıt:**
- FE/theme.ts:4-16 — BRAND: mavi-mor gradyan (#6689ff → #3a6ed1), radyal ışık lekeli backdrop; :18-19 Plus Jakarta Sans + Sora; :29 radius 10, :54 diyalog 16; :40-44 gradyan dolgulu birincil düğme; :48 gradyan AppBar
- gradyan/backdrop kullanımı (pages+components): pages/HomePage.tsx:32 (karşılama bandı), :70 (gradyan ikon kutuları), pages/driver/DriverApp.tsx:149, pages/saas/SaasConsole.tsx:152, components/CenteredCard.tsx:28-39 (ışık lekeli zemin + ızgara deseni + 24px yuvarlak kart + giriş animasyonu), components/ProcessChain.tsx:50-78
- FE/pages/HomePage.tsx:36-46 — 'Hoş geldin {ad}' bandı + alt başlık + API durum Chip'i; :57-87 modül kısayol kartları ızgarası (yan menünün tekrarı)

### 6.18 — Durum göstergeleri (durum Chip'leri ve renkleri) merkezi bir durum-renk sözlüğünden geliyor; verilerin durumuna göre ayrışması tek yerden yönetiliyor. (Önceki denetçi 6.16 içinde bir satırla geçmişti; 'veriler ayrışmıyor' şikâyetinin doğrudan karşılığı olduğu için ayrı raporlandı.)

**Durum:** KISMİ · **Büyüklük:** S

**Eksik / çekince:** Renkler MUI palet adlarıyla verildiği için ton değişikliği temadan merkezi yapılabilir (iyi). Ancak hangi durumun hangi renge gittiği 10 ayrı sabitte; bazı ekranlarda durum Chip yerine düz metin; durum ikonları yok; tablo satırında gecikmiş/engelli kayıt için satır vurgusu yok. Tutarlılık elle sağlanıyor.

**Yapılacak:** src/components/ui/StatusChip.tsx + tek durum sözlüğü (alan → renk + ikon + etiket anahtarı); 10 harita buna bağlanır, düz metin durumlar StatusChip'e çevrilir (~31 dosyada mekanik değişiklik). Tema: durum paleti + MuiChip (yumuşak zeminli 'soft' varyant). DataTable'a isteğe bağlı rowTone (gecikmiş/engelli satır şeridi).

**Bağımlılık:** 6.1, 6.5

**Kanıt:**
- grep <Chip → 47 kullanım / 31 dosya; color="success|warning|error|info" → 55 kullanım / 39 dosya (MUI palet adları kullanılıyor; sabit hex yok)
- renk haritası tanımları 10 ayrı dosyada (bkz. 6.16 kanıtı): FE/pages/operations/common.ts:16 (STATUS_COLORS), warehouse/common.ts:5, customs/DeclarationsPage.tsx:25, integrations/BankPage.tsx:21 …
- durumun düz metin basıldığı yerler: pages/finance/FinanceDashboardPage.tsx:82-83 (planStatus yalnız çeviri metni), pages/identity/UsersPage.tsx:143

## Açık sorular

- 'Finans olduğu gibi kalsın' kararı yalnız /zto-finans (ZTO görünümlü ~48 ekran) için mi, yoksa MUI ile yazılmış /finance modülü (11 ekran) de mi yeni tasarımın dışında? (Bu incelemede MUI finans ekranları kapsam içi varsayıldı; karar efor toplamını ve iki 'Finans' menüsü arasındaki görsel farkı değiştirir.)
- Uygulama kabuğu (üst çubuk + yan menü) ZTO finans ekranlarını da sarıyor. Kabuk yeniden tasarlanınca ZTO ekranlarının çerçevesi ve çevre zemini değişecek; bu kabul mü, yoksa /zto-finans altında bugünkü kabuk mu korunmalı?
- Müşteri 'AI görünümü' derken tam olarak neyi kastediyor (gradyan/mor-mavi tonlar, yuvarlak köşeler, 'hoş geldin' bandı, tek tip kutular)? Beğendiği 2–3 iş uygulaması ya da ekran örneği alınabilir mi? Yön adayları buna göre belirlenecek.
- Kaç görsel yön prototiplenecek (öneri 3) ve temsilî 5 ekran olarak ana sayfa, sefer listesi, sefer detayı, 'Yeni sefer' formu ve kârlılık raporu uygun mu? Planlama panosu ya da araç detayı gibi müşterinin en çok kullanacağı bir ekran eklenmeli mi?
- Örnekler nasıl incelenecek: sabit örnek veriyle çalışan design-lab adresi üzerinden mi, ekran görüntüsü karşılaştırma dosyasıyla mı, ikisiyle mi? Kararı kim verecek; 75 araçlı müşteri seçime dahil edilecek mi? Design-lab derlemesi nerede yayımlanacak (üretim sunucusunda ayrı adres mi, başka bir statik barındırma mı)?
- Marka: arayüzde 'Blackrose Nakliye' yazıyor, müşteriye 'ZTO TMS' anlatılıyor. Yeni tasarımda ürün adı, logo ve ana renk ne olacak; mevcut mavi palet korunacak mı?
- Koyu tema isteniyor mu? ZTO finans ekranları koyu temaya geçemeyeceği için (olduğu gibi kalacak) aynı uygulamada açık/koyu karışımı oluşur; istenmiyorsa tema fabrikası yalnız açık temayla kurulur.
- Kapsam: sürücü PWA'sı (3 ekran), SaaS yönetim konsolu (7 sayfa) ve oturum dışı ekranlar (giriş, şifre, müşteriye açık takip sayfası) yeni tasarıma dahil mi?
- 'Sayıların öne çıkması' yalnız tipografi mi (büyük KPI, hizalı tutarlar), yoksa MUI gösterge ve rapor sayfalarına grafik de isteniyor mu? Eğilim (aylık) grafikleri isteniyorsa yeni rapor uçları gerekir; önceki dönemle karşılaştırma (artış/azalış oku) bekleniyor mu?
- Liste sayfalarında hedef görünüm hangisi: yalnız tablonun kart içine alınması mı (sayfalara dokunmadan), yoksa başlık + süzgeçler + tablonun tek bölüm kartı olması mı (54 dosyada mekanik değişiklik)?
- Tablo yoğunluğu tercihi: 75 araç / yoğun operasyon için sıkı ve çok satırlı tablolar mı, daha ferah satırlar mı? Kullanıcıların ekran çözünürlüğü nedir; tablet kullanımı var mı?
- Yan menü yeniden gruplanabilir mi (bugün 11 modül + 4 yönetim öğesi düz liste)? Daraltılabilir (yalnız ikon) menü isteniyor mu? Menü yapısı değişirse e2e gezinme testleri ve kullanıcı alışkanlığı etkilenir.
- Detay sayfalarında (sefer, araç, sürücü, cari vb. 12 ekran) yalnız görsel giydirme mi bekleniyor, yoksa bilgi düzeninin de (özet bloğu, sekmeler, bölüm önceliği) yeniden kurulması mı? İkincisi işin en büyük kalemidir.
- 'Yeni sefer' gibi 25+ alanlı girişler modal pencerede mi kalacak, yoksa tam sayfa/yan çekmece forma mı geçilecek?
- Planlama panosu ve araç uygunluk ekranı bugün düz tablo. Bunların görsel panoya (zaman çizelgesi / araç şeridi) dönüştürülmesi bu tasarım işinin mi, yoksa madde 10 (otomatik uygunluk, araç performans puanı) işinin mi parçası olacak?
- Zamanlama: yeniden tasarım canlıya geçişten (pilot E1) önce mi tamamlanmalı, yoksa canlı mevcut görünümle başlayıp tasarım sonradan mı yayılmalı? Devreye alma planında (DA fazları) bu iş için ayrı bir faz açılacak mı?

## İkinci geçişte değişenler

- **6.5:** VAR → KISMI. İddia 'sayı hizası merkezi olarak değiştirilebiliyor' diyor; kodda Column{header, align?, render} içinde sayı/para tipi yok, hizalama 52 dosyada 165 kez çağrı yerinde elle veriliyor ve tutarsız (ShipmentDetailPage.tsx:425-427 miktar/ağırlık hizasız), tutarlar string. Ayrıca DataTable 14 dosyada Card/Dialog içine gömülü olduğu için 'yüzey' kararı da tek yerden koşulsuz verilemiyor. Yoğunluk ve zemin merkezi; sayı hizası/tipografisi değil.
- **6.11:** VAR → KISMI. 'Yeni MUI tasarımı ZTO'ya dokunmadan uygulanabilir' iddiası tam karşılanmıyor: (1) zt-sidebar.css 'Blackrose eki' ve e2e sabitleri kabuk ölçülerine (64/56/24/16) bağlı, kabuk değişince güncellenmeli; (2) yalıtım yalnız ZTO → MUI yönünde test ediliyor (support.ts assertNoZtoCssLeak); CssBaseline'ın genel kuralları ZTO içinde geçerli (prefixTransform.ts:7-14), yeni temaya eklenecek genel stiller ZTO'ya ulaşır; (3) içerik genişliği kısıtı / koyu tema ZTO ekranlarını doğrudan etkiler. ZTO kökünün kendi zemin/renk/yazı tipini taşıdığı ve @mui içe aktarmadığı doğrulandı; eksik kısım küçük (efor S) ama 'dokunmadan' değil.
- **6.17:** (yok — yeni alt iddia) → KISMI. Müşteri metnindeki "'AI görünümünden' uzak" koşulu önceki denetimde hiç ele alınmamıştı. Bu algıyı üretmesi muhtemel imzalar (gradyan marka, ışık lekeli giriş zemini, büyük yarıçaplar, karşılama bandı + modül ızgarası) kodda belirli; çoğu theme.ts'te merkezi, kalanı 6 dosyada 16 BRAND kullanımı + 15 satır içi borderRadius.
- **6.18:** (yok — 6.16 içinde tek satır) → KISMI. 'Veriler ayrışmıyor' şikâyetinin doğrudan karşılığı olan durum göstergeleri ayrı raporlandı: renkler MUI palet adlarıyla (temadan merkezi değişir) ama durum→renk eşlemesi 10 ayrı sabitte (önceki denetçi 5 demişti), bazı ekranlarda durum düz metin, ikon yok.
- **6.15:** EKSIK → EKSIK. Durum değişmedi (başka ad altında da bulunamadı); 'development' yeniden yazıldı: üç yönü gerçek 5 sayfa + bayraklı ortak katmanla çalıştırmak yerine iki aşamalı kurulum (sabit veriyle design-lab rotası → yalnız seçilen yönün gerçek katmana taşınması). Önceki tarif L'ye sığmıyordu ve ortak katman işini 6.16 ile çift sayıyordu.
- **6.1:** KISMI → KISMI. Durum aynı; gap düzeltildi: tema derinliği genel olarak kapatmıyor (yalnız contained Button ve AppBar); düzlüğün asıl nedeni yüzey yokluğu ve 14 elle outlined Card. Geliştirmeye iki ucuz merkezi kaldıraç eklendi (MuiPaper.outlined ve MuiTableCell.alignRight override'ları) ve kapsam eşiği / genel stil uyarısı not edildi.
- **6.4:** KISMI → KISMI. Durum aynı; önceki 'DataTable kendi Paper'ını çizsin, liste sayfaları dokunulmadan kartlaşır' önerisi düzeltildi: 14 dosyada kart-içinde-kart üretir, SurfaceContext gerekir; başlık+süzgeç kart dışında kalır. İki yol (A/B) ve B için 54 dosyalık mekanik dokunuş belirtildi.
- **6.10:** KISMI → KISMI. Durum aynı; kanıt düzeltildi ('hiç gölge yok, tüm kartlar outlined' yanlış: 18 kartın 4'ü gölgeli) ve atlanan iki düzlük etkeni eklendi: sayfalarda ikon yokluğu (232 metin-yalnız düğme) ve detayda kayıt başlığının bölüm başlığıyla aynı kademede (h6) olması.
- **6.13:** KISMI → KISMI. Durum aynı; iki eksik eklendi: MUI sayfalarında ikon setinin fiilen kullanılmaması ve mevcut rapor uçlarının zaman serisi döndürmemesi (eğilim grafiği için backend işi gerekir).
- **6.14:** KISMI → KISMI. Durum aynı; atlanan riskler eklendi: görsel taban görüntülerinin platform bağımlılığı (Windows geliştirme / Linux CI), role=progressbar bekleme koşulu, AppShell.test.tsx'in 24px dolguya bağlılığı, yeni .ts dosyalarının kapsam eşiğine girmesi.
- **6.16:** KISMI → KISMI. Durum aynı; elle kümelere 14 gömülü DataTable, ikon geçişi ve pano/uygunluk ekranları eklendi; durum renk haritası sayısı 5 → 10 düzeltildi; elle kümeler tahmini 2,5–3,5 haftadan 3,5–4,5 haftaya çıkarıldı (pilot 5 sayfa ve ikon geçişi dahil).

## Denetçi notları

YÖNTEM: Salt okunur ikinci denetim; hiçbir dosya değiştirilmedi, mvn/npm/docker çalıştırılmadı. Bulgular dosya okuma ve grep/find sayımlarına dayanır; ekran görüntüsü alınmadı, test koşulmadı. Önceki denetçinin sayımlarının neredeyse tamamı yeniden sayılarak doğrulandı (88 dosya / 18.356 satır / 76 sayfa / DataTable 94 / SectionHeader 102 / FormDialog 91 / QueryState 96 / Card 18-11-14 / Dialog 18-14). Küçük sapmalar: zto/components 22 (24 değil); sx toplamı 205 ('sx={' ile); en yoğun sx dosyası DriverTripPage (19).

ÇÜRÜTME SONUCU — ÖNCEKİ DENETİMİN ZAYIF NOKTALARI:
1) 'Tema gölgeyi bilinçli kapatıyor, hiç gölge yok, tüm kartlar outlined' abartılı. theme.ts yalnız contained Button ve AppBar gölgesini kaldırıyor; AccountPage'deki 3 Card varsayılan gölgeli, CenteredCard özel gölgeli. Düzlüğün asıl nedeni yüzey yokluğu (0 Paper) ve 14 çağrı yerinde elle outlined seçimi. Sonuç yine merkezi çözülebilir (MuiPaper.outlined override'ı + DataTable yüzeyi), ama neden doğru adlandırılmalı.
2) 'DataTable kendi Paper'ını çizsin, liste sayfaları dokunulmadan kartlaşır' önerisi 14 dosyada kart-içinde-kart üretir (DataTable zaten Card/Dialog içinde). SurfaceContext gerekli. Ayrıca başlık + süzgeç kartın dışında kalır; tam 'bölüm kartı' için 54 dosyaya mekanik dokunuş (codemod) gerekir.
3) 6.5 için VAR fazla iyimserdi: sayı hizası merkezi değil (165 çağrı yerinde elle 'align: right', bazı sayısal sütunlar hizasız, tutarlar string). Buna karşılık ucuz bir merkezi kaldıraç var: tema MuiTableCell.alignRight → tabular-nums.
4) 6.11 için VAR fazla iyimserdi: yalıtım yalnız ZTO → MUI yönünde güvenceli. ZTO kökü kendi zemin/renk/yazı tipini taşıdığı için tema token'ları sızmaz (doğrulandı: body kuralları köke taşınıyor), ama MUI'nin genel kuralları (CssBaseline) ZTO içinde geçerli; yeni tema genel kural eklerse ZTO etkilenir ve bunu yakalayan test dar. Kabuk ölçüleri, içerik genişliği kısıtı ve koyu tema ZTO'yu doğrudan etkiler.
5) Müşteri metnindeki 'AI görünümünden uzak' koşulu hiç ele alınmamıştı (6.17 eklendi). Kodda bu algıyı üretmesi muhtemel imzalar belirli ve çoğu theme.ts'te merkezi.
6) MUI sayfalarında ikon neredeyse hiç yok (232 düğme metin-yalnız; ikon içe aktaran 4 dosya) — 'düzlük' algısının önemli ve atlanmış bir bileşeni; sayfa düzeyinde iş.
7) 6.15'in eski tarifi (üç yönü gerçek 5 sayfa + tam ortak katman üzerinde bayraklarla çalıştırmak) L'ye sığmaz ve atılacak kod üretir; iki aşamalı kurulum (sabit veriyle design-lab → seçilen yönü gerçek katmana taşıma) önerildi. Önceki kaba toplamda prototip ile ortak katman kısmen çift sayılmıştı.
8) Görsel taban görüntülerinin platform bağımlılığı (geliştirme Windows, CI Linux), role=progressbar bekleme koşulu, AppShell.test.tsx'in 24px'e bağlılığı ve .ts kapsam eşiği atlanmıştı.
9) Grafik önerisi veri tarafını hesaba katmıyordu: mevcut rapor uçları zaman serisi döndürmüyor (yalnız haftalık nakit öngörüsü); eğilim grafiği yeni backend ucu ister.

DOĞRULANAN GÜÇLÜ YANLAR: MUI tarafı gerçekten tutarlı ve dört ortak yapı taşına dayanıyor; satır içi stil yoğunluğu düşük; sabit renk neredeyse yok; durum renkleri MUI palet adlarıyla veriliyor; ZTO tarafı @mui içe aktarmıyor (0 dosya) ve CSS'i derlemede .zto-finans altına alınıyor; yazı tipi/ikon paketleri yerel. Ürün sahibinin 'yalnız MUI ekranları, ZTO olduğu gibi' kararı teknik olarak uygulanabilir; tek gerçek temas yüzeyi ortak kabuk.

MİMARİ GÖZLEMLER:
- Ortak UI yapı taşları yanlış yerde (pages/finance/common.tsx, 672 satır: finans veri kancaları + tüm uygulamanın tablo/form/başlık bileşenleri). İlk adım src/components/ui/'ye ayırmak (geriye uyumlu yeniden dışa aktarımla).
- MUI 6.4 kurulu: cssVariables/colorSchemes ve iç içe ThemeProvider ile yön varyantlarını rota bazında göstermek mümkün; yeni bağımlılık gerekmez.
- ZtoShowcasePage (yalnız DEV) uygulama içi design-lab için hazır emsal; e2e kiracı kurulum betikleri sabit veri üretmek için kullanılabilir.
- BoardPage ('planlama panosu', 99 satır) ve AvailabilityPage (103 satır) düz DataTable; 75 araçlık planlama için görsel pano (zaman çizelgesi/araç şeridi) giydirme değil yeni bileşen işidir — müşteri madde 10 ile birlikte planlanmalı.
- Devreye alma planında (docs/devreye-alma/02_DEVREYE_ALMA_FAZLARI.md) bu iş için faz/satır yok; eklenmeli.

RİSKLER:
- Görsel regresyon güvencesi yok; önce taban görüntüleri (CI/Docker'da üretilmiş) alınmalı.
- Kabuk yeniden tasarımı ZTO ekranlarının çerçevesini değiştirir; CLAUDE.md'deki 'birebir görünüm' kuralı ekran içini kapsıyor, çerçeve için açık karar gerekli.
- MUI tarafı modernleştikçe /finance (MUI) ↔ /zto-finans (Bootstrap 4) arasındaki görsel kopukluk büyür; menüde iki ayrı 'Finans' öğesi var. 'Finans olduğu gibi kalsın' kararının MUI finans modülünü kapsayıp kapsamadığı belirsiz.
- Marka: arayüzde sabit 'Blackrose Nakliye' (BrandLogo.tsx, index.html, manifest 'Blackrose Sürücü', sw.js önbellek adı); müşteriye 'ZTO TMS' deniyor.
- Detay ve gösterge sayfaları yalnız giydirme ile düzelmez; bilgi mimarisi kararı gerekir (işin en büyük kalemi).
- Yeniden tasarım canlıya geçişle aynı döneme denk gelirse eğitim belgeleri/ekran görüntüleri iki kez hazırlanır; müşteri madde 5 (araç tanımına takip cihazı alanları) gibi yeni alanlar uzun formları daha da uzatır — form gruplama önce yapılmalı.
- CSP yalnız nginx dosyasında tanımlı; üretim IIS üzerinde ise aynı kısıtın uygulanıp uygulanmadığı koddan doğrulanamadı.

KABA TOPLAM (tek geliştirici, 3 yön varsayımı): Aşama 1 design-lab + seçim ≈ 1–1,5 hafta; tema v2 + ortak katman ≈ 1,5–2 hafta; elle sayfa kümeleri (pilot 5 sayfa dahil) ≈ 3,5–4,5 hafta; görsel test tabanı + e2e/birim test düzeltmeleri ≈ 0,5–1 hafta. Toplam ≈ 6,5–9 hafta. Hariç: pano/uygunluk ekranlarının yeniden kurulması, eğilim grafikleri için backend uçları, gerçek telefonda sürücü denemesi, kullanıcı belgeleri.

YENİDEN KULLANILABİLECEKLER: DataTable/SectionHeader/FormDialog/QueryState API'leri (çağrı yerleri korunur), StatTile/StatGrid, EmptyState/ErrorState, FinanceReportPage'deki CARD_SX 'bölüm kartı' kalıbı (Section'ın ilk tüketicisi), CenteredCard (mevcut tek derinlik örneği), BRAND dışa aktarımı, chart.js + zto/chart/registerCharts.ts (MUI grafik sarmalayıcısı için örnek), @fontsource düzeni, ZtoShowcasePage'in koşullu rota kalıbı, e2e tenant.setup/fixtures, 'align: right' tutarlılığı (tema ile sayı tipografisi).
