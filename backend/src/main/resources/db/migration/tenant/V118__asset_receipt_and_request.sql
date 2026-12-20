-- Şoför portalı F07 (sofor.md SFR-F07, §14): zimmet teslim alındı onayı ve şoförün iade/hasar/kayıp
-- talebi. Talep zimmeti değiştirmez; ofis onayı mevcut kapanış akışını (FleetAssetService.close)
-- çalıştırır. Kesinti onaydan önce şoföre gösterilir (QUOTED).

-- Teslim aldım: dosya olmadan kayıt oluşmaz (SFR-025 b).
ALTER TABLE fleet_asset_assignment
    ADD COLUMN driver_received_at      TIMESTAMPTZ,
    ADD COLUMN driver_received_file_id UUID REFERENCES stored_file (id),
    ADD CONSTRAINT fleet_asset_assignment_received_ck
        CHECK ((driver_received_at IS NULL) = (driver_received_file_id IS NULL));

CREATE TABLE fleet_asset_request (
    id                 UUID PRIMARY KEY,
    client_id          UUID          NOT NULL UNIQUE,
    assignment_id      UUID          NOT NULL REFERENCES fleet_asset_assignment (id),
    driver_id          UUID          NOT NULL REFERENCES driver (id),
    kind               VARCHAR(10)   NOT NULL,
    note               VARCHAR(500),
    file_id            UUID          REFERENCES stored_file (id),
    status             VARCHAR(10)   NOT NULL,
    deduction_amount   NUMERIC(19, 2),
    deduction_currency CHAR(3),
    charge_driver      BOOLEAN       NOT NULL DEFAULT FALSE,
    outcome            VARCHAR(10),
    decision_note      VARCHAR(500),
    created_at         TIMESTAMPTZ   NOT NULL,
    quoted_by          UUID,
    quoted_at          TIMESTAMPTZ,
    decided_by         UUID,
    decided_at         TIMESTAMPTZ,
    CONSTRAINT fleet_asset_request_kind_ck CHECK (kind IN ('RETURN', 'DAMAGE', 'LOSS')),
    CONSTRAINT fleet_asset_request_status_ck
        CHECK (status IN ('PENDING', 'QUOTED', 'APPROVED', 'REJECTED')),
    CONSTRAINT fleet_asset_request_outcome_ck
        CHECK (outcome IS NULL OR outcome IN ('RETURNED', 'LOST', 'SCRAPPED')),
    CONSTRAINT fleet_asset_request_deduction_ck
        CHECK ((deduction_amount IS NULL) = (deduction_currency IS NULL)
               AND (deduction_amount IS NULL OR deduction_amount > 0)
               AND (NOT charge_driver OR deduction_amount IS NOT NULL)),
    CONSTRAINT fleet_asset_request_quoted_ck
        CHECK (status <> 'QUOTED' OR quoted_at IS NOT NULL),
    CONSTRAINT fleet_asset_request_decided_ck
        CHECK ((status IN ('APPROVED', 'REJECTED')) = (decided_at IS NOT NULL)),
    CONSTRAINT fleet_asset_request_approved_ck
        CHECK ((status = 'APPROVED') = (outcome IS NOT NULL))
);
-- Zimmet başına tek açık talep.
CREATE UNIQUE INDEX fleet_asset_request_open_ux ON fleet_asset_request (assignment_id)
    WHERE status IN ('PENDING', 'QUOTED');
CREATE INDEX fleet_asset_request_driver_idx ON fleet_asset_request (driver_id, created_at DESC);
CREATE INDEX fleet_asset_request_status_idx ON fleet_asset_request (status, created_at);
