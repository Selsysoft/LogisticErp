-- DA-2 2.2 · Km kaydı: araç kartından sayaç girişi ve geçmişi; etapta başlangıç/bitiş sayacı ve gerçekleşen km.
-- vehicle.odometer_km güncel değer olarak kalır (Vehicle.recordOdometer); geçmiş bu tabloda.
-- Km'nin geriye gitmemesi serviste (P2-A, 422). Mevcut veri taşınmaz (geçmiş yok).

CREATE TABLE vehicle_odometer_reading (
    id              UUID PRIMARY KEY,
    vehicle_id      UUID           NOT NULL REFERENCES vehicle (id),
    reading_date    DATE           NOT NULL,
    odometer_km     NUMERIC(12, 1) NOT NULL,
    source          VARCHAR(20)    NOT NULL,
    shipment_leg_id UUID REFERENCES shipment_leg (id),
    note            VARCHAR(300),
    created_by      VARCHAR(254)   NOT NULL,
    created_at      TIMESTAMPTZ    NOT NULL,
    updated_by      VARCHAR(254)   NOT NULL,
    updated_at      TIMESTAMPTZ    NOT NULL,
    deleted         BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT vehicle_odometer_reading_km_ck CHECK (odometer_km >= 0),
    CONSTRAINT vehicle_odometer_reading_source_ck
        CHECK (source IN ('MANUAL', 'LEG_START', 'LEG_END', 'EXPENSE', 'IMPORT', 'PROVIDER'))
);
CREATE INDEX vehicle_odometer_reading_vehicle_idx
    ON vehicle_odometer_reading (vehicle_id, reading_date, created_at) WHERE deleted = FALSE;
CREATE INDEX vehicle_odometer_reading_leg_idx
    ON vehicle_odometer_reading (shipment_leg_id) WHERE shipment_leg_id IS NOT NULL;

ALTER TABLE shipment_leg
    ADD COLUMN start_odometer NUMERIC(12, 1),
    ADD COLUMN end_odometer   NUMERIC(12, 1),
    ADD COLUMN actual_km      NUMERIC(12, 1),
    ADD CONSTRAINT shipment_leg_odometer_ck CHECK (
        (start_odometer IS NULL OR start_odometer >= 0)
        AND (end_odometer IS NULL OR end_odometer >= 0)
        AND (start_odometer IS NULL OR end_odometer IS NULL OR end_odometer >= start_odometer)
        AND (actual_km IS NULL OR actual_km >= 0));
