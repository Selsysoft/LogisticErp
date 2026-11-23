-- P6-B8 (11.19) · Taşeron yakıt/nakit avansı etaba bağlanır.
-- CASH: para fondan çıkar; ödeme kaydı (settlement) cari BORÇ + fon ÇIKIŞ'ı bir kez yazar
-- (LedgerService/FundLedgerService, kaynak SETTLEMENT/id). FUEL: istasyondan taşerona yakıt; fon
-- hareketi yok, taşeron carisi BORÇ (kaynak SUBCONTRACT_ADVANCE/id), istasyon carisi ALACAK (kaynak
-- SUBCONTRACT_ADVANCE_STATION/id). Taşeron gideri (hakediş) cariye yazılınca etabın açık avansları
-- mahsup edilir (OFFSET, offset_cost_id); gider iptal edilirse avans yeniden açılır. Silme yok:
-- ters kayıt REVERSED. Saklı bakiye yok. İş yeri/şirket kayıtta (MX5 bileşik FK).

CREATE TABLE subcontract_advance (
    id                 UUID PRIMARY KEY,
    company_id         UUID           NOT NULL,
    branch_id          UUID           NOT NULL,
    shipment_id        UUID           NOT NULL REFERENCES shipment (id),
    leg_id             UUID           NOT NULL REFERENCES shipment_leg (id),
    carrier_account_id UUID           NOT NULL REFERENCES account (id),
    kind               VARCHAR(10)    NOT NULL,
    amount             NUMERIC(19, 4) NOT NULL,
    currency           CHAR(3)        NOT NULL,
    exchange_rate      NUMERIC(19, 6),
    fund_account_id    UUID REFERENCES fund_account (id),
    station_account_id UUID REFERENCES account (id),
    settlement_id      UUID REFERENCES settlement (id),
    advance_date       DATE           NOT NULL,
    description        VARCHAR(500),
    status             VARCHAR(10)    NOT NULL DEFAULT 'OPEN',
    offset_cost_id     UUID REFERENCES trip_cost (id),
    offset_on          DATE,
    reversed_on        DATE,
    reverse_reason     VARCHAR(500),
    idempotency_key    VARCHAR(100),
    created_by         VARCHAR(254)   NOT NULL,
    created_at         TIMESTAMPTZ    NOT NULL,
    updated_by         VARCHAR(254)   NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL,
    deleted            BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT subcontract_advance_branch_company_fk FOREIGN KEY (branch_id, company_id)
        REFERENCES branch (id, company_id),
    CONSTRAINT subcontract_advance_kind_ck CHECK (kind IN ('FUEL', 'CASH')),
    CONSTRAINT subcontract_advance_source_ck CHECK (
        (kind = 'CASH') = (fund_account_id IS NOT NULL)
        AND (kind = 'FUEL') = (station_account_id IS NOT NULL)),
    CONSTRAINT subcontract_advance_amount_ck CHECK (amount > 0),
    CONSTRAINT subcontract_advance_currency_ck CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT subcontract_advance_status_ck CHECK (status IN ('OPEN', 'OFFSET', 'REVERSED')),
    CONSTRAINT subcontract_advance_offset_ck CHECK (
        (status = 'OFFSET') = (offset_cost_id IS NOT NULL)),
    CONSTRAINT subcontract_advance_reversed_ck CHECK ((status = 'REVERSED') = (reversed_on IS NOT NULL))
);
CREATE INDEX subcontract_advance_leg_idx ON subcontract_advance (leg_id) WHERE deleted = FALSE;
CREATE INDEX subcontract_advance_shipment_open_idx ON subcontract_advance (shipment_id)
    WHERE status = 'OPEN' AND deleted = FALSE;
CREATE INDEX subcontract_advance_offset_idx ON subcontract_advance (offset_cost_id)
    WHERE offset_cost_id IS NOT NULL;
CREATE INDEX subcontract_advance_settlement_idx ON subcontract_advance (settlement_id)
    WHERE settlement_id IS NOT NULL;
CREATE UNIQUE INDEX subcontract_advance_idempotency_uq ON subcontract_advance (idempotency_key)
    WHERE idempotency_key IS NOT NULL;
