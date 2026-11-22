-- P4b-B3 · Masraf girişi: araç + sürücü + sefer tek kayıtta; sefersiz/ofisten sürücü masrafı;
-- fiş no ile mükerrer denetimi.
-- vehicle_expense.paid_by: SUPPLIER (tedarikçi carisine ALACAK), FUND (banka/kasadan ödeme),
-- DRIVER (sürücü EMPLOYEE carisine ALACAK, kasa hareketi yok). Sefer bağı trip_cost'ta kalır.
-- driver_expense: sefer isteğe bağlı; iş yeri ve şirket kayıtta (bileşik FK, MX5) — sefersiz
-- masrafın kapsamı ve mükerrer fiş denetimi buradan; kanal sürücünün mü ofisin mi girdiğini söyler.

ALTER TABLE vehicle_expense
    ADD COLUMN driver_id  UUID REFERENCES driver (id),
    ADD COLUMN receipt_no VARCHAR(50),
    ADD COLUMN paid_by    VARCHAR(10),
    ADD COLUMN vat_rate   NUMERIC(5, 2)
        CONSTRAINT vehicle_expense_vat_rate_ck CHECK (vat_rate >= 0 AND vat_rate <= 100),
    ADD COLUMN net_amount NUMERIC(19, 4);
UPDATE vehicle_expense
   SET paid_by = CASE WHEN supplier_account_id IS NOT NULL THEN 'SUPPLIER' ELSE 'FUND' END;
ALTER TABLE vehicle_expense ALTER COLUMN paid_by SET NOT NULL;
ALTER TABLE vehicle_expense ADD CONSTRAINT vehicle_expense_paid_by_ck
    CHECK (paid_by IN ('SUPPLIER', 'FUND', 'DRIVER'));
ALTER TABLE vehicle_expense ADD CONSTRAINT vehicle_expense_driver_paid_ck
    CHECK (paid_by <> 'DRIVER'
           OR (driver_id IS NOT NULL AND supplier_account_id IS NULL AND fund_account_id IS NULL));
CREATE INDEX vehicle_expense_driver_idx ON vehicle_expense (driver_id, expense_date)
    WHERE driver_id IS NOT NULL;
CREATE INDEX vehicle_expense_receipt_idx ON vehicle_expense (company_id, lower(receipt_no), expense_date)
    WHERE receipt_no IS NOT NULL AND deleted = FALSE;

ALTER TABLE driver_expense
    ALTER COLUMN shipment_id DROP NOT NULL,
    ADD COLUMN vehicle_id UUID REFERENCES vehicle (id),
    ADD COLUMN channel    VARCHAR(12) NOT NULL DEFAULT 'DRIVER_PWA'
        CONSTRAINT driver_expense_channel_ck
            CHECK (channel IN ('DRIVER_WEB', 'DRIVER_PWA', 'OFFICE', 'PHONE')),
    ADD COLUMN receipt_no VARCHAR(50),
    ADD COLUMN branch_id  UUID,
    ADD COLUMN company_id UUID;
ALTER TABLE driver_expense ALTER COLUMN channel DROP DEFAULT;
UPDATE driver_expense e
   SET branch_id = s.branch_id, company_id = b.company_id
  FROM shipment s JOIN branch b ON b.id = s.branch_id
 WHERE s.id = e.shipment_id;
ALTER TABLE driver_expense ALTER COLUMN branch_id SET NOT NULL;
ALTER TABLE driver_expense ALTER COLUMN company_id SET NOT NULL;
ALTER TABLE driver_expense ADD CONSTRAINT driver_expense_branch_company_fk
    FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id);
CREATE INDEX driver_expense_branch_idx ON driver_expense (branch_id, status, expense_date);
CREATE INDEX driver_expense_receipt_idx ON driver_expense (company_id, lower(receipt_no), expense_date)
    WHERE receipt_no IS NOT NULL AND deleted = FALSE AND status <> 'REJECTED';

-- Yeni araç masrafı türlerinin doğrudan ödeme gider kalemleri (FINE/TOLL V3'te var). Aynı kod varsa
-- eklenmez. Kullanıcının aynı adlı kalemi varsa (ad tekil dizini, V40) ada kod eklenir: sistem kodu
-- her kiracıda bulunmalı, yoksa kasadan ödenen masraf 422 EXPENSE_ITEM_MISSING verirdi.
INSERT INTO expense_item (id, expense_type_id, code, name, active, is_system,
                          created_by, created_at, updated_by, updated_at)
SELECT gen_random_uuid(), t.id, v.code,
       CASE WHEN EXISTS (SELECT 1 FROM expense_item e
                          WHERE e.deleted = FALSE AND lower(e.name) = lower(v.name))
            THEN v.name || ' (' || v.code || ')'
            ELSE v.name END,
       TRUE, TRUE, 'system', now(), 'system', now()
  FROM expense_type t
 CROSS JOIN (VALUES ('WASH', 'Araç yıkama'),
                    ('PARKING', 'Otopark'),
                    ('VEHICLE_OTHER', 'Diğer araç gideri')) AS v(code, name)
 WHERE t.code = 'VEHICLE'
   AND NOT EXISTS (SELECT 1 FROM expense_item e WHERE e.deleted = FALSE AND e.code = v.code)
   AND NOT EXISTS (SELECT 1 FROM expense_item e
                    WHERE e.deleted = FALSE
                      AND lower(e.name) = lower(v.name || ' (' || v.code || ')'));
