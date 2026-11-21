-- P4-B1a (D-15, 02 karar 41) · Navlun faturasının türü.
-- FREIGHT: seferin navlun faturası (mevcut tüm satırlar). CANCELLATION_FEE: kısmi bedelle iptal
-- edilen seferde müşteriye kesilen iptal bedeli faturası; tutarı açıktır (sefer fiyatından gelmez),
-- iptal edilince sefer CANCELLED kalır. Bir seferin tek geçerli faturası kuralı
-- (freight_invoice_active_uq) iki tür için de geçerlidir.

ALTER TABLE freight_invoice
    ADD COLUMN kind VARCHAR(20) NOT NULL DEFAULT 'FREIGHT'
        CONSTRAINT freight_invoice_kind_chk CHECK (kind IN ('FREIGHT', 'CANCELLATION_FEE'));
