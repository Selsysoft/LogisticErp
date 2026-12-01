-- P3 K7 · risk limitinin işlem etkisi (DA 11.7 + 11.33).
-- Limiti aşan sefer açılışı ve fatura kesimi ENGELLENMEZ: işlem kaydedilir, yanıtta uyarı döner ve
-- bu tabloya bir yönetici onay kaydı açılır (birleşik onay kutusunda RISK_LIMIT türü). Ret işlemi
-- geri almaz, yalnız gerekçesiyle kayıt düşer. Kaynak (sefer/fatura) başına tek kayıt.
-- Tutarlar açılış anındaki özetin izidir; bakiye saklanmaz, her denetimde defterden hesaplanır.

CREATE TABLE risk_limit_approval (
    id                 UUID PRIMARY KEY,
    source_type        VARCHAR(20)    NOT NULL,
    source_id          UUID           NOT NULL,
    reference_no       VARCHAR(100),
    account_id         UUID           NOT NULL REFERENCES account (id),
    company_id         UUID           NOT NULL REFERENCES company (id),
    branch_id          UUID           NOT NULL,
    scope              VARCHAR(10)    NOT NULL,
    currency           VARCHAR(3)     NOT NULL,
    limit_amount       NUMERIC(19, 4) NOT NULL,
    balance_amount     NUMERIC(19, 4) NOT NULL,
    projected_amount   NUMERIC(19, 4) NOT NULL,
    excess_amount      NUMERIC(19, 4) NOT NULL,
    operation_amount   NUMERIC(19, 4) NOT NULL,
    operation_currency VARCHAR(3)     NOT NULL,
    description        VARCHAR(500),
    status             VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    requested_by       UUID REFERENCES app_user (id),
    requested_at       TIMESTAMPTZ    NOT NULL,
    decided_by         UUID REFERENCES app_user (id),
    decided_at         TIMESTAMPTZ,
    decision_note      VARCHAR(500),
    version            BIGINT         NOT NULL DEFAULT 0,
    created_by         VARCHAR(254)   NOT NULL,
    created_at         TIMESTAMPTZ    NOT NULL,
    updated_by         VARCHAR(254)   NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL,
    deleted            BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT risk_limit_approval_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT risk_limit_approval_source_type_ck
        CHECK (source_type IN ('SHIPMENT', 'FREIGHT_INVOICE')),
    CONSTRAINT risk_limit_approval_scope_ck CHECK (scope IN ('TOTAL', 'COMPANY')),
    CONSTRAINT risk_limit_approval_status_ck
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT risk_limit_approval_decided_ck
        CHECK ((status = 'PENDING') = (decided_at IS NULL)),
    CONSTRAINT risk_limit_approval_rejected_note_ck
        CHECK (status <> 'REJECTED' OR decision_note IS NOT NULL)
);
CREATE UNIQUE INDEX risk_limit_approval_source_uq
    ON risk_limit_approval (source_type, source_id) WHERE deleted = FALSE;
CREATE INDEX risk_limit_approval_account_idx ON risk_limit_approval (account_id);
