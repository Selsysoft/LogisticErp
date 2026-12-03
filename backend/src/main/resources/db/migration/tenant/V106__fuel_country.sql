-- DA-20b P5b: yakıtın alındığı ülke. İstasyon kartında ülke (varsayılan TR); yakıt masrafında
-- ülke girilmezse istasyonun ülkesi, istasyon da yoksa boş (yurt içi sayılır).
ALTER TABLE fuel_station ADD COLUMN country VARCHAR(2) NOT NULL DEFAULT 'TR'
    CONSTRAINT fuel_station_country_ck CHECK (country ~ '^[A-Z]{2}$');

ALTER TABLE vehicle_expense ADD COLUMN country VARCHAR(2)
    CONSTRAINT vehicle_expense_country_ck CHECK (country IS NULL OR country ~ '^[A-Z]{2}$');
