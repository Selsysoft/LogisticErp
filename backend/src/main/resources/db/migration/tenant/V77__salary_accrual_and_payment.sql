-- P8-B2 (9.8, 9.3, 9.28, 9.1) · Maaş tahakkuku ve ödemesi. Maaş dışarıda hesaplanır; dönem başına
-- personel carisine iki parça ALACAK yazılır: OFFICIAL ("Ana ödeme", resmi) ve CASH ("Ek ödeme",
-- elden); defter kaynağı SALARY_ACCRUAL / satır id. Aynı personel + dönem + parça için tek etkin
-- satır (tekil dizin); tutar değişimi ters kayıt + yeni satırdır (eski satır REPLACED).
-- Ödeme parça başına tektir (etkin ödeme tekil dizini); para SettlementService ile çıkar (anahtar
-- "spay:<ödeme>"). Ödeme satırları: izin kesintisi (eldenden; defter SALARY_DEDUCTION), eldeni aşan
-- kesinti (sonraki aya borç; defter SALARY_DEDUCTION_CARRY), avans ve borç mahsubu (YALNIZ eşleşme
-- kaydı, defter satırı yok; yalnız CASH), prim (defter SALARY_BONUS, ALACAK).

CREATE TABLE salary_accrual (
    id                   UUID PRIMARY KEY,
    personnel_id         UUID           NOT NULL,
    company_id           UUID           NOT NULL REFERENCES company (id),
    branch_id            UUID           NOT NULL,
    period               CHAR(7)        NOT NULL,
    part                 VARCHAR(10)    NOT NULL,
    amount               NUMERIC(19, 4) NOT NULL,
    currency             CHAR(3)        NOT NULL,
    salary_definition_id UUID REFERENCES salary_definition (id),
    status               VARCHAR(10)    NOT NULL,
    replaced_by_id       UUID REFERENCES salary_accrual (id),
    created_by           VARCHAR(254)   NOT NULL,
    created_at           TIMESTAMPTZ    NOT NULL,
    updated_by           VARCHAR(254)   NOT NULL,
    updated_at           TIMESTAMPTZ    NOT NULL,
    deleted              BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT salary_accrual_personnel_company_fk
        FOREIGN KEY (personnel_id, company_id) REFERENCES personnel (id, company_id),
    CONSTRAINT salary_accrual_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT salary_accrual_id_company_uq UNIQUE (id, company_id),
    CONSTRAINT salary_accrual_period_ck CHECK (period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT salary_accrual_part_ck CHECK (part IN ('OFFICIAL', 'CASH')),
    CONSTRAINT salary_accrual_status_ck CHECK (status IN ('ACTIVE', 'REPLACED')),
    CONSTRAINT salary_accrual_amount_ck CHECK (amount >= 0),
    CONSTRAINT salary_accrual_currency_ck CHECK (currency ~ '^[A-Z]{3}$')
);
CREATE UNIQUE INDEX salary_accrual_active_uq ON salary_accrual (personnel_id, period, part)
    WHERE status = 'ACTIVE' AND deleted = FALSE;
CREATE INDEX salary_accrual_period_idx ON salary_accrual (period, personnel_id) WHERE deleted = FALSE;

CREATE TABLE salary_payment (
    id              UUID PRIMARY KEY,
    accrual_id      UUID           NOT NULL,
    personnel_id    UUID           NOT NULL,
    company_id      UUID           NOT NULL REFERENCES company (id),
    branch_id       UUID           NOT NULL,
    period          CHAR(7)        NOT NULL,
    part            VARCHAR(10)    NOT NULL,
    fund_account_id UUID REFERENCES fund_account (id),
    payment_date    DATE           NOT NULL,
    amount          NUMERIC(19, 4) NOT NULL,
    currency        CHAR(3)        NOT NULL,
    exchange_rate   NUMERIC(19, 6),
    settlement_id   UUID REFERENCES settlement (id),
    status          VARCHAR(10)    NOT NULL,
    note            VARCHAR(500),
    client_key      VARCHAR(100),
    created_by      VARCHAR(254)   NOT NULL,
    created_at      TIMESTAMPTZ    NOT NULL,
    updated_by      VARCHAR(254)   NOT NULL,
    updated_at      TIMESTAMPTZ    NOT NULL,
    deleted         BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT salary_payment_accrual_company_fk
        FOREIGN KEY (accrual_id, company_id) REFERENCES salary_accrual (id, company_id),
    CONSTRAINT salary_payment_personnel_company_fk
        FOREIGN KEY (personnel_id, company_id) REFERENCES personnel (id, company_id),
    CONSTRAINT salary_payment_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT salary_payment_id_company_uq UNIQUE (id, company_id),
    CONSTRAINT salary_payment_part_ck CHECK (part IN ('OFFICIAL', 'CASH')),
    CONSTRAINT salary_payment_status_ck CHECK (status IN ('POSTED', 'REVERSED')),
    CONSTRAINT salary_payment_amount_ck CHECK (amount >= 0)
);
CREATE UNIQUE INDEX salary_payment_posted_uq ON salary_payment (accrual_id)
    WHERE status = 'POSTED' AND deleted = FALSE;
CREATE UNIQUE INDEX salary_payment_client_uq ON salary_payment (client_key)
    WHERE client_key IS NOT NULL;
CREATE UNIQUE INDEX salary_payment_settlement_uq ON salary_payment (settlement_id)
    WHERE settlement_id IS NOT NULL;
CREATE INDEX salary_payment_personnel_idx ON salary_payment (personnel_id, period) WHERE deleted = FALSE;

CREATE TABLE salary_payment_line (
    id                 UUID PRIMARY KEY,
    payment_id         UUID           NOT NULL,
    company_id         UUID           NOT NULL REFERENCES company (id),
    kind               VARCHAR(20)    NOT NULL,
    amount             NUMERIC(19, 4) NOT NULL,
    currency           CHAR(3)        NOT NULL,
    leave_days         INTEGER,
    advance_request_id UUID REFERENCES driver_advance_request (id),
    shipment_id        UUID REFERENCES shipment (id),
    note               VARCHAR(500),
    created_by         VARCHAR(254)   NOT NULL,
    created_at         TIMESTAMPTZ    NOT NULL,
    updated_by         VARCHAR(254)   NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL,
    deleted            BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT salary_payment_line_payment_company_fk
        FOREIGN KEY (payment_id, company_id) REFERENCES salary_payment (id, company_id),
    CONSTRAINT salary_payment_line_kind_ck CHECK (kind IN
        ('LEAVE_DEDUCTION', 'DEDUCTION_CARRY', 'ADVANCE_OFFSET', 'DEBT_OFFSET', 'BONUS')),
    CONSTRAINT salary_payment_line_amount_ck CHECK (amount > 0),
    CONSTRAINT salary_payment_line_advance_ck
        CHECK ((kind = 'ADVANCE_OFFSET') = (advance_request_id IS NOT NULL))
);
CREATE INDEX salary_payment_line_payment_idx ON salary_payment_line (payment_id) WHERE deleted = FALSE;
CREATE INDEX salary_payment_line_advance_idx ON salary_payment_line (advance_request_id)
    WHERE advance_request_id IS NOT NULL AND deleted = FALSE;
