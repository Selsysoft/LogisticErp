-- DA-20b P3 · Şoföre göre seçimli sefer ücreti. Her şoför sefer ücreti almaz (firmanın anlaşması):
-- maaş tanımında pay_model MONTHLY (varsayılan; bugünkü resmi + elden maaş, değişiklik yok) ya da
-- TRIP_FEE ("ücret her şey dahil": teslim edilen her sefer trip_fee kadar hak ediş; elden sabit 0).
-- TRIP_FEE'de resmi maaş aylık tahakkukla yazılmaya devam eder; ayın ilk seferinin ücretinden resmi
-- tutar düşülür (örn. 3.000 − 500 = 2.500 elden), sonraki seferler ücretin tamamı. Ücret tanımın
-- para birimindedir.
ALTER TABLE salary_definition
    ADD COLUMN pay_model VARCHAR(10) NOT NULL DEFAULT 'MONTHLY',
    ADD COLUMN trip_fee  NUMERIC(19, 4);
ALTER TABLE salary_definition
    ADD CONSTRAINT salary_definition_pay_model_ck CHECK (
        (pay_model = 'MONTHLY' AND trip_fee IS NULL)
        OR (pay_model = 'TRIP_FEE' AND trip_fee > 0 AND cash_net = 0));

-- Sefer ücreti tahakkuku: teslim edilen (DELIVERED/INVOICED/CLOSED) sefer başına, sefer ücretli şoförün
-- personel carisine ALACAK (defter kaynağı TRIP_FEE / satır id). Ay yeniden eşlenir: durum ya da sıra
-- değişince fark satırları ters kayıtla kapanır (REVERSED), yenisi yazılır. fee = sefer ücreti
-- (sefer kârına giren tutar), offset = ayın ilk seferinde düşülen resmi maaş, amount = fee − offset.
CREATE TABLE trip_fee_accrual (
    id                   UUID PRIMARY KEY,
    personnel_id         UUID           NOT NULL,
    company_id           UUID           NOT NULL REFERENCES company (id),
    branch_id            UUID           NOT NULL,
    shipment_id          UUID           NOT NULL REFERENCES shipment (id),
    period               CHAR(7)        NOT NULL,
    trip_date            DATE           NOT NULL,
    fee                  NUMERIC(19, 4) NOT NULL,
    official_offset      NUMERIC(19, 4) NOT NULL,
    amount               NUMERIC(19, 4) NOT NULL,
    currency             CHAR(3)        NOT NULL,
    salary_definition_id UUID           NOT NULL REFERENCES salary_definition (id),
    status               VARCHAR(10)    NOT NULL,
    created_by           VARCHAR(254)   NOT NULL,
    created_at           TIMESTAMPTZ    NOT NULL,
    updated_by           VARCHAR(254)   NOT NULL,
    updated_at           TIMESTAMPTZ    NOT NULL,
    deleted              BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT trip_fee_accrual_personnel_company_fk
        FOREIGN KEY (personnel_id, company_id) REFERENCES personnel (id, company_id),
    CONSTRAINT trip_fee_accrual_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT trip_fee_accrual_period_ck CHECK (period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT trip_fee_accrual_status_ck CHECK (status IN ('ACTIVE', 'REVERSED')),
    CONSTRAINT trip_fee_accrual_amount_ck
        CHECK (fee > 0 AND official_offset >= 0 AND amount >= 0 AND amount = fee - official_offset),
    CONSTRAINT trip_fee_accrual_currency_ck CHECK (currency ~ '^[A-Z]{3}$')
);
CREATE UNIQUE INDEX trip_fee_accrual_active_uq ON trip_fee_accrual (personnel_id, shipment_id)
    WHERE status = 'ACTIVE' AND deleted = FALSE;
CREATE INDEX trip_fee_accrual_period_idx ON trip_fee_accrual (personnel_id, period)
    WHERE deleted = FALSE;
CREATE INDEX trip_fee_accrual_shipment_idx ON trip_fee_accrual (shipment_id) WHERE deleted = FALSE;
