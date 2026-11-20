-- DA-2 2.1 · Kalıcı araç–sürücü ve çekici–dorse eşlemesi (geçerlilik tarihli, geçmiş saklı).
-- valid_to NULL = güncel eşleme. Aynı araçta / çekicide / dorsede tek güncel kayıt kısmi tekil dizinle;
-- kapalı aralıkların çakışması serviste (P2-A) reddedilir. Silme yok: deleted = true.

CREATE TABLE vehicle_driver_assignment (
    id         UUID PRIMARY KEY,
    vehicle_id UUID         NOT NULL REFERENCES vehicle (id),
    driver_id  UUID         NOT NULL REFERENCES driver (id),
    valid_from DATE         NOT NULL,
    valid_to   DATE,
    note       VARCHAR(300),
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    deleted    BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT vehicle_driver_assignment_range_ck CHECK (valid_to IS NULL OR valid_to >= valid_from)
);
CREATE UNIQUE INDEX vehicle_driver_assignment_current_uq
    ON vehicle_driver_assignment (vehicle_id) WHERE valid_to IS NULL AND deleted = FALSE;
CREATE INDEX vehicle_driver_assignment_vehicle_idx
    ON vehicle_driver_assignment (vehicle_id, valid_from) WHERE deleted = FALSE;
CREATE INDEX vehicle_driver_assignment_driver_idx
    ON vehicle_driver_assignment (driver_id, valid_from) WHERE deleted = FALSE;

CREATE TABLE tractor_trailer_assignment (
    id         UUID PRIMARY KEY,
    tractor_id UUID         NOT NULL REFERENCES vehicle (id),
    trailer_id UUID         NOT NULL REFERENCES vehicle (id),
    valid_from DATE         NOT NULL,
    valid_to   DATE,
    note       VARCHAR(300),
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    deleted    BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT tractor_trailer_assignment_range_ck CHECK (valid_to IS NULL OR valid_to >= valid_from),
    CONSTRAINT tractor_trailer_assignment_distinct_ck CHECK (tractor_id <> trailer_id)
);
-- Bir dorse aynı anda tek çekiciye bağlıdır; bir çekici aynı anda tek dorse çeker.
CREATE UNIQUE INDEX tractor_trailer_assignment_tractor_current_uq
    ON tractor_trailer_assignment (tractor_id) WHERE valid_to IS NULL AND deleted = FALSE;
CREATE UNIQUE INDEX tractor_trailer_assignment_trailer_current_uq
    ON tractor_trailer_assignment (trailer_id) WHERE valid_to IS NULL AND deleted = FALSE;
CREATE INDEX tractor_trailer_assignment_tractor_idx
    ON tractor_trailer_assignment (tractor_id, valid_from) WHERE deleted = FALSE;
CREATE INDEX tractor_trailer_assignment_trailer_idx
    ON tractor_trailer_assignment (trailer_id, valid_from) WHERE deleted = FALSE;
