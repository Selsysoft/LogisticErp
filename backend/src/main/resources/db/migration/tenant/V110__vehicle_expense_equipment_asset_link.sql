-- Araç masrafı kalemlerinin genişletilmesi (yedek parça, muayene/vize, sarf malzeme, demirbaş/ekipman)
-- ve araç gideri ile demirbaş/zimmet kaydının tek işlemde bağlanması.

ALTER TABLE vehicle_expense
    ADD COLUMN fleet_asset_id UUID REFERENCES fleet_asset(id),
    ADD COLUMN fleet_asset_assignment_id UUID REFERENCES fleet_asset_assignment(id);

CREATE INDEX vehicle_expense_asset_idx
    ON vehicle_expense (fleet_asset_id)
    WHERE fleet_asset_id IS NOT NULL;

INSERT INTO expense_item (id, expense_type_id, code, name, active, is_system,
                          created_by, created_at, updated_by, updated_at)
SELECT gen_random_uuid(), t.id, v.code,
       CASE WHEN EXISTS (SELECT 1 FROM expense_item e
                          WHERE e.deleted = FALSE AND lower(e.name) = lower(v.name))
            THEN v.name || ' (' || v.code || ')'
            ELSE v.name END,
       TRUE, TRUE, 'system', now(), 'system', now()
  FROM expense_type t
 CROSS JOIN (VALUES
       ('SPARE_PART', 'Yedek parça'),
       ('INSPECTION', 'Muayene / Vize'),
       ('CONSUMABLE', 'Sarf malzeme'),
       ('EQUIPMENT', 'Demirbaş / Ekipman')) AS v(code, name)
 WHERE t.code = 'VEHICLE'
   AND NOT EXISTS (SELECT 1 FROM expense_item e WHERE e.deleted = FALSE AND e.code = v.code)
   AND NOT EXISTS (SELECT 1 FROM expense_item e
                    WHERE e.deleted = FALSE
                      AND lower(e.name) = lower(v.name || ' (' || v.code || ')'));
