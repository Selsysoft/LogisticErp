-- P9-B7 (11.35) · Cari döviz çevirme belgesi. Carinin bir dövizdeki bakiyesi seçilen kurla TL'ye ya
-- da başka dövize çevrilir: eski dövizde kapatan satır (defter FX_CONVERSION_OUT) + yeni dövizde
-- açan satır (FX_CONVERSION_IN); ikisinin kaynağı belge kimliğidir (account_transaction
-- source_type/source_id tekil kısıtı yüzünden iki ayrı kaynak türü). Silme yok: iptal ters kayıttır
-- (status REVERSED). Para belgesi: company_id + iş yeri bileşik FK.

CREATE TABLE account_fx_conversion (
    id              UUID PRIMARY KEY,
    account_id      UUID           NOT NULL REFERENCES account (id),
    company_id      UUID           NOT NULL REFERENCES company (id),
    branch_id       UUID           NOT NULL,
    conversion_date DATE           NOT NULL,
    from_currency   CHAR(3)        NOT NULL,
    from_amount     NUMERIC(19, 4) NOT NULL,
    to_currency     CHAR(3)        NOT NULL,
    to_amount       NUMERIC(19, 4) NOT NULL,
    rate            NUMERIC(19, 6) NOT NULL,
    description     VARCHAR(500),
    status          VARCHAR(10)    NOT NULL,
    reversed_on     DATE,
    reverse_reason  VARCHAR(500),
    idempotency_key VARCHAR(100),
    created_by      VARCHAR(254)   NOT NULL,
    created_at      TIMESTAMPTZ    NOT NULL,
    updated_by      VARCHAR(254)   NOT NULL,
    updated_at      TIMESTAMPTZ    NOT NULL,
    deleted         BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT account_fx_conversion_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT account_fx_conversion_id_company_uq UNIQUE (id, company_id),
    CONSTRAINT account_fx_conversion_status_ck CHECK (status IN ('POSTED', 'REVERSED')),
    CONSTRAINT account_fx_conversion_reversed_ck CHECK ((status = 'REVERSED') = (reversed_on IS NOT NULL)),
    CONSTRAINT account_fx_conversion_amount_ck CHECK (from_amount > 0 AND to_amount > 0 AND rate > 0),
    CONSTRAINT account_fx_conversion_currency_ck CHECK (
        from_currency ~ '^[A-Z]{3}$' AND to_currency ~ '^[A-Z]{3}$' AND from_currency <> to_currency)
);

CREATE UNIQUE INDEX account_fx_conversion_key_uq ON account_fx_conversion (idempotency_key)
    WHERE idempotency_key IS NOT NULL;
CREATE INDEX account_fx_conversion_account_idx
    ON account_fx_conversion (account_id, company_id, conversion_date) WHERE deleted = FALSE;
