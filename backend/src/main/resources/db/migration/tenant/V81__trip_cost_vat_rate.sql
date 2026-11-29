-- P9-B3 (1.20) · sefer giderinde net + KDV ayrı: amount/tl_amount NET (kârlılık tabanı), KDV oranı
-- ve tutarı ayrı; brüt = amount + vat_amount (cariye yazılan ödenecek tutarın tabanı).
-- Dolu kiracı: eski satırlarda net = tutar, KDV 0 (vat_amount V39 varsayılanı); KDV tutarı olan eski
-- taşeron satırlarının oranı tutardan türetilir.

ALTER TABLE trip_cost ADD COLUMN vat_rate NUMERIC(5, 2) NOT NULL DEFAULT 0;

UPDATE trip_cost
   SET vat_rate = LEAST(100, ROUND(vat_amount * 100 / amount, 2))
 WHERE vat_amount > 0;

ALTER TABLE trip_cost
    ADD CONSTRAINT trip_cost_vat_rate_ck CHECK (vat_rate >= 0 AND vat_rate <= 100);
