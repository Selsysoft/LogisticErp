-- P6-B2 (DA-1 1.22, 1.26) · Sefer dosyası türü, belge no ve açıklama.
-- Tür firmaya göre genişletilir; beş hazır tür (builtin) göçle gelir. Tür/belge no/açıklama,
-- stored_file'a dokunmadan yan tabloda tutulur: türsüz eski dosyalar ve sürücü uygulamasının
-- gönderdiği imza/fotoğraf olduğu gibi kalır.
CREATE TABLE shipment_document_type (
    id         UUID PRIMARY KEY,
    code       VARCHAR(30)  NOT NULL,
    name       VARCHAR(100) NOT NULL,
    builtin    BOOLEAN      NOT NULL DEFAULT FALSE,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by VARCHAR(254) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_by VARCHAR(254) NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    deleted    BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT shipment_document_type_code_ck CHECK (code ~ '^[A-Z0-9_]{1,30}$')
);
CREATE UNIQUE INDEX shipment_document_type_code_uq ON shipment_document_type (code) WHERE deleted = FALSE;
CREATE UNIQUE INDEX shipment_document_type_name_uq
    ON shipment_document_type (lower(name)) WHERE deleted = FALSE;

INSERT INTO shipment_document_type (id, code, name, builtin, created_by, created_at, updated_by, updated_at)
VALUES (gen_random_uuid(), 'WEIGHBRIDGE', 'Kantar fişi', TRUE, 'system', now(), 'system', now()),
       (gen_random_uuid(), 'DELIVERY_DOCUMENT', 'Teslim evrakı', TRUE, 'system', now(), 'system', now()),
       (gen_random_uuid(), 'BREAKDOWN', 'Arıza', TRUE, 'system', now(), 'system', now()),
       (gen_random_uuid(), 'INVOICE_RECEIPT', 'Fatura / fiş', TRUE, 'system', now(), 'system', now()),
       (gen_random_uuid(), 'OTHER', 'Diğer', TRUE, 'system', now(), 'system', now());

CREATE TABLE shipment_file_info (
    id               UUID PRIMARY KEY,
    file_id          UUID         NOT NULL REFERENCES stored_file (id),
    document_type_id UUID         NOT NULL REFERENCES shipment_document_type (id),
    document_no      VARCHAR(100),
    description      VARCHAR(500),
    created_by       VARCHAR(254) NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL,
    updated_by       VARCHAR(254) NOT NULL,
    updated_at       TIMESTAMPTZ  NOT NULL,
    deleted          BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX shipment_file_info_file_uq ON shipment_file_info (file_id);
CREATE INDEX shipment_file_info_type_idx ON shipment_file_info (document_type_id);
