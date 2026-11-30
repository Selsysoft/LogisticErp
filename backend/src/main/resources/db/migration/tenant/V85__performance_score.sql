-- P10-B6 (4.4, 4.5, 4.6, 4.8, R.40) · Sürücü ve araç performans puanı (0–100).
-- Araç kartında elle fiziki durum değerlendirmesi (1–5) ve tarihi; bileşen ağırlıkları firma ayarı
-- (varsayılanlar aşağıda); hesaplanan puan her gece ve elle "yeniden hesapla" ile yenilenen türetilmiş
-- bir özettir (para/yasal belge değildir; dökümü her istekte canlı hesaplanır).

ALTER TABLE vehicle ADD COLUMN condition_rating SMALLINT;
ALTER TABLE vehicle ADD COLUMN condition_rated_on DATE;
ALTER TABLE vehicle ADD CONSTRAINT vehicle_condition_rating_ck
    CHECK (condition_rating IS NULL OR condition_rating BETWEEN 1 AND 5);
ALTER TABLE vehicle ADD CONSTRAINT vehicle_condition_pair_ck
    CHECK ((condition_rating IS NULL) = (condition_rated_on IS NULL));

CREATE TABLE performance_score_weight (
    id         UUID PRIMARY KEY,
    component  VARCHAR(30)  NOT NULL,
    weight     INTEGER      NOT NULL,
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    deleted    BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT performance_score_weight_component_uq UNIQUE (component),
    CONSTRAINT performance_score_weight_range_ck CHECK (weight BETWEEN 0 AND 100),
    CONSTRAINT performance_score_weight_component_ck CHECK (component IN (
        'ON_TIME', 'TRIP_COUNT', 'LONG_HAUL', 'EXPENSE_REJECTION', 'DRIVER_DOCUMENTS', 'INCIDENTS',
        'AGE', 'CONDITION', 'FUEL_DEVIATION', 'REPAIR_COST', 'VEHICLE_DOCUMENTS'))
);

INSERT INTO performance_score_weight (id, component, weight, created_by, created_at, updated_by, updated_at)
SELECT gen_random_uuid(), c.component, c.weight, 'system', now(), 'system', now()
FROM (VALUES ('ON_TIME', 30), ('TRIP_COUNT', 10), ('LONG_HAUL', 10), ('EXPENSE_REJECTION', 15),
             ('DRIVER_DOCUMENTS', 15), ('INCIDENTS', 20),
             ('AGE', 20), ('CONDITION', 25), ('FUEL_DEVIATION', 20), ('REPAIR_COST', 20),
             ('VEHICLE_DOCUMENTS', 15)) AS c (component, weight);

CREATE TABLE performance_score (
    id          UUID PRIMARY KEY,
    subject_type VARCHAR(10) NOT NULL,
    subject_id  UUID         NOT NULL,
    score       NUMERIC(5, 1),
    computed_at TIMESTAMPTZ  NOT NULL,
    created_by  VARCHAR(254) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(254) NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT performance_score_subject_uq UNIQUE (subject_type, subject_id),
    CONSTRAINT performance_score_subject_ck CHECK (subject_type IN ('DRIVER', 'VEHICLE')),
    CONSTRAINT performance_score_range_ck CHECK (score IS NULL OR score BETWEEN 0 AND 100)
);
