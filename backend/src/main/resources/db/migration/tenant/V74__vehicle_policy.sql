-- P7-B6 (7.13) · Poliçe, MTV ve aylara dağıtım.
-- Trafik sigortası, kasko ve MTV kaydı. Kayıt tek bir araç masrafı üretir (vehicle_expense_id,
-- tekil; tarih = ödeme tarihi): cari/kasa yazımı yalnız o masrafındır, ayrı defter yolu yoktur.
-- Trafik sigortası ve kasko aracın ilgili belgesini (compliance_document) poliçe dönemiyle yeniler.
-- Yıllık gider araç kârlılığında gün oranıyla aylara SORGUDA dağıtılır; dağıtım saklanmaz.
-- tl_amount masraftan kopyadır (dağıtım tabanı); bakiye saklanmaz.
-- Fesih (terminated_on: araç satıldı/pasife alındı) finans yazmaz; dağıtım fesih gününde durur,
-- kalan dönem ayrı gösterilir. Silme yerine iptal: status REVERSED, masraf ters kayıtla kapanır.
-- İş yeri/şirket kayıtta (MX5 bileşik FK).

CREATE TABLE vehicle_policy (
    id                     UUID PRIMARY KEY,
    company_id             UUID           NOT NULL,
    branch_id              UUID           NOT NULL,
    vehicle_id             UUID           NOT NULL REFERENCES vehicle (id),
    policy_type            VARCHAR(20)    NOT NULL,
    policy_no              VARCHAR(50),
    insurer_name           VARCHAR(150),
    supplier_account_id    UUID REFERENCES account (id),
    start_date             DATE           NOT NULL,
    end_date               DATE           NOT NULL,
    amount                 NUMERIC(19, 4) NOT NULL,
    currency               CHAR(3)        NOT NULL,
    tl_amount              NUMERIC(19, 4) NOT NULL,
    payment_date           DATE           NOT NULL,
    description            VARCHAR(500),
    vehicle_expense_id     UUID           NOT NULL REFERENCES vehicle_expense (id),
    compliance_document_id UUID REFERENCES compliance_document (id),
    terminated_on          DATE,
    status                 VARCHAR(10)    NOT NULL DEFAULT 'ACTIVE',
    reversed_on            DATE,
    created_by             VARCHAR(254)   NOT NULL,
    created_at             TIMESTAMPTZ    NOT NULL,
    updated_by             VARCHAR(254)   NOT NULL,
    updated_at             TIMESTAMPTZ    NOT NULL,
    deleted                BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT vehicle_policy_branch_company_fk FOREIGN KEY (branch_id, company_id)
        REFERENCES branch (id, company_id),
    CONSTRAINT vehicle_policy_type_ck CHECK (policy_type IN ('TRAFFIC_INSURANCE', 'CASCO', 'MTV')),
    CONSTRAINT vehicle_policy_amount_ck CHECK (amount > 0),
    CONSTRAINT vehicle_policy_currency_ck CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT vehicle_policy_dates_ck CHECK (end_date >= start_date),
    CONSTRAINT vehicle_policy_terminated_ck
        CHECK (terminated_on IS NULL OR terminated_on BETWEEN start_date AND end_date),
    CONSTRAINT vehicle_policy_status_ck CHECK (status IN ('ACTIVE', 'REVERSED')),
    CONSTRAINT vehicle_policy_reversed_ck CHECK ((status = 'REVERSED') = (reversed_on IS NOT NULL))
);
CREATE UNIQUE INDEX vehicle_policy_expense_uq ON vehicle_policy (vehicle_expense_id);
CREATE INDEX vehicle_policy_vehicle_idx ON vehicle_policy (vehicle_id, start_date, end_date)
    WHERE deleted = FALSE;
CREATE INDEX vehicle_policy_branch_idx ON vehicle_policy (branch_id) WHERE deleted = FALSE;
