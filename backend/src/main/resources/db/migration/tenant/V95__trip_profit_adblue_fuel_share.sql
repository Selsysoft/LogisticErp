-- P3 Paket 16b (14_SEFER_HESABI_KARSILASTIRMA): sefer kârlılığı düzeltmeleri.
--
-- 1) AdBlue: vehicle_expense / trip_cost / driver_expense "kind" sütunlarında CHECK kısıtı yok
--    (VARCHAR(20), tür listesi uygulamada); yeni ADBLUE değeri için kısıt değişikliği gerekmez.
--    Kasadan/tedarikçiden ödenen araç masrafının gider kalemi sistem koduyla bulunur; ADBLUE kalemi
--    her kiracıda bulunmalı (V58 kalıbı: aynı adlı kullanıcı kalemi varsa ada kod eklenir).
INSERT INTO expense_item (id, expense_type_id, code, name, active, is_system,
                          created_by, created_at, updated_by, updated_at)
SELECT gen_random_uuid(), t.id, v.code,
       CASE WHEN EXISTS (SELECT 1 FROM expense_item e
                          WHERE e.deleted = FALSE AND lower(e.name) = lower(v.name))
            THEN v.name || ' (' || v.code || ')'
            ELSE v.name END,
       TRUE, TRUE, 'system', now(), 'system', now()
  FROM expense_type t
 CROSS JOIN (VALUES ('ADBLUE', 'AdBlue')) AS v(code, name)
 WHERE t.code = 'VEHICLE'
   AND NOT EXISTS (SELECT 1 FROM expense_item e WHERE e.deleted = FALSE AND e.code = v.code)
   AND NOT EXISTS (SELECT 1 FROM expense_item e
                    WHERE e.deleted = FALSE
                      AND lower(e.name) = lower(v.name || ' (' || v.code || ')'));

-- 2) Km oranlı yakıt payının sefer kârına alınması firma ayarıyla kapatılabilir (varsayılan açık).
ALTER TABLE fleet_settings
    ADD COLUMN fuel_allocation_to_trips BOOLEAN NOT NULL DEFAULT TRUE;
