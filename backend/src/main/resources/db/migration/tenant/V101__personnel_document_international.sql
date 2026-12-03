-- DA-19 (2026-12-02) · yurt dışı sefere göre sürücü belgesi.
--
-- Bir personel belge tipi "yurt dışı seferde zorunlu" işaretlenebilir (pasaport, vize, uluslararası
-- takograf kartı …). Etabın seferi uluslararasıysa (çıkış ve varış ülkesi farklı) bu tipte geçerli
-- belgesi olmayan sürücü atanamaz ve aday listesinde "Kullanılamaz" grubuna düşer.
-- international_countries: boşsa tüm yurt dışı seferler; doluysa yalnız bu ülkeler (ISO-3166
-- alfa-2, virgülle; örn. "RU,AZ"). Yurt içi zorunluluk (`required`) bundan bağımsızdır.

ALTER TABLE personnel_document_type
    ADD COLUMN required_international  BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN international_countries VARCHAR(200),
    ADD CONSTRAINT personnel_document_type_countries_ck CHECK (
        international_countries IS NULL
        OR international_countries ~ '^[A-Z]{2}(,[A-Z]{2})*$');
