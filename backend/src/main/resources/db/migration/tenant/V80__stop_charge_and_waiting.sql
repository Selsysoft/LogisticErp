-- P9-B2 (DA-1 1.17, R.15) · Durakta müşteriye yazılacak masraf ve bekleme.
-- Durak masrafı ve bekleme (saat × saat ücreti) seferin para birimindedir, müşteriye yazılır:
-- sefer alacağına ve kârlılık gelirine girer, faturada (tek seferli ya da toplu) ayrı kalem olur.
-- Cariye ayrıca yazılmaz; fatura başına tek kayıt kuralı aynen geçerlidir. Saklı toplam yok: bekleme
-- tutarı saat × ücretten her okumada hesaplanır. Mevcut satırlar değişmez (yeni kolonlar boş).

ALTER TABLE shipment_stop
    ADD COLUMN charge_amount      NUMERIC(19, 4)
        CONSTRAINT shipment_stop_charge_amount_chk CHECK (charge_amount > 0),
    ADD COLUMN charge_currency    CHAR(3),
    ADD COLUMN charge_description VARCHAR(500),
    ADD CONSTRAINT shipment_stop_charge_chk
        CHECK ((charge_amount IS NULL) = (charge_currency IS NULL));

ALTER TABLE shipment
    ADD COLUMN waiting_hours       NUMERIC(9, 2)
        CONSTRAINT shipment_waiting_hours_chk CHECK (waiting_hours > 0),
    ADD COLUMN waiting_hourly_rate NUMERIC(19, 4)
        CONSTRAINT shipment_waiting_rate_chk CHECK (waiting_hourly_rate >= 0),
    ADD CONSTRAINT shipment_waiting_chk
        CHECK ((waiting_hours IS NULL) = (waiting_hourly_rate IS NULL));

-- Fatura kalemi: sefer navlunu (shipment_id), yansıtılan gider (trip_cost_id) ya da seferin ek
-- alacağı (charge_shipment_id + charge_kind; durak masrafında stop_id).
ALTER TABLE freight_invoice_line
    ADD COLUMN charge_kind        VARCHAR(20)
        CONSTRAINT freight_invoice_line_charge_kind_chk
            CHECK (charge_kind IN ('WAITING', 'STOP_CHARGE')),
    ADD COLUMN charge_shipment_id UUID REFERENCES shipment (id),
    ADD COLUMN stop_id            UUID REFERENCES shipment_stop (id);
ALTER TABLE freight_invoice_line DROP CONSTRAINT freight_invoice_line_target_chk;
ALTER TABLE freight_invoice_line
    ADD CONSTRAINT freight_invoice_line_target_chk
        CHECK (num_nonnulls(trip_cost_id, shipment_id, charge_shipment_id) = 1);
ALTER TABLE freight_invoice_line
    ADD CONSTRAINT freight_invoice_line_charge_chk
        CHECK ((charge_kind IS NULL AND charge_shipment_id IS NULL AND stop_id IS NULL)
            OR (charge_kind = 'WAITING' AND charge_shipment_id IS NOT NULL AND stop_id IS NULL)
            OR (charge_kind = 'STOP_CHARGE' AND charge_shipment_id IS NOT NULL
                AND stop_id IS NOT NULL));
CREATE INDEX freight_invoice_line_charge_idx ON freight_invoice_line (charge_shipment_id)
    WHERE charge_shipment_id IS NOT NULL;
