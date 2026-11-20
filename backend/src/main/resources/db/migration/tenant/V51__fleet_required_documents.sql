-- DA-1 1.7 · Zorunlu belge kümesi ve politika firma ayarıdır.
-- document_policy: BLOCK (eksik/süresi dolmuş zorunlu belgeyle atama yapılmaz) | WARN (uyarıyla atanır).
-- Varsayılan küme eski sabit kümedir (araç: muayene + trafik sigortası; sürücü: ehliyet + SRC +
-- psikoteknik); personnel_documents_required açıksa etkin ve zorunlu personel belge tipleri de
-- sürücü atamasında aranır. block_on_expired politikaya taşınır ve kaldırılır.

ALTER TABLE fleet_settings
    ADD COLUMN document_policy              VARCHAR(10)  NOT NULL DEFAULT 'BLOCK',
    ADD COLUMN required_vehicle_documents   VARCHAR(300) NOT NULL DEFAULT 'INSPECTION,TRAFFIC_INSURANCE',
    ADD COLUMN required_driver_documents    VARCHAR(300) NOT NULL DEFAULT 'LICENSE,SRC,PSYCHOTECHNIC',
    ADD COLUMN personnel_documents_required BOOLEAN      NOT NULL DEFAULT FALSE;

UPDATE fleet_settings
SET document_policy = CASE WHEN block_on_expired THEN 'BLOCK' ELSE 'WARN' END;

ALTER TABLE fleet_settings
    ADD CONSTRAINT fleet_settings_document_policy_ck CHECK (document_policy IN ('BLOCK', 'WARN')),
    DROP COLUMN block_on_expired;
