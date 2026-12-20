-- Şoför portalı F11 (sofor.md §13, SFR-023 c, A-3): ayrılışta cari mutabakat. Ekleme-yalnız olay
-- kaydı: ofis ister (REQUESTED), şoför "Mutabıkım" (AGREED) ya da gerekçeli "İtirazım var"
-- (DISPUTED) der; itirazdan sonra ofis düzeltip yeniden ister. Bakiye saklanmaz: şoförün gördüğü
-- ekstre, yanıt anındaki defterden (created_at) yeniden üretilir. Kayıt silinmez, güncellenmez.
CREATE TABLE driver_reconciliation_event (
    id            UUID PRIMARY KEY,
    client_id     UUID         UNIQUE,
    driver_id     UUID         NOT NULL REFERENCES driver (id),
    kind          VARCHAR(10)  NOT NULL,
    note          VARCHAR(1000),
    user_id       UUID         NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL,
    CONSTRAINT driver_reconciliation_event_kind_ck
        CHECK (kind IN ('REQUESTED', 'AGREED', 'DISPUTED')),
    CONSTRAINT driver_reconciliation_event_reason_ck
        CHECK (kind <> 'DISPUTED' OR note IS NOT NULL),
    CONSTRAINT driver_reconciliation_event_client_ck
        CHECK ((kind = 'REQUESTED') = (client_id IS NULL))
);

CREATE INDEX driver_reconciliation_event_driver_idx
    ON driver_reconciliation_event (driver_id, created_at);
