-- Toplantı kayıtları (2026-12-09/10): sınır yakıt cezası olay türü ve şoförün alıcıdan elden nakit tahsilatı.

ALTER TABLE fleet_incident DROP CONSTRAINT fleet_incident_type_ck;
ALTER TABLE fleet_incident
    ADD CONSTRAINT fleet_incident_type_ck CHECK (
        incident_type IN ('TRAFFIC_FINE', 'TOLL_EVASION', 'FUEL_FINE', 'ACCIDENT', 'DAMAGE'));

CREATE TABLE driver_cash_collection (
    id              UUID PRIMARY KEY,
    company_id      UUID NOT NULL REFERENCES company (id),
    branch_id       UUID NOT NULL,
    customer_id     UUID NOT NULL REFERENCES account (id),
    driver_id       UUID NOT NULL REFERENCES driver (id),
    shipment_id     UUID REFERENCES shipment (id),
    collection_date DATE NOT NULL,
    amount          NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    currency        CHAR(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    exchange_rate   NUMERIC(19, 6) NOT NULL CHECK (exchange_rate > 0),
    tl_amount       NUMERIC(19, 4) NOT NULL CHECK (tl_amount > 0),
    note            VARCHAR(500),
    status          VARCHAR(20) NOT NULL DEFAULT 'POSTED' CHECK (status IN ('POSTED', 'REVERSED')),
    reversed_on     DATE,
    reverse_reason  VARCHAR(500),
    idempotency_key VARCHAR(100),
    created_by      VARCHAR(254) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL,
    updated_by      VARCHAR(254) NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    deleted         BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT driver_cash_collection_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT driver_cash_collection_reversed_ck
        CHECK ((status = 'REVERSED') = (reversed_on IS NOT NULL))
);

CREATE UNIQUE INDEX driver_cash_collection_idempotency_uq
    ON driver_cash_collection (idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX driver_cash_collection_driver_idx
    ON driver_cash_collection (driver_id, collection_date DESC) WHERE deleted = FALSE;
CREATE INDEX driver_cash_collection_customer_idx
    ON driver_cash_collection (customer_id, collection_date DESC) WHERE deleted = FALSE;
CREATE INDEX driver_cash_collection_shipment_idx
    ON driver_cash_collection (shipment_id) WHERE shipment_id IS NOT NULL AND deleted = FALSE;
