# ZTO LOJİSTİK – ŞOFÖR PORTALI, PWA VE OPERASYONEL İŞ AKIŞLARI
## Kapsamlı analiz, araştırma ve geliştirme gereksinimleri

# 1. GÖREVİN

ZTO Lojistik uygulamamız için kapsamlı bir Şoför Yönetim Modülü planı hazırlamanı istiyorum.

Sen bu çalışmada:
- Kıdemli TMS (Transportation Management System) ürün yöneticisi,
- Lojistik ve filo yönetimi uzmanı,
- Yazılım çözüm mimarı,
- UI/UX tasarım uzmanı,
- Finansal iş süreçleri analisti

rollerini üstlenmelisin.

Önemli: Bu görevde doğrudan kod yazmanı veya mevcut uygulamada geliştirme yapmanı istemiyorum.

Önce mevcut projeyi, veri yapısını, kullanıcı rollerini, ekranları ve daha önce hazırlanmış planları incele.

Ardından aşağıda belirttiğim gereksinimleri değerlendir, güncel TMS uygulamalarını araştır, eksikleri belirle ve cevaplamam gereken soruları hazırla.

Çalışmanın sonunda proje ana dizininde **`sofor.md`** adında kapsamlı bir analiz ve geliştirme planı oluştur.

Bu dosya daha sonra benim cevaplarımla güncellenecek ve gerçek yazılım geliştirme aşamasında referans dokümanımız olacak.

---

# 2. MEVCUT PROJEYİ İNCELE

Herhangi bir öneri geliştirmeden önce mevcut projeyi araştır.

Özellikle:

1. Yazılım mimarisini ve kullanılan teknolojileri tespit et.
2. Mevcut kullanıcı giriş ve yetkilendirme sistemini incele.
3. Admin, idari birim, lojistik ve şoför rollerini incele.
4. Şoför ve araç yönetimi tablolarını incele.
5. Sefer ve görev atama yapılarını incele.
6. Avans, masraf ve cari hesap tablolarını incele.
7. Zimmet ve envanter ilişkilerini incele.
8. Belge ve görsel yükleme sistemini incele.
9. Sohbet, bildirim ve mesajlaşma sistemini incele.
10. Mevcut admin ekranlarını ve ilgili menüleri incele.
11. Daha önce hazırlanmış Markdown, analiz ve planlama dokümanlarını kontrol et.
12. Var olan özelliklerle yeni gereksinimleri karşılaştır.

Mevcut yapıda bulunan özellikleri yeniden tasarlama veya gereksiz yere tekrar oluşturma.

Bir özelliğin var olduğunu ancak ilgili kod, tablo veya ekranı inceleyerek doğruladıktan sonra söyle.

Eksik veya çalışıp çalışmadığı belirsiz olan özellikleri ayrı belirt.

Önceki teknik bilgilerde ZTO Lojistik için Java ve PostgreSQL altyapısından bahsedilmiştir. Ancak güncel projeyi kontrol etmeden bunu kesin kabul etme.

---

# 3. WEB VE PWA YAPISI

Şoför uygulaması iki farklı kullanım biçimini desteklemeli:

## 3.1. Web arayüzü

Şoför kullanıcı adı ve şifre ile web uygulamasından giriş yapabilmeli.

Bilgisayar, tablet ve telefon tarayıcılarından erişebilmeli.

## 3.2. PWA – Mobil uygulama deneyimi

Ayrıca şoförler için PWA oluşturulmasını planlıyoruz.

PWA, aynı sistemin mobil cihazlarda sıkıştırılmış veya küçültülmüş web sayfası gibi görünmesi şeklinde tasarlanmamalı.

Benim beklentim:

- Android ve iOS'ta mobil uygulama izlenimi vermeli.
- Ana ekrana eklenebilmeli.
- Kurulduğunda tarayıcı adres çubuğu olmadan çalışmalı.
- Kendi uygulama ikonu ve açılış ekranı bulunmalı.
- Mobil cihazlara özel navigasyon ve menü düzeni olmalı.
- Büyük ve kolay kullanılabilir işlem butonları bulunmalı.
- Mobil kullanımda gereksiz tablolar yerine kart ve liste yapıları tercih edilmeli.
- Şoförün web arayüzündeki bütün işlevleri PWA üzerinden de kullanılabilmeli.
- Web ve PWA aynı veri kaynağını ve iş kurallarını kullanmalı.
- Ayrı bir şoför veritabanı veya birbirinden bağımsız işlem sistemi oluşturulmamalı.

PWA için manifest, service worker, standalone display mode, uygulama ikonları, mobil navigasyon ve bildirim özelliklerini incele.

Android ve iOS arasındaki PWA farklılıklarını araştır. Desteklenmeyen özellikler varsa alternatiflerini belirt.

Offline çalışma, bağlantı kesilmesi, yeniden bağlantıda kayıtların senkronizasyonu ve push bildirimlerini araştır. Bunların ilk sürüm için gerekip gerekmediğini soru olarak değerlendir.

---

# 4. ŞOFÖR ANA MENÜSÜ

Şoförün menüsünü aşağıdaki şekilde planla:

1. Ana Sayfa
2. Aktif / Gelecek Seferler
3. Geçmiş Seferler
4. Cari Hareketler
5. Zimmetlerim
6. Sohbet
7. Evraklarım
8. Bildirimler
9. Profil ve Hesap Ayarları

Mevcut sistemin menü yapısına göre düzenlemeyi değerlendirebilirsin ancak yukarıdaki temel ihtiyaçları ortadan kaldırma.

---

# 5. ŞOFÖR MODÜLÜ GEREKSİNİMLERİ

## 5.1. Ana Sayfa

Şoför giriş yaptığında kendisine özel bir özet ekran görmeli.

Bu ekranda:

- Aktif sefer,
- Yaklaşan seferler,
- Bekleyen avans talepleri,
- Bekleyen masraf işlemleri,
- Son mesajlar,
- Okunmamış bildirimler,
- Eksik veya süresi yaklaşan evraklar,
- Onay bekleyen işlemler

gösterilmeli.

Şoförün en sık yaptığı işlemlere tek dokunuşla ulaşabileceği bir yapı öner.

## 5.2. Aktif ve gelecek seferler

Şoför kendisine atanmış seferleri görüntüleyebilmeli.

Seferin:
- Sefer numarasını,
- Müşteri bilgisini,
- Yükleme noktasını,
- Teslimat noktasını,
- Güzergâhını,
- Planlanan çıkış ve varış tarihlerini,
- Araç bilgisini,
- Yük bilgisini,
- Sefer açıklamalarını,
- İdari birimin talimatlarını

görebilmeli.

Şoför aktif sefere ait bütün işlem ve iletişim bilgilerine bu ekran üzerinden ulaşabilmeli.

## 5.3. Seferin durumunu değiştirme

Şoför seferin aşağıdaki aşamalarını kendi arayüzünden güncelleyebilmeli:

1. Seferi teslim aldım.
2. Yola çıktım.
3. Yükleme noktasına ulaştım.
4. Yüklemem tamamlandı.
5. Müşteriye ulaştım.
6. Teslimat tamamlandı.
7. Seferi bitirdim.

Her durum değişikliği:
- Tarih ve saat bilgisiyle,
- İşlemi gerçekleştiren şoför bilgisiyle,
- İlgili seferle bağlantılı olarak

kaydedilmeli.

Bu işlemler mevcut sefer durumlarıyla uyumlu tasarlanmalı. Yeni status oluşturulmadan önce mevcut sefer yapısı incelenmeli.

Herhangi bir aşamanın atlanmasına izin verilip verilmeyeceğini, geri alınabilir olup olmadığını ve idari onay gerekip gerekmediğini analiz et.

Şoför seferin teslimat aşamasında:
- Teslim tutanağı,
- İrsaliye,
- Teslimat belgesi,
- Müşteri imzası,
- Teslimat fotoğrafı,
- Eksik veya hasarlı ürün açıklaması

yükleyebilmeli.

## 5.4. Geçmiş seferler

Geçmiş seferler akordeon yapısında listelenmeli.

Her sefer için:
- Sefer numarası,
- Müşteri,
- Çıkış ve varış tarihleri,
- Güzergâh,
- Araç,
- Sefer durumu,
- Alınan toplam avans,
- Yapılan toplam masraf,
- Onaylanan masraflar,
- Reddedilen masraflar,
- Sefer ücreti,
- Sefer sonrası cari hesap sonucu

görülebilmeli.

Şoför ilgili seferi açtığında bütün finansal detayları, belgeleri ve iletişim kayıtlarını inceleyebilmeli.

---

# 6. AVANS, MASRAF VE CARİ HESAP SİSTEMİ

Bu bölüm özellikle önemlidir. Mevcut finansal yapıyı incelemeden yeni bir hesaplama mantığı oluşturma.

## 6.1. Mevcut işleyiş

Şoföre sefer için avans verilir.

Şoför bu avansın içinden veya verilen avansı aşacak şekilde masraf yapabilir.

Yaptığı masrafları idari birime bildirir.

Sefer tamamlandığında:
- Şoföre verilen toplam avans,
- Şoförün yaptığı toplam masraf,
- Onaylanan masraflar,
- İlgili sefer için hak ettiği sefer ücreti

birlikte değerlendirilir.

Seferin finansal mutabakatı sonucunda şoförün alacak veya borç durumu hesaplanır ve cari hesabına kaydedilir.

Şoför bu işlemlerin tamamını hem sefer bazında hem de genel cari hesabında takip edebilmeli.

## 6.2. Masraf oluşturma

Şoför yeni masraf oluşturabilmeli.

Masraf formunda:
- Masraf kategorisi,
- Tutar,
- Para birimi,
- Tarih,
- Açıklama,
- İlgili sefer,
- İlgili araç (gerekiyorsa),
- Fotoğraf veya fiş,
- Belge

alanları değerlendirilmeli.

Masraf kayıtları ilgili sefer ve şoförle ilişkilendirilmeli.

Şoför masrafın onay, ret veya bekleme durumunu görebilmeli.

İdari birim açıklama ekleyebilmeli ve şoför bu açıklamaya cevap verebilmeli.

## 6.3. Avans oluşturma

Şoför avans talebi oluşturabilmeli.

Talep:
- Tutar,
- Para birimi,
- İlgili sefer,
- Açıklama,
- Talep tarihi

bilgilerini içermeli.

İdari birim talebi onaylayabilmeli veya reddedebilmeli.

Onaylanan avans ile fiilen ödenen avansın aynı şey olup olmadığını mevcut sistem üzerinden incele.

## 6.4. Cari hareketler

Şoför şirketle arasındaki bütün finansal hareketleri görebilmeli.

Bunlar:
- Verilen avanslar,
- Onaylanan masraflar,
- Reddedilen masraflar,
- Sefer ücretleri,
- Ödeme ve tahsilatlar,
- Sefer kapanış mutabakatları,
- Önceki dönemden kalan borç ve alacaklar

olmalı.

Her hareket açıldığında detay, açıklamalar ve belgeler görüntülenmeli.

Şoför yeni masraf veya avans talebini aynı sayfadan oluşturabilmeli.

## 6.5. Finansal iş kurallarının incelenmesi

Aşağıdaki konularda mevcut uygulamanın kurallarını araştır ve belirsiz olanları soru olarak hazırla:

- Masraf onayı ile cari hesaba işlenme arasındaki ilişki.
- Avans ödemesi ile avans onayı arasındaki ilişki.
- Şoförün avansı aşan masraf yapması.
- Reddedilmiş masrafın cari hesaba etkisi.
- Sefer ücretinin hesaplanması.
- Birden fazla para birimi kullanılması.
- Kur farkı ve ödeme tarihleri.
- Bir sefere ait masrafın sonradan bildirilmesi.
- Sefer tamamlandıktan sonra düzeltme yapılması.
- Şoförün şirketten alacaklı veya borçlu olması.
- Önceki sefer bakiyelerinin sonraki seferlere etkisi.

Finansal kayıtların değiştirilmesi ve geçmiş bakiyelerin yeniden hesaplanması konusunda güvenli bir yapı öner.

---

# 7. ZİMMET YÖNETİMİ

Mevcut sistemde admin tarafından zimmet oluşturulabiliyor.

Zimmet seçiminde şoför veya araç seçilebiliyor.

Bir zimmet araçla ilişkiliyse araç zimmeti olarak tutulabiliyor ve gerektiğinde şoför de etiketlenebiliyor.

Sefer için yapılan masraflar ise masraf kalemi olarak kayıt ediliyor ve otomatik zimmet sayılmıyor.

Bu mevcut işleyiş korunmalı.

Şoför kendi arayüzünden:
- Üzerindeki zimmetleri,
- Zimmetli aracı,
- Araç ekipmanlarını,
- Kendisine özel zimmetleri,
- Zimmet tarihlerini,
- Hasar ve iade geçmişini

görebilmeli.

Şoför:
- İade talebi oluşturabilmeli.
- Hasar bildirimi yapabilmeli.
- Kayıp veya eksik ekipman bildirimi yapabilmeli.
- Açıklama yazabilmeli.
- Görsel ve belge yükleyebilmeli.

Bu talepler idari birim tarafından değerlendirilebilmeli.

Masraf ile zimmet arasındaki mevcut ilişkiyi değiştirme. Ancak ileride masraftan edinilen bir varlığın zimmete dönüştürülmesi ihtimalini mevcut yapıya göre değerlendir.

---

# 8. SOHBET VE MESAJLAŞMA SİSTEMİ

Bu bölümün tasarımı çok önemli.

İstediğim yapı iki farklı ekrandan erişilebilen, ancak tek kayıt sistemi kullanan senkronize bir sohbet altyapısıdır.

## 8.1. Sefer özel sohbeti

Her seferin kendi sohbet alanı bulunmalı.

Bu sohbet içerisinde:
- Genel sefer mesajları,
- Avans talepleri,
- Masraf kayıtları,
- Onay ve ret açıklamaları,
- İşlem mesajları,
- Belgeler,
- Fotoğraflar,
- Teslimat açıklamaları

görülmeli.

## 8.2. Genel sohbet ekranı

Şoför sol menüdeki Sohbet bölümünden bütün seferlerine ait iletişim kayıtlarına ulaşabilmeli.

Seferler akordeon yapısında listelenmeli.

Her başlıkta:
- Sefer numarası,
- Müşteri,
- Çıkış tarihi,
- Sefer durumu,
- Okunmamış mesaj sayısı

bulunmalı.

Yeni mesaj geldiğinde ilgili sefer üst sıralara çıkmalı ve okunmamış mesaj göstergesi aktif olmalı.

## 8.3. İki ekran arasında senkronizasyon

En önemli kural:

Bir masraf kaleminin detayında yazılan mesaj, aynı anda ilgili seferin sohbetinde de görünmeli.

Aynı şekilde sefer sohbetinde oluşturulan mesaj da ilgili seferin iletişim geçmişine kaydedilmeli.

İki farklı mesaj oluşturulmamalı.

Tek mesaj kaydı uygun ilişkilendirmelerle farklı ekranlarda görüntülenmeli.

Örneğin:

Şoför bir masraf oluşturdu ve açıklama yazdı.

İdari birim bu masrafın detayına girerek cevap verdi.

Bu cevap:
1. Masrafın detayındaki mesajlaşmada,
2. İlgili seferin sohbetinde,
3. Şoförün genel sohbet ekranında

aynı içerik, tarih ve kullanıcı bilgisiyle görünmeli.

Mesajın hangi işlemle ilgili olduğu açıkça anlaşılmalı.

Mesajlar silinerek veya değiştirilerek işlem geçmişi kaybolmamalı.

## 8.4. İdari birim sohbet ekranı

Admin veya yetkili idari personel sohbet ekranından şoför seçebilmeli.

Şoför seçildiğinde varsayılan olarak:
- Aktif seferin sohbeti,
- Bir önceki seferin sohbeti

gösterilmeli.

Yani son iki seferin sohbeti hızlı erişim için listelenmeli.

Amaç karmaşayı azaltmak.

Bu sohbetlerde:
- Yazışmalar,
- Masraf talepleri,
- Avans talepleri,
- Onay ve ret açıklamaları,
- Görsel ve belgeler

incelenebilmeli.

Daha eski sefer kayıtları ise gerektiğinde ilgili seferin kendi detayından erişilebilir olmalı.

İdari birim bir mesajı açtığında ilgili işlem detayına da ulaşabilmeli.

---

# 9. ACİL KONUM GÖNDERME

Mevcut sistemde araç takip altyapısı zaten bulunmaktadır.

Yeni bir sürekli GPS takip sistemi veya ikinci bir araç takip sistemi oluşturmak istemiyorum.

Ancak acil durumlar için şoförün kendi isteğiyle konum gönderebilmesini istiyorum.

Sohbet ekranında **Acil Konum Gönder** butonu bulunmasını değerlendir.

Şoför butona bastığında:

1. Cihazın konum izni kontrol edilmeli.
2. Cihazın o andaki konumu alınmalı.
3. Şoför kısa bir açıklama yazabilmeli.
4. Konum ve açıklama idari birime gönderilmeli.
5. İlgili seferin sohbetinde kırmızı uyarı satırı olarak gösterilmeli.
6. İdari birim konuma tıkladığında haritada açabilmeli.

Örnek:

"Şoför Ali Veli anlık konum gönderdi."

Açıklama: Araç arızası nedeniyle durdum.

Konum: Haritada görüntüle.

Kaydedilecek bilgiler:
- Enlem ve boylam,
- Konum doğruluk değeri,
- Konum alınma tarihi ve saati,
- Şoför,
- İlgili sefer,
- Açıklama.

Teknik araştırma:

- Web Geolocation API,
- PWA konum erişimi,
- iOS ve Android izin mekanizmaları,
- Google Maps koordinat bağlantıları,
- Harita bağlantılarının tarayıcı ve uygulamalarda açılması.

Bu işlem yalnızca tek seferlik konum gönderimi olmalı.

Sürekli konum takibi yapılmamalı.

Konum alınamıyorsa kullanıcıya anlaşılır hata gösterilmeli. Eski veya geçersiz konumun güncel konum olarak gönderilmesine izin verilmemeli.

---

# 10. EVRAKLARIM MODÜLÜ

Şoför menüsünde ayrıca **Evraklarım** bölümü bulunmalı.

Şoför kendi arayüzünden gerekli belge ve görselleri yükleyebilmeli.

Örnekler:
- Ehliyet,
- Kimlik veya gerekli personel belgeleri,
- Mesleki yeterlilik belgeleri,
- SRC,
- Psikoteknik,
- Diğer zorunlu evraklar.

Mevcut belge türlerini admin ekranından incele. Yeni kategorileri varsayım olarak oluşturma.

## 10.1. Evrak yükleme

Şoför:
- Belge fotoğrafı çekebilmeli.
- Galeriden görsel seçebilmeli.
- PDF yükleyebilmeli.
- Açıklama ekleyebilmeli.
- Gerekli ise belge geçerlilik tarihini belirtebilmeli.

## 10.2. Admin ekranıyla entegrasyon

Şoförün yüklediği belge doğrudan mevcut admin tarafındaki ilgili şoför kaydıyla ilişkilendirilmeli.

Admin tarafında şoför yönetim ekranında ilgili şoförün belge ve görselleri görüntülenebilmeli.

Şu an belgeleri yalnızca admin yükleyebiliyor. Bu işleyiş, şoförün de yükleme yapabileceği şekilde genişletilmeli.

Admin:
- Belgeyi görüntüleyebilmeli.
- İndirebilmeli.
- Onaylayabilmeli.
- Reddedebilmeli.
- Eksik veya hatalı belge için açıklama yazabilmeli.

Şoför de belge durumunu takip edebilmeli.

## 10.3. Evrak durumları

Belge durumları için mevcut altyapıyı incele.

Eksik, bekleyen, onaylanan, reddedilen veya süresi dolan belge durumlarını değerlendir.

Geçerlilik tarihi ve belge yenileme hatırlatmalarını da araştır.

---

# 11. TESLİMAT BELGELERİ VE DIŞ PAYLAŞIM

Teslimat sırasında yüklenen belgeler hem şoför hem de admin tarafından yönetilebilmeli.

Admin de gerekli teslimat belgelerini sisteme yükleyebilmeli.

Şoför:
- Yüklenen belgeleri görüntüleyebilmeli.
- Belgeleri indirebilmeli.
- Müşteriye veya yetkili kişiye gösterebilmeli.
- Telefonun paylaşım menüsü üzerinden WhatsApp ve diğer desteklenen uygulamalara gönderebilmeli.

Teknik olarak Web Share API kullanılmasını değerlendir.

Paylaşım yapılacak dosya ve bağlantı için tarayıcı desteği kontrol edilmeli.

Dosya paylaşımı desteklenmiyorsa indirme veya güvenli bağlantı kopyalama alternatifi bulunmalı.

Önemli güvenlik konusu:

Şoförün kişisel belgeleri ile müşteriye gösterilmesi gereken sevkiyat belgeleri birbirinden ayrılmalı.

Bütün belgelerin herkese açık bir bağlantıyla paylaşılmasına izin verilmemeli.

Paylaşılabilir belge kategorileri ve erişim izinleri belirlenmeli.

Dışarıya gönderilen belgelerin erişim süresi, yetki kontrolü ve indirme güvenliği değerlendirilmeli.

---

# 12. İDARİ BİRİM VE ADMIN TARAFI

Şoför modülünün bütün işlemlerinin idari panelde bir karşılığı bulunmalı.

Aşağıdaki fonksiyonları incele:

1. Şoförleri listeleme.
2. Şoför bazında aktif ve geçmiş seferleri görüntüleme.
3. Sefer durumlarını takip etme.
4. Avans taleplerini inceleme.
5. Masraf taleplerini inceleme.
6. Onay ve ret verme.
7. Açıklama ve mesaj gönderme.
8. Şoför cari hesaplarını görüntüleme.
9. Zimmetleri takip etme.
10. Hasar ve iade taleplerini değerlendirme.
11. Şoför belgelerini görüntüleme ve yönetme.
12. Teslimat evraklarını yükleme ve kontrol etme.
13. Konum paylaşımı bildirimlerini görüntüleme.
14. Şoför işlem geçmişini inceleme.

Şoförlerin sohbetlerini yönetmek için ayrı bir kolay kullanım ekranı öner.

Bu ekranda son iki sefer varsayılan olarak gösterilmeli.

Daha eski seferlerin sohbet geçmişi ilgili sefer üzerinden erişilebilir olmalı.

---

# 13. ARAŞTIRILACAK GELİŞMİŞ TMS ÖZELLİKLERİ

Gelişmiş lojistik yazılımlarında şoförlere sunulan özellikleri araştır.

Özellikle:
- Sürücü görev yönetimi,
- Dijital sefer başlatma ve tamamlama,
- Dijital teslimat kanıtı (POD),
- Müşteri imzası,
- Çok duraklı teslimat,
- GPS ve canlı konum,
- Acil durum bildirimleri,
- Yakıt ve gider yönetimi,
- Araç bakım bildirimi,
- Kaza ve arıza bildirimi,
- Dijital zimmet,
- Belge ve evrak takibi,
- Mobil bildirim,
- Çevrimdışı kullanım,
- Push notification,
- Sürücü performansı,
- Mobil güvenlik,
- Dijital mutabakat

özelliklerini araştır.

Gerçek TMS ve filo yönetim ürünlerini incele.

Her öneri için:
- Ne işe yarıyor?
- Şoföre faydası nedir?
- İdari birime faydası nedir?
- ZTO Lojistik'e katkısı nedir?
- Mevcut altyapıyla entegrasyonu nasıl olur?
- Geliştirme maliyeti ve karmaşıklığı nedir?
- İlk sürümde gerekli mi?

sorularını cevapla.

Araştırdığın kaynakların bağlantısını ekle.

---

# 14. VERİ MODELİ VE TEKNİK İLİŞKİLER

Kod yazmadan mevcut veri yapısını analiz et.

Özellikle aşağıdaki ilişkileri incele:

- Driver – Trip
- Driver – Vehicle
- Trip – Expense
- Trip – Advance
- Driver – Current Account
- Driver – Assignment
- Vehicle – Inventory
- Driver – Inventory
- Expense – Inventory
- Trip – Message
- Expense – Message
- Advance – Message
- Driver – Document
- Trip – Document
- Delivery – Document
- Driver – Location Message

Mevcut tabloları, ilişkileri ve foreign key yapılarını doğrula.

Eksik olduğunu düşündüğün alanları ayrı listele.

Yeni tablo veya alan önerilerini mevcut yapıdan bağımsız varsayımla üretme.

İşlem geçmişi, mesaj ilişkileri, belge ilişkileri, yetkilendirme ve veri bütünlüğünü dikkate al.

Özellikle sohbet sisteminde aynı mesajın farklı ekranlarda tek kayıt üzerinden gösterilmesini sağlayacak ilişki modelini değerlendir.

---

# 15. GÜVENLİK VE VERİ YETKİLERİ

Şoför sadece kendisine ait kayıtları görebilmeli.

Başka şoförün:
- Cari hareketlerini,
- Avanslarını,
- Masraflarını,
- Belgelerini,
- Zimmetlerini,
- Mesajlarını,
- Sefer bilgilerini

görememeli.

Bütün bu kontroller sadece arayüzde değil, backend tarafında da uygulanmalı.

Ayrıca:
- Yetkisiz dosya erişimi,
- Dosya yükleme güvenliği,
- Dosya indirme yetkileri,
- Belge paylaşım bağlantıları,
- Mesaj geçmişi,
- Finansal kayıtların silinmesi,
- İşlem logları,
- Oturum güvenliği,
- PWA cihaz güvenliği

incelenmeli.

Finansal ve operasyonel işlemler denetlenebilir olmalı.

---

# 16. SOFOR.MD DOSYASININ YAPISI

Proje ana dizininde `sofor.md` oluştur.

Şu başlıklar mutlaka bulunmalı:

1. Proje ve mevcut sistem analizi.
2. Mevcut kullanıcı rolleri.
3. Mevcut şoför ve sefer yapısı.
4. Mevcut finans ve cari hesap yapısı.
5. Mevcut zimmet sistemi.
6. Mevcut belge ve görsel sistemi.
7. Mevcut sohbet altyapısı.
8. Web ve PWA gereksinimleri.
9. Şoför menü ağacı.
10. Şoför ekran ve işlev açıklamaları.
11. Sefer yaşam döngüsü.
12. Avans ve masraf iş akışı.
13. Cari hesap mutabakatı.
14. Zimmet yönetimi.
15. Sohbet ve senkronizasyon yapısı.
16. Acil konum paylaşımı.
17. Evraklarım modülü.
18. Teslimat belgesi ve paylaşım sistemi.
19. Admin ve idari birim ekranları.
20. Veri modeli ve teknik ilişkiler.
21. Yetkilendirme ve güvenlik.
22. Araştırma sonucunda önerilen ek özellikler.
23. Belirsizlikler ve benden karar bekleyen sorular.
24. Önceliklendirme.
25. Kabul kriterleri.
26. Araştırma kaynakları.

---

# 17. BELİRSİZLİKLER VE BANA SORULACAK SORULAR

Bu bölüm çalışmanın en önemli çıktılarından biri.

Mevcut projeyi ve araştırmanı tamamladıktan sonra karar verilmesi gereken bütün konuları soru olarak hazırla.

Özellikle:

- Finansal hesaplama kuralları,
- Seferin tamamlanma ve kapanış mekanizması,
- Sefer durumlarının geri alınabilmesi,
- Masraf ve avans onay süreçleri,
- Para birimi ve ödeme kuralları,
- Evrak onay mekanizması,
- Belge paylaşım izinleri,
- PWA çevrimdışı kullanımı,
- Bildirim tercihleri,
- Konum verilerinin saklanması,
- Sohbet geçmişi ve okunma durumu,
- Admin ve idari personel yetkileri,
- Şoförün hangi işlemleri değiştirebileceği

konularında soru hazırla.

Her soru şu formatta olmalı:

**Soru ID:** SFR-001

**Konu:** Masraf onayı

**Mevcut durum:** Projede tespit edilen durum.

**Karar verilmesi gereken konu:** Açık ve net soru.

**Seçenekler:** Mümkün olan seçenekler.

**Önerin:** Kendi uzman değerlendirmene göre önerin.

**Etkisi:** Bu kararın veri modeline, arayüze ve iş akışına etkisi.

Sorulara benim yerime karar verme.

Bir konu mevcut sistemde kesin olarak çözülmüşse tekrar soru olarak sorma.

---

# 18. ÖNCELİKLENDİRME

Her özelliği aşağıdaki şekilde sınıflandır:

P0 – İlk sürümde zorunlu.

P1 – İlk sürümün hemen ardından geliştirilecek.

P2 – İleride eklenecek gelişmiş özellikler.

Ayrıca her özelliğin tahmini teknik karmaşıklığını düşük, orta veya yüksek olarak belirt.

Bunlar kesin geliştirme süresi tahminleri değil, önceliklendirme ve planlama değerlendirmesi olmalı.

---

# 19. KABUL KRİTERLERİ

Her ana modül için başarı koşullarını yaz.

Örneğin:
- Şoför yalnızca kendi seferini görebilmeli.
- Masraf ilgili seferle ilişkilendirilmeli.
- Masraf mesajı sefer sohbetinde de görünmeli.
- Onay ve ret durumları senkron olmalı.
- Şoförün yüklediği ehliyet admin ekranında görünmeli.
- Admin tarafından yüklenen teslimat belgesi şoför tarafından görüntülenebilmeli.
- Şoför acil konum gönderdiğinde idari birime bildirim ulaşmalı.
- PWA mobilde uygulama deneyimi sunmalı.
- Şoförün cari hesabı mevcut finansal iş kurallarıyla tutarlı olmalı.

---

# 20. ÇALIŞMA KURALLARI

Çalışma sırasında:

1. Mevcut kodlarda değişiklik yapma.
2. Veritabanında değişiklik yapma.
3. Yeni controller veya API oluşturma.
4. Mevcut ekranları değiştirme.
5. Mevcut çalışan işlemlere müdahale etme.
6. Sadece analiz ve planlama yap.
7. Yalnızca proje ana dizinindeki `sofor.md` dosyasını oluştur veya mevcutsa güncelle.
8. Emin olmadığın noktaları kesin bilgi olarak yazma.
9. Mevcut özellikleri gereksiz yere tekrar tasarlama.
10. Önceki planlarla çelişki varsa bunu ayrıca belirt.
11. Teknik önerilerini mevcut mimariye uygun değerlendir.
12. Kaynak kullanarak güncel araştırma yap.
13. Araştırmada kullandığın web kaynaklarının bağlantılarını kaydet.
14. Özellikle finansal kayıtlar, mesajlar ve belgeler konusunda veri bütünlüğünü koru.

Çalışma sonunda terminalde kısa bir özet sun:

- İncelenen mevcut modüller,
- Tespit edilen mevcut özellikler,
- Belirlenen eksikler,
- Önerilen yeni özellikler,
- Oluşturulan dosyanın konumu,
- Bana sorulacak soru sayısı.



# 21. ANALİZ SONRASI ETKİLEŞİMLİ KARAR VE PLANLAMA SÜRECİ

Bu proje için çalışma sürecini üç ana aşamada yürütmeni istiyorum.

Bu aşamaların içeriğini, sıralamasını ve kapsamını sen belirleyeceksin. Projenin mevcut yapısını incelemeden hazır bir geliştirme metodolojisini zorla uygulama.

## AŞAMA 1 – MEVCUT DURUM ANALİZİ

Öncelikle mevcut projeyi ve ilgili bütün dokümantasyonları incele.

Şunları tamamla:

- Mevcut mimari analizi.
- İlgili modüllerin ve iş akışlarının analizi.
- Mevcut veri modeli ve ilişkilerin analizi.
- Mevcut UI/UX yapısının analizi.
- Mevcut teknik borçların ve kısıtların belirlenmesi.
- İstenen özelliklerle mevcut özelliklerin karşılaştırılması.
- Eksik ve geliştirilmesi gereken noktaların tespiti.
- Dış kaynaklardan gerekli araştırmaların yapılması.

Bu aşamada kodlama yapma.

## AŞAMA 2 – BENİMLE KARARLARI NETLEŞTİR

Mevcut durum analizini tamamladıktan sonra hemen geliştirme planını kesinleştirme.

Önce `sofor.md` dosyasına tespitlerini ve cevaplamam gereken soruları yaz.

Soruların hazırlanmasında şu kurallara uy:

1. Mevcut projede zaten çözülmüş konuları tekrar sorma.
2. Sadece gerçekten karar verilmesi gereken konuları sor.
3. Soruları teknik, operasyonel, finansal ve kullanıcı deneyimi açısından değerlendir.
4. Her sorunun neden önemli olduğunu açıkla.
5. Mümkünse seçenekler ve kendi teknik önerini belirt.
6. Birbirine bağlı soruları gruplandır.
7. Öncelikli soruları önce sor.
8. Cevaplarıma göre ilgili gereksinimleri güncelle.

**Önemli çalışma kuralı:**

Analiz bittikten sonra bana sorularını sun ve cevaplarımı bekle.

Benim cevaplarım alınmadan nihai geliştirme planını kesinleştirme ve kodlamaya başlama.

Soruların tamamını tek seferde sormak zorunda değilsin. Çok sayıda soru varsa mantıklı gruplar hâlinde ilerleyebilirsin. Ancak aynı soruyu tekrar tekrar sorma.

Benim cevaplarımı ve alınan kararları `sofor.md` içinde kayıt altına al.

## AŞAMA 3 – GELİŞTİRME PLANI VE FAZLARA AYIRMA

Benimle kararları netleştirdikten sonra bütün gereksinimleri değerlendirerek kapsamlı bir geliştirme planı hazırla.

**Fazlara bölme işlemini, görev sıralamasını, teknik mimari tercihlerini ve geliştirme stratejisini sen belirleyeceksin.**

Bu konularda önceden belirlenmiş bir faz sırasına veya hazır görev listesine bağlı kalma.

Projeyi sen inceleyebildiğin için mevcut mimariye, bağımlılıklara ve geliştirme risklerine göre en doğru senaryoyu oluşturmanı istiyorum.

Aşağıdaki konuları kendi değerlendirmenle belirle:

- Kaç geliştirme fazı gerekli?
- Hangi özellikler aynı fazda geliştirilmeli?
- Hangi görevler birbirine bağımlı?
- Hangi işler önce tamamlanmalı?
- Hangi işler paralel yürütülebilir?
- Hangi işlemler mevcut sistemde değişiklik gerektiriyor?
- Hangi işlemler yeni geliştirme gerektiriyor?
- Hangi özellikler sonraki fazlara bırakılmalı?
- Hangi geliştirme sırası en az riskli ve en verimli?

Her faz için aşağıdaki bilgileri oluştur:

- Faz numarası ve adı.
- Fazın amacı.
- Kapsamındaki özellikler.
- Yapılacak görevler.
- Görevlerin teknik açıklaması.
- Bağımlı olduğu diğer görevler.
- Değişiklik yapılacak mevcut dosyalar veya modüller.
- Yeni oluşturulması muhtemel dosya ve bileşenler.
- Veritabanı değişikliği ihtiyacı.
- Backend geliştirme işleri.
- Frontend geliştirme işleri.
- PWA geliştirme işleri.
- UI/UX işleri.
- Güvenlik ve yetkilendirme işleri.
- Fazın tamamlanma kriterleri.
- Olası riskler.

Görevleri uygulanabilir küçük parçalara ayır.

Her görev için benzersiz bir görev numarası kullan.

Örneğin görev numaralandırmasını kendi planına göre oluştur. Örnek format olarak `SFR-F01-001` kullanılabilir.

Görevlerin durumunu takip edebilmek için:
- Bekliyor.
- Devam ediyor.
- Tamamlandı.
- Engellendi.
- Onay bekliyor.

gibi durumlar kullanabilirsin.

Bütün fazların birbirleriyle ilişkisini ve bağımlılıklarını da göster.

Bu planı `sofor.md` içinde ayrıca bir geliştirme yol haritası olarak tut.

---

# 22. UI/UX VE FRONTEND TASARIM KALİTESİ

Frontend geliştirme görevlerini planlarken projeye eklenmiş ve kullanılabilir UI/UX tasarım skill'lerini mutlaka incele.

Öncelikle mevcut Agent Skills ve proje içindeki tasarım kurallarını araştır.

İlgili skill'lerin talimatlarını oku ve geliştirme görevlerinde bunları dikkate al.

Sadece görsel olarak güzel ekranlar oluşturmak yeterli değil. Kurumsal, profesyonel, gerçek bir lojistik yazılımı görünümü elde etmeliyiz.

## Tasarım yaklaşımı

İstediğim görünüm:

- Profesyonel.
- Kurumsal.
- Modern ama sade.
- Kullanımı kolay.
- Tutarlı.
- Gerçek bir SaaS/TMS ürününe yakışan.
- İşlev odaklı.
- Gereksiz görsel kalabalıktan uzak.

**AI tarafından üretilmiş gibi görünen standart arayüzlerden kaçın.**

Özellikle:
- Her ekranda gereksiz gradient kullanma.
- Her alanı yuvarlak kartlara dönüştürme.
- Gereksiz renkli ikonlar ve dekoratif öğeler kullanma.
- Aşırı büyük başlıklar ve boşluklar oluşturma.
- Her sayfada aynı yapay dashboard düzenini tekrar etme.
- Gereksiz animasyonlar kullanma.
- Sırf modern görünmek için kullanım kolaylığını azaltma.

Gerçek kurumsal lojistik yazılımlarındaki tasarım yaklaşımlarını dikkate al.

Mevcut projenin tasarım dilini ve bileşenlerini incele. Gereksiz yere yeni bir tasarım sistemi oluşturma.

## Web arayüzü

Web tarafında mevcut yönetim panelinin tasarım bütünlüğü korunmalı.

Şoför ekranları sade, düzenli ve iş odaklı olmalı.

## PWA arayüzü

PWA tarafında masaüstü web sayfasını küçültüp ekrana sığdırmak yerine gerçek mobil uygulama deneyimi tasarla.

Mobil navigasyon, alt menü, işlem butonları, dokunma alanları, listeler ve detay ekranları mobil kullanım için ayrıca düşünülmeli.

Web ve PWA aynı iş kurallarını kullanmalı ancak ekran düzenleri cihazın kullanım biçimine uygun olmalı.

## Tasarım görevlerinin planlanması

Her fazın görev listesinde gerekli frontend UI/UX işlerini ayrıca belirt.

UI/UX görevleri yalnızca CSS düzenlemesi olarak görülmemeli.

Şunları da değerlendir:

- Kullanıcı akışları.
- Ekran hiyerarşisi.
- Bilgi yoğunluğu.
- Form tasarımı.
- Hata mesajları.
- Boş durum ekranları.
- Yüklenme durumları.
- Başarı ve uyarı mesajları.
- Responsive davranış.
- Mobil kullanım kolaylığı.
- Erişilebilirlik.
- Tasarım tutarlılığı.

---

# 23. TEST STRATEJİSİ VE BİLGİSAYAR KAYNAKLARININ VERİMLİ KULLANIMI

Testleri geliştirme sürecinde rastgele ve sürekli çalışan ağır işlemler hâline getirme.

Zaman, token ve bilgisayar kaynaklarının gereksiz tüketilmesini istemiyorum.

Test stratejisini mevcut proje yapısına göre sen belirle.

## 23.1. Test zamanlaması

Öncelikle ana geliştirme fazlarını ve bağımlılıklarını planla.

Geniş kapsamlı testleri ilgili ana fazların geliştirme işleri tamamlandıktan sonra planla.

Her küçük görev tamamlandığında bütün projeyi baştan sona test etme.

Gereksiz yere sürekli:
- Full build,
- Full test suite,
- Tüm modüllerin regresyon testi,
- Büyük veri tabanı testleri,
- Gereksiz tarayıcı otomasyonları

çalıştırma.

Ancak bu kural, temel geliştirme doğrulamalarını tamamen atlamak anlamına gelmez.

Kod yazarken bariz derleme, syntax ve entegrasyon hatalarını yakalamak için gerekli olan hafif kontroller yapılabilir.

## 23.2. Faz sonu testleri

Her ana faz tamamlandığında, o fazın kapsamına uygun test planını uygula.

Testleri mümkün olduğunca hedefli tut.

Örneğin sadece sohbet modülü değiştiyse, gereksiz yere bütün uygulamanın ağır testlerini çalıştırma.

Test planında:
- Etkilenen modüller,
- Kritik kullanıcı senaryoları,
- Veri bütünlüğü,
- Yetkilendirme,
- API ve entegrasyonlar,
- Web arayüzü,
- PWA arayüzü

değerlendirilmeli.

## 23.3. Bilgisayar kaynaklarını koruma

Testleri ve geliştirme işlemlerini bilgisayarı gereksiz yere yormayacak şekilde planla.

Şu prensiplere uy:

1. Aynı testi gereksiz yere tekrar çalıştırma.
2. Birbiriyle aynı işi yapan paralel test süreçleri oluşturma.
3. Ağır testleri gerektiğinde gruplandır.
4. Mümkünse sadece değişen modülleri test et.
5. Gereksiz tarayıcı oturumları açma.
6. Büyük dosya veya veritabanı işlemlerini kontrolsüz yürütme.
7. Test verilerini mevcut üretim verilerinden ayır.
8. Test sırasında canlı sistemdeki kayıtları değiştirme.
9. Testlerin tamamlanma sonuçlarını kayıt altına al.

Bilgisayar kaynaklarını korumak adına güvenlik, finansal doğruluk ve veri bütünlüğü kontrollerini atlama.

## 23.4. Testlerin tamamlanma raporu

Her ana fazın sonunda kısa bir test raporu oluştur.

Raporda:
- Yapılan testler,
- Başarılı testler,
- Başarısız testler,
- Düzeltilmesi gereken hatalar,
- Test edilmeyen alanlar,
- Bilinen riskler

bulunmalı.

Testleri tamamlanmayan bir fazı tamamen başarılı olarak işaretleme.

Testlerin ne zaman ve hangi kapsamda çalıştırılacağına sen karar ver.

---

# 24. PLANLAMA VE GÖREV TAKİBİ

Bütün geliştirme görevlerini `sofor.md` içerisinde takip edilebilir şekilde düzenle.

Gerekirse proje ana dizininde ayrıca bir görev takip dosyası veya faz dokümantasyonu oluşturulmasını öner. Ancak bunu mevcut proje dokümantasyon yapısını inceledikten sonra kararlaştır.

Görevleri birbirinden bağımsız ve anlaşılır yaz.

Bir görev tamamlandığında:
- İlgili görev durumunu güncelle.
- Gerçekleştirilen değişiklikleri belirt.
- İlgili dosya ve modülleri kaydet.
- Varsa bağımlılıkları güncelle.
- Fazın tamamlanma kriterlerini kontrol et.

Bir görev tamamlanmadan ona bağlı görevleri tamamlanmış kabul etme.

Plan ile gerçekleştirilen geliştirme arasında fark oluşursa dokümantasyonu güncelle.

---

# 25. EN ÖNEMLİ YÖNETİM KURALI

Bu projede fazları ve görevleri benim yerime önceden belirleme.

Benim verdiğim bilgiler gereksinimleri açıklar. Ancak teknik çözümün nasıl uygulanacağı, hangi sırayla geliştirileceği ve kaç faza ayrılacağı konusunda karar verme yetkisi senin analizine dayanmalı.

Sen projeyi doğrudan inceleyebildiğin için:

- Mevcut mimariye göre en doğru geliştirme senaryosunu belirle.
- Gereksiz geliştirme ve tekrarları önle.
- Bağımlılıkları doğru sırala.
- Teknik riskleri azalt.
- UI/UX kalitesini koru.
- Testleri verimli planla.
- Token ve bilgisayar kaynaklarını verimli kullan.
- Geliştirme ekibinin uygulayabileceği net görevler oluştur.

Ancak ürünün işleyişini etkileyen ve benim karar vermemi gerektiren konularda kendin kesin karar verme. Bunları soru olarak sun ve cevabımı bekle.

**SON TALİMAT VE ÇALIŞMANIN AMACI**

Bu çalışmanın amacı doğrudan bir yazılım modülü geliştirmek veya kodlama yapmak değil; geliştirme sürecine başlamadan önce ZTO Lojistik'in mevcut yapısını kapsamlı şekilde analiz ederek tüm iş kurallarını, kullanıcı ihtiyaçlarını, teknik gereksinimleri, bağımlılıkları ve henüz netleşmemiş konuları ortaya çıkarmaktır.

ZTO Lojistik'in mevcut mimarisine, veri yapısına ve işleyişine uyumlu; profesyonel, sürdürülebilir, güvenli ve gelecekte geliştirilmeye açık bir Şoför Portalı ve PWA çözümü için kapsamlı bir geliştirme planı hazırla.

Öncelikle projeyi incele, mevcut durumu analiz et ve tespit ettiğin belirsizlikleri benimle paylaş. Gerekli soruları sorarak işleyişe ilişkin kararları netleştir. Cevaplarımı bekle; benim onayım ve gerekli kararlar alınmadan kodlama veya mevcut sistemde değişiklik yapma.

Analiz ve karar netleştirme süreci tamamlandıktan sonra, proje mimarisini ve ihtiyaçları kendi teknik değerlendirmenle ele alarak en uygun geliştirme stratejisini, fazları, görevleri, bağımlılıkları ve kabul kriterlerini oluştur. Faz sayısını, görev sıralamasını ve teknik uygulama yöntemlerini önceden varsayma; bunları mevcut projeyi inceleyerek sen belirle.

**Nihai hedef:** ZTO Lojistik'in mevcut mimarisini bozmadan, profesyonel bir TMS ürününün gerektirdiği standartlarda Şoför Portalı ve PWA deneyimini geliştirmeye hazır hale gelmek; tüm iş kuralları ve teknik kararları netleştirilmiş, fazlara ayrılmış, görev bazında takip edilebilir ve uygulanabilir bir geliştirme yol haritası oluşturmaktır.