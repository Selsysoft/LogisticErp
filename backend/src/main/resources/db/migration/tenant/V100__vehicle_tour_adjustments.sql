-- P3 Paket 17 K12b (14_SEFER_HESABI_KARSILASTIRMA §6–7) · tur kartı uyarlaması.
--
-- 1) Yakıt açığı elle: litre, birim fiyat ve fiyatın para birimi (müşteri açığı ölçülen depo ve
--    takip verisinden kendisi belirler; sistemin hesapladığı açık öneri olarak yanında kalır).
-- 2) Tur kapanışında anlık görüntü: kapanıştaki net ve sabit paylar saklanır; kapalı tur sonradan
--    değişen sabit gider tanımından etkilenmez. Yeniden açınca silinir.
-- 3) Sabit gider dağıtım ayarı: TOUR_MONTHLY (her tura bir aylık pay, varsayılan) ya da
--    DAILY_PRORATA (yıllık ÷ 365 × tur günü; önceki turla arası rest_gap_days'ten kısaysa dinlenme
--    günleri tura eklenir).

ALTER TABLE vehicle_tour
    ADD COLUMN shortage_liters_manual  NUMERIC(12, 2),
    ADD COLUMN shortage_price_manual   NUMERIC(19, 6),
    ADD COLUMN shortage_price_currency CHAR(3),
    ADD COLUMN closed_net              NUMERIC(19, 4),
    ADD COLUMN closed_currency         CHAR(3),
    ADD CONSTRAINT vehicle_tour_shortage_manual_ck CHECK (
        coalesce(shortage_liters_manual, 0) >= 0
        AND (shortage_price_manual IS NULL) = (shortage_price_currency IS NULL)
        AND (shortage_price_manual IS NULL OR shortage_price_manual > 0)
        AND (shortage_price_currency IS NULL OR shortage_price_currency ~ '^[A-Z]{3}$')),
    ADD CONSTRAINT vehicle_tour_closed_net_ck CHECK (
        (closed_net IS NULL) = (closed_currency IS NULL)
        AND (closed_currency IS NULL OR closed_currency ~ '^[A-Z]{3}$'));

-- Aynı çekicide çakışan tur denetimi (servis; danışma kilidiyle) için.
CREATE INDEX vehicle_tour_tractor_end_idx ON vehicle_tour (tractor_id, end_date) WHERE deleted = FALSE;

-- Kapanış anlık görüntüsü: turun sabit payları (görüntü para biriminde). Para tablosu: şirket +
-- bileşik FK (MX5). definition_id boşsa varsayılan amortisman (alış ÷ 60). scope/vehicle_id/
-- driver_id tanım silinse de araç-ay mutabakatının payı ayırabilmesi içindir.
CREATE TABLE vehicle_tour_fixed_share (
    id                UUID PRIMARY KEY,
    tour_id           UUID           NOT NULL,
    company_id        UUID           NOT NULL,
    line_no           INTEGER        NOT NULL,
    definition_id    UUID REFERENCES fixed_cost_definition (id),
    scope             VARCHAR(10)    NOT NULL,
    vehicle_id        UUID REFERENCES vehicle (id),
    driver_id         UUID REFERENCES driver (id),
    kind              VARCHAR(25)    NOT NULL,
    label             VARCHAR(200)   NOT NULL,
    period            VARCHAR(5)     NOT NULL,
    original_amount   NUMERIC(19, 4) NOT NULL,
    original_currency CHAR(3)        NOT NULL,
    amount            NUMERIC(19, 4),
    currency          CHAR(3)        NOT NULL,
    days              INTEGER,
    created_by        VARCHAR(254)   NOT NULL,
    created_at        TIMESTAMPTZ    NOT NULL,
    updated_by        VARCHAR(254)   NOT NULL,
    updated_at        TIMESTAMPTZ    NOT NULL,
    deleted           BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT vehicle_tour_fixed_share_tour_fk
        FOREIGN KEY (tour_id, company_id) REFERENCES vehicle_tour (id, company_id),
    CONSTRAINT vehicle_tour_fixed_share_scope_ck CHECK (scope IN ('VEHICLE', 'DRIVER', 'TENANT')),
    CONSTRAINT vehicle_tour_fixed_share_period_ck CHECK (period IN ('YEAR', 'MONTH', 'TOUR')),
    CONSTRAINT vehicle_tour_fixed_share_currency_ck
        CHECK (currency ~ '^[A-Z]{3}$' AND original_currency ~ '^[A-Z]{3}$'),
    CONSTRAINT vehicle_tour_fixed_share_days_ck CHECK (days IS NULL OR days >= 0)
);
CREATE INDEX vehicle_tour_fixed_share_tour_idx ON vehicle_tour_fixed_share (tour_id) WHERE deleted = FALSE;

ALTER TABLE fleet_settings
    ADD COLUMN fixed_cost_allocation VARCHAR(15) NOT NULL DEFAULT 'TOUR_MONTHLY',
    ADD COLUMN rest_gap_days         INTEGER     NOT NULL DEFAULT 5,
    ADD CONSTRAINT fleet_settings_fixed_cost_allocation_ck
        CHECK (fixed_cost_allocation IN ('TOUR_MONTHLY', 'DAILY_PRORATA')),
    ADD CONSTRAINT fleet_settings_rest_gap_days_ck CHECK (rest_gap_days BETWEEN 0 AND 60);
