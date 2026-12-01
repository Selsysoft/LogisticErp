-- P3 Paket 16 K6 (DA 1.33) · Eksik/hasarlı teslim.
-- Teslim kanıtına teslim edilen/eksik miktar, teslim edilen ağırlık, hasar işareti ve notu eklenir.
-- Teslim sorunu (NONE|SHORT|DAMAGED|SHORT_AND_DAMAGED) saklanmaz; eksik miktar > 0 ve hasar
-- işaretinden sorguda türetilir (tek doğruluk kaynağı, eşitlenecek ikinci alan yok).
-- Mevcut kayıtlar: miktarlar boş, hasar yok (NONE) — dolu şemada veri değişmez.
ALTER TABLE proof_of_delivery
    ADD COLUMN delivered_quantity  NUMERIC(14, 3),
    ADD COLUMN missing_quantity    NUMERIC(14, 3),
    ADD COLUMN delivered_weight_kg NUMERIC(14, 3),
    ADD COLUMN damaged             BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN damage_note         VARCHAR(1000),
    ADD CONSTRAINT proof_of_delivery_quantities_ck CHECK (
        (delivered_quantity IS NULL OR delivered_quantity >= 0)
        AND (missing_quantity IS NULL OR missing_quantity >= 0)
        AND (delivered_weight_kg IS NULL OR delivered_weight_kg >= 0));

-- Sefer listesi teslim sorunu süzgeci: yalnız sorunlu kayıtlar (seyrek) indekslenir.
CREATE INDEX proof_of_delivery_issue_idx ON proof_of_delivery (shipment_id)
    WHERE deleted = FALSE AND (damaged OR missing_quantity > 0);

-- Hasar fotoğrafı hazır sefer dosyası türü. Firma aynı kodu ya da adı kendisi açtıysa eklenmez
-- (benzersiz indeksler: kod ve küçük harfli ad).
INSERT INTO shipment_document_type (id, code, name, builtin, created_by, created_at, updated_by, updated_at)
SELECT gen_random_uuid(), 'DAMAGE_PHOTO', 'Hasar fotoğrafı', TRUE, 'system', now(), 'system', now()
WHERE NOT EXISTS (SELECT 1 FROM shipment_document_type
                  WHERE deleted = FALSE
                    AND (code = 'DAMAGE_PHOTO' OR lower(name) = 'hasar fotoğrafı'));
