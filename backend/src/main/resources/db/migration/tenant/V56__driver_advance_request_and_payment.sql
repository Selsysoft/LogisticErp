-- P4b-B2a · sürücü avans talebi, sürücüye basit ödeme (K-3), şirket ayarı (doğrudan ödeme eşiği).
-- Para hareketi yalnız SettlementService (anahtar 'dar:{talep}:{n}' / 'dpay:{ödeme}'); tahakkuk yalnız
-- LedgerService (kaynak DRIVER_PAYMENT). Saklı bakiye yok; iptal = ters kayıt. Şirket kapsamı bileşik FK (MX5).

-- 1. Avans talebi
CREATE SEQUENCE driver_advance_request_no_seq;

CREATE TABLE driver_advance_request (
    id                   UUID PRIMARY KEY,
    request_no           VARCHAR(20)    NOT NULL,
    driver_id            UUID           NOT NULL REFERENCES driver (id),
    company_id           UUID           NOT NULL REFERENCES company (id),
    branch_id            UUID           NOT NULL,
    kind                 VARCHAR(10)    NOT NULL,
    shipment_id          UUID REFERENCES shipment (id),
    amount               NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    currency             CHAR(3)        NOT NULL,
    reason               VARCHAR(500),
    status               VARCHAR(20)    NOT NULL,
    reject_reason        VARCHAR(500),
    channel              VARCHAR(12)    NOT NULL,
    client_key           VARCHAR(100),
    requested_by_user_id UUID,
    requested_at         TIMESTAMPTZ    NOT NULL,
    forwarded_by_user_id UUID,
    forwarded_at         TIMESTAMPTZ,
    decided_by_user_id   UUID,
    decided_at           TIMESTAMPTZ,
    paid_by_user_id      UUID,
    paid_at              TIMESTAMPTZ,
    payment_note         VARCHAR(500),
    pay_count            INTEGER        NOT NULL DEFAULT 0,
    settlement_id        UUID REFERENCES settlement (id),
    version              BIGINT         NOT NULL DEFAULT 0,
    created_by           VARCHAR(254)   NOT NULL,
    created_at           TIMESTAMPTZ    NOT NULL,
    updated_by           VARCHAR(254)   NOT NULL,
    updated_at           TIMESTAMPTZ    NOT NULL,
    deleted              BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT driver_advance_request_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT driver_advance_request_kind_ck CHECK (kind IN ('TRIP', 'SALARY')),
    CONSTRAINT driver_advance_request_status_ck
        CHECK (status IN ('SUBMITTED', 'SENT_TO_FINANCE', 'APPROVED', 'PAID', 'REJECTED', 'CANCELLED')),
    CONSTRAINT driver_advance_request_channel_ck
        CHECK (channel IN ('DRIVER_WEB', 'DRIVER_PWA', 'OFFICE', 'PHONE')),
    CONSTRAINT driver_advance_request_reject_reason_ck
        CHECK (status <> 'REJECTED' OR reject_reason IS NOT NULL),
    CONSTRAINT driver_advance_request_paid_ck
        CHECK ((status = 'PAID') = (settlement_id IS NOT NULL))
);
CREATE UNIQUE INDEX driver_advance_request_no_uq ON driver_advance_request (request_no);
CREATE UNIQUE INDEX driver_advance_request_client_uq ON driver_advance_request (client_key)
    WHERE client_key IS NOT NULL;
CREATE UNIQUE INDEX driver_advance_request_settlement_uq ON driver_advance_request (settlement_id)
    WHERE settlement_id IS NOT NULL;
CREATE INDEX driver_advance_request_driver_idx ON driver_advance_request (driver_id, created_at);
CREATE INDEX driver_advance_request_status_idx ON driver_advance_request (status, created_at);

-- 2. Talep olay geçmişi (durum geçişleri)
CREATE TABLE driver_advance_request_event (
    id          UUID PRIMARY KEY,
    request_id  UUID         NOT NULL REFERENCES driver_advance_request (id),
    action      VARCHAR(20)  NOT NULL,
    from_status VARCHAR(20),
    to_status   VARCHAR(20)  NOT NULL,
    note        VARCHAR(500),
    user_id     UUID,
    created_by  VARCHAR(254) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(254) NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX driver_advance_request_event_request_idx ON driver_advance_request_event (request_id, created_at);

-- 3. Sürücüye basit ödeme (maaş resmi/elden, prim, harcırah) + aynı tutarda tahakkuk
CREATE TABLE driver_payment (
    id              UUID PRIMARY KEY,
    driver_id       UUID           NOT NULL REFERENCES driver (id),
    company_id      UUID           NOT NULL REFERENCES company (id),
    branch_id       UUID           NOT NULL,
    kind            VARCHAR(20)    NOT NULL,
    amount          NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    currency        CHAR(3)        NOT NULL,
    payment_date    DATE           NOT NULL,
    note            VARCHAR(500),
    status          VARCHAR(10)    NOT NULL,
    settlement_id   UUID REFERENCES settlement (id),
    client_key      VARCHAR(100),
    paid_by_user_id UUID,
    created_by      VARCHAR(254)   NOT NULL,
    created_at      TIMESTAMPTZ    NOT NULL,
    updated_by      VARCHAR(254)   NOT NULL,
    updated_at      TIMESTAMPTZ    NOT NULL,
    deleted         BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT driver_payment_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT driver_payment_kind_ck CHECK (kind IN ('SALARY_OFFICIAL', 'SALARY_CASH', 'BONUS', 'PER_DIEM')),
    CONSTRAINT driver_payment_status_ck CHECK (status IN ('POSTED', 'REVERSED'))
);
CREATE UNIQUE INDEX driver_payment_settlement_uq ON driver_payment (settlement_id) WHERE settlement_id IS NOT NULL;
CREATE UNIQUE INDEX driver_payment_client_uq ON driver_payment (client_key) WHERE client_key IS NOT NULL;
CREATE INDEX driver_payment_driver_idx ON driver_payment (driver_id, payment_date);

-- 4. Şirket ayarı: onaysız doğrudan avans ödemesi eşiği (boş = her doğrudan ödeme onay ister)
CREATE TABLE company_setting (
    company_id                UUID PRIMARY KEY REFERENCES company (id),
    driver_advance_auto_limit NUMERIC(19, 4) CHECK (driver_advance_auto_limit >= 0),
    driver_advance_currency   CHAR(3),
    created_by                VARCHAR(254)   NOT NULL,
    created_at                TIMESTAMPTZ    NOT NULL,
    updated_by                VARCHAR(254)   NOT NULL,
    updated_at                TIMESTAMPTZ    NOT NULL,
    deleted                   BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT company_setting_limit_currency_ck
        CHECK ((driver_advance_auto_limit IS NULL) = (driver_advance_currency IS NULL))
);
