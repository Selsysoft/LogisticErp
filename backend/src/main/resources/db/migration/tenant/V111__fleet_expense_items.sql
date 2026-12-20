-- Tanımlı araç masraf kalemleri (zimmetli ürün bayrağıyla).
CREATE TABLE fleet_expense_item (
    id              UUID PRIMARY KEY,
    name            VARCHAR(120) NOT NULL,
    expense_kind    VARCHAR(20)  NOT NULL DEFAULT 'EQUIPMENT',
    asset_tracked   BOOLEAN      NOT NULL DEFAULT FALSE,
    asset_category  VARCHAR(80),
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    deleted         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_by      VARCHAR(254) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    updated_by      VARCHAR(254) NOT NULL,
    updated_at      TIMESTAMPTZ  NOT NULL
);

CREATE UNIQUE INDEX fleet_expense_item_name_uq
    ON fleet_expense_item (lower(name))
    WHERE deleted = FALSE;

INSERT INTO fleet_expense_item
    (id, name, expense_kind, asset_tracked, asset_category, active, deleted,
     created_by, created_at, updated_by, updated_at)
VALUES
    (gen_random_uuid(), 'Yangın tüpü', 'EQUIPMENT', TRUE, 'Güvenlik ekipmanı', TRUE, FALSE, 'system', now(), 'system', now()),
    (gen_random_uuid(), 'Kar zinciri', 'EQUIPMENT', TRUE, 'Araç ekipmanı', TRUE, FALSE, 'system', now(), 'system', now()),
    (gen_random_uuid(), 'Kriko', 'EQUIPMENT', TRUE, 'Araç ekipmanı', TRUE, FALSE, 'system', now(), 'system', now()),
    (gen_random_uuid(), 'İlk yardım çantası', 'EQUIPMENT', TRUE, 'Güvenlik ekipmanı', TRUE, FALSE, 'system', now(), 'system', now()),
    (gen_random_uuid(), 'Takoz / Reflektör', 'EQUIPMENT', TRUE, 'Güvenlik ekipmanı', TRUE, FALSE, 'system', now(), 'system', now()),
    (gen_random_uuid(), 'Halat / Spanset', 'EQUIPMENT', TRUE, 'Araç ekipmanı', TRUE, FALSE, 'system', now(), 'system', now());
