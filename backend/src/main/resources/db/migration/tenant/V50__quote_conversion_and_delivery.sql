-- DA-1 1.4 / 1.5 · Teklif e-posta gönderim kaydı ve tekliften sefer bağlantısı.

-- Tekliften dönüştürülen sefer teklifi taşır; elle açılan seferde (yalnız fiyatı tekliften alır)
-- quote_id boştur. Bir teklif satırı yalnız bir kez sefere dönüştürülür (iptal edilen sefer de
-- satırı tutar; yeniden açmak için teklifin yeni sürümü gerekir).
ALTER TABLE shipment ADD COLUMN quote_id UUID REFERENCES quote (id);
CREATE UNIQUE INDEX shipment_quote_line_converted_uq
    ON shipment (quote_line_id)
    WHERE quote_id IS NOT NULL AND deleted = FALSE;
CREATE INDEX shipment_quote_idx ON shipment (quote_id) WHERE quote_id IS NOT NULL;

-- Teklifin e-postayla gönderim geçmişi; her alıcı ayrı satır. Satırlar silinmez.
CREATE TABLE quote_delivery (
    id         UUID PRIMARY KEY,
    quote_id   UUID         NOT NULL REFERENCES quote (id),
    recipient  VARCHAR(254) NOT NULL,
    subject    VARCHAR(200) NOT NULL,
    file_name  VARCHAR(200) NOT NULL,
    status     VARCHAR(10)  NOT NULL CHECK (status IN ('SENT', 'FAILED')),
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    deleted    BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX quote_delivery_quote_idx ON quote_delivery (quote_id, created_at);
