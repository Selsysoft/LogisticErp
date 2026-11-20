-- DA-2 2.3–2.5, 2.8 · Araç kartı alanları ve asgari takip sağlayıcı kütüğü.
-- tracking_provider yalnız ad/etkin: bağlantı ayarları (adres, kimlik, şifre) ve ayar ekranı DA-5'te eklenir.
-- Kapasite: V6'daki capacity_ton / capacity_m3 / capacity_pallet kullanılır (yeni kolon yok).
-- Piyasa (kiralık, ownership = SUBCONTRACTED) aracında nakliye firması carisi ve şoför adı/telefonu.

CREATE TABLE tracking_provider (
    id         UUID PRIMARY KEY,
    name       VARCHAR(100) NOT NULL,
    enabled    BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    deleted    BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX tracking_provider_name_uq ON tracking_provider (lower(name)) WHERE deleted = FALSE;

ALTER TABLE vehicle
    ADD COLUMN tracking_provider_id   UUID REFERENCES tracking_provider (id),
    ADD COLUMN tracking_device_serial VARCHAR(60),
    ADD COLUMN chassis_no             VARCHAR(30),
    ADD COLUMN engine_no              VARCHAR(30),
    ADD COLUMN registration_serial    VARCHAR(30),
    ADD COLUMN registration_date      DATE,
    ADD COLUMN body_type              VARCHAR(20),
    ADD COLUMN refrigerated           BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN description            VARCHAR(1000),
    ADD COLUMN carrier_account_id     UUID REFERENCES account (id),
    ADD COLUMN market_driver_name     VARCHAR(200),
    ADD COLUMN market_driver_phone    VARCHAR(30),
    ADD CONSTRAINT vehicle_body_type_ck CHECK (body_type IS NULL OR body_type IN (
        'TARPAULIN', 'BOX', 'REFRIGERATED', 'FLATBED', 'LOWBED', 'TANKER', 'TIPPER', 'CONTAINER', 'OTHER'));

-- Aynı sağlayıcıda bir cihaz tek araçta.
CREATE UNIQUE INDEX vehicle_tracking_device_uq ON vehicle (tracking_provider_id, tracking_device_serial)
    WHERE tracking_provider_id IS NOT NULL AND tracking_device_serial IS NOT NULL AND deleted = FALSE;
CREATE INDEX vehicle_carrier_account_idx ON vehicle (carrier_account_id) WHERE carrier_account_id IS NOT NULL;
