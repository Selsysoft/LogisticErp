# Şoför portalı — geçiş günü planı (SFR-F12-003)

Tüm şoförler aynı gün geçer (SFR-072). Kararlar (2026-12-20):

- Hesaplar toplu açılır; kullanıcı adı `sofor` + cep telefonu, ilk şifre kullanıcı adıyla aynı, ilk girişte şifre değişimi zorunlu. E-posta/SMS doğrulaması yok; sonraki süreçte planlanacak.
- Yeni ekranları kapatan bir "geri dönüş" ayarı **yazılmayacak**. Sorun çıkarsa düzeltme yayınlanır.

## Önceki gün

1. `15_SOFOR_CIHAZ_TEST_LISTESI.md` tamamlanmış ve kalan madde kalmamış olmalı.
2. Şoför kartlarında cep telefonları kontrol edilir: Filo › Sürücüler listesi Excel'e alınır, telefonu boş ya da sabit hat olanlar düzeltilir.
3. Filo › Sürücüler › **Toplu hesap aç**. Sonuç penceresi **Yazdır** ile çıktı alınır. "Açılamayanlar" listesindeki şoförlerin telefonu düzeltilir ve işlem yeniden çalıştırılır; açılmış hesaplara dokunulmaz.
4. Yazdırılan listeden her şoföre yalnız kendi satırı verilir (kesilerek). Liste toplu paylaşılmaz: kullanıcı adını bilen ilk şifreyi de bilir.

## Geçiş günü

1. Sabah toplantısında `16_SOFOR_KULLANIM_KILAVUZU.md` dağıtılır.
2. Her şoför ofiste ya da araç başında: giriş → şifre değiştirme → ana ekrana ekleme → bildirimleri açma → acil düğmesini **görme** (göndermeden).
3. Ofiste bir kişi gün boyu Şoför Masası'nı açık tutar; gelen soruları sohbetten yanıtlar.
4. Gün sonunda 2. adımı tamamlamayan şoförler (yoklama listesiyle) ertesi sabah aranır; ilk şifre değiştirilmeden hesap kullanılamaz.

## İlk hafta

- Her gün Şoför Masası'nın kuyrukları (zimmet, evrak, mutabakat) boşaltılır.
- Şoförlerin bildirdiği sorunlar tek listede toplanır; aynı sorun üç kez gelirse düzeltme önceliklendirilir.
- Şifresini unutan şoför: kullanıcı yönetiminden yönetici yeni şifre tanımlar ve "ilk girişte değiştir" işaretlenir (e-posta ile sıfırlama bu hesaplarda çalışmaz).
