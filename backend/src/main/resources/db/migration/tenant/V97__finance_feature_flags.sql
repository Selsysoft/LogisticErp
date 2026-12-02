-- P3 K10 (Paket 17) · kiracı özellik bayrakları (kullanıcı kararı 2026-12-01).
-- Kredi/leasing/vadeli mevduat ve ödeme planlaması firmada şimdilik kullanılmıyor: ikisi de
-- varsayılan KAPALI. Kapalıyken menü öğeleri ve ekran rotaları gizlenir (MUI "Ödeme Planı" sekmesi,
-- ZTO "Tüm Planlamalar", "Krediler", "Vadeli Mevduatlar"); 12.5/12.6 uçları yazıldığında kapalı
-- bayrakta 409 FEATURE_DISABLED döner. Firma başına tek satırlık finans ayarına eklenir.

ALTER TABLE finance_settings
    ADD COLUMN credit_features_enabled  BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN payment_planning_enabled BOOLEAN NOT NULL DEFAULT FALSE;
