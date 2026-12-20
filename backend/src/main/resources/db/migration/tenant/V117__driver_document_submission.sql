-- Şoför portalı F08 (sofor.md §17, SFR-F08): Evraklarım. Şoför belge yükler → başvuru; Filo
-- Müdürü ya da PATRON (FLEET_EDIT) onaylar/reddeder (ret gerekçeli). Onay ilgili belge tablosuna
-- (compliance_document ya da driver_document) yeni kayıt ekler; eskisi silinmez. Başvuru silinmez.
CREATE TABLE driver_document_submission (
    id                     UUID PRIMARY KEY,
    client_id              UUID         NOT NULL UNIQUE,
    driver_id              UUID         NOT NULL REFERENCES driver (id),
    compliance_type        VARCHAR(30),
    personnel_type_id      UUID         REFERENCES personnel_document_type (id),
    number                 VARCHAR(100),
    issued_on              DATE,
    expires_on             DATE,
    note                   VARCHAR(500),
    status                 VARCHAR(10)  NOT NULL,
    decision_note          VARCHAR(500),
    decided_by             UUID,
    decided_at             TIMESTAMPTZ,
    compliance_document_id UUID         REFERENCES compliance_document (id),
    driver_document_id     UUID         REFERENCES driver_document (id),
    created_at             TIMESTAMPTZ  NOT NULL,
    CONSTRAINT driver_document_submission_target_ck
        CHECK ((compliance_type IS NULL) <> (personnel_type_id IS NULL)),
    CONSTRAINT driver_document_submission_status_ck
        CHECK (status IN ('SUBMITTED', 'APPROVED', 'REJECTED')),
    CONSTRAINT driver_document_submission_decided_ck
        CHECK ((status = 'SUBMITTED') = (decided_at IS NULL)),
    CONSTRAINT driver_document_submission_reject_ck
        CHECK (status <> 'REJECTED' OR decision_note IS NOT NULL),
    CONSTRAINT driver_document_submission_result_ck
        CHECK ((status = 'APPROVED')
               = (compliance_document_id IS NOT NULL OR driver_document_id IS NOT NULL)),
    CONSTRAINT driver_document_submission_dates_ck
        CHECK (issued_on IS NULL OR expires_on IS NULL OR expires_on >= issued_on)
);
CREATE INDEX driver_document_submission_driver_idx
    ON driver_document_submission (driver_id, created_at DESC);
CREATE INDEX driver_document_submission_open_idx
    ON driver_document_submission (created_at) WHERE status = 'SUBMITTED';

-- Başvuru başına en çok 3 dosya (ön/arka yüz + ek); onaylanan belgenin dosyaları da bunlardır.
CREATE TABLE driver_document_submission_file (
    submission_id UUID     NOT NULL REFERENCES driver_document_submission (id),
    seq           SMALLINT NOT NULL CHECK (seq BETWEEN 1 AND 3),
    file_id       UUID     NOT NULL REFERENCES stored_file (id),
    PRIMARY KEY (submission_id, seq)
);

-- Süre hatırlatması (SFR-F08-004): belge ve bitiş tarihi başına tek push; yenilenen belge yeni
-- kayıt olduğundan yeniden hatırlatılır.
CREATE TABLE driver_document_reminder (
    source      VARCHAR(12) NOT NULL,
    document_id UUID        NOT NULL,
    expires_on  DATE        NOT NULL,
    sent_at     TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (source, document_id, expires_on),
    CONSTRAINT driver_document_reminder_source_ck CHECK (source IN ('COMPLIANCE', 'PERSONNEL'))
);
