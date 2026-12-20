-- Şoför hesabı dar yolu (sofor.md SFR-005, A-10): Filo Müdürü şoför kartından yalnız DRIVER rollü
-- hesap açar ve kapatır. PATRON tüm izinleri koddan alır (satır yok); USER_MANAGE verilmez.
INSERT INTO role_permission (role_id, permission)
SELECT r.id, 'DRIVER_ACCOUNT_MANAGE'
FROM role r
WHERE r.deleted = FALSE
  AND r.code = 'FLEET_MANAGER'
ON CONFLICT DO NOTHING;
