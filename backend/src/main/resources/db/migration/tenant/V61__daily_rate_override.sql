-- P5-B2 (DA 1.21, 1.32) · Günlük elle kur ve giderde saklı kur.
-- Kiracı bir gün için döviz kurunu elle verebilir: o gün için kayıt varsa o tarihli TÜM yeni
-- hesaplar onu kullanır, yoksa TCMB kuru (admin.exchange_rate). Kur kiracı genelidir (şirkete
-- bağlı para/yasal belge değildir, company_id yok). Değişiklik yerinde güncellenir ve denetim
-- günlüğüne (DAILY_RATE_SET) yazılır; silme yerine deleted.
CREATE TABLE daily_rate_override (
    id         UUID PRIMARY KEY,
    rate_date  DATE           NOT NULL,
    currency   CHAR(3)        NOT NULL,
    rate       NUMERIC(19, 6) NOT NULL,
    set_by     VARCHAR(254)   NOT NULL,
    set_at     TIMESTAMPTZ    NOT NULL,
    created_by VARCHAR(254)   NOT NULL,
    created_at TIMESTAMPTZ    NOT NULL,
    updated_by VARCHAR(254)   NOT NULL,
    updated_at TIMESTAMPTZ    NOT NULL,
    deleted    BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT daily_rate_override_rate_ck CHECK (rate > 0),
    CONSTRAINT daily_rate_override_currency_ck CHECK (currency <> 'TRY')
);

CREATE UNIQUE INDEX daily_rate_override_day_uq
    ON daily_rate_override (rate_date, currency)
    WHERE NOT deleted;

-- Giderde giriş anındaki kur ve kaynağı saklanır; günlük kur sonradan değişse kayıt değişmez.
-- Eski satırlarda kaynak boştur (bilinmiyor). TL satırlarında kur ve kaynak boştur.
ALTER TABLE trip_cost
    ADD COLUMN rate_source VARCHAR(20),
    ADD CONSTRAINT trip_cost_rate_source_ck
        CHECK (rate_source IN ('TCMB', 'DAILY_OVERRIDE', 'MANUAL_LINE'));

ALTER TABLE vehicle_expense
    ADD COLUMN exchange_rate NUMERIC(19, 6),
    ADD COLUMN rate_source   VARCHAR(20),
    ADD CONSTRAINT vehicle_expense_rate_source_ck
        CHECK (rate_source IN ('TCMB', 'DAILY_OVERRIDE', 'MANUAL_LINE'));
