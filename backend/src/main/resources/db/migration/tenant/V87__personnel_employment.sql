-- P11-B3 (9.13) · İstihdam dönemi. Bir kişinin şirket + iş yeri + departman + giriş/çıkış tarihi + çıkış nedeni
-- kaydı; aynı kişi FARKLI şirkette eşzamanlı dönem taşıyabilir, AYNI şirkette dönemler çakışmaz (serviste 422;
-- açık uçlu tek dönem kısmi tekil dizinle de korunur). Ücret burada tutulmaz (maaş tanımı: salary_definition).
-- Şirket iş yerinden türetilir; (branch_id, company_id) bileşik FK iş yeri-şirket tutarlılığını garanti eder.
-- Silme yok: deleted = true.

CREATE TABLE personnel_employment (
    id           UUID PRIMARY KEY,
    personnel_id UUID         NOT NULL REFERENCES personnel (id),
    company_id   UUID         NOT NULL REFERENCES company (id),
    branch_id    UUID         NOT NULL,
    department   VARCHAR(100),
    start_date   DATE         NOT NULL,
    end_date     DATE,
    exit_reason  VARCHAR(200),
    created_by   VARCHAR(254) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_by   VARCHAR(254) NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    deleted      BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT personnel_employment_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT personnel_employment_dates_ck CHECK (end_date IS NULL OR end_date >= start_date),
    CONSTRAINT personnel_employment_exit_ck CHECK (exit_reason IS NULL OR end_date IS NOT NULL)
);
CREATE UNIQUE INDEX personnel_employment_open_uq
    ON personnel_employment (personnel_id, company_id)
    WHERE end_date IS NULL AND deleted = FALSE;
CREATE INDEX personnel_employment_personnel_idx
    ON personnel_employment (personnel_id, start_date) WHERE deleted = FALSE;
CREATE INDEX personnel_employment_branch_idx
    ON personnel_employment (branch_id) WHERE deleted = FALSE;
