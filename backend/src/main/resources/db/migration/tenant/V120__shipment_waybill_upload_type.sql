-- Şoför portalı F09 (sofor.md SFR-F09-001, A-8): şoföre gösterilen irsaliye yalnız sevkiyata dosya
-- olarak yüklenen irsaliyedir. Hazır yükleme türlerinde irsaliye olmadığından hazır "WAYBILL"
-- türü eklenir. Kiracıda aynı kodla tür varsa hazır sayılır; "İrsaliye" adı başka türde kullanılmışsa
-- ad çakışmasın diye "İrsaliye (yüklenen)" kullanılır.
UPDATE shipment_document_type SET builtin = TRUE WHERE code = 'WAYBILL' AND deleted = FALSE;

INSERT INTO shipment_document_type (id, code, name, builtin, created_by, created_at, updated_by, updated_at)
SELECT gen_random_uuid(),
       'WAYBILL',
       CASE
           WHEN EXISTS (SELECT 1 FROM shipment_document_type
                        WHERE deleted = FALSE AND lower(name) = lower('İrsaliye'))
               THEN 'İrsaliye (yüklenen)'
           ELSE 'İrsaliye'
           END,
       TRUE, 'system', now(), 'system', now()
WHERE NOT EXISTS (SELECT 1 FROM shipment_document_type WHERE code = 'WAYBILL' AND deleted = FALSE);
