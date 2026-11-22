-- P4b-B4 (02 karar 31, 35; 4b kararları 1–2) · Masraf paylaştırma.
-- Bir masraf (araç masrafı, sefer gideri, 12.8 masrafı, sürücü masrafı) tutar ya da yüzdeyle
-- paylara bölünür: CUSTOMER (müşteriye yansıtılır), SUBCONTRACTOR (taşerona yansıtılır), DRIVER
-- (sürücüden tahsil), OURS (bize ait). Paylar tam takım kaydedilir, toplamları masrafa eşittir;
-- değişiklik eski satırları REVERSED yapar (replaced_by_id) ve yenilerini açar. Saklı bakiye yok:
-- cari etkisi DRIVER'da LedgerService (kaynak COST_SHARE/id), SUBCONTRACTOR ve sefersiz CUSTOMER'da
-- yansıtma faturası (account_document, kaynak ACCOUNT_DOCUMENT), sefere bağlı CUSTOMER'da navlun
-- faturası kalemidir. Taşeron payında kip zorunludur: DEDUCT (taşeron giderinin ödeme planından
-- düşülür; offset_cost_id) ya da SEPARATE (ekstrede ayrı açık kalem). Sefer, araç, tür, tarih
-- kaynaktan türetilir (saklanmaz); iş yeri/şirket kayıtta (MX5 bileşik FK).

CREATE TABLE cost_share (
    id                  UUID PRIMARY KEY,
    company_id          UUID           NOT NULL,
    branch_id           UUID           NOT NULL,
    source_type         VARCHAR(20)    NOT NULL,
    source_id           UUID           NOT NULL,
    party               VARCHAR(15)    NOT NULL,
    account_id          UUID REFERENCES account (id),
    basis               VARCHAR(10)    NOT NULL,
    percent             NUMERIC(7, 4),
    amount              NUMERIC(19, 4) NOT NULL,
    currency            CHAR(3)        NOT NULL,
    tl_amount           NUMERIC(19, 4) NOT NULL,
    carrier_mode        VARCHAR(10),
    status              VARCHAR(10)    NOT NULL DEFAULT 'OPEN',
    account_document_id UUID REFERENCES account_document (id),
    offset_cost_id      UUID REFERENCES trip_cost (id),
    replaced_by_id      UUID REFERENCES cost_share (id),
    share_date          DATE           NOT NULL,
    reversed_on         DATE,
    created_by          VARCHAR(254)   NOT NULL,
    created_at          TIMESTAMPTZ    NOT NULL,
    updated_by          VARCHAR(254)   NOT NULL,
    updated_at          TIMESTAMPTZ    NOT NULL,
    deleted             BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT cost_share_branch_company_fk FOREIGN KEY (branch_id, company_id)
        REFERENCES branch (id, company_id),
    CONSTRAINT cost_share_source_ck
        CHECK (source_type IN ('VEHICLE_EXPENSE', 'TRIP_COST', 'EXPENSE', 'DRIVER_EXPENSE')),
    CONSTRAINT cost_share_party_ck CHECK (party IN ('CUSTOMER', 'SUBCONTRACTOR', 'DRIVER', 'OURS')),
    CONSTRAINT cost_share_account_ck CHECK ((party = 'OURS') = (account_id IS NULL)),
    CONSTRAINT cost_share_basis_ck CHECK (basis IN ('AMOUNT', 'PERCENT')),
    CONSTRAINT cost_share_percent_ck CHECK (
        (basis = 'PERCENT') = (percent IS NOT NULL) AND (percent IS NULL OR (percent > 0 AND percent <= 100))),
    CONSTRAINT cost_share_amount_ck CHECK (amount > 0),
    CONSTRAINT cost_share_currency_ck CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT cost_share_carrier_ck CHECK (
        (party = 'SUBCONTRACTOR') = (carrier_mode IS NOT NULL)
        AND (carrier_mode IS NULL OR carrier_mode IN ('DEDUCT', 'SEPARATE'))),
    CONSTRAINT cost_share_offset_ck CHECK (
        (offset_cost_id IS NULL OR carrier_mode = 'DEDUCT')
        AND (carrier_mode IS DISTINCT FROM 'DEDUCT' OR offset_cost_id IS NOT NULL)),
    CONSTRAINT cost_share_status_ck CHECK (status IN ('OPEN', 'POSTED', 'INVOICED', 'REVERSED')),
    CONSTRAINT cost_share_reversed_ck CHECK ((status = 'REVERSED') = (reversed_on IS NOT NULL))
);
CREATE INDEX cost_share_source_idx ON cost_share (source_type, source_id) WHERE deleted = FALSE;
CREATE INDEX cost_share_open_customer_idx ON cost_share (branch_id, account_id)
    WHERE party = 'CUSTOMER' AND status = 'OPEN' AND deleted = FALSE;
CREATE INDEX cost_share_offset_idx ON cost_share (offset_cost_id)
    WHERE offset_cost_id IS NOT NULL AND deleted = FALSE;
CREATE INDEX cost_share_document_idx ON cost_share (account_document_id)
    WHERE account_document_id IS NOT NULL;

-- Navlun faturası kalemi müşteri payına bağlanır; bir pay tek geçerli kalemde.
ALTER TABLE freight_invoice_line ADD COLUMN cost_share_id UUID REFERENCES cost_share (id);
CREATE UNIQUE INDEX freight_invoice_line_share_uq ON freight_invoice_line (cost_share_id)
    WHERE cost_share_id IS NOT NULL AND deleted = FALSE;

-- Yansıtma faturası: yalnız paylaştırma akışı keser (Borç/Alacak Ekle'de seçilemez).
INSERT INTO account_document_type (side, code, name, audience, invoice_section, penalty, is_default,
                                   selectable, sort_order, created_by, created_at, updated_by, updated_at)
VALUES ('RECEIVABLE', 'YANSITMA_FATURASI', 'Yansıtma Faturası', 'ALL', FALSE, FALSE, FALSE, FALSE, 905,
        'system', now(), 'system', now())
ON CONFLICT (side, code) DO NOTHING;

-- V54 verisi: canlı "müşteriye yansıtılacak" satırları kaynak başına tek %100 CUSTOMER payı olur.
-- Sefere bağlı araç masrafının payı masrafın kendisindedir (sefer gideri kaynaktan devralır); şirket
-- ve iş yeri de masrafınkidir (yeni kayıtlar gibi, CostShareSources).
-- Ters çevrilmiş sefer gideri ve silinmiş araç masrafı göçmez. V54 sütunları geri dönüş için kalır.
INSERT INTO cost_share (id, company_id, branch_id, source_type, source_id, party, account_id, basis,
                        percent, amount, currency, tl_amount, status, share_date,
                        created_by, created_at, updated_by, updated_at)
SELECT gen_random_uuid(), x.company_id, x.branch_id, x.source_type, x.source_id, 'CUSTOMER',
       x.account_id, 'PERCENT', 100, x.amount, x.currency, x.tl_amount,
       CASE WHEN x.invoiced THEN 'INVOICED' ELSE 'OPEN' END, x.share_date,
       'system', now(), 'system', now()
  FROM (SELECT DISTINCT ON (src.source_type, src.source_id) src.*
          FROM (SELECT coalesce(ve.company_id, b.company_id) AS company_id,
                       coalesce(ve.branch_id, s.branch_id) AS branch_id,
                       CASE WHEN tc.vehicle_expense_id IS NULL THEN 'TRIP_COST'
                            ELSE 'VEHICLE_EXPENSE' END AS source_type,
                       coalesce(tc.vehicle_expense_id, tc.id) AS source_id,
                       tc.rebill_account_id AS account_id, tc.amount, tc.currency, tc.tl_amount,
                       coalesce(tc.cost_date, cast(tc.created_at AS date)) AS share_date,
                       EXISTS (SELECT 1 FROM freight_invoice_line fl
                                WHERE fl.trip_cost_id = tc.id AND fl.deleted = FALSE) AS invoiced,
                       0 AS priority
                  FROM trip_cost tc
                  JOIN shipment s ON s.id = tc.shipment_id
                  JOIN branch b ON b.id = s.branch_id
                  LEFT JOIN vehicle_expense ve ON ve.id = tc.vehicle_expense_id
                 WHERE tc.deleted = FALSE AND tc.rebill = 'CUSTOMER' AND tc.status <> 'REVERSED'
                   AND tc.rebill_account_id IS NOT NULL
                   AND (tc.vehicle_expense_id IS NULL OR ve.deleted = FALSE)
                UNION ALL
                SELECT ve.company_id, ve.branch_id, 'VEHICLE_EXPENSE', ve.id, ve.rebill_account_id,
                       ve.amount, ve.currency, ve.tl_amount, ve.expense_date, FALSE, 1
                  FROM vehicle_expense ve
                 WHERE ve.deleted = FALSE AND ve.rebill = 'CUSTOMER'
                   AND ve.rebill_account_id IS NOT NULL
                   AND NOT EXISTS (SELECT 1 FROM trip_cost t
                                    WHERE t.vehicle_expense_id = ve.id AND t.deleted = FALSE)) src
         ORDER BY src.source_type, src.source_id, src.priority) x;

-- Geçerli fatura kalemleri payına bağlanır.
UPDATE freight_invoice_line fl
   SET cost_share_id = cs.id
  FROM trip_cost tc, cost_share cs
 WHERE fl.deleted = FALSE AND fl.cost_share_id IS NULL AND tc.id = fl.trip_cost_id
   AND cs.deleted = FALSE AND cs.party = 'CUSTOMER'
   AND ((cs.source_type = 'TRIP_COST' AND cs.source_id = tc.id)
        OR (cs.source_type = 'VEHICLE_EXPENSE' AND cs.source_id = tc.vehicle_expense_id));
