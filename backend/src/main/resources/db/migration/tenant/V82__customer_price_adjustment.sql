-- P9-B4 · Müşteri fiyat çarpanı (DA 1.29): müşteri kartında işaretli sabit yüzde.
-- Eksi = iskonto, artı = zam; boş = çarpan yok. Tarife fiyatına uygulanır (öneri = tarife ×
-- (1 + yüzde/100)); elle fiyat ve sözleşme fiyatı etkilenmez. Saklı tutar yok, yalnız oran.

ALTER TABLE crm_profile
    ADD COLUMN price_adjustment_percent NUMERIC(5, 2)
        CONSTRAINT crm_profile_price_adjustment_range
            CHECK (price_adjustment_percent > -100 AND price_adjustment_percent < 1000);
