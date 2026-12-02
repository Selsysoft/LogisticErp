-- P3 K9 (Paket 17) · taksitli avans planı (9.19), sürücü kesintisi — haciz/icra (14 §5.4),
-- sürekli kesinti bilgisi (9.9) ve aylık puantaj (9.10).
--
-- 1. Taksit planı yalnız mahsup sırasını/tutarını belirler: avansın kendisi ödendiğinde tek
--    seferde sürücü carisine borç yazılmıştır; planın defter karşılığı YOKTUR. Taksitlerin
--    "ödendi" durumu saklanmaz; mahsuplar (AdvanceOffsets) taksitleri sırasıyla kapatır. Plan
--    değişikliğinde eski satırlar deleted = true olur; o ana dek mahsup edilmiş kısım tek "settled"
--    satırla korunur (etkin satırların toplamı her zaman avans tutarına eşittir).
CREATE TABLE driver_advance_installment (
    id                 UUID PRIMARY KEY,
    advance_request_id UUID           NOT NULL REFERENCES driver_advance_request (id),
    seq_no             INTEGER        NOT NULL CHECK (seq_no >= 1),
    period             CHAR(7)        NOT NULL CHECK (period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    amount             NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    settled            BOOLEAN        NOT NULL DEFAULT FALSE,
    created_by         VARCHAR(254)   NOT NULL,
    created_at         TIMESTAMPTZ    NOT NULL,
    updated_by         VARCHAR(254)   NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL,
    deleted            BOOLEAN        NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX driver_advance_installment_seq_uq
    ON driver_advance_installment (advance_request_id, seq_no) WHERE NOT deleted;

-- 2. Şirketin sürücü adına ödediği haciz/icra (ya da başka) tutarı: sürücü carisine BORÇ.
--    Kasadan/bankadan ödendiyse tek settlement (anahtar gded:<id>) hem fon çıkışını hem cari
--    borcunu yazar; ödenmeden kaydedildiyse LedgerService kaynağı DRIVER_DEDUCTION/<id>.
--    Silinmez: ters kayıt + status = REVERSED.
CREATE TABLE driver_deduction (
    id              UUID PRIMARY KEY,
    driver_id       UUID           NOT NULL REFERENCES driver (id),
    company_id      UUID           NOT NULL REFERENCES company (id),
    branch_id       UUID           NOT NULL,
    account_id      UUID           NOT NULL REFERENCES account (id),
    kind            VARCHAR(20)    NOT NULL,
    amount          NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    currency        CHAR(3)        NOT NULL,
    deduction_date  DATE           NOT NULL,
    description     VARCHAR(500)   NOT NULL,
    file_no         VARCHAR(100),
    fund_account_id UUID REFERENCES fund_account (id),
    settlement_id   UUID REFERENCES settlement (id),
    status          VARCHAR(10)    NOT NULL,
    reversed_on     DATE,
    reverse_reason  VARCHAR(500),
    client_key      VARCHAR(100),
    created_by      VARCHAR(254)   NOT NULL,
    created_at      TIMESTAMPTZ    NOT NULL,
    updated_by      VARCHAR(254)   NOT NULL,
    updated_at      TIMESTAMPTZ    NOT NULL,
    deleted         BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT driver_deduction_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT driver_deduction_kind_ck CHECK (kind IN ('GARNISHMENT', 'OTHER')),
    CONSTRAINT driver_deduction_status_ck CHECK (status IN ('POSTED', 'REVERSED')),
    CONSTRAINT driver_deduction_reversed_ck CHECK ((status = 'REVERSED') = (reversed_on IS NOT NULL))
);
CREATE UNIQUE INDEX driver_deduction_settlement_uq ON driver_deduction (settlement_id) WHERE settlement_id IS NOT NULL;
CREATE UNIQUE INDEX driver_deduction_client_uq ON driver_deduction (client_key) WHERE client_key IS NOT NULL;
CREATE INDEX driver_deduction_driver_idx ON driver_deduction (driver_id, deduction_date);

-- 3. Sürekli kesinti bilgisi (icra, nafaka, BES): yalnız hatırlatma, hesaba girmez (karar 15).
CREATE TABLE personnel_standing_deduction (
    id             UUID PRIMARY KEY,
    personnel_id   UUID           NOT NULL REFERENCES personnel (id),
    kind           VARCHAR(20)    NOT NULL,
    monthly_amount NUMERIC(19, 4) CHECK (monthly_amount > 0),
    currency       CHAR(3),
    file_no        VARCHAR(100),
    description    VARCHAR(500),
    start_period   CHAR(7) CHECK (start_period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    end_period     CHAR(7) CHECK (end_period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    active         BOOLEAN        NOT NULL DEFAULT TRUE,
    created_by     VARCHAR(254)   NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL,
    updated_by     VARCHAR(254)   NOT NULL,
    updated_at     TIMESTAMPTZ    NOT NULL,
    deleted        BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT personnel_standing_deduction_kind_ck
        CHECK (kind IN ('GARNISHMENT', 'ALIMONY', 'PENSION', 'OTHER')),
    CONSTRAINT personnel_standing_deduction_money_ck
        CHECK ((monthly_amount IS NULL) = (currency IS NULL)),
    CONSTRAINT personnel_standing_deduction_period_ck
        CHECK (start_period IS NULL OR end_period IS NULL OR start_period <= end_period)
);
CREATE INDEX personnel_standing_deduction_personnel_idx ON personnel_standing_deduction (personnel_id);

-- 4. Aylık puantaj: yalnız elle girilen günler saklanır; seferde/izinli günler sefer etabı ve onaylı
--    izin talebinden anlık hesaplanır. Elle kaydı kaldırmak (deleted = true) günü otomatiğe döndürür;
--    değişiklik izi sürücü kartının alan günlüğüne (entity_change_log, DRIVER) yazılır.
CREATE TABLE driver_timesheet_day (
    id         UUID PRIMARY KEY,
    driver_id  UUID         NOT NULL REFERENCES driver (id),
    work_date  DATE         NOT NULL,
    code       VARCHAR(20)  NOT NULL,
    auto_code  VARCHAR(20),
    note       VARCHAR(200),
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    deleted    BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT driver_timesheet_day_code_ck CHECK (code IN
        ('WORKED', 'ON_TRIP', 'PAID_LEAVE', 'UNPAID_LEAVE', 'SICK', 'ABSENT', 'OFF')),
    CONSTRAINT driver_timesheet_day_auto_ck CHECK (auto_code IS NULL OR auto_code IN
        ('WORKED', 'ON_TRIP', 'PAID_LEAVE', 'UNPAID_LEAVE', 'SICK', 'ABSENT', 'OFF'))
);
CREATE UNIQUE INDEX driver_timesheet_day_uq ON driver_timesheet_day (driver_id, work_date) WHERE NOT deleted;
