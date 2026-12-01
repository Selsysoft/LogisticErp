-- Paket 13 (R-BE ORTA-2) · Zimmet kaybı kesintisinin iptali.
-- Sürücü carisine yazılmış kesinti silinmez; LedgerService ters kaydıyla iptal edilir ve iptal tarihi
-- ile gerekçesi zimmette saklanır (tek kez). Yeni kolonlar boştur; mevcut zimmetler etkilenmez.

ALTER TABLE fleet_asset_assignment
    ADD COLUMN deduction_reversed_on     DATE,
    ADD COLUMN deduction_reversal_reason VARCHAR(500);

ALTER TABLE fleet_asset_assignment
    ADD CONSTRAINT fleet_asset_assignment_deduction_reversal_ck
        CHECK (deduction_reversed_on IS NULL OR charge_driver);
