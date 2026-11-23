-- P7-B4 (7.8, 9.26) · Ceza ve hasar/kaza kaydı.
-- Olay (trafik cezası, HGS kaçak geçiş, kaza, hasar) bir araç masrafı üretir ve ona bağlanır
-- (vehicle_expense_id, tekil): finans etkisi yalnız masrafın yazımıdır (tedarikçi carisi, banka/kasa
-- ya da sürücü carisi); "sürücüye yaz" masraf payıdır (cost_share DRIVER, kaynak VEHICLE_EXPENSE).
-- Ayrı defter yolu yoktur; tutar masraftan kopyadır (gösterim ve süzgeç için), bakiye saklanmaz.
-- Silme yerine iptal: status REVERSED + reversed_on, masraf ters kayıtla kapanır.
-- Sürücü o tarihteki araç–sürücü eşlemesinden önerilir, değiştirilebilir (saklanan seçilendir).
-- İş yeri/şirket kayıtta (MX5 bileşik FK); belge stored_file(owner_type='FLEET_INCIDENT').

CREATE TABLE fleet_incident (
    id                 UUID PRIMARY KEY,
    company_id         UUID           NOT NULL,
    branch_id          UUID           NOT NULL,
    incident_type      VARCHAR(15)    NOT NULL,
    incident_date      DATE           NOT NULL,
    location           VARCHAR(200),
    vehicle_id         UUID           NOT NULL REFERENCES vehicle (id),
    driver_id          UUID REFERENCES driver (id),
    amount             NUMERIC(19, 4) NOT NULL,
    currency           CHAR(3)        NOT NULL,
    discount_deadline  DATE,
    paid               BOOLEAN        NOT NULL DEFAULT FALSE,
    paid_on            DATE,
    document_no        VARCHAR(50),
    description        VARCHAR(500),
    vehicle_expense_id UUID           NOT NULL REFERENCES vehicle_expense (id),
    status             VARCHAR(10)    NOT NULL DEFAULT 'ACTIVE',
    reversed_on        DATE,
    created_by         VARCHAR(254)   NOT NULL,
    created_at         TIMESTAMPTZ    NOT NULL,
    updated_by         VARCHAR(254)   NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL,
    deleted            BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT fleet_incident_branch_company_fk FOREIGN KEY (branch_id, company_id)
        REFERENCES branch (id, company_id),
    CONSTRAINT fleet_incident_type_ck
        CHECK (incident_type IN ('TRAFFIC_FINE', 'TOLL_EVASION', 'ACCIDENT', 'DAMAGE')),
    CONSTRAINT fleet_incident_amount_ck CHECK (amount > 0),
    CONSTRAINT fleet_incident_currency_ck CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT fleet_incident_deadline_ck
        CHECK (discount_deadline IS NULL OR discount_deadline >= incident_date),
    CONSTRAINT fleet_incident_paid_ck CHECK (paid OR paid_on IS NULL),
    CONSTRAINT fleet_incident_status_ck CHECK (status IN ('ACTIVE', 'REVERSED')),
    CONSTRAINT fleet_incident_reversed_ck CHECK ((status = 'REVERSED') = (reversed_on IS NOT NULL))
);
CREATE UNIQUE INDEX fleet_incident_expense_uq ON fleet_incident (vehicle_expense_id);
CREATE INDEX fleet_incident_branch_idx ON fleet_incident (branch_id, incident_date) WHERE deleted = FALSE;
CREATE INDEX fleet_incident_vehicle_idx ON fleet_incident (vehicle_id, incident_date) WHERE deleted = FALSE;
CREATE INDEX fleet_incident_driver_idx ON fleet_incident (driver_id, incident_date)
    WHERE driver_id IS NOT NULL AND deleted = FALSE;
-- Günlük özet: ödenmemiş, indirimli ödeme günü yaklaşan cezalar.
CREATE INDEX fleet_incident_discount_idx ON fleet_incident (discount_deadline)
    WHERE paid = FALSE AND status = 'ACTIVE' AND deleted = FALSE AND discount_deadline IS NOT NULL;
