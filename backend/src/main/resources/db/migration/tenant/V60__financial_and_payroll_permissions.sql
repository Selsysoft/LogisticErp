-- P5-B1 (1.25, R.5, 9.23): mali veri ve maaş izinleri.
-- PATRON tüm izinleri koddan alır (satır yok); PAYROLL_VIEW / PAYROLL_MANAGE bu yüzden yalnız
-- PATRON'da bulunur ve korumalıdır: başka role yalnız sahip verebilir (Permission.protectedGrant).

-- Fiyat/maliyet/kâr görme: sürücü (DRIVER_APP'li) roller dışındaki tüm mevcut roller; göçten
-- sonra mevcut roller aynı ekranları görür.
INSERT INTO role_permission (role_id, permission)
SELECT r.id, 'FINANCIAL_VIEW'
FROM role r
WHERE r.deleted = FALSE
  AND r.code <> 'PATRON'
  AND NOT EXISTS (
      SELECT 1 FROM role_permission d WHERE d.role_id = r.id AND d.permission = 'DRIVER_APP')
ON CONFLICT DO NOTHING;

-- Personel kartı (P5-B4): filo düzenleme izni olan roller yalnız görür (maskeli T.C./IBAN).
-- PERSONNEL_EDIT tüm personelin düz T.C./IBAN/adresini açtığı için (KVKK veri asgarileştirme)
-- yalnız kullanıcı yönetimi izni taşıyan rollere verilir; varsayılan rollerde yalnız PATRON'da.
INSERT INTO role_permission (role_id, permission)
SELECT r.id, 'PERSONNEL_VIEW'
FROM role r
JOIN role_permission f ON f.role_id = r.id AND f.permission = 'FLEET_EDIT'
WHERE r.deleted = FALSE
ON CONFLICT DO NOTHING;

INSERT INTO role_permission (role_id, permission)
SELECT r.id, v.permission
FROM role r
JOIN role_permission u ON u.role_id = r.id AND u.permission = 'USER_MANAGE'
CROSS JOIN (VALUES ('PERSONNEL_VIEW'), ('PERSONNEL_EDIT')) AS v(permission)
WHERE r.deleted = FALSE
ON CONFLICT DO NOTHING;
