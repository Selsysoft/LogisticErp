-- P6-B5 · birleşik onay kutusu (11.1), ödeme izi ve dekont (11.32).
-- Yeni yazma modeli yok: onay/ret/ödeme kaynağın kendi servisine gider. Bu tablo kaynaktan
-- türetilemeyen izi tutar: ikinci onay düzeyinin ilk onaycısı, onaylayan, talimat (alıcı hesap),
-- ödeyen ve dekont (stored_file, sahip türü PAYMENT_EVIDENCE). Kaynak başına tek satır.

CREATE TABLE payment_evidence (
    id                      UUID PRIMARY KEY,
    source_type             VARCHAR(20)  NOT NULL,
    source_id               UUID         NOT NULL,
    company_id              UUID         NOT NULL REFERENCES company (id),
    branch_id               UUID         NOT NULL,
    first_approved_by       UUID REFERENCES app_user (id),
    first_approved_at       TIMESTAMPTZ,
    approved_by             UUID REFERENCES app_user (id),
    approved_at             TIMESTAMPTZ,
    instructed_by           UUID REFERENCES app_user (id),
    instructed_at           TIMESTAMPTZ,
    instruction_self        BOOLEAN      NOT NULL DEFAULT FALSE,
    instruction_iban_enc    VARCHAR(500),
    instruction_iban_masked VARCHAR(40),
    instruction_holder      VARCHAR(200),
    instruction_note        VARCHAR(500),
    paid_by                 UUID REFERENCES app_user (id),
    paid_at                 TIMESTAMPTZ,
    settlement_id           UUID REFERENCES settlement (id),
    pay_count               INTEGER      NOT NULL DEFAULT 0,
    version                 BIGINT       NOT NULL DEFAULT 0,
    created_by              VARCHAR(254) NOT NULL,
    created_at              TIMESTAMPTZ  NOT NULL,
    updated_by              VARCHAR(254) NOT NULL,
    updated_at              TIMESTAMPTZ  NOT NULL,
    deleted                 BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT payment_evidence_branch_company_fk
        FOREIGN KEY (branch_id, company_id) REFERENCES branch (id, company_id),
    CONSTRAINT payment_evidence_source_type_ck
        CHECK (source_type IN ('ADVANCE_REQUEST', 'DRIVER_EXPENSE', 'PAYMENT_REQUEST')),
    CONSTRAINT payment_evidence_paid_ck CHECK ((paid_at IS NULL) = (paid_by IS NULL))
);
CREATE UNIQUE INDEX payment_evidence_source_uq ON payment_evidence (source_type, source_id);
CREATE INDEX payment_evidence_settlement_idx ON payment_evidence (settlement_id)
    WHERE settlement_id IS NOT NULL;

-- Elle girilen ödeme planı = ödeme talebi (ZTO "Manuel" kaynak). Fatura, sefer kapanışı ve
-- sürücü masrafının türettiği plan satırları onay kutusunda görünmez (karar 8). Eski kayıtlarda
-- elle/türetilmiş ayrımı yok; hepsi plan satırı sayılır.
ALTER TABLE payment_plan ADD COLUMN manual BOOLEAN NOT NULL DEFAULT FALSE;

-- Onaylı sürücü masrafının (seferli ya da sefersiz) açtığı plan satırı: masraf onay kutusundan
-- ödenince bu plan iptal edilir; plan ödeme planı ekranından ödendiyse kutu masrafı tamamlanmış
-- sayar ve ikinci ödemeyi reddeder (çift ödeme olmaz). Eski kayıtlarda boş.
ALTER TABLE driver_expense ADD COLUMN payment_plan_id UUID REFERENCES payment_plan (id);

-- Bu göçten önce onaylanmış masraflar ödeme planı ya da avans mahsubuyla kapanır; planları bağlı
-- olmadığından onay kutusunda "ödenebilir" görünmezler (çift ödeme yolu kapanır).
ALTER TABLE driver_expense ADD COLUMN outside_inbox BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE driver_expense SET outside_inbox = TRUE WHERE status = 'APPROVED';

-- Firma ayarı: onaysız doğrudan ödeme eşiği (masraf ve ödeme talebi; avans kendi eşiğini korur)
-- ve ikinci onay düzeyi (kapalı başlar; açıkken iki farklı onaycı gerekir).
ALTER TABLE company_setting ADD COLUMN approval_auto_limit NUMERIC(19, 4)
    CHECK (approval_auto_limit >= 0);
ALTER TABLE company_setting ADD COLUMN approval_currency CHAR(3);
ALTER TABLE company_setting ADD COLUMN second_approval BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE company_setting ADD CONSTRAINT company_setting_approval_currency_ck
    CHECK ((approval_auto_limit IS NULL) = (approval_currency IS NULL));
