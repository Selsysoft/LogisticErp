-- P7-B1 (7.21, 7.22, 7.23, 2.2) · Yakıt girişi: depo kapasitesi, kısmi dolum, anormal tüketim eşiği,
-- yakıt istasyonu kartı, yakıt ekstresi, UTTS ödemesi, gider km'sinin km geçmişine düşmesi ve aynı
-- gün etap sayaçlarının saat sırası.
-- Ekstre satırları araç gideridir (vehicle_expense.fuel_statement_id); istasyon carisinde ekstre
-- başına TEK toplam hareket yazılır (account_transaction source_type FUEL_STATEMENT). Silme yok.

-- Araç depo kapasitesi (L): aşan litre girişi uyarı verir, engellemez.
ALTER TABLE vehicle
    ADD COLUMN tank_capacity_liters NUMERIC(8, 1)
        CONSTRAINT vehicle_tank_capacity_ck CHECK (tank_capacity_liters > 0);

-- Anormal tüketim eşiği (%): ortalamanın bu oran üstü anomali sayılır (önceden sabit %25).
ALTER TABLE fleet_settings
    ADD COLUMN fuel_anomaly_pct NUMERIC(5, 2) NOT NULL DEFAULT 25
        CONSTRAINT fleet_settings_fuel_anomaly_ck CHECK (fuel_anomaly_pct > 0 AND fuel_anomaly_pct <= 500);

-- İstasyon kartı: fiyat anlaşması yok; iskonto oranı yalnız bilgi (satır tutarı iskontolu ödenecek
-- tutardır). Bağlı tedarikçi carisi veresiye ve ekstre için gerekir.
CREATE TABLE fuel_station (
    id             UUID PRIMARY KEY,
    name           VARCHAR(150) NOT NULL,
    brand          VARCHAR(60),
    city           VARCHAR(60),
    district       VARCHAR(60),
    account_id     UUID REFERENCES account (id),
    discount_rate  NUMERIC(5, 2)
        CONSTRAINT fuel_station_discount_ck CHECK (discount_rate >= 0 AND discount_rate <= 100),
    agreement_note VARCHAR(500),
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by     VARCHAR(254) NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_by     VARCHAR(254) NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    deleted        BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX fuel_station_name_uq
    ON fuel_station (lower(name), lower(coalesce(city, '')), lower(coalesce(district, '')))
    WHERE deleted = FALSE;

-- Yakıt ekstresi (para belgesi): şirket + bileşik FK (MX5).
CREATE TABLE fuel_statement (
    id           UUID PRIMARY KEY,
    station_id   UUID           NOT NULL REFERENCES fuel_station (id),
    account_id   UUID           NOT NULL REFERENCES account (id),
    branch_id    UUID           NOT NULL,
    company_id   UUID           NOT NULL,
    period_from  DATE           NOT NULL,
    period_to    DATE           NOT NULL,
    total_amount NUMERIC(19, 4) NOT NULL,
    currency     VARCHAR(3)     NOT NULL,
    total_liters NUMERIC(12, 2) NOT NULL,
    line_count   INTEGER        NOT NULL,
    description  VARCHAR(500),
    created_by   VARCHAR(254)   NOT NULL,
    created_at   TIMESTAMPTZ    NOT NULL,
    updated_by   VARCHAR(254)   NOT NULL,
    updated_at   TIMESTAMPTZ    NOT NULL,
    deleted      BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT fuel_statement_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT fuel_statement_period_ck CHECK (period_from <= period_to),
    CONSTRAINT fuel_statement_total_ck CHECK (total_amount > 0 AND line_count > 0)
);
CREATE INDEX fuel_statement_station_idx ON fuel_statement (station_id, period_to) WHERE deleted = FALSE;

-- Araç gideri: kısmi dolum, istasyon ve ekstre bağı; UTTS ödeyeni (yalnız tüketim, cari/fon yok).
ALTER TABLE vehicle_expense
    ADD COLUMN partial_fill      BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN fuel_station_id   UUID REFERENCES fuel_station (id),
    ADD COLUMN fuel_statement_id UUID REFERENCES fuel_statement (id);
ALTER TABLE vehicle_expense DROP CONSTRAINT vehicle_expense_paid_by_ck;
ALTER TABLE vehicle_expense ADD CONSTRAINT vehicle_expense_paid_by_ck
    CHECK (paid_by IN ('SUPPLIER', 'FUND', 'DRIVER', 'UTTS'));
ALTER TABLE vehicle_expense ADD CONSTRAINT vehicle_expense_utts_ck
    CHECK (paid_by <> 'UTTS'
           OR (kind = 'FUEL' AND supplier_account_id IS NULL AND fund_account_id IS NULL));
-- Aynı ekstre satırı (istasyon + araç + tarih + litre + tutar) ya da aynı istasyon fişi iki kez
-- girilemez; servis 409 FUEL_STATEMENT_DUPLICATE_LINE verir, dizin son savunma hattıdır.
CREATE UNIQUE INDEX vehicle_expense_fuel_line_uq
    ON vehicle_expense (fuel_station_id, vehicle_id, expense_date, liters, amount)
    WHERE fuel_statement_id IS NOT NULL AND deleted = FALSE;
CREATE UNIQUE INDEX vehicle_expense_fuel_receipt_uq
    ON vehicle_expense (fuel_station_id, lower(receipt_no))
    WHERE fuel_statement_id IS NOT NULL AND receipt_no IS NOT NULL AND deleted = FALSE;

-- Km geçmişi: gider kaynağı (EXPENSE) ve aynı gün sırası için okuma saati (etapta planlanan saat).
ALTER TABLE vehicle_odometer_reading
    ADD COLUMN reading_at         TIMESTAMPTZ,
    ADD COLUMN vehicle_expense_id UUID REFERENCES vehicle_expense (id);
CREATE INDEX vehicle_odometer_reading_expense_idx
    ON vehicle_odometer_reading (vehicle_expense_id) WHERE vehicle_expense_id IS NOT NULL;
UPDATE vehicle_odometer_reading r
   SET reading_at = CASE WHEN r.source = 'LEG_START' THEN l.planned_start ELSE l.planned_end END
  FROM shipment_leg l
 WHERE l.id = r.shipment_leg_id AND r.source IN ('LEG_START', 'LEG_END');
