-- DA-1 1.3 / 1.16 · Yük kaleminde fiş no ve kantar no, kantar brüt/dara ağırlığı.
-- weight_kg net ağırlıktır; sefer tonajı kalemlerin net ağırlığından hesaplanır (saklanmaz).

ALTER TABLE shipment_cargo
    ADD COLUMN receipt_no      VARCHAR(50),
    ADD COLUMN weighbridge_no  VARCHAR(50),
    ADD COLUMN gross_weight_kg NUMERIC(14, 3),
    ADD COLUMN tare_weight_kg  NUMERIC(14, 3),
    ADD CONSTRAINT shipment_cargo_weights_chk CHECK (
        (gross_weight_kg IS NULL OR gross_weight_kg >= 0)
        AND (tare_weight_kg IS NULL OR tare_weight_kg >= 0)
        AND (gross_weight_kg IS NULL OR tare_weight_kg IS NULL OR tare_weight_kg <= gross_weight_kg));
