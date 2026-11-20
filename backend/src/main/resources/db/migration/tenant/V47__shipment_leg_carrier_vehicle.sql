-- DA-2 2.12 · Taşeron etabında plaka, dorse plakası, şoför adı ve telefonu saklanır
-- (Sevk Nakliye Masrafları detay sütunları). Öz filo atamasında boşaltılır; taşeron atamasında korunur.

ALTER TABLE shipment_leg
    ADD COLUMN carrier_plate         VARCHAR(20),
    ADD COLUMN carrier_trailer_plate VARCHAR(20),
    ADD COLUMN carrier_driver_name   VARCHAR(200),
    ADD COLUMN carrier_driver_phone  VARCHAR(30);
