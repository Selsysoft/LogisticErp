-- P3 Paket 17 K12 (14_SEFER_HESABI_KARSILASTIRMA §5.8) · "Sefer Hesabı" tur kartı, sabit gider
-- tanımları ve öz filo amortismanı (07 9.6).
--
-- Tur kaydı yalnız hesap girdisidir (depo litreleri, Seyir tüketimi, frigo, Webasto); para hareketi
-- yazmaz. Turun "ek hak ediş" satırları (sefer ücreti, yemek, karne, T1 …) yalnız tur hesabında
-- kullanılır: V78 harcırahı sefer + sürücü başına tektir (per_diem_active_uq), tur ise birden çok
-- satır ister. Yakıt açığının şoföre kesilmesi K9 driver_deduction ile yazılır (tek finans motoru);
-- tur, kesinti kaydının kimliğini tutar (tur başına tek kesinti, iptali ters kayıt).

CREATE SEQUENCE vehicle_tour_no_seq;

CREATE TABLE vehicle_tour (
    id                        UUID PRIMARY KEY,
    tour_no                   VARCHAR(20)    NOT NULL,
    company_id                UUID           NOT NULL REFERENCES company (id),
    branch_id                 UUID           NOT NULL,
    tractor_id                UUID           NOT NULL REFERENCES vehicle (id),
    trailer_id                UUID REFERENCES vehicle (id),
    driver_id                 UUID REFERENCES driver (id),
    start_date                DATE           NOT NULL,
    end_date                  DATE           NOT NULL,
    display_currency          CHAR(3)        NOT NULL DEFAULT 'USD',
    start_tank_liters         NUMERIC(12, 2),
    end_tank_liters           NUMERIC(12, 2),
    tank_price                NUMERIC(19, 6),
    tank_price_currency       CHAR(3),
    telemetry_liters          NUMERIC(12, 2),
    telemetry_km              NUMERIC(12, 2),
    reefer_hours              NUMERIC(10, 2),
    reefer_days               NUMERIC(10, 2),
    reefer_liters_per_unit    NUMERIC(10, 4),
    heater_liters             NUMERIC(12, 2),
    shortage_tolerance_liters NUMERIC(12, 2),
    status                    VARCHAR(10)    NOT NULL,
    note                      VARCHAR(1000),
    fuel_deduction_id         UUID REFERENCES driver_deduction (id),
    closed_at                 TIMESTAMPTZ,
    closed_by                 VARCHAR(254),
    version                   BIGINT         NOT NULL DEFAULT 0,
    created_by                VARCHAR(254)   NOT NULL,
    created_at                TIMESTAMPTZ    NOT NULL,
    updated_by                VARCHAR(254)   NOT NULL,
    updated_at                TIMESTAMPTZ    NOT NULL,
    deleted                   BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT vehicle_tour_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT vehicle_tour_id_company_uq UNIQUE (id, company_id),
    CONSTRAINT vehicle_tour_status_ck CHECK (status IN ('DRAFT', 'CLOSED')),
    CONSTRAINT vehicle_tour_dates_ck CHECK (end_date >= start_date),
    CONSTRAINT vehicle_tour_currency_ck CHECK (display_currency ~ '^[A-Z]{3}$'),
    CONSTRAINT vehicle_tour_tank_price_ck
        CHECK ((tank_price IS NULL) = (tank_price_currency IS NULL) AND (tank_price IS NULL OR tank_price > 0)),
    CONSTRAINT vehicle_tour_liters_ck CHECK (
        coalesce(start_tank_liters, 0) >= 0 AND coalesce(end_tank_liters, 0) >= 0
        AND coalesce(telemetry_liters, 0) >= 0 AND coalesce(telemetry_km, 0) >= 0
        AND coalesce(reefer_hours, 0) >= 0 AND coalesce(reefer_days, 0) >= 0
        AND coalesce(reefer_liters_per_unit, 0) >= 0 AND coalesce(heater_liters, 0) >= 0
        AND coalesce(shortage_tolerance_liters, 0) >= 0),
    CONSTRAINT vehicle_tour_trailer_ck CHECK (trailer_id IS NULL OR trailer_id <> tractor_id)
);
CREATE UNIQUE INDEX vehicle_tour_no_uq ON vehicle_tour (tour_no);
CREATE INDEX vehicle_tour_tractor_idx ON vehicle_tour (tractor_id, start_date) WHERE deleted = FALSE;
CREATE INDEX vehicle_tour_driver_idx ON vehicle_tour (driver_id, start_date) WHERE deleted = FALSE;
CREATE UNIQUE INDEX vehicle_tour_fuel_deduction_uq ON vehicle_tour (fuel_deduction_id)
    WHERE fuel_deduction_id IS NOT NULL;

-- Tur ↔ sefer: bir sefer en çok bir (silinmemiş) turda.
CREATE TABLE vehicle_tour_shipment (
    id          UUID PRIMARY KEY,
    tour_id     UUID         NOT NULL REFERENCES vehicle_tour (id),
    shipment_id UUID         NOT NULL REFERENCES shipment (id),
    created_by  VARCHAR(254) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(254) NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX vehicle_tour_shipment_uq ON vehicle_tour_shipment (shipment_id) WHERE deleted = FALSE;
CREATE INDEX vehicle_tour_shipment_tour_idx ON vehicle_tour_shipment (tour_id) WHERE deleted = FALSE;

-- Turun ek hak ediş satırları (para tablosu: şirket + bileşik FK, MX5). paid_by_company: şirketin
-- doğrudan ödediği kalem (ör. dönüş T1) maliyettir ama şoföre ödenecekten düşülür.
CREATE TABLE vehicle_tour_entitlement (
    id               UUID PRIMARY KEY,
    tour_id          UUID           NOT NULL,
    company_id       UUID           NOT NULL,
    kind             VARCHAR(10)    NOT NULL,
    amount           NUMERIC(19, 4) NOT NULL,
    currency         CHAR(3)        NOT NULL,
    entitlement_date DATE,
    paid_by_company  BOOLEAN        NOT NULL DEFAULT FALSE,
    note             VARCHAR(500),
    created_by       VARCHAR(254)   NOT NULL,
    created_at       TIMESTAMPTZ    NOT NULL,
    updated_by       VARCHAR(254)   NOT NULL,
    updated_at       TIMESTAMPTZ    NOT NULL,
    deleted          BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT vehicle_tour_entitlement_tour_fk
        FOREIGN KEY (tour_id, company_id) REFERENCES vehicle_tour (id, company_id),
    CONSTRAINT vehicle_tour_entitlement_kind_ck
        CHECK (kind IN ('TRIP_FEE', 'MEAL', 'CARNET', 'T1', 'OTHER')),
    CONSTRAINT vehicle_tour_entitlement_amount_ck CHECK (amount > 0),
    CONSTRAINT vehicle_tour_entitlement_currency_ck CHECK (currency ~ '^[A-Z]{3}$')
);
CREATE INDEX vehicle_tour_entitlement_tour_idx ON vehicle_tour_entitlement (tour_id) WHERE deleted = FALSE;

-- Sabit gider tanımı (14 §5.6, 07 9.6): araç, sürücü ya da kiracı geneli; tur/ay payı hesapta.
-- company_id boşsa tüm şirketlerde geçerlidir.
CREATE TABLE fixed_cost_definition (
    id         UUID PRIMARY KEY,
    scope      VARCHAR(10)    NOT NULL,
    vehicle_id UUID REFERENCES vehicle (id),
    driver_id  UUID REFERENCES driver (id),
    company_id UUID REFERENCES company (id),
    kind       VARCHAR(25)    NOT NULL,
    label      VARCHAR(150)   NOT NULL,
    amount     NUMERIC(19, 4) NOT NULL,
    currency   CHAR(3)        NOT NULL,
    period     VARCHAR(5)     NOT NULL,
    valid_from DATE           NOT NULL,
    valid_to   DATE,
    created_by VARCHAR(254)   NOT NULL,
    created_at TIMESTAMPTZ    NOT NULL,
    updated_by VARCHAR(254)   NOT NULL,
    updated_at TIMESTAMPTZ    NOT NULL,
    deleted    BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT fixed_cost_definition_scope_ck CHECK (
        (scope = 'VEHICLE' AND vehicle_id IS NOT NULL AND driver_id IS NULL)
        OR (scope = 'DRIVER' AND driver_id IS NOT NULL AND vehicle_id IS NULL)
        OR (scope = 'TENANT' AND vehicle_id IS NULL AND driver_id IS NULL)),
    CONSTRAINT fixed_cost_definition_kind_ck CHECK (kind IN
        ('INSURANCE_KASKO', 'DRIVER_INSURANCE', 'MAINTENANCE_SHARE', 'TOLL_TAX_INSPECTION',
         'DEPRECIATION', 'DRIVER_WAGE', 'OTHER')),
    CONSTRAINT fixed_cost_definition_period_ck CHECK (period IN ('YEAR', 'MONTH', 'TOUR')),
    CONSTRAINT fixed_cost_definition_amount_ck CHECK (amount > 0),
    CONSTRAINT fixed_cost_definition_currency_ck CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT fixed_cost_definition_valid_ck CHECK (valid_to IS NULL OR valid_to >= valid_from)
);
CREATE INDEX fixed_cost_definition_vehicle_idx ON fixed_cost_definition (vehicle_id) WHERE deleted = FALSE;
CREATE INDEX fixed_cost_definition_driver_idx ON fixed_cost_definition (driver_id) WHERE deleted = FALSE;

-- 9.6 amortisman: tanım yoksa aylık pay = alış bedeli ÷ 60 (alış tarihinden 60 ay boyunca).
ALTER TABLE vehicle
    ADD COLUMN purchase_price          NUMERIC(19, 4),
    ADD COLUMN purchase_price_currency CHAR(3),
    ADD COLUMN purchase_date           DATE,
    ADD CONSTRAINT vehicle_purchase_price_ck CHECK (
        (purchase_price IS NULL) = (purchase_price_currency IS NULL)
        AND (purchase_price IS NULL OR purchase_price > 0));
