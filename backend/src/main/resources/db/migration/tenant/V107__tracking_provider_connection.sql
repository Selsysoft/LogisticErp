-- DA-21a: araç takip sağlayıcısı bağlantısı (2026-12-03 kararları 2–3).
-- Sağlayıcı türü (Arvento, Seyir, elle/diğer), servis adresi, kullanıcı adı ve şifreli gizli bilgi
-- (Arvento PIN1/PIN2; ekrana geri dönmez), çekme aralığı ve son çekme sonucu. Araç hangi
-- sağlayıcıya bağlıysa (vehicle.tracking_provider_id + tracking_device_serial) konumu oradan gelir.
ALTER TABLE tracking_provider
    ADD COLUMN kind            VARCHAR(20)  NOT NULL DEFAULT 'MANUAL',
    ADD COLUMN endpoint_url    VARCHAR(300),
    ADD COLUMN username        VARCHAR(100),
    ADD COLUMN password_enc    TEXT,
    ADD COLUMN polling_enabled BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN poll_minutes    INTEGER      NOT NULL DEFAULT 5,
    ADD COLUMN last_polled_at  TIMESTAMPTZ,
    ADD COLUMN last_status     VARCHAR(20),
    ADD COLUMN last_message    VARCHAR(500),
    ADD COLUMN last_count      INTEGER,
    ADD CONSTRAINT tracking_provider_kind_ck CHECK (kind IN ('MANUAL', 'ARVENTO', 'SEYIR', 'OTHER')),
    ADD CONSTRAINT tracking_provider_poll_ck CHECK (poll_minutes BETWEEN 1 AND 1440),
    ADD CONSTRAINT tracking_provider_status_ck CHECK (
        last_status IS NULL OR last_status IN ('OK', 'FAILED'));

-- Sağlayıcıdan gelen ek alanlar: yön, kilometre sayacı, adres ve kaynak sağlayıcı.
ALTER TABLE vehicle_position
    ADD COLUMN course      SMALLINT,
    ADD COLUMN odometer_km NUMERIC(12, 1),
    ADD COLUMN address     VARCHAR(300),
    ADD COLUMN provider_id UUID REFERENCES tracking_provider (id);
