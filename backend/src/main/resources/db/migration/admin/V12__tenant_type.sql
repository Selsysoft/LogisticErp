-- ZA-P9-B6 · kiracı türü: DEMO (gösterim), TRIAL (deneme), REAL (gerçek müşteri).
-- REAL seçilince ön yüzde demo ibareleri gizlenir; mevcut kiracılar TRIAL kalır (davranış değişmez).
ALTER TABLE tenant
    ADD COLUMN tenant_type VARCHAR(10) NOT NULL DEFAULT 'TRIAL',
    ADD CONSTRAINT tenant_type_ck CHECK (tenant_type IN ('DEMO', 'TRIAL', 'REAL'));
