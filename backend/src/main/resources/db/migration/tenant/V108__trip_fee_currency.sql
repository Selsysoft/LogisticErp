-- DA-23: sefer ücretinin para birimi resmi maaşınkinden ayrı (resmi maaş TL bankadan, sefer ücreti
-- örn. USD). Yalnız sefer ücretli (TRIP_FEE) tanımda dolu; mevcut tanımlar maaş parasını alır.
ALTER TABLE salary_definition
    ADD COLUMN trip_fee_currency CHAR(3);

UPDATE salary_definition SET trip_fee_currency = currency WHERE pay_model = 'TRIP_FEE';

ALTER TABLE salary_definition
    ADD CONSTRAINT salary_definition_trip_fee_currency_ck CHECK (
        (pay_model = 'MONTHLY' AND trip_fee_currency IS NULL)
        OR (pay_model = 'TRIP_FEE' AND trip_fee_currency ~ '^[A-Z]{3}$'));
