-- DA-1 1.1 / 1.2 · Sefer değişiklik günlüğü (alan düzeyi, eski/yeni değer).
-- Sefer, yük kalemi ve etap değişiklikleri; AuditLog yerine geçmez (05 §1.11). Satırlar silinmez.

CREATE TABLE shipment_change_log (
    id          UUID PRIMARY KEY,
    shipment_id UUID         NOT NULL REFERENCES shipment (id),
    entity      VARCHAR(20)  NOT NULL,
    entity_id   UUID         NOT NULL,
    field       VARCHAR(60)  NOT NULL,
    old_value   VARCHAR(1000),
    new_value   VARCHAR(1000),
    reason      VARCHAR(500),
    created_by  VARCHAR(254) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(254) NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX shipment_change_log_shipment_idx ON shipment_change_log (shipment_id, created_at);
