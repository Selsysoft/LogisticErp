-- Şoför portalı F06 (SFR-021, SFR-022, SFR-F06-004):
-- 1) Masrafa en çok 6 görsel: sıra numaralı dosya tablosu; eski tek alan (receipt_file_id) ilk
--    dosyayı göstermeye devam eder.
-- 2) Reddedilen masraf yeni kayıtla yeniden gönderilir: yeni kayıt eskisine bağlanır, bir ret
--    yalnız bir kez yeniden gönderilir; eski kayıt ve ret gerekçesi korunur.
-- 3) Kapanmış (CLOSED) sefere girilen masraf işaretlenir; ofis onayıyla mevcut gider akışından girer.
-- 4) Ekleme-yalnız durum geçmişi.

ALTER TABLE driver_expense ADD COLUMN resubmits_id UUID REFERENCES driver_expense (id);
ALTER TABLE driver_expense ADD COLUMN after_close BOOLEAN NOT NULL DEFAULT FALSE;
CREATE UNIQUE INDEX driver_expense_resubmits_uq ON driver_expense (resubmits_id)
    WHERE resubmits_id IS NOT NULL;

CREATE TABLE driver_expense_file (
    expense_id UUID     NOT NULL REFERENCES driver_expense (id),
    seq        SMALLINT NOT NULL CHECK (seq BETWEEN 1 AND 6),
    file_id    UUID     NOT NULL,
    PRIMARY KEY (expense_id, seq)
);

INSERT INTO driver_expense_file (expense_id, seq, file_id)
SELECT id, 1, receipt_file_id FROM driver_expense WHERE receipt_file_id IS NOT NULL;

CREATE TABLE driver_expense_event (
    id         UUID PRIMARY KEY,
    expense_id UUID         NOT NULL REFERENCES driver_expense (id),
    action     VARCHAR(20)  NOT NULL
        CONSTRAINT driver_expense_event_action_ck
            CHECK (action IN ('SUBMITTED', 'RESUBMITTED', 'APPROVED', 'REJECTED')),
    note       VARCHAR(500),
    by_driver  BOOLEAN      NOT NULL,
    actor      VARCHAR(254),
    at         TIMESTAMPTZ  NOT NULL
);
CREATE INDEX driver_expense_event_expense_idx ON driver_expense_event (expense_id, at);

-- Geçmişi olmayan eski kayıtlar: gönderim ve (varsa) karar satırı.
INSERT INTO driver_expense_event (id, expense_id, action, note, by_driver, actor, at)
SELECT gen_random_uuid(), id, 'SUBMITTED', NULL, channel = 'DRIVER_PWA', created_by, created_at
FROM driver_expense;

INSERT INTO driver_expense_event (id, expense_id, action, note, by_driver, actor, at)
SELECT gen_random_uuid(), id, status, review_note, FALSE, updated_by, updated_at
FROM driver_expense WHERE status IN ('APPROVED', 'REJECTED');
