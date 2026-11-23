-- P6-B1 (DA-1 1.11, 1.23, 1.40) · Toplu (çok seferli) navlun faturası.
-- BULK: bir müşterinin aynı şirket ve para birimindeki birden çok teslim edilmiş seferi ve açık
-- müşteri payları TEK faturada. Başlık tek sefere bağlı değildir (shipment_id boş); her sefer bir
-- kalemdir (freight_invoice_line.shipment_id), yansıtılan gider ayrı kalemdir (trip_cost_id).
-- Fatura no elle girilir; (company_id, number) tekilliği V24'ten. Cariye fatura başına tek kayıt.
-- Mevcut satırlar değişmez: hepsi tek seferli (shipment_id dolu, kalemleri trip_cost_id'li).

ALTER TABLE freight_invoice DROP CONSTRAINT freight_invoice_kind_chk;
ALTER TABLE freight_invoice
    ADD CONSTRAINT freight_invoice_kind_chk
        CHECK (kind IN ('FREIGHT', 'CANCELLATION_FEE', 'BULK'));
ALTER TABLE freight_invoice ALTER COLUMN shipment_id DROP NOT NULL;
ALTER TABLE freight_invoice
    ADD CONSTRAINT freight_invoice_bulk_shipment_chk CHECK ((kind = 'BULK') = (shipment_id IS NULL));

-- Kalem: ya sefer navlunu (shipment_id) ya yansıtılan gider (trip_cost_id).
ALTER TABLE freight_invoice_line ALTER COLUMN trip_cost_id DROP NOT NULL;
ALTER TABLE freight_invoice_line ADD COLUMN shipment_id UUID REFERENCES shipment (id);
-- Toplu faturada kalemin TL neti (sefer kârlılığı); tek seferli faturada başlıktadır (boş).
ALTER TABLE freight_invoice_line ADD COLUMN net_tl NUMERIC(19, 4);
ALTER TABLE freight_invoice_line
    ADD CONSTRAINT freight_invoice_line_target_chk CHECK (num_nonnulls(trip_cost_id, shipment_id) = 1);

-- Bir sefer aynı anda tek geçerli toplu fatura kaleminde; iptalde kalem silinir (deleted).
CREATE UNIQUE INDEX freight_invoice_line_shipment_uq ON freight_invoice_line (shipment_id)
    WHERE shipment_id IS NOT NULL AND deleted = FALSE;
