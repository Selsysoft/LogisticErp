-- P5-B5 (DA 1.10, 1.12, R.68, R.17) · Eksik durum kurallarının firma ayarı.
-- Kurallar kodda tanımlıdır (common/completeness/CompletenessRules); bu tablo yalnız açar/kapatır.
-- Satır yoksa kuralın varsayılanı (açık) geçerlidir. Eksik durumu saklanmaz, sorguda türetilir.
-- Para/yasal belge tablosu değildir (company_id yok). Silme yerine deleted.
CREATE TABLE completeness_rule_setting (
    id         UUID PRIMARY KEY,
    rule_code  VARCHAR(60)  NOT NULL,
    enabled    BOOLEAN      NOT NULL,
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    deleted    BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT completeness_rule_setting_code_ck CHECK (rule_code ~ '^[A-Z0-9_]{1,60}$')
);

CREATE UNIQUE INDEX completeness_rule_setting_code_uq
    ON completeness_rule_setting (rule_code)
    WHERE NOT deleted;
