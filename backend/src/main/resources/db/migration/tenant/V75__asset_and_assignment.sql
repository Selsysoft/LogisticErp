-- P7-B7 (8.1, 8.2, 8.3) · Demirbaş ve zimmet.
-- Demirbaş kartı ya seri numaralı tek kalemdir (serial_no, quantity en çok 1) ya da adetli stoktur
-- (quantity). quantity elde + zimmette olan toplam stoktur; kayıp ve hurda kapanışı zimmetin adedini
-- stoktan düşer, iade düşmez (eldeki adet sorguda türetilir: quantity - etkin zimmet adetleri).
-- Zimmet araca/dorseye (vehicle_id, sürücü isteğe bağlı) ya da sürücüye (driver_id) verilir.
-- Kapanış: RETURNED / LOST / SCRAPPED + tarih + açıklama; belge/görsel
-- stored_file(owner_type='ASSET_ASSIGNMENT'). Kayıt silinmez: demirbaş PASSIVE olur, zimmet kapanır.
-- Finans yazımı yoktur (değer yalnız bilgi). Şirket/iş yeri kayıtta (MX5 bileşik FK); zimmet
-- demirbaşın şirketine bileşik FK ile bağlıdır.

CREATE TABLE fleet_asset (
    id           UUID PRIMARY KEY,
    company_id   UUID           NOT NULL,
    branch_id    UUID           NOT NULL,
    code         VARCHAR(50),
    name         VARCHAR(200)   NOT NULL,
    category     VARCHAR(100)   NOT NULL,
    serial_no    VARCHAR(100),
    quantity     INTEGER        NOT NULL,
    value_amount NUMERIC(19, 4),
    currency     CHAR(3),
    end_date     DATE,
    notes        VARCHAR(500),
    status       VARCHAR(10)    NOT NULL DEFAULT 'ACTIVE',
    created_by   VARCHAR(254)   NOT NULL,
    created_at   TIMESTAMPTZ    NOT NULL,
    updated_by   VARCHAR(254)   NOT NULL,
    updated_at   TIMESTAMPTZ    NOT NULL,
    deleted      BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT fleet_asset_id_company_uq UNIQUE (id, company_id),
    CONSTRAINT fleet_asset_branch_company_fk FOREIGN KEY (branch_id, company_id)
        REFERENCES branch (id, company_id),
    CONSTRAINT fleet_asset_quantity_ck CHECK (quantity >= 0),
    CONSTRAINT fleet_asset_serial_ck CHECK (serial_no IS NULL OR quantity <= 1),
    CONSTRAINT fleet_asset_value_ck
        CHECK ((value_amount IS NULL) = (currency IS NULL) AND (value_amount IS NULL OR value_amount >= 0)),
    CONSTRAINT fleet_asset_currency_ck CHECK (currency IS NULL OR currency ~ '^[A-Z]{3}$'),
    CONSTRAINT fleet_asset_status_ck CHECK (status IN ('ACTIVE', 'PASSIVE'))
);
CREATE UNIQUE INDEX fleet_asset_serial_uq ON fleet_asset (lower(serial_no))
    WHERE serial_no IS NOT NULL AND deleted = FALSE;
CREATE INDEX fleet_asset_branch_idx ON fleet_asset (branch_id) WHERE deleted = FALSE;

CREATE TABLE fleet_asset_assignment (
    id           UUID PRIMARY KEY,
    company_id   UUID         NOT NULL,
    branch_id    UUID         NOT NULL,
    asset_id     UUID         NOT NULL,
    vehicle_id   UUID REFERENCES vehicle (id),
    driver_id    UUID REFERENCES driver (id),
    quantity     INTEGER      NOT NULL,
    assigned_on  DATE         NOT NULL,
    notes        VARCHAR(500),
    status       VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE',
    closed_on    DATE,
    closure_note VARCHAR(500),
    created_by   VARCHAR(254) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_by   VARCHAR(254) NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    deleted      BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT fleet_asset_assignment_asset_fk FOREIGN KEY (asset_id, company_id)
        REFERENCES fleet_asset (id, company_id),
    CONSTRAINT fleet_asset_assignment_branch_company_fk FOREIGN KEY (branch_id, company_id)
        REFERENCES branch (id, company_id),
    CONSTRAINT fleet_asset_assignment_target_ck CHECK (vehicle_id IS NOT NULL OR driver_id IS NOT NULL),
    CONSTRAINT fleet_asset_assignment_quantity_ck CHECK (quantity > 0),
    CONSTRAINT fleet_asset_assignment_status_ck
        CHECK (status IN ('ACTIVE', 'RETURNED', 'LOST', 'SCRAPPED')),
    CONSTRAINT fleet_asset_assignment_closed_ck CHECK ((status = 'ACTIVE') = (closed_on IS NULL)),
    CONSTRAINT fleet_asset_assignment_dates_ck CHECK (closed_on IS NULL OR closed_on >= assigned_on)
);
CREATE INDEX fleet_asset_assignment_asset_idx ON fleet_asset_assignment (asset_id)
    WHERE status = 'ACTIVE' AND deleted = FALSE;
CREATE INDEX fleet_asset_assignment_vehicle_idx ON fleet_asset_assignment (vehicle_id, assigned_on)
    WHERE vehicle_id IS NOT NULL AND deleted = FALSE;
CREATE INDEX fleet_asset_assignment_driver_idx ON fleet_asset_assignment (driver_id, assigned_on)
    WHERE driver_id IS NOT NULL AND deleted = FALSE;
CREATE INDEX fleet_asset_assignment_branch_idx ON fleet_asset_assignment (branch_id) WHERE deleted = FALSE;
