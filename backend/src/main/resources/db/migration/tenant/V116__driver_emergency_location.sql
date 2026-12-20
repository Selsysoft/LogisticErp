-- Şoför portalı F05 (sofor.md SFR-040…042, §16): tek seferlik acil konum. Sürekli takip değildir.
-- Kayıt silinmez (saklama süresi kararı açık: sofor.md A-1). Sohbette acil satırı message_id'dir.
CREATE TABLE driver_emergency_location (
    id          UUID PRIMARY KEY,
    driver_id   UUID          NOT NULL REFERENCES driver (id),
    shipment_id UUID          REFERENCES shipment (id),
    latitude    NUMERIC(9, 6) NOT NULL,
    longitude   NUMERIC(9, 6) NOT NULL,
    accuracy_m  NUMERIC(10, 1),
    device_at   TIMESTAMPTZ   NOT NULL,
    server_at   TIMESTAMPTZ   NOT NULL,
    label       VARCHAR(20)   NOT NULL,
    note        VARCHAR(500),
    message_id  UUID          REFERENCES driver_message (id),
    client_id   UUID          NOT NULL UNIQUE,
    CONSTRAINT driver_emergency_label_ck CHECK (label IN ('NORMAL', 'APPROXIMATE', 'DELAYED'))
);
CREATE INDEX driver_emergency_driver_idx ON driver_emergency_location (driver_id, server_at DESC);
