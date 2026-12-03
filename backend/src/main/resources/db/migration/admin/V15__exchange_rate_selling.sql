-- P3 K11 (Paket 18, DA 11.21) · TCMB döviz satış kuru (ForexSelling).
-- Kur tablosu kiracılar arası ortaktır (admin şeması); bu yüzden tenant göçü değil admin göçüdür.
-- Mevcut kayıtlar için satış kuru bilinmez: NULL kalır. Yalnız bilgi amaçlı (günlük kur ekranında
-- TCMB satış kuru); etkin kur hesabı değişmez (kullanıcı kararı 2026-12-02: kuru yönetici günlük
-- elle yazar, yazmazsa TCMB alış geçerlidir).

ALTER TABLE exchange_rate ADD COLUMN selling_rate NUMERIC(19, 6);
ALTER TABLE exchange_rate ADD CONSTRAINT exchange_rate_selling_positive_ck
    CHECK (selling_rate IS NULL OR selling_rate > 0);
