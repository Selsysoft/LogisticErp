-- Paket 15 K3 · Filo veri tamamlama (müşteri çekici/dorse Excel'leri, 2026-12-01 kararları).
-- Araç kartı: ruhsatın kayıtlı olduğu şirket ve L2 yetki belgesi sahibi şirket (ikisi de isteğe
-- bağlı, tenant company tablosuna FK), serbest "seyir" bilgisi ve dorseye takılı soğutucu ünite
-- (ünite dorseler arasında yer değiştirmez; marka/tedarikçi, model, yıl, seri no).
-- CMR sigortası araç belgesi ve poliçe türü olur (poliçe girilince belge bitişi yenilenir).
-- Dorsenin zorunlu belge kümesi ayrıdır (varsayılan muayene, kasko, CMR); kritik eşik gün sayısı
-- (varsayılan 7) uyarı merkezinin kırmızı eşiğidir. Mevcut satırlar boş/varsayılan değer alır.

ALTER TABLE vehicle
    ADD COLUMN registered_company_id UUID REFERENCES company (id),
    ADD COLUMN authority_company_id  UUID REFERENCES company (id),
    ADD COLUMN seyir_info            VARCHAR(100),
    ADD COLUMN cooling_unit_brand    VARCHAR(100),
    ADD COLUMN cooling_unit_model    VARCHAR(100),
    ADD COLUMN cooling_unit_year     SMALLINT,
    ADD COLUMN cooling_unit_serial   VARCHAR(100);

ALTER TABLE vehicle
    ADD CONSTRAINT vehicle_cooling_unit_year_ck
        CHECK (cooling_unit_year IS NULL OR cooling_unit_year BETWEEN 1950 AND 2100);

ALTER TABLE vehicle_policy DROP CONSTRAINT vehicle_policy_type_ck;
ALTER TABLE vehicle_policy
    ADD CONSTRAINT vehicle_policy_type_ck
        CHECK (policy_type IN ('TRAFFIC_INSURANCE', 'CASCO', 'CMR_INSURANCE', 'MTV'));

ALTER TABLE fleet_settings
    ADD COLUMN required_trailer_documents VARCHAR(300) NOT NULL
        DEFAULT 'INSPECTION,KASKO,CMR_INSURANCE',
    ADD COLUMN critical_days              INTEGER      NOT NULL DEFAULT 7
        CONSTRAINT fleet_settings_critical_days_ck CHECK (critical_days BETWEEN 1 AND 90);

-- Göç güvenliği: yeni kiracı (göç anında araç yok) yeni varsayılanla başlar. Hâlihazırda dorsesi
-- olan kiracıda ise dorse kümesi şimdiye dek dorselere uygulanan araç kümesiyle başlar; aksi hâlde
-- göç sonrası kasko/CMR belgesi girilmemiş tüm dorse atamaları birden engellenirdi. Firma dorse
-- kümesini Filo ayarlarından sonra sıkılaştırır.
UPDATE fleet_settings
SET required_trailer_documents = required_vehicle_documents
WHERE EXISTS (SELECT 1 FROM vehicle WHERE kind = 'TRAILER' AND deleted = FALSE);
