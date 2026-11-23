-- P7-B5 (7.9, 7.14, 7.20) · Servis kaydı, parça/garanti, lastik ve arıza/duruş.
-- Servis kaydı bir araç masrafı üretir ve ona bağlanır (vehicle_expense_id, tekil): finans etkisi
-- yalnız masrafın yazımıdır (tedarikçi carisi, banka/kasa ya da sürücü carisi); ayrı defter yolu
-- yoktur, tutar masraftan kopyadır. Sonraki bakım km/tarihi masrafın planına da yazılır (mevcut
-- bakım hatırlatması). Silme yerine iptal: status REVERSED + reversed_on, masraf ters kayıtla kapanır.
-- Parça satırları servisin parçasıdır (garanti bitişi boşsa servis tarihi + 1 yıl, serviste).
-- Lastik alımı gider olarak kalır; lastik kaydı ve takma/sökme ayrı tutulur (km saklanmaz,
-- takma–sökme km'sinden hesaplanır). Bir lastik aynı anda tek araçta takılı olabilir.
-- Arıza/duruş: olay zamanından servisten çıkışa kadar araç müsait değildir.

CREATE TABLE maintenance_service (
    id                 UUID PRIMARY KEY,
    company_id         UUID           NOT NULL,
    branch_id          UUID           NOT NULL,
    vehicle_id         UUID           NOT NULL REFERENCES vehicle (id),
    service_type       VARCHAR(25)    NOT NULL,
    service_date       DATE           NOT NULL,
    odometer_km        NUMERIC(12, 1) NOT NULL,
    service_name       VARCHAR(150),
    amount             NUMERIC(19, 4) NOT NULL,
    currency           CHAR(3)        NOT NULL,
    next_due_km        NUMERIC(12, 1),
    next_due_date      DATE,
    description        VARCHAR(500),
    vehicle_expense_id UUID           NOT NULL REFERENCES vehicle_expense (id),
    status             VARCHAR(10)    NOT NULL DEFAULT 'ACTIVE',
    reversed_on        DATE,
    created_by         VARCHAR(254)   NOT NULL,
    created_at         TIMESTAMPTZ    NOT NULL,
    updated_by         VARCHAR(254)   NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL,
    deleted            BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT maintenance_service_branch_company_fk FOREIGN KEY (branch_id, company_id)
        REFERENCES branch (id, company_id),
    CONSTRAINT maintenance_service_type_ck CHECK (service_type IN
        ('PERIODIC_MAINTENANCE', 'REPAIR', 'TYRE_SERVICE', 'BODYWORK', 'OTHER')),
    CONSTRAINT maintenance_service_km_ck CHECK (odometer_km >= 0),
    CONSTRAINT maintenance_service_amount_ck CHECK (amount > 0),
    CONSTRAINT maintenance_service_currency_ck CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT maintenance_service_next_km_ck CHECK (next_due_km IS NULL OR next_due_km > odometer_km),
    CONSTRAINT maintenance_service_next_date_ck
        CHECK (next_due_date IS NULL OR next_due_date > service_date),
    CONSTRAINT maintenance_service_status_ck CHECK (status IN ('ACTIVE', 'REVERSED')),
    CONSTRAINT maintenance_service_reversed_ck
        CHECK ((status = 'REVERSED') = (reversed_on IS NOT NULL))
);
CREATE UNIQUE INDEX maintenance_service_expense_uq ON maintenance_service (vehicle_expense_id);
CREATE INDEX maintenance_service_vehicle_idx ON maintenance_service (vehicle_id, service_date)
    WHERE deleted = FALSE;
CREATE INDEX maintenance_service_branch_idx ON maintenance_service (branch_id, service_date)
    WHERE deleted = FALSE;

CREATE TABLE maintenance_service_part (
    service_id     UUID           NOT NULL REFERENCES maintenance_service (id),
    line_no        INTEGER        NOT NULL,
    name           VARCHAR(150)   NOT NULL,
    quantity       NUMERIC(12, 2) NOT NULL,
    unit_price     NUMERIC(19, 4) NOT NULL,
    warranty_until DATE           NOT NULL,
    PRIMARY KEY (service_id, line_no),
    CONSTRAINT maintenance_service_part_quantity_ck CHECK (quantity > 0),
    CONSTRAINT maintenance_service_part_price_ck CHECK (unit_price >= 0)
);

CREATE TABLE tyre (
    id                 UUID PRIMARY KEY,
    branch_id          UUID         NOT NULL REFERENCES branch (id),
    brand              VARCHAR(60)  NOT NULL,
    size               VARCHAR(30)  NOT NULL,
    serial_no          VARCHAR(50),
    quantity           INTEGER      NOT NULL DEFAULT 1,
    purchased_on       DATE,
    vehicle_expense_id UUID REFERENCES vehicle_expense (id),
    note               VARCHAR(300),
    created_by         VARCHAR(254) NOT NULL,
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_by         VARCHAR(254) NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL,
    deleted            BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT tyre_quantity_ck CHECK (quantity > 0)
);
CREATE UNIQUE INDEX tyre_serial_uq ON tyre (lower(serial_no))
    WHERE serial_no IS NOT NULL AND deleted = FALSE;
CREATE INDEX tyre_branch_idx ON tyre (branch_id) WHERE deleted = FALSE;

CREATE TABLE tyre_mount (
    id          UUID PRIMARY KEY,
    tyre_id     UUID           NOT NULL REFERENCES tyre (id),
    vehicle_id  UUID           NOT NULL REFERENCES vehicle (id),
    mounted_on  DATE           NOT NULL,
    mount_km    NUMERIC(12, 1) NOT NULL,
    position    VARCHAR(30),
    removed_on  DATE,
    remove_km   NUMERIC(12, 1),
    created_by  VARCHAR(254)   NOT NULL,
    created_at  TIMESTAMPTZ    NOT NULL,
    updated_by  VARCHAR(254)   NOT NULL,
    updated_at  TIMESTAMPTZ    NOT NULL,
    deleted     BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT tyre_mount_km_ck CHECK (mount_km >= 0),
    CONSTRAINT tyre_mount_removed_ck CHECK ((removed_on IS NULL) = (remove_km IS NULL)),
    CONSTRAINT tyre_mount_remove_km_ck CHECK (remove_km IS NULL OR remove_km >= mount_km),
    CONSTRAINT tyre_mount_remove_date_ck CHECK (removed_on IS NULL OR removed_on >= mounted_on)
);
-- Aynı lastik aynı anda tek araçta takılı olabilir.
CREATE UNIQUE INDEX tyre_mount_open_uq ON tyre_mount (tyre_id)
    WHERE removed_on IS NULL AND deleted = FALSE;
CREATE INDEX tyre_mount_vehicle_idx ON tyre_mount (vehicle_id, mounted_on) WHERE deleted = FALSE;

CREATE TABLE vehicle_breakdown (
    id              UUID PRIMARY KEY,
    branch_id       UUID         NOT NULL REFERENCES branch (id),
    vehicle_id      UUID         NOT NULL REFERENCES vehicle (id),
    breakdown_type  VARCHAR(15)  NOT NULL,
    occurred_at     TIMESTAMPTZ  NOT NULL,
    location_kind   VARCHAR(12)  NOT NULL,
    location        VARCHAR(200),
    service_in_at   TIMESTAMPTZ,
    service_out_at  TIMESTAMPTZ,
    shipment_id     UUID REFERENCES shipment (id),
    description     VARCHAR(500),
    created_by      VARCHAR(254) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_by      VARCHAR(254) NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL,
    deleted         BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT vehicle_breakdown_type_ck CHECK (breakdown_type IN
        ('ENGINE', 'ELECTRICAL', 'BRAKE', 'TYRE', 'TRANSMISSION', 'COOLING', 'ACCIDENT', 'OTHER')),
    CONSTRAINT vehicle_breakdown_location_ck CHECK (location_kind IN ('ON_ROAD', 'AT_FACILITY')),
    CONSTRAINT vehicle_breakdown_in_ck CHECK (service_in_at IS NULL OR service_in_at >= occurred_at),
    CONSTRAINT vehicle_breakdown_out_ck
        CHECK (service_out_at IS NULL OR service_out_at >= coalesce(service_in_at, occurred_at))
);
CREATE INDEX vehicle_breakdown_vehicle_idx ON vehicle_breakdown (vehicle_id, occurred_at)
    WHERE deleted = FALSE;
-- Müsaitlik ve araç durumu: süren duruşlar.
CREATE INDEX vehicle_breakdown_open_idx ON vehicle_breakdown (vehicle_id)
    WHERE service_out_at IS NULL AND deleted = FALSE;
