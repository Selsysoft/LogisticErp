-- P6-B4 (DA-1 1.38) · Etap taşıma bilgileri (ZTO SalesTruck). Tümü isteğe bağlı.
-- Yeni kolon yalnız mevcutta karşılığı olmayanlar için: transit belge tipi (transit_document.kind),
-- gümrük müdürlüğü (customs_declaration.customs_office), çıkış kapısı (border_crossing.gate),
-- taşeron/plaka/dorse/şoför (shipment_leg.carrier_*), taşıma şekli (transport_mode) eklenmedi.
-- İkinci nakliye bedeli yalnız bilgidir: cariye/giderde satır oluşturmaz.
ALTER TABLE shipment_leg
    ADD COLUMN container_no            VARCHAR(30),
    ADD COLUMN container_type          VARCHAR(50),
    ADD COLUMN bill_of_lading_type     VARCHAR(50),
    ADD COLUMN insurance_type          VARCHAR(50),
    ADD COLUMN tracking_no             VARCHAR(100),
    ADD COLUMN tracking_company        VARCHAR(100),
    ADD COLUMN tracking_url            VARCHAR(500),
    ADD COLUMN batch_no                VARCHAR(50),
    ADD COLUMN delivery_no             VARCHAR(50),
    ADD COLUMN empty_weight_kg         NUMERIC(14, 3),
    ADD COLUMN empty_weighed_at        TIMESTAMPTZ,
    ADD COLUMN full_weight_kg          NUMERIC(14, 3),
    ADD COLUMN full_weighed_at         TIMESTAMPTZ,
    ADD COLUMN pallet_count            INTEGER,
    ADD COLUMN box_count               INTEGER,
    ADD COLUMN net_kg                  NUMERIC(14, 3),
    ADD COLUMN gross_kg                NUMERIC(14, 3),
    ADD COLUMN second_carrier_name     VARCHAR(200),
    ADD COLUMN second_carrier_amount   NUMERIC(19, 4),
    ADD COLUMN second_carrier_currency CHAR(3),
    ADD COLUMN vessel_departure_date   DATE,
    ADD CONSTRAINT shipment_leg_transport_weights_ck CHECK (
        (empty_weight_kg IS NULL OR empty_weight_kg >= 0)
        AND (full_weight_kg IS NULL OR full_weight_kg >= 0)
        AND (net_kg IS NULL OR net_kg >= 0)
        AND (gross_kg IS NULL OR gross_kg >= 0)
        AND (pallet_count IS NULL OR pallet_count >= 0)
        AND (box_count IS NULL OR box_count >= 0)),
    ADD CONSTRAINT shipment_leg_second_carrier_ck CHECK (
        (second_carrier_amount IS NULL OR second_carrier_amount >= 0)
        AND (second_carrier_amount IS NULL) = (second_carrier_currency IS NULL)),
    ADD CONSTRAINT shipment_leg_tracking_url_ck CHECK (
        tracking_url IS NULL OR tracking_url ~* '^https?://');

CREATE INDEX shipment_leg_transport_mode_idx ON shipment_leg (transport_mode) WHERE deleted = FALSE;
