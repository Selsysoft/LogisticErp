-- P8-B1 (9.4) · Maaş tanımı. Maaş dışarıda hesaplanır; sistemde personel başına iki net tutar tutulur:
-- official_net ("Ana ödeme", resmi aylık net) ve cash_net ("Ek ödeme", elden aylık net). Brüt/SGK/vergi yok.
-- Geçerlilik tarihli (05 §2): etkin kayıt (valid_to IS NULL) personel başına tek; çakışan aralık serviste
-- 422 SALARY_RANGE_OVERLAP, değişimde önceki kayıt yeni başlangıçtan bir gün önce kapanır; aynı gün
-- başlayan kayıt düzeltmedir (eski kayıt deleted). Şirket personelin şirketidir: bileşik FK
-- (personnel_id, company_id). Tutarlar yalnız PAYROLL_VIEW ile okunur; denetimde maskeli.

ALTER TABLE personnel ADD CONSTRAINT personnel_id_company_uq UNIQUE (id, company_id);

CREATE TABLE salary_definition (
    id           UUID PRIMARY KEY,
    personnel_id UUID           NOT NULL,
    company_id   UUID           NOT NULL REFERENCES company (id),
    official_net NUMERIC(19, 4) NOT NULL,
    cash_net     NUMERIC(19, 4) NOT NULL,
    currency     CHAR(3)        NOT NULL DEFAULT 'TRY',
    valid_from   DATE           NOT NULL,
    valid_to     DATE,
    created_by   VARCHAR(254)   NOT NULL,
    created_at   TIMESTAMPTZ    NOT NULL,
    updated_by   VARCHAR(254)   NOT NULL,
    updated_at   TIMESTAMPTZ    NOT NULL,
    deleted      BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT salary_definition_personnel_company_fk
        FOREIGN KEY (personnel_id, company_id) REFERENCES personnel (id, company_id),
    CONSTRAINT salary_definition_amount_ck CHECK (official_net >= 0 AND cash_net >= 0),
    CONSTRAINT salary_definition_currency_ck CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT salary_definition_dates_ck CHECK (valid_to IS NULL OR valid_to >= valid_from)
);
CREATE UNIQUE INDEX salary_definition_active_uq ON salary_definition (personnel_id)
    WHERE valid_to IS NULL AND deleted = FALSE;
CREATE INDEX salary_definition_personnel_idx ON salary_definition (personnel_id, valid_from)
    WHERE deleted = FALSE;
CREATE INDEX salary_definition_company_idx ON salary_definition (company_id) WHERE deleted = FALSE;
