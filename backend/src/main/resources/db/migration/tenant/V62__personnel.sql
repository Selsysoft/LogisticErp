-- P5-B4 (9.12, 9.14, 2.11) · Tek personel kartı (ofis personeli dahil) ve sürücü–personel bağı.
-- Her personelin şirketine bağlı tek personel (EMPLOYEE) carisi vardır: bileşik FK (account_id, company_id)
-- kartın şirketiyle carinin şirketini eşit tutar; cari başka şirkete taşınamaz. Sürücünün kartı mevcut
-- sürücü carisini kullanır (POST /api/v1/personnel/from-drivers ile şirkete bağlanır).
-- T.C. no, IBAN ve adres yalnız PersonalDataProtector çıktısıyla (*_enc + *_hash + *_masked); düz kolon yok.
-- Maaş alanı yok (DA-9). Silme yok: durum LEFT (ayrıldı) ya da deleted.

ALTER TABLE account ADD CONSTRAINT account_id_company_uq UNIQUE (id, company_id);

CREATE TABLE personnel (
    id                 UUID PRIMARY KEY,
    full_name          VARCHAR(200) NOT NULL,
    position           VARCHAR(100),
    company_id         UUID         NOT NULL REFERENCES company (id),
    branch_id          UUID         NOT NULL,
    hire_date          DATE,
    exit_date          DATE,
    national_id_enc    TEXT,
    national_id_hash   CHAR(64),
    national_id_masked VARCHAR(20),
    iban_enc           TEXT,
    iban_hash          CHAR(64),
    iban_masked        VARCHAR(20),
    address_enc        TEXT,
    user_id            UUID REFERENCES app_user (id),
    driver_id          UUID REFERENCES driver (id),
    account_id         UUID         NOT NULL,
    status             VARCHAR(10)  NOT NULL,
    created_by         VARCHAR(254) NOT NULL,
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_by         VARCHAR(254) NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL,
    deleted            BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT personnel_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT personnel_account_company_fk
        FOREIGN KEY (account_id, company_id) REFERENCES account (id, company_id),
    CONSTRAINT personnel_status_ck CHECK (status IN ('ACTIVE', 'LEFT')),
    CONSTRAINT personnel_left_ck CHECK (status <> 'LEFT' OR exit_date IS NOT NULL),
    CONSTRAINT personnel_dates_ck CHECK (exit_date IS NULL OR hire_date IS NULL OR exit_date >= hire_date),
    CONSTRAINT personnel_national_id_ck CHECK (
        (national_id_enc IS NULL) = (national_id_hash IS NULL)
        AND (national_id_enc IS NULL) = (national_id_masked IS NULL)),
    CONSTRAINT personnel_iban_ck CHECK (
        (iban_enc IS NULL) = (iban_hash IS NULL)
        AND (iban_enc IS NULL) = (iban_masked IS NULL))
);
CREATE UNIQUE INDEX personnel_driver_uq ON personnel (driver_id)
    WHERE driver_id IS NOT NULL AND deleted = FALSE;
CREATE UNIQUE INDEX personnel_user_uq ON personnel (user_id)
    WHERE user_id IS NOT NULL AND deleted = FALSE;
CREATE UNIQUE INDEX personnel_account_uq ON personnel (account_id) WHERE deleted = FALSE;
CREATE UNIQUE INDEX personnel_national_id_uq ON personnel (national_id_hash)
    WHERE national_id_hash IS NOT NULL AND deleted = FALSE;
CREATE INDEX personnel_company_idx ON personnel (company_id) WHERE deleted = FALSE;
CREATE INDEX personnel_branch_idx ON personnel (branch_id) WHERE deleted = FALSE;
