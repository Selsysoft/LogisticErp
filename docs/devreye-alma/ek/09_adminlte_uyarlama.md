# Ek 9 — AdminLTE uyarlaması: inceleme ve eşleme

> Ham inceleme kaydı (2026-11-19). Üç adımda üretildi: AdminLTE 2 sayfaları ve stil dosyalarının incelenmesi, projedeki ZTO finans ve MUI değerlerinin çıkarılması, ikisinin eşlenmesi. AdminLTE kodu kopyalanmaz; yalnız ölçü, renk ve yapı örnek alınır. Önerilen değerler tarayıcıda denenmedi. Plan: [04_TASARIM_PLANI.md](../04_TASARIM_PLANI.md).

## 1. AdminLTE yapısı

### Sürüm ve lisans

Erişim: istenen 13 adresin tamamı HTTP 200 döndü. Ölçü ve renkler ham CSS'ten okundu (WebFetch özetleyici model kullandığı için ham dosyalar curl ile indirildi; ek olarak temanın dayandığı bootstrap.min.css de okundu). İndirilen kopyalar: (geçici indirme klasörü) (proje dosyalarına dokunulmadı).

- Sürüm: dist/css/AdminLTE.min.css başlığı "AdminLTE v2.4.17"; demo sayfalarının alt bilgisinde "Version 2.4.13" yazıyor (ikisi tutarsız, CSS 2.4.17 esas alındı). Sayfa başlığı "AdminLTE 2".
- Lisans: MIT (CSS başlığında "License: MIT"). Yazar satırı: Colorlib; depo: github.com/ColorlibHQ/AdminLTE. Alt bilgi telifi "2014-2019 AdminLTE".
- Bağımlılıklar (demo <head> bölümünden): Bootstrap 3.4.1 (MIT), Font Awesome 4 (CSS'te font-family "fontAwesome"), Ionicons, Google Fonts Source Sans Pro (300/400/600/700 + italik), jQuery tabanlı eklentiler (DataTables, select2, iCheck, datepicker, daterangepicker, morris.js, jvectormap, wysihtml5).
- Bu, AdminLTE'nin eski 2.x hattıdır. Daha yeni 3.x (Bootstrap 4) ve 4.x (Bootstrap 5) hatlarının varlığı genel bilgidir; bu oturumda doğrulanmadı.
- Kod kopyalanmayacağı için MIT yükümlülüğü doğmaz; yalnız renk ve ölçü değerleri alınacak.

### Kabuk ve yerleşim

Demo gövde sınıfı: "skin-blue sidebar-mini" (fixed sınıfı yok: üst çubuk ve yan menü sayfayla birlikte kayar).

ÜST ÇUBUK (.main-header)
- Yükseklik 50px (navbar min-height 50px; logo height/line-height 50px). z-index 1030. Çerçeve ve gölge yok, köşe 0.
- Logo alanı: genişlik 230px, yükseklik 50px, yazı 20px, weight 300, ortalı, padding 0 15px, yazı tipi Helvetica Neue (Source Sans değil). Daraltılınca 50px, "logo-mini" 18px gösterilir.
- Navbar: margin-left 230px. Menü aç/kapa düğmesi padding 15px (yaklaşık 44x50px), ikon Font Awesome /f0c9.
- Sağ menü öğeleri: padding 15px, line-height 20px (yükseklik 50px). Kullanıcı resmi 25x25px daire.
- Bildirim rozeti: position absolute, top 9px, right 7px, yazı 9px, padding 2px 3px.

YAN MENÜ (.main-sidebar)
- Genişlik 230px, position absolute, padding-top 50px, min-height 100%, z-index 810.
- Geçiş: transform ve width .3s ease-in-out.
- Daraltma, sidebar-mini ile (>=768px): genişlik 50px, içerik margin-left 50px. Yazılar, menü başlıkları, arama, alt menüler gizlenir. Üzerine gelince etiket ve alt menü 180px genişlikte, left 50px konumunda açılır (alt menü top 44px).
- Daraltma, sidebar-mini olmadan (>=768px): menü translate(-230px) ile tamamen gizlenir, içerik margin-left 0.
- sidebar-expanded-on-hover: menü gölgesi 3px 0 8px rgba(0,0,0,.125).

İÇERİK ALANI (.content-wrapper)
- margin-left 230px, zemin #ecf0f5, min-height calc(100vh - 101px) (50px üst çubuk + 51px alt bilgi).
- .content-header: padding 15px 15px 0.
- .content: padding 15px, min-height 250px.
- Izgara: Bootstrap 3, 12 kolon, kolon dolgusu 15px (toplam 30px oluk), satır margin -15px. Kutular arası dikey boşluk 20px (box margin-bottom).

ALT BİLGİ (.main-footer)
- Zemin #fff, padding 15px, yazı #444, üst çizgi 1px #d2d6de, margin-left 230px. Yükseklik yaklaşık 51px. Solda telif, sağda sürüm (xs'te gizli).

SAĞ KONTROL PANELİ (.control-sidebar)
- Genişlik 230px, right -230px konumundan .3s ile kayar, padding-top 50px, z-index 1010. İçerik padding 10px 15px.
- İki açılma biçimi: içeriğin üstüne kayma ya da içeriği itme (>=768px'te content margin-right 230px).

DİĞER YERLEŞİM SEÇENEKLERİ
- fixed: üst çubuk ve yan menü sabit, içerik padding-top 50px.
- layout-boxed: sarmalayıcı max-width 1250px, gölge 0 0 8px rgba(0,0,0,.5), zemin #f9fafc.
- layout-top-nav: yan menü yok, margin-left 0.

DUYARLI KIRILIMLAR
- <=767px: logo ve navbar alt alta gelir (üst çubuk toplam 100px; main-sidebar padding-top 100px). Yan menü translate(-230px) ile ekran dışına çıkar; açılınca içerik translate(230px) ile sağa itilir. İçerik margin-left 0. content-wrapper min-height calc(100vh - 151px). small-box ortalanır, ikon gizlenir.
- <=991px: breadcrumb sağ üstten çıkar, başlığın altına blok olarak gelir (zemin #d2d6de, padding-left 10px). Açılır menüler right 5% konumlanır.
- >=768px: modal 600px; >=992px: modal-lg 900px.
- Yazdırma: yan menü, üst çubuk, içerik başlığı ve .no-print gizlenir; içerik margin-left 0.

### Renkler

VARSAYILAN SKIN: skin-blue
- Üst çubuk (navbar): #3c8dbc, yazı #fff. Öğe hover/açık: rgba(0,0,0,.1) kaplama, yazı #f6f6f6.
- Menü düğmesi hover: #367fa9.
- Logo alanı: #367fa9, hover #357ca5, yazı #fff.
- Kullanıcı menüsü başlığı: #3c8dbc.
- Yan menü zemini: #222d32.
- Menü bölüm başlığı (li.header): zemin #1a2226, yazı #4b646f.
- Menü bağlantısı: #b8c7ce.
- Hover / etkin / açık üst öğe: zemin #1e282c, yazı #fff. Etkin öğede sol çizgi 3px #3c8dbc (diğerlerinde 3px saydam).
- Alt menü (treeview-menu): zemin #2c3b41, bağlantı #8aa4af, etkin/hover #fff.
- Menü araması: zemin #374850, çerçeve 1px #374850, odakta #fff; düğme ikon rengi #999.
- Kullanıcı paneli yazısı: #fff.
- İçerik zemini: #ecf0f5 (skinden bağımsız). İçerik başlığı zemini saydam.

DİĞER SKINLER (toplam 12: blue, black, purple, green, red, yellow ve her birinin -light sürümü)
- Koyu skinlerin hepsinde yan menü aynıdır: #222d32 / #1a2226 / #1e282c / #2c3b41 / #b8c7ce. Yalnız üst çubuk, logo ve etkin çizgi değişir:
  - purple: navbar #605ca8, logo #555299
  - green: navbar #00a65a, logo #008d4c
  - red: navbar #dd4b39, logo #d73925
  - yellow: navbar #f39c12, logo #e08e0b
  - black: navbar #fff, logo #fff (yazı #333, sağ çizgi 1px #eee), üst çubuk gölgesi 0 1px 1px rgba(0,0,0,.05), etkin çizgi #fff, kullanıcı başlığı #222
- Açık (-light) skinler: yan menü #f9fafc, sağ çizgi 1px #d2d6de; bölüm başlığı yazı #848484 zemin #f9fafc; bağlantı #444 weight 600; hover/etkin zemin #f4f4f5 yazı #000; alt menü zemin #f4f4f5 bağlantı #777; logo navbar ile aynı renk (blue-light: #3c8dbc); arama çerçevesi #d2d6de.

ANLAM RENKLERİ (ana / koyu "active" / düğme çerçevesi-hover)
- primary (light-blue): #3c8dbc / #357ca5 / #367fa9
- info (aqua): #00c0ef / #00a7d0 / #00acd6
- success (green): #00a65a / #008d4c / #008d4c
- warning (yellow): #f39c12 / #db8b0b / #e08e0b
- danger (red): #dd4b39 / #d33724 / #d73925
- Callout sol çizgi (daha koyu): danger #c23321, warning #c87f0a, info #0097bc, success #00733e. Renkli modal çerçevesi: primary #307095.
- Ek renkler: blue #0073b7 (active #005384), navy #001f3f, teal #39cccc, olive #3d9970, lime #01ff70, orange #ff851b, fuchsia #f012be, purple #605ca8 (active #555299), maroon #d81b60 (active #ca195a), black #111.
- Tüm bg-* sınıflarında yazı #fff !important (bg-gray hariç: #000).
- Degrade örnekleri: light-blue #3c8dbc→#67a8ce, green #00a65a→#00ca6d, teal #39cccc→#7adddd.

NÖTRLER
- Panel zemini #fff; sayfa zemini #ecf0f5.
- Ana çerçeve grisi #d2d6de (kutu üst çizgisi, giriş alanı çerçevesi, alt bilgi çizgisi, bg-gray; active #b5bbc8).
- İnce ayırıcı #f4f4f4 (kutu başlık/alt çizgisi, tablo çizgileri, modal çizgileri). Açılır menü çerçevesi #eee. Varsayılan düğme çerçevesi #ddd.
- Açık zeminler: #f7f7f7 (bg-gray-light, yorum alanı), #f9f9f9 (tablo şeridi, kullanıcı menüsü altı), #f9fafc.
- Metin: gövde #333 (Bootstrap), kutu başlığı ve genel #444, giriş metni #555, ikincil #666, soluk #777 / #999, placeholder #bbb, kutu aracı ikonu #97a0b3 (hover #606c84).
- Bağlantı #3c8dbc, hover #72afd2.
- Modal perdesi: .modal rgba(0,0,0,.3) + Bootstrap backdrop #000 opaklık .5.

### Yazı

YAZI TİPİ
- Gövde ve başlıklar: 'Source Sans Pro', yedek 'Helvetica Neue', Helvetica, Arial, sans-serif. Google Fonts'tan 300, 400, 600, 700 ve 300/400/600 italik yükleniyor.
- İstisna: logo alanı Helvetica Neue, 20px, weight 300 (kalın kısım <b>).
- İkonlar: Font Awesome 4 ve Ionicons (ikon yazı tipi).

TEMEL (Bootstrap 3'ten miras)
- Gövde 14px, line-height 1.42857 (20px), weight 400, renk #333.
- Başlıklar weight 500, line-height 1.1: h1 36px, h2 30px, h3 24px, h4 18px, h5 14px, h6 12px.
- label (form etiketi) weight 700.

TEMADA FİİLEN KULLANILAN ÖLÇEK
- Sayfa başlığı (content-header h1): 24px; yanındaki açıklama (small) 15px, weight 300.
- Kutu başlığı (box-title): 18px, line-height 1.
- page-header (fatura başlığı): 22px.
- small-box rakamı: 38px bold; açıklaması 15px.
- info-box rakamı: 18px bold; etiketi 14px BÜYÜK HARF.
- description-header 16px weight 600; description-text büyük harf.
- Yan menü öğesi 14px; menü bölüm başlığı 12px; alt menü 14px.
- Breadcrumb 12px.
- Düğme 14px (lg 18px, sm ve xs 12px); btn-app 12px.
- Giriş alanı 14px (lg 18px, sm 12px).
- Etiket (.label) %75 (yaklaşık 10.5px) bold; rozet (.badge) 12px bold; üst çubuk rozeti 9px.
- Tablo 14px; zaman çizelgesi başlığı 16px, saat 12px.
- Profil adı 21px; widget-user adı 25px weight 300.
- Bildirim menüsü: başlık 14px, mesaj başlığı 15px, mesaj metni 12px, saat 10px, alt bağlantı 12px.

AĞIRLIK KULLANIMI
- 300: logo, sayfa başlığı açıklaması, büyük kullanıcı adları.
- 400: gövde.
- 600: vurgulu adlar, callout ve alert başlığı, açık skin menü öğeleri.
- 700: form etiketi, etiket/rozet, rakamlar.

### Bileşenler

**Box (temel panel)**

Zemin #fff; köşe 3px; gölge 0 1px 1px rgba(0,0,0,.1); margin-bottom 20px; yan ve alt çerçeve yok. Üstte 3px düz renk çizgi: varsayılan #d2d6de, primary #3c8dbc, info #00c0ef, danger #dd4b39, warning #f39c12, success #00a65a.
Başlık (.box-header): padding 10px, yazı #444; başlık metni 18px, line-height 1; başlık ikonu sağında 5px boşluk. 'with-border' eklenirse alt çizgi 1px #f4f4f4 (daraltılmış kutuda kalkar).
Araçlar (.box-tools): absolute, right 10px, top 5px. Araç düğmesi (.btn-box-tool): padding 5px, 12px, saydam zemin, renk #97a0b3, hover #606c84. Demolarda daralt (eksi), kapat (çarpı), açılır menü, rozet ve küçük sayfalama yer alıyor.
Gövde (.box-body): padding 10px, alt köşeler 3px. 'no-padding' ile tablo ve grafik kenara dayanır; içindeki tablo margin-bottom 0.
Alt (.box-footer): padding 10px, üst çizgi 1px #f4f4f4, zemin #fff.
Yükleniyor katmanı (.overlay): rgba(255,255,255,.7), ortada 30px ikon; koyu sürüm rgba(0,0,0,.5).
collapsed-box: gövde ve alt gizli.

**Box solid ve renkli varyantlar**

box-solid: üst çizgi kalkar; kutuya 1px renkli çerçeve gelir ve başlık aynı renkle dolar. Yazı #fff (default varyantta zemin #d2d6de, yazı #444). Renkler: primary #3c8dbc, info #00c0ef, danger #dd4b39, warning #f39c12, success #00a65a.
Başlıktaki düğmeler saydam, hover rgba(0,0,0,.1), çerçevesiz.
Tam dolgulu kutu: box-solid + bg-*-gradient (gösterge sayfasında harita, satış grafiği, takvim); yazı #fff, alt bölüm 'no-border'.
box-widget: çerçevesiz. widget-user: renkli başlık 120px, padding 20px, ad 25px weight 300; 90px daire resim top 65px'te ortalı, 3px #fff çerçeveli; alt bölüm padding-top 30px. widget-user-2: resim 65px solda.

**Small-box (renkli özet kutusu)**

Tam renk dolgulu (bg-aqua #00c0ef, bg-green #00a65a, bg-yellow #f39c12, bg-red #dd4b39), yazı #fff. Köşe 2px, gölge 0 1px 1px rgba(0,0,0,.1), margin-bottom 20px.
İç (.inner): padding 10px. Rakam h3: 38px bold, margin 0 0 10px, nowrap. Açıklama p: 15px.
İkon: absolute, top -10px, right 10px, 90px, renk rgba(0,0,0,.15); hover'da 95px (geçiş .3s).
Alt şerit (.small-box-footer): ortalı, padding 3px 0, zemin rgba(0,0,0,.1), yazı rgba(255,255,255,.8); hover zemin rgba(0,0,0,.15), yazı #fff. Metin 'More info' + ok ikonu.
<=767px: ortalanır, ikon gizlenir, açıklama 12px.
Gösterge sayfasında 4'lü sıra: col-lg-3 col-xs-6.

**Info-box (ikonlu özet kutusu)**

Zemin #fff, min-height 90px, köşe 2px, gölge 0 1px 1px rgba(0,0,0,.1), margin-bottom 15px.
İkon bloğu: solda 90x90px, ikon 45px, line-height 90px, sol köşeler 2px; renk bg-* sınıfıyla verilir (dolu renk, ikon #fff).
İçerik: margin-left 90px, padding 5px 10px. Etiket (.info-box-text): 14px, BÜYÜK HARF, tek satır, taşarsa üç nokta. Rakam (.info-box-number): 18px bold.
Tam renkli varyant: kutunun kendisine bg-*; ikon bloğu rgba(0,0,0,.2) ile koyulaşır; içinde 2px ilerleme çubuğu (zemin rgba(0,0,0,.2), dolgu #fff, margin 5px -10px) ve 14px açıklama satırı.
İkinci gösterge sayfasında 4'lü sıra: col-md-3 col-sm-6 col-xs-12.

**Tablo**

Hücre padding 8px, line-height 1.42857 (satır yaklaşık 37px); 'table-condensed' ile 5px (yaklaşık 31px).
Çizgiler çok açık: hücre üst çizgisi 1px #f4f4f4, başlık alt çizgisi 2px #f4f4f4, 'table-bordered' ile tüm hücreler 1px #f4f4f4.
Başlık satırında zemin rengi yok; yalnız kalın yazı ve 2px alt çizgi.
Şeritli: tek satırlar #f9f9f9. Hover: #f5f5f5.
Kutu içinde kullanılır: box > box-header (başlık, sağda arama girişi ya da sayfalama) > box-body (çoğu kez no-padding) > table.
Hücre içi öğeler: 7px ilerleme çubuğu (progress-xs), renkli rozet (badge bg-red vb.), etiket (label-success vb.).
Sayfalama: bağlantı zemin #fafafa, yazı #666, çerçeve 1px #ddd, padding 6px 12px; pagination-sm küçük boy; 'pagination-flat' köşesiz. Etkin sayfa rengi Bootstrap varsayılanı #337ab7 olarak kalıyor (AdminLTE ezmemiş; tema mavisi #3c8dbc ile uyuşmuyor).
Veri tablosu sayfası jQuery DataTables kullanıyor (üstte 'göster N kayıt' + arama, altta bilgi + sayfalama); dataTables.bootstrap.min.css bu oturumda okunmadı, ölçüleri doğrulanamadı.

**Form ve giriş alanları**

Giriş (.form-control): yükseklik 34px, padding 6px 12px, 14px, yazı #555, zemin #fff, çerçeve 1px #d2d6de, köşe 0, gölge yok.
Odak: yalnız çerçeve #3c8dbc olur; parlama ve gölge yok.
Placeholder #bbb. Devre dışı: zemin #eee.
Boylar: lg 46px / 18px; sm 30px / 12px.
Etiket: girişin üstünde, weight 700, margin-bottom 5px. Alan grubu (.form-group) margin-bottom 15px. Yardım metni (.help-block) #737373, margin-top 5px.
Doğrulama durumları etiket, çerçeve ve yardım metnini boyar: başarı #00a65a, uyarı #f39c12, hata #dd4b39.
Giriş eki (.input-group-addon): zemin #fff, çerçeve #d2d6de, köşe 0; ikon ya da '@', '.00' gibi ek.
Yatay form: etiket col-sm-2, sağa hizalı, padding-top 7px; alan col-sm-10.
Form kutusu kalıbı: box box-primary > box-header with-border > form > box-body > box-footer (gönder düğmesi; yatay formda sağa yaslı).
Select2: 34px, köşe 0, çerçeve #d2d6de, açıkken #3c8dbc; vurgulu seçenek zemin #3c8dbc yazı #fff; çoklu seçim etiketi zemin #3c8dbc, çerçeve #367fa9, padding 1px 10px, yazı #fff.
Onay kutusu ve radyo: iCheck eklentisi (stilleri ayrı dosyada, okunmadı).

**Düğmeler**

Köşe 3px, gölge yok, 1px çerçeve; 'btn-flat' ile köşe 0 (demolarda sık).
Boylar: varsayılan padding 6px 12px, 14px (34px yükseklik); lg 10px 16px, 18px (46px); sm 5px 10px, 12px (30px); xs 1px 5px, 12px (22px).
Düz dolgu, degrade yok:
- default: zemin #f4f4f4, yazı #444, çerçeve #ddd, hover #e7e7e7
- primary: #3c8dbc, çerçeve ve hover #367fa9
- success: #00a65a, çerçeve ve hover #008d4c
- info: #00c0ef, çerçeve ve hover #00acd6
- danger: #dd4b39, çerçeve ve hover #d73925
- warning: #f39c12, çerçeve ve hover #e08e0b
Basılı: iç gölge inset 0 3px 5px rgba(0,0,0,.125). Odak: outline kaldırılmış. Devre dışı: opaklık .65.
bg-* sınıflı düğme hover: inset 0 0 100px rgba(0,0,0,.2).
btn-outline (renkli zemin üstünde): saydam, 1px #fff çerçeve, yazı #fff.
btn-app (kare uygulama düğmesi): yükseklik 60px, min-width 80px, padding 15px 5px, 12px yazı, 20px ikon üstte, zemin #f4f4f4, çerçeve #ddd (hover #aaa), köşe 3px; rozet top -3px, right -10px, 10px.
Ayrıca btn-block (tam genişlik), btn-group, dikey grup, sosyal ağ düğmeleri.

**Etiket ve rozet**

Etiket (.label): yazı %75 (yaklaşık 10.5px) bold, padding .2em .6em .3em, köşe .25em, yazı #fff, düz dolgu. Renkler: primary #3c8dbc, success #00a65a, info #00c0ef, warning #f39c12, danger #dd4b39; default zemin #d2d6de, yazı #444.
Rozet (.badge): 12px bold, padding 3px 7px, köşe 10px (hap), min-width 10px, varsayılan zemin #777; renk bg-* sınıfıyla.
Kullanım yerleri: tablo durum hücresi, yan menü sağ tarafı, üst çubuk ikonları (9px), yapılacaklar listesi (9px), kutu başlığı araçları.

**İçerik başlığı ve breadcrumb**

Kap (.content-header): padding 15px 15px 0, zemin saydam (doğrudan #ecf0f5 sayfa zemini üstünde; kutu içinde değil).
Başlık h1: 24px, margin 0; yanında small 15px, weight 300, padding-left 4px ('Dashboard  Control panel' kalıbı).
Breadcrumb: aynı satırın sağında (absolute, top 15px, right 10px), 12px, padding 7px 5px, zemin saydam, köşe 2px. Bağlantı #444; ilk öğede ikon (sağında 5px); ayırıcı '>' karakteri; etkin öğe #777.
<=991px: breadcrumb başlığın altına iner, zemin #d2d6de, ayırıcı #97a0b3.

**Sekmeler (nav-tabs-custom)**

Kap: zemin #fff, köşe 3px, gölge 0 1px 1px rgba(0,0,0,.1), margin-bottom 20px (kutu ile aynı yüzey).
Sekme şeridi: alt çizgi 1px #f4f4f4. Her sekmenin üstünde 3px saydam çizgi, margin-right 5px.
Sekme bağlantısı: padding 10px 15px, yazı #444, köşe 0, zemin saydam; hover yazı #999.
Etkin sekme: üst çizgi 3px #3c8dbc, zemin #fff, sağ ve sol çizgi 1px #f4f4f4.
Renk varyantları: tab-info #00c0ef, tab-danger #dd4b39, tab-warning #f39c12, tab-success #00a65a.
Başlıklı sürüm: şeritte li.header (20px, line-height 35px, padding 0 10px) solda, sekmeler 'pull-right' ile sağda.
İçerik (.tab-content): padding 10px, alt köşeler 3px.
Ayrıca nav-pills: etkin öğede üst çizgi 3px #3c8dbc, weight 600. nav-stacked: etkin öğede sol çizgi 3px #3c8dbc; kutu içinde öğeler arası 1px #f4f4f4.

**Uyarı (alert) ve callout**

Alert: tam dolgulu, yazı #fff, köşe 3px, padding 15px, margin-bottom 20px, 1px koyu çerçeve. Zemin / çerçeve: success #00a65a / #008d4c; danger #dd4b39 / #d73925; warning #f39c12 / #e08e0b; info #00c0ef / #00acd6. Başlık h4 weight 600, başında ikon (sağında 10px). Kapatma çarpısı: #000, opaklık .2 (hover .5). İçindeki bağlantı #fff altı çizili.
Callout: aynı dolgu renkleri, yazı #fff, köşe 3px, padding 15px 30px 15px 15px, margin-bottom 20px; sol kenarda 5px daha koyu çizgi: danger #c23321, warning #c87f0a, info #0097bc, success #00733e. Başlık h4 weight 600. Kapatma düğmesi yok (kalıcı not; fatura sayfasının başında kullanılmış).

**İlerleme çubuğu**

Ray: zemin #f5f5f5, yükseklik 20px (Bootstrap); AdminLTE gölgeyi kaldırır, köşe 1px.
İnce boylar: sm 10px, xs 7px, xxs 3px. Dikey: 30px x 200px (sm 20px, xs 10px, xxs 3px genişlik).
Dolgu: primary #3c8dbc, success #00a65a, info #00c0ef, warning #f39c12, danger #dd4b39. Şeritli sürüm: 45 derece rgba(255,255,255,.15) desen.
progress-group: üstte etiket (weight 600) solda, sayı sağda; altında çubuk.
Tablo hücresinde margin 0 (xs boy). Info-box içinde 2px.

**Modal**

Genişlik: 600px (>=768px), modal-lg 900px (>=992px), modal-sm 300px; üstten 30px, yatay ortalı.
Gövde (.modal-content): köşe 0, çerçeve yok, gölge 0 2px 3px rgba(0,0,0,.125) (Bootstrap'in ağır gölgesi kaldırılmış).
Başlık, gövde, alt: padding 15px. Başlık alt çizgisi ve alt bölüm üst çizgisi 1px #f4f4f4. Alt bölümde düğmeler sağa yaslı. Kapatma çarpısı sağ üstte, 21px, opaklık .2.
Perde: rgba(0,0,0,.3) + #000 opaklık .5.
Renkli modal: gövde ana renk, başlık ve alt bölüm koyu ton, yazı #fff. Örnek primary: gövde #3c8dbc, başlık/alt #357ca5, çizgi #307095. Diğerleri: info #00c0ef / #00a7d0 / #0097bc; success #00a65a / #008d4c / #00733e; warning #f39c12 / #db8b0b / #c87f0a; danger #dd4b39 / #d33724 / #c23321. İçinde btn-outline kullanılır.

**Zaman çizelgesi (timeline)**

Dikey çizgi: 4px genişlik, #ddd, left 31px, köşe 2px.
Öğe ikonu: 30x30px daire, left 18px, ikon 15px, varsayılan zemin #d2d6de / ikon #666; renk bg-* ile.
Öğe kartı: margin-left 60px, margin-right 15px, zemin #fff, köşe 3px, gölge 0 1px 1px rgba(0,0,0,.1). Öğeler arası 15px.
Kart içi: saat sağ üstte (#999, 12px, padding 10px); başlık 16px #555, padding 10px, alt çizgi 1px #f4f4f4 (bağlantı weight 600); gövde ve alt bölüm padding 10px; altta xs boy düğmeler.
Tarih etiketi (.time-label): weight 600, padding 5px, köşe 4px, bg-* dolgulu.
timeline-inverse (beyaz kutu içinde kullanım): kart zemin #f0f0f0, çerçeve 1px #ddd, gölgesiz.

**Yan menü ağaç yapısı ve rozetleri**

Kullanıcı paneli (üstte): padding 10px, 45px daire resim, ad weight 600, altında 11px durum satırı.
Arama: margin 10px, köşe 3px, yükseklik 35px, zemin #374850.
Bölüm başlığı (li.header): padding 10px 25px 10px 15px, 12px, yazı #4b646f, zemin #1a2226 (demoda büyük harfle yazılmış metin).
Üst düzey öğe: padding 12px 5px 12px 15px (yaklaşık 44px yükseklik), 14px, yazı #b8c7ce, ikon sütunu 20px, solda 3px saydam çizgi. Hover/etkin: zemin #1e282c, yazı #fff; etkinde sol çizgi #3c8dbc.
Alt menü (treeview-menu): zemin #2c3b41, margin 0 1px, padding-left 5px. Öğe padding 5px 5px 5px 15px (yaklaşık 30px yükseklik), 14px, yazı #8aa4af, etkin/hover #fff; başında daire ikon. İç içe düzeyde padding-left 20px.
Açma oku: sağda sola bakan ok (right 10px, dikey ortalı); açıkken -90 derece döner (.5s).
Sağ taraf rozetleri (.pull-right-container): right 10px, dikey ortalı; birden çok etiket yan yana (label-primary, bg-green 'new', sayı etiketleri), aralarında 5px.
Daraltılmış (50px): yalnız ikonlar; hover'da etiket ve alt menü 180px genişlikte sağa açılır, sağ köşeler 4px.

**Üst çubuk bildirim menüleri**

Tetikleyici: 50px yüksekliğinde ikon, sağ üstünde 9px rozet (label-success / warning / danger).
Açılır panel: genişlik 280px, padding 0, gölge yok, çerçeve 1px #eee.
Başlık satırı: padding 7px 10px, 14px, yazı #444, zemin #fff, alt çizgi 1px #f4f4f4, üst köşeler 4px.
Liste: max-height 200px, kaydırmalı. Öğe padding 10px, alt çizgi 1px #f4f4f4, hover zemin #f4f4f4.
- Bildirim öğesi: 20px ikon sütunu + tek satır metin (taşarsa üç nokta), yazı #444.
- Mesaj öğesi: 40x40px resim; başlık 15px #444; saat 10px #999 sağ üstte; metin 12px #888.
- Görev öğesi: başlık 14px #666 + ilerleme çubuğu.
Alt bağlantı: ortalı, 12px, padding 7px 10px, yazı #444, alt köşeler 4px.
Kullanıcı menüsü: 280px; başlık bloğu 175px, zemin #3c8dbc, ortalı, 90px daire resim (3px rgba(255,255,255,.2) çerçeve), ad 17px rgba(255,255,255,.8), altında 12px; gövde padding 15px (üst çizgi #ddd, alt çizgi #f4f4f4); alt bölüm zemin #f9f9f9, padding 10px, solda ve sağda birer default düğme.
Genel açılır menü: öğe yazı #777, hover zemin #e1e3e9 yazı #333, ayırıcı #eee.

**Sağ kontrol paneli**

Genişlik 230px, sağdan .3s ile kayar, padding-top 50px.
Koyu sürüm (demoda kullanılan): zemin #222d32, yazı #b8c7ce. Sekme şeridi: sekme zemin #181f23, hover #1c2529, etkin #222d32 yazı #fff, ayırıcı çizgi #141a1d; ikon 16px.
İçerik padding 10px 15px. Başlık (.control-sidebar-heading) 16px, #fff, padding 10px 0. Alt başlık 14px, #fff.
Menü öğesi: padding 10px 15px, hover #1e282c; 35px daire ikon solda, metin margin-left 45px, açıklama 11px.
İçerik türleri: son etkinlikler, görev ilerlemeleri (xxs çubuk), ayar anahtarları.
Açık sürüm: zemin #f9fafc, sol çizgi 1px #d2d6de, yazı #5e5e5e, sekme zemin #e8ecf4, başlık #111, hover #f4f4f5.

**Fatura ve profil parçaları**

Fatura kâğıdı (.invoice): zemin #fff, çerçeve 1px #f4f4f4, padding 20px, margin 10px 25px (kutu değil, gölgesiz). Başlık h2.page-header 22px, altında küçük açıklama #666. Yazdırmada çerçeve ve boşluk sıfırlanır, üç sütun korunur.
Profil resmi (.profile-user-img): 100px, daire, 3px #d2d6de çerçeve, 3px iç boşluk. Ad 21px ortalı; altında soluk unvan.
Çerçevesiz liste (.list-group-unbordered): yalnız üst ve alt çizgi, yatay dolgu 0; solda etiket (kalın), sağda değer.
Gönderi (.post): alt çizgi 1px #d2d6de, 15px boşluk, yazı #666.
Kullanıcı bloğu (.user-block): 40px resim, ad 16px weight 600, açıklama 13px #999.
Description-block (kutu altı özet hücresi): ortalı, başlık 16px weight 600, altında büyük harf etiket; hücreler arası 1px #f4f4f4 dikey çizgi (.border-right).

### Sayfa kalıpları

Her sayfada ortak iskelet: içerik başlığı (h1 + küçük açıklama, sağda breadcrumb) doğrudan gri zeminde; altında 15px dolgulu içerik; her şey beyaz kutular içinde, 12 kolon ızgarada.

GÖSTERGE SAYFASI 1 (index.html)
- 1. sıra: 4 renkli small-box (aqua, yeşil, sarı, kırmızı), her biri col-lg-3 col-xs-6; büyük rakam + açıklama + soluk ikon + 'More info' şeridi.
- 2. sıra, iki sütun (col-lg-7 ve col-lg-5), kutular sürüklenip sıralanabilir.
- Sol sütun: başlıklı sekmeli grafik (nav-tabs-custom, sekmeler sağda, içerik no-padding); sohbet kutusu (box-success); yapılacaklar listesi (box-primary, başlıkta küçük sayfalama, altta sağa yaslı 'ekle' düğmesi); hızlı e-posta formu (box-info).
- Sağ sütun: tam renk dolgulu degrade kutular (harita light-blue, satış grafiği teal, takvim green); alt bölümlerinde üçlü özet hücreleri (col-xs-4, ortalı).

GÖSTERGE SAYFASI 2 (index2.html)
- 1. sıra: 4 beyaz info-box (col-md-3 col-sm-6 col-xs-12), solda renkli ikon bloğu.
- 2. sıra: tam genişlik 'aylık özet' kutusu: with-border başlık, araçlar (daralt, açılır menü, kapat); gövdede col-md-8 grafik + col-md-4 hedef ilerleme çubukları (progress-group); altta 4 description-block (col-sm-3 col-xs-6).
- 3. sıra: col-md-8 (harita kutusu + yanında renkli özet şeridi, sohbet, üye listesi, son siparişler tablosu) ve col-md-4 (tam renkli info-box'lar, halka grafik, ürün listesi).

LİSTE / TABLO SAYFASI (tables/data.html, tables/simple.html)
- Tam genişlik (col-xs-12) kutu: box-header'da başlık; box-body içinde tablo.
- Veri tablosunda süzme ve sayfalama DataTables'ın kendi satırlarıyla (üstte kayıt sayısı + arama, altta bilgi + sayfalama) gelir.
- Basit tablolarda başlığın sağında araç olarak arama girişi ya da küçük sayfalama; gövde no-padding; durumlar etiket/rozetle, oranlar ince ilerleme çubuğuyla gösterilir.
- Varyantlar: bordered, striped, hover, condensed, responsive (yatay kaydırma).
- Ayrı bir filtre paneli, toplu işlem çubuğu ya da satır eylem menüsü kalıbı bu sayfalarda yok.

FORM SAYFASI (forms/general.html, forms/advanced.html)
- İki sütun (col-md-6 + col-md-6); her form kendi renkli üst çizgili kutusunda (box-primary, box-info, box-warning...).
- Kalıp: box-header with-border (başlık) > form > box-body (alanlar alt alta, etiket üstte) > box-footer (gönder düğmesi).
- Yatay form sürümü: etiket col-sm-2, alan col-sm-10; alt bölümde 'iptal' solda (default), 'kaydet' sağda (renkli).
- Örnekler: farklı boylar, farklı genişlikler (satır içinde col-xs-3/4/5), ekli girişler, doğrulama durumları, onay kutusu/radyo, seçim listeleri.
- Gelişmiş sayfa: select2, tarih ve tarih aralığı seçici, saat seçici, renk seçici, giriş maskeleri, iCheck; kutu başlığında daralt/kapat araçları.

DETAY / PROFİL SAYFASI (examples/profile.html)
- Sol col-md-3: profil kutusu (box-primary: ortalı 100px resim, ad, soluk unvan, çerçevesiz etiket-değer listesi, tam genişlik düğme) + 'hakkında' kutusu (with-border başlık, ikonlu alt başlıklar, soluk metin, etiketler).
- Sağ col-md-9: nav-tabs-custom ile sekmeler: etkinlik akışı (gönderiler), zaman çizelgesi (timeline-inverse), ayarlar (yatay form).

FATURA / BELGE SAYFASI (examples/invoice.html)
- Üstte bilgi callout'u.
- Beyaz 'kâğıt' bölümü: başlık satırı (firma + sağda tarih), üç sütunlu taraf bilgisi (col-sm-4), şeritli kalem tablosu, altta iki sütun (solda ödeme yöntemleri ve not, sağda toplamlar tablosu).
- En altta yazdırmada gizlenen düğme satırı: solda 'yazdır' (default), sağda 'ödeme' (success) ve 'PDF' (primary).

### Derinlik ve ayrışma araçları

Tema neredeyse tümüyle düzdür; derinlik beş araçla kurulur:

1. Zemin / panel kontrastı (ana araç): gri-mavi sayfa zemini #ecf0f5 üstünde saf beyaz #fff kutular. Sayfa başlığı kutuya alınmaz, doğrudan zeminde durur.
2. Koyu kabuk: koyu yan menü (#222d32) ve dolu renkli üst çubuk (#3c8dbc) içerik alanını çerçeveler. Logo alanı bir ton koyu (#367fa9), menü bölüm başlığı bir ton koyu (#1a2226), alt menü bir ton açık (#2c3b41); hiyerarşi ton farkıyla verilir.
3. Üst renk çizgisi: kutunun üstünde 3px düz renk çizgi hem kimliği hem anlamı taşır (gri, mavi, yeşil, sarı, kırmızı, aqua). Aynı fikir sekmelerde (etkin sekmede 3px üst çizgi) ve menüde (etkin öğede 3px sol çizgi) yinelenir.
4. Tek ve çok hafif gölge: tüm yüzeylerde aynı değer, 0 1px 1px rgba(0,0,0,.1) (box, small-box, info-box, nav-tabs-custom, timeline kartı). Yükselti katmanı yok; modal bile 0 2px 3px rgba(0,0,0,.125). Açılır menülerde gölge tamamen kaldırılmış, yerine 1px #eee çerçeve var.
5. İnce iç çizgiler: kutu başlığı altı, kutu altı, tablo satırları ve modal bölümleri 1px #f4f4f4 ile ayrılır (beyaz üstünde neredeyse görünmez). Dış çerçeve yalnız giriş alanlarında (#d2d6de) ve solid kutularda (renkli 1px) kullanılır.

Yardımcı araçlar:
- Tam renk dolgu: small-box, renkli info-box, alert, callout, solid kutu başlığı. Vurgu, gölgeyle değil doygun renkle yapılır.
- Renk üstü koyulaştırma: rgba(0,0,0,.1–.2) kaplamalar (small-box alt şeridi, info-box ikon bloğu, navbar hover).
- Küçük köşe yarıçapı: 2–3px (kutular 3px, small-box/info-box 2px); giriş alanları ve modal 0px. Keskin köşe 'kurumsal' etkinin önemli parçası.
- Sıkı ve tutarlı boşluk: iç dolgu 10px, sayfa dolgusu 15px, kutular arası 20px, ızgara oluğu 30px.

MUI karşılığı (öneri): Paper elevation 0 + özel tek gölge; shape.borderRadius 3; kart üstünde 3px borderTop; background.default #ecf0f5, background.paper #fff; divider #f4f4f4 yerine daha görünür bir ton.

### Dikkat edilecekler

Kontrast oranları CSS'teki renk kodlarından elle hesaplandı (yaklaşık değerler; araçla ölçülmedi).

KONTRAST (WCAG AA: normal metin 4.5:1, büyük metin ve arayüz öğesi 3:1)
- Beyaz yazı / #3c8dbc (üst çubuk, primary düğme, etiket): yaklaşık 3.7:1. Normal metin için yetersiz.
- Beyaz yazı / #00c0ef (info) yaklaşık 2.2:1; / #f39c12 (warning) yaklaşık 2.2:1; / #00a65a (success) yaklaşık 3.2:1; / #dd4b39 (danger) yaklaşık 4.1:1. small-box, alert, callout, etiket ve rozetlerin tamamı bu çiftleri kullanıyor; hiçbiri AA'yı geçmiyor.
- Menü bölüm başlığı #4b646f / #1a2226: yaklaşık 2.6:1, 12px yazıda.
- Alt menü bağlantısı #8aa4af / #2c3b41: yaklaşık 4.4:1 (sınırın hemen altı).
- Placeholder #bbb / #fff: yaklaşık 1.9:1. Kutu aracı ikonu #97a0b3 / #fff: yaklaşık 2.6:1. Breadcrumb etkin öğe #777 / #ecf0f5: yaklaşık 3.9:1.
- Tablo ve kutu çizgileri #f4f4f4 / #fff: yaklaşık 1.1:1; düşük kaliteli ekranda satırlar ayrışmaz. Giriş alanı çerçevesi #d2d6de / #fff: yaklaşık 1.5:1 (arayüz öğesi eşiği 3:1).
- Uyarlamada anlam renklerinin koyu tonları (#357ca5, #008d4c, #db8b0b, #d33724, #00a7d0) ya da daha koyusu dolgu olarak seçilmeli; uyarı sarısında koyu yazı kullanılmalı.

ODAK VE KLAVYE
- .btn:focus{outline:none}; giriş alanında odak yalnız çerçeve rengi değişimi (gölge/halka yok). Görünür odak halkası yok.
- Daraltılmış menüde alt menü yalnız fare hover'ıyla açılıyor; klavye ve dokunmatikte erişilemez.
- Kapatma çarpısı opaklık .2.

DOKUNMA HEDEFİ VE YOĞUNLUK
- Alt menü öğesi yaklaşık 30px, xs düğme 22px, sm düğme 30px, kutu aracı düğmesi yaklaşık 22px, giriş alanı 34px. 44px'in altında (MUI varsayılanı small 40px, medium 56px).
- Yazılar küçük: etiket yaklaşık 10.5px, üst çubuk rozeti 9px, mesaj saati 10px, durum satırı 11px, breadcrumb 12px.
- Kutu iç dolgusu 10px; bugünkü ölçütlerle sıkışık, veri yoğun ERP ekranı için ise avantaj. Yoğunluk bilinçli seçilmeli.

MODERN EKRAN VE YERLEŞİM
- Yan menü position absolute + min-height hilesi; fixed düzen ayrı sınıf. 230px sabit genişlik uzun Türkçe menü adlarında dar kalır (nowrap + overflow hidden ile kesilir).
- Mobilde üst çubuk 100px'e çıkar (logo + navbar alt alta); içerik sağa itilir, perde (backdrop) yok.
- Yalnız 768 / 992 / 1200px kırılımları; geniş ekranlarda (>=1600px) içerik sınırsız yayılır, 4K için ölçek yok.
- Karanlık tema yok; renkler CSS değişkeni değil, sabit kod.
- İkonlar ikon yazı tipi (Font Awesome 4, Ionicons); ekran okuyucu etiketi yok. MUI'de SVG ikon kullanılmalı.
- Büyük harf dönüşümü (info-box-text, description-text): Türkçede i/İ için lang="tr" şart.

BOOTSTRAP 3 KALINTILARI (taşınmamalı)
- Float tabanlı ızgara ve clearfix, pull-right/pull-left; flex ve grid yok.
- jQuery eklentileri (DataTables, select2, iCheck, datepicker, slimScroll); React'te MUI karşılıklarıyla yeniden kurulmalı.
- Çok sayıda !important (bg-*, text-*), eski tarayıcı önekleri ve IE filter kuralları.
- Sayfalama etkin rengi Bootstrap mavisi #337ab7 olarak kalmış; tema mavisi #3c8dbc ile tutarsız.
- Bağlantı hover'ı daha açık renge gidiyor (#72afd2): kontrast düşüyor.

ESKİMİŞ GÖRÜNEN GÖRSEL ÖĞELER
- Parlak, tam doygun dolgular (aqua #00c0ef, lime, fuchsia) ve dört farklı renkli özet kutusunun yan yana kullanımı; kurumsal finans ekranında gürültü yaratır. Üst renk çizgisi ve beyaz info-box kalıbı daha sakin.
- Degrade dolgulu kutular, small-box'ta hover'da büyüyen 90px ikon, flipInX açılır menü animasyonu.
- 175px yüksekliğinde renkli kullanıcı menüsü başlığı; yan menüde resimli kullanıcı paneli ve 'Online' durumu.
- Giriş alanı ve modal köşeleri 0px, kutu 3px, etiket .25em, rozet 10px: yarıçap ölçeği tutarsız.
- Sürüm 2.4.x hattı 2019 tarihli (alt bilgi telifi 2014-2019).

## 2. Projedeki bugünkü değerler

### ZTO finans paleti

Kaynak: frontend/src/zto/styles/ (giriş: zto-finans.css; yükleme sırası layout.css -> SB Admin/Bootstrap -> dataTables -> layout-inline.css -> Font Awesome -> pages/_index.css -> buttons/select2 -> zto-overrides.css). Tüm kurallar derlemede .zto-finans altına alınır (prefixTransform.ts); body/html/:root kuralları kökün kendisine yazılır.

1) KABUK / YAN MENÜ
- ZTO'nun kendi kabuğu (sb-topnav 56px, sb-sidenav 225px, koyu #212529) React'te ÇİZİLMİYOR; CSS'i pakette duruyor ama işaretlemesi yok (vendor/sb-admin-6.0.0-styles.css:9996-10213). ZTO ekranlarını MUI AppShell sarıyor.
- ZTO içindeki ikinci menü (pages/zt-sidebar.css): 14px genişlikte mavi ok şeridi #007bff (hover #0056b3, 18px), köşe 0 8px 8px 0, gölge 2px 0 8px rgba(0,123,255,.35). Panel: beyaz #fff, açıkken 260px, gölge 4px 0 24px rgba(0,0,0,.13). Öğe: 12px/500, renk #475569, köşe 7px; hover zemin #e7f3ff + yazı #007bff; etkin: linear-gradient(90deg,#e7f3ff,#cce3ff), yazı #0056b3, sol 3px #007bff şerit. İkon kutusu 28x28, #f1f5f9 / #64748b (etkin #b3d4ff / #0056b3). Grup başlığı 9px/700 büyük harf #94a3b8; ayırıcı #e2e8f0. "Yeni" eylemi: #f0fdf4 zemin, #16a34a yazı, 1px kesik #bbf7d0.

2) ZEMİN
- Kök zemini BEYAZ #fff, yazı #212529 (sb-admin:61-70 body kuralı köke taşınır). Gri sayfa zemini yok; istisnalar: tanım ekranları --definition-bg #f4f7fb (pages/definition-list.css:8-20), reçeteli raporlar --rcp-bg #f5f8fd (scoped/recipe-report-common.css:104-112).

3) BİRİNCİL RENK
- Bootstrap 4 mavisi #007bff (--primary); hover #0069d9 / kenar #0062cc; bağlantı #007bff, hover #0056b3; odak halkası rgba(0,123,255,.25). Yumuşak tonlar: #e7f3ff, #cce3ff, #e8f2ff, #c3dfff.
- Sayfa CSS'lerinde ikinci bir mavi ailesi yoğun: #3b82f6 (168 kullanım), #2563eb (71), #1d4ed8 (54), #1e40af (62), #eff6ff, #dbeafe, #bfdbfe (Tailwind tonları). Yani "ZTO mavisi" tek renk değil: #007bff + #3b82f6/#2563eb birlikte.

4) BAŞLIKLAR
- Sayfa başlığı kartı (pages/erp-header.css, ZtoPageHeader.tsx): .card-header.bg-white = beyaz #fff, alt çizgi 1px #e2e8f0, gölge 0 1px 3px rgba(0,0,0,.02), dolgu 10px 20px; başlık h6 14px/600 koyu; ikon kutusu 38x38, linear-gradient(135deg,#f8f9fa,#e9ecef), kenar #dee2e6, köşe 8px, ikon #495057; kırıntı 11px #6c757d, ayırıcı #cbd5e0, son öğe text-primary.
- Renkli kart başlıkları (vendor/layout.css:49-178): custom-card-header linear-gradient(to right,#007bff,#65aaff) beyaz yazı; yeşil #28a745->#66bb6a; turuncu #e57c00->#ff9800; mavi tablo #2843A7->#608CD9; kırmızı #dc3545->#ff6b6f; köşe 10px 10px 0 0; gölge 0 4px 6px rgba(0,0,0,.2).
- Üst panel (pages/all-transactions.css): başlık 16px/700 #0f172a, alt yazı 12px #64748b, karşılama kutusu düz #007bff, beyaz yazı, köşe 16px.
- Modal (layout.css:262-292): başlık düz #007bff beyaz yazı 700, gövde #f9f9f9, altlık #f1f5f9, köşe 8px; hata başlığı #ff0000.
- Sekmeler (vendor/layout-inline.css): alt çizgi 2px #e9ecef, zemin #f8f9fa->#fff; sekme 12px/600 #6c757d; etkin #007bff yazı, 3px #007bff alt çizgi, zemin #fff->#e7f3ff, 2 sn'lik parlama animasyonu.

5) PANEL / KART
- .card: beyaz #fff, kenar 1px rgba(0,0,0,.125), köşe 12px (ZTO'nun değiştirdiği değer; sb-admin:4329-4339), gölge yok. .card-header / .card-footer zemin rgba(0,0,0,.03), dolgu .75rem 1.25rem; .card-body dolgu 1.25rem.
- .custom-card: kenarsız, köşe 12px, gölge 0 4px 6px rgba(0,0,0,.3).
- KPI/stat kartları: dikey/çapraz gradyan şeritler (--card-color-start/end): mavi #3b82f6->#06b6d4, yeşil #10b981->#84cc16, turuncu #f59e0b->#f97316, mor #8b5cf6->#d946ef (ör. scoped/payments.css:891-912).
- info-box (scoped/customer-account-report.css:7-35): köşe 5px, beyaz yazı, zemin bg-success #28a745 / bg-danger #dc3545.

6) TABLO
- Bootstrap tabanı: hücre dolgusu .75rem (table-sm .3rem), satır çizgisi 1px #dee2e6, thead alt çizgi 2px #dee2e6, zebra rgba(0,0,0,.05), hover rgba(0,0,0,.075).
- Sayfalardaki başlık: en sık #f8f9fa (11 kural) ve #f8fafc (6), yazı #475569 (15 kural), 12px/600, dolgu 8px 10px, alt çizgi 2px #dee2e6 (ör. scoped/payments.css:788-795). Tanım listeleri: #f5f8fc zemin, #53677f yazı, 9.5px/800 büyük harf, 38px yükseklik (definition-list.css:528-540). Birkaç raporda koyu başlık #343a40 / #000.
- Satır hover: #f8f9fa, #f8fafc, #fffbeb, #eff6ff (sayfaya göre değişir; tek standart yok).
- Sayfalama: bağlantı #007bff, etkin sayfa #007bff zemin + beyaz yazı, kenar #dee2e6.

7) DÜĞMELER
- Bootstrap dolu düğmeler: primary #007bff, secondary #6c757d (hover #5a6268), success #28a745 (#218838), info #17a2b8 (#138496), warning #ffc107 + koyu yazı #212529 (#e0a800), danger #dc3545 (#c82333). Dolgu .375rem .75rem, köşe .25rem (4px); btn-sm .25rem .5rem, köşe .2rem.
- "ERP" düğmeleri (erp-header.css:108-198): pastel zemin + kenar, 12px/500, köşe 6px, dolgu 6px 12px: success #f0fdf4/#bbf7d0/#166534; danger #fef2f2/#fecaca/#991b1b; primary #eff6ff/#bfdbfe/#1e40af; secondary #f8fafc/#e2e8f0/#475569; info #f0f9ff/#bae6fd/#0369a1; warning #fffbeb/#fcd34d/#92400e.
- Süzgeç düğmeleri sayfaya göre farklı: uygula #3b82f6 (kenar #2563eb) ya da mor gradyan #667eea->#764ba2; temizle #f1f5f9/#64748b ya da #6c757d (scoped/payments.css:292-310 ve :750-768 — aynı dosyada iki sürüm).

8) DURUM RENKLERİ
- Bootstrap: success #28a745, info #17a2b8, warning #ffc107, danger #dc3545. Uyarı kutuları: success #d4edda/#155724, info #d1ecf1/#0c5460, warning #fff3cd/#856404, danger #f8d7da/#721c24, primary #cce5ff/#004085.
- Sayfa CSS'lerinde (çipler, rozetler) Tailwind ailesi: yeşil #10b981/#059669/#166534/#f0fdf4/#86efac; sarı #f59e0b/#d97706/#92400e/#fffbeb/#fde68a; kırmızı #ef4444/#dc2626/#991b1b/#fef2f2/#fecaca; mavi #3b82f6/#1e40af/#eff6ff/#bfdbfe; açık mavi #0369a1/#f0f9ff/#bae6fd; mor #8b5cf6; camgöbeği #06b6d4.
- Snackbar (layout.css:232-259): success #4CAF50, error #f44336, info #007bff, gri #303030, varsayılan #333.

9) ÇERÇEVE VE NÖTRLER (kullanım sıklığına göre)
- Çizgi: #e2e8f0 (256 kullanım, en yaygın), #dee2e6, #cbd5e0, #cbd5e1, #e9ecef, #ced4da (form kenarı).
- Yüzey: #f8fafc (157), #f1f5f9 (113), #f8f9fa (102).
- Metin: #1e293b (73), #0f172a, #334155, #475569 (101), #64748b (140), #94a3b8 (137), #6c757d (104), #495057, #212529 (kök).

### ZTO finans yazı ve biçim

YAZI TİPİ
- Kök: 'Open Sans', sans-serif !important; 14px !important; satır yüksekliği 1.2 !important (vendor/layout.css:8-12, body.sb-nav-fixed -> .zto-finans.sb-nav-fixed). Yalnız 400 ve 600 ağırlıkları paketli (ZtoFinansRoot.tsx:3-4); 700/800 istekleri 600 yüzüne düşer.
- İkon: Font Awesome Free 5.15.4 CSS webfont (zto-finans.css:25). MUI ikonu kullanılmaz.
- Yazdırma/ekstre sayfaları: "Courier New" 11px (scoped/account-statement.css:14, fund-extract.css:17).
- Bootstrap başlık ölçeği: h1 2.5rem ... h5 1.25rem, h6 1rem, ağırlık 500, satır 1.2; ancak sayfa başlıkları fiilen h6 14px/600 ya da 16px/700.

BOYUT YOĞUNLUĞU (pages/ altında kural sayısı): 12px 334, 11px 294, 10px 208, 13px 174, 14px 105, 16px 85, 9px 64, 18px 38, 8px 23. Yani fiilî gövde 11–13px; çok sıkı, küçük puntolu bir dil. Tablo başlığı 12px/600 (tanım listelerinde 9.5px/800 büyük harf); çipler 11px/600; menü 12px/500; grup başlıkları 9–10px/700 büyük harf, harf aralığı .7–.8px.

KÖŞE (pages/ + layout.css kural sayısı): 6px 151, 8px 147, 4px 103, 10px 85, 5px 61, 12px 52, 999px (hap) 51, 3px 31, 50% 25, 2px 23, 7px 19. Tek bir ölçek yok; bileşen bazında: .card 12px, modal 8px, düğme 4px (Bootstrap) / 6px (erp-btn), form alanı 4px, çip 6px, sekme şeridi 6px 6px 0 0, ikon kutusu 8px, yan menü öğesi 7px, karşılama kutusu 16px.

GÖLGE: çoğunlukla çok hafif — 0 2px 8px rgba(0,0,0,.1) (19), 0 2px 12px rgba(0,0,0,.08) (16), 0 1px 8px rgba(0,0,0,.05) (16), 0 1px 3px rgba(0,0,0,.02) (11); odak halkası 0 0 0 3px rgba(59,130,246,.1). Daha ağır olanlar renkli kart başlıklarında 0 4px 6px rgba(0,0,0,.2) ve .custom-card 0 4px 6px rgba(0,0,0,.3). Bootstrap .card'ın kendisi gölgesiz (yalnız 1px kenar).

GRADYAN: yaygın. Nötr yüzeyler (#f8f9fa->#e9ecef, #f8fafc->#e2e8f0), renkli başlıklar, KPI şeritleri, etkin menü öğesi ve sekme. Düz renk değil; "düz AdminLTE" dilinden ayrışan en belirgin özellik.

ÖLÇÜLER: form alanı yüksekliği calc(1.5em + .75rem + 2px), kenar #ced4da; .container-fluid yan dolgu 1.5rem (tanım ekranlarında 10px 12px 0); ZTO sayfalarında sabit genişlik/yükseklik varsayımları var: scoped/customer-accounts.css:36 min-width 1240px; account-transactions.css:87-98 calc(100vh - 3.5rem) ve calc(100vh - 180px); exchange-break-report.css:12 calc(100vh - 200px); recipe-report-common.css:121 min-height calc(100vh - 60px); yapışkan öğeler top 78px / 80px (transfer-center.css:502, account-transactions.css:3129).

KATMAN: ZTO katmanları MUI AppBar (1201) üstüne taşınmış — açılır menü 1210, modal arka planı 1390, modal 1400, select2 1405, popover 1410, tooltip 1420 (zto-overrides.css:9-34).

### ZTO stillerinin AdminLTE ile ilişkisi

SONUÇ: ZTO CSS'i AdminLTE kökenli DEĞİL. Kökeni Start Bootstrap "SB Admin 6.0.0" + içine derlenmiş Bootstrap 4.4.1 (vendor/sb-admin-6.0.0-styles.css başlığı; vendor/LICENSES.md). Üstüne ZTO'nun kendi CSS'i (layout.css, sayfa CSS'leri), DataTables 1.10 (Bootstrap 4 teması), DataTables Buttons 2.2.2, Select2 4.1.0-rc.0 + bootstrap teması, Font Awesome 5.15.4 geliyor. package.json'da admin-lte ya da bootstrap paketi yok.

SINIF ADI TARAMASI (src/zto altında, büyük/küçük harf duyarsız):
- content-wrapper, main-sidebar, main-header (AdminLTE anlamında), skin-*, small-box, .box / box-header / box-body, sidebar-menu, control-sidebar, .wrapper: 0 eşleşme.
- "main-header" eşleşmeleri yalnız ZTO'nun kendi .stat-main-header sınıfı; "box-header" eşleşmeleri .account-box-header / .bank-box-header / .cash-box-header — AdminLTE ile ilgisiz.
- .info-box ailesi (info-box, info-box-icon, info-box-content, info-box-text, info-box-number): VAR, tek dosyada — scoped/customer-account-report.css:7-35, kullanım CustomerAccountReportPage.tsx:597-606 (bg-success / bg-danger). Adlar AdminLTE ile aynı ama kurallar ZTO'nun kendi tanımı (köşe 5px, beyaz yazı, ikon float sol 2rem); AdminLTE CSS'i yüklenmiyor. Ad benzerliği dışında bağ yok.
- .treeview: scoped/check-documents.css'te ZTO'nun kendi belge listesi; AdminLTE yan menü "treeview"ı değil.
- SB Admin'in kendi kabuk sınıfları (sb-nav-fixed, sb-topnav, sb-sidenav, sb-sidenav-dark/light, #layoutSidenav, #layoutSidenav_nav, #layoutSidenav_content) CSS'te duruyor; React'te yalnız kök sınıfı sb-nav-fixed kullanılıyor (ZtoFinansRoot.tsx:23), kabuk işaretlemesi yok.

ORTAK YAPI (Bootstrap 4 üzerinden dolaylı benzerlik): .card / .card-header / .card-body / .card-footer, .table (+ -sm, -striped, -hover, -bordered), .btn + .btn-{primary|secondary|success|info|warning|danger} + .btn-sm, .badge-*, .alert-*, .modal-*, .nav-tabs, .form-control, .input-group, .dropdown-menu, .pagination / .page-link, ızgara (.row, .col-md-*), yardımcılar (d-flex, text-right, mb-*, font-weight-bold). AdminLTE 3 de Bootstrap 4 üzerine kurulu olduğu için bu sınıf adları AdminLTE 3 ile aynıdır; kullanıcının verdiği adres (adminlte.io/themes/AdminLTE/) ise AdminLTE 2.x demosudur ve o sürüm Bootstrap 3 + .box / .content-wrapper / .skin-* kullanır — bu sürüm ayrımı bu adımda siteden DOĞRULANMADI (genel bilgi).

BENZERLİK DÜZEYİ: orta-düşük.
- Benzer: aynı "yönetim paneli" ailesi; Bootstrap mavi/yeşil/sarı/kırmızı durum mantığı; kart + başlık + tablo iskeleti; DataTables + Select2 eklentileri; 14px gövde; Font Awesome ikonları; üst çubuk + sol menü kabuk fikri (SB Admin'in özgün kabuğu 56px üst çubuk / 225px koyu #212529 menü — AdminLTE kabuğuna en yakın kısım, ama React'te çizilmiyor).
- Farklı: ZTO zemini beyaz (AdminLTE gri içerik zemini kullanır); ZTO kartları 12px köşeli ve gradyan başlıklı (AdminLTE düz, küçük köşeli, üstten renk şeritli kutu); ZTO birincil mavisi #007bff + #3b82f6 (AdminLTE 2 skin-blue mavisi daha soluk/çelik tonda); ZTO'da yoğun gradyan, pastel "erp" düğme/çip dili ve 9–12px küçük punto var; ZTO yazı tipi Open Sans (AdminLTE 2: Source Sans Pro). AdminLTE'ye ait renk kodu ve ölçüler bu adımda okunmadı: DOĞRULANAMADI.

### MUI teması

Dosya: frontend/src/theme.ts (72 satır, tek tema, createTheme(..., trTR)). Sağlayıcı: src/main.tsx:43-54 tek ThemeProvider + CssBaseline; varyant/koyu tema yok. @mui/material ^6.4.0.

BRAND sabiti (dışa aktarılır; 6 dosyada 16 kullanım: BrandLogo, CenteredCard, ProcessChain, HomePage, DriverApp, SaasConsole):
- light #6689ff, main #3a6ed1, dark #254fa8, ink #1e293b, soft #eef4ff, softBorder #dbe7ff
- gradient: linear-gradient(135deg, #6689ff, #3a6ed1)
- backdrop: iki radyal ışık lekesi rgba(125,156,255,.55) ve rgba(37,79,168,.55) + linear-gradient(135deg,#6689ff,#3a6ed1 82%) (giriş ekranı ve ana sayfa bandı)

PALET (tanımlı olanlar): primary main #3a6ed1 / light #6689ff / dark #254fa8; background.default #f4f7fc; text.primary #1e293b, text.secondary #64748b; divider #e2e8f0.
PALET (tanımsız, MUI varsayılanı): background.paper #fff; secondary #9c27b0; success #2e7d32; warning #ed6c02; error #d32f2f; info #0288d1. shadows[] ve spacing varsayılan (8px birim).

BİÇİM: shape.borderRadius 10. Diyalog 16. ListItemButton 10. (10 Card'da satır içi borderRadius: 3 = 30px temayı eziyor — docs/devreye-alma/ek/04_frontend_tasarim.md 6.1.)

YAZI TİPİ: gövde 'Plus Jakarta Sans', 'Segoe UI', sans-serif (400–800 paketli); başlık 'Sora' (500–700) yalnız h5 (700) ve h6 (600) için; button 600 + textTransform none. Diğer tipografi kademeleri MUI varsayılanı (body1 1rem=16px, body2 .875rem=14px).

BİLEŞEN GEÇERSİZ KILMALARI (yalnız 6 bileşen):
- MuiButton: contained boxShadow none; containedPrimary zemin BRAND.gradient, hover aynı gradyan + brightness(1.05), disabled #cbd5e1.
- MuiAppBar: zemin BRAND.gradient, boxShadow none.
- MuiTab: textTransform none, 600.
- MuiTableCell.head: 700, renk #334155, zemin #f8fafc.
- MuiDialog.paper: köşe 16.
- MuiListItemButton: köşe 10, margin 2px 8px; seçili zemin #eef4ff, yazı ve ikon #3a6ed1, hover aynı.
Geçersiz kılınmayanlar: MuiPaper, MuiCard, MuiTableContainer, MuiDrawer, MuiChip, MuiAlert, MuiTextField, MuiTabs, MuiToolbar (hepsi MUI varsayılanı).

SABİT RENK KULLANIMI: components/ ve pages/ altında BRAND dışı hex neredeyse yok (#fff ve ProcessChain'de #e0ecff, #cfe0ff). Durum renkleri MUI palet adlarıyla veriliyor (color="success|warning|error|info" 55 kullanım) — palet değişince kendiliğinden döner.

ZTO İLE BUGÜNKÜ ÖRTÜŞME: text.primary #1e293b, text.secondary #64748b, divider #e2e8f0 ve tablo başlığı #f8fafc / #334155 ZTO sayfa CSS'lerinin en sık kullandığı nötrlerle aynı. background.default #f4f7fc, ZTO tanım ekranı zemini #f4f7fb ve rapor zemini #f5f8fd ile neredeyse aynı. Ayrışan: birincil mavi (#3a6ed1 + mor uçlu gradyan, ZTO'da #007bff / #3b82f6), köşe (10/16, ZTO düğme 4–6 / kart 12), yazı tipi (Plus Jakarta Sans + Sora, ZTO Open Sans), gövde boyutu (14–16px, ZTO 11–13px).

### Uygulama kabuğu

Dosya: frontend/src/components/AppShell.tsx (179 satır). Tüm kiracı rotalarını sarar; /zto-finans de bunun içinde (src/App.tsx <Route element={<AppShell />}>).

ÜST ÇUBUK: MUI AppBar position="fixed", zIndex drawer+1 = 1201, yazdırmada gizli. Zemin BRAND.gradient (linear-gradient(135deg,#6689ff,#3a6ed1)), gölge yok, yazı beyaz. Yükseklik MUI Toolbar varsayılanı: 64px (>=600px), 56px (<600px); temada özelleştirilmemiş. İçerik soldan sağa: (md altında) menü düğmesi; BrandLogo onDark size 30 (üç dikey çubuk + "Blackrose" Sora 700 18px + "Nakliye" 600 ~10.8px, beyaz); ActiveCompanySwitcher (variant="standard", color inherit — koyu zemine göre yazılmış); ad/hesap düğmesi (/account, en çok 160px); "Çıkış" düğmesi (LogoutIcon). Arama, bildirim, kullanıcı menüsü, kırıntı yok.

YAN MENÜ: MUI Drawer, DRAWER_WIDTH = 240px; md (>=900px) üstünde permanent, altında temporary (üst çubuktaki düğmeyle açılır). Zemin beyaz #fff (background.paper), sağ kenar 1px #e2e8f0 (MUI varsayılanı), gölge yok. Üstte boş Toolbar (AppBar altı boşluğu). Logo menüde değil, üst çubukta. Daraltma (mini/ikon rayı) yok.

MENÜ YAPISI: iki düz <List component="nav">, arada Divider; grup başlığı, alt menü, rozet yok.
- MODULE_ITEMS (11): /dashboard, /finance (FINANCE_VIEW), /zto-finans (FINANCE_VIEW, etiket "ZTO Finans"), /operations, /crm, /fleet, /warehouse, /customs, /driver, /integrations, /reports.
- ADMIN_ITEMS (4): /users, /roles, /audit, /subscription.
- Öğe: ListItemButton köşe 10px, margin 2px 8px; ikon small (20px), ListItemIcon minWidth 36; seçili zemin #eef4ff + yazı/ikon #3a6ed1; seçim kuralı yol eşit ya da "yol/" ile başlıyor. İzin yoksa öğe gizli.

İÇERİK ALANI: <main> flexGrow 1, minWidth 0, dolgu md 24px / xs 16px; üstte Toolbar boşluğu; zemin #f4f7fc; içerik genişliği kısıtı (maxWidth) yok. Yazdırmada dolgu 0, kabuk gizli.

ZTO EKRANLARINI NASIL SARIYOR (src/zto/finans/ZtoFinansLayout.tsx, src/zto/ZtoFinansRoot.tsx):
- <main> içinde <div class="zto-finans sb-nav-fixed [sayfa sınıfı]"> -> .zto-finans-layout (flex) -> ZtoFinanceSidebar (.zt-sidebar) + .zto-finans-content (sayfa).
- ZTO kökü kendi zeminini (#fff), rengini (#212529) ve yazı tipini (Open Sans 14px) taşır; zto/ altında @mui içe aktaran dosya yok. Sonuç: #f4f7fc zeminli, 24px dolgulu MUI <main> içinde beyaz bir ZTO bloğu.
- ZTO yan menüsü kabuk ölçülerine SABİT sayılarla bağlı (pages/zt-sidebar.css "Blackrose eki", :234-301): position sticky; top 64px (<=599.95px'te 56px); margin-top -24px (<=899.95px'te -16px) ile <main> dolgusunu geri alır; yükseklik calc(100vh - 64px) / calc(100vh - 56px); genişlik 0, ok ve panel içeriğin üstüne taşar.
- Aynı sabitler testlerde de var: frontend/e2e/zto-finans.spec.ts:167-168 (appBar 64 / 56), src/components/AppShell.test.tsx:88-107 (header.MuiAppBar-root, .MuiDrawer-docked, md dolgusu tam 24px).
- ZTO z-index'leri AppBar'ın 1201 değerine göre ayarlı (zto-overrides.css).
- Ekranda aynı anda iki menü var: MUI Drawer (240px, beyaz) + ZTO'nun mavi oklu açılır finans menüsü (260px panel).

### Uyum ve çatışma noktaları

ÖN NOT: AdminLTE'nin kendi renk ve ölçüleri bu adımda siteden okunmadı — aşağıdaki AdminLTE değerleri (koyu yan menü ~#222d32, üst çubuk ~#3c8dbc, içerik zemini ~#ecf0f5, üst çubuk 50px, menü 230px, kutu köşesi 3px, Source Sans Pro) genel bilgidir, DOĞRULANAMADI; ilgili planlama adımı AdminLTE incelemesinden teyit etmeli.

UYUM NOKTALARI (işi kolaylaştıranlar)
1. Aynı aile: ZTO zaten Bootstrap 4 / SB Admin yönetim paneli dilinde. MUI kabuğu AdminLTE'ye yaklaşınca iki dil bugünkünden (gradyanlı, yuvarlak, Sora başlıklı MUI) daha yakın durur.
2. Nötrler hazır ortak: MUI text #1e293b / #64748b, divider #e2e8f0, tablo başlığı #f8fafc ZTO'nun en sık kullandığı değerler. Bunlar korunursa "palet ayrılmasın" isteği nötrlerde kendiliğinden sağlanır.
3. Gri içerik zemini ZTO ile çelişmez: ZTO'nun tanım ekranı #f4f7fb ve rapor zemini #f5f8fd kullanıyor; bugünkü MUI zemini #f4f7fc bunlarla aynı tonda.
4. Durum renkleri MUI'de palet adlarıyla veriliyor; success/warning/error/info tema paletinden ZTO'nun değerlerine (#28a745 / #ffc107 / #dc3545 / #17a2b8 ya da sayfa CSS'lerindeki #10b981 / #f59e0b / #ef4444) çekilebilir, sayfalara dokunmadan.
5. ZTO kökü kendi zemin/renk/yazı tipini taşıdığı için tema token değişiklikleri ZTO içine sızmaz.

ÇATIŞMA NOKTALARI
1. Birincil mavi üçe bölünür. ZTO: #007bff (+ #3b82f6 / #2563eb). MUI bugün: #3a6ed1. AdminLTE skin-blue: daha soluk çelik mavi (doğrulanamadı). AdminLTE mavisi aynen alınırsa /zto-finans'a girildiğinde üst çubuk ile ZTO'nun mavi oku, modal başlıkları (#007bff), sekmeleri ve düğmeleri yan yana iki farklı mavi gösterir. "Palet ayrılmasın" koşulu için yapı AdminLTE'den, birincil mavi ZTO'dan (#007bff ya da koyusu #0056b3 / #0062cc) alınmalı — karar gerekli.
2. Kabuk ölçüleri sabit kodlu. Üst çubuk 64/56px'ten AdminLTE ölçüsüne (50px, doğrulanamadı) ve <main> dolgusu 24/16px'ten başka değere çekilirse pages/zt-sidebar.css "Blackrose eki" (top 64/56, margin-top -24/-16, calc(100vh - 64px)) bozulur: ZTO oku üst çubuğun altında boşluk bırakır ya da altına girer. Bu ek ZTO'dan kopya değil Blackrose'a ait olduğu için değiştirilebilir; ölçüler CSS değişkenine (--app-bar-h, --app-main-pad) alınmalı. e2e/zto-finans.spec.ts:167-168 ve AppShell.test.tsx:88-107 de aynı sayıları bekliyor.
3. Koyu yan menü + ZTO'nun beyaz açılır menüsü. AdminLTE koyu sol menüsü gelince ZTO sayfalarında koyu menünün hemen sağında mavi ok şeridi (#007bff, 14px) ve üstüne açılan beyaz 260px panel durur; iki menü dili (koyu kalıcı + beyaz açılır) aynı ekranda. Bugün ikisi de beyaz olduğu için fark az. Seçenek: ZTO finans menü öğelerini MUI yan menüsünde alt menü (AdminLTE treeview) olarak göstermek — ama ZTO menüsü "birebir" kuralının kapsamında mı, ürün kararı gerekli.
4. Menü genişliği / daraltma. 240px -> 230px ya da ikon rayına (mini) geçiş ZTO içerik genişliğini değiştirir. ZTO'da sabit genişlik varsayımları var (scoped/customer-accounts.css:36 min-width 1240px; yatay kaydırma kendi kabında). Daralan menü ZTO'ya yarar, genişleyen zarar verir. İçerik alanına maxWidth konursa /zto-finans muaf tutulmalı.
5. Beyaz ZTO bloğu gri zeminde "kutu içinde kutu". AdminLTE içerik zemini bugünkünden daha koyu griyse 24px dolgu içindeki beyaz ZTO kökü belirgin bir beyaz levha gibi görünür ve ZTO kartlarının kendi 12px köşe / kenarı ile çift çerçeve oluşur. Çözüm adayları: /zto-finans rotasında <main> dolgusunu 0 ve zeminini beyaz yapmak ya da ZTO bloğunu bilinçli tek "kutu" olarak çerçevelemek (yalnız kabuk tarafında; ZTO CSS'ine dokunmadan).
6. Köşe ve gradyan dili. AdminLTE düz renk + küçük köşe (3px, doğrulanamadı); ZTO 12px kart, 6–8px öğe, yoğun gradyan (başlıklar, KPI şeritleri, sekme parlaması). MUI AdminLTE'ye birebir çekilirse MUI ekranları ZTO'dan DAHA keskin ve düz olur — bugünkü fark tersine döner. Orta yol: MUI köşesi 4–6px (ZTO düğme/alan değerleri), kart 6–8px; gradyan MUI'den kaldırılır (ZTO'da kalır).
7. Yazı tipi ve yoğunluk. MUI: Plus Jakarta Sans + Sora, 14–16px. ZTO: Open Sans 14px kök, fiilen 11–13px. AdminLTE: Source Sans Pro 14px (doğrulanamadı). Üçüncü bir yazı tipi eklemek yerine MUI'yi Open Sans'a çekmek ZTO ile en yakın sonucu verir; ancak ZtoFinansRoot yalnız 400/600 yüklüyor — MUI 700 kullanacaksa ek ağırlık main.tsx'te yüklenmeli (yeni font yüzü ZTO içindeki kalın metinlerin görünümünü DEĞİŞTİRİR: bugün 700 istekleri 600'e düşüyor; 700 yüklenirse ZTO başlıkları kalınlaşır — "ZTO olduğu gibi kalacak" kuralını ihlal eder; bu yüzden 700 yüzü eklenmemeli ya da MUI için ayrı aile adıyla yüklenmeli).
8. Genel (global) stil sızıntısı. CssBaseline'ın evrensel kuralları ZTO kökü içinde de geçerli (prefixTransform.ts:7-14). AdminLTE görünümü için GlobalStyles ile a, h1–h6, tablo, kaydırma çubuğu, ::selection gibi genel kurallar eklenirse ZTO ekranlarına ulaşır. Yeni tema yalnız MUI bileşen geçersiz kılmalarıyla yazılmalı; genel kural gerekiyorsa :not(.zto-finans *) ile sınırlanmalı.
9. Katman sırası. ZTO modal/açılır menü z-index'leri AppBar 1201 varsayımına göre (zto-overrides.css: 1210–1420). Kabuk AppBar/Drawer z-index'i değişirse ya da yan menü üst çubuğun üstüne alınırsa (AdminLTE'de logo alanı menü sütununun üstündedir) yeniden doğrulanmalı.
10. Üst çubuk bileşenleri. ActiveCompanySwitcher (color inherit, standard) ve BrandLogo onDark koyu/renkli üst çubuğa göre yazılmış. AdminLTE üst çubuğu renkli kalırsa çalışır; açık renkli üst çubuk seçilirse ikisi de elden geçer. AdminLTE'de logo menü sütununun başında durur; bugün logo üst çubukta — taşınması AppShell.test.tsx'i etkiler.
11. İki "Finans" girişi. Menüde /finance (MUI) ve /zto-finans yan yana. MUI finans AdminLTE'ye dönünce aynı işin iki farklı görünümü daha görünür olur; AdminLTE'nin kutu/tablo dili ZTO'nun Bootstrap kart/tablo diline bugünkü MUI'den daha yakın olduğundan fark azalır ama kaybolmaz.
12. Ortak görünen ama farklı çizilen parçalar: tablo başlığı (MUI #f8fafc/#334155 700; ZTO çoğunlukla #f8f9fa/#475569 12px/600), sayfalama (MUI TablePagination; ZTO Bootstrap .page-link #007bff), modal başlığı (MUI beyaz; ZTO dolu #007bff), düğme (MUI gradyan dolu; ZTO düz dolu Bootstrap + pastel erp-btn), uyarılar (MUI Alert; ZTO Bootstrap alert pastelleri). AdminLTE'ye geçerken MUI tarafında bu beş bileşen ZTO değerlerine hizalanırsa (düz #007bff dolu düğme, renkli/dolu diyalog başlığı, #f8f9fa tablo başlığı) geçiş hissi en aza iner.
13. UserBranchScopePicker'da iki dil aynı diyalogda (docs/devreye-alma/ek/04_frontend_tasarim.md 6.11) — yeni diyalog stiliyle gözle kontrol gerekir.

DOĞRULANAMAYANLAR: ekranlar tarayıcıda açılmadı; görsel değerler CSS/TSX okumasına dayanır. AdminLTE değerleri bu adımda okunmadı. MUI varsayılan değerleri (Toolbar 64/56px, Drawer kenarı, palet varsayılanları) MUI 6'nın bilinen varsayılanlarıdır; node_modules'tan teyit edilmedi.

## 3. Eşleme

### Renk önerisi

Kısaltma: FE = frontend/src. Kontrast oranları bu oturumda WCAG formülüyle hesaplandı (beyaz ya da belirtilen yazı / zemin). Ekranlar tarayıcıda açılmadı.

İLKE: yapı AdminLTE'den (koyu menü, dolu üst çubuk, gri zemin, beyaz kutu, 3px üst çizgi), renk kodları ZTO finans CSS'inden. AdminLTE mavisi #3c8dbc kullanılmaz (beyaz yazıyla 3,67:1; ZTO'da yok). Gradyan yok.

KABUK
- Üst çubuk: #0062cc, yazı #fff (5,80:1). Kaynak: ZTO Bootstrap .btn-primary hover kenarı. AdminLTE karşılığı #3c8dbc.
- Logo alanı: #0056b3, yazı #fff (7,04:1). Kaynak: ZTO bağlantı hover / zt-sidebar ok hover. AdminLTE karşılığı #367fa9 (bir ton koyu).
- Üst çubuk öğe hover: rgba(0,0,0,.1) kaplama (AdminLTE).
- Yan menü zemini: #1e293b. Kaynak: ZTO'nun en sık koyu metin rengi (73 kullanım) = bugünkü BRAND.ink. AdminLTE karşılığı #222d32.
- Menü bölüm başlığı: zemin #0f172a, yazı #94a3b8 (6,96:1; AdminLTE'de 2,6:1). Kaynak: ZTO nötrleri.
- Menü bağlantısı: #cbd5e1 (9,85:1). Kaynak: ZTO çizgi grisi. AdminLTE #b8c7ce.
- Hover / etkin öğe: zemin #0f172a, yazı #fff, etkinde sol 3px #007bff (zemine 4,49:1). Kaynak: ZTO zt-sidebar etkin öğesinin 3px #007bff şeridi.
- Alt menü: zemin #27364b (türetilmiş: #1e293b ile #334155 arası; ZTO'da bu kod yok), bağlantı #cbd5e1 (8,24:1), etkin #fff.

ZEMİN VE PANEL
- İçerik zemini: #ecf0f5 (AdminLTE; ZTO #f1f5f9 ile #e2e8f0 arasında, aynı gri-mavi aile). Beyaza kontrast 1,14 (bugünkü #f4f7fc: 1,07). Daha sakin seçenek: ZTO #f1f5f9 (1,10).
- Panel: #fff.
- Panel üst çizgisi 3px: varsayılan #cbd5e1 (ZTO; AdminLTE #d2d6de), birincil #007bff, başarı #28a745, uyarı #ffc107, tehlike #dc3545, bilgi #17a2b8 (ZTO Bootstrap ana tonları; çizgide yazı taşımadığı için parlak ton kullanılabilir).
- İç ayırıcı: #e2e8f0 (ZTO'da 256 kullanım, bugünkü MUI divider). AdminLTE #f4f4f4 alınmaz (1,10:1, görünmüyor).
- Giriş çerçevesi: #cbd5e1 (ZTO; 1,48:1), hover #94a3b8 (2,56:1), odak #0062cc + halka rgba(0,123,255,.25) (ZTO odak halkası).

ANLAM RENKLERİ (MUI palette: main / light / dark / yumuşak zemin + yazı)
- Birincil: main #0062cc (5,80:1) / light #007bff / dark #0056b3 / yumuşak #e7f3ff + #0056b3 (6,26:1). Hepsi ZTO.
- Başarı: main #218838 (4,52:1; ZTO btn-success hover) / light #28a745 (3,13:1, yalnız çizgi ve ikon) / dark #1e7e34 (5,14:1) / yumuşak #d4edda + #155724 (6,99:1).
- Uyarı: main #ffc107 + contrastText #212529 (9,46:1; ZTO ile aynı) / dark #856404 (beyazda 5,49:1; metin için) / yumuşak #fff3cd + #856404 (4,96:1).
- Tehlike: main #dc3545 (4,53:1) / dark #c82333 (5,61:1) / yumuşak #f8d7da + #721c24 (8,25:1).
- Bilgi: main #117a8b (5,02:1; ZTO paketindeki Bootstrap btn-info active) / light #17a2b8 (3,04:1, yalnız çizgi) / dark #0c5460 / yumuşak #d1ecf1 + #0c5460 (6,92:1). #138496 dolgu olarak alınmaz (4,40:1).
- Durum etiketi (chip) pastelleri, ZTO "erp" setinden: başarı #f0fdf4/#bbf7d0/#166534 (6,81), uyarı #fffbeb/#fcd34d/#92400e (6,84), tehlike #fef2f2/#fecaca/#991b1b (7,60), birincil #eff6ff/#bfdbfe/#1e40af (8,01), bilgi #f0f9ff/#bae6fd/#0369a1 (5,57), nötr #f8fafc/#e2e8f0/#475569 (7,24).

TABLO
- Başlık: zemin #f8fafc (bugünkü MUI değeri; ZTO'da 157 kullanım), yazı #475569 (7,24:1; ZTO tablo başlığı), alt çizgi 2px #dee2e6 (ZTO thead).
- Satır çizgisi #e2e8f0; hover #f1f5f9; seçili #e7f3ff; toplam satırı zemin #f1f5f9, ağırlık 600.

METİN
- Birincil #1e293b (değişmez; #ecf0f5 üstünde 12,78:1).
- İkincil #64748b yalnız beyaz panel içinde (4,76:1). Gri zemin üstünde (sayfa alt başlığı, kırıntı) #475569 (6,62:1); #64748b orada 4,16:1 ile yetersiz.
- Soluk / devre dışı #94a3b8. Bağlantı #0062cc (beyazda 5,80; gri zeminde 5,07), hover #0056b3 (koyulaşır; AdminLTE'deki gibi açılmaz).

BRAND SABİTİ (FE/theme.ts): main #0062cc, light #007bff, dark #0056b3, ink #1e293b, soft #e7f3ff, softBorder #cce3ff. gradient ve backdrop anahtarları düz renge çevrilirse (gradient = "#0062cc") BRAND.gradient kullanan 5 dosya (HomePage:70, DriverApp:149, SaasConsole:152, ProcessChain:50/60, theme) sayfaya dokunmadan gradyansız olur; backdrop (CenteredCard:28, HomePage:32) üstündeki yazı rengi kontrol edilmeden düz renge çevrilmemeli (doğrulanamadı).

### Tasarım değişkenleri

| Değişken | AdminLTE | Önerilen | Kodda yeri |
|---|---|---|---|
| Üst çubuk yüksekliği | 50px | 56px, tüm genişliklerde (bugün 64 / 56). Gerekçe: ZTO'dan kopyalanan CSS 56px varsayıyor (account-transactions.css:87,98 calc(100vh - 3.5rem); zt-sidebar.css taban top 56px). 50px, şirket seçici ve 44px dokunma hedefi için dar. | FE/theme.ts mixins.toolbar { minHeight: 56 } (MUI 6 kaynağından teyit edilmedi); FE/components/AppShell.tsx kök Box'ta --app-bar-h; FE/zto/styles/pages/zt-sidebar.css :245, :258, :264, :294, :299 var(--app-bar-h); frontend/e2e/zto-finans.spec.ts:167 (64 -> 56) |
| Logo alanı | 230 x 50px, 20px/300, bir ton koyu | 240 x 56px (daraltılmışta 56 x 56, yalnız işaret), zemin #0056b3; AppBar içinde sol kutu (AppBar z-index 1201 değişmez) | FE/components/AppShell.tsx (Toolbar başı); FE/components/BrandLogo.tsx (Sora :22 kaldırılır, mini varyant) |
| Yan menü genişliği | 230px | 240px (değişmez; ZTO içerik genişliği aynı kalır, uzun Türkçe etiketler sığar) | FE/components/AppShell.tsx:41 DRAWER_WIDTH -> FE/theme.ts LAYOUT.navWidth; --app-nav-w |
| Daraltılmış menü genişliği | 50px (alt menü yalnız hover ile) | 56px; >=900px'te düğmeyle; tercih localStorage'da; alt menü tıklama/klavye ile açılan Menu (hover'a bağlı değil); bağlantıların aria-label'ı korunur | FE/theme.ts LAYOUT.navMiniWidth; FE/components/AppShell.tsx (durum + Drawer paper genişliği) |
| Menü geçiş süresi | transform/width .3s ease-in-out | 225ms (theme.transitions.duration.enteringScreen) | FE/components/AppShell.tsx Drawer paper sx |
| Menü öğesi | üst düzey ~44px (12px 5px 12px 15px), alt ~30px, 14px, sol 3px çizgi | üst 44px, alt 36px, 14px/400 (etkin 600), köşe 0, margin 0, sol 3px saydam -> etkinde #007bff; ikon 20px, ikon sütunu 36px | FE/theme.ts MuiListItemButton (bugünkü köşe 10 + margin 2px 8px kaldırılır); AppShell.tsx |
| Menü bölüm başlığı | 12px, padding 10px 25px 10px 15px, #4b646f / #1a2226 | 11px/600, harf aralığı .06em, padding 10px 16px, #94a3b8 / #0f172a; büyük harf CSS ile (index.html lang="tr" doğrulandı) | FE/components/AppShell.tsx (ListSubheader); gruplar MODULE_ITEMS'a group alanı |
| İçerik dolgusu | 15px | 16px, tüm genişliklerde (bugün md 24 / xs 16) | FE/components/AppShell.tsx:172 p -> --app-main-pad; zt-sidebar.css :252, :288 margin-top: calc(-1 * var(--app-main-pad)); FE/components/AppShell.test.tsx:107 (padding:24px beklentisi) |
| Kutular arası boşluk | 20px dikey, 30px ızgara oluğu | 16px (spacing 2) dikey ve yatay | Section.tsx alt boşluğu; StatGrid gap (FE/pages/reports/components.tsx:35 zaten 2) |
| Köşe yarıçapı | kutu 3px, small/info-box 2px, giriş ve modal 0, etiket .25em, rozet 10px | tek ölçek 4px (ZTO düğme/giriş .25rem); diyalog 6px; sayaç rozeti hap | FE/theme.ts shape.borderRadius 4; MuiDialog.paper 6; MuiListItemButton 0. Satır içi borderRadius: 3 (4 x 3 = 12px üretir) 10 Card'dan silinir: reports/components.tsx:14, DriverApp, DriverTripPage, HomePage, SubscriptionPage, FinanceReportPage |
| Panel gölgesi | 0 1px 1px rgba(0,0,0,.1) (tek kademe) | 0 1px 2px rgba(15,23,42,.12) | FE/theme.ts shadows[1]; MuiCard root (outlined dahil: kenar yerine gölge + üst çizgi) |
| Yüzen yüzey gölgesi | açılır menü gölgesiz + 1px #eee; modal 0 2px 3px rgba(0,0,0,.125) | menü/popover 0 4px 12px rgba(15,23,42,.14) + 1px #e2e8f0; diyalog 0 12px 32px rgba(15,23,42,.22); perde rgba(15,23,42,.5) | FE/theme.ts shadows[8], shadows[24]; MuiMenu / MuiPopover paper; MuiBackdrop |
| Panel üst çizgi kalınlığı | 3px | 3px; renk tone prop'u ile (varsayılan #cbd5e1) | FE/components/ui/Section.tsx (yeni); FE/theme.ts MuiCard root borderTop |
| Panel iç dolgusu | başlık, gövde, alt 10px | başlık 10px 16px, gövde 16px (tablo gövdesi 0), alt 10px 16px; başlık altı ve alt üstü 1px #e2e8f0 | FE/components/ui/Section.tsx |
| Yazı tipi | Source Sans Pro 300/400/600/700 (logo Helvetica Neue) | Open Sans 400 ve 600 (ZTO ile aynı aile; paket kurulu: @fontsource/open-sans 5.3.0). 500 ve 700 yüzü YÜKLENMEZ (yüklenirse ZTO'da bugün 400'e ve 600'e düşen metinler değişir). Tabular rakam desteği paket alt kümesinde doğrulanamadı. | FE/main.tsx:2-9 (Plus Jakarta + Sora importları yerine open-sans/400.css, 600.css); FE/theme.ts BODY_FONT, HEADING_FONT kalkar, fontWeightMedium 600, fontWeightBold 600; BrandLogo.tsx:22 |
| Temel yazı boyutu | 14px, satır 1.42857 | body1 14px / 1.43; body2 13px; caption 12px (bugün body1 16px) | FE/theme.ts typography.body1, body2, caption |
| Sayfa başlığı | h1 24px + small 15px/300 | 20px/600 + alt başlık 13px/400 #475569 (ZTO başlığı 14-16px; orta değer) | FE/theme.ts typography.h5; FE/components/ui/PageHeader.tsx (yeni) |
| Kutu / bölüm başlığı | 18px, satır 1 | 16px/600 | FE/theme.ts typography.h6 (SectionHeader h6 kullanıyor: FE/pages/finance/common.tsx:656; 102 kullanım kendiliğinden) |
| Gösterge rakamı | small-box 38px bold; info-box 18px bold | 24px/600, tabular-nums; ana sayfa üst sırada 28px; etiket 12px/600 büyük harf #64748b | FE/pages/reports/components.tsx:12-28 StatTile (bugün h6) -> FE/components/ui/StatTile.tsx |
| Tablo satır yüksekliği | ~37px (hücre 8px); condensed ~31px (5px) | varsayılan 37px (hücre 8px 12px, 13px / 20px); sıkı 33px (6px 12px) | FE/theme.ts MuiTableCell sizeSmall; DataTable density prop (FE/pages/finance/common.tsx:594) |
| Tablo başlığı | zeminsiz, 14px kalın, alt 2px #f4f4f4 | #f8fafc, 12px/600 #475569, alt 2px #dee2e6; sağa hizalı hücrelerde tabular-nums | FE/theme.ts:51-53 MuiTableCell.head; MuiTableCell.alignRight (165 sütun kendiliğinden) |
| Giriş alanı yüksekliği | 34px (lg 46, sm 30), etiket üstte kalın | 36px, size small varsayılan; MUI çerçeve içi kayan etiket korunur (63 süzgeç dosyası ve FormDialog'a dokunmamak için) | FE/theme.ts MuiTextField defaultProps size small; MuiOutlinedInput sizeSmall dolgu 8px 12px, 14px (MUI varsayılan small 40px: node_modules'tan teyit edilmedi) |
| Giriş çerçevesi ve odak | 1px #d2d6de, köşe 0; odak yalnız çerçeve #3c8dbc, halka yok | 1px #cbd5e1, hover #94a3b8, köşe 4; odak 2px #0062cc + 0 0 0 3px rgba(0,123,255,.25) | FE/theme.ts MuiOutlinedInput notchedOutline |
| Düğme | 34px (6px 12px), sm 30, xs 22; köşe 3; düz dolgu; odak çizgisi kaldırılmış | 36px (6px 14px, 14px/600), small 30px, xs yok; köşe 4; düz dolgu #0062cc, hover #0056b3; odak halkası korunur; nötr düğme: #f8fafc / kenar #cbd5e1 / yazı #334155 | FE/theme.ts:37-46 MuiButton (gradyan kalkar; defaultProps disableElevation) |
| Etiket (chip) | ~10.5px bold, köşe .25em, tam dolgu + beyaz yazı | 12px/600, yükseklik 22px, köşe 4px, pastel zemin + 1px kenar + koyu yazı (ZTO erp seti) | FE/theme.ts MuiChip; FE/components/ui/StatusChip.tsx (yeni) |
| Sekme | padding 10px 15px, etkin sekmede üst 3px #3c8dbc, şerit beyaz kutu | min yükseklik 44px, padding 10px 16px, 14px/600, yazı #475569, etkin #0062cc; gösterge üstte 3px #007bff; şerit beyaz panel (gölge + köşe 4) | FE/theme.ts MuiTabs (indicator top 0, height 3), MuiTab (:50); FE/components/ui/ModuleLayout.tsx (yeni) |
| Diyalog genişliği ve bantları | 600px / lg 900px / sm 300px; bölüm dolgusu 15px; çizgi #f4f4f4 | sm 600 / md 900 (MUI kırılımlarıyla aynı sayı); başlık 12px 16px, 16px/600, zemin #f8fafc, üstte 3px #007bff, alt çizgi #e2e8f0; altlık #f8fafc + üst çizgi | FE/theme.ts MuiDialog, MuiDialogTitle, MuiDialogActions; FormDialog maxWidth prop (FE/pages/finance/common.tsx:388) |
| Kırıntı | 12px, başlığın sağında, #444 / etkin #777 | 12px, başlık satırının sağında (<900px altına iner), #475569 / son öğe #1e293b | FE/components/ui/PageHeader.tsx (yeni) |
| İçerik en büyük genişliği | yok (layout-boxed 1250px) | yok (ZTO sayfalarında min-width 1240px var: customer-accounts.css:36) | FE/components/AppShell.tsx main (değişmez) |
| Alt bilgi | ~51px, beyaz, üst çizgi #d2d6de | eklenmez (ZTO sayfalarının 100vh hesaplarını bozmamak için); sürüm bilgisi kullanıcı menüsüne | FE/components/AppShell.tsx (kullanıcı menüsü) |
| Katman sırası | üst çubuk 1030, yan menü 810 | AppBar 1201, Drawer 1200 (değişmez; ZTO katmanları 1210-1420 buna göre) | FE/components/AppShell.tsx:127; FE/zto/styles/zto-overrides.css:9-34 (dokunulmaz) |
| Sürücü uygulaması dokunma hedefi | yok (AdminLTE 22-34px) | 48px / 56px korunur; AdminLTE yoğunluğu sürücüye uygulanmaz, yalnız renk, yazı tipi, köşe ve panel dili | FE/pages/driver/DriverApp.tsx:35, DriverTripPage.tsx:25 |

### Bileşen eşlemesi

| AdminLTE öğesi | Bizdeki bileşen | Değişiklik | Etkilenen sayfalar | Büyüklük |
|---|---|---|---|---|
| main-header (üst çubuk, logo alanı, menü düğmesi, kullanıcı menüsü) | Mevcut: FE/components/AppShell.tsx (AppBar bölümü), BrandLogo.tsx, ActiveCompanySwitcher.tsx | 56px, düz #0062cc, gölgesiz. Solda 240px logo kutusu (#0056b3). Menü düğmesi her genişlikte: >=900px daralt/genişlet, altında geçici menüyü açar. Sağda şirket seçici (koyu zemin korunduğu için değişmez) + tek kullanıcı menüsü (Hesabım, Çıkış; 280px, renkli başlık bloğu yok). Bildirim zili eklenmez (bildirim ucu doğrulanamadı). header.MuiAppBar-root ve main içindeki Toolbar boşluğu korunur. | Tüm kiracı rotaları; /zto-finans'ın çerçevesi dahil | M |
| main-sidebar + ağaç menü + rozetler | Mevcut: AppShell.tsx Drawer + MODULE_ITEMS / ADMIN_ITEMS | Zemin #1e293b, kenar çizgisi yok. Bölüm başlıklı gruplar (ör. Operasyon, Finans, Müşteri, Analiz, Yönetim). Etkin öğe: #0f172a + sol 3px #007bff. 56px ikon rayına daralma. Modül öğesi bağlantı olarak kalır (e2e openModule). Ağaç alt menü (modül sekmelerinin menüye taşınması) ikinci adım ve karara bağlı; yapılırsa L. Sayaç rozeti için veri kaynağı yok (doğrulanamadı). | Tüm kiracı rotaları | M |
| content-wrapper | Mevcut: AppShell.tsx <main>; FE/zto/styles/pages/zt-sidebar.css "Blackrose eki" | Zemin #ecf0f5 (palette.background.default), dolgu 16px. --app-bar-h, --app-main-pad, --app-nav-w kök Box'ta yayımlanır; "Blackrose eki" (:243-301) sabit 64/56/24/16 yerine bunları okur. /zto-finans için dolgu kararı açık soru. | Tüm kiracı rotaları; ZTO yan menü konumu | S |
| content-header + breadcrumb | Yeni: FE/components/ui/PageHeader.tsx ve ModuleLayout.tsx | Başlık (20px/600) + alt başlık + sağda kırıntı; kutu içinde değil, doğrudan gri zeminde. Detayda kayıt adı + durum etiketi + eylemler. Başlık metni ve h1 kademesi korunur (e2e'de 21 getByRole('heading')). Kırıntıdaki modül bağlantısı openModule seçicisiyle çakışmamalı (bkz. riskler). | 8 modül Layout + SaasConsole.tsx:176-191 + elle başlıklı 5 sayfa (Users, Roles, AuditLog, Account, Subscription) = ~14 dosya; 12 detay sayfası | M |
| main-footer | Yok | Uygulanmaz. Sürüm bilgisi kullanıcı menüsünde. | Yok | S |
| control-sidebar (sağ panel) | Yok | Uygulanmaz (içerik karşılığı yok). | Yok | S |
| box (başlık, araçlar, gövde, alt, no-padding, overlay) | Yeni: FE/components/ui/Section.tsx + SurfaceContext; mevcut SectionHeader (FE/pages/finance/common.tsx:648) | Beyaz yüzey, köşe 4, gölge 0 1px 2px, üst 3px (tone: default/primary/success/warning/danger/info). Başlık solda, araçlar sağda, isteğe bağlı alt çizgi; gövde 16px ya da dolgusuz; alt bölüm. Yükleniyor katmanı Skeleton ile (role=progressbar üretmez). Section/Card/Dialog içindeki DataTable kendi yüzeyini çizmez. Yol A: sayfalara dokunmadan (DataTable yüzeyli, başlık dışarıda). Yol B: başlık + süzgeç + tablo tek kutu (54 dosyada mekanik sarma). | SectionHeader 102 kullanım / 54 dosya; 14 gömülü DataTable dosyası; FinanceReportPage CARD_SX; 12 detay sayfasının bölüm bileşenleri | L |
| box-solid, degrade ve tam dolgulu kutular, widget-user | Yok (yalnız diyalog başlık bandında iz) | Uygulanmaz: gradyan ve tam renk dolgu ZTO'da kalır, MUI tarafında kullanılmaz. 14 outlined Card tema ile (MuiCard) kutu görünümüne döner. | 18 Card / 11 dosya (tema ile) | S |
| small-box (renkli özet kutusu) | Mevcut StatTile'a variant="accent" (FE/components/ui/StatTile.tsx'e taşınır) | Tam renk dolgu yerine beyaz kutu + 3px renkli üst çizgi, 28px/600 rakam, sağda soluk 40px ikon, altta "Ayrıntı" bağlantı şeridi. Yalnız ana sayfa üst sırada, en çok 4 adet. | HomePage (DashboardWidgets) | S |
| info-box (ikonlu özet kutusu) | Mevcut: StatTile + StatGrid (FE/pages/reports/components.tsx:12-42) -> ui/StatTile.tsx | Beyaz, en az 72px; solda 56px renkli ikon bloğu (koyu ton + beyaz ikon); etiket 12px/600 büyük harf; rakam 24px/600 tabular; isteğe bağlı unit, tone, icon prop'ları (value string kalır, geriye uyumlu). İlerleme çizgisi role="meter" ile. Yerel KPI kartları StatTile'a çevrilir. | StatTile 34 kullanım / 5 dosya; FinanceDashboardPage:19-36, AccountsPage:330-339, CrmDashboardPage:32-39 | M |
| Tablo + sayfalama | Mevcut: DataTable (FE/pages/finance/common.tsx:571-632) -> ui/DataTable.tsx; tema MuiTableCell | Kutu gövdesinde dolgusuz; başlık bandı #f8fafc 12px/600; hücre 8px 12px, 13px; satır çizgisi #e2e8f0; hover #f1f5f9; sağa hizalıda tabular-nums; sayfalama kutu altında; density ve toplam satırı prop'ları. DataTables eklentisinin "göster N + arama" satırı alınmaz (ölçüleri doğrulanamadı); arama FilterBar'da. | DataTable 94 kullanım / 56 dosya (kendiliğinden); elle 3 tablo: UsersPage:104, RolesPage:88, AuditLogPage:42 | M |
| Form ve giriş alanları, form kutusu | Mevcut: FormDialog + FieldDef (common.tsx:196-466); yeni: FE/components/ui/FilterBar.tsx; tema MuiTextField / MuiOutlinedInput | Giriş 36px, köşe 4, kenar #cbd5e1, odak halkası. FormDialog: başlık bandı + gövde + altlık (Vazgeç solda nötr, Kaydet sağda dolu); FieldDef.group ve span ile 2 sütun; maxWidth sm 600 / md 900. Uzun formlarda alan gruplama elle. Select2, iCheck, tarih eklentileri alınmaz; MUI karşılıkları kalır. | FormDialog 91 kullanım / 41 dosya (kendiliğinden); süzgeç TextField'ı 63 dosya (tema ile); elle gruplama 6-8 dosya (Shipments 29 alan, Quotes 27, Accounts 16, Customers 15, Vehicles 12, Drivers 11) | M |
| Düğmeler (btn, btn-flat, btn-app) | Tema: FE/theme.ts MuiButton | Gradyan kalkar; düz #0062cc, hover #0056b3; köşe 4; 36 / 30px; nötr düğme #f8fafc + #cbd5e1. btn-app ve xs boy alınmaz. Birincil eylemlere startIcon elle (232 yalnız metinli düğme). | Tüm MUI sayfaları (tema ile); ikon geçişi sayfa sayfa | S |
| label / badge | Yeni: FE/components/ui/StatusChip.tsx + tek durum sözlüğü; tema MuiChip | Tam dolgu + beyaz yazı yerine pastel zemin + kenar + koyu yazı; 12px/600, 22px, köşe 4. 10 dağınık renk haritası sözlüğe bağlanır; düz metin durumlar etikete çevrilir. | Chip 47 kullanım / 31 dosya; color=success/warning/error/info 55 kullanım / 39 dosya (ton tema ile) | M |
| nav-tabs-custom | Yeni ModuleLayout.tsx; tema MuiTabs / MuiTab | Beyaz panel şeridi (gölge, köşe 4), gösterge üstte 3px #007bff, etkin yazı #0062cc. Detay sayfalarında bölümleri gruplayan sekmeler aynı stil. | Tabs 10 kullanım / 10 dosya (8 modül Layout dahil) | S |
| alert / callout | Mevcut: MUI Alert, FE/components/ErrorState.tsx; tema MuiAlert | Tam dolgu alınmaz. Standart uyarı = callout: pastel zemin (ZTO Bootstrap uyarı çiftleri) + sol 4px ana renk çizgisi + köşe 4, kapatma düğmesi görünür. Sayfalardaki variant değerleri değiştirilmez (.MuiAlert-outlinedError testleri). | Alert ~70 kullanım / ~41 MUI dosyası; ErrorState 81 kullanım / 42 dosya (tema ile) | S |
| progress, progress-group | Yeni: FE/components/ui/Meter.tsx | Ray #e2e8f0, 6px (tablo hücresinde 4px), dolgu anlam renginin koyu tonu; üstte etiket solda, değer sağda. role="meter" (LinearProgress değil: e2e role=progressbar sayısının 0 olmasını bekliyor). | Yeni kullanım: rapor ve gösterge sayfaları | S |
| modal (ve renkli modal) | Mevcut: FormDialog, ConfirmDialog (common.tsx:472), 18 doğrudan Dialog; tema MuiDialog* | Köşe 6 (bugün 16), başlık bandı #f8fafc + üst 3px #007bff, altlık bandı, gölge 0 12px 32px. Renkli (tam dolgu) modal alınmaz; onay diyaloğunda tehlike tonu yalnız üst çizgi ve düğmede. UserBranchScopePicker (iki dil aynı diyalogda) gözle kontrol. | FormDialog 91 + doğrudan Dialog 18 kullanım / 14 dosya | S |
| timeline | Yeni: FE/components/ui/Timeline.tsx | Dikey çizgi 2px #cbd5e1, 28px ikon dairesi (ton renkli), öğe kartı (panel gölgesi ya da kutu içinde gölgesiz + kenar), saat 12px sağ üstte, tarih etiketi. | ShipmentDetailPage.tsx:288 TimelineSection; adaylar: PlansPage:437 (plan olayları), OpportunitiesPage:60 (geçmiş), cari geçmişi (accountApi.ts:657), AuditLogPage, TrackingPage | M |
| Profil / detay düzeni (sol özet + sağ sekmeler, etiket-değer listesi) | Yeni: FE/components/ui/DetailLayout.tsx ve DetailList.tsx | Sol md 3/12: özet kutusu (tone primary; kayıt adı, durum, etiket-değer listesi, birincil eylem). Sağ md 9/12: sekmeli bölümler. <900px tek kolon. Bugünkü 8-12 eş ağırlıklı bölüm 3-5 sekmeye gruplanır (bilgi düzeni kararı gerekir). | 12 detay sayfası: Customer, Quote, Tariff, Declaration, Account, Fund, Driver, Vehicle, Import, Shipment, Contract, Count | L |
| Fatura / belge düzeni | Yeni: FE/components/ui/DocumentSheet.tsx | Beyaz "kâğıt": kenar 1px #e2e8f0, dolgu 24px, gölgesiz; başlık satırı, 3 sütun taraf bilgisi, kalem tablosu, altta not + toplamlar; yazdırmada gizlenen düğme satırı (nötr solda, birincil sağda). | Adaylar: QuoteDetailPage, DeclarationDetailPage, SubscriptionPage fatura görünümü (MUI tarafında yazdırılabilir belge görünümü olup olmadığı doğrulanamadı; pages altında window.print eşleşmesi yok) | M |
| Boş durum ve yükleniyor katmanı | Mevcut: FE/components/EmptyState.tsx, QueryState (common.tsx:666) | EmptyState'e ikon + eylem, kutu gövdesinde ortalı; QueryState düz yazı yerine satır iskeleti (Skeleton). | QueryState 96 kullanım / 55 dosya; EmptyState 6 + DataTable içi | S |
| Oturum dışı ekranlar (AdminLTE giriş sayfası bu incelemede okunmadı) | Mevcut: FE/components/CenteredCard.tsx, LoginPage, ForgotPassword, SetPassword, TrackingPage | Işık lekeli gradyan zemin yerine düz #ecf0f5 + üst çizgili beyaz kutu; köşe 4. AdminLTE giriş ölçüleri doğrulanamadı; kutu kalıbı uygulanır. | 4-5 oturum dışı sayfa | S |
| Sürücü ve SaaS kabukları | Mevcut: FE/pages/driver/DriverApp.tsx:141-232 (DriverLayout), FE/pages/saas/SaasConsole.tsx:152 | Gradyan şerit yerine düz #0062cc üst çubuk (56px); kartlar Section'a; dokunma ölçüleri 48/56 korunur. frontend/public/manifest.webmanifest theme_color ve frontend/index.html:6 theme-color #3a6ed1 -> #0062cc, background_color -> #ecf0f5. | Sürücü 3 ekran, SaaS 7 sayfa | M |

### Sayfa tarifleri

Ortak iskelet (her sayfa): 56px üst çubuk + 240px koyu menü; içerik #ecf0f5, 16px dolgu. Satır 0 her zaman PageHeader (başlık + alt başlık solda, kırıntı sağda; kutusuz, doğrudan zeminde). Modül sayfalarında Satır 1 beyaz sekme şeridi. Altındaki her şey beyaz kutularda, kutular arası 16px, 12 kolon ızgara.

ANA SAYFA (AdminLTE gösterge 2 kalıbı; karşılama bandı, API durum etiketi ve modül kartları ızgarası kalkar)
- Satır 0: "Pano" + alt başlık (tarih, aktif şirket).
- Satır 1: 4 özet kutusu (lg 3/12, sm 6/12, xs 12/12), info-box biçimi; içerik bugünkü DashboardWidgets verisinden (hangi göstergelerin hazır olduğu doğrulanamadı).
- Satır 2: sol md 8/12 "Bugünkü seferler" kutusu (üst çizgi birincil, dolgusuz tablo, altta "Tümünü gör"); sağ md 4/12 "Uyarılar / vadesi gelenler" kutusu (üst çizgi uyarı, durum etiketli liste).
- Satır 3: sol md 8/12 grafik kutusu (mevcut veriyle kategorik: haftalık giriş/çıkış), altında 4 özet hücresi (description-block: 16px/600 değer + büyük harf etiket, aralarında 1px dikey çizgi); sağ md 4/12 hedef/doluluk listesi (Meter). Eğilim grafiği yeni sunucu ucu ister.

LİSTE
- Satır 0: modül başlığı + kırıntı. Satır 1: modül sekmeleri.
- Satır 2: tek kutu (üst çizgi varsayılan gri):
  - başlık bandı: solda liste adı (16px/600), sağda araçlar (Yeni: dolu birincil + ikon; dışa aktar: nötr);
  - süzgeç bandı: zemin #f8fafc, dolgu 8px 16px, 36px girişler, alt çizgi #e2e8f0;
  - gövde: dolgusuz tablo (başlık #f8fafc, satır 37px, durumlar etiketle, oranlar Meter ile);
  - alt: solda kayıt sayısı, sağda sayfalama.
- Boş durumda kutu gövdesinde ikonlu EmptyState; yüklenirken satır iskeleti.
- Yol A (sayfaya dokunmadan): başlık ve süzgeç kutunun üstünde araç çubuğu olarak kalır, yalnız tablo kutulanır. Yol B: üçü tek kutu (54 dosya, mekanik).

DETAY (AdminLTE profil kalıbı)
- Satır 0: kayıt adı (ör. sefer numarası) h1 + durum etiketi; kırıntı (Modül > Liste > Kayıt); sağda eylemler (Düzenle, Yazdır).
- Satır 1, sol md 3/12: özet kutusu (üst çizgi birincil): etiket-değer listesi (etiket 12px #64748b solda, değer 14px/600 sağda, satır arası 1px çizgi), ana tutarlar, tam genişlik birincil eylem; altında ikinci kutu (taraflar / notlar).
- Satır 1, sağ md 9/12: sekmeli panel; bugünkü 8-12 bölüm 3-5 sekmeye gruplanır (ör. Genel, Bacaklar ve kaynaklar, Finans, Belgeler, Zaman çizelgesi). Her sekmede dolgusuz tablolu kutular; zaman çizelgesi sekmesinde Timeline.
- <900px: tek kolon, özet kutusu üstte.

FORM
- Kısa giriş (12 alana kadar): diyalog sm 600px; başlık bandı, tek ya da iki sütun, altlıkta Vazgeç solda (nötr), Kaydet sağda (dolu).
- Uzun giriş (15+ alan: sefer 29, teklif 27, cari 16, müşteri 15): diyalog md 900px, iki sütun, alt başlıklı gruplar (14px/600 + alt çizgi). Tam sayfa seçilirse AdminLTE form sayfası kalıbı: Satır 0 başlık; Satır 1 iki sütun (md 6/12 + 6/12), her grup kendi üst çizgili kutusunda (başlık alt çizgili, gövde, alt); en altta eylem kutusu (Vazgeç solda, Kaydet sağda).
- Doğrulama: hata rengi çerçeve + yardım metni (#c82333); zorunlu alan işareti korunur.

RAPOR
- Satır 0: başlık + kırıntı. Satır 1: rapor sekmeleri.
- Satır 2: süzgeç kutusu (başlık "Süzgeç" alt çizgili; gövdede dönem ve iş yeri alanları tek satır; araçlarda Excel, PDF, Yazdır). Yazdırmada gizli.
- Satır 3: 4 özet kutusu (info-box).
- Satır 4: sol md 8/12 grafik kutusu; sağ md 4/12 kırılım listesi (etiket + değer + Meter).
- Satır 5: tam genişlik tablo kutusu, dolgusuz, altta toplam satırı (zemin #f1f5f9, 600).
- Yazdırma: kabuk zaten gizli (AppShell); kutularda gölge yerine 1px #e2e8f0 kenar.

BELGE (teklif, beyanname gibi yazdırılan kayıtlar; aday sayfalar doğrulanamadı)
- Üstte gerekiyorsa bilgi notu (callout). Beyaz "kâğıt": başlık satırı (firma solda, tarih/numara sağda), 3 sütun taraf bilgisi, kalem tablosu, altta 2 sütun (not solda, toplamlar sağda). En altta yazdırmada gizlenen düğme satırı.

SÜRÜCÜ UYGULAMASI
- 56px düz üst çubuk; tek kolon (en çok 640px); her iş bir kutu (üst çizgi durum renginde); düğmeler 48/56px. AdminLTE yoğunluğu uygulanmaz.

### Yayılım sırası

Plan etkisi: yön AdminLTE olarak seçildiği için 04_TASARIM_PLANI.md T1'deki üç yönlü vitrin tek yönlü pilota iner (karar ürün sahibinde; bkz. sorular).

0. Ön koşul: açık sorulardaki 1-4 kararları; yeniden tasarımdan önce görsel taban (5 MUI sayfası + kabuk + 3-4 ZTO ekranı, 1280 ve 390px), yalnız CI/Docker'da üretilir.

1. Tema v2, tek dosya (FE/theme.ts), sayfa dokunuşu 0: palet, Open Sans + ağırlıklar, yazı ölçeği, köşe 4, gölgeler, MuiButton / MuiCard / MuiTableCell / MuiTabs / MuiChip / MuiAlert / MuiDialog / MuiTextField / MuiListItemButton / MuiAppBar. BRAND anahtarları korunur, gradient düz renge çevrilir. FE/main.tsx yazı tipi importları. Sonuç: 76 sayfanın tamamı renk, yazı tipi, köşe ve yoğunluk olarak döner; 14 outlined Card kutu olur; 165 sağa hizalı sütun tabular olur. Genel (global) stil eklenmez.

2. Kabuk, 1 bileşen + 3 destek dosyası: AppShell.tsx (56px çubuk, logo kutusu, koyu gruplu menü, daraltma, kullanıcı menüsü, CSS değişkenleri), zt-sidebar.css "Blackrose eki", AppShell.test.tsx, e2e/zto-finans.spec.ts:167. Ardından 13 zto-*.spec koşusu.

3. Ortak katman: DataTable, SectionHeader, FormDialog, ConfirmDialog, QueryState, StatTile, StatGrid FE/components/ui/ altına taşınır; FE/pages/finance/common.tsx ve reports/components.tsx yeniden dışa aktarır (içe aktarma satırları değişmez). Section + SurfaceContext, DataTable yüzeyi, iskelet yükleme, EmptyState. Satır içi borderRadius: 3 temizliği (10 Card). Sonuç: ~40 liste sayfası Yol A ile kutulanır.

4. ModuleLayout + PageHeader: 8 modül Layout + SaasConsole + 5 elle başlık (~14 dosya). Sonuç: her sayfada içerik başlığı, kırıntı ve sekme şeridi.

5. Pilot 5 sayfa (ana sayfa, sefer listesi, sefer detayı, Yeni sefer formu, kârlılık raporu) gerçek veriyle ürün sahibine gösterilir; ölçü ve ton düzeltmeleri yalnız tema ve ortak katmanda yapılır.

6. Elle kümeler, şu sırayla: (a) gösterge ve rapor sayfaları (StatTile v2, Meter, grafik kutuları); (b) 12 detay sayfası (DetailLayout, DetailList, sekmeler, Timeline); (c) uzun form gruplama (6-8 dosya) ve 14 özel diyalog dosyası; (d) StatusChip + durum sözlüğü (31 dosya, mekanik); (e) kimlik ekranları (3 elle tablo); (f) sürücü, SaaS, oturum dışı ekranlar, manifest ve theme-color; (g) ikon geçişi; (h) istenirse Yol B sarma (54 dosya, codemod).

7. Her kümeden sonra: tüm e2e paketi + görsel tabanların yenilenmesi; ZTO ekran görüntüleri içerik alanında değişmemiş olmalı (yalnız çerçeve değişir).

### Riskler ve testler

Bu adımda test çalıştırılmadı, ekran açılmadı; aşağıdakiler kod okumasına dayanır.

KIRILACAK YA DA KIRILABİLECEK TESTLER
- FE/components/AppShell.test.tsx:107: md dolgusu için tam "padding:24px" dizgisini arıyor; dolgu 16px olursa kırılır. :88 header.MuiAppBar-root, :92 .MuiDrawer-docked ve :98 main'in ilk çocuğunun Toolbar boşluğu olması: AppBar, kalıcı Drawer ve boşluk korunursa geçer.
- frontend/e2e/zto-finans.spec.ts:167-168, :186: ok konumu appBar 64 / 56 bekliyor; 56 / 56 olur.
- frontend/e2e/support.ts:249 openModule: getByRole("navigation") altında tam adla bağlantı arıyor (7 spec dosyasında 18 kullanım). Üç risk: (1) kırıntı da bir navigation bölgesi olur ve içindeki modül bağlantısı aynı adı taşırsa seçici iki öğe bulur; kırıntıdaki modül öğesi düz metin olmalı ya da seçici adlı menüye daraltılmalı; (2) daraltılmış menüde yazı gizlenince bağlantının erişilebilir adı kaybolmamalı; (3) modül öğesi ağaç menüde bağlantı yerine açma düğmesine dönerse kırılır.
- role=progressbar: e2e "sayfa hazır" için sayının 0 olmasını bekliyor (navigation.spec.ts, support.ts). Kalıcı LinearProgress / CircularProgress kullanılmaz; Skeleton ve role="meter".
- .MuiAlert-outlinedError: e2e/settlement-warnings.spec.ts:208 ve FE/pages/finance/SettlementsPage.test.tsx:276. Sayfalardaki Alert variant değeri değişmezse geçer.
- e2e'de 21 getByRole('heading'): başlık metinleri ve kademeleri korunmalı.
- Kapsam eşiği (frontend/vite.config.ts:28-39: satır %75, dal %85): yeni .ts dosyaları ölçüme girer; token'lar theme.ts içinde (dışlanmış), bileşenler .tsx (dışlanmış) kalmalı.
- Görsel regresyon testi yok; taban görüntüleri Windows'ta üretilirse CI'da (Linux) yanlış alarm verir.

ZTO EKRANLARIYLA ÇATIŞMALAR
- "Blackrose eki" sabitleri (zt-sidebar.css :245-299) değişkenlere alınmazsa ok üst çubuğun altında boşluk bırakır ya da altına girer.
- Üst çubuk 56px'e inince ZTO sayfalarındaki yapışkan öğeler (transfer-center.css:502 top 78px; account-transactions.css:3129 top 80px) ile çubuk arası boşluk 8px artar; calc(100vh - 3.5rem) kuralları ise 56px ile tam oturur (ZTO'nun özgün varsayımı). Gözle kontrol şart.
- İki mavi yan yana: üst çubuk #0062cc, ZTO oku / modal başlığı / düğmeleri #007bff. Aynı aile ama aynı ton değil.
- Koyu menünün hemen sağında 14px mavi ok şeridi ve üstüne açılan beyaz 260px ZTO paneli: iki menü dili. Bugün ikisi de beyaz.
- Gri zeminde beyaz ZTO bloğu: zemin kontrastı 1,07'den 1,14'e çıkar, ZTO kartlarının 12px köşesi ve kenarıyla çift çerçeve görünür.
- Yazı tipi: Open Sans 500 ya da 700 yüzü yüklenirse ZTO metinlerinin kalınlığı değişir (bugün 500 -> 400, 700 -> 600). Yalnız 400 ve 600.
- Genel stil sızıntısı: CssBaseline'ın evrensel kuralları ZTO kökünde de geçerli; GlobalStyles ile a, başlık, tablo, kaydırma çubuğu kuralı eklenmez. Bunu yakalayan test dar.
- Menü daralınca ZTO içerik alanı 184px genişler (min-width 1240px'li sayfalara yarar); genişlik değişimi ZTO tablolarının yatay kaydırmasını etkiler.
- UserBranchScopePicker: aynı diyalogda iki dil; yeni diyalog stiliyle gözle kontrol.
- /finance (MUI) ile /zto-finans arasındaki fark azalır ama kaybolmaz (köşe 4 / 12, düz / gradyan).

ERİŞİLEBİLİRLİK (KONTRAST)
- AdminLTE renkleri aynen alınırsa AA sağlanmaz (beyaz / #3c8dbc 3,67; #00c0ef ve #f39c12 ~2,2). Önerilen dolgular: #0062cc 5,80; #218838 4,52; #dc3545 4,53; #117a8b 5,02; uyarıda koyu yazı 9,46.
- Sınırda kalanlar: başarı #218838 (4,52) ve tehlike #dc3545 (4,53) eşiğin hemen üstünde; küçük yazılı dolu etiketlerde dark tonlar (#1e7e34, #c82333) kullanılmalı.
- ZTO'nun #007bff'i dolgu olarak alınırsa beyaz yazı 3,98:1 ile AA altında kalır.
- #64748b gri zemin üstünde 4,16:1; zemin üstündeki ikincil metin #475569 olmalı.
- Giriş çerçevesi #cbd5e1 beyazda 1,48:1 (arayüz öğesi eşiği 3:1'in altında). AdminLTE (#d2d6de, 1,46) ile aynı düzey. Eşik istenirse #94a3b8 (2,56) da yetmez; #64748b gerekir ve görünüm ağırlaşır.
- Odak halkası korunur (AdminLTE kaldırıyor); daraltılmış menüde alt menü hover'a bağlı olmamalı; ikonlar SVG ve etiketli.
- Durum yalnız renkle verilmez: etiket metni + ikon.

YOĞUNLUK
- Gövde 16px'ten 14px'e, giriş 40px'ten 36px'e, tablo satırı ~37px: masaüstünde daha çok satır, dokunmatikte hedefler 44px altında kalır (düğme 36, alt menü 36, sıkı satır 33). Tablet kullanımı varsa yoğunluk prop'u ile gevşetilmeli.
- Open Sans, Plus Jakarta Sans'tan geniştir; 14px'e inişle birlikte satır taşmaları (düğme, sekme, tablo başlığı) gözle kontrol edilmeli. Etkisi ölçülmedi.

MOBİL
- AdminLTE'nin mobil davranışı alınmaz (üst çubuk 100px, içeriği iten menü, perde yok). MUI geçici Drawer + perde korunur; üst çubuk 56px tek satır; logo kutusu <900px'te yalnız işaret.
- Kırıntı <900px'te başlığın altına iner; özet kutuları xs'te tek sütun; detay sayfası tek kolon.
- 390px'te şirket seçici + kullanıcı menüsü + menü düğmesi + logo tek satıra sığmalı (şirket seçici en çok 140px: ActiveCompanySwitcher.tsx:33).
- Sürücü uygulaması gerçek telefonda denenmedi.

### Açık sorular

- Birincil mavi: ZTO'nun #007bff'i dolgu olarak aynen mi kullanılsın (beyaz yazıyla 3,98:1, erişilebilirlik eşiğinin altında), yoksa önerilen #0062cc dolgu + #007bff vurgu çizgisi mi? AdminLTE'nin kendi mavisi (#3c8dbc) kullanılmayacak varsayıldı; onaylıyor musunuz?
- Yan menü koyu mu olsun (#1e293b, AdminLTE'nin varsayılan görünümü) yoksa açık mı (AdminLTE'nin "light" sürümü)? Koyu seçilirse ZTO finans ekranlarında koyu menünün yanında ZTO'nun mavi oku ve beyaz açılır menüsü duracak.
- ZTO finans ekranlarının çerçevesi: bugünkü gibi gri zeminde dolgulu beyaz blok olarak mı kalsın, yoksa /zto-finans altında dolgu kaldırılıp tam alan beyaz mı olsun? ZTO finans menüsü ayrıca ana yan menüde alt menü olarak gösterilsin mi (ZTO'nun kendi oklu menüsü yerinde kalır)?
- Menü yapısı: 15 öğelik düz liste bölüm başlıklarıyla gruplanabilir mi ve ikon rayına daraltma isteniyor mu? Modül sekmeleri (ör. Operasyon altındaki Seferler, Pano, Kârlılık) AdminLTE'deki gibi yan menüde ağaç olarak mı açılsın, sayfa üstünde sekme olarak mı kalsın?
- Yazı tipi: MUI ekranları ZTO ile aynı Open Sans'a mı geçsin (yalnız 400 ve 600 kalınlık), yoksa AdminLTE'nin Source Sans Pro'su mu isteniyor (uygulamada üçüncü yazı tipi olur)?
- Yoğunluk: AdminLTE sıkılığı (gövde 14px, tablo satırı ~37px, giriş alanı 36px) kabul mü? Kullanıcılar tablet ya da dokunmatik ekran kullanıyor mu, yaygın ekran çözünürlüğü nedir?
- Detay sayfaları (12 ekran): AdminLTE profil düzeniyle (solda özet kutusu, sağda sekmeli bölümler) bilgi düzeni yeniden mi kurulsun, yoksa mevcut bölümler yalnız kutulansın mı? "Yeni sefer" gibi 25+ alanlı girişler geniş pencerede mi kalsın, tam sayfa forma mı geçsin?
- AdminLTE yönü seçildiğine göre plandaki üç yönlü vitrin (T1) iptal edilip 5 ekranlık tek yönlü pilotla mı ilerlenecek? Ana sayfada AdminLTE'nin tam renk dolgulu özet kutuları mı isteniyor, yoksa önerilen beyaz, renkli çizgili kutular mı? Logo alanında hangi ad yazacak (Blackrose Nakliye / ZTO TMS)?
