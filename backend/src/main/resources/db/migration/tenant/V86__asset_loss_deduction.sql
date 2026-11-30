-- P11-B2 (8.6) · Kayıp/hurda kesinti tutarı.
-- Kayıp ya da hurda kapanışında zimmete bir kesinti tutarı yazılabilir; tutar araç ve sürücü
-- dökümünde satır olarak görünür. charge_driver işaretliyse tutar sürücü carisine BORÇ yazılır
-- (LedgerService, source_type ASSET_LOSS, source_id = zimmet; aynı zimmet için tek kez). Yeni
-- kolonlar boştur; mevcut zimmetler etkilenmez.

ALTER TABLE fleet_asset_assignment
    ADD COLUMN deduction_amount   NUMERIC(19, 2),
    ADD COLUMN deduction_currency CHAR(3),
    ADD COLUMN charge_driver      BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE fleet_asset_assignment
    ADD CONSTRAINT fleet_asset_assignment_deduction_ck
        CHECK ((deduction_amount IS NULL) = (deduction_currency IS NULL)
               AND (deduction_amount IS NULL OR deduction_amount > 0)
               AND (deduction_currency IS NULL OR deduction_currency ~ '^[A-Z]{3}$')),
    ADD CONSTRAINT fleet_asset_assignment_deduction_status_ck
        CHECK (deduction_amount IS NULL OR status IN ('LOST', 'SCRAPPED')),
    ADD CONSTRAINT fleet_asset_assignment_charge_ck
        CHECK (charge_driver = FALSE OR (deduction_amount IS NOT NULL AND driver_id IS NOT NULL));
