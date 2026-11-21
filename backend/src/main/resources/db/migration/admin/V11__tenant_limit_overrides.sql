-- DA 3.15 (ilk yarı) · P4-B3. Kiracıya özel sınır planın değerini ezer; NULL = planın değeri.
-- Plansız kiracıda da geçerlidir. Kullanımın altına inen sınır yalnız yeni kaydı engeller.
CREATE TABLE admin.tenant_limit (
    tenant_id             UUID PRIMARY KEY REFERENCES admin.tenant (id),
    max_users             INTEGER,
    max_vehicles          INTEGER,
    max_shipments_month   INTEGER,
    max_companies         INTEGER,
    max_branches          INTEGER,
    created_by            VARCHAR(254) NOT NULL,
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_by            VARCHAR(254) NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,
    deleted               BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT tenant_limit_users_ck CHECK (max_users IS NULL OR max_users >= 1),
    CONSTRAINT tenant_limit_vehicles_ck CHECK (max_vehicles IS NULL OR max_vehicles >= 1),
    CONSTRAINT tenant_limit_shipments_month_ck
        CHECK (max_shipments_month IS NULL OR max_shipments_month >= 1),
    CONSTRAINT tenant_limit_companies_ck CHECK (max_companies IS NULL OR max_companies >= 1),
    CONSTRAINT tenant_limit_branches_ck CHECK (max_branches IS NULL OR max_branches >= 1)
);
