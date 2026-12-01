-- P3 K8 · cari mutabakat formu (DA 11.11).
-- Şirket bazlı bakiyeyle mutabakat belgesi: taslak -> e-postayla gönderildi -> ofiste elle
-- "mutabık / değil" işaretlenir. Karar 37: elden / kayıt dışı tutarlar mutabakata girmez; bakiye
-- yalnız cari defterinden (account_transaction) hesaplanır, personel carileri hiç mutabakata konmaz.
-- balance, belgenin düzenlendiği andaki DONDURULMUŞ anlık görüntüdür (karşı tarafa giden belgenin
-- tutarı sonradan değişmemeli); bu bir saklı bakiye değildir, defter bakiyesi her zaman defterden
-- hesaplanır. Para birimi başına ayrı kayıt. Cari ortaktır (şirketler arası), bu yüzden şirket ayrı
-- sütun ve company(id) yabancı anahtarıdır.

CREATE TABLE account_reconciliation (
    id             UUID PRIMARY KEY,
    account_id     UUID           NOT NULL REFERENCES account (id),
    company_id     UUID           NOT NULL REFERENCES company (id),
    as_of_date     DATE           NOT NULL,
    currency       VARCHAR(3)     NOT NULL,
    balance        NUMERIC(19, 4) NOT NULL,
    status         VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
    sent_at        TIMESTAMPTZ,
    sent_to        VARCHAR(254),
    response_note  VARCHAR(1000),
    responded_at   TIMESTAMPTZ,
    responded_by   UUID REFERENCES app_user (id),
    version        BIGINT         NOT NULL DEFAULT 0,
    created_by     VARCHAR(254)   NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL,
    updated_by     VARCHAR(254)   NOT NULL,
    updated_at     TIMESTAMPTZ    NOT NULL,
    deleted        BOOLEAN        NOT NULL DEFAULT FALSE,
    CONSTRAINT account_reconciliation_status_ck
        CHECK (status IN ('DRAFT', 'SENT', 'AGREED', 'DISAGREED')),
    CONSTRAINT account_reconciliation_sent_ck
        CHECK ((status = 'DRAFT') = (sent_at IS NULL)),
    CONSTRAINT account_reconciliation_answer_ck
        CHECK ((status IN ('AGREED', 'DISAGREED')) = (responded_at IS NOT NULL)),
    CONSTRAINT account_reconciliation_disagree_note_ck
        CHECK (status <> 'DISAGREED' OR response_note IS NOT NULL)
);
CREATE INDEX account_reconciliation_account_idx
    ON account_reconciliation (account_id, company_id, as_of_date DESC);
