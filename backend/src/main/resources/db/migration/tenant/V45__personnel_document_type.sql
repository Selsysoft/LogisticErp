-- DA-2 2.9 · Personel belge tipi tanımı ve sürücü belge bağlantısı.
-- Mevcut compliance_document (sabit DocumentType enum'u: ehliyet, SRC, psikoteknik …) değişmez; kullanıcı
-- tanımlı tipler (takograf kartı, adli sicil, iş sözleşmesi, SGK girişi …) driver_document'e yazılır.
-- has_expiry = FALSE (süresiz) tipte expires_on boş kalabilir; süreli tipte zorunluluk serviste (P2-B).

CREATE TABLE personnel_document_type (
    id           UUID PRIMARY KEY,
    code         VARCHAR(30)  NOT NULL,
    name         VARCHAR(100) NOT NULL,
    has_expiry   BOOLEAN      NOT NULL DEFAULT TRUE,
    warning_days INTEGER      NOT NULL DEFAULT 30,
    required     BOOLEAN      NOT NULL DEFAULT FALSE,
    driver_only  BOOLEAN      NOT NULL DEFAULT FALSE,
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by   VARCHAR(254) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_by   VARCHAR(254) NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    deleted      BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT personnel_document_type_warning_ck CHECK (warning_days BETWEEN 0 AND 365),
    CONSTRAINT personnel_document_type_code_ck CHECK (code ~ '^[A-Z0-9_]{1,30}$')
);
CREATE UNIQUE INDEX personnel_document_type_code_uq ON personnel_document_type (code) WHERE deleted = FALSE;
CREATE UNIQUE INDEX personnel_document_type_name_uq
    ON personnel_document_type (lower(name)) WHERE deleted = FALSE;

INSERT INTO personnel_document_type (id, code, name, has_expiry, warning_days, required, driver_only,
                                     created_by, created_at, updated_by, updated_at)
VALUES (gen_random_uuid(), 'TACHOGRAPH_CARD', 'Takograf kartı', TRUE, 30, TRUE, TRUE,
        'system', now(), 'system', now()),
       (gen_random_uuid(), 'CRIMINAL_RECORD', 'Adli sicil kaydı', FALSE, 30, FALSE, FALSE,
        'system', now(), 'system', now()),
       (gen_random_uuid(), 'EMPLOYMENT_CONTRACT', 'İş sözleşmesi', FALSE, 30, TRUE, FALSE,
        'system', now(), 'system', now()),
       (gen_random_uuid(), 'SGK_ENTRY', 'SGK işe giriş bildirgesi', FALSE, 30, TRUE, FALSE,
        'system', now(), 'system', now());

CREATE TABLE driver_document (
    id               UUID PRIMARY KEY,
    driver_id        UUID         NOT NULL REFERENCES driver (id),
    document_type_id UUID         NOT NULL REFERENCES personnel_document_type (id),
    number           VARCHAR(100),
    issued_on        DATE,
    expires_on       DATE,
    note             VARCHAR(500),
    created_by       VARCHAR(254) NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL,
    updated_by       VARCHAR(254) NOT NULL,
    updated_at       TIMESTAMPTZ  NOT NULL,
    deleted          BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT driver_document_dates_ck
        CHECK (issued_on IS NULL OR expires_on IS NULL OR expires_on >= issued_on)
);
CREATE INDEX driver_document_driver_idx ON driver_document (driver_id, document_type_id) WHERE deleted = FALSE;
CREATE INDEX driver_document_expiry_idx
    ON driver_document (expires_on) WHERE expires_on IS NOT NULL AND deleted = FALSE;
