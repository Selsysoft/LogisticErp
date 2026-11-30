-- P12-B2 (14.1). Sürücü hesabı sınırı araç sınırından bağımsızdır; NULL = sınırsız / planın değeri.
ALTER TABLE admin.plan
    ADD COLUMN max_driver_seats INTEGER,
    ADD CONSTRAINT plan_max_driver_seats_ck CHECK (max_driver_seats IS NULL OR max_driver_seats >= 1);

ALTER TABLE admin.tenant_limit
    ADD COLUMN max_driver_seats INTEGER,
    ADD CONSTRAINT tenant_limit_driver_seats_ck
        CHECK (max_driver_seats IS NULL OR max_driver_seats >= 1);

-- Elle girilen son ödeme kaydı: ödeme sağlayıcısı ya da SaaS faturası değildir, bilgi amaçlıdır.
CREATE TABLE admin.tenant_payment (
    id         UUID PRIMARY KEY,
    tenant_id  UUID           NOT NULL REFERENCES admin.tenant (id),
    paid_on    DATE           NOT NULL,
    amount     NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    currency   CHAR(3)        NOT NULL,
    note       VARCHAR(500),
    created_by VARCHAR(254)   NOT NULL,
    created_at TIMESTAMPTZ    NOT NULL,
    updated_by VARCHAR(254)   NOT NULL,
    updated_at TIMESTAMPTZ    NOT NULL,
    deleted    BOOLEAN        NOT NULL DEFAULT FALSE
);

CREATE INDEX tenant_payment_tenant_idx ON admin.tenant_payment (tenant_id, paid_on DESC);
