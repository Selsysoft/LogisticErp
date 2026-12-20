-- Şoför portalı F02 (sofor.md SFR-003, SFR-F02-001): uygulama içi bildirim ve Web Push aboneliği.
-- Bildirim satırı silinmez; okunma zamanı yazılır. Abonelik iptalinde satır kalır (revoked_at).

CREATE TABLE app_notification (
    id         UUID PRIMARY KEY,
    user_id    UUID          NOT NULL REFERENCES app_user (id),
    kind       VARCHAR(40)   NOT NULL,
    title      VARCHAR(200)  NOT NULL,
    body       VARCHAR(1000),
    link       VARCHAR(300),
    ref_type   VARCHAR(40),
    ref_id     UUID,
    urgent     BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ   NOT NULL,
    read_at    TIMESTAMPTZ
);
CREATE INDEX app_notification_user_idx ON app_notification (user_id, created_at DESC);
CREATE INDEX app_notification_unread_idx ON app_notification (user_id) WHERE read_at IS NULL;

CREATE TABLE push_subscription (
    id         UUID PRIMARY KEY,
    user_id    UUID          NOT NULL REFERENCES app_user (id),
    endpoint   VARCHAR(1000) NOT NULL,
    p256dh     VARCHAR(200)  NOT NULL,
    auth       VARCHAR(100)  NOT NULL,
    user_agent VARCHAR(300),
    created_at TIMESTAMPTZ   NOT NULL,
    revoked_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX push_subscription_endpoint_uq ON push_subscription (endpoint)
    WHERE revoked_at IS NULL;
CREATE INDEX push_subscription_user_idx ON push_subscription (user_id) WHERE revoked_at IS NULL;
