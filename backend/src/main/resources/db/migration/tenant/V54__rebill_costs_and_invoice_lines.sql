-- P4-B2b (DA-1 1.40, 02 karar 31) · Masrafın sahibi ve navlun faturası kalemleri.
-- rebill: CUSTOMER = müşteriye yansıtılacak, OURS = bize ait (mevcut tüm satırlar). Yansıtılacak
-- müşteri (rebill_account_id) sefer giderinde varsayılan olarak seferin müşterisidir; sefere
-- bağlanmamış araç masrafında zorunludur. Yansıtılacak gider navlun faturasına kalem olarak eklenir;
-- cariye kalem başına değil faturayla tek kayıt yazılır. Bir gider aynı anda yalnız bir geçerli
-- kalemde olur (kısmi tekil dizin); fatura iptalinde kalem silinir (deleted) ve gider yeniden
-- faturalanabilir.

ALTER TABLE trip_cost
    ADD COLUMN rebill VARCHAR(10) NOT NULL DEFAULT 'OURS'
        CONSTRAINT trip_cost_rebill_chk CHECK (rebill IN ('CUSTOMER', 'OURS')),
    ADD COLUMN rebill_account_id UUID REFERENCES account (id);

ALTER TABLE vehicle_expense
    ADD COLUMN rebill VARCHAR(10) NOT NULL DEFAULT 'OURS'
        CONSTRAINT vehicle_expense_rebill_chk CHECK (rebill IN ('CUSTOMER', 'OURS')),
    ADD COLUMN rebill_account_id UUID REFERENCES account (id);

CREATE INDEX trip_cost_rebill_idx ON trip_cost (rebill_account_id)
    WHERE rebill = 'CUSTOMER' AND deleted = FALSE;
CREATE INDEX vehicle_expense_rebill_idx ON vehicle_expense (rebill_account_id)
    WHERE rebill = 'CUSTOMER' AND deleted = FALSE;

CREATE TABLE freight_invoice_line (
    id                 UUID PRIMARY KEY,
    invoice_id         UUID           NOT NULL REFERENCES freight_invoice (id),
    trip_cost_id       UUID           NOT NULL REFERENCES trip_cost (id),
    description        VARCHAR(500)   NOT NULL,
    currency           CHAR(3)        NOT NULL,
    net_amount         NUMERIC(19, 4) NOT NULL,
    vat_amount         NUMERIC(19, 4) NOT NULL,
    withholding_amount NUMERIC(19, 4) NOT NULL,
    total_amount       NUMERIC(19, 4) NOT NULL,
    created_by         VARCHAR(254)   NOT NULL,
    created_at         TIMESTAMPTZ    NOT NULL,
    updated_by         VARCHAR(254)   NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL,
    deleted            BOOLEAN        NOT NULL DEFAULT FALSE
);
CREATE INDEX freight_invoice_line_invoice_idx ON freight_invoice_line (invoice_id);
-- Bir gider tek (geçerli) faturada.
CREATE UNIQUE INDEX freight_invoice_line_cost_uq ON freight_invoice_line (trip_cost_id)
    WHERE deleted = FALSE;
