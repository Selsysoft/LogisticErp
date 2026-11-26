-- P8-B3 (9.2) · Harcırah tarifesi ve sefer harcırahı.
-- Tarife: şirket + kapsam (yurt içi / yurt dışı) başına geçerlilik tarihli tek kayıt; tür gün başı
-- (DAILY: tutar × gün) ya da sefer başı (TRIP). Öneri teslim edilmiş seferden anlık hesaplanır
-- (saklanmaz); ONAY sürücü carisine dövizli ALACAK yazar (defter kaynağı PER_DIEM / satır id).
-- Aynı sefer + sürücü için tek etkin hak ediş (tekil dizin); ters kayıt REVERSED yapar ve yeniden
-- onaya izin verir. Ödeme tek seferdir: para SettlementService ile çıkar (anahtar
-- "pdiem:<id>:<pay_attempt>"; ters çevrilen ödemeden sonra yeniden ödeme yeni settlement açar);
-- hesap parası farklıysa çapraz kur ve cari çevrim çifti (PAYMENT_FX_OUT/IN); sefer avansı mahsubu
-- YALNIZ eşleşme kaydıdır (defter yok).

CREATE TABLE per_diem_tariff (
    id          UUID PRIMARY KEY,
    company_id  UUID           NOT NULL REFERENCES company (id),
    kind        VARCHAR(10)    NOT NULL,
    scope       VARCHAR(10)    NOT NULL,
    amount      NUMERIC(19, 4) NOT NULL,
    currency    CHAR(3)        NOT NULL,
    valid_from  DATE           NOT NULL,
    valid_to    DATE,
    note        VARCHAR(500),
    created_by  VARCHAR(254)   NOT NULL,
    created_at  TIMESTAMPTZ    NOT NULL,
    updated_by  VARCHAR(254)   NOT NULL,
    updated_at  TIMESTAMPTZ    NOT NULL,
    deleted     BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT per_diem_tariff_id_company_uq UNIQUE (id, company_id),
    CONSTRAINT per_diem_tariff_kind_ck CHECK (kind IN ('DAILY', 'TRIP')),
    CONSTRAINT per_diem_tariff_scope_ck CHECK (scope IN ('DOMESTIC', 'ABROAD')),
    CONSTRAINT per_diem_tariff_amount_ck CHECK (amount > 0),
    CONSTRAINT per_diem_tariff_currency_ck CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT per_diem_tariff_range_ck CHECK (valid_to IS NULL OR valid_to >= valid_from)
);
CREATE UNIQUE INDEX per_diem_tariff_open_uq ON per_diem_tariff (company_id, scope)
    WHERE valid_to IS NULL AND deleted = FALSE;
CREATE INDEX per_diem_tariff_company_idx ON per_diem_tariff (company_id, scope, valid_from)
    WHERE deleted = FALSE;

CREATE TABLE per_diem (
    id                 UUID PRIMARY KEY,
    shipment_id        UUID           NOT NULL REFERENCES shipment (id),
    driver_id          UUID           NOT NULL REFERENCES driver (id),
    account_id         UUID           NOT NULL REFERENCES account (id),
    company_id         UUID           NOT NULL REFERENCES company (id),
    branch_id          UUID           NOT NULL,
    tariff_id          UUID,
    scope              VARCHAR(10)    NOT NULL,
    kind               VARCHAR(10),
    days               INTEGER        NOT NULL,
    suggested_amount   NUMERIC(19, 4),
    amount             NUMERIC(19, 4) NOT NULL,
    currency           CHAR(3)        NOT NULL,
    approval_date      DATE           NOT NULL,
    exchange_rate      NUMERIC(19, 6),
    status             VARCHAR(10)    NOT NULL,
    note               VARCHAR(500),
    fund_account_id    UUID REFERENCES fund_account (id),
    payment_date       DATE,
    paid_amount        NUMERIC(19, 4),
    paid_currency      CHAR(3),
    cross_rate         NUMERIC(19, 6),
    settlement_id      UUID REFERENCES settlement (id),
    advance_request_id UUID REFERENCES driver_advance_request (id),
    offset_amount      NUMERIC(19, 4),
    pay_attempt        INTEGER        NOT NULL DEFAULT 0,
    created_by         VARCHAR(254)   NOT NULL,
    created_at         TIMESTAMPTZ    NOT NULL,
    updated_by         VARCHAR(254)   NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL,
    deleted            BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT per_diem_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT per_diem_tariff_company_fk
        FOREIGN KEY (tariff_id, company_id) REFERENCES per_diem_tariff (id, company_id),
    CONSTRAINT per_diem_id_company_uq UNIQUE (id, company_id),
    CONSTRAINT per_diem_scope_ck CHECK (scope IN ('DOMESTIC', 'ABROAD')),
    CONSTRAINT per_diem_kind_ck CHECK (kind IS NULL OR kind IN ('DAILY', 'TRIP')),
    CONSTRAINT per_diem_status_ck CHECK (status IN ('APPROVED', 'PAID', 'REVERSED')),
    CONSTRAINT per_diem_amount_ck CHECK (amount > 0),
    CONSTRAINT per_diem_days_ck CHECK (days >= 0),
    CONSTRAINT per_diem_currency_ck CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT per_diem_offset_ck
        CHECK ((advance_request_id IS NULL) = (offset_amount IS NULL))
);
CREATE UNIQUE INDEX per_diem_active_uq ON per_diem (shipment_id, driver_id)
    WHERE status <> 'REVERSED' AND deleted = FALSE;
CREATE UNIQUE INDEX per_diem_settlement_uq ON per_diem (settlement_id)
    WHERE settlement_id IS NOT NULL;
CREATE INDEX per_diem_driver_idx ON per_diem (driver_id, status) WHERE deleted = FALSE;
CREATE INDEX per_diem_advance_idx ON per_diem (advance_request_id)
    WHERE advance_request_id IS NOT NULL AND deleted = FALSE;

-- Yurt dışı harcırahı RUB ile de verilir: ortak para birimi listesinde yoksa eklenir (TCMB kuru
-- zaten tüm döviz kodlarıyla çekilir). Ortak tablo yoksa (yalnız kiracı şeması) atlanır.
DO $$
BEGIN
    IF to_regclass('admin.currency') IS NOT NULL THEN
        INSERT INTO admin.currency (code, name) VALUES ('RUB', 'Rus Rublesi')
            ON CONFLICT (code) DO NOTHING;
    END IF;
END $$;
