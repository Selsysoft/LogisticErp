-- P9-B1 · Araç, sürücü ve tarife alan düzeyi değişiklik günlüğü (DA 1.9; 05 §1.11).
-- Sefer günlüğüyle (V49) aynı yapı: alan, eski/yeni değer, kim/ne zaman. Kişisel alanda
-- değer yazılmaz (sensitivity = PERSONAL); satırlar silinmez.

CREATE TABLE entity_change_log (
    id          UUID PRIMARY KEY,
    entity_type VARCHAR(20)  NOT NULL,
    entity_id   UUID         NOT NULL,
    field       VARCHAR(60)  NOT NULL,
    old_value   VARCHAR(1000),
    new_value   VARCHAR(1000),
    sensitivity VARCHAR(10)  NOT NULL DEFAULT 'NORMAL',
    created_by  VARCHAR(254) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_by  VARCHAR(254) NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX entity_change_log_entity_idx ON entity_change_log (entity_type, entity_id, created_at);

-- Güzergâh/mesafe satırı silinmez, pasife alınır (deleted = true); pasif satırın anahtarı
-- yeniden kullanılabilsin diye tekillik yalnız etkin satırlara uygulanır.
ALTER TABLE route_distance DROP CONSTRAINT route_distance_route_key_key;
CREATE UNIQUE INDEX route_distance_route_key_active_idx ON route_distance (route_key) WHERE NOT deleted;
