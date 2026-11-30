-- D-27 (2026-11-30) · Performans puanı eşikleri firma ayarı olur (V85'te hesapta sabitti).
-- Tek satırlık ayar; varsayılanlar bugünkü sabitlerle aynıdır, mevcut puanlar değişmez:
-- 30 sefer = 100, uzun yol >= 500 km (ya da ülke değişimi), belge sorunu başına -25,
-- ceza/hasar olayı başına -20, araç 15 yaşında 0, yakıt tür ortalamasının %40 üstünde 0,
-- onarım 3 TL/km'de 0.

CREATE TABLE performance_score_threshold (
    id                    UUID PRIMARY KEY,
    trip_target           INTEGER       NOT NULL,
    long_haul_km          INTEGER       NOT NULL,
    document_penalty      INTEGER       NOT NULL,
    incident_penalty      INTEGER       NOT NULL,
    age_zero_years        INTEGER       NOT NULL,
    fuel_zero_percent     INTEGER       NOT NULL,
    repair_zero_tl_per_km NUMERIC(8, 2) NOT NULL,
    created_by            VARCHAR(254)  NOT NULL,
    created_at            TIMESTAMPTZ   NOT NULL,
    updated_by            VARCHAR(254)  NOT NULL,
    updated_at            TIMESTAMPTZ   NOT NULL,
    deleted               BOOLEAN       NOT NULL DEFAULT FALSE,
    CONSTRAINT performance_score_threshold_trip_ck CHECK (trip_target BETWEEN 1 AND 1000),
    CONSTRAINT performance_score_threshold_km_ck CHECK (long_haul_km BETWEEN 1 AND 20000),
    CONSTRAINT performance_score_threshold_document_ck CHECK (document_penalty BETWEEN 0 AND 100),
    CONSTRAINT performance_score_threshold_incident_ck CHECK (incident_penalty BETWEEN 0 AND 100),
    CONSTRAINT performance_score_threshold_age_ck CHECK (age_zero_years BETWEEN 1 AND 100),
    CONSTRAINT performance_score_threshold_fuel_ck CHECK (fuel_zero_percent BETWEEN 1 AND 500),
    CONSTRAINT performance_score_threshold_repair_ck
        CHECK (repair_zero_tl_per_km > 0 AND repair_zero_tl_per_km <= 1000)
);

-- Kiracı başına tek etkin satır.
CREATE UNIQUE INDEX performance_score_threshold_single_uq
    ON performance_score_threshold ((1)) WHERE deleted = false;

INSERT INTO performance_score_threshold (id, trip_target, long_haul_km, document_penalty,
    incident_penalty, age_zero_years, fuel_zero_percent, repair_zero_tl_per_km,
    created_by, created_at, updated_by, updated_at)
VALUES (gen_random_uuid(), 30, 500, 25, 20, 15, 40, 3, 'system', now(), 'system', now());
