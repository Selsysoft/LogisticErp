-- Şoför portalı F04 (sofor.md SFR-020, SFR-030…034, §15): tek kayıt, çok görünüm sohbeti.
-- Her mesaj şoförün tek konuşmasına (driver_id) aittir; isteğe bağlı sefer ve bağlam (masraf,
-- avans, evrak, zimmet talebi, acil konum) taşır. Aynı satır genel akışta, sefer sohbetinde ve
-- bağlam ekranında görünür; kopyalanmaz. Silme yok: düzenleme sürüm satırı, geri çekme zaman damgası.

CREATE TABLE driver_message (
    id              UUID PRIMARY KEY,
    driver_id       UUID          NOT NULL REFERENCES driver (id),
    sender_user_id  UUID          NOT NULL REFERENCES app_user (id),
    from_driver     BOOLEAN       NOT NULL,
    kind            VARCHAR(20)   NOT NULL,
    body            VARCHAR(2000),
    shipment_id     UUID          REFERENCES shipment (id),
    context_type    VARCHAR(30),
    context_id      UUID,
    file_id         UUID          REFERENCES stored_file (id),
    announcement_id UUID,
    client_id       UUID          UNIQUE,
    created_at      TIMESTAMPTZ   NOT NULL,
    edited_at       TIMESTAMPTZ,
    retracted_at    TIMESTAMPTZ,
    CONSTRAINT driver_message_context_ck CHECK ((context_type IS NULL) = (context_id IS NULL)),
    CONSTRAINT driver_message_content_ck CHECK (body IS NOT NULL OR file_id IS NOT NULL)
);
CREATE INDEX driver_message_driver_idx ON driver_message (driver_id, created_at);
CREATE INDEX driver_message_shipment_idx ON driver_message (shipment_id, created_at)
    WHERE shipment_id IS NOT NULL;
CREATE INDEX driver_message_context_idx ON driver_message (context_type, context_id)
    WHERE context_type IS NOT NULL;

CREATE TABLE driver_message_version (
    id          UUID PRIMARY KEY,
    message_id  UUID          NOT NULL REFERENCES driver_message (id),
    body        VARCHAR(2000),
    replaced_at TIMESTAMPTZ   NOT NULL
);
CREATE INDEX driver_message_version_idx ON driver_message_version (message_id, replaced_at);

CREATE TABLE driver_message_read (
    message_id UUID        NOT NULL REFERENCES driver_message (id),
    user_id    UUID        NOT NULL REFERENCES app_user (id),
    read_at    TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (message_id, user_id)
);
