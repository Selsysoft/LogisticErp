-- P3 K11 (Paket 18) · dış bilgi bekleyen işlerin iskeleti.

-- 1) DA 13.1 + 13.10 · Muhasebe aktarımı: hareket türü → muhasebe hesap kodu eşlemesi (şirket
--    başına; tabloyu mali müşavir doldurur). Sistem defter TUTMAZ: yalnız nötr yevmiye fişi
--    dosyası üretilir. source_kind örnekleri: SALES_INVOICE, PURCHASE_INVOICE, EXPENSE_<kalem kodu>,
--    VAT_OUT, VAT_IN, CUSTOMER_ACCOUNT, SUPPLIER_ACCOUNT, BANK, CASH, CHECK, OTHER_INCOME,
--    OTHER_EXPENSE.
CREATE TABLE accounting_account_mapping (
    id           UUID PRIMARY KEY,
    company_id   UUID         NOT NULL REFERENCES company (id),
    source_kind  VARCHAR(60)  NOT NULL,
    account_code VARCHAR(30)  NOT NULL,
    account_name VARCHAR(150),
    created_by   VARCHAR(254) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_by   VARCHAR(254) NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    deleted      BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT accounting_account_mapping_kind_ck CHECK (source_kind ~ '^[A-Z][A-Z0-9_]{1,59}$')
);
CREATE UNIQUE INDEX accounting_account_mapping_kind_uq
    ON accounting_account_mapping (company_id, source_kind) WHERE deleted = FALSE;

-- 2) DA R.86 · Zamanlanmış rapor e-postası: kullanıcının kendi abonelikleri. Rapor beyaz listeden
--    (report_key); süzgeç şirket/iş yeri ve gün sayısı (dönem = gönderim gününden geriye).
--    Yetkisi düşen kullanıcının aboneliği pasife alınır (deactivated_reason).
CREATE TABLE report_subscription (
    id                 UUID PRIMARY KEY,
    user_id            UUID         NOT NULL REFERENCES app_user (id),
    report_key         VARCHAR(60)  NOT NULL,
    company_id         UUID REFERENCES company (id),
    branch_id          UUID REFERENCES branch (id),
    period_days        INTEGER      NOT NULL DEFAULT 30,
    format             VARCHAR(4)   NOT NULL,
    frequency          VARCHAR(10)  NOT NULL,
    day_of_week        INTEGER,
    day_of_month       INTEGER,
    send_hour          INTEGER      NOT NULL DEFAULT 7,
    active             BOOLEAN      NOT NULL DEFAULT TRUE,
    last_sent_at       TIMESTAMPTZ,
    deactivated_reason VARCHAR(300),
    created_by         VARCHAR(254) NOT NULL,
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_by         VARCHAR(254) NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL,
    deleted            BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT report_subscription_format_ck CHECK (format IN ('xlsx', 'pdf')),
    CONSTRAINT report_subscription_frequency_ck CHECK (frequency IN ('DAILY', 'WEEKLY', 'MONTHLY')),
    CONSTRAINT report_subscription_period_ck CHECK (period_days BETWEEN 1 AND 366),
    CONSTRAINT report_subscription_hour_ck CHECK (send_hour BETWEEN 0 AND 23),
    CONSTRAINT report_subscription_week_ck CHECK (
        (frequency = 'WEEKLY') = (day_of_week IS NOT NULL) AND (day_of_week IS NULL OR day_of_week BETWEEN 1 AND 7)),
    CONSTRAINT report_subscription_month_ck CHECK (
        (frequency = 'MONTHLY') = (day_of_month IS NOT NULL) AND (day_of_month IS NULL OR day_of_month BETWEEN 1 AND 31))
);
CREATE INDEX report_subscription_user_idx ON report_subscription (user_id) WHERE deleted = FALSE;
CREATE INDEX report_subscription_active_idx ON report_subscription (active) WHERE deleted = FALSE;
