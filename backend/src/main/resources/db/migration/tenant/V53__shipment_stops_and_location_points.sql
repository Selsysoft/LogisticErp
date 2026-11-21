-- P4-B2a · DA-1 1.17 sefer durakları, 1.18 yükleme/teslim noktası kartı.
-- Nokta kartı: branch_id boşsa tüm iş yerlerinde geçerlidir (LIMITED kullanıcı görür, değiştiremez).
-- Durak etaptan bağımsızdır; seçilen noktanın bilgileri durağa kopyalanır (nokta sonra değişse ya da
-- silinse de sefer belgesi aynı kalır). Durak varsa seferin çıkış/varışı duraklardan türetilir.

CREATE TABLE location_point (
    id            UUID PRIMARY KEY,
    name          VARCHAR(200)  NOT NULL,
    address       VARCHAR(500),
    city          VARCHAR(100),
    district      VARCHAR(100),
    latitude      NUMERIC(9, 6)
        CONSTRAINT location_point_latitude_chk CHECK (latitude BETWEEN -90 AND 90),
    longitude     NUMERIC(9, 6)
        CONSTRAINT location_point_longitude_chk CHECK (longitude BETWEEN -180 AND 180),
    account_id    UUID REFERENCES account (id),
    contact_name  VARCHAR(200),
    contact_phone VARCHAR(50),
    branch_id     UUID REFERENCES branch (id),
    active        BOOLEAN       NOT NULL DEFAULT TRUE,
    created_by    VARCHAR(254)  NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL,
    updated_by    VARCHAR(254)  NOT NULL,
    updated_at    TIMESTAMPTZ   NOT NULL,
    deleted       BOOLEAN       NOT NULL DEFAULT FALSE,
    CONSTRAINT location_point_coordinates_chk CHECK ((latitude IS NULL) = (longitude IS NULL))
);
CREATE INDEX location_point_branch_idx ON location_point (branch_id) WHERE deleted = FALSE;
CREATE INDEX location_point_account_idx ON location_point (account_id) WHERE deleted = FALSE;

CREATE TABLE shipment_stop (
    id                UUID PRIMARY KEY,
    shipment_id       UUID          NOT NULL REFERENCES shipment (id),
    sequence_no       INTEGER       NOT NULL CONSTRAINT shipment_stop_sequence_chk CHECK (sequence_no > 0),
    kind              VARCHAR(20)   NOT NULL
        CONSTRAINT shipment_stop_kind_chk CHECK (kind IN ('PICKUP', 'DELIVERY')),
    status            VARCHAR(20)   NOT NULL DEFAULT 'PENDING'
        CONSTRAINT shipment_stop_status_chk
            CHECK (status IN ('PENDING', 'ARRIVED', 'COMPLETED', 'SKIPPED')),
    location_point_id UUID REFERENCES location_point (id),
    account_id        UUID REFERENCES account (id),
    name              VARCHAR(200)  NOT NULL,
    address           VARCHAR(500),
    city              VARCHAR(100),
    district          VARCHAR(100),
    latitude          NUMERIC(9, 6)
        CONSTRAINT shipment_stop_latitude_chk CHECK (latitude BETWEEN -90 AND 90),
    longitude         NUMERIC(9, 6)
        CONSTRAINT shipment_stop_longitude_chk CHECK (longitude BETWEEN -180 AND 180),
    contact_name      VARCHAR(200),
    contact_phone     VARCHAR(50),
    planned_at        TIMESTAMPTZ,
    arrived_at        TIMESTAMPTZ,
    completed_at      TIMESTAMPTZ,
    notes             VARCHAR(1000),
    created_by        VARCHAR(254)  NOT NULL,
    created_at        TIMESTAMPTZ   NOT NULL,
    updated_by        VARCHAR(254)  NOT NULL,
    updated_at        TIMESTAMPTZ   NOT NULL,
    deleted           BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE INDEX shipment_stop_shipment_idx ON shipment_stop (shipment_id, sequence_no) WHERE deleted = FALSE;
CREATE INDEX shipment_stop_point_idx ON shipment_stop (location_point_id);

-- Durakta alınan/teslim edilen yük kalemleri (shipment_cargo bağı).
CREATE TABLE shipment_stop_cargo (
    stop_id  UUID NOT NULL REFERENCES shipment_stop (id),
    cargo_id UUID NOT NULL REFERENCES shipment_cargo (id),
    PRIMARY KEY (stop_id, cargo_id)
);
CREATE INDEX shipment_stop_cargo_cargo_idx ON shipment_stop_cargo (cargo_id);
